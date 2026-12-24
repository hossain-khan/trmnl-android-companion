package us.trmnl.companion.feature.pairing

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.test.FakeNavigator
import com.slack.circuit.test.test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.network.CompanionApiClient
import us.trmnl.companion.core.network.PairApiResult
import us.trmnl.companion.core.network.SyncApiResult
import us.trmnl.companion.core.security.CredentialStore
import us.trmnl.companion.core.sync.SyncPreferencesRepository
import us.trmnl.companion.core.sync.SyncScheduler

class PairingPresenterTest {
    @Test
    fun `qr scan populates code and custom api url and submits pairing`() =
        runTest {
            val navigator = FakeNavigator(PairingScreen())
            val store = FakeCredentialStore()
            val prefs = FakeSyncPreferencesRepository()
            val scheduler = FakeSyncScheduler()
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
                )

            presenter.test {
                val initial = awaitItem()
                assertThat(initial.serverUrl).isEqualTo(CompanionDefaults.DEFAULT_BASE_URL)

                initial.eventSink(
                    PairingScreen.Event.QrCodeScanned(
                        "trmnlcompanion://pair?code=k7m9p2qr&api=https%3A%2F%2Fcustom.trmnl.us",
                    ),
                )
                val scanned = awaitItem()
                assertThat(scanned.pairingCode).isEqualTo("K7M9-P2QR")
                assertThat(scanned.serverUrl).isEqualTo("https://custom.trmnl.us/")

                scanned.eventSink(PairingScreen.Event.SubmitPairing)
                navigator.awaitPop()
                cancelAndIgnoreRemainingEvents()
            }

            val saved = store.credentials.first()
            assertThat(saved?.deviceId).isEqualTo("dev-99")
            assertThat(saved?.ingestToken).isEqualTo("tc_live_xyz")
            assertThat(saved?.baseUrl).isEqualTo("https://custom.trmnl.us/")
            assertThat(scheduler.periodicScheduled).isTrue()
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
                )

            presenter.test {
                val initial = awaitItem()
                initial.eventSink(PairingScreen.Event.SubmitPairing)

                var next = awaitItem()
                if (next.isSubmitting) {
                    next = awaitItem()
                }
                assertThat(next.errorMessage).isEqualTo("Code expired")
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

    private class FakeCredentialStore : CredentialStore {
        private val state = MutableStateFlow<PairingCredentials?>(null)
        override val credentials: Flow<PairingCredentials?> = state

        override suspend fun save(credentials: PairingCredentials) {
            state.value = credentials
        }

        override suspend fun clear() {
            state.value = null
        }
    }

    private class FakeSyncPreferencesRepository : SyncPreferencesRepository {
        private val reason = MutableStateFlow<String?>(null)
        override val unpairedReason: Flow<String?> = reason

        override fun observeAllMetadata(): Flow<Map<SyncSourceId, SourceSyncMetadata>> = MutableStateFlow(emptyMap())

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
    }

    private class FakeCompanionApiClient(
        private val pairResult: PairApiResult,
    ) : CompanionApiClient {
        override suspend fun pair(
            baseUrl: String,
            code: String,
            deviceName: String,
        ): PairApiResult = pairResult

        override suspend fun sync(
            baseUrl: String,
            sourceId: SyncSourceId,
            ingestToken: String,
            jsonPayload: String,
        ): SyncApiResult = error("Not used")
    }

    private class FakeSyncScheduler : SyncScheduler {
        var periodicScheduled = false
        var cancelled = false

        override fun observeManualSyncRunning(): Flow<Boolean> = MutableStateFlow(false)

        override fun schedulePeriodicSync(intervalMinutes: Long) {
            periodicScheduled = true
        }

        override fun triggerImmediateSync() = Unit

        override fun cancelAll() {
            cancelled = true
        }
    }
}
