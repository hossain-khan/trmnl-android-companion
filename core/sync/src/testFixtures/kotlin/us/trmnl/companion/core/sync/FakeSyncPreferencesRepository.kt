package us.trmnl.companion.core.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncSourceId

/**
 * In-memory sync preferences for unit tests. Initial history is newest first.
 * [beforeClearHistory] lets a test pause the clear before its changes become visible.
 */
class FakeSyncPreferencesRepository(
    enabled: Set<SyncSourceId> = emptySet(),
    initialHistory: List<SyncLogEntry> = emptyList(),
    private val beforeClearHistory: suspend () -> Unit = {},
) : SyncPreferencesRepository {
    private data class State(
        val metadata: Map<SyncSourceId, SourceSyncMetadata>,
        val history: List<SyncLogEntry>,
        val historyEventId: Long,
        val manualResult: ManualSyncResult? = null,
        val manualEventId: Long = 0L,
        val unpairedReason: String? = null,
        val intervalMinutes: Long = SyncScheduler.DEFAULT_INTERVAL_MINUTES,
        val alertsEnabled: Boolean = false,
        val onboardingCompleted: Boolean = false,
        val rateLimitedUntil: Long? = null,
        val failures: Map<SyncSourceId, Int> = noFailures,
    )

    private val historySize = initialHistory.size.coerceAtMost(SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES)
    private val state =
        MutableStateFlow(
            State(
                metadata = SyncSourceId.entries.associateWith { id -> SourceSyncMetadata(id, enabled = id in enabled) },
                history =
                    initialHistory.take(historySize).mapIndexed { index, entry ->
                        entry.copy(eventId = (historySize - index).toLong())
                    },
                historyEventId = historySize.toLong(),
            ),
        )

    override val unpairedReason = observe { it.unpairedReason }
    override val syncIntervalMinutes = observe { it.intervalMinutes }
    override val syncHistory = observe { it.history }
    override val staleSyncAlertsEnabled = observe { it.alertsEnabled }
    override val lastManualSyncResult = observe { it.manualResult }
    override val hasCompletedOnboarding = observe { it.onboardingCompleted }
    override val rateLimitedUntilEpochMs = observe { it.rateLimitedUntil }

    override fun observeAllMetadata(): Flow<Map<SyncSourceId, SourceSyncMetadata>> = observe { it.metadata }

    override fun observeConsecutiveFailures(): Flow<Map<SyncSourceId, Int>> = observe { it.failures }

    override suspend fun setSourceEnabled(
        sourceId: SyncSourceId,
        enabled: Boolean,
    ) {
        state.update { current ->
            current.copy(metadata = current.metadata + (sourceId to current.metadata.getValue(sourceId).copy(enabled = enabled)))
        }
    }

    override suspend fun recordSyncSuccess(
        sourceId: SyncSourceId,
        epochMs: Long,
        contentHash: String,
    ) {
        state.update { current ->
            val metadata =
                current.metadata.getValue(sourceId).copy(
                    lastSyncEpochMs = epochMs,
                    lastContentHash = contentHash,
                    lastError = null,
                )
            current.copy(metadata = current.metadata + (sourceId to metadata), failures = current.failures + (sourceId to 0))
        }
    }

    override suspend fun recordSyncError(
        sourceId: SyncSourceId,
        error: String,
    ) {
        state.update { current ->
            val metadata = current.metadata.getValue(sourceId).copy(lastError = error)
            current.copy(
                metadata = current.metadata + (sourceId to metadata),
                failures = current.failures + (sourceId to (current.failures.getValue(sourceId) + 1)),
            )
        }
    }

    override suspend fun setUnpairedReason(reason: String?) {
        state.update { it.copy(unpairedReason = reason) }
    }

    override suspend fun setSyncIntervalMinutes(minutes: Long) {
        state.update { it.copy(intervalMinutes = minutes.coerceAtLeast(SyncScheduler.MIN_INTERVAL_MINUTES)) }
    }

    override suspend fun appendSyncLog(entry: SyncLogEntry) {
        state.update { current ->
            val nextId = current.historyEventId + 1L
            val history = (listOf(entry.copy(eventId = nextId)) + current.history).take(SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES)
            current.copy(history = history, historyEventId = nextId)
        }
    }

    override suspend fun clearSyncHistory() {
        beforeClearHistory()
        state.update { it.copy(history = emptyList(), manualResult = null, failures = noFailures) }
    }

    override suspend fun resetPairingState() {
        state.update { current ->
            current.copy(
                history = emptyList(),
                manualResult = null,
                rateLimitedUntil = null,
                failures = noFailures,
                metadata = current.metadata.mapValues { (id, metadata) -> SourceSyncMetadata(id, enabled = metadata.enabled) },
            )
        }
    }

    override suspend fun setStaleSyncAlertsEnabled(enabled: Boolean) {
        state.update { it.copy(alertsEnabled = enabled) }
    }

    override suspend fun setLastManualSyncResult(result: ManualSyncResult?) {
        state.update { current ->
            if (result == null) {
                current.copy(manualResult = null)
            } else {
                val nextId = maxOf(result.eventId, current.manualEventId + 1L)
                current.copy(manualResult = result.copy(eventId = nextId), manualEventId = nextId)
            }
        }
    }

    override suspend fun acknowledgeManualSyncAnimation(eventId: Long) {
        state.update { current ->
            val result = current.manualResult
            if (result?.eventId == eventId) {
                current.copy(manualResult = result.copy(animationAcknowledged = true))
            } else {
                current
            }
        }
    }

    override suspend fun clearLastManualSyncResultIfMatching(eventId: Long) {
        state.update { current ->
            if (current.manualResult?.eventId == eventId) current.copy(manualResult = null) else current
        }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        state.update { it.copy(onboardingCompleted = completed) }
    }

    override suspend fun setRateLimitedUntilEpochMs(epochMs: Long?) {
        state.update { current ->
            val deadline = epochMs?.let { maxOf(current.rateLimitedUntil ?: it, it) }
            current.copy(rateLimitedUntil = deadline)
        }
    }

    private fun <T> observe(select: (State) -> T): Flow<T> = state.map(select).distinctUntilChanged()

    private companion object {
        val noFailures = SyncSourceId.entries.associateWith { 0 }
    }
}
