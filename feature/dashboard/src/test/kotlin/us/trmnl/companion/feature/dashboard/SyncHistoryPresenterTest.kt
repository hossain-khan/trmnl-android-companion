package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncLogReason
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.sync.FakeSyncPreferencesRepository

class SyncHistoryPresenterTest {
    private val sampleEntries =
        listOf(
            SyncLogEntry(
                timestampEpochMs = 4_000L,
                eventId = 4L,
                sourceId = SyncSourceId.SCREEN_TIME,
                outcome = SyncLogOutcome.SENT,
                byteSize = 449,
                isManual = false,
            ),
            SyncLogEntry(
                timestampEpochMs = 3_000L,
                eventId = 3L,
                sourceId = SyncSourceId.HEALTH_CONNECT,
                outcome = SyncLogOutcome.FAILED,
                byteSize = 213,
                isManual = false,
                reason = SyncLogReason.RATE_LIMITED,
            ),
            SyncLogEntry(
                timestampEpochMs = 2_000L,
                eventId = 2L,
                sourceId = SyncSourceId.HEALTH_CONNECT,
                outcome = SyncLogOutcome.UNCHANGED,
                byteSize = 213,
                isManual = false,
            ),
            SyncLogEntry(
                timestampEpochMs = 1_000L,
                eventId = 1L,
                sourceId = SyncSourceId.SCREEN_TIME,
                outcome = SyncLogOutcome.SKIPPED,
                isManual = false,
                reason = SyncLogReason.PERMISSION_REQUIRED,
            ),
        )

    @Test
    fun `filters by source and outcome resets filters clears history and pops back`() =
        runTest {
            val prefs = FakeSyncPreferencesRepository(initialHistory = sampleEntries)
            val navigator = FakeNavigator(SyncHistoryScreen)
            val presenter = SyncHistoryPresenter(navigator = navigator, syncPreferences = prefs)

            presenter.test {
                var initial = awaitItem()
                while (initial.totalCount == 0) {
                    initial = awaitItem()
                }
                assertThat(initial.totalCount).isEqualTo(4)
                assertThat(initial.items).hasSize(4)

                // Filter by Health Connect
                initial.eventSink(SyncHistoryScreen.Event.SelectSourceFilter(SyncSourceId.HEALTH_CONNECT))
                val healthOnly = awaitItem()
                assertThat(healthOnly.items).hasSize(2)
                assertThat(healthOnly.items.map { it.sourceId }).containsExactly(
                    SyncSourceId.HEALTH_CONNECT,
                    SyncSourceId.HEALTH_CONNECT,
                )

                // Combine with Failed outcome filter
                healthOnly.eventSink(SyncHistoryScreen.Event.SelectOutcomeFilter(SyncLogOutcome.FAILED))
                val healthFailed = awaitItem()
                assertThat(healthFailed.items).hasSize(1)
                assertThat(healthFailed.items.single().outcome).isEqualTo(SyncLogOutcome.FAILED)
                assertThat(healthFailed.items.single().explanation).contains("gateway limited uploads")

                healthFailed.eventSink(SyncHistoryScreen.Event.SelectSourceFilter(SyncSourceId.SCREEN_TIME))
                val noMatches = awaitItem()
                assertThat(noMatches.items).isEmpty()
                assertThat(noMatches.totalCount).isEqualTo(4)

                // Reset filters restores full list
                noMatches.eventSink(SyncHistoryScreen.Event.ResetFilters)
                val restored = awaitItem()
                assertThat(restored.selectedSource).isNull()
                assertThat(restored.selectedOutcome).isNull()
                assertThat(restored.items).hasSize(4)

                // Clear history empties the list even with a filter active.
                restored.eventSink(SyncHistoryScreen.Event.SelectSourceFilter(SyncSourceId.SCREEN_TIME))
                val filtered = awaitItem()
                filtered.eventSink(SyncHistoryScreen.Event.ClearHistory)
                var cleared = awaitItem()
                while (cleared.totalCount != 0 || cleared.selectedSource != null) {
                    cleared = awaitItem()
                }
                assertThat(cleared.totalCount).isEqualTo(0)
                assertThat(cleared.items).isEmpty()

                // Navigate back pops screen
                cleared.eventSink(SyncHistoryScreen.Event.NavigateBack)
                navigator.awaitPop()
            }
        }
}
