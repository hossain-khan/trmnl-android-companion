package us.trmnl.companion.core.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import us.trmnl.companion.core.di.ApplicationContext
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncSourceId

/**
 * Stores per-source enablement toggles, last-sync metadata, content hashes, local sync history,
 * cadence preferences, alert toggles, and unpair notices in on-device Preferences DataStore
 * (`companion_sync_prefs`).
 *
 * Sync history (`syncHistory`) is capped at [MAX_SYNC_HISTORY_ENTRIES] (100) compact entries,
 * stays strictly on-device (never uploaded), and is cleared on user Clear, Disconnect, or re-pair.
 */
interface SyncPreferencesRepository {
    val unpairedReason: Flow<String?>
    val syncIntervalMinutes: Flow<Long>
    val syncHistory: Flow<List<SyncLogEntry>>
    val staleSyncAlertsEnabled: Flow<Boolean>
    val lastManualSyncResult: Flow<ManualSyncResult?>
    val hasCompletedOnboarding: Flow<Boolean>
    val rateLimitedUntilEpochMs: Flow<Long?>

    fun observeAllMetadata(): Flow<Map<SyncSourceId, SourceSyncMetadata>>

    fun observeConsecutiveFailures(): Flow<Map<SyncSourceId, Int>>

    suspend fun setSourceEnabled(
        sourceId: SyncSourceId,
        enabled: Boolean,
    )

    suspend fun recordSyncSuccess(
        sourceId: SyncSourceId,
        epochMs: Long,
        contentHash: String,
    )

    suspend fun recordSyncError(
        sourceId: SyncSourceId,
        error: String,
    )

    suspend fun setUnpairedReason(reason: String?)

    suspend fun setSyncIntervalMinutes(minutes: Long)

    suspend fun appendSyncLog(entry: SyncLogEntry)

    /** Clears user-visible sync activity history and failure counters without resetting pairing dedup/cooldown state. */
    suspend fun clearSyncHistory()

    /**
     * Resets all pairing-scoped sync state (history, manual summary, per-source hashes/timestamps/errors,
     * and shared 429 cooldown) when disconnecting, re-pairing, or handling token revocation.
     */
    suspend fun resetPairingState()

    suspend fun setStaleSyncAlertsEnabled(enabled: Boolean)

    /**
     * Persists or clears the latest typed manual sync result for one-shot dashboard feedback.
     * Implementations guarantee monotonically increasing [ManualSyncResult.eventId] values so
     * consecutive fast runs remain distinguishable.
     */
    suspend fun setLastManualSyncResult(result: ManualSyncResult?)

    /** Acknowledges the animation for this event while retaining its message. */
    suspend fun acknowledgeManualSyncAnimation(eventId: Long)

    /**
     * Atomically clears the stored manual sync result only if its [ManualSyncResult.eventId]
     * still matches [eventId], preventing a late acknowledgment from erasing a newer sync result.
     */
    suspend fun clearLastManualSyncResultIfMatching(eventId: Long)

    suspend fun setOnboardingCompleted(completed: Boolean)

    /**
     * Persists or clears the shared per-device HTTP 429 cooldown deadline (`Retry-After`)
     * so subsequent sync runs wait until the server quota window resets.
     */
    suspend fun setRateLimitedUntilEpochMs(epochMs: Long?)

    companion object {
        const val MAX_SYNC_HISTORY_ENTRIES = 100
        val SUPPORTED_INTERVALS_MINUTES = listOf(30L, 60L, 180L, 360L, 720L)
    }
}

/**
 * Metro bindings providing the Preferences DataStore-backed [SyncPreferencesRepository].
 */
@ContributesTo(AppScope::class)
@BindingContainer
object SyncPreferencesModule {
    @Provides
    @SingleIn(AppScope::class)
    fun provideSyncPreferencesRepository(
        @ApplicationContext context: Context,
        syncStateLock: SyncStateLock,
    ): SyncPreferencesRepository {
        val dataStore =
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("companion_sync_prefs") },
            )
        return DataStoreSyncPreferencesRepository(dataStore, syncStateLock)
    }
}

