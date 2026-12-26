package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.BatteryRestrictionChecker
import us.trmnl.companion.core.sync.StaleSyncNotifier
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler
import java.time.Instant

class SyncSettingsPresenterTest {
    @Test
    fun `rapid interval taps converge to last selection and recomposition never reschedules`() =
        runTest {
            val credentials = PairingCredentials("dev-1", "tok-1", "https://companion.trmnl.us/", 1_000L)
            val credentialStore = FakeCredentialStore().apply { save(credentials) }
            val prefs = FakeSyncPreferencesRepository()
            val scheduler = FakeSyncScheduler()
            val batteryChecker = FakeBatteryRestrictionChecker(restricted = false)

            val presenter =
                SyncSettingsPresenter(
                    navigator = FakeNavigator(SyncSettingsScreen),
                    credentialStore = credentialStore,
                    syncPreferences = prefs,
                    syncScheduler = scheduler,
                    batteryRestrictionChecker = batteryChecker,
                    staleSyncNotifier = FakeStaleSyncNotifier(),
                )

            presenter.test {
                testScheduler.advanceUntilIdle()
                val initial = expectMostRecentItem()
                assertThat(initial.syncIntervalMinutes).isEqualTo(SyncScheduler.DEFAULT_INTERVAL_MINUTES)

                // Rapidly tap 30m -> 3h -> 6h; only the last selection should persist & schedule
                initial.eventSink(SyncSettingsScreen.Event.SelectSyncInterval(30L))
                initial.eventSink(SyncSettingsScreen.Event.SelectSyncInterval(180L))
                initial.eventSink(SyncSettingsScreen.Event.SelectSyncInterval(360L))
                testScheduler.advanceUntilIdle()

                val settled = expectMostRecentItem()
                assertThat(settled.syncIntervalMinutes).isEqualTo(360L)
                assertThat(scheduler.scheduledIntervals.last()).isEqualTo(360L)
                val schedulesAfterSelection = scheduler.scheduledIntervals.size

                // Recomposition from RefreshBackgroundStatus must never reschedule periodic work
                batteryChecker.restricted = true
                settled.eventSink(SyncSettingsScreen.Event.RefreshBackgroundStatus)
                testScheduler.advanceUntilIdle()
                val restricted = expectMostRecentItem()
                assertThat(restricted.isBackgroundRestricted).isTrue()
                assertThat(scheduler.scheduledIntervals).hasSize(schedulesAfterSelection)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `toggling stale sync alerts off clears existing notification`() =
        runTest {
            val prefs = FakeSyncPreferencesRepository()
            val notifier = FakeStaleSyncNotifier()

            val presenter =
                SyncSettingsPresenter(
                    navigator = FakeNavigator(SyncSettingsScreen),
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = prefs,
                    syncScheduler = FakeSyncScheduler(),
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(restricted = false),
                    staleSyncNotifier = notifier,
                )

            presenter.test {
                val initial = awaitItem()
                assertThat(initial.staleSyncAlertsEnabled).isFalse()

                initial.eventSink(SyncSettingsScreen.Event.ToggleStaleSyncAlerts(true))
                val enabled = awaitItem()
                assertThat(enabled.staleSyncAlertsEnabled).isTrue()
                assertThat(notifier.clearCount).isEqualTo(0)

                enabled.eventSink(SyncSettingsScreen.Event.ToggleStaleSyncAlerts(false))
                val disabled = awaitItem()
                assertThat(disabled.staleSyncAlertsEnabled).isFalse()
                assertThat(notifier.clearCount).isEqualTo(1)

                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `clear history updates rows only after repository clear completes and preserves newer events`() =
        runTest {
            val clearGate = CompletableDeferred<Unit>()
            val initialEntry =
                SyncLogEntry(
                    timestampEpochMs = 1_000L,
                    sourceId = SyncSourceId.SCREEN_TIME,
                    outcome = SyncLogOutcome.SENT,
                    byteSize = 320,
                    isManual = true,
                )
            val prefs = FakeSyncPreferencesRepository(initialHistory = listOf(initialEntry), clearGate = clearGate)

            val presenter =
                SyncSettingsPresenter(
                    navigator = FakeNavigator(SyncSettingsScreen),
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = prefs,
                    syncScheduler = FakeSyncScheduler(),
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(restricted = false),
                    staleSyncNotifier = FakeStaleSyncNotifier(),
                )

            presenter.test {
                testScheduler.advanceUntilIdle()
                val initial = expectMostRecentItem()
                assertThat(initial.recentHistory).hasSize(1)

                // Clear is in flight; rows remain until the repository write succeeds
                initial.eventSink(SyncSettingsScreen.Event.ClearHistory)
                testScheduler.advanceUntilIdle()
                expectNoEvents()

                // Complete clear -> history becomes empty
                clearGate.complete(Unit)
                val cleared = awaitItem()
                assertThat(cleared.recentHistory).isEmpty()
                assertThat(cleared.totalHistoryCount).isEqualTo(0)

                // A new event arriving after clear appears immediately
                prefs.appendSyncLog(initialEntry.copy(timestampEpochMs = 2_000L))
                val updated = awaitItem()
                assertThat(updated.recentHistory).hasSize(1)
                assertThat(updated.totalHistoryCount).isEqualTo(1)

                cancelAndIgnoreRemainingEvents()
            }
        }

    private class FakeCredentialStore : CredentialStore {
        private val flow = MutableStateFlow<PairingCredentials?>(null)
        override val credentials: Flow<PairingCredentials?> = flow

        override suspend fun save(credentials: PairingCredentials) {
            flow.value = credentials
        }

        override suspend fun clear() {
            flow.value = null
        }

        override suspend fun clearIfMatching(expected: PairingCredentials): Boolean {
            if (flow.value == expected) {
                flow.value = null
                return true
            }
            return false
        }
    }

    private class FakeSyncPreferencesRepository(
        initialHistory: List<SyncLogEntry> = emptyList(),
        private val clearGate: CompletableDeferred<Unit>? = null,
    ) : SyncPreferencesRepository {
        private val interval = MutableStateFlow(SyncScheduler.DEFAULT_INTERVAL_MINUTES)
        private val history = MutableStateFlow(initialHistory)
        private val alerts = MutableStateFlow(false)

        override val unpairedReason: Flow<String?> = MutableStateFlow(null)
        override val syncIntervalMinutes: Flow<Long> = interval
        override val syncHistory: Flow<List<SyncLogEntry>> = history
        override val staleSyncAlertsEnabled: Flow<Boolean> = alerts
        override val lastManualSyncResult: Flow<ManualSyncResult?> = MutableStateFlow(null)
        override val hasCompletedOnboarding: Flow<Boolean> = MutableStateFlow(true)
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

        override suspend fun setSyncIntervalMinutes(minutes: Long) {
            interval.value = minutes
        }

        override suspend fun appendSyncLog(entry: SyncLogEntry) {
            history.value = listOf(entry) + history.value
        }

        override suspend fun clearSyncHistory() {
            clearGate?.await()
            history.value = emptyList()
        }

        override suspend fun resetPairingState() {
            history.value = emptyList()
        }

        override suspend fun setStaleSyncAlertsEnabled(enabled: Boolean) {
            alerts.value = enabled
        }

        override suspend fun setLastManualSyncResult(result: ManualSyncResult?) = Unit

        override suspend fun acknowledgeManualSyncAnimation(eventId: Long) = Unit

        override suspend fun clearLastManualSyncResultIfMatching(eventId: Long) = Unit

        override suspend fun setOnboardingCompleted(completed: Boolean) = Unit

        override suspend fun setRateLimitedUntilEpochMs(epochMs: Long?) = Unit
    }

    private class FakeSyncScheduler : SyncScheduler {
        val scheduledIntervals = mutableListOf<Long>()

        override fun observeManualSyncRunning(): Flow<Boolean> = MutableStateFlow(false)

        override fun observeDelayedRetryActive(): Flow<Boolean> = MutableStateFlow(false)

        override fun schedulePeriodicSync(
            intervalMinutes: Long,
            replace: Boolean,
        ) {
            scheduledIntervals += intervalMinutes
        }

        override fun triggerImmediateSync() = Unit

        override fun scheduleDelayedRetry(
            delaySeconds: Long,
            isManual: Boolean,
        ) = Unit

        override fun cancelAll() = Unit
    }

    private class FakeBatteryRestrictionChecker(
        var restricted: Boolean,
    ) : BatteryRestrictionChecker {
        override fun isBackgroundRestricted(): Boolean = restricted
    }

    private class FakeStaleSyncNotifier : StaleSyncNotifier {
        var clearCount = 0

        override suspend fun evaluateAndNotify(now: Instant) = Unit

        override fun clearNotification() {
            clearCount++
        }
    }
}
