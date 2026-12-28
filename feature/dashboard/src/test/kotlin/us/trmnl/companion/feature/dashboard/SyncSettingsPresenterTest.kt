package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.security.FakeCredentialStore
import us.trmnl.companion.core.sync.FakeStaleSyncNotifier
import us.trmnl.companion.core.sync.FakeSyncPreferencesRepository
import us.trmnl.companion.core.sync.FakeSyncScheduler
import us.trmnl.companion.core.sync.SyncScheduler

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
                assertThat(scheduler.periodicRequests.last()).isEqualTo(FakeSyncScheduler.PeriodicRequest(360L, replace = true))
                val schedulesAfterSelection = scheduler.periodicRequests.size

                // Recomposition from RefreshBackgroundStatus must never reschedule periodic work
                batteryChecker.restricted = true
                settled.eventSink(SyncSettingsScreen.Event.RefreshBackgroundStatus)
                testScheduler.advanceUntilIdle()
                val restricted = expectMostRecentItem()
                assertThat(restricted.isBackgroundRestricted).isTrue()
                assertThat(scheduler.periodicRequests).hasSize(schedulesAfterSelection)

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
            val prefs = FakeSyncPreferencesRepository(initialHistory = listOf(initialEntry), beforeClearHistory = { clearGate.await() })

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

    @Test
    fun `navigation events open About, Sync History, and pop on back`() =
        runTest {
            val navigator = FakeNavigator(SyncSettingsScreen)
            val presenter =
                SyncSettingsPresenter(
                    navigator = navigator,
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = FakeSyncScheduler(),
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(restricted = false),
                    staleSyncNotifier = FakeStaleSyncNotifier(),
                )

            presenter.test {
                val state = awaitItem()

                state.eventSink(SyncSettingsScreen.Event.OpenAboutApp)
                assertThat(navigator.awaitNextScreen()).isEqualTo(us.trmnl.companion.feature.privacy.AboutAppScreen)

                state.eventSink(SyncSettingsScreen.Event.OpenSyncHistory)
                assertThat(navigator.awaitNextScreen()).isEqualTo(SyncHistoryScreen)

                state.eventSink(SyncSettingsScreen.Event.NavigateBack)
                navigator.awaitPop()

                cancelAndIgnoreRemainingEvents()
            }
        }
}
