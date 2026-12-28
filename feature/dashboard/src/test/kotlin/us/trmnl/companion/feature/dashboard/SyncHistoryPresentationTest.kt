package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncLogReason
import us.trmnl.companion.core.model.SyncSourceId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SyncHistoryPresentationTest {
    private val entry =
        SyncLogEntry(
            timestampEpochMs = Instant.parse("2026-12-26T05:01:00Z").toEpochMilli(),
            sourceId = SyncSourceId.HEALTH_CONNECT,
            outcome = SyncLogOutcome.FAILED,
            eventId = 1L,
        )

    @Test
    fun `grouping uses local midnight and changes with time zone`() {
        val beforeMidnight = entry.copy(eventId = 2L, timestampEpochMs = entry.timestampEpochMs - 120_000)
        val items = listOf(beforeMidnight, entry).toSyncHistoryItems()
        val toronto = items.groupByLocalDay(ZoneId.of("America/Toronto"))
        val losAngeles = items.groupByLocalDay(ZoneId.of("America/Los_Angeles"))

        assertThat(toronto.keys).containsExactly(LocalDate.parse("2026-12-26"), LocalDate.parse("2026-12-25")).inOrder()
        assertThat(losAngeles.keys).containsExactly(LocalDate.parse("2026-12-25"))
        assertThat(losAngeles.values.single()).containsExactly(items[1], items[0]).inOrder()
    }

    @Test
    fun `simultaneous records use their stored IDs`() {
        val sameTime = entry.copy(eventId = 2L)
        val original = listOf(sameTime, entry).toSyncHistoryItems()
        val updated = listOf(entry.copy(eventId = 3L), sameTime, entry).toSyncHistoryItems()

        assertThat(original.map { it.key }).containsExactly(2L, 1L).inOrder()
        assertThat(updated.map { it.key }).containsExactly(3L, 2L, 1L).inOrder()
    }

    @Test
    fun `history explains structured reasons and falls back to an app written explanation`() {
        val limited = entry.copy(eventId = 2L, reason = SyncLogReason.RATE_LIMITED)
        val skipped = entry.copy(eventId = 3L, outcome = SyncLogOutcome.SKIPPED, reason = SyncLogReason.FOREGROUND_ONLY)
        val upToDate = entry.copy(eventId = 4L, outcome = SyncLogOutcome.UNCHANGED)

        val items = listOf(entry, limited, skipped, upToDate).toSyncHistoryItems()

        assertThat(items[0].explanation).contains("summary was not sent")
        assertThat(items[1].explanation).contains("Wait before trying again")
        assertThat(items[2].explanation).contains("Background access is optional")
        assertThat(items[3].explanation).isNull()
    }

    @Test
    fun `history covers all structured failure and skip reasons plus source labels`() {
        val entries =
            listOf(
                entry.copy(eventId = 10L, outcome = SyncLogOutcome.SENT, sourceId = SyncSourceId.SCREEN_TIME),
                entry.copy(eventId = 11L, outcome = SyncLogOutcome.SKIPPED, reason = SyncLogReason.PERMISSION_REQUIRED),
                entry.copy(eventId = 12L, outcome = SyncLogOutcome.SKIPPED, reason = SyncLogReason.SOURCE_UNAVAILABLE),
                entry.copy(eventId = 13L, outcome = SyncLogOutcome.SKIPPED, reason = SyncLogReason.NO_SUMMARY),
                entry.copy(eventId = 14L, outcome = SyncLogOutcome.FAILED, reason = SyncLogReason.TEMPORARY_FAILURE),
                entry.copy(eventId = 15L, outcome = SyncLogOutcome.FAILED, reason = SyncLogReason.PAYLOAD_TOO_LARGE),
                entry.copy(eventId = 16L, outcome = SyncLogOutcome.FAILED, reason = SyncLogReason.SUMMARY_REJECTED),
                entry.copy(eventId = 17L, outcome = SyncLogOutcome.FAILED, reason = SyncLogReason.COLLECTION_FAILED),
                entry.copy(eventId = 18L, outcome = SyncLogOutcome.SKIPPED, reason = null),
            )

        val items = entries.toSyncHistoryItems()

        assertThat(items[0].sourceLabel).isEqualTo("Screen Time")
        assertThat(items[0].explanation).isNull()
        assertThat(items[1].sourceLabel).isEqualTo("Health Connect")
        assertThat(items[1].explanation).contains("permissions needed")
        assertThat(items[2].explanation).contains("available on this phone")
        assertThat(items[3].explanation).contains("no summary to send")
        assertThat(items[4].explanation).contains("temporary problem")
        assertThat(items[5].explanation).contains("exceeded the upload limit")
        assertThat(items[6].explanation).contains("could not accept this summary")
        assertThat(items[7].explanation).contains("could not read this source")
        assertThat(items[8].explanation).contains("no upload for this event")
    }
}
