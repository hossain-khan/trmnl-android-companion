package us.trmnl.companion.core.network

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import retrofit2.Response
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.SyncSourceId
import java.io.IOException

class CompanionApiClientTest {
    @OptIn(ExperimentalSerializationApi::class)
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }

    @Test
    fun `pair returns success on 201 Created`() =
        runTest {
            val service =
                FakeCompanionApiService(
                    pairHandler = { url, request ->
                        assertThat(url).isEqualTo("https://wellbeing.trmnl.us/api/v1/pair")
                        assertThat(request.code).isEqualTo("K7M9-P2QR")
                        assertThat(request.deviceName).isEqualTo("Pixel 9")
                        Response.success(
                            201,
                            PairResponse(
                                deviceId = "550e8400-e29b-41d4-a716-446655440000",
                                ingestToken = "tc_live_abc123",
                            ),
                        )
                    },
                )
            val client = DefaultCompanionApiClient(service, json)

            val result = client.pair(CompanionDefaults.DEFAULT_BASE_URL, "K7M9-P2QR", "Pixel 9")

            assertThat(result).isEqualTo(
                PairApiResult.Success(
                    deviceId = "550e8400-e29b-41d4-a716-446655440000",
                    ingestToken = "tc_live_abc123",
                ),
            )
        }

    @Test
    fun `pair maps 400 INVALID_PAIR_CODE`() =
        runTest {
            val service =
                FakeCompanionApiService(
                    pairHandler = { _, _ ->
                        errorResponse(400, """{"error":{"code":"INVALID_PAIR_CODE","message":"Expired code"}}""")
                    },
                )
            val client = DefaultCompanionApiClient(service, json)

            val result = client.pair(CompanionDefaults.DEFAULT_BASE_URL, "XXXX-YYYY", "Pixel 9")

            assertThat(result).isEqualTo(PairApiResult.InvalidPairCode("Expired code"))
        }

    @Test
    fun `sync sends bearer header and returns nextRecommendedSyncMinutes`() =
        runTest {
            val service =
                FakeCompanionApiService(
                    syncHandler = { url, auth, _ ->
                        assertThat(url).isEqualTo("https://wellbeing.trmnl.us/api/v1/health/sync")
                        assertThat(auth).isEqualTo("Bearer tc_live_token")
                        Response.success(SyncResponse(ok = true, date = "2026-12-23", nextRecommendedSyncMinutes = 60))
                    },
                )
            val client = DefaultCompanionApiClient(service, json)

            val result =
                client.sync(
                    baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
                    sourceId = SyncSourceId.HEALTH_CONNECT,
                    ingestToken = "tc_live_token",
                    jsonPayload = """{"schemaVersion":1,"date":"2026-12-23"}""",
                )

            assertThat(result).isEqualTo(SyncApiResult.Success(date = "2026-12-23", nextRecommendedSyncMinutes = 60))
        }

    @Test
    fun `sync maps 401 unauthorized and 429 with retry-after`() =
        runTest {
            val unauthClient =
                DefaultCompanionApiClient(
                    FakeCompanionApiService(
                        syncHandler = { _, _, _ ->
                            errorResponse(401, """{"error":{"code":"UNAUTHORIZED","message":"Revoked"}}""")
                        },
                    ),
                    json,
                )
            assertThat(
                unauthClient.sync(
                    CompanionDefaults.DEFAULT_BASE_URL,
                    SyncSourceId.SCREEN_TIME,
                    "tok",
                    "{}",
                ),
            ).isEqualTo(SyncApiResult.Unauthorized("Revoked"))

            val rateLimitedClient =
                DefaultCompanionApiClient(
                    FakeCompanionApiService(
                        syncHandler = { _, _, _ ->
                            errorResponse(
                                code = 429,
                                body = """{"error":{"code":"RATE_LIMITED","message":"Slow down"}}""",
                                headers = Headers.headersOf("Retry-After", "300"),
                            )
                        },
                    ),
                    json,
                )
            assertThat(
                rateLimitedClient.sync(
                    CompanionDefaults.DEFAULT_BASE_URL,
                    SyncSourceId.SCREEN_TIME,
                    "tok",
                    "{}",
                ),
            ).isEqualTo(SyncApiResult.RateLimited(retryAfterSeconds = 300L, message = "Slow down"))
        }

    @Test
    fun `sync enforces per-source max payload size before network call`() =
        runTest {
            var called = false
            val service =
                FakeCompanionApiService(
                    syncHandler = { _, _, _ ->
                        called = true
                        Response.success(SyncResponse(ok = true, date = "2026-12-23", nextRecommendedSyncMinutes = 60))
                    },
                )
            val client = DefaultCompanionApiClient(service, json)
            val oversized = "x".repeat(SyncSourceId.SCREEN_TIME.maxPayloadBytes + 1)

            val result =
                client.sync(
                    CompanionDefaults.DEFAULT_BASE_URL,
                    SyncSourceId.SCREEN_TIME,
                    "tok",
                    oversized,
                )

            assertThat(called).isFalse()
            assertThat(result).isEqualTo(
                SyncApiResult.PayloadTooLarge(
                    byteSize = SyncSourceId.SCREEN_TIME.maxPayloadBytes + 1,
                    maxBytes = SyncSourceId.SCREEN_TIME.maxPayloadBytes,
                ),
            )
        }

    @Test
    fun `sync maps IOException to retryable error`() =
        runTest {
            val service =
                FakeCompanionApiService(
                    syncHandler = { _, _, _ -> throw IOException("offline") },
                )
            val client = DefaultCompanionApiClient(service, json)

            val result =
                client.sync(
                    CompanionDefaults.DEFAULT_BASE_URL,
                    SyncSourceId.HEALTH_CONNECT,
                    "tok",
                    "{}",
                )

            assertThat(result).isEqualTo(SyncApiResult.RetryableError("offline"))
        }

    private fun <T> errorResponse(
        code: Int,
        body: String,
        headers: Headers = Headers.headersOf(),
    ): Response<T> {
        val raw =
            okhttp3.Response
                .Builder()
                .code(code)
                .message("Error")
                .protocol(Protocol.HTTP_1_1)
                .headers(headers)
                .request(Request.Builder().url("https://wellbeing.trmnl.us/").build())
                .build()
        return Response.error(body.toResponseBody("application/json".toMediaType()), raw)
    }

    private class FakeCompanionApiService(
        private val pairHandler: suspend (String, PairRequest) -> Response<PairResponse> = { _, _ ->
            error("Unexpected pair call")
        },
        private val syncHandler: suspend (String, String, RequestBody) -> Response<SyncResponse> = { _, _, _ ->
            error("Unexpected sync call")
        },
    ) : CompanionApiService {
        override suspend fun pair(
            url: String,
            request: PairRequest,
        ): Response<PairResponse> = pairHandler(url, request)

        override suspend fun sync(
            url: String,
            authorization: String,
            payload: RequestBody,
        ): Response<SyncResponse> = syncHandler(url, authorization, payload)
    }
}
