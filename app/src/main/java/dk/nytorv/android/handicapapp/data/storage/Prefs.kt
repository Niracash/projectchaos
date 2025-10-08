package dk.nytorv.android.handicapapp.data.storage

import android.content.Context
import dk.nytorv.android.handicapapp.data.model.User
import java.util.UUID
import androidx.core.content.edit

object Prefs {
    private const val FILE = "UserPrefs"

    private fun ctx(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun loadOrCreateUser(context: Context): User {
        val p = ctx(context)
        val id = p.getString("id", null) ?: UUID.randomUUID().toString().also {
            p.edit { putString("id", it) }
        }
        return User(
            id = id,
            givenName = p.getString("givenName", "") ?: "",
            familyName = p.getString("familyName", "") ?: "",
            password = p.getString("password", "") ?: "",
            login = p.getBoolean("login", false),
            registered = p.getBoolean("registered", false),
            photoUri = p.getString("photoUri", null),
            docUri = p.getString("docUri", null)
        )
    }

    fun saveUser(context: Context, u: User) {
        ctx(context).edit().apply {
            putString("id", u.id)
            putString("givenName", u.givenName)
            putString("familyName", u.familyName)
            putString("password", u.password)
            putBoolean("login", u.login)
            putBoolean("registered", u.registered)
            putString("photoUri", u.photoUri)
            putString("docUri", u.docUri)
            apply()
        }
    }

    fun deviceId(context: Context): String {
        val p = ctx(context)
        val existing = p.getString("deviceIdentifier", null)
        if (existing != null) return existing
        val newId = UUID.randomUUID().toString()
        p.edit { putString("deviceIdentifier", newId) }
        return newId
    }
}
