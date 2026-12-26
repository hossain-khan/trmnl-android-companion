package us.trmnl.companion.source.screentime

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.sync.ContentHasher

/**
 * Strict request body for `POST /api/v1/screen-time/sync` per `ANDROID_API.md`.
 */
@Serializable
data class ScreenTimeSyncRequest(
    val schemaVersion: Int = CompanionDefaults.SCHEMA_VERSION,
    val date: String,
    val timezone: String? = null,
    val capturedAt: String? = null,
    val screenTime: ScreenTimePayload,
)

@Serializable
data class ScreenTimePayload(
    val todayMinutes: Int,
    val unlocks: Int? = null,
    val notificationsCount: Int? = null,
    val last7DaysMinutes: List<Int>? = null,
    val last7DaysUnlocks: List<Int>? = null,
    val firstUnlockAt: String? = null,
    val lastActiveAt: String? = null,
    val categories: List<ScreenTimeCategoryPayload>? = null,
)

@Serializable
data class ScreenTimeCategoryPayload(
    val name: String,
    val minutes: Int,
)

internal object ScreenTimePayloadSerializer {
    @OptIn(ExperimentalSerializationApi::class)
    private val json =
        Json {
            encodeDefaults = true
            explicitNulls = false
        }

    private val decodeJson = Json { ignoreUnknownKeys = true }

    /**
     * Serializes [request] and guarantees the UTF-8 payload stays within
     * [SyncSourceId.SCREEN_TIME.maxPayloadBytes] (2048 B).
     */
    fun encodeWithinLimit(request: ScreenTimeSyncRequest): CollectResult.Success {
        val maxBytes = SyncSourceId.SCREEN_TIME.maxPayloadBytes
        var current = request
        var encoded = json.encodeToString(ScreenTimeSyncRequest.serializer(), current)
        var size = encoded.encodeToByteArray().size

        while (size > maxBytes && !current.screenTime.categories.isNullOrEmpty()) {
            val trimmed =
                current.screenTime.categories
                    .dropLast(1)
                    .ifEmpty { null }
            current = current.copy(screenTime = current.screenTime.copy(categories = trimmed))
            encoded = json.encodeToString(ScreenTimeSyncRequest.serializer(), current)
            size = encoded.encodeToByteArray().size
        }

        // Hash the fields that will be uploaded, excluding the capture timestamp.
        val summary = json.encodeToString(ScreenTimeSyncRequest.serializer(), current.copy(capturedAt = null))
        return CollectResult.Success(
            jsonPayload = encoded,
            byteSize = size,
            contentHash = ContentHasher.sha256Hex(summary),
        )
    }

    /**
     * Formats a concise plain-language summary from a serialized [ScreenTimeSyncRequest] payload,
     * omitting absent optional metrics.
     */
    fun formatSummary(jsonPayload: String): String? {
        val request =
            runCatching {
                decodeJson.decodeFromString(ScreenTimeSyncRequest.serializer(), jsonPayload)
            }.getOrNull() ?: return null
        val st = request.screenTime
        val parts =
            buildList {
                add("${st.todayMinutes}m screen time")
                st.unlocks?.let { add("$it unlocks") }
                st.notificationsCount?.let { add("$it notifications") }
            }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /**
     * Extracts structured label/value ledger rows from a serialized [ScreenTimeSyncRequest] payload.
     * Omits absent optional fields while preserving explicit zero values.
     */
    fun formatLedgerEntries(jsonPayload: String): List<Pair<String, String>> {
        val request =
            runCatching {
                decodeJson.decodeFromString(ScreenTimeSyncRequest.serializer(), jsonPayload)
            }.getOrNull() ?: return emptyList()
        val st = request.screenTime
        return buildList {
            val hours = st.todayMinutes / 60
            val rem = st.todayMinutes % 60
            add("Screen time" to if (hours > 0) "${hours}h ${rem}m" else "${rem}m")
            st.unlocks?.let { add("Unlocks" to "%,d".format(it)) }
            st.notificationsCount?.let { add("Notifications" to "%,d".format(it)) }
            st.categories?.takeIf { it.isNotEmpty() }?.let { categories ->
                add("Categories" to categories.joinToString(", ") { "${it.name} ${it.minutes}m" })
            }
        }
    }
}
