package us.trmnl.companion.core.sync

import com.slack.circuit.runtime.screen.Screen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SourceStatus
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
