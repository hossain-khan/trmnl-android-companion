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
        )

    @Test
    fun `grouping uses local midnight and changes with time zone`() {
        val beforeMidnight = entry.copy(timestampEpochMs = entry.timestampEpochMs - 120_000)
        val items = listOf(beforeMidnight, entry).toSyncHistoryItems()
        val toronto = items.groupByLocalDay(ZoneId.of("America/Toronto"))
        val losAngeles = items.groupByLocalDay(ZoneId.of("America/Los_Angeles"))

        assertThat(toronto.keys).containsExactly(LocalDate.parse("2026-12-26"), LocalDate.parse("2026-12-25")).inOrder()
        assertThat(losAngeles.keys).containsExactly(LocalDate.parse("2026-12-25"))
        assertThat(losAngeles.values.single()).containsExactly(items[1], items[0]).inOrder()
    }

    @Test
    fun `identical legacy records get distinct stable keys even when a new event arrives`() {
        val original = listOf(entry, entry).toSyncHistoryItems()
        val updated = listOf(entry.copy(eventId = 1L), entry, entry).toSyncHistoryItems()

        assertThat(original.map { it.key }.distinct()).hasSize(2)
        assertThat(updated.map { it.key }).containsExactly("event:1", original[0].key, original[1].key).inOrder()
    }

    @Test
    fun `history explains structured reasons without passing through server text`() {
        val untrustedText = """{"secret":"test-token-value"}"""
        val legacy = entry.copy(message = untrustedText)
        val limited = entry.copy(eventId = 1L, reason = SyncLogReason.RATE_LIMITED)
        val skipped = entry.copy(eventId = 2L, outcome = SyncLogOutcome.SKIPPED, reason = SyncLogReason.FOREGROUND_ONLY)
        val upToDate = entry.copy(eventId = 3L, outcome = SyncLogOutcome.UNCHANGED)

        val items = listOf(legacy, limited, skipped, upToDate).toSyncHistoryItems()

        assertThat(items[0].explanation).contains("summary was not sent")
        assertThat(items[0].explanation).doesNotContain(untrustedText)
        assertThat(items[0].key).doesNotContain(untrustedText)
        assertThat(items[1].explanation).contains("Wait before trying again")
        assertThat(items[2].explanation).contains("Background access is optional")
        assertThat(items[3].explanation).isNull()
    }
}
