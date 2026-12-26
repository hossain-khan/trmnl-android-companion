package us.trmnl.companion.source.healthconnect

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.sync.ContentHasher

/**
 * Strict request body for `POST /api/v1/health/sync` per `ANDROID_API.md`.
 * Unset nullable fields are omitted (`explicitNulls = false`) so partial grants
 * preserve previously synced fields via server-side COALESCE.
 */
@Serializable
data class HealthSyncRequest(
    val schemaVersion: Int = CompanionDefaults.SCHEMA_VERSION,
    val date: String,
    val timezone: String? = null,
    val capturedAt: String? = null,
    val steps: StepsPayload? = null,
    val activeCaloriesKcal: Int? = null,
    val totalCaloriesKcal: Int? = null,
    val distanceMeters: Int? = null,
    val floorsClimbed: Int? = null,
    val sleep: SleepPayload? = null,
    val heartRate: HeartRatePayload? = null,
    val hrvRmssdMs: Double? = null,
    val spo2Percent: Double? = null,
    val respiratoryRateBpm: Double? = null,
    val workouts: List<WorkoutPayload>? = null,
)

@Serializable
data class StepsPayload(
    val today: Int,
    val last7Days: List<Int>? = null,
)

@Serializable
data class SleepPayload(
    val totalMinutes: Int,
    val stages: SleepStagesPayload? = null,
)

@Serializable
data class SleepStagesPayload(
    val awake: Int,
    val light: Int,
    val deep: Int,
    val rem: Int,
)

@Serializable
data class HeartRatePayload(
    val restingBpm: Int? = null,
    val minBpm: Int? = null,
    val maxBpm: Int? = null,
    val avgBpm: Int? = null,
    val peakBpm: Int? = null,
)

@Serializable
data class WorkoutPayload(
    val type: String,
    val durationMinutes: Int,
    val caloriesKcal: Int? = null,
    val distanceMeters: Int? = null,
)

internal object HealthPayloadSerializer {
    @OptIn(ExperimentalSerializationApi::class)
    private val json =
        Json {
            encodeDefaults = true
            explicitNulls = false
        }

    private val decodeJson = Json { ignoreUnknownKeys = true }

    /**
     * Serializes [request] and guarantees the UTF-8 payload stays within
     * [SyncSourceId.HEALTH_CONNECT.maxPayloadBytes] (4096 B), trimming optional
     * workouts if necessary.
     */
    fun encodeWithinLimit(request: HealthSyncRequest): CollectResult.Success {
        val maxBytes = SyncSourceId.HEALTH_CONNECT.maxPayloadBytes
        var current = request
        var encoded = json.encodeToString(HealthSyncRequest.serializer(), current)
        var size = encoded.encodeToByteArray().size

        while (size > maxBytes && !current.workouts.isNullOrEmpty()) {
            val trimmed = current.workouts.dropLast(1).ifEmpty { null }
            current = current.copy(workouts = trimmed)
            encoded = json.encodeToString(HealthSyncRequest.serializer(), current)
            size = encoded.encodeToByteArray().size
        }

        // Hash the fields that will be uploaded, excluding the capture timestamp.
        val summary = json.encodeToString(HealthSyncRequest.serializer(), current.copy(capturedAt = null))
        return CollectResult.Success(
            jsonPayload = encoded,
            byteSize = size,
            contentHash = ContentHasher.sha256Hex(summary),
        )
    }

    /**
     * Formats a concise plain-language summary from a serialized [HealthSyncRequest] payload,
     * omitting absent optional metrics.
     */
    fun formatSummary(jsonPayload: String): String? {
        val request =
            runCatching {
                decodeJson.decodeFromString(HealthSyncRequest.serializer(), jsonPayload)
            }.getOrNull() ?: return null
        val parts =
            buildList {
                request.steps?.today?.let { add("%,d steps".format(it)) }
                request.activeCaloriesKcal?.let { add("%,d kcal".format(it)) }
                request.sleep?.totalMinutes?.let { minutes ->
                    val hours = minutes / 60
                    val rem = minutes % 60
                    add(if (hours > 0) "${hours}h ${rem}m sleep" else "${rem}m sleep")
                }
                request.heartRate?.let { hr ->
                    val bpm = hr.restingBpm ?: hr.avgBpm
                    if (bpm != null) add("$bpm bpm")
                }
                request.hrvRmssdMs?.let { add("%.0f ms HRV".format(it)) }
                request.workouts?.size?.takeIf { it > 0 }?.let { count ->
                    add(if (count == 1) "1 workout" else "$count workouts")
                }
            }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /**
     * Extracts structured label/value ledger rows from a serialized [HealthSyncRequest] payload.
     * Omits absent optional fields while preserving explicit zero values.
     */
    fun formatLedgerEntries(jsonPayload: String): List<Pair<String, String>> {
        val request =
            runCatching {
                decodeJson.decodeFromString(HealthSyncRequest.serializer(), jsonPayload)
            }.getOrNull() ?: return emptyList()
        return buildList {
            request.steps?.today?.let { add("Steps" to "%,d".format(it)) }
            request.sleep?.totalMinutes?.let { minutes ->
                val hours = minutes / 60
                val rem = minutes % 60
                add("Sleep" to if (hours > 0) "${hours}h ${rem}m" else "${rem}m")
            }
            request.heartRate?.let { hr ->
                hr.restingBpm?.let { add("Resting heart rate" to "$it bpm") }
                hr.avgBpm?.let { add("Average heart rate" to "$it bpm") }
                when {
                    hr.minBpm != null && hr.maxBpm != null -> {
                        add("Heart rate range" to "${hr.minBpm}-${hr.maxBpm} bpm")
                    }

                    hr.minBpm != null -> {
                        add("Min heart rate" to "${hr.minBpm} bpm")
                    }

                    hr.maxBpm != null -> {
                        add("Max heart rate" to "${hr.maxBpm} bpm")
                    }
                }
                if (hr.peakBpm != null && hr.peakBpm != hr.maxBpm) {
                    add("Peak heart rate" to "${hr.peakBpm} bpm")
                }
            }
            request.activeCaloriesKcal?.let { add("Active calories" to "%,d kcal".format(it)) }
            request.distanceMeters?.let { meters ->
                val label = if (meters >= 1_000) "%.1f km".format(meters / 1_000.0) else "%,d m".format(meters)
                add("Distance" to label)
            }
            request.hrvRmssdMs?.let { add("HRV (RMSSD)" to "%.0f ms".format(it)) }
            request.workouts?.size?.takeIf { it > 0 }?.let { count ->
                add("Workouts" to if (count == 1) "1 session" else "$count sessions")
            }
        }
    }
}
