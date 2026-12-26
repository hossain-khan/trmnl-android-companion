package us.trmnl.companion.feature.dashboard

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.runtime.screen.Screen
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.ManualSyncResultKind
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
import us.trmnl.companion.core.ui.components.DisplaySyncFeedback
import us.trmnl.companion.feature.pairing.PairingConfirmation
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
                    pairingConfirmation = PairingConfirmation(),
                )

            presenter.test {
                var state = awaitItem()
                while (state.sources.first().status != SourceStatus.Ready ||
                    state.primaryAction != DashboardScreen.PrimaryAction.PAIR_DISPLAY
                ) {
                    state = awaitItem()
                }
                assertThat(state.pairingState).isInstanceOf(PairingState.Unpaired::class.java)
                assertThat(state.sources).hasSize(1)
                assertThat(state.sources.first().displayName).isEqualTo("Health Connect")
                assertThat(state.sources.first().enabled).isFalse()

                state.eventSink(DashboardScreen.Event.ToggleSourceEnabled(SyncSourceId.HEALTH_CONNECT, true))
                var updated = awaitItem()
                while (!updated.sources.first().enabled || updated.syncMessage == null) {
                    updated = awaitItem()
                }
                assertThat(updated.sources.first().enabled).isTrue()
                assertThat(updated.syncMessage)
                    .isEqualTo("Health Connect sync enabled - pair a display to start syncing.")

                updated.eventSink(DashboardScreen.Event.OpenPairing)
                assertThat(navigator.awaitNextScreen()).isEqualTo(PairingScreen())

                updated.eventSink(DashboardScreen.Event.OpenSyncSettings)
                assertThat(navigator.awaitNextScreen()).isEqualTo(SyncSettingsScreen)

                assertThat(scheduler.immediateSyncCount).isEqualTo(0)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `toggling on source with permission required redirects to settings without enabling`() =
        runTest {
            val navigator = FakeNavigator(DashboardScreen)
            val syncPrefs = FakeSyncPreferencesRepository()
            val fakeSource = FakeSyncSource(status = SourceStatus.PermissionRequired)

            val presenter =
                DashboardPresenter(
                    navigator = navigator,
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = syncPrefs,
                    syncScheduler = FakeSyncScheduler(),
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(),
                    syncSources = setOf(fakeSource),
                    pairingConfirmation = PairingConfirmation(),
                )

            presenter.test {
                var state = awaitItem()
                while (state.sources.first().status == null) {
                    state = awaitItem()
                }
                assertThat(state.sources.first().status).isEqualTo(SourceStatus.PermissionRequired)
                assertThat(state.sources.first().enabled).isFalse()

                state.eventSink(DashboardScreen.Event.ToggleSourceEnabled(SyncSourceId.HEALTH_CONNECT, true))
                assertThat(navigator.awaitNextScreen()).isEqualTo(fakeSource.settingsScreen)
                assertThat(state.sources.first().enabled).isFalse()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `toggling off previously enabled source with permission required still disables it`() =
        runTest {
            val navigator = FakeNavigator(DashboardScreen)
            val syncPrefs = FakeSyncPreferencesRepository()
            syncPrefs.setSourceEnabled(SyncSourceId.HEALTH_CONNECT, true)
            val fakeSource = FakeSyncSource(status = SourceStatus.PermissionRequired)

            val presenter =
                DashboardPresenter(
                    navigator = navigator,
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = syncPrefs,
                    syncScheduler = FakeSyncScheduler(),
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(),
                    syncSources = setOf(fakeSource),
                    pairingConfirmation = PairingConfirmation(),
                )

            presenter.test {
                var state = awaitItem()
                while (!state.sources.first().enabled) {
                    state = awaitItem()
                }
                assertThat(state.sources.first().enabled).isTrue()

                state.eventSink(DashboardScreen.Event.ToggleSourceEnabled(SyncSourceId.HEALTH_CONNECT, false))
                var updated = awaitItem()
                while (updated.sources.first().enabled || updated.syncMessage == null) {
                    updated = awaitItem()
                }
                assertThat(updated.sources.first().enabled).isFalse()
                assertThat(updated.syncMessage).isEqualTo("Health Connect sync turned off.")
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `toggling paired ready and foreground-only sources emits tailored snackbar messages`() =
        runTest {
            val navigator = FakeNavigator(DashboardScreen)
            val credentialStore = FakeCredentialStore()
            credentialStore.save(
                PairingCredentials(
                    deviceId = "dev-1",
                    ingestToken = "tok-1",
                    baseUrl = "https://companion.trmnl.us/",
                    pairedAtEpochMs = 1_000L,
                ),
            )
            val syncPrefs = FakeSyncPreferencesRepository()
            val readySource =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    displayName = "Screen Time",
                    status = SourceStatus.Ready,
                )
            val fgSource =
                FakeSyncSource(
                    id = SyncSourceId.HEALTH_CONNECT,
                    displayName = "Health Connect",
                    status = SourceStatus.BackgroundPermissionMissing,
                )

            val presenter =
                DashboardPresenter(
                    navigator = navigator,
                    credentialStore = credentialStore,
                    syncPreferences = syncPrefs,
                    syncScheduler = FakeSyncScheduler(),
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(),
                    syncSources = setOf(readySource, fgSource),
                    pairingConfirmation = PairingConfirmation(),
                )

            presenter.test {
                var state = awaitItem()
                while (state.pairingState !is PairingState.Paired ||
                    state.sources.any { it.status == null }
                ) {
                    state = awaitItem()
                }

                state.eventSink(DashboardScreen.Event.ToggleSourceEnabled(SyncSourceId.SCREEN_TIME, true))
                var afterReadyOn = awaitItem()
                if (afterReadyOn.syncMessage == null) {
                    afterReadyOn = awaitItem()
                }
                assertThat(afterReadyOn.syncMessage)
                    .isEqualTo("Screen Time sync enabled - will sync automatically.")

                afterReadyOn.eventSink(DashboardScreen.Event.ToggleSourceEnabled(SyncSourceId.HEALTH_CONNECT, true))
                var afterFgOn = awaitItem()
                if (afterFgOn.syncMessage == afterReadyOn.syncMessage) {
                    afterFgOn = awaitItem()
                }
                assertThat(afterFgOn.syncMessage)
                    .isEqualTo("Health Connect sync enabled - syncs when app is open.")

                afterFgOn.eventSink(DashboardScreen.Event.DismissSyncMessage(null))
                val cleared = awaitItem()
                assertThat(cleared.syncMessage).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `surfaces e-paper sync feedback for matching pairing and ignores stale results after re-pair`() =
        runTest {
            val navigator = FakeNavigator(DashboardScreen)
            val credentialStore = FakeCredentialStore()
            credentialStore.save(
                PairingCredentials(
                    deviceId = "dev-1",
                    ingestToken = "tok-1",
                    baseUrl = "https://companion.trmnl.us/",
                    pairedAtEpochMs = 1_000L,
                ),
            )
            val syncPrefs = FakeSyncPreferencesRepository()
            val presenter =
                DashboardPresenter(
                    navigator = navigator,
                    credentialStore = credentialStore,
                    syncPreferences = syncPrefs,
                    syncScheduler = FakeSyncScheduler(),
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(),
                    syncSources = setOf(FakeSyncSource(status = SourceStatus.Ready)),
                    pairingConfirmation = PairingConfirmation(),
                )

            presenter.test {
                var state = awaitItem()
                while (state.pairingState !is PairingState.Paired) {
                    state = awaitItem()
                }
                assertThat(state.displaySyncFeedback).isEqualTo(DisplaySyncFeedback.Idle)

                // Matching SENT result drives e-paper sweep feedback
                syncPrefs.setLastManualSyncResult(
                    ManualSyncResult(
                        eventId = 10L,
                        deviceId = "dev-1",
                        kind = ManualSyncResultKind.SENT,
                        message = "Synced with TRMNL plugin",
                    ),
                )
                val sentState = awaitItem()
                assertThat(sentState.displaySyncFeedback).isEqualTo(DisplaySyncFeedback.Sent(10L))
                assertThat(sentState.syncMessage).isEqualTo("Synced with TRMNL plugin")

                // Acknowledging an older event ID must leave a newer result intact
                sentState.eventSink(DashboardScreen.Event.AcknowledgeSyncFeedback(9L))
                expectNoEvents()

                // Acknowledging the matching event ID clears one-shot feedback so it will not replay
                sentState.eventSink(DashboardScreen.Event.AcknowledgeSyncFeedback(10L))
                val settled = awaitItem()
                assertThat(settled.displaySyncFeedback).isEqualTo(DisplaySyncFeedback.Idle)
                assertThat(settled.syncMessage).isEqualTo("Synced with TRMNL plugin")
                settled.eventSink(DashboardScreen.Event.DismissSyncMessage(10L))
                assertThat(awaitItem().syncMessage).isNull()

                // Stale result from another pairing is ignored
                syncPrefs.setLastManualSyncResult(
                    ManualSyncResult(
                        eventId = 11L,
                        deviceId = "dev-old",
                        kind = ManualSyncResultKind.SENT,
                        message = "Synced with TRMNL plugin",
                    ),
                )
                // Failure result never triggers success animation and clears cleanly on dismiss
                syncPrefs.setLastManualSyncResult(
                    ManualSyncResult(
                        eventId = 12L,
                        deviceId = "dev-1",
                        kind = ManualSyncResultKind.FAILED,
                        message = "Sync finished with an error. Check source details.",
                    ),
                )
                val failedState = awaitItem()
                assertThat(failedState.displaySyncFeedback).isEqualTo(DisplaySyncFeedback.Idle)
                assertThat(failedState.syncMessage).contains("error")
                failedState.eventSink(DashboardScreen.Event.DismissSyncMessage(12L))
                val dismissedFailedState = awaitItem()
                assertThat(dismissedFailedState.syncMessage).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `guides a paired user from source setup to first sync and keeps progress after clearing history`() =
        runTest {
            val navigator = FakeNavigator(DashboardScreen)
            val credentials = PairingCredentials("dev-1", "token", "https://companion.trmnl.us/", 1_000L)
            val credentialStore = FakeCredentialStore().apply { save(credentials) }
            val syncPrefs = FakeSyncPreferencesRepository()
            val scheduler = FakeSyncScheduler()
            val health = FakeSyncSource(status = SourceStatus.BackgroundPermissionMissing)
            val screenTime = FakeSyncSource(id = SyncSourceId.SCREEN_TIME, status = SourceStatus.PermissionRequired)
            val presenter =
                DashboardPresenter(
                    navigator = navigator,
                    credentialStore = credentialStore,
                    syncPreferences = syncPrefs,
                    syncScheduler = scheduler,
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(),
                    syncSources = setOf(health, screenTime),
                    pairingConfirmation = PairingConfirmation(),
                )

            presenter.test {
                var state = awaitItem()
                while (state.primaryAction != DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES) {
                    state = awaitItem()
                }
                assertThat(state.sources.none { it.enabled }).isTrue()
                assertThat(scheduler.immediateSyncCount).isEqualTo(0)

                syncPrefs.setSourceEnabled(SyncSourceId.SCREEN_TIME, true)
                do {
                    state = awaitItem()
                } while (state.primaryAction != DashboardScreen.PrimaryAction.FINISH_SETUP)
                state.eventSink(DashboardScreen.Event.RunPrimaryAction)
                assertThat(navigator.awaitNextScreen()).isEqualTo(screenTime.settingsScreen)

                syncPrefs.setSourceEnabled(SyncSourceId.HEALTH_CONNECT, true)
                do {
                    state = awaitItem()
                } while (state.primaryAction != DashboardScreen.PrimaryAction.SEND_FIRST_SUMMARY)
                state.eventSink(DashboardScreen.Event.RunPrimaryAction)
                do {
                    state = awaitItem()
                } while (state.primaryAction != DashboardScreen.PrimaryAction.SYNCING)
                assertThat(scheduler.immediateSyncCount).isEqualTo(1)

                scheduler.retryActive.value = true
                scheduler.running.value = false
                do {
                    state = awaitItem()
                } while (state.primaryAction != DashboardScreen.PrimaryAction.RETRY_PENDING)

                syncPrefs.recordSyncError(SyncSourceId.HEALTH_CONNECT, "Temporary failure")
                scheduler.retryActive.value = false
                do {
                    state = awaitItem()
                } while (state.primaryAction != DashboardScreen.PrimaryAction.RETRY_SYNC)

                syncPrefs.recordSyncSuccess(SyncSourceId.HEALTH_CONNECT, 2_000L, "hash")
                do {
                    state = awaitItem()
                } while (state.primaryAction != DashboardScreen.PrimaryAction.SYNC_NOW)
                syncPrefs.clearSyncHistory()
                expectNoEvents()

                credentialStore.clear()
                syncPrefs.resetPairingState()
                do {
                    state = awaitItem()
                } while (state.primaryAction != DashboardScreen.PrimaryAction.PAIR_DISPLAY)
                credentialStore.save(credentials.copy(deviceId = "dev-2"))
                do {
                    state = awaitItem()
                } while (state.primaryAction != DashboardScreen.PrimaryAction.SEND_FIRST_SUMMARY)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `only a fresh confirmation for the active pairing is offered once`() =
        runTest {
            val credentials = PairingCredentials("dev-1", "token", "https://companion.trmnl.us/", 1_000L)
            val store = FakeCredentialStore().apply { save(credentials) }
            val confirmation = PairingConfirmation()
            val presenter =
                DashboardPresenter(
                    navigator = FakeNavigator(DashboardScreen),
                    credentialStore = store,
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = FakeSyncScheduler(),
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(),
                    syncSources = setOf(FakeSyncSource()),
                    pairingConfirmation = confirmation,
                )

            presenter.test {
                var state = awaitItem()
                while (state.primaryAction != DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES) {
                    state = awaitItem()
                }
                assertThat(state.pairingConfirmation).isNull()

                confirmation.publish(PairingConfirmation.Receipt("dev-1", 999L))
                store.save(credentials.copy(pairedAtEpochMs = 2_000L))
                do {
                    state = awaitItem()
                } while ((state.pairingState as? PairingState.Paired)?.pairedAtEpochMs != 2_000L)
                assertThat(state.pairingConfirmation).isNull()

                val receipt = PairingConfirmation.Receipt("dev-1", 2_000L)
                confirmation.publish(receipt)
                var connected = awaitItem()
                while (connected.pairingConfirmation == null) {
                    connected = awaitItem()
                }
                assertThat(connected.pairingConfirmation).isEqualTo(receipt)
                assertThat(connected.primaryAction).isEqualTo(DashboardScreen.PrimaryAction.CHOOSE_DATA_SOURCES)
                connected.eventSink(DashboardScreen.Event.AcknowledgePairing(receipt))
                assertThat(awaitItem().pairingConfirmation).isNull()
                assertThat(confirmation.pending.value).isNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `first sync uses retained success from a disabled source`() {
        val eligible =
            DashboardScreen.SourceItem(
                id = SyncSourceId.SCREEN_TIME,
                displayName = "Screen Time",
                description = "",
                status = SourceStatus.Ready,
                enabled = true,
                lastSyncLabel = null,
                lastError = null,
                settingsScreen = SyncSettingsScreen,
            )
        val metadata = SourceSyncMetadata(SyncSourceId.HEALTH_CONNECT, enabled = false, lastSyncEpochMs = 2_000L)

        assertThat(
            dashboardPrimaryAction(
                pairingResolved = true,
                isPaired = true,
                manualSyncRunning = false,
                retryPending = false,
                metadata = mapOf(metadata.sourceId to metadata),
                sources = listOf(eligible),
            ),
        ).isEqualTo(DashboardScreen.PrimaryAction.SYNC_NOW)
    }

    @Test
    fun `unresolved source shows checking without warning and retains valid status across refreshes`() =
        runTest {
            val navigator = FakeNavigator(DashboardScreen)
            val syncPrefs = FakeSyncPreferencesRepository()
            val firstCheck = CompletableDeferred<SourceStatus>()
            val secondCheck = CompletableDeferred<SourceStatus>()
            val thirdCheck = CompletableDeferred<SourceStatus>()
            var checkCount = 0
            val delayedSource =
                FakeSyncSource(
                    statusProvider = {
                        when (checkCount++) {
                            0 -> firstCheck.await()
                            1 -> secondCheck.await()
                            else -> thirdCheck.await()
                        }
                    },
                )
            val presenter =
                DashboardPresenter(
                    navigator = navigator,
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = syncPrefs,
                    syncScheduler = FakeSyncScheduler(),
                    batteryRestrictionChecker = FakeBatteryRestrictionChecker(),
                    syncSources = setOf(delayedSource),
                    pairingConfirmation = PairingConfirmation(),
                )

            presenter.test {
                // Before initial status resolves, source status is null ("Checking…") and enabling is ignored
                val initial = awaitItem()
                assertThat(initial.sources.single().status).isNull()
                initial.eventSink(DashboardScreen.Event.ToggleSourceEnabled(SyncSourceId.HEALTH_CONNECT, true))
                assertThat(initial.sources.single().enabled).isFalse()

                // First check resolves to Ready; drain initial flow hydration before testing refresh
                firstCheck.complete(SourceStatus.Ready)
                testScheduler.advanceUntilIdle()
                val ready = expectMostRecentItem()
                assertThat(ready.sources.single().status).isEqualTo(SourceStatus.Ready)
                assertThat(ready.isMetadataResolved).isTrue()

                // Resuming triggers a second check; valid Ready status is retained (never drops to null)
                ready.eventSink(DashboardScreen.Event.RefreshStatuses)
                testScheduler.advanceUntilIdle()
                assertThat(checkCount).isEqualTo(2)

                // Permission is revoked on the second check -> status updates to PermissionRequired
                secondCheck.complete(SourceStatus.PermissionRequired)
                var revoked = awaitItem()
                while (revoked.sources.single().status != SourceStatus.PermissionRequired) {
                    assertThat(revoked.sources.single().status).isEqualTo(SourceStatus.Ready)
                    revoked = awaitItem()
                }

                // Denied toggle opens settings without enabling the source
                revoked.eventSink(DashboardScreen.Event.ToggleSourceEnabled(SyncSourceId.HEALTH_CONNECT, true))
                assertThat(navigator.awaitNextScreen()).isEqualTo(delayedSource.settingsScreen)
                assertThat(revoked.sources.single().enabled).isFalse()

                // Resuming again after granting permission retains PermissionRequired until Ready resolves
                revoked.eventSink(DashboardScreen.Event.RefreshStatuses)
                testScheduler.advanceUntilIdle()
                assertThat(checkCount).isEqualTo(3)
                thirdCheck.complete(SourceStatus.Ready)
                var restored = awaitItem()
                while (restored.sources.single().status != SourceStatus.Ready) {
                    assertThat(restored.sources.single().status).isEqualTo(SourceStatus.PermissionRequired)
                    restored = awaitItem()
                }

                restored.eventSink(DashboardScreen.Event.ToggleSourceEnabled(SyncSourceId.HEALTH_CONNECT, true))
                var enabled = awaitItem()
                while (!enabled.sources.single().enabled) {
                    enabled = awaitItem()
                }
                assertThat(enabled.sources.single().enabled).isTrue()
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

    private class FakeSyncPreferencesRepository : SyncPreferencesRepository {
        private val reason = MutableStateFlow<String?>(null)
        private val interval = MutableStateFlow(SyncScheduler.DEFAULT_INTERVAL_MINUTES)
        private val history = MutableStateFlow<List<SyncLogEntry>>(emptyList())
        private val alerts = MutableStateFlow(false)
        private val manualResult = MutableStateFlow<ManualSyncResult?>(null)
        private val onboardingCompleted = MutableStateFlow(false)
        private val meta = MutableStateFlow<Map<SyncSourceId, SourceSyncMetadata>>(emptyMap())

        override val unpairedReason: Flow<String?> = reason
        override val syncIntervalMinutes: Flow<Long> = interval
        override val syncHistory: Flow<List<SyncLogEntry>> = history
        override val staleSyncAlertsEnabled: Flow<Boolean> = alerts
        override val lastManualSyncResult: Flow<ManualSyncResult?> = manualResult
        override val hasCompletedOnboarding: Flow<Boolean> = onboardingCompleted
        override val rateLimitedUntilEpochMs: Flow<Long?> = MutableStateFlow(null)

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
        ) {
            val previous = meta.value[sourceId] ?: SourceSyncMetadata(sourceId)
            meta.value += sourceId to previous.copy(lastSyncEpochMs = epochMs, lastError = null)
        }

        override suspend fun recordSyncError(
            sourceId: SyncSourceId,
            error: String,
        ) {
            val previous = meta.value[sourceId] ?: SourceSyncMetadata(sourceId)
            meta.value += sourceId to previous.copy(lastError = error)
        }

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
            manualResult.value = null
        }

        override suspend fun resetPairingState() {
            history.value = emptyList()
            manualResult.value = null
            meta.value = meta.value.mapValues { (id, data) -> SourceSyncMetadata(id, enabled = data.enabled) }
        }

        override suspend fun setStaleSyncAlertsEnabled(enabled: Boolean) {
            alerts.value = enabled
        }

        override suspend fun setLastManualSyncResult(result: ManualSyncResult?) {
            manualResult.value = result
        }

        override suspend fun acknowledgeManualSyncAnimation(eventId: Long) {
            val result = manualResult.value
            if (result != null && result.eventId == eventId) {
                manualResult.value = result.copy(animationAcknowledged = true)
            }
        }

        override suspend fun clearLastManualSyncResultIfMatching(eventId: Long) {
            if (manualResult.value?.eventId == eventId) {
                manualResult.value = null
            }
        }

        override suspend fun setOnboardingCompleted(completed: Boolean) {
            onboardingCompleted.value = completed
        }

        override suspend fun setRateLimitedUntilEpochMs(epochMs: Long?) = Unit
    }

    private class FakeSyncScheduler : SyncScheduler {
        var immediateSyncCount = 0

        val running = MutableStateFlow(false)
        val retryActive = MutableStateFlow(false)

        override fun observeManualSyncRunning(): Flow<Boolean> = running

        override fun observeDelayedRetryActive(): Flow<Boolean> = retryActive

        override fun schedulePeriodicSync(
            intervalMinutes: Long,
            replace: Boolean,
        ) = Unit

        override fun triggerImmediateSync() {
            immediateSyncCount++
            running.value = true
        }

        override fun scheduleDelayedRetry(
            delaySeconds: Long,
            isManual: Boolean,
        ) = Unit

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

    private class FakeSyncSource(
        override val id: SyncSourceId = SyncSourceId.HEALTH_CONNECT,
        override val displayName: String = "Health Connect",
        private val status: SourceStatus = SourceStatus.Ready,
        private val statusProvider: (suspend () -> SourceStatus)? = null,
    ) : SyncSource {
        override val description: String = "Steps & sleep"
        override val defaultIntervalHours: Long = 2L
        override val settingsScreen: Screen = PairingScreen()

        override suspend fun checkStatus(): SourceStatus = statusProvider?.invoke() ?: status

        override suspend fun collectSnapshot(now: Instant): CollectResult = CollectResult.Skipped("fake")
    }
}
