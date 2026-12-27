package us.trmnl.companion.core.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import us.trmnl.companion.core.model.ManualSyncResult
import us.trmnl.companion.core.model.ManualSyncResultKind
import us.trmnl.companion.core.model.SyncLogEntry
import us.trmnl.companion.core.model.SyncLogOutcome
import us.trmnl.companion.core.model.SyncLogReason
import us.trmnl.companion.core.model.SyncSourceId

class DataStoreSyncPreferencesRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists enable toggles sync metadata errors and unpaired reason`() =
        runTest {
            val file = tempFolder.newFile("sync_prefs.preferences_pb")
            val dataStore =
                PreferenceDataStoreFactory.create(
                    scope = backgroundScope,
                    produceFile = { file },
                )
            val repo = DataStoreSyncPreferencesRepository(dataStore, SyncStateLock())

            val initial = repo.observeAllMetadata().first()
            assertThat(initial[SyncSourceId.HEALTH_CONNECT]?.enabled).isFalse()
            assertThat(repo.unpairedReason.first()).isNull()

            repo.setSourceEnabled(SyncSourceId.HEALTH_CONNECT, true)
            repo.recordSyncError(SyncSourceId.HEALTH_CONNECT, "Rate limited")
            var updated = repo.observeAllMetadata().first()[SyncSourceId.HEALTH_CONNECT]
            assertThat(updated?.enabled).isTrue()
            assertThat(updated?.lastError).isEqualTo("Rate limited")

            repo.recordSyncSuccess(SyncSourceId.HEALTH_CONNECT, epochMs = 99_000L, contentHash = "abc123")
            updated = repo.observeAllMetadata().first()[SyncSourceId.HEALTH_CONNECT]
            assertThat(updated?.lastSyncEpochMs).isEqualTo(99_000L)
            assertThat(updated?.lastContentHash).isEqualTo("abc123")
            assertThat(updated?.lastError).isNull()

            repo.setUnpairedReason("Token revoked")
            assertThat(repo.unpairedReason.first()).isEqualTo("Token revoked")

            repo.setUnpairedReason(null)
            assertThat(repo.unpairedReason.first()).isNull()

            assertThat(repo.hasCompletedOnboarding.first()).isFalse()
            repo.setOnboardingCompleted(true)
            assertThat(repo.hasCompletedOnboarding.first()).isTrue()

            repo.setRateLimitedUntilEpochMs(123_456L)
            assertThat(repo.rateLimitedUntilEpochMs.first()).isEqualTo(123_456L)
            // Shorter deadline from an overlapping worker must not shorten an active longer cooldown.
            repo.setRateLimitedUntilEpochMs(100_000L)
            assertThat(repo.rateLimitedUntilEpochMs.first()).isEqualTo(123_456L)

            // User-initiated Clear History preserves dedup hash, last sync time, and 429 cooldown.
            repo.clearSyncHistory()
            val afterHistoryClear = repo.observeAllMetadata().first()[SyncSourceId.HEALTH_CONNECT]
            assertThat(afterHistoryClear?.lastSyncEpochMs).isEqualTo(99_000L)
            assertThat(afterHistoryClear?.lastContentHash).isEqualTo("abc123")
            assertThat(repo.rateLimitedUntilEpochMs.first()).isEqualTo(123_456L)

            // Pairing reset clears dedup hash, last sync time, errors, and 429 cooldown.
            repo.resetPairingState()
            val afterReset = repo.observeAllMetadata().first()[SyncSourceId.HEALTH_CONNECT]
            assertThat(afterReset?.enabled).isTrue()
            assertThat(afterReset?.lastSyncEpochMs).isNull()
            assertThat(afterReset?.lastContentHash).isNull()
            assertThat(afterReset?.lastError).isNull()
            assertThat(repo.rateLimitedUntilEpochMs.first()).isNull()
            assertThat(repo.hasCompletedOnboarding.first()).isTrue()
        }

    @Test
    fun `persists manual sync result clears conditionally and preserves monotonic counter`() =
        runTest {
            val file = tempFolder.newFile("sync_prefs_manual_result.preferences_pb")
            val dataStore =
                PreferenceDataStoreFactory.create(
                    scope = backgroundScope,
                    produceFile = { file },
                )
            val repo = DataStoreSyncPreferencesRepository(dataStore, SyncStateLock())

            repo.setLastManualSyncResult(
                ManualSyncResult(
                    eventId = 1L,
                    deviceId = "dev-1",
                    kind = ManualSyncResultKind.PARTIAL_FAILURE,
                    message = "Synced 1 source; 1 failed",
                    affectedSourceId = SyncSourceId.HEALTH_CONNECT,
                ),
            )
            // Verify JSON round-trip including affectedSourceId through a fresh repository wrapper.
            val reloaded = DataStoreSyncPreferencesRepository(dataStore, SyncStateLock())
            val firstEvent = reloaded.lastManualSyncResult.first()
            assertThat(firstEvent?.eventId).isEqualTo(1L)
            assertThat(firstEvent?.affectedSourceId).isEqualTo(SyncSourceId.HEALTH_CONNECT)

            repo.setLastManualSyncResult(
                ManualSyncResult(
                    eventId = 1L,
                    deviceId = "dev-1",
                    kind = ManualSyncResultKind.UP_TO_DATE,
                    message = "Already up to date",
                ),
            )
            val secondEvent = repo.lastManualSyncResult.first()
            assertThat(secondEvent?.eventId).isEqualTo(2L)

            // Late acknowledgment of event A must leave newer event B intact.
            repo.acknowledgeManualSyncAnimation(eventId = 1L)
            repo.clearLastManualSyncResultIfMatching(eventId = 1L)
            assertThat(repo.lastManualSyncResult.first()).isEqualTo(secondEvent)

            repo.acknowledgeManualSyncAnimation(eventId = 2L)
            val acknowledged = repo.lastManualSyncResult.first()
            assertThat(acknowledged?.animationAcknowledged).isTrue()
            assertThat(acknowledged?.message).isEqualTo(secondEvent?.message)

            // clearSyncHistory() clears the typed result while retaining the monotonic ID counter.
            repo.clearSyncHistory()
            assertThat(repo.lastManualSyncResult.first()).isNull()

            repo.setLastManualSyncResult(
                ManualSyncResult(
                    eventId = 1L,
                    deviceId = "dev-1",
                    kind = ManualSyncResultKind.SENT,
                    message = "Synced with TRMNL plugin",
                ),
            )
            val thirdEvent = repo.lastManualSyncResult.first()
            assertThat(thirdEvent?.eventId).isEqualTo(3L)

            // resetPairingState() clears the typed result without resetting the monotonic ID counter.
            repo.resetPairingState()
            assertThat(repo.lastManualSyncResult.first()).isNull()

            repo.setLastManualSyncResult(
                ManualSyncResult(
                    eventId = 1L,
                    deviceId = "dev-2",
                    kind = ManualSyncResultKind.SENT,
                    message = "Synced with TRMNL plugin",
                ),
            )
            val fourthEvent = repo.lastManualSyncResult.first()
            assertThat(fourthEvent?.eventId).isEqualTo(4L)

            // Matching acknowledgment clears event 4.
            repo.clearLastManualSyncResultIfMatching(eventId = 4L)
            assertThat(repo.lastManualSyncResult.first()).isNull()
        }

    @Test
    fun `shared fake matches DataStore for clearing history and acknowledging results`() =
        runTest {
            val file = tempFolder.newFile("sync_fixture_contract.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
            val persisted = DataStoreSyncPreferencesRepository(dataStore, SyncStateLock())
            val fake = FakeSyncPreferencesRepository()
            val source = SyncSourceId.HEALTH_CONNECT
            val result = ManualSyncResult(1L, "dev-1", ManualSyncResultKind.SENT, "Synced")
            val entry = SyncLogEntry(timestampEpochMs = 123L, sourceId = source, outcome = SyncLogOutcome.FAILED)

            for (repo in listOf(persisted, fake)) {
                repo.setSourceEnabled(source, true)
                repo.recordSyncSuccess(source, epochMs = 123L, contentHash = "abc123")
                repo.recordSyncError(source, "Rate limited")
                repo.setRateLimitedUntilEpochMs(456L)
                repo.appendSyncLog(entry)
                repo.setLastManualSyncResult(result)
                repo.clearSyncHistory()
            }
            assertThat(fake.syncHistory.first()).isEqualTo(persisted.syncHistory.first())
            assertThat(fake.lastManualSyncResult.first()).isEqualTo(persisted.lastManualSyncResult.first())
            assertThat(fake.observeAllMetadata().first()).isEqualTo(persisted.observeAllMetadata().first())
            assertThat(fake.observeConsecutiveFailures().first()).isEqualTo(persisted.observeConsecutiveFailures().first())
            assertThat(fake.rateLimitedUntilEpochMs.first()).isEqualTo(persisted.rateLimitedUntilEpochMs.first())

            for (repo in listOf(persisted, fake)) {
                repo.setLastManualSyncResult(result)
                repo.acknowledgeManualSyncAnimation(eventId = 1L)
                repo.clearLastManualSyncResultIfMatching(eventId = 1L)
            }
            assertThat(fake.lastManualSyncResult.first()).isEqualTo(persisted.lastManualSyncResult.first())

            for (repo in listOf(persisted, fake)) {
                repo.acknowledgeManualSyncAnimation(eventId = 2L)
            }
            assertThat(fake.lastManualSyncResult.first()).isEqualTo(persisted.lastManualSyncResult.first())

            for (repo in listOf(persisted, fake)) {
                repo.resetPairingState()
                repo.appendSyncLog(entry)
                repo.setLastManualSyncResult(result)
            }
            assertThat(fake.syncHistory.first()).isEqualTo(persisted.syncHistory.first())
            assertThat(fake.lastManualSyncResult.first()).isEqualTo(persisted.lastManualSyncResult.first())
            assertThat(fake.observeAllMetadata().first()).isEqualTo(persisted.observeAllMetadata().first())
            assertThat(fake.rateLimitedUntilEpochMs.first()).isEqualTo(persisted.rateLimitedUntilEpochMs.first())
        }

    @Test
    fun `history assigns unique IDs and caps the log without reusing IDs after clear`() =
        runTest {
            val file = tempFolder.newFile("sync_history.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
            val repo = DataStoreSyncPreferencesRepository(dataStore, SyncStateLock())
            val entry =
                SyncLogEntry(
                    timestampEpochMs = 123L,
                    sourceId = SyncSourceId.HEALTH_CONNECT,
                    outcome = SyncLogOutcome.FAILED,
                    reason = SyncLogReason.RATE_LIMITED,
                )
            listOf(async { repo.appendSyncLog(entry) }, async { repo.appendSyncLog(entry) }).awaitAll()
            val initial = repo.syncHistory.first()
            assertThat(initial.map { it.eventId }).containsExactly(2L, 1L).inOrder()
            assertThat(initial.first().reason).isEqualTo(SyncLogReason.RATE_LIMITED)

            repeat(SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES) { repo.appendSyncLog(entry) }
            val capped = repo.syncHistory.first()
            assertThat(capped).hasSize(SyncPreferencesRepository.MAX_SYNC_HISTORY_ENTRIES)
            assertThat(capped.map { it.eventId }.distinct()).hasSize(capped.size)
            val newestId = capped.first().eventId

            repo.clearSyncHistory()
            assertThat(repo.syncHistory.first()).isEmpty()
            repo.appendSyncLog(entry)
            assertThat(
                repo.syncHistory
                    .first()
                    .single()
                    .eventId,
            ).isEqualTo(newestId + 1L)
        }
}
