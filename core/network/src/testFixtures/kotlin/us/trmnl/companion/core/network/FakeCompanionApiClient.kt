package us.trmnl.companion.core.network

import us.trmnl.companion.core.model.SyncSourceId

/** Returns configured API results and fails on unconfigured calls. */
class FakeCompanionApiClient(
    private val pairResult: PairApiResult? = null,
    private val syncResult: SyncApiResult? = null,
    private val onSync: (suspend (SyncSourceId) -> SyncApiResult)? = null,
) : CompanionApiClient {
    private val uploadedSources = mutableListOf<SyncSourceId>()

    val uploadedSourceIds: List<SyncSourceId> get() = uploadedSources.toList()
    val syncCalls: Int get() = uploadedSources.size

    var pairCallCount = 0
        private set

    override suspend fun pair(
        baseUrl: String,
        code: String,
        deviceName: String,
    ): PairApiResult {
        pairCallCount++
        return checkNotNull(pairResult) { "Unexpected pair call" }
    }

    override suspend fun sync(
        baseUrl: String,
        sourceId: SyncSourceId,
        ingestToken: String,
        jsonPayload: String,
    ): SyncApiResult {
        uploadedSources += sourceId
        return onSync?.invoke(sourceId) ?: checkNotNull(syncResult) { "Unexpected sync call" }
    }
}
