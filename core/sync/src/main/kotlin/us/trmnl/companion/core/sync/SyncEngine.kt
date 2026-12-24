package us.trmnl.companion.core.sync

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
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
        val unchangedCount: Int = 0,
        val failedCount: Int = 0,
    ) : SyncRunOutcome

    data class Retry(
        val retryAfterSeconds: Long? = null,
    ) : SyncRunOutcome
}

/**
 * Orchestrates snapshot collection, SHA-256 deduplication, Bearer upload,
 * local sync history recording, 401 token revocation handling, and 429/5xx retry signaling.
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
        val nowMs = now.toEpochMilli()
        var syncedCount = 0
        var skippedCount = 0
        var unchangedCount = 0
        var failedCount = 0
        var shouldRetry = false
        var maxRetryAfterSeconds: Long? = null
        var recommendedIntervalMinutes: Int? = null

        for (source in syncSources.sortedBy { it.id.ordinal }) {
            val metadata = allMetadata[source.id]
            if (metadata == null || !metadata.enabled) {
                skippedCount++
                continue
            }

            val status = source.checkStatus()
            val canSync =
                when (status) {
                    SourceStatus.Ready -> true
                    SourceStatus.BackgroundPermissionMissing -> isManual
                    SourceStatus.PermissionRequired, is SourceStatus.Unavailable -> false
                }
            if (!canSync) {
                skippedCount++
                val skipReason =
                    when (status) {
                        SourceStatus.BackgroundPermissionMissing -> "Foreground only"
                        SourceStatus.PermissionRequired -> "Permission required"
                        is SourceStatus.Unavailable -> status.reason
                        SourceStatus.Ready -> null
                    }
                syncPreferences.appendSyncLog(
                    SyncLogEntry(
                        timestampEpochMs = nowMs,
                        sourceId = source.id,
                        outcome = SyncLogOutcome.SKIPPED,
                        isManual = isManual,
                        message = skipReason,
                    ),
                )
                continue
            }

            when (val collected = source.collectSnapshot(now)) {
                is CollectResult.Success -> {
                    val hash = collected.contentHash.ifBlank { ContentHasher.sha256Hex(collected.jsonPayload) }
                    val matchesPrevious = hash == metadata.lastContentHash
                    if (!isManual && matchesPrevious) {
                        skippedCount++
                        unchangedCount++
                        syncPreferences.appendSyncLog(
                            SyncLogEntry(
                                timestampEpochMs = nowMs,
                                sourceId = source.id,
                                outcome = SyncLogOutcome.UNCHANGED,
                                byteSize = collected.byteSize,
                                isManual = false,
                                message = "No new changes",
                            ),
                        )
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
                            if (matchesPrevious) {
                                unchangedCount++
                            }
                            syncPreferences.recordSyncSuccess(
                                sourceId = source.id,
                                epochMs = nowMs,
                                contentHash = hash,
                            )
                            syncPreferences.appendSyncLog(
                                SyncLogEntry(
                                    timestampEpochMs = nowMs,
                                    sourceId = source.id,
                                    outcome = if (matchesPrevious) SyncLogOutcome.UNCHANGED else SyncLogOutcome.SENT,
                                    byteSize = collected.byteSize,
                                    isManual = isManual,
                                    message = if (matchesPrevious) "Up to date" else null,
                                ),
                            )
                            recommendedIntervalMinutes =
                                minOfNotNull(recommendedIntervalMinutes, apiResult.nextRecommendedSyncMinutes)
                        }

                        is SyncApiResult.Unauthorized -> {
                            credentialStore.clear()
                            syncPreferences.clearSyncHistory()
                            syncPreferences.setUnpairedReason(apiResult.message)
                            syncScheduler.cancelAll()
                            return SyncRunOutcome.TokenRevoked
                        }

                        is SyncApiResult.RateLimited -> {
                            shouldRetry = true
                            failedCount++
                            maxRetryAfterSeconds =
                                maxOfNotNull(maxRetryAfterSeconds, apiResult.retryAfterSeconds)
                            syncPreferences.recordSyncError(source.id, apiResult.message)
                            syncPreferences.appendSyncLog(
                                SyncLogEntry(
                                    timestampEpochMs = nowMs,
                                    sourceId = source.id,
                                    outcome = SyncLogOutcome.FAILED,
                                    byteSize = collected.byteSize,
                                    isManual = isManual,
                                    message = apiResult.message,
                                ),
                            )
                        }

                        is SyncApiResult.RetryableError -> {
                            shouldRetry = true
                            failedCount++
                            syncPreferences.recordSyncError(source.id, apiResult.message)
                            syncPreferences.appendSyncLog(
                                SyncLogEntry(
                                    timestampEpochMs = nowMs,
                                    sourceId = source.id,
                                    outcome = SyncLogOutcome.FAILED,
                                    byteSize = collected.byteSize,
                                    isManual = isManual,
                                    message = apiResult.message,
                                ),
                            )
                        }

                        is SyncApiResult.PayloadTooLarge -> {
                            failedCount++
                            val msg = "Payload too large (${apiResult.byteSize} B > ${apiResult.maxBytes} B limit)"
                            syncPreferences.recordSyncError(source.id, msg)
                            syncPreferences.appendSyncLog(
                                SyncLogEntry(
                                    timestampEpochMs = nowMs,
                                    sourceId = source.id,
                                    outcome = SyncLogOutcome.FAILED,
                                    byteSize = apiResult.byteSize,
                                    isManual = isManual,
                                    message = msg,
                                ),
                            )
                        }

                        is SyncApiResult.ClientError -> {
                            failedCount++
                            syncPreferences.recordSyncError(source.id, apiResult.message)
                            syncPreferences.appendSyncLog(
                                SyncLogEntry(
                                    timestampEpochMs = nowMs,
                                    sourceId = source.id,
                                    outcome = SyncLogOutcome.FAILED,
                                    byteSize = collected.byteSize,
                                    isManual = isManual,
                                    message = apiResult.message,
                                ),
                            )
                        }
                    }
                }

                is CollectResult.Skipped -> {
                    skippedCount++
                    syncPreferences.appendSyncLog(
                        SyncLogEntry(
                            timestampEpochMs = nowMs,
                            sourceId = source.id,
                            outcome = SyncLogOutcome.SKIPPED,
                            isManual = isManual,
                            message = collected.reason,
                        ),
                    )
                }

                CollectResult.PermissionDenied -> {
                    failedCount++
                    syncPreferences.recordSyncError(source.id, "Permission denied")
                    syncPreferences.appendSyncLog(
                        SyncLogEntry(
                            timestampEpochMs = nowMs,
                            sourceId = source.id,
                            outcome = SyncLogOutcome.FAILED,
                            isManual = isManual,
                            message = "Permission denied",
                        ),
                    )
                }

                is CollectResult.Error -> {
                    failedCount++
                    syncPreferences.recordSyncError(source.id, collected.message)
                    syncPreferences.appendSyncLog(
                        SyncLogEntry(
                            timestampEpochMs = nowMs,
                            sourceId = source.id,
                            outcome = SyncLogOutcome.FAILED,
                            isManual = isManual,
                            message = collected.message,
                        ),
                    )
                }
            }
        }

        val outcome =
            if (shouldRetry) {
                SyncRunOutcome.Retry(retryAfterSeconds = maxRetryAfterSeconds)
            } else {
                SyncRunOutcome.Completed(
                    syncedCount = syncedCount,
                    skippedCount = skippedCount,
                    nextRecommendedSyncMinutes = recommendedIntervalMinutes,
                    unchangedCount = unchangedCount,
                    failedCount = failedCount,
                )
            }

        if (isManual) {
            syncPreferences.setLastManualSyncSummary(formatManualSummary(outcome))
        }

        return outcome
    }

    private fun formatManualSummary(outcome: SyncRunOutcome): String =
        when (outcome) {
            is SyncRunOutcome.Retry -> {
                "Sync temporarily failed - retrying automatically"
            }

            is SyncRunOutcome.Completed -> {
                when {
                    outcome.failedCount > 0 -> "Sync finished with an error. Check source details."
                    outcome.syncedCount == 0 && outcome.unchangedCount == 0 -> "Enable a ready data source to sync."
                    outcome.unchangedCount > 0 && outcome.syncedCount == outcome.unchangedCount -> "Up to date - no new changes"
                    outcome.syncedCount == 1 -> "Synced 1 source to TRMNL display"
                    else -> "Synced ${outcome.syncedCount} sources to TRMNL display"
                }
            }

            SyncRunOutcome.TokenRevoked -> {
                "Device unpaired"
            }

            SyncRunOutcome.Unpaired -> {
                "Pair a display first"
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
