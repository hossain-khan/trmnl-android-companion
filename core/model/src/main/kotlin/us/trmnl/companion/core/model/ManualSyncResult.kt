package us.trmnl.companion.core.model

import kotlinx.serialization.Serializable

/**
 * Typed classification of a user-initiated manual sync outcome so UI feedback (e-paper sweep,
 * up-to-date check, retry/error messaging) never parses localized summary strings.
 */
@Serializable
enum class ManualSyncResultKind {
    /** At least one new summary was accepted by the gateway with no source failures. */
    SENT,

    /** All eligible sources were accepted and matched the previously uploaded snapshot. */
    UP_TO_DATE,

    /** No enabled, ready source produced a snapshot to upload. */
    NO_ELIGIBLE_SOURCE,

    /** At least one source succeeded while another source failed in the same run. */
    PARTIAL_FAILURE,

    /** A retryable failure or HTTP 429 cooldown scheduled an automatic retry. */
    RETRY_SCHEDULED,

    /** All attempted sources failed with non-retryable errors. */
    FAILED,
}

/**
 * One-shot typed manual sync result scoped to a specific pairing ([deviceId]) and run ([eventId])
 * so stale responses after re-pairing or rotation never replay animations.
 */
@Serializable
data class ManualSyncResult(
    val eventId: Long,
    val deviceId: String,
    val kind: ManualSyncResultKind,
    val message: String,
    val affectedSourceId: SyncSourceId? = null,
    val animationAcknowledged: Boolean = false,
)
