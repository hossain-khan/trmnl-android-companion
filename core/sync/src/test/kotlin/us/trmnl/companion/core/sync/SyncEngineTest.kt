package us.trmnl.companion.core.sync

import com.google.common.truth.Truth.assertThat
import com.slack.circuit.runtime.screen.Screen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.network.CompanionApiClient
import us.trmnl.companion.core.network.PairApiResult
import us.trmnl.companion.core.network.SyncApiResult
import us.trmnl.companion.core.security.CredentialStore
import java.time.Instant

class SyncEngineTest {
    private val credentials =
        PairingCredentials(
            deviceId = "dev-1",
            ingestToken = "tc_live_abc",
            baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
            pairedAtEpochMs = 1_000L,
        )

    @Test
    fun `syncs enabled source and skips unchanged content hash on periodic run`() =
        runTest {
            val payload = """{"schemaVersion":1,"date":"2026-12-23"}"""
            val hash = ContentHasher.sha256Hex(payload)
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.HEALTH_CONNECT))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.Success("2026-12-23", 60))
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.HEALTH_CONNECT,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success(payload, payload.length, hash),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            val firstRun = engine.runSync(isManual = false, now = Instant.ofEpochMilli(5_000L))
            assertThat(firstRun).isEqualTo(
                SyncRunOutcome.Completed(syncedCount = 1, skippedCount = 0, nextRecommendedSyncMinutes = 60),
            )
            assertThat(api.syncCalls).isEqualTo(1)

            // Second periodic run with identical hash is deduplicated
            val secondRun = engine.runSync(isManual = false, now = Instant.ofEpochMilli(6_000L))
            assertThat(secondRun).isEqualTo(
                SyncRunOutcome.Completed(syncedCount = 0, skippedCount = 1, nextRecommendedSyncMinutes = null),
            )
            assertThat(api.syncCalls).isEqualTo(1)

            // Manual run bypasses dedup
            val manualRun = engine.runSync(isManual = true, now = Instant.ofEpochMilli(7_000L))
            assertThat(manualRun).isEqualTo(
                SyncRunOutcome.Completed(syncedCount = 1, skippedCount = 0, nextRecommendedSyncMinutes = 60),
            )
            assertThat(api.syncCalls).isEqualTo(2)
        }

    @Test
    fun `401 unauthorized clears credentials cancels work and records unpaired reason`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.SCREEN_TIME))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.Unauthorized("Token revoked"))
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "hash-1"),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            val outcome = engine.runSync(isManual = false)

            assertThat(outcome).isEqualTo(SyncRunOutcome.TokenRevoked)
            assertThat(store.credentials.first()).isNull()
            assertThat(prefs.unpairedReason.first()).isEqualTo("Token revoked")
            assertThat(scheduler.cancelled).isTrue()
        }

    @Test
    fun `429 rate limit returns retry with retry-after`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.SCREEN_TIME))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.RateLimited(120L, "Rate limited"))
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "hash-1"),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            val outcome = engine.runSync(isManual = false)

            assertThat(outcome).isEqualTo(SyncRunOutcome.Retry(retryAfterSeconds = 120L))
        }

    @Test
    fun `background permission missing skips periodic run but runs manual sync`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.HEALTH_CONNECT))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.Success("2026-12-23", 60))
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.HEALTH_CONNECT,
                    status = SourceStatus.BackgroundPermissionMissing,
                    collectResult = CollectResult.Success("{}", 2, "hash-1"),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            val periodic = engine.runSync(isManual = false)
            assertThat(periodic).isEqualTo(
                SyncRunOutcome.Completed(syncedCount = 0, skippedCount = 1, nextRecommendedSyncMinutes = null),
            )

            val manual = engine.runSync(isManual = true)
            assertThat(manual).isEqualTo(
                SyncRunOutcome.Completed(syncedCount = 1, skippedCount = 0, nextRecommendedSyncMinutes = 60),
            )
        }

    private class FakeCredentialStore(
        initial: PairingCredentials?,
    ) : CredentialStore {
        private val state = MutableStateFlow(initial)
        override val credentials: Flow<PairingCredentials?> = state

        override suspend fun save(credentials: PairingCredentials) {
            state.value = credentials
        }

        override suspend fun clear() {
            state.value = null
        }
    }

    private class FakeSyncPreferencesRepository(
        enabled: Set<SyncSourceId> = emptySet(),
    ) : SyncPreferencesRepository {
        private val reasonFlow = MutableStateFlow<String?>(null)
        private val metaFlow =
            MutableStateFlow(
                SyncSourceId.entries.associateWith { id ->
                    SourceSyncMetadata(sourceId = id, enabled = id in enabled)
                },
            )

        override val unpairedReason: Flow<String?> = reasonFlow

        override fun observeAllMetadata(): Flow<Map<SyncSourceId, SourceSyncMetadata>> = metaFlow

        override suspend fun setSourceEnabled(
            sourceId: SyncSourceId,
            enabled: Boolean,
        ) {
            metaFlow.value =
                metaFlow.value.toMutableMap().apply {
                    put(sourceId, (get(sourceId) ?: SourceSyncMetadata(sourceId)).copy(enabled = enabled))
                }
        }

        override suspend fun recordSyncSuccess(
            sourceId: SyncSourceId,
            epochMs: Long,
            contentHash: String,
        ) {
            metaFlow.value =
                metaFlow.value.toMutableMap().apply {
                    val cur = get(sourceId) ?: SourceSyncMetadata(sourceId)
                    put(
                        sourceId,
                        cur.copy(lastSyncEpochMs = epochMs, lastContentHash = contentHash, lastError = null),
                    )
                }
        }

        override suspend fun recordSyncError(
            sourceId: SyncSourceId,
            error: String,
        ) {
            metaFlow.value =
                metaFlow.value.toMutableMap().apply {
                    val cur = get(sourceId) ?: SourceSyncMetadata(sourceId)
                    put(sourceId, cur.copy(lastError = error))
                }
        }

        override suspend fun setUnpairedReason(reason: String?) {
            reasonFlow.value = reason
        }
    }

    private class FakeCompanionApiClient(
        private val syncResult: SyncApiResult,
    ) : CompanionApiClient {
        var syncCalls = 0

        override suspend fun pair(
            baseUrl: String,
            code: String,
            deviceName: String,
        ): PairApiResult = error("Not used")

        override suspend fun sync(
            baseUrl: String,
            sourceId: SyncSourceId,
            ingestToken: String,
            jsonPayload: String,
        ): SyncApiResult {
            syncCalls++
            return syncResult
        }
    }

    private class FakeSyncScheduler : SyncScheduler {
        var cancelled = false

        override fun observeManualSyncRunning(): Flow<Boolean> = MutableStateFlow(false)

        override fun schedulePeriodicSync(intervalMinutes: Long) = Unit

        override fun triggerImmediateSync() = Unit

        override fun cancelAll() {
            cancelled = true
        }
    }

    private data object DummyScreen : Screen

    private class FakeSyncSource(
        override val id: SyncSourceId,
        private val status: SourceStatus,
        private val collectResult: CollectResult,
    ) : SyncSource {
        override val displayName: String = id.name
        override val description: String = "Fake"
        override val defaultIntervalHours: Long = 1L
        override val settingsScreen: Screen = DummyScreen

        override suspend fun checkStatus(): SourceStatus = status

        override suspend fun collectSnapshot(now: Instant): CollectResult = collectResult
    }
}
