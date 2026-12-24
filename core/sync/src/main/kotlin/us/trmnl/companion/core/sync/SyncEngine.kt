package us.trmnl.companion.core.sync

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.network.CompanionApiClient
import us.trmnl.companion.core.network.SyncApiResult
import us.trmnl.companion.core.security.CredentialStore
import java.time.Instant

sealed interface SyncRunOutcome {
    data object Unpaired : SyncRunOutcome

    data object TokenRevoked : SyncRunOutcome

    data class Completed(
        val syncedCount: Int,
        val skippedCount: Int,
        val nextRecommendedSyncMinutes: Int?,
    ) : SyncRunOutcome

    data class Retry(
        val retryAfterSeconds: Long? = null,
    ) : SyncRunOutcome
}

/**
 * Orchestrates snapshot collection, SHA-256 deduplication, Bearer upload,
 * 401 token revocation handling, and 429/5xx retry signaling.
 */
@Inject
class SyncEngine(
    private val credentialStore: CredentialStore,
    private val syncPreferences: SyncPreferencesRepository,
    private val apiClient: CompanionApiClient,
    private val syncScheduler: SyncScheduler,
    private val syncSources: Set<SyncSource>,
) {
    suspend fun runSync(
        isManual: Boolean,
        now: Instant = Instant.now(),
    ): SyncRunOutcome {
        val credentials = credentialStore.credentials.firstOrNull() ?: return SyncRunOutcome.Unpaired
        if (credentials.ingestToken.isBlank()) return SyncRunOutcome.Unpaired

        val allMetadata = syncPreferences.observeAllMetadata().first()
        var syncedCount = 0
        var skippedCount = 0
        var shouldRetry = false
        var maxRetryAfterSeconds: Long? = null
        var recommendedIntervalMinutes: Int? = null

        for (source in syncSources.sortedBy { it.id.ordinal }) {
            val metadata = allMetadata[source.id]
            if (metadata == null || !metadata.enabled) {
                skippedCount++
                continue
            }

            val canSync =
                when (source.checkStatus()) {
                    SourceStatus.Ready -> true
                    SourceStatus.BackgroundPermissionMissing -> isManual
                    SourceStatus.PermissionRequired, is SourceStatus.Unavailable -> false
                }
            if (!canSync) {
                skippedCount++
                continue
            }

            when (val collected = source.collectSnapshot(now)) {
                is CollectResult.Success -> {
                    val hash = collected.contentHash.ifBlank { ContentHasher.sha256Hex(collected.jsonPayload) }
                    if (!isManual && hash == metadata.lastContentHash) {
                        skippedCount++
                        continue
                    }

                    when (
                        val apiResult =
                            apiClient.sync(
                                baseUrl = credentials.baseUrl,
                                sourceId = source.id,
                                ingestToken = credentials.ingestToken,
                                jsonPayload = collected.jsonPayload,
                            )
                    ) {
                        is SyncApiResult.Success -> {
                            syncedCount++
                            syncPreferences.recordSyncSuccess(
                                sourceId = source.id,
                                epochMs = now.toEpochMilli(),
                                contentHash = hash,
                            )
                            recommendedIntervalMinutes =
                                minOfNotNull(recommendedIntervalMinutes, apiResult.nextRecommendedSyncMinutes)
                        }

                        is SyncApiResult.Unauthorized -> {
                            credentialStore.clear()
                            syncPreferences.setUnpairedReason(apiResult.message)
                            syncScheduler.cancelAll()
                            return SyncRunOutcome.TokenRevoked
                        }

                        is SyncApiResult.RateLimited -> {
                            shouldRetry = true
                            maxRetryAfterSeconds =
                                maxOfNotNull(maxRetryAfterSeconds, apiResult.retryAfterSeconds)
                            syncPreferences.recordSyncError(source.id, apiResult.message)
                        }

                        is SyncApiResult.RetryableError -> {
                            shouldRetry = true
                            syncPreferences.recordSyncError(source.id, apiResult.message)
                        }

                        is SyncApiResult.PayloadTooLarge -> {
                            syncPreferences.recordSyncError(
                                source.id,
                                "Payload too large (${apiResult.byteSize} B > ${apiResult.maxBytes} B limit)",
                            )
                        }

                        is SyncApiResult.ClientError -> {
                            syncPreferences.recordSyncError(source.id, apiResult.message)
                        }
                    }
                }

                is CollectResult.Skipped -> {
                    skippedCount++
                }

                CollectResult.PermissionDenied -> {
                    syncPreferences.recordSyncError(source.id, "Permission denied")
                }

                is CollectResult.Error -> {
                    syncPreferences.recordSyncError(source.id, collected.message)
                }
            }
        }

        return if (shouldRetry) {
            SyncRunOutcome.Retry(retryAfterSeconds = maxRetryAfterSeconds)
        } else {
            SyncRunOutcome.Completed(
                syncedCount = syncedCount,
                skippedCount = skippedCount,
                nextRecommendedSyncMinutes = recommendedIntervalMinutes,
            )
        }
    }

    private fun minOfNotNull(
        a: Int?,
        b: Int,
    ): Int = if (a == null) b else minOf(a, b)

    private fun maxOfNotNull(
        a: Long?,
        b: Long?,
    ): Long? =
        when {
            a == null -> b
            b == null -> a
            else -> maxOf(a, b)
        }
}
