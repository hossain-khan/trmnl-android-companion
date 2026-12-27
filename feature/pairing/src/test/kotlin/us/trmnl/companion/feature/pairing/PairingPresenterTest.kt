package us.trmnl.companion.feature.pairing

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.runtime.screen.Screen
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.PairingNetworkPolicy
import us.trmnl.companion.core.network.FakeCompanionApiClient
import us.trmnl.companion.core.network.PairApiResult
import us.trmnl.companion.core.security.FakeCredentialStore
import us.trmnl.companion.core.sync.FakeSyncPreferencesRepository
import us.trmnl.companion.core.sync.FakeSyncScheduler
import us.trmnl.companion.core.sync.SyncScheduler
import us.trmnl.companion.core.sync.SyncStateLock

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
                    syncStateLock = SyncStateLock(),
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
            assertThat(scheduler.periodicRequests)
                .containsExactly(FakeSyncScheduler.PeriodicRequest(SyncScheduler.DEFAULT_INTERVAL_MINUTES, replace = false))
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
                    syncStateLock = SyncStateLock(),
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
                    syncStateLock = SyncStateLock(),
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
                    syncStateLock = SyncStateLock(),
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
    fun `invalid QR data shows an error and scanning a bare code clears it without submitting`() =
        runTest {
            val screen = PairingScreen()
            val api = FakeCompanionApiClient()
            val presenter =
                PairingPresenter(
                    screen = screen,
                    navigator = FakeNavigator(screen),
                    apiClient = api,
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = FakeSyncScheduler(),
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = PairingConfirmation(),
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                    syncStateLock = SyncStateLock(),
                )

            presenter.test {
                awaitItem().eventSink(PairingScreen.Event.QrCodeScanned("https://example.org/unrelated"))
                testScheduler.runCurrent()
                val invalid = expectMostRecentItem()
                assertThat(invalid.errorMessage).isEqualTo("QR code is not a valid TRMNL Companion pairing link.")
                assertThat(invalid.pairingCode).isEmpty()

                invalid.eventSink(PairingScreen.Event.QrCodeScanned("k7m9p2qr"))
                testScheduler.runCurrent()
                val recovered = expectMostRecentItem()
                assertThat(recovered.pairingCode).isEqualTo("K7M9-P2QR")
                assertThat(recovered.errorMessage).isNull()
                assertThat(recovered.serverUrl).isEqualTo(CompanionDefaults.DEFAULT_BASE_URL)
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(api.pairCallCount).isEqualTo(0)
        }

    @Test
    fun `gateway error when replacing a display preserves the existing pairing and schedule`() =
        runTest {
            val screen = PairingScreen(prefilledCode = "K7M9-P2QR")
            val existing = PairingCredentials("dev-old", "tok-old", CompanionDefaults.DEFAULT_BASE_URL, 1_000L)
            val store = FakeCredentialStore(existing)
            val scheduler = FakeSyncScheduler()
            val confirmation = PairingConfirmation()
            val api = FakeCompanionApiClient(pairResult = PairApiResult.Error(null, "Gateway unavailable"))
            val presenter =
                PairingPresenter(
                    screen = screen,
                    navigator = FakeNavigator(screen),
                    apiClient = api,
                    credentialStore = store,
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = scheduler,
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = confirmation,
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                    syncStateLock = SyncStateLock(),
                )

            presenter.test {
                awaitItem().eventSink(PairingScreen.Event.SubmitPairing)
                testScheduler.runCurrent()
                val failed = expectMostRecentItem()
                assertThat(failed.errorMessage).isEqualTo("Gateway unavailable")
                assertThat(failed.isSubmitting).isFalse()
                assertThat(failed.pairedDeviceId).isEqualTo(existing.deviceId)
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(api.pairCallCount).isEqualTo(1)
            assertThat(store.credentials.first()).isEqualTo(existing)
            assertThat(scheduler.cancelled).isFalse()
            assertThat(scheduler.periodicRequests).isEmpty()
            assertThat(confirmation.pending.value).isNull()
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
                    apiClient =
                        FakeCompanionApiClient(
                            pairResult = PairApiResult.RateLimited(retryAfterSeconds = 30L, message = "Try again later"),
                        ),
                    credentialStore = FakeCredentialStore(),
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = scheduler,
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = confirmation,
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                    syncStateLock = SyncStateLock(),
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
                assertThat(scheduler.periodicRequests).isEmpty()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `manual code uses the same confirmation as QR`() =
        runTest {
            val navigator = FakeNavigator(PairingScreen())
            val scheduler = FakeSyncScheduler()
            val confirmation = PairingConfirmation()
            val api = FakeCompanionApiClient(pairResult = PairApiResult.Success("dev-1", "tok-1"))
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
                    syncStateLock = SyncStateLock(),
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
                assertThat(scheduler.periodicRequests)
                    .containsExactly(FakeSyncScheduler.PeriodicRequest(SyncScheduler.DEFAULT_INTERVAL_MINUTES, replace = false))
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
                    apiClient = FakeCompanionApiClient(pairResult = PairApiResult.Error(null, "unused")),
                    credentialStore = store,
                    syncPreferences = FakeSyncPreferencesRepository(),
                    syncScheduler = scheduler,
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = PairingConfirmation(),
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                    syncStateLock = SyncStateLock(),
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
                    apiClient = FakeCompanionApiClient(pairResult = PairApiResult.Error(null, "unused")),
                    credentialStore = store,
                    syncPreferences = prefs,
                    syncScheduler = FakeSyncScheduler(),
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = PairingConfirmation(),
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                    syncStateLock = SyncStateLock(),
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

    @Test
    fun `replacing a pairing schedules background sync at the saved interval`() =
        runTest {
            val screen = PairingScreen()
            val navigator = FakeNavigator(screen)
            val store =
                FakeCredentialStore(
                    PairingCredentials("dev-old", "tok-old", CompanionDefaults.DEFAULT_BASE_URL, 1_000L),
                )
            val prefs = FakeSyncPreferencesRepository().apply { setSyncIntervalMinutes(360L) }
            val scheduler = FakeSyncScheduler()
            val presenter =
                PairingPresenter(
                    screen = screen,
                    navigator = navigator,
                    apiClient = FakeCompanionApiClient(pairResult = PairApiResult.Success("dev-new", "tok-new")),
                    credentialStore = store,
                    syncPreferences = prefs,
                    syncScheduler = scheduler,
                    networkPolicy = PairingNetworkPolicy(allowHttp = false),
                    pairingConfirmation = PairingConfirmation(),
                    syncSettingsRouteProvider = SyncSettingsRouteProvider { FakeSyncSettingsScreen },
                    syncStateLock = SyncStateLock(),
                )

            presenter.test {
                var state = awaitItem()
                while (state.pairedDeviceId != "dev-old") {
                    state = awaitItem()
                }
                state.eventSink(PairingScreen.Event.PairingCodeChanged("k7m9p2qr"))
                do {
                    state = awaitItem()
                } while (state.pairingCode.isEmpty())
                state.eventSink(PairingScreen.Event.SubmitPairing)
                navigator.awaitPop()
                cancelAndIgnoreRemainingEvents()
            }

            assertThat(store.credentials.first()?.deviceId).isEqualTo("dev-new")
            assertThat(prefs.syncIntervalMinutes.first()).isEqualTo(360L)
            assertThat(scheduler.cancelled).isTrue()
            assertThat(scheduler.periodicRequests).containsExactly(FakeSyncScheduler.PeriodicRequest(360L, replace = false))
        }

    private data object FakeSyncSettingsScreen : Screen
}
