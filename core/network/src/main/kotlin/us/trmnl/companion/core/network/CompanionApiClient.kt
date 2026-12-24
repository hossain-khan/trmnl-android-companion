package us.trmnl.companion.core.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.SyncSourceId
import java.io.IOException

/**
 * Result of calling the pairing endpoint (`/api/v1/pair`).
 */
sealed interface PairApiResult {
    data class Success(
        val deviceId: String,
        val ingestToken: String,
    ) : PairApiResult

    data class InvalidPairCode(
        val message: String,
    ) : PairApiResult

    data class RateLimited(
        val retryAfterSeconds: Long?,
        val message: String,
    ) : PairApiResult

    data class Error(
        val code: String?,
        val message: String,
    ) : PairApiResult
}

/**
 * Result of pushing a source summary payload to `/api/v1/{source}/sync`.
 */
sealed interface SyncApiResult {
    data class Success(
        val date: String,
        val nextRecommendedSyncMinutes: Int,
    ) : SyncApiResult

    data class Unauthorized(
        val message: String,
    ) : SyncApiResult

    data class RateLimited(
        val retryAfterSeconds: Long?,
        val message: String,
    ) : SyncApiResult

    data class PayloadTooLarge(
        val byteSize: Int,
        val maxBytes: Int,
    ) : SyncApiResult

    data class ClientError(
        val code: String?,
        val message: String,
    ) : SyncApiResult

    data class RetryableError(
        val message: String,
    ) : SyncApiResult
}

/**
 * High-level API client for pairing and syncing compact daily summaries to the TRMNL gateway.
 */
interface CompanionApiClient {
    suspend fun pair(
        baseUrl: String,
        code: String,
        deviceName: String,
    ): PairApiResult

    suspend fun sync(
        baseUrl: String,
        sourceId: SyncSourceId,
        ingestToken: String,
        jsonPayload: String,
    ): SyncApiResult
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class DefaultCompanionApiClient(
    private val apiService: CompanionApiService,
    private val json: Json,
) : CompanionApiClient {
    override suspend fun pair(
        baseUrl: String,
        code: String,
        deviceName: String,
    ): PairApiResult {
        val url = "${baseUrl.trimEnd('/')}/api/v1/pair"
        val sanitizedName = deviceName.trim().ifBlank { "Android Device" }.take(MAX_DEVICE_NAME_LENGTH)
        val request = PairRequest(code = code, deviceName = sanitizedName)
        val byteSize = json.encodeToString(PairRequest.serializer(), request).encodeToByteArray().size
        if (byteSize > MAX_PAIR_BYTES) {
            return PairApiResult.Error(
                code = "PAYLOAD_TOO_LARGE",
                message = "Pairing request exceeds the $MAX_PAIR_BYTES-byte limit.",
            )
        }

        val response =
            try {
                apiService.pair(url = url, request = request)
            } catch (e: IOException) {
                return PairApiResult.Error(
                    code = null,
                    message = e.message ?: "Network error while pairing",
                )
            }

        if (response.isSuccessful) {
            val body = response.body()
            if (body != null) {
                return PairApiResult.Success(
                    deviceId = body.deviceId,
                    ingestToken = body.ingestToken,
                )
            }
            return PairApiResult.Error(code = null, message = "Empty response from server")
        }

        val errorDetail = parseErrorEnvelope(response)
        return when (response.code()) {
            400 -> {
                if (errorDetail?.code == "INVALID_PAIR_CODE") {
                    PairApiResult.InvalidPairCode(errorDetail.message)
                } else {
                    PairApiResult.Error(
                        code = errorDetail?.code,
                        message = errorDetail?.message ?: "Invalid pairing request",
                    )
                }
            }

            429 -> {
                PairApiResult.RateLimited(
                    retryAfterSeconds = response.headers()["Retry-After"]?.toLongOrNull(),
                    message = errorDetail?.message ?: "Too many pairing attempts. Try again shortly.",
                )
            }

            else -> {
                PairApiResult.Error(
                    code = errorDetail?.code,
                    message = errorDetail?.message ?: "Pairing failed (HTTP ${response.code()})",
                )
            }
        }
    }

    override suspend fun sync(
        baseUrl: String,
        sourceId: SyncSourceId,
        ingestToken: String,
        jsonPayload: String,
    ): SyncApiResult {
        val payloadBytes = jsonPayload.encodeToByteArray()
        if (payloadBytes.size > sourceId.maxPayloadBytes) {
            return SyncApiResult.PayloadTooLarge(
                byteSize = payloadBytes.size,
                maxBytes = sourceId.maxPayloadBytes,
            )
        }

        val url = "${baseUrl.trimEnd('/')}/api/v1/${sourceId.apiPath}/sync"
        val body = payloadBytes.toRequestBody(JSON_MEDIA_TYPE)
        val response =
            try {
                apiService.sync(
                    url = url,
                    authorization = "Bearer $ingestToken",
                    payload = body,
                )
            } catch (e: IOException) {
                return SyncApiResult.RetryableError(e.message ?: "Network error during sync")
            }

        if (response.isSuccessful) {
            val syncBody = response.body()
            return if (syncBody != null && syncBody.ok) {
                SyncApiResult.Success(
                    date = syncBody.date,
                    nextRecommendedSyncMinutes = syncBody.nextRecommendedSyncMinutes,
                )
            } else {
                SyncApiResult.RetryableError("Unexpected empty sync response")
            }
        }

        val errorDetail = parseErrorEnvelope(response)
        return when (response.code()) {
            401 -> {
                SyncApiResult.Unauthorized(
                    errorDetail?.message ?: "Device token was revoked or expired.",
                )
            }

            413 -> {
                SyncApiResult.PayloadTooLarge(
                    byteSize = payloadBytes.size,
                    maxBytes = sourceId.maxPayloadBytes,
                )
            }

            429 -> {
                SyncApiResult.RateLimited(
                    retryAfterSeconds = response.headers()["Retry-After"]?.toLongOrNull(),
                    message = errorDetail?.message ?: "Rate limited",
                )
            }

            in 500..599 -> {
                SyncApiResult.RetryableError(
                    errorDetail?.message ?: "Server error (HTTP ${response.code()})",
                )
            }

            else -> {
                SyncApiResult.ClientError(
                    code = errorDetail?.code,
                    message = errorDetail?.message ?: "Sync rejected (HTTP ${response.code()})",
                )
            }
        }
    }

    private fun parseErrorEnvelope(response: Response<*>): ApiErrorDetail? {
        val rawError = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
        if (rawError.isBlank()) return null
        return runCatching {
            json.decodeFromString<ApiErrorEnvelope>(rawError).error
        }.getOrNull()
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
        private const val MAX_DEVICE_NAME_LENGTH = 64
        const val MAX_PAIR_BYTES = CompanionDefaults.MAX_PAIR_PAYLOAD_BYTES
    }
}