internal class DataStoreSyncPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
    private val syncStateLock: SyncStateLock,
) : SyncPreferencesRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val unpairedReasonKey = stringPreferencesKey("unpaired_reason")
    private val syncIntervalMinutesKey = longPreferencesKey("sync_interval_minutes")
    private val syncHistoryKey = stringPreferencesKey("sync_history_json")
    private val syncHistoryEventIdKey = longPreferencesKey("sync_history_event_id")
    private val staleSyncAlertsEnabledKey = booleanPreferencesKey("stale_sync_alerts_enabled")
    private val lastManualSyncResultKey = stringPreferencesKey("last_manual_sync_result_json")
    private val lastManualSyncEventIdKey = longPreferencesKey("last_manual_sync_event_id")
    private val hasCompletedOnboardingKey = booleanPreferencesKey("has_completed_onboarding")
    private val rateLimitedUntilEpochMsKey = longPreferencesKey("rate_limited_until_epoch_ms")

    override val unpairedReason: Flow<String?> =
        dataStore.data.map { prefs -> prefs[unpairedReasonKey] }

    override val syncIntervalMinutes: Flow<Long> =
        dataStore.data.map { prefs ->
            (prefs[syncIntervalMinutesKey] ?: SyncScheduler.DEFAULT_INTERVAL_MINUTES)
                .coerceAtLeast(SyncScheduler.MIN_INTERVAL_MINUTES)
        }

    override val syncHistory: Flow<List<SyncLogEntry>> =
        dataStore.data.map { prefs -> decodeHistory(prefs[syncHistoryKey]) }

    override val staleSyncAlertsEnabled: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[staleSyncAlertsEnabledKey] ?: false }

    override val lastManualSyncResult: Flow<ManualSyncResult?> =
        dataStore.data.map { prefs -> decodeManualResult(prefs[lastManualSyncResultKey]) }

    override val hasCompletedOnboarding: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[hasCompletedOnboardingKey] ?: false }

    override val rateLimitedUntilEpochMs: Flow<Long?> =
        dataStore.data.map { prefs -> prefs[rateLimitedUntilEpochMsKey] }

    override fun observeAllMetadata(): Flow<Map<SyncSourceId, SourceSyncMetadata>> =
        dataStore.data.map { prefs ->
            SyncSourceId.entries.associateWith { id ->
                SourceSyncMetadata(
                    sourceId = id,
                    enabled = prefs[enabledKey(id)] ?: false,
                    lastSyncEpochMs = prefs[lastSyncKey(id)],
                    lastContentHash = prefs[lastHashKey(id)],
                    lastError = prefs[lastErrorKey(id)],
                )
            }
        }

    override fun observeConsecutiveFailures(): Flow<Map<SyncSourceId, Int>> =
        dataStore.data.map { prefs ->
            SyncSourceId.entries.associateWith { id ->
                prefs[consecutiveFailuresKey(id)] ?: 0
            }
        }

    override suspend fun setSourceEnabled(
        sourceId: SyncSourceId,
        enabled: Boolean,
    ) {
        syncStateLock.mutex.withLock {
            dataStore.edit { prefs ->
                prefs[enabledKey(sourceId)] = enabled
            }
        }
    }

    override suspend fun recordSyncSuccess(
        sourceId: SyncSourceId,
        epochMs: Long,
        contentHash: String,
    ) {
        dataStore.edit { prefs ->
            prefs[lastSyncKey(sourceId)] = epochMs
            prefs[lastHashKey(sourceId)] = contentHash
            prefs.remove(lastErrorKey(sourceId))
            prefs[consecutiveFailuresKey(sourceId)] = 0
        }
    }

    override suspend fun recordSyncError(
        sourceId: SyncSourceId,
        error: String,
    ) {
        dataStore.edit { prefs ->
            prefs[lastErrorKey(sourceId)] = error
            prefs[consecutiveFailuresKey(sourceId)] = (prefs[consecutiveFailuresKey(sourceId)] ?: 0) + 1
        }
    }

    override suspend fun setUnpairedReason(reason: String?) {
        dataStore.edit { prefs ->
            if (reason == null) {
                prefs.remove(unpairedReasonKey)
            } else {
                prefs[unpairedReasonKey] = reason
            }
        }
    }

    override suspend fun setSyncIntervalMinutes(minutes: Long) {
        dataStore.edit { prefs ->
            prefs[syncIntervalMinutesKey] = minutes.coerceAtLeast(SyncScheduler.MIN_INTERVAL_MINUTES)
        }
    }

    override suspend fun appendSyncLog(entry: SyncLogEntry) {
        dataStore.edit { prefs ->
            val current = decodeHistory(prefs[syncHistoryKey])
            val eventId = (prefs[syncHistoryEventIdKey] ?: 0L) + 1L
            val updated = (listOf(entry.copy(eventId = eventId)) + current).take(SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES)
            prefs[syncHistoryKey] = json.encodeToString(updated)
            prefs[syncHistoryEventIdKey] = eventId
        }
    }

    override suspend fun clearSyncHistory() {
        dataStore.edit { prefs ->
            prefs.remove(syncHistoryKey)
            prefs.remove(lastManualSyncResultKey)
            SyncSourceId.entries.forEach { id ->
                prefs.remove(consecutiveFailuresKey(id))
            }
        }
    }

    override suspend fun resetPairingState() {
        dataStore.edit { prefs ->
            prefs.remove(syncHistoryKey)
            prefs.remove(lastManualSyncResultKey)
            prefs.remove(rateLimitedUntilEpochMsKey)
            SyncSourceId.entries.forEach { id ->
                prefs.remove(lastSyncKey(id))
                prefs.remove(lastHashKey(id))
                prefs.remove(lastErrorKey(id))
                prefs.remove(consecutiveFailuresKey(id))
            }
        }
    }

    override suspend fun setStaleSyncAlertsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[staleSyncAlertsEnabledKey] = enabled
        }
    }

    override suspend fun setLastManualSyncResult(result: ManualSyncResult?) {
        dataStore.edit { prefs ->
            if (result == null) {
                prefs.remove(lastManualSyncResultKey)
            } else {
                val previousId = prefs[lastManualSyncEventIdKey] ?: 0L
                val nextId = maxOf(result.eventId, previousId + 1L)
                val normalized = result.copy(eventId = nextId)
                prefs[lastManualSyncEventIdKey] = nextId
                prefs[lastManualSyncResultKey] = json.encodeToString(ManualSyncResult.serializer(), normalized)
            }
        }
    }

    override suspend fun acknowledgeManualSyncAnimation(eventId: Long) {
        dataStore.edit { prefs ->
            val result = decodeManualResult(prefs[lastManualSyncResultKey])
            if (result != null && result.eventId == eventId && !result.animationAcknowledged) {
                prefs[lastManualSyncResultKey] =
                    json.encodeToString(
                        ManualSyncResult.serializer(),
                        result.copy(animationAcknowledged = true),
                    )
            }
        }
    }

    override suspend fun clearLastManualSyncResultIfMatching(eventId: Long) {
        dataStore.edit { prefs ->
            val existing = decodeManualResult(prefs[lastManualSyncResultKey])
            if (existing?.eventId == eventId) {
                prefs.remove(lastManualSyncResultKey)
            }
        }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[hasCompletedOnboardingKey] = completed
        }
    }

    override suspend fun setRateLimitedUntilEpochMs(epochMs: Long?) {
        dataStore.edit { prefs ->
            if (epochMs == null) {
                prefs.remove(rateLimitedUntilEpochMsKey)
            } else {
                val existing = prefs[rateLimitedUntilEpochMsKey]
                prefs[rateLimitedUntilEpochMsKey] =
                    if (existing != null) maxOf(existing, epochMs) else epochMs
            }
        }
    }

    private fun decodeHistory(raw: String?): List<SyncLogEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<SyncLogEntry>>(raw) }.getOrDefault(emptyList())
    }

    private fun decodeManualResult(raw: String?): ManualSyncResult? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString(ManualSyncResult.serializer(), raw) }.getOrNull()
    }

    private fun enabledKey(id: SyncSourceId) = booleanPreferencesKey("source_${id.apiPath}_enabled")

    private fun lastSyncKey(id: SyncSourceId) = longPreferencesKey("source_${id.apiPath}_last_sync")

    private fun lastHashKey(id: SyncSourceId) = stringPreferencesKey("source_${id.apiPath}_last_hash")

    private fun lastErrorKey(id: SyncSourceId) = stringPreferencesKey("source_${id.apiPath}_last_error")

    private fun consecutiveFailuresKey(id: SyncSourceId) = intPreferencesKey("source_${id.apiPath}_consecutive_failures")
}
