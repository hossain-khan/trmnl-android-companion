package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.runtime.screen.Screen
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.PairingState
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.BatteryRestrictionChecker
import us.trmnl.companion.core.sync.StaleSyncNotifier
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler
import us.trmnl.companion.core.sync.SyncSource
import us.trmnl.companion.feature.pairing.PairingScreen
import java.time.Instant

class DashboardPresenterTest {
    @Test
    fun `emits registered sources toggles enable state and navigates to pairing`() =
        runTest {
            val navigator = FakeNavigator(DashboardScreen)
            val credentialStore = FakeCredentialStore()
            val syncPrefs = FakeSyncPreferencesRepository()
            val scheduler = FakeSyncScheduler()
            val fakeSource = FakeSyncSource()

            val presenter =
                DashboardPresenter(
                    navigator = navigator,
                    credentialStore = credentialStore,
                    syncPreferences = syncPrefs,
                    syncScheduler = scheduler,
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(),
                    syncSources = setOf(fakeSource),
                )

            presenter.test {
                val state = awaitItem()
                assertThat(state.pairingState).isInstanceOf(PairingState.Unpaired::class.java)
                assertThat(state.sources).hasSize(1)
                assertThat(state.sources.first().displayName).isEqualTo("Health Connect")
                assertThat(state.sources.first().enabled).isFalse()

                state.eventSink(DashboardScreen.Event.ToggleSourceEnabled(SyncSourceId.HEALTH_CONNECT, true))
                var updated = awaitItem()
                if (!updated.sources.first().enabled) {
                    updated = awaitItem()
                }
                assertThat(updated.sources.first().enabled).isTrue()

                updated.eventSink(DashboardScreen.Event.OpenPairing)
                assertThat(navigator.awaitNextScreen()).isEqualTo(PairingScreen())

                updated.eventSink(DashboardScreen.Event.OpenSyncSettings)
                assertThat(navigator.awaitNextScreen()).isEqualTo(SyncSettingsScreen)

                updated.eventSink(DashboardScreen.Event.TriggerSyncNow)
                assertThat(scheduler.immediateSyncCount).isEqualTo(1)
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
    }

    private class FakeSyncPreferencesRepository : SyncPreferencesRepository {
        private val reason = MutableStateFlow<String?>(null)
        private val interval = MutableStateFlow(SyncScheduler.DEFAULT_INTERVAL_MINUTES)
        private val history = MutableStateFlow<List<SyncLogEntry>>(emptyList())
        private val alerts = MutableStateFlow(false)
        private val manualSummary = MutableStateFlow<String?>(null)
        private val onboardingCompleted = MutableStateFlow(false)
        private val meta = MutableStateFlow<Map<SyncSourceId, SourceSyncMetadata>>(emptyMap())

        override val unpairedReason: Flow<String?> = reason
        override val syncIntervalMinutes: Flow<Long> = interval
        override val syncHistory: Flow<List<SyncLogEntry>> = history
        override val staleSyncAlertsEnabled: Flow<Boolean> = alerts
        override val lastManualSyncSummary: Flow<String?> = manualSummary
        override val hasCompletedOnboarding: Flow<Boolean> = onboardingCompleted

        override fun observeAllMetadata(): Flow<Map<SyncSourceId, SourceSyncMetadata>> = meta

        override fun observeConsecutiveFailures(): Flow<Map<SyncSourceId, Int>> = MutableStateFlow(emptyMap())

        override suspend fun setSourceEnabled(
            sourceId: SyncSourceId,
            enabled: Boolean,
        ) {
            meta.value =
                meta.value.toMutableMap().apply {
                    put(sourceId, (get(sourceId) ?: SourceSyncMetadata(sourceId)).copy(enabled = enabled))
                }
        }

        override suspend fun recordSyncSuccess(
            sourceId: SyncSourceId,
            epochMs: Long,
            contentHash: String,
        ) = Unit

        override suspend fun recordSyncError(
            sourceId: SyncSourceId,
            error: String,
        ) = Unit

        override suspend fun setUnpairedReason(reason: String?) {
            this.reason.value = reason
        }

        override suspend fun setSyncIntervalMinutes(minutes: Long) {
            interval.value = minutes
        }

        override suspend fun appendSyncLog(entry: SyncLogEntry) {
            history.value = listOf(entry) + history.value
        }

        override suspend fun clearSyncHistory() {
            history.value = emptyList()
        }

        override suspend fun setStaleSyncAlertsEnabled(enabled: Boolean) {
            alerts.value = enabled
        }

        override suspend fun setLastManualSyncSummary(summary: String?) {
            manualSummary.value = summary
        }

        override suspend fun setOnboardingCompleted(completed: Boolean) {
            onboardingCompleted.value = completed
        }
    }

    private class FakeSyncScheduler : SyncScheduler {
        var immediateSyncCount = 0

        override fun observeManualSyncRunning(): Flow<Boolean> = MutableStateFlow(false)

        override fun schedulePeriodicSync(
            intervalMinutes: Long,
            replace: Boolean,
        ) = Unit

        override fun triggerImmediateSync() {
            immediateSyncCount++
        }

        override fun cancelAll() = Unit
    }

    private class FakeBatteryRestrictionChecker(
        private val restricted: Boolean = false,
    ) : BatteryRestrictionChecker {
        override fun isBackgroundRestricted(): Boolean = restricted
    }

    private class FakeStaleSyncNotifier : StaleSyncNotifier {
        override suspend fun evaluateAndNotify(now: Instant) = Unit

        override fun clearNotification() = Unit
    }

    private class FakeSyncSource : SyncSource {
        override val id: SyncSourceId = SyncSourceId.HEALTH_CONNECT
        override val displayName: String = "Health Connect"
        override val description: String = "Steps & sleep"
        override val defaultIntervalHours: Long = 2L
        override val settingsScreen: Screen = PairingScreen()

        override suspend fun checkStatus(): SourceStatus = SourceStatus.Ready

        override suspend fun collectSnapshot(now: Instant): CollectResult = CollectResult.Skipped("fake")
    }
}
