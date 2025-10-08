package dk.nytorv.android.handicapapp.data.model

data class User(
    var id: String = "",
    var givenName: String = "",
    var familyName: String = "",
    var password: String = "",
    var login: Boolean = false,
    var registered: Boolean = false,
    var photoUri: String? = null,
    var docUri: String? = null
)
