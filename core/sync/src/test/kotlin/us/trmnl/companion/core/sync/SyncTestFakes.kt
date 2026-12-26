package us.trmnl.companion.core.sync

import com.slack.circuit.runtime.screen.Screen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncLogEntry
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

    override suspend fun clearIfMatching(expected: PairingCredentials): Boolean {
        val current = state.value
        if (
            current != null &&
            current.deviceId == expected.deviceId &&
            current.ingestToken == expected.ingestToken &&
            current.baseUrl == expected.baseUrl
        ) {
            state.value = null
            return true
        }
        return false
    }
}

internal class FakeSyncPreferencesRepository(
    enabled: Set<SyncSourceId> = emptySet(),
) : SyncPreferencesRepository {
    private val reasonFlow = MutableStateFlow<String?>(null)
    private val intervalFlow = MutableStateFlow(SyncScheduler.DEFAULT_INTERVAL_MINUTES)
    private val historyFlow = MutableStateFlow<List<SyncLogEntry>>(emptyList())
    private val alertsEnabledFlow = MutableStateFlow(false)
    private val manualSummaryFlow = MutableStateFlow<String?>(null)
    private val manualResultFlow = MutableStateFlow<ManualSyncResult?>(null)
    private var lastEventId = 0L
    private val onboardingCompletedFlow = MutableStateFlow(false)
    private val rateLimitedUntilFlow = MutableStateFlow<Long?>(null)
    private val failuresFlow = MutableStateFlow<Map<SyncSourceId, Int>>(emptyMap())
    private val metaFlow =
        MutableStateFlow(
            SyncSourceId.entries.associateWith { id ->
                SourceSyncMetadata(sourceId = id, enabled = id in enabled)
            },
        )

    override val unpairedReason: Flow<String?> = reasonFlow
    override val syncIntervalMinutes: Flow<Long> = intervalFlow
    override val syncHistory: Flow<List<SyncLogEntry>> = historyFlow
    override val staleSyncAlertsEnabled: Flow<Boolean> = alertsEnabledFlow
    override val lastManualSyncSummary: Flow<String?> = manualSummaryFlow
    override val lastManualSyncResult: Flow<ManualSyncResult?> = manualResultFlow
    override val hasCompletedOnboarding: Flow<Boolean> = onboardingCompletedFlow
    override val rateLimitedUntilEpochMs: Flow<Long?> = rateLimitedUntilFlow

    override fun observeAllMetadata(): Flow<Map<SyncSourceId, SourceSyncMetadata>> = metaFlow

    override fun observeConsecutiveFailures(): Flow<Map<SyncSourceId, Int>> = failuresFlow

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

    override suspend fun setSyncIntervalMinutes(minutes: Long) {
        intervalFlow.value = minutes
    }

    override suspend fun appendSyncLog(entry: SyncLogEntry) {
        historyFlow.value =
            (listOf(entry) + historyFlow.value).take(SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES)
    }

    override suspend fun clearSyncHistory() {
        historyFlow.value = emptyList()
        manualSummaryFlow.value = null
        manualResultFlow.value = null
        failuresFlow.value = emptyMap()
    }

    override suspend fun resetPairingState() {
        historyFlow.value = emptyList()
        manualSummaryFlow.value = null
        manualResultFlow.value = null
        rateLimitedUntilFlow.value = null
        failuresFlow.value = emptyMap()
        metaFlow.value =
            metaFlow.value.mapValues { (_, cur) ->
                cur.copy(lastSyncEpochMs = null, lastContentHash = null, lastError = null)
            }
    }

    override suspend fun setStaleSyncAlertsEnabled(enabled: Boolean) {
        alertsEnabledFlow.value = enabled
    }

    override suspend fun setLastManualSyncSummary(summary: String?) {
        manualSummaryFlow.value = summary
    }

    override suspend fun setLastManualSyncResult(result: ManualSyncResult?) {
        if (result == null) {
            manualResultFlow.value = null
        } else {
            val nextId = maxOf(result.eventId, lastEventId + 1L)
            lastEventId = nextId
            manualResultFlow.value = result.copy(eventId = nextId)
        }
    }

    override suspend fun clearLastManualSyncResultIfMatching(eventId: Long) {
        if (manualResultFlow.value?.eventId == eventId) {
            manualResultFlow.value = null
        }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        onboardingCompletedFlow.value = completed
    }

    override suspend fun setRateLimitedUntilEpochMs(epochMs: Long?) {
        rateLimitedUntilFlow.value = epochMs
    }
}

internal class FakeCompanionApiClient(
    private val syncResult: SyncApiResult,
    private val onSync: (suspend (SyncSourceId) -> SyncApiResult)? = null,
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
        return onSync?.invoke(sourceId) ?: syncResult
    }
}

internal class FakeSyncScheduler : SyncScheduler {
    var cancelled = false
    var delayedRetrySeconds: Long? = null
    var delayedRetryIsManual: Boolean? = null

    override fun observeManualSyncRunning(): Flow<Boolean> = MutableStateFlow(false)

    override fun observeDelayedRetryActive(): Flow<Boolean> = MutableStateFlow(false)

    override fun schedulePeriodicSync(
        intervalMinutes: Long,
        replace: Boolean,
    ) = Unit

    override fun triggerImmediateSync() = Unit

    override fun scheduleDelayedRetry(
        delaySeconds: Long,
        isManual: Boolean,
    ) {
        delayedRetrySeconds = delaySeconds
        delayedRetryIsManual = isManual
    }

    override fun cancelAll() {
        cancelled = true
    }
}

internal class FakeStaleSyncNotifier : StaleSyncNotifier {
    var evaluateCalls = 0
    var cleared = false

    override suspend fun evaluateAndNotify(now: Instant) {
        evaluateCalls++
    }

    override fun clearNotification() {
        cleared = true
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
