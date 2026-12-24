package us.trmnl.companion.core.sync

import com.slack.circuit.runtime.screen.Screen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.network.CompanionApiClient
import us.trmnl.companion.core.network.PairApiResult
import us.trmnl.companion.core.network.SyncApiResult
import us.trmnl.companion.core.security.CredentialStore
import java.time.Instant

internal class FakeCredentialStore(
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

internal class FakeSyncPreferencesRepository(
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

internal class FakeCompanionApiClient(
    private val syncResult: SyncApiResult,
) : CompanionApiClient {
    val uploadedSourceIds = mutableListOf<SyncSourceId>()
    val syncCalls: Int get() = uploadedSourceIds.size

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
        uploadedSourceIds += sourceId
        return syncResult
    }
}

internal class FakeSyncScheduler : SyncScheduler {
    var cancelled = false

    override fun observeManualSyncRunning(): Flow<Boolean> = MutableStateFlow(false)

    override fun schedulePeriodicSync(intervalMinutes: Long) = Unit

    override fun triggerImmediateSync() = Unit

    override fun cancelAll() {
        cancelled = true
    }
}

private data object DummyScreen : Screen

internal class FakeSyncSource(
    override val id: SyncSourceId,
    private val status: SourceStatus,
    private val collectResult: CollectResult,
) : SyncSource {
    override val displayName: String = id.name
    override val description: String = "Fake"
    override val defaultIntervalHours: Long = 1L
    override val settingsScreen: Screen = DummyScreen

    override suspend fun checkStatus(): SourceStatus = status

    var collectionCount = 0
        private set

    override suspend fun collectSnapshot(now: Instant): CollectResult {
        collectionCount++
        return collectResult
    }
}
