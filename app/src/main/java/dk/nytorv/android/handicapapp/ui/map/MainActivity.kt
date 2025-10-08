package dk.nytorv.android.handicapapp.ui.map

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import dk.nytorv.android.handicapapp.R
import dk.nytorv.android.handicapapp.data.api.ApiClient
import dk.nytorv.android.handicapapp.data.model.User
import dk.nytorv.android.handicapapp.data.storage.Prefs
import dk.nytorv.android.handicapapp.databinding.ActivityMainBinding
import dk.nytorv.android.handicapapp.ui.dialogs.AddPlaceDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var map: GoogleMap? = null

    private lateinit var user: User
    private lateinit var deviceId: String

    private var addingPlace = false
    private var cameraUri: Uri? = null

    // ---- Permissions ----
    private val requestLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Optionally handle granted/denied */ }

    // ---- File pickers (for Open ID) ----
    private val pickDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            user.docUri = it.toString()
            Prefs.saveUser(this, user)
            showIdPopup()
        }
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            user.photoUri = it.toString()
            Prefs.saveUser(this, user)
            showIdPopup()
        }
    }

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success && cameraUri != null) {
            user.photoUri = cameraUri.toString()
            Prefs.saveUser(this, user)
            showIdPopup()
        }
    }

    // ---- Lifecycle ----
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        user = Prefs.loadOrCreateUser(this)
        deviceId = Prefs.deviceId(this)

        setupMap()
        requestLocation.launch(arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ))

        // ---- FAB buttons ----
        binding.fabAdd.setOnClickListener { enterAddPlaceMode() }
        binding.fabRecenter.setOnClickListener { recenter() }
        binding.fabOpenId.setOnClickListener { showIdPopup() }
        binding.fabProfile.setOnClickListener {
            // Start Profile Activity (TODO)
            // startActivity(Intent(this, ProfileActivity::class.java))
        }

        // ---- Initial network sync ----
        lifecycleScope.launch {
            loginAndRegister()
            fetchPlacesAndRender()
        }
    }

    // ---- Map setup ----
    private fun setupMap() {
        val frag = supportFragmentManager.findFragmentById(R.id.mapFragment) as SupportMapFragment
        frag.getMapAsync { gMap ->
            map = gMap
            gMap.uiSettings.isMyLocationButtonEnabled = false
            try {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                ) {
                    gMap.isMyLocationEnabled = true  // Enable blue dot if granted
                } else {
                    gMap.isMyLocationEnabled = false
                }
            } catch (e: SecurityException) {
                e.printStackTrace()
            }

            gMap.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(55.6761, 12.5683), 11f)) // Copenhagen default

            gMap.setOnMapClickListener { latLng ->
                if (addingPlace) {
                    addingPlace = false
                    showAddPlaceDialog(latLng)
                    toggleUi(hidden = false)
                }
            }
        }
    }

    private fun enterAddPlaceMode() {
        addingPlace = true
        toggleUi(hidden = true)
        AlertDialog.Builder(this)
            .setMessage("Tap anywhere on the map to add a new place.")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun toggleUi(hidden: Boolean) {
        val alpha = if (hidden) 0f else 1f
        binding.fabOpenId.animate().alpha(alpha).start()
        binding.fabProfile.animate().alpha(alpha).start()
        binding.fabRecenter.animate().alpha(alpha).start()
        binding.fabAdd.isEnabled = !hidden
    }

    private fun recenter() {
        map?.animateCamera(CameraUpdateFactory.zoomTo(13f))
    }

    // ---- API Integration ----
    private suspend fun loginAndRegister() {
        withContext(Dispatchers.IO) {
            val locale = Locale.getDefault().language
            val json = mapOf(
                "job" to "login",
                "user_id" to user.id,
                "device_token" to "",
                "locale" to locale
            )

            ApiClient.service.mySQL(
                job = "login",
                userId = user.id,
                deviceIdentifier = deviceId,
                authU = user.id,
                authP = user.password,
                json = json
            ).body()?.let { body ->
                user.password = body.get("password")?.asString ?: user.password
                user.login = true
                Prefs.saveUser(this@MainActivity, user)

                val register = mapOf(
                    "job" to "register",
                    "user_id" to user.id,
                    "locale" to locale,
                    "device_identifier" to deviceId,
                    "device_name" to "Android",
                    "device_type" to "Android",
                    "device_model" to Build.MODEL,
                    "device_version" to Build.VERSION.RELEASE,
                    "device_token" to ""
                )

                ApiClient.service.mySQL(
                    job = "register",
                    userId = user.id,
                    deviceIdentifier = deviceId,
                    authU = user.id,
                    authP = user.password,
                    json = register
                )

                user.registered = true
                Prefs.saveUser(this@MainActivity, user)
            }
        }
    }

    private suspend fun fetchPlacesAndRender() {
        val locale = Locale.getDefault().language
        val result = withContext(Dispatchers.IO) {
            val json = mapOf(
                "job" to "places",
                "user_id" to user.id,
                "selectedCategory" to "",
                "country" to "",
                "region" to "",
                "latitude" to "55.6761",
                "longitude" to "12.5683"
            )

            ApiClient.service.mySQL(
                job = "places",
                userId = user.id,
                deviceIdentifier = deviceId,
                authU = user.id,
                authP = user.password,
                json = json
            ).body()
        }

        // TODO: Parse and render actual map markers
        // Demo marker (Copenhagen)
        withContext(Dispatchers.Main) {
            map?.addMarker(MarkerOptions().position(LatLng(55.6761, 12.5683)).title("Demo Place"))
        }
    }

    // ---- Add Place Dialog ----
    private fun showAddPlaceDialog(latLng: LatLng) {
        AddPlaceDialog.Companion.newInstance(latLng.latitude, latLng.longitude) { title, comments, category ->
            lifecycleScope.launch(Dispatchers.IO) {
                val json = mapOf(
                    "job" to "place",
                    "id" to "",
                    "user_id" to user.id,
                    "title" to Uri.encode(title),
                    "comments" to Uri.encode(comments),
                    "selectedCategory" to category,
                    "childFacilities" to false,
                    "country" to "",
                    "region" to "",
                    "notification" to Uri.encode("Edited"),
                    "notificationPlace" to Uri.encode("Place"),
                    "latitude" to latLng.latitude.toString(),
                    "longitude" to latLng.longitude.toString(),
                    "deleted" to false
                )

                ApiClient.service.mySQL(
                    job = "place",
                    userId = user.id,
                    deviceIdentifier = deviceId,
                    authU = user.id,
                    authP = user.password,
                    json = json
                )

                withContext(Dispatchers.Main) {
                    map?.addMarker(MarkerOptions().position(latLng).title(title))
                }
            }
        }.show(supportFragmentManager, "addPlace")
    }

    // ---- Open ID ----
    private fun showIdPopup() {
        val hasDocOrPhoto = (user.docUri != null || user.photoUri != null)

        if (!hasDocOrPhoto) {
            val items = arrayOf("Add document", "Photo from Camera", "Photo from Gallery")
            AlertDialog.Builder(this)
                .setTitle("Add ID file or photo")
                .setItems(items) { _, which ->
                    when (which) {
                        0 -> pickDocument.launch(arrayOf("*/*"))
                        1 -> {
                            val photoFile = createTempImageFile()
                            cameraUri = FileProvider.getUriForFile(
                                this,
                                "${packageName}.fileprovider",
                                photoFile
                            )
                            cameraUri?.let { takePhoto.launch(it) }
                        }
                        2 -> pickImage.launch("image/*")
                    }
                }.show()
        } else {
            val items = mutableListOf<String>()
            if (user.docUri != null) items += "Open document"
            if (user.photoUri != null) items += "Open photo"

            AlertDialog.Builder(this)
                .setTitle("Your uploaded ID")
                .setItems(items.toTypedArray()) { _, which ->
                    val action = items[which]
                    val uri = if (action == "Open document") Uri.parse(user.docUri) else Uri.parse(user.photoUri)
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setData(uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivity(intent)
                }.show()
        }
    }

    // ---- Utility ----
    private fun createTempImageFile(): File {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val storageDir = cacheDir.resolve("images").apply { mkdirs() }
        return File.createTempFile("JPEG_${timeStamp}_", ".jpg", storageDir)
    }
}