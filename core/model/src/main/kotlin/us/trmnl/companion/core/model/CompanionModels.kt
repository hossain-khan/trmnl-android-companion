package us.trmnl.companion.core.model

import kotlinx.serialization.Required
import kotlinx.serialization.Serializable

/**
 * Shared constants and defaults aligned with `ANDROID_API.md` (`companion.trmnl.us`).
 */
object CompanionDefaults {
    const val DEFAULT_BASE_URL: String = "https://companion.trmnl.us/"
    const val PAIR_DEEP_LINK_SCHEME: String = "trmnlcompanion"
    const val PAIR_DEEP_LINK_HOST: String = "pair"
    const val MAX_PAIR_PAYLOAD_BYTES: Int = 1_024
    const val SCHEMA_VERSION: Int = 1
}

/**
 * Stable identifier for each pluggable telemetry source.
 *
 * [apiPath] maps to `POST /api/v1/{apiPath}/sync` on the Companion gateway.
 * [maxPayloadBytes] enforces the backend body-size limit (`413 PAYLOAD_TOO_LARGE`).
 */
enum class SyncSourceId(
    val apiPath: String,
    val maxPayloadBytes: Int,
) {
    HEALTH_CONNECT(apiPath = "health", maxPayloadBytes = 4_096),
    SCREEN_TIME(apiPath = "screen-time", maxPayloadBytes = 2_048),
}

/**
 * OS permission and availability state for a [SyncSourceId].
 */
sealed interface SourceStatus {
    data object Ready : SourceStatus

    data object PermissionRequired : SourceStatus

    /** Foreground reads are granted, but background reads (e.g. Health Connect background permission) are missing. */
    data object BackgroundPermissionMissing : SourceStatus

    data class Unavailable(
        val reason: String,
    ) : SourceStatus
}

/**
 * Result of collecting a compact aggregated snapshot from a data source.
 */
sealed interface CollectResult {
    data class Success(
        val jsonPayload: String,
        val byteSize: Int,
        val contentHash: String,
    ) : CollectResult

    data class Skipped(
        val reason: String,
    ) : CollectResult

    data object PermissionDenied : CollectResult

    data class Error(
        val message: String,
        val cause: Throwable? = null,
    ) : CollectResult
}

/**
 * Credentials returned after pairing with the TRMNL Companion Worker.
 * No raw TRMNL user_id or user_uuid is ever stored on Android.
 */
@Serializable
data class PairingCredentials(
    val deviceId: String,
    val ingestToken: String,
    val baseUrl: String,
    val pairedAtEpochMs: Long,
)

/**
 * High-level pairing state exposed to UI and sync layers.
 */
sealed interface PairingState {
    data class Unpaired(
        val reason: String? = null,
    ) : PairingState

    data class Paired(
        val deviceId: String,
        val baseUrl: String,
        val pairedAtEpochMs: Long,
    ) : PairingState
}

/**
 * Per-source sync metadata persisted in DataStore.
 */
data class SourceSyncMetadata(
    val sourceId: SyncSourceId,
    val enabled: Boolean = false,
    val lastSyncEpochMs: Long? = null,
    val lastContentHash: String? = null,
    val lastError: String? = null,
)

/**
 * Outcome recorded for a single source during a local sync run.
 */
@Serializable
enum class SyncLogOutcome {
    SENT,
    UNCHANGED,
    SKIPPED,
    FAILED,
}

/** User-facing reason recorded without server or exception text. */
@Serializable
enum class SyncLogReason {
    PERMISSION_REQUIRED,
    FOREGROUND_ONLY,
    SOURCE_UNAVAILABLE,
    NO_SUMMARY,
    RATE_LIMITED,
    TEMPORARY_FAILURE,
    PAYLOAD_TOO_LARGE,
    SUMMARY_REJECTED,
    COLLECTION_FAILED,
}

/**
 * Compact on-device sync history entry. Never uploaded to the gateway.
 */
@Serializable
data class SyncLogEntry(
    val timestampEpochMs: Long,
    val sourceId: SyncSourceId,
    val outcome: SyncLogOutcome,
    val byteSize: Int? = null,
    val isManual: Boolean = false,
    @Required val eventId: Long = 0L,
    val reason: SyncLogReason? = null,
)
