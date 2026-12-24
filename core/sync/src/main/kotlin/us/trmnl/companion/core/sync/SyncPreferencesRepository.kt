package us.trmnl.companion.core.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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
import us.trmnl.companion.core.di.ApplicationContext
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncSourceId

/**
 * Stores per-source enablement toggles, last-sync metadata, content hashes, and unpair notices.
 */
interface SyncPreferencesRepository {
    val unpairedReason: Flow<String?>

    fun observeAllMetadata(): Flow<Map<SyncSourceId, SourceSyncMetadata>>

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
    ): SyncPreferencesRepository {
        val dataStore =
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile("companion_sync_prefs") },
            )
        return DataStoreSyncPreferencesRepository(dataStore)
    }
}

internal class DataStoreSyncPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : SyncPreferencesRepository {
    private val unpairedReasonKey = stringPreferencesKey("unpaired_reason")

    override val unpairedReason: Flow<String?> =
        dataStore.data.map { prefs -> prefs[unpairedReasonKey] }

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

    override suspend fun setSourceEnabled(
        sourceId: SyncSourceId,
        enabled: Boolean,
    ) {
        dataStore.edit { prefs ->
            prefs[enabledKey(sourceId)] = enabled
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
        }
    }

    override suspend fun recordSyncError(
        sourceId: SyncSourceId,
        error: String,
    ) {
        dataStore.edit { prefs ->
            prefs[lastErrorKey(sourceId)] = error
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

    private fun enabledKey(id: SyncSourceId) = booleanPreferencesKey("source_${id.apiPath}_enabled")

    private fun lastSyncKey(id: SyncSourceId) = longPreferencesKey("source_${id.apiPath}_last_sync")

    private fun lastHashKey(id: SyncSourceId) = stringPreferencesKey("source_${id.apiPath}_last_hash")

    private fun lastErrorKey(id: SyncSourceId) = stringPreferencesKey("source_${id.apiPath}_last_error")
}
