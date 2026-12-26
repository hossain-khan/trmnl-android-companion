package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler
import us.trmnl.companion.feature.pairing.PairingScreen

class OnboardingPresenterTest {
    @Test
    fun `skip marks onboarding completed and resets root to dashboard`() =
        runTest {
            val screen = OnboardingScreen(isReplay = false)
            val navigator = FakeNavigator(screen)
            val prefs = FakeOnboardingPreferencesRepository()
            val presenter = OnboardingPresenter(screen, navigator, prefs)

            presenter.test {
                val state = awaitItem()
                assertThat(state.isReplay).isFalse()

                state.eventSink(OnboardingScreen.Event.Skip)
                val reset = navigator.awaitResetRoot()
                assertThat(reset.newRoot).isEqualTo(DashboardScreen)
                assertThat(prefs.hasCompletedOnboarding.first()).isTrue()
            }
        }

    @Test
    fun `pair display marks onboarding completed resets root to dashboard and opens pairing`() =
        runTest {
            val screen = OnboardingScreen(isReplay = false)
            val navigator = FakeNavigator(screen)
            val prefs = FakeOnboardingPreferencesRepository()
            val presenter = OnboardingPresenter(screen, navigator, prefs)

            presenter.test {
                val state = awaitItem()
                state.eventSink(OnboardingScreen.Event.PairDisplay)

                val reset = navigator.awaitResetRoot()
                assertThat(reset.newRoot).isEqualTo(DashboardScreen)
                assertThat(navigator.awaitNextScreen()).isEqualTo(PairingScreen())
                assertThat(prefs.hasCompletedOnboarding.first()).isTrue()
            }
        }

    @Test
    fun `replay mode pops without mutating onboarding preference`() =
        runTest {
            val screen = OnboardingScreen(isReplay = true)
            val navigator = FakeNavigator(screen)
            val prefs = FakeOnboardingPreferencesRepository()
            val presenter = OnboardingPresenter(screen, navigator, prefs)

            presenter.test {
                val state = awaitItem()
                assertThat(state.isReplay).isTrue()

                state.eventSink(OnboardingScreen.Event.Skip)
                navigator.awaitPop()
                assertThat(prefs.hasCompletedOnboarding.first()).isFalse()
            }
        }

    private class FakeOnboardingPreferencesRepository : SyncPreferencesRepository {
        private val completed = MutableStateFlow(false)

        override val unpairedReason: Flow<String?> = MutableStateFlow(null)
        override val syncIntervalMinutes: Flow<Long> = MutableStateFlow(SyncScheduler.DEFAULT_INTERVAL_MINUTES)
        override val syncHistory: Flow<List<SyncLogEntry>> = MutableStateFlow(emptyList())
        override val staleSyncAlertsEnabled: Flow<Boolean> = MutableStateFlow(false)
        override val lastManualSyncSummary: Flow<String?> = MutableStateFlow(null)
        override val lastManualSyncResult: Flow<ManualSyncResult?> = MutableStateFlow(null)
        override val hasCompletedOnboarding: Flow<Boolean> = completed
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

        override suspend fun appendSyncLog(entry: SyncLogEntry) = Unit

        override suspend fun clearSyncHistory() = Unit

        override suspend fun resetPairingState() = Unit

        override suspend fun setStaleSyncAlertsEnabled(enabled: Boolean) = Unit

        override suspend fun setLastManualSyncSummary(summary: String?) = Unit

        override suspend fun setLastManualSyncResult(result: ManualSyncResult?) = Unit

        override suspend fun clearLastManualSyncResultIfMatching(eventId: Long) = Unit

        override suspend fun setOnboardingCompleted(completed: Boolean) {
            this.completed.value = completed
        }

        override suspend fun setRateLimitedUntilEpochMs(epochMs: Long?) = Unit
    }
}
