package us.trmnl.companion.core.sync

import com.slack.circuit.runtime.screen.Screen
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.network.CompanionApiClient
import us.trmnl.companion.core.network.PairApiResult
import us.trmnl.companion.core.network.SyncApiResult
import java.time.Instant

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
