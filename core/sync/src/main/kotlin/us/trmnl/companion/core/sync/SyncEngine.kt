package us.trmnl.companion.core.sync

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
@SingleIn(AppScope::class)
@Inject
class SyncEngine(
    private val credentialStore: CredentialStore,
    private val syncPreferences: SyncPreferencesRepository,
    private val apiClient: CompanionApiClient,
    private val syncScheduler: SyncScheduler,
    private val syncSources: Set<SyncSource>,
    private val syncStateLock: SyncStateLock,
) {
    private val runLock = Mutex()

    suspend fun runSync(
        isManual: Boolean,
        now: Instant? = null,
    ): SyncRunOutcome = runSync(isManual, now, SyncRunOutcome.Unpaired) { it }

    // All WorkManager entry points share this engine. Finish worker effects under the pairing
    // lock so a superseded run cannot enqueue a retry or change notifications for a new pairing.
    internal suspend fun <T> runSync(
        isManual: Boolean,
        now: Instant? = null,
        supersededResult: T,
        finish: suspend (SyncRunOutcome) -> T,
    ): T =
        runLock.withLock {
            val credentials = syncStateLock.mutex.withLock { credentialStore.credentials.firstOrNull() }
            val outcome =
                if (credentials == null || credentials.ingestToken.isBlank()) {
                    SyncRunOutcome.Unpaired
                } else {
                    coroutineScope { runForPairing(credentials, isManual, now ?: Instant.now()) }
                }
            syncStateLock.mutex.withLock {
                val expected = if (outcome == SyncRunOutcome.TokenRevoked) null else credentials
                if (isSamePairing(expected)) finish(outcome) else supersededResult
            }
        }

    private suspend fun CoroutineScope.runForPairing(
        credentials: PairingCredentials,
        isManual: Boolean,
        now: Instant,
    ): SyncRunOutcome {
        val nowMs = now.toEpochMilli()
        syncStateLock.mutex.withLock {
            if (!isSamePairing(credentials)) return SyncRunOutcome.Unpaired

            val rateLimitedUntil = syncPreferences.rateLimitedUntilEpochMs.first()
            if (rateLimitedUntil != null && nowMs < rateLimitedUntil) {
                val remainingSeconds = ((rateLimitedUntil - nowMs) + 999L) / 1_000L
                val outcome = SyncRunOutcome.Retry(retryAfterSeconds = remainingSeconds)
                if (isManual) {
                    val result = buildManualResult(outcome, credentials.deviceId, nowMs, firstFailedSourceId = null)
                    syncPreferences.setLastManualSyncResult(result)
                }
                return outcome
            }
            if (rateLimitedUntil != null) syncPreferences.setRateLimitedUntilEpochMs(null)
        }

        var syncedCount = 0
        var skippedCount = 0
        var unchangedCount = 0
        var failedCount = 0
        var firstFailedSourceId: SyncSourceId? = null
        var shouldRetry = false
        var maxRetryAfterSeconds: Long? = null
        var recommendedIntervalMinutes: Int? = null

        for (source in syncSources.sortedBy { it.id.ordinal }) {
            val metadata =
                syncStateLock.mutex.withLock {
                    if (!isSamePairing(credentials)) return SyncRunOutcome.Unpaired
                    syncPreferences.observeAllMetadata().first()[source.id]
                }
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
            val collected = if (canSync) source.collectSnapshot(now) else null
            val hash =
                (collected as? CollectResult.Success)?.let {
                    it.contentHash.ifBlank { ContentHasher.sha256Hex(it.jsonPayload) }
                }
            val matchesPrevious = hash != null && hash == metadata.lastContentHash
            val apiResult =
                if (collected is CollectResult.Success && (isManual || !matchesPrevious)) {
                    val upload =
                        syncStateLock.mutex.withLock {
                            if (!isSamePairing(credentials)) return SyncRunOutcome.Unpaired
                            if (!isSourceEnabled(source.id)) {
                                skippedCount++
                                continue
                            }
                            // Enter the API call while dispatch is authorized. Release the lock
                            // at its first suspension so pairing and opt-in changes can proceed.
                            async(start = CoroutineStart.UNDISPATCHED) {
                                ensureActive()
                                apiClient.sync(
                                    baseUrl = credentials.baseUrl,
                                    sourceId = source.id,
                                    ingestToken = credentials.ingestToken,
                                    jsonPayload = collected.jsonPayload,
                                )
                            }
                        }
                    upload.await()
                } else {
                    null
                }

            syncStateLock.mutex.withLock {
                if (!isSamePairing(credentials)) return SyncRunOutcome.Unpaired
                if (apiResult == null && !isSourceEnabled(source.id)) {
                    skippedCount++
                    continue
                }

                when (collected) {
                    null -> {
                        skippedCount++
                        val reason =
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
                                reason = reason,
                            ),
                        )
                    }

                    is CollectResult.Success -> {
                        if (apiResult == null) {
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

                        when (apiResult) {
                            is SyncApiResult.Success -> {
                                syncedCount++
                                if (matchesPrevious) {
                                    unchangedCount++
                                }
                                syncPreferences.recordSyncSuccess(
                                    sourceId = source.id,
                                    epochMs = nowMs,
                                    contentHash = checkNotNull(hash),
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
                                return withContext(NonCancellable) {
                                    if (!credentialStore.clearIfMatching(credentials)) {
                                        SyncRunOutcome.Unpaired
                                    } else {
                                        syncPreferences.resetPairingState()
                                        syncPreferences.setUnpairedReason(apiResult.message)
                                        syncScheduler.cancelAll()
                                        SyncRunOutcome.TokenRevoked
                                    }
                                }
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

        return syncStateLock.mutex.withLock {
            if (!isSamePairing(credentials)) return SyncRunOutcome.Unpaired
            if (isManual) {
                val result = buildManualResult(outcome, credentials.deviceId, nowMs, firstFailedSourceId)
                syncPreferences.setLastManualSyncResult(result)
            }
            outcome
        }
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

    private suspend fun isSamePairing(expected: PairingCredentials?): Boolean = credentialStore.credentials.firstOrNull() == expected

    private suspend fun isSourceEnabled(sourceId: SyncSourceId): Boolean =
        syncPreferences.observeAllMetadata().first()[sourceId]?.enabled == true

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
