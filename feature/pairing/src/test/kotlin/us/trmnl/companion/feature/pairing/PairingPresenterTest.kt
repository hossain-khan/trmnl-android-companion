package us.trmnl.companion.feature.pairing

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.runtime.screen.Screen
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.PairingNetworkPolicy
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.network.CompanionApiClient
import us.trmnl.companion.core.network.PairApiResult
import us.trmnl.companion.core.network.SyncApiResult
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler

class PairingPresenterTest {
    @Test
    fun `qr scan populates code and custom api url requires consent before submitting pairing`() =
        runTest {
            val navigator = FakeNavigator(PairingScreen())
            val store = FakeCredentialStore()
            val prefs = FakeSyncPreferencesRepository()
            val scheduler = FakeSyncScheduler()
            val confirmation = PairingConfirmation()
            val api =
                FakeCompanionApiClient(
                    pairResult = PairApiResult.Success(deviceId = "dev-99", ingestToken = "tc_live_xyz"),
                )
            val presenter =
                PairingPresenter(
                    screen = PairingScreen(),
                    navigator = navigator,
                    apiClient = api,
                    credentialStore = store,
                    syncPreferences = prefs,
                    syncScheduler = scheduler,
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = confirmation,
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                )

            presenter.test {
                val initial = awaitItem()
                assertThat(initial.serverUrl).isEqualTo(CompanionDefaults.DEFAULT_BASE_URL)

                initial.eventSink(
                    PairingScreen.Event.QrCodeScanned(
                        "trmnlcompanion://pair?code=k7m9p2qr&api=https%3A%2F%2Fcustom.trmnl.us",
                    ),
                )
                var scanned = awaitItem()
                while (scanned.pairingCode.isEmpty()) {
                    scanned = awaitItem()
                }
                assertThat(scanned.pairingCode).isEqualTo("K7M9-P2QR")
                assertThat(scanned.serverUrl).isEqualTo("https://custom.trmnl.us/")

                scanned.eventSink(PairingScreen.Event.SubmitPairing)
                val awaitingConsent = awaitItem()
                assertThat(awaitingConsent.pendingCustomServerUrl).isEqualTo("https://custom.trmnl.us/")
                assertThat(api.pairCallCount).isEqualTo(0)

                awaitingConsent.eventSink(PairingScreen.Event.ConfirmCustomServerPairing)
                navigator.awaitPop()
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(api.pairCallCount).isEqualTo(1)
            val saved = store.credentials.first()
            assertThat(saved?.deviceId).isEqualTo("dev-99")
            assertThat(saved?.ingestToken).isEqualTo("tc_live_xyz")
            assertThat(saved?.baseUrl).isEqualTo("https://custom.trmnl.us/")
            assertThat(scheduler.cancelled).isTrue()
            assertThat(scheduler.periodicSchedules).isEqualTo(1)
            val receipt = PairingConfirmation.Receipt("dev-99", checkNotNull(saved).pairedAtEpochMs)
            assertThat(confirmation.pending.value).isEqualTo(receipt)
            assertThat(confirmation.consume(receipt)).isTrue()
            assertThat(confirmation.consume(receipt)).isFalse()
        }

    @Test
    fun `canceling custom server consent sends no request and preserves existing pairing`() =
        runTest {
            val navigator = FakeNavigator(PairingScreen())
            val store = FakeCredentialStore()
            val existing =
                PairingCredentials(
                    deviceId = "dev-existing",
                    ingestToken = "tc_live_existing",
                    baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
                    pairedAtEpochMs = 5_000L,
                )
            store.save(existing)
            val api =
                FakeCompanionApiClient(
                    pairResult = PairApiResult.Success(deviceId = "dev-new", ingestToken = "tc_live_new"),
                )
            val presenter =
                PairingPresenter(
                    screen =
                        PairingScreen(
                            prefilledCode = "K7M9-P2QR",
                            prefilledApiUrl = "https://untrusted.example.com/",
                        ),
                    navigator = navigator,
                    apiClient = api,
                    credentialStore = store,
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = FakeSyncScheduler(),
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = PairingConfirmation(),
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                )

            presenter.test {
                var state = awaitItem()
                if (state.pairedDeviceId == null) {
                    state = awaitItem()
                }
                state.eventSink(PairingScreen.Event.SubmitPairing)
                val prompting = awaitItem()
                assertThat(prompting.pendingCustomServerUrl).isEqualTo("https://untrusted.example.com/")
                assertThat(api.pairCallCount).isEqualTo(0)

                prompting.eventSink(PairingScreen.Event.DismissCustomServerPairing)
                val dismissed = awaitItem()
                assertThat(dismissed.pendingCustomServerUrl).isNull()
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(api.pairCallCount).isEqualTo(0)
            assertThat(store.credentials.first()).isEqualTo(existing)
        }

    @Test
    fun `rejects http gateway url when allowHttp is false`() =
        runTest {
            val navigator = FakeNavigator(PairingScreen())
            val api =
                FakeCompanionApiClient(
                    pairResult = PairApiResult.Success(deviceId = "dev-1", ingestToken = "tok-1"),
                )
            val presenter =
                PairingPresenter(
                    screen =
                        PairingScreen(
                            prefilledCode = "K7M9-P2QR",
                            prefilledApiUrl = "http://10.0.2.2:8787/",
                        ),
                    navigator = navigator,
                    apiClient = api,
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = FakeSyncScheduler(),
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = PairingConfirmation(),
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                )

            presenter.test {
                val initial = awaitItem()
                initial.eventSink(PairingScreen.Event.SubmitPairing)
                var errorState = awaitItem()
                while (errorState.errorMessage == null) {
                    errorState = awaitItem()
                }
                assertThat(errorState.errorMessage).isEqualTo("Enter a valid https:// gateway origin URL.")
                assertThat(errorState.pendingCustomServerUrl).isNull()
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(api.pairCallCount).isEqualTo(0)
        }

    @Test
    fun `invalid pair code surfaces error banner`() =
        runTest {
            val navigator = FakeNavigator(PairingScreen())
            val api = FakeCompanionApiClient(pairResult = PairApiResult.InvalidPairCode("Code expired"))
            val presenter =
                PairingPresenter(
                    screen = PairingScreen(prefilledCode = "K7M9-P2QR"),
                    navigator = navigator,
                    apiClient = api,
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = FakeSyncScheduler(),
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = PairingConfirmation(),
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                )

            presenter.test {
                val initial = awaitItem()
                initial.eventSink(PairingScreen.Event.SubmitPairing)

                var next = awaitItem()
                while (next.errorMessage == null) {
                    next = awaitItem()
                }
                assertThat(next.errorMessage).isEqualTo("Code expired")
            }
        }

    @Test
    fun `rate limiting keeps the pairing form open and sends no confirmation`() =
        runTest {
            val confirmation = PairingConfirmation()
            val scheduler = FakeSyncScheduler()
            val presenter =
                PairingPresenter(
                    screen = PairingScreen(prefilledCode = "K7M9-P2QR"),
                    navigator = FakeNavigator(PairingScreen()),
                    apiClient = FakeCompanionApiClient(PairApiResult.RateLimited(retryAfterSeconds = 30L, message = "Try again later")),
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = scheduler,
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = confirmation,
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                )

            presenter.test {
                awaitItem().eventSink(PairingScreen.Event.SubmitPairing)
                var state = awaitItem()
                while (state.errorMessage == null) {
                    state = awaitItem()
                }
                assertThat(state.errorMessage).isEqualTo("Try again later Retry in 30s.")
                assertThat(state.isSubmitting).isFalse()
                assertThat(confirmation.pending.value).isNull()
                assertThat(scheduler.periodicSchedules).isEqualTo(0)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `manual code uses the same confirmation as QR`() =
        runTest {
            val navigator = FakeNavigator(PairingScreen())
            val scheduler = FakeSyncScheduler()
            val confirmation = PairingConfirmation()
            val api = FakeCompanionApiClient(PairApiResult.Success("dev-1", "tok-1"))
            val presenter =
                PairingPresenter(
                    screen = PairingScreen(),
                    navigator = navigator,
                    apiClient = api,
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = scheduler,
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = confirmation,
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                )

            presenter.test {
                awaitItem().eventSink(PairingScreen.Event.PairingCodeChanged("k7m9p2qr"))
                var edited = awaitItem()
                while (edited.pairingCode.isEmpty()) {
                    edited = awaitItem()
                }
                edited.eventSink(PairingScreen.Event.SubmitPairing)
                navigator.awaitPop()
                assertThat(confirmation.pending.value?.deviceId).isEqualTo("dev-1")
                assertThat(api.pairCallCount).isEqualTo(1)
                assertThat(scheduler.periodicSchedules).isEqualTo(1)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `disconnect clears credentials and cancels background sync`() =
        runTest {
            val navigator = FakeNavigator(PairingScreen())
            val store = FakeCredentialStore()
            store.save(
                PairingCredentials(
                    deviceId = "dev-42",
                    ingestToken = "tc_live_42",
                    baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
                    pairedAtEpochMs = 1_000L,
                ),
            )
            val scheduler = FakeSyncScheduler()
            val presenter =
                PairingPresenter(
                    screen = PairingScreen(),
                    navigator = navigator,
                    apiClient = FakeCompanionApiClient(PairApiResult.Error(null, "unused")),
                    credentialStore = store,
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = scheduler,
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = PairingConfirmation(),
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                )

            presenter.test {
                var paired = awaitItem()
                if (paired.pairedDeviceId == null) {
                    paired = awaitItem()
                }
                assertThat(paired.pairedDeviceId).isEqualTo("dev-42")

                paired.eventSink(PairingScreen.Event.Disconnect)
                val disconnected = awaitItem()
                assertThat(disconnected.pairedDeviceId).isNull()
            }

            assertThat(store.credentials.first()).isNull()
            assertThat(scheduler.cancelled).isTrue()
        }

    @Test
    fun `paired manage screen opens sync settings and exposes active interval`() =
        runTest {
            val navigator = FakeNavigator(PairingScreen())
            val store = FakeCredentialStore()
            store.save(
                PairingCredentials(
                    deviceId = "dev-42",
                    ingestToken = "tc_live_42",
                    baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
                    pairedAtEpochMs = 1_000L,
                ),
            )
            val prefs = FakeSyncPreferencesRepository().apply { setSyncIntervalMinutes(360L) }
            val presenter =
                PairingPresenter(
                    screen = PairingScreen(),
                    navigator = navigator,
                    apiClient = FakeCompanionApiClient(PairApiResult.Error(null, "unused")),
                    credentialStore = store,
                    syncPreferences = prefs,
                    syncScheduler = FakeSyncScheduler(),
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = PairingConfirmation(),
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                )

            presenter.test {
                var paired = awaitItem()
                while (paired.pairedDeviceId == null || paired.syncIntervalMinutes != 360L) {
                    paired = awaitItem()
                }
                paired.eventSink(PairingScreen.Event.OpenSyncSettings)
                navigator.awaitPop()
                assertThat(navigator.awaitNextScreen()).isEqualTo(FakeSyncSettingsScreen)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private data object FakeSyncSettingsScreen : Screen

    private class FakeCredentialStore : CredentialStore {
        private val state = MutableStateFlow<PairingCredentials?>(null)
        override val credentials: Flow<PairingCredentials?> = state

        override suspend fun save(credentials: PairingCredentials) {
            state.value = credentials
        }

        override suspend fun clear() {
            state.value = null
        }

        override suspend fun clearIfMatching(expected: PairingCredentials): Boolean {
            if (state.value == expected) {
                state.value = null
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
        private val onboardingCompleted = MutableStateFlow(false)
        override val unpairedReason: Flow<String?> = reason
        override val syncIntervalMinutes: Flow<Long> = interval
        override val syncHistory: Flow<List<SyncLogEntry>> = history
        override val staleSyncAlertsEnabled: Flow<Boolean> = alerts
        override val lastManualSyncResult: Flow<ManualSyncResult?> = MutableStateFlow(null)
        override val hasCompletedOnboarding: Flow<Boolean> = onboardingCompleted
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

        override suspend fun resetPairingState() {
            history.value = emptyList()
        }

        override suspend fun setStaleSyncAlertsEnabled(enabled: Boolean) {
            alerts.value = enabled
        }

        override suspend fun setLastManualSyncResult(result: ManualSyncResult?) = Unit

        override suspend fun acknowledgeManualSyncAnimation(eventId: Long) = Unit

        override suspend fun clearLastManualSyncResultIfMatching(eventId: Long) = Unit

        override suspend fun setOnboardingCompleted(completed: Boolean) {
            onboardingCompleted.value = completed
        }

        override suspend fun setRateLimitedUntilEpochMs(epochMs: Long?) = Unit
    }

    private class FakeCompanionApiClient(
        private val pairResult: PairApiResult,
    ) : CompanionApiClient {
        var pairCallCount = 0

        override suspend fun pair(
            baseUrl: String,
            code: String,
            deviceName: String,
        ): PairApiResult {
            pairCallCount++
            return pairResult
        }

        override suspend fun sync(
            baseUrl: String,
            sourceId: SyncSourceId,
            ingestToken: String,
            jsonPayload: String,
        ): SyncApiResult = error("Not used")
    }

    private class FakeSyncScheduler : SyncScheduler {
        var periodicSchedules = 0
        var cancelled = false

        override fun observeManualSyncRunning(): Flow<Boolean> = MutableStateFlow(false)

        override fun observeDelayedRetryActive(): Flow<Boolean> = MutableStateFlow(false)

        override fun schedulePeriodicSync(
            intervalMinutes: Long,
            replace: Boolean,
        ) {
            periodicSchedules++
        }

        override fun triggerImmediateSync() = Unit

        override fun scheduleDelayedRetry(
            delaySeconds: Long,
            isManual: Boolean,
        ) = Unit

        override fun cancelAll() {
            cancelled = true
        }
    }
}
