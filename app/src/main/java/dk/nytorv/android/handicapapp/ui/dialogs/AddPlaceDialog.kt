package dk.nytorv.android.handicapapp.ui.dialogs

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import dk.nytorv.android.handicapapp.databinding.DialogAddPlaceBinding

class AddPlaceDialog : DialogFragment() {

    private lateinit var binding: DialogAddPlaceBinding

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        binding = DialogAddPlaceBinding.inflate(LayoutInflater.from(requireContext()))
        return AlertDialog.Builder(requireContext())
            .setTitle("Add a place to the map")
            .setView(binding.root)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val title = binding.inputTitle.text.toString()
                val comments = binding.inputComments.text.toString()
                val category = binding.spinnerCategory.selectedItemPosition
                onSaved?.invoke(title, comments, category)
            }.create()
    }

    companion object {
        private var onSaved: ((String, String, Int) -> Unit)? = null
        fun newInstance(lat: Double, lng: Double, onSavedCb: (String, String, Int) -> Unit): AddPlaceDialog {
            onSaved = onSavedCb
            val d = AddPlaceDialog()
            val b = Bundle()
            b.putDouble("lat", lat); b.putDouble("lng", lng)
            d.arguments = b
            return d
        }
    }
}
