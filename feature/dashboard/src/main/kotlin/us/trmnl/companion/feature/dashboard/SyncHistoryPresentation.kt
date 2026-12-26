package us.trmnl.companion.feature.dashboard

import androidx.compose.runtime.Immutable
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncLogReason
import us.trmnl.companion.core.model.SyncSourceId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Immutable
data class SyncHistoryItem(
    val key: String,
    val timestampEpochMs: Long,
    val sourceId: SyncSourceId,
    val outcome: SyncLogOutcome,
    val byteSize: Int?,
    val isManual: Boolean,
    val explanation: String?,
) {
    val sourceLabel: String
        get() =
            when (sourceId) {
                SyncSourceId.HEALTH_CONNECT -> "Health Connect"
                SyncSourceId.SCREEN_TIME -> "Screen Time"
            }
}

internal fun List<SyncLogEntry>.toSyncHistoryItems(): List<SyncHistoryItem> {
    val legacyOccurrences = mutableMapOf<String, Int>()
    // Count legacy duplicates from the oldest entry, before filtering. New inserts do not rekey them.
    return asReversed()
        .map { entry ->
            val reason = entry.reason ?: entry.knownLegacyReason()
            val key =
                entry.eventId?.let { "event:$it" } ?: run {
                    val identity =
                        "legacy:${entry.timestampEpochMs}:${entry.sourceId.name}:${entry.outcome.name}:" +
                            "${entry.byteSize}:${entry.isManual}:$reason"
                    val occurrence = legacyOccurrences.getOrDefault(identity, 0)
                    legacyOccurrences[identity] = occurrence + 1
                    "$identity:$occurrence"
                }
            SyncHistoryItem(
                key = key,
                timestampEpochMs = entry.timestampEpochMs,
                sourceId = entry.sourceId,
                outcome = entry.outcome,
                byteSize = entry.byteSize,
                isManual = entry.isManual,
                explanation = entry.explanation(reason),
            )
        }.asReversed()
}

internal fun List<SyncHistoryItem>.groupByLocalDay(zone: ZoneId): Map<LocalDate, List<SyncHistoryItem>> =
    sortedByDescending { it.timestampEpochMs }.groupBy { Instant.ofEpochMilli(it.timestampEpochMs).atZone(zone).toLocalDate() }

private fun SyncLogEntry.knownLegacyReason(): SyncLogReason? =
    when (message) {
        "Permission required", "Permission denied" -> {
            SyncLogReason.PERMISSION_REQUIRED
        }

        "Foreground only" -> {
            SyncLogReason.FOREGROUND_ONLY
        }

        "Health Connect not supported", "Install or update Health Connect", "Health Connect is unavailable" -> {
            SyncLogReason.SOURCE_UNAVAILABLE
        }

        "Rate limited" -> {
            SyncLogReason.RATE_LIMITED
        }

        else -> {
            null
        }
    }

private fun SyncLogEntry.explanation(reason: SyncLogReason?): String? =
    when (outcome) {
        SyncLogOutcome.SENT, SyncLogOutcome.UNCHANGED -> {
            null
        }

        SyncLogOutcome.SKIPPED, SyncLogOutcome.FAILED -> {
            when (reason) {
                SyncLogReason.PERMISSION_REQUIRED -> {
                    "Open the source settings to review the permissions needed to sync."
                }

                SyncLogReason.FOREGROUND_ONLY -> {
                    "Open the app and use Sync Now. Background access is optional."
                }

                SyncLogReason.SOURCE_UNAVAILABLE -> {
                    "Open the source settings to check whether it is available on this phone."
                }

                SyncLogReason.NO_SUMMARY -> {
                    "There was no summary to send. Check the source settings or try again later."
                }

                SyncLogReason.RATE_LIMITED -> {
                    "The gateway limited uploads. Wait before trying again."
                }

                SyncLogReason.TEMPORARY_FAILURE -> {
                    "The connection or gateway had a temporary problem. Check your connection and try again."
                }

                SyncLogReason.PAYLOAD_TOO_LARGE -> {
                    "The summary exceeded the upload limit. Open the source settings to preview its size."
                }

                SyncLogReason.SUMMARY_REJECTED -> {
                    "The gateway could not accept this summary. Check that the gateway is up to date."
                }

                SyncLogReason.COLLECTION_FAILED -> {
                    "The app could not read this source. Review its settings and try again."
                }

                null -> {
                    if (outcome == SyncLogOutcome.FAILED) {
                        "This summary was not sent. Check the connection and the source settings before trying again."
                    } else {
                        "There was no upload for this event. Open the source settings to check its status."
                    }
                }
            }
        }
    }
