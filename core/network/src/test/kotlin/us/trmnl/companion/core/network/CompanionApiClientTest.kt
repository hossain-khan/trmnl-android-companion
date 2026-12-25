package us.trmnl.companion.core.network

import com.google.common.truth.Truth.assertThat
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Test
import retrofit2.Response
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.SyncSourceId
import java.io.IOException
import java.net.InetSocketAddress

class CompanionApiClientTest {
    private val json = NetworkingModule.provideJson()

    @Test
    fun `pair returns success on 201 Created`() =
        runTest {
            val service =
                FakeCompanionApiService(
                    pairHandler = { url, request ->
                        assertThat(url).isEqualTo("https://companion.trmnl.us/api/v1/pair")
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
                        assertThat(url).isEqualTo("https://companion.trmnl.us/api/v1/health/sync")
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
    fun `pair accepts exactly 1024 UTF-8 bytes and rejects one byte over`() =
        runTest {
            val prefix = """{"code":"é"""
            val suffix = """","deviceName":"Pixel 9"}"""
            val padding = "x".repeat(1_024 - (prefix + suffix).encodeToByteArray().size)
            val code = "é$padding"
            val expectedJson = prefix + padding + suffix
            var calls = 0
            val client =
                DefaultCompanionApiClient(
                    FakeCompanionApiService(
                        pairHandler = { _, request ->
                            calls++
                            val serialized = json.encodeToString(PairRequest.serializer(), request)
                            assertThat(serialized).isEqualTo(expectedJson)
                            assertThat(serialized.encodeToByteArray().size).isEqualTo(1_024)
                            Response.success(201, PairResponse(deviceId = "test-device", ingestToken = "test-token"))
                        },
                    ),
                    json,
                )

            assertThat(client.pair(CompanionDefaults.DEFAULT_BASE_URL, code, "  Pixel 9  "))
                .isEqualTo(PairApiResult.Success("test-device", "test-token"))
            assertThat(client.pair(CompanionDefaults.DEFAULT_BASE_URL, code + "x", "  Pixel 9  "))
                .isEqualTo(PairApiResult.Error("PAYLOAD_TOO_LARGE", "Pairing request exceeds the 1024-byte limit."))
            assertThat(calls).isEqualTo(1)
        }

    @Test
    fun `sync accepts each UTF-8 byte limit and rejects one byte over before sending`() =
        runTest {
            val limits = mapOf(SyncSourceId.HEALTH_CONNECT to 4_096, SyncSourceId.SCREEN_TIME to 2_048)
            for ((source, limit) in limits) {
                val prefix = """{"timezone":"é"""
                val suffix = """"}"""
                val payload = prefix + "x".repeat(limit - (prefix + suffix).encodeToByteArray().size) + suffix
                val oversized = payload.replaceFirst("é", "€")
                var calls = 0
                val client =
                    DefaultCompanionApiClient(
                        FakeCompanionApiService(
                            syncHandler = { _, _, requestBody ->
                                calls++
                                assertThat(requestBody.contentLength()).isEqualTo(limit.toLong())
                                val body = Buffer()
                                requestBody.writeTo(body)
                                assertThat(body.readUtf8()).isEqualTo(payload)
                                Response.success(SyncResponse(ok = true, date = "2026-12-23", nextRecommendedSyncMinutes = 60))
                            },
                        ),
                        json,
                    )

                assertThat(oversized.length).isEqualTo(payload.length)
                assertThat(client.sync(CompanionDefaults.DEFAULT_BASE_URL, source, "tok", payload))
                    .isEqualTo(SyncApiResult.Success("2026-12-23", 60))
                assertThat(client.sync(CompanionDefaults.DEFAULT_BASE_URL, source, "tok", oversized))
                    .isEqualTo(SyncApiResult.PayloadTooLarge(byteSize = limit + 1, maxBytes = limit))
                assertThat(calls).isEqualTo(1)
            }
        }

    @Test
    fun `malformed errors fall back to messages based on the HTTP status`() =
        runTest {
            val malformed = "{"
            val client =
                DefaultCompanionApiClient(
                    FakeCompanionApiService(
                        pairHandler = { _, _ -> errorResponse(400, malformed) },
                        syncHandler = { _, _, _ -> errorResponse(503, malformed) },
                    ),
                    json,
                )

            assertThat(client.pair(CompanionDefaults.DEFAULT_BASE_URL, "XXXX-YYYY", "Pixel 9"))
                .isEqualTo(PairApiResult.Error(null, "Invalid pairing request"))
            assertThat(client.sync(CompanionDefaults.DEFAULT_BASE_URL, SyncSourceId.SCREEN_TIME, "tok", "{}"))
                .isEqualTo(SyncApiResult.RetryableError("Server error (HTTP 503)"))
        }

    @Test
    fun `rate limits without usable retry headers preserve rate limited results`() =
        runTest {
            val headersToTest =
                listOf(
                    Headers.headersOf(),
                    Headers.headersOf("Retry-After", "invalid"),
                    Headers.headersOf("Retry-After", "9223372036854775808"),
                )
            for (headers in headersToTest) {
                val client =
                    DefaultCompanionApiClient(
                        FakeCompanionApiService(
                            pairHandler = { _, _ -> errorResponse(429, "", headers) },
                            syncHandler = { _, _, _ -> errorResponse(429, """{"error":{}}""", headers) },
                        ),
                        json,
                    )

                assertThat(client.pair(CompanionDefaults.DEFAULT_BASE_URL, "XXXX-YYYY", "Pixel 9"))
                    .isEqualTo(PairApiResult.RateLimited(null, "Too many pairing attempts. Try again shortly."))
                assertThat(client.sync(CompanionDefaults.DEFAULT_BASE_URL, SyncSourceId.SCREEN_TIME, "tok", "{}"))
                    .isEqualTo(SyncApiResult.RateLimited(null, "Rate limited"))
            }
        }

    @Test
    fun `server payload rejection reports the bytes actually sent`() =
        runTest {
            val client =
                DefaultCompanionApiClient(
                    FakeCompanionApiService(syncHandler = { _, _, _ -> errorResponse(413, "") }),
                    json,
                )

            assertThat(client.sync(CompanionDefaults.DEFAULT_BASE_URL, SyncSourceId.SCREEN_TIME, "tok", """{"timezone":"é"}"""))
                .isEqualTo(SyncApiResult.PayloadTooLarge(byteSize = 17, maxBytes = 2_048))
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

    @Test
    fun `okHttpClient disables redirects and enforces bounded timeouts`() {
        val okHttp = NetworkingModule.provideOkHttpClient()
        assertThat(okHttp.followRedirects).isFalse()
        assertThat(okHttp.followSslRedirects).isFalse()
        assertThat(okHttp.connectTimeoutMillis).isEqualTo(30_000)
        assertThat(okHttp.readTimeoutMillis).isEqualTo(30_000)
        assertThat(okHttp.writeTimeoutMillis).isEqualTo(30_000)
    }

    @Test
    fun `real OkHttp and Retrofit client does not follow 307 redirects on pair or sync`() =
        runTest {
            val receivedPaths = mutableListOf<String>()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val baseUrl = "http://127.0.0.1:${server.address.port}/"
            server.createContext("/") { exchange ->
                val path = exchange.requestURI.path
                synchronized(receivedPaths) {
                    receivedPaths.add(path)
                }
                if (path == "/steal") {
                    exchange.sendResponseHeaders(200, -1)
                } else {
                    exchange.responseHeaders.add("Location", "${baseUrl}steal")
                    exchange.sendResponseHeaders(307, -1)
                }
                exchange.close()
            }
            server.start()
            try {
                val okHttp = NetworkingModule.provideOkHttpClient()
                val retrofit = NetworkingModule.provideRetrofit(okHttp, json)
                val service = NetworkingModule.provideCompanionApiService(retrofit)
                val client = DefaultCompanionApiClient(service, json)

                val pairResult = client.pair(baseUrl, "K7M9-P2QR", "Pixel")
                assertThat(pairResult).isInstanceOf(PairApiResult.Error::class.java)

                val syncResult =
                    client.sync(
                        baseUrl = baseUrl,
                        sourceId = SyncSourceId.HEALTH_CONNECT,
                        ingestToken = "tc_live_secret",
                        jsonPayload = """{"schemaVersion":1}""",
                    )
                assertThat(syncResult).isInstanceOf(SyncApiResult.ClientError::class.java)

                assertThat(receivedPaths).containsExactly("/api/v1/pair", "/api/v1/health/sync").inOrder()
            } finally {
                server.stop(0)
            }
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
                .request(Request.Builder().url("https://companion.trmnl.us/").build())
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
