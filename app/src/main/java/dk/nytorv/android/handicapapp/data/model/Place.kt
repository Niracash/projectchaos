package dk.nytorv.android.handicapapp.data.model

data class Place(
    val id: String,
    val user_id: String,
    val title: String,
    val comments: String,
    val selectedCategory: Int,
    val latitude: Double,
    val longitude: Double,
    val up: Int = 0,
    val down: Int = 0
)
