package dk.nytorv.android.handicapapp.data.api

import com.google.gson.JsonObject
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query

interface ApiService {
    @POST("webservice.php")
    suspend fun mySQL(
        @Query("job") job: String,
        @Query("text") text: String? = null,
        @Query("id") userId: String,
        @Query("device_identifier") deviceIdentifier: String,
        @Query("auth_u") authU: String,
        @Query("auth_p") authP: String,
        @Body json: Map<String, @JvmSuppressWildcards Any>
    ): Response<JsonObject>
}
