package us.trmnl.companion.core.network

import kotlinx.serialization.Serializable
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

/**
 * Strict request body for `POST /api/v1/pair` per `ANDROID_API.md`.
 * Extra keys are rejected with `400 VALIDATION_ERROR`.
 */
@Serializable
data class PairRequest(
    val code: String,
    val deviceName: String,
)

/**
 * `201 Created` response from `POST /api/v1/pair`.
 */
@Serializable
data class PairResponse(
    val deviceId: String,
    val ingestToken: String,
)

/**
 * `200 OK` response from `POST /api/v1/{source}/sync`.
 */
@Serializable
data class SyncResponse(
    val ok: Boolean,
    val date: String,
    val nextRecommendedSyncMinutes: Int,
)

@Serializable
data class ApiErrorEnvelope(
    val error: ApiErrorDetail,
)

@Serializable
data class ApiErrorDetail(
    val code: String,
    val message: String,
)

/**
 * Retrofit contract for the TRMNL Companion Cloudflare Worker API.
 * Uses dynamic `@Url` so users can pair against `https://companion.trmnl.us/`
 * or a custom/self-hosted Worker URL.
 */
interface CompanionApiService {
    @POST
    suspend fun pair(
        @Url url: String,
        @Body request: PairRequest,
    ): Response<PairResponse>

    @POST
    suspend fun sync(
        @Url url: String,
        @Header("Authorization") authorization: String,
        @Body payload: RequestBody,
    ): Response<SyncResponse>
}
