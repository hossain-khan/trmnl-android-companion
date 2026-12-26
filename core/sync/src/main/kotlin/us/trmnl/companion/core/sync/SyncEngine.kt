package us.trmnl.companion.core.sync

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.ManualSyncResultKind
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncLogReason
import us.trmnl.companion.core.model.SyncSourceId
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

        val nowMs = now.toEpochMilli()
        val rateLimitedUntil = syncPreferences.rateLimitedUntilEpochMs.first()
        if (rateLimitedUntil != null) {
            if (nowMs < rateLimitedUntil) {
                val remainingSeconds = ((rateLimitedUntil - nowMs) + 999L) / 1_000L
                val outcome = SyncRunOutcome.Retry(retryAfterSeconds = remainingSeconds)
                if (isManual) {
                    val result = buildManualResult(outcome, credentials.deviceId, nowMs, firstFailedSourceId = null)
                    syncPreferences.setLastManualSyncResult(result)
                    syncPreferences.setLastManualSyncSummary(result.message)
                }
                return outcome
            } else {
                syncPreferences.setRateLimitedUntilEpochMs(null)
            }
        }

        val allMetadata = syncPreferences.observeAllMetadata().first()
        var syncedCount = 0
        var skippedCount = 0
        var unchangedCount = 0
        var failedCount = 0
        var firstFailedSourceId: SyncSourceId? = null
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
                        SourceStatus.BackgroundPermissionMissing -> SyncLogReason.FOREGROUND_ONLY
                        SourceStatus.PermissionRequired -> SyncLogReason.PERMISSION_REQUIRED
                        is SourceStatus.Unavailable -> SyncLogReason.SOURCE_UNAVAILABLE
                        SourceStatus.Ready -> null
                    }
                syncPreferences.appendSyncLog(
                    SyncLogEntry(
                        timestampEpochMs = nowMs,
                        sourceId = source.id,
                        outcome = SyncLogOutcome.SKIPPED,
                        isManual = isManual,
                        reason = skipReason,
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
                            ),
                        )
                        continue
                    }

                    val apiResult =
                        apiClient.sync(
                            baseUrl = credentials.baseUrl,
                            sourceId = source.id,
                            ingestToken = credentials.ingestToken,
                            jsonPayload = collected.jsonPayload,
                        )
                    if (!isSamePairing(credentials)) {
                        // Pairing was cleared or replaced while this request was in flight; ignore
                        // the stale response so a delayed 401 or write cannot affect the active pairing.
                        return SyncRunOutcome.Unpaired
                    }

                    when (apiResult) {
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
                                ),
                            )
                            recommendedIntervalMinutes =
                                minOfNotNull(recommendedIntervalMinutes, apiResult.nextRecommendedSyncMinutes)
                        }

                        is SyncApiResult.Unauthorized -> {
                            // Atomically clear credentials only if they still match the token that
                            // triggered this 401 so a delayed response cannot wipe a new pairing.
                            if (!credentialStore.clearIfMatching(credentials)) {
                                return SyncRunOutcome.Unpaired
                            }
                            syncPreferences.resetPairingState()
                            syncPreferences.setUnpairedReason(apiResult.message)
                            syncScheduler.cancelAll()
                            return SyncRunOutcome.TokenRevoked
                        }

                        is SyncApiResult.RateLimited -> {
                            shouldRetry = true
                            failedCount++
                            if (firstFailedSourceId == null) firstFailedSourceId = source.id
                            val clampedSeconds =
                                apiResult.retryAfterSeconds
                                    ?.takeIf { it > 0L }
                                    ?.coerceAtMost(MAX_RETRY_AFTER_SECONDS)
                            maxRetryAfterSeconds =
                                maxOfNotNull(maxRetryAfterSeconds, clampedSeconds)
                            clampedSeconds?.let { seconds ->
                                syncPreferences.setRateLimitedUntilEpochMs(nowMs + seconds * 1_000L)
                            }
                            syncPreferences.recordSyncError(source.id, apiResult.message)
                            syncPreferences.appendSyncLog(
                                SyncLogEntry(
                                    timestampEpochMs = nowMs,
                                    sourceId = source.id,
                                    outcome = SyncLogOutcome.FAILED,
                                    byteSize = collected.byteSize,
                                    isManual = isManual,
                                    reason = SyncLogReason.RATE_LIMITED,
                                ),
                            )
                            // Stop remaining sources in this run: the gateway enforces a shared per-device quota.
                            break
                        }

                        is SyncApiResult.RetryableError -> {
                            shouldRetry = true
                            failedCount++
                            if (firstFailedSourceId == null) firstFailedSourceId = source.id
                            syncPreferences.recordSyncError(source.id, apiResult.message)
                            syncPreferences.appendSyncLog(
                                SyncLogEntry(
                                    timestampEpochMs = nowMs,
                                    sourceId = source.id,
                                    outcome = SyncLogOutcome.FAILED,
                                    byteSize = collected.byteSize,
                                    isManual = isManual,
                                    reason = SyncLogReason.TEMPORARY_FAILURE,
                                ),
                            )
                        }

                        is SyncApiResult.PayloadTooLarge -> {
                            failedCount++
                            if (firstFailedSourceId == null) firstFailedSourceId = source.id
                            val msg = "Payload too large (${apiResult.byteSize} B > ${apiResult.maxBytes} B limit)"
                            syncPreferences.recordSyncError(source.id, msg)
                            syncPreferences.appendSyncLog(
                                SyncLogEntry(
                                    timestampEpochMs = nowMs,
                                    sourceId = source.id,
                                    outcome = SyncLogOutcome.FAILED,
                                    byteSize = apiResult.byteSize,
                                    isManual = isManual,
                                    reason = SyncLogReason.PAYLOAD_TOO_LARGE,
                                ),
                            )
                        }

                        is SyncApiResult.ClientError -> {
                            failedCount++
                            if (firstFailedSourceId == null) firstFailedSourceId = source.id
                            syncPreferences.recordSyncError(source.id, apiResult.message)
                            syncPreferences.appendSyncLog(
                                SyncLogEntry(
                                    timestampEpochMs = nowMs,
                                    sourceId = source.id,
                                    outcome = SyncLogOutcome.FAILED,
                                    byteSize = collected.byteSize,
                                    isManual = isManual,
                                    reason = SyncLogReason.SUMMARY_REJECTED,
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
                            reason = SyncLogReason.NO_SUMMARY,
                        ),
                    )
                }

                CollectResult.PermissionDenied -> {
                    failedCount++
                    if (firstFailedSourceId == null) firstFailedSourceId = source.id
                    syncPreferences.recordSyncError(source.id, "Permission denied")
                    syncPreferences.appendSyncLog(
                        SyncLogEntry(
                            timestampEpochMs = nowMs,
                            sourceId = source.id,
                            outcome = SyncLogOutcome.FAILED,
                            isManual = isManual,
                            reason = SyncLogReason.PERMISSION_REQUIRED,
                        ),
                    )
                }

                is CollectResult.Error -> {
                    failedCount++
                    if (firstFailedSourceId == null) firstFailedSourceId = source.id
                    syncPreferences.recordSyncError(source.id, collected.message)
                    syncPreferences.appendSyncLog(
                        SyncLogEntry(
                            timestampEpochMs = nowMs,
                            sourceId = source.id,
                            outcome = SyncLogOutcome.FAILED,
                            isManual = isManual,
                            reason = SyncLogReason.COLLECTION_FAILED,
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
            val result = buildManualResult(outcome, credentials.deviceId, nowMs, firstFailedSourceId)
            syncPreferences.setLastManualSyncResult(result)
            syncPreferences.setLastManualSyncSummary(result.message)
        }

        return outcome
    }

    private fun buildManualResult(
        outcome: SyncRunOutcome,
        deviceId: String,
        nowMs: Long,
        firstFailedSourceId: SyncSourceId?,
    ): ManualSyncResult {
        val kind =
            when (outcome) {
                is SyncRunOutcome.Retry -> {
                    ManualSyncResultKind.RETRY_SCHEDULED
                }

                is SyncRunOutcome.Completed -> {
                    when {
                        outcome.failedCount > 0 && outcome.syncedCount > 0 -> ManualSyncResultKind.PARTIAL_FAILURE
                        outcome.failedCount > 0 -> ManualSyncResultKind.FAILED
                        outcome.syncedCount == 0 && outcome.unchangedCount == 0 -> ManualSyncResultKind.NO_ELIGIBLE_SOURCE
                        outcome.unchangedCount > 0 && outcome.syncedCount == outcome.unchangedCount -> ManualSyncResultKind.UP_TO_DATE
                        else -> ManualSyncResultKind.SENT
                    }
                }

                SyncRunOutcome.TokenRevoked, SyncRunOutcome.Unpaired -> {
                    ManualSyncResultKind.FAILED
                }
            }
        val message = formatManualSummary(outcome, kind, firstFailedSourceId)
        return ManualSyncResult(
            eventId = nowMs,
            deviceId = deviceId,
            kind = kind,
            message = message,
            affectedSourceId = firstFailedSourceId,
        )
    }

    private fun formatManualSummary(
        outcome: SyncRunOutcome,
        kind: ManualSyncResultKind,
        firstFailedSourceId: SyncSourceId?,
    ): String =
        when (outcome) {
            is SyncRunOutcome.Retry -> {
                outcome.retryAfterSeconds?.let { seconds ->
                    "Rate limited by server - retrying in ${seconds}s"
                } ?: "Sync temporarily failed - retrying automatically"
            }

            is SyncRunOutcome.Completed -> {
                when (kind) {
                    ManualSyncResultKind.PARTIAL_FAILURE -> {
                        val failedName =
                            when (firstFailedSourceId) {
                                SyncSourceId.HEALTH_CONNECT -> "Health Connect"
                                SyncSourceId.SCREEN_TIME -> "Screen Time"
                                null -> "a source"
                            }
                        "Sent partial update - $failedName failed."
                    }

                    ManualSyncResultKind.FAILED -> {
                        "Sync finished with an error. Check source details."
                    }

                    ManualSyncResultKind.NO_ELIGIBLE_SOURCE -> {
                        "Enable a ready data source to sync."
                    }

                    ManualSyncResultKind.UP_TO_DATE -> {
                        "Up to date - no new changes"
                    }

                    ManualSyncResultKind.SENT -> {
                        if (outcome.syncedCount == 1) {
                            "Synced with TRMNL plugin"
                        } else {
                            "Synced ${outcome.syncedCount} summaries with TRMNL plugin"
                        }
                    }

                    ManualSyncResultKind.RETRY_SCHEDULED -> {
                        "Sync temporarily failed - retrying automatically"
                    }
                }
            }

            SyncRunOutcome.TokenRevoked -> {
                "Device unpaired"
            }

            SyncRunOutcome.Unpaired -> {
                "Pair a display first"
            }
        }

    private suspend fun isSamePairing(expected: PairingCredentials): Boolean {
        val current = credentialStore.credentials.firstOrNull() ?: return false
        return current.deviceId == expected.deviceId &&
            current.ingestToken == expected.ingestToken &&
            current.baseUrl == expected.baseUrl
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

    companion object {
        /** Upper bound (24h) on server-supplied `Retry-After` to prevent millisecond overflow or unbounded delays. */
        const val MAX_RETRY_AFTER_SECONDS = 86_400L
    }
}
