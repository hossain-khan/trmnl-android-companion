package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncLogReason
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler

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
            val prefs = FakeHistoryPreferencesRepository(sampleEntries)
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

    private class FakeHistoryPreferencesRepository(
        initialHistory: List<SyncLogEntry>,
    ) : SyncPreferencesRepository {
        private val history = MutableStateFlow(initialHistory)

        override val unpairedReason: Flow<String?> = MutableStateFlow(null)
        override val syncIntervalMinutes: Flow<Long> = MutableStateFlow(SyncScheduler.DEFAULT_INTERVAL_MINUTES)
        override val syncHistory: Flow<List<SyncLogEntry>> = history
        override val staleSyncAlertsEnabled: Flow<Boolean> = MutableStateFlow(false)
        override val lastManualSyncSummary: Flow<String?> = MutableStateFlow(null)
        override val lastManualSyncResult: Flow<ManualSyncResult?> = MutableStateFlow(null)
        override val hasCompletedOnboarding: Flow<Boolean> = MutableStateFlow(false)
        override val rateLimitedUntilEpochMs: Flow<Long?> = MutableStateFlow(null)

        override fun observeAllMetadata(): Flow<Map<SyncSourceId, SourceSyncMetadata>> = MutableStateFlow(emptyMap())

        override fun observeConsecutiveFailures(): Flow<Map<SyncSourceId, Int>> = MutableStateFlow(emptyMap())

        override suspend fun setSourceEnabled(
            sourceId: SyncSourceId,
            enabled: Boolean,
        ) = Unit

        override suspend fun recordSyncSuccess(
            sourceId: SyncSourceId,
            epochMs: Long,
            contentHash: String,
        ) = Unit

        override suspend fun recordSyncError(
            sourceId: SyncSourceId,
            error: String,
        ) = Unit

        override suspend fun setUnpairedReason(reason: String?) = Unit

        override suspend fun setSyncIntervalMinutes(minutes: Long) = Unit

        override suspend fun appendSyncLog(entry: SyncLogEntry) {
            history.value = (listOf(entry) + history.value).take(SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES)
        }

        override suspend fun clearSyncHistory() {
            history.value = emptyList()
        }

        override suspend fun resetPairingState() {
            history.value = emptyList()
        }

        override suspend fun setStaleSyncAlertsEnabled(enabled: Boolean) = Unit

        override suspend fun setLastManualSyncSummary(summary: String?) = Unit

        override suspend fun setLastManualSyncResult(result: ManualSyncResult?) = Unit

        override suspend fun clearLastManualSyncResultIfMatching(eventId: Long) = Unit

        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit

        override suspend fun setRateLimitedUntilEpochMs(epochMs: Long?) = Unit
    }
}
