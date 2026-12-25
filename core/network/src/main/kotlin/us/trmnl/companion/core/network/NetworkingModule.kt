package us.trmnl.companion.core.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import us.trmnl.companion.core.model.CompanionDefaults
import java.util.concurrent.TimeUnit

/**
 * Metro bindings for strict `kotlinx.serialization` JSON, OkHttp, Retrofit, and [CompanionApiService].
 */
@ContributesTo(AppScope::class)
@BindingContainer
object NetworkingModule {
    private const val TIMEOUT_SECONDS = 30L

    @OptIn(ExperimentalSerializationApi::class)
    @Provides
    @SingleIn(AppScope::class)
    fun provideJson(): Json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }

    /**
     * Provides the shared [OkHttpClient] with bounded 30s timeouts and automatic HTTP/HTTPS
     * redirects disabled so 307/308 responses cannot replay pairing codes, Bearer tokens, or
     * private wellness JSON payloads to another origin.
     */
    @Provides
    @SingleIn(AppScope::class)
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient
            .Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    @Provides
    @SingleIn(AppScope::class)
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        json: Json,
    ): Retrofit =
        Retrofit
            .Builder()
            .baseUrl(CompanionDefaults.DEFAULT_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()

    @Provides
    @SingleIn(AppScope::class)
    fun provideCompanionApiService(retrofit: Retrofit): CompanionApiService = retrofit.create(CompanionApiService::class.java)
}
