package us.trmnl.companion.core.sync

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.ManualSyncResultKind
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.network.FakeCompanionApiClient
import us.trmnl.companion.core.network.SyncApiResult
import us.trmnl.companion.core.security.FakeCredentialStore
import java.time.Instant

class SyncEngineTest {
    private val credentials =
        PairingCredentials(
            deviceId = "dev-1",
            ingestToken = "tc_live_abc",
            baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
            pairedAtEpochMs = 1_000L,
        )

    @Test
    fun `syncs enabled source and skips unchanged content hash on periodic run`() =
        runTest {
            val payload = """{"schemaVersion":1,"date":"2026-12-23"}"""
            val hash = ContentHasher.sha256Hex(payload)
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.HEALTH_CONNECT))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.Success("2026-12-23", 60))
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.HEALTH_CONNECT,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success(payload, payload.length, hash),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            val firstRun = engine.runSync(isManual = false, now = Instant.ofEpochMilli(5_000L))
            assertThat(firstRun).isEqualTo(
                SyncRunOutcome.Completed(syncedCount = 1, skippedCount = 0, nextRecommendedSyncMinutes = 60),
            )
            assertThat(api.syncCalls).isEqualTo(1)

            // Second periodic run with identical hash is deduplicated
            val secondRun = engine.runSync(isManual = false, now = Instant.ofEpochMilli(6_000L))
            assertThat(secondRun).isEqualTo(
                SyncRunOutcome.Completed(
                    syncedCount = 0,
                    skippedCount = 1,
                    nextRecommendedSyncMinutes = null,
                    unchangedCount = 1,
                ),
            )
            assertThat(api.syncCalls).isEqualTo(1)

            // Manual run bypasses dedup while reporting unchanged status for UI feedback
            val manualRun = engine.runSync(isManual = true, now = Instant.ofEpochMilli(7_000L))
            assertThat(manualRun).isEqualTo(
                SyncRunOutcome.Completed(
                    syncedCount = 1,
                    skippedCount = 0,
                    nextRecommendedSyncMinutes = 60,
                    unchangedCount = 1,
                ),
            )
            assertThat(api.syncCalls).isEqualTo(2)
            assertThat(prefs.lastManualSyncResult.first()?.message).isEqualTo("Up to date - no new changes")
            assertThat(prefs.syncHistory.first()).hasSize(3)
        }

    @Test
    fun `disabled source is never collected or uploaded in periodic or manual sync`() =
        runTest {
            val enabledSource =
                FakeSyncSource(
                    id = SyncSourceId.HEALTH_CONNECT,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "health-hash"),
                )
            val disabledSource =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "screen-time-hash"),
                )
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.Success("2026-12-23", 60))
            val engine =
                SyncEngine(
                    FakeCredentialStore(credentials),
                    FakeSyncPreferencesRepository(enabled = setOf(enabledSource.id)),
                    api,
                    FakeSyncScheduler(),
                    setOf(enabledSource, disabledSource),
                )

            val firstExpected =
                SyncRunOutcome.Completed(syncedCount = 1, skippedCount = 1, nextRecommendedSyncMinutes = 60)
            val secondExpected =
                SyncRunOutcome.Completed(
                    syncedCount = 1,
                    skippedCount = 1,
                    nextRecommendedSyncMinutes = 60,
                    unchangedCount = 1,
                )
            assertThat(engine.runSync(isManual = false)).isEqualTo(firstExpected)
            assertThat(engine.runSync(isManual = true)).isEqualTo(secondExpected)
            assertThat(enabledSource.collectionCount).isEqualTo(2)
            assertThat(disabledSource.collectionCount).isEqualTo(0)
            assertThat(api.uploadedSourceIds).containsExactly(enabledSource.id, enabledSource.id)
        }

    @Test
    fun `401 unauthorized clears credentials cancels work and records unpaired reason`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.SCREEN_TIME))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.Unauthorized("Token revoked"))
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "hash-1"),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            val outcome = engine.runSync(isManual = false)

            assertThat(outcome).isEqualTo(SyncRunOutcome.TokenRevoked)
            assertThat(store.credentials.first()).isNull()
            assertThat(prefs.unpairedReason.first()).isEqualTo("Token revoked")
            assertThat(scheduler.cancelled).isTrue()
        }

    @Test
    fun `429 rate limit returns retry with retry-after`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.SCREEN_TIME))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.RateLimited(120L, "Rate limited"))
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "hash-1"),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            val outcome = engine.runSync(isManual = false)

            assertThat(outcome).isEqualTo(SyncRunOutcome.Retry(retryAfterSeconds = 120L))
        }

    @Test
    fun `background permission missing skips periodic run but runs manual sync`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.HEALTH_CONNECT))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.Success("2026-12-23", 60))
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.HEALTH_CONNECT,
                    status = SourceStatus.BackgroundPermissionMissing,
                    collectResult = CollectResult.Success("{}", 2, "hash-1"),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            val periodic = engine.runSync(isManual = false)
            assertThat(periodic).isEqualTo(
                SyncRunOutcome.Completed(syncedCount = 0, skippedCount = 1, nextRecommendedSyncMinutes = null),
            )

            val manual = engine.runSync(isManual = true)
            assertThat(manual).isEqualTo(
                SyncRunOutcome.Completed(syncedCount = 1, skippedCount = 0, nextRecommendedSyncMinutes = 60),
            )
        }

    @Test
    fun `delayed 401 from an old token does not clear newly saved credentials`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val newCredentials =
                PairingCredentials(
                    deviceId = "dev-2",
                    ingestToken = "tc_live_new",
                    baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
                    pairedAtEpochMs = 2_000L,
                )
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.SCREEN_TIME))
            val api =
                FakeCompanionApiClient(
                    syncResult = SyncApiResult.Unauthorized("Old token revoked"),
                    onSync = {
                        // Simulate user re-pairing while the previous sync request was in flight.
                        store.save(newCredentials)
                        SyncApiResult.Unauthorized("Old token revoked")
                    },
                )
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "hash-1"),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            val outcome = engine.runSync(isManual = false)

            assertThat(outcome).isEqualTo(SyncRunOutcome.Unpaired)
            assertThat(store.credentials.first()).isEqualTo(newCredentials)
            assertThat(prefs.unpairedReason.first()).isNull()
            assertThat(scheduler.cancelled).isFalse()
        }

    @Test
    fun `429 on first source stops remaining sources and enforces cooldown until Retry-After expires`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val prefs =
                FakeSyncPreferencesRepository(
                    enabled = setOf(SyncSourceId.HEALTH_CONNECT, SyncSourceId.SCREEN_TIME),
                )
            var currentResult: SyncApiResult = SyncApiResult.RateLimited(retryAfterSeconds = 120L, message = "Slow down")
            val api =
                FakeCompanionApiClient(
                    syncResult = currentResult,
                    onSync = { currentResult },
                )
            val scheduler = FakeSyncScheduler()
            val healthSource =
                FakeSyncSource(
                    id = SyncSourceId.HEALTH_CONNECT,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "health-hash"),
                )
            val screenSource =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "screen-hash"),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(healthSource, screenSource))

            val start = Instant.ofEpochMilli(10_000L)
            val firstOutcome = engine.runSync(isManual = false, now = start)
            assertThat(firstOutcome).isEqualTo(SyncRunOutcome.Retry(retryAfterSeconds = 120L))
            // Second source must not execute after shared quota 429 on first source.
            assertThat(api.uploadedSourceIds).containsExactly(SyncSourceId.HEALTH_CONNECT)
            assertThat(prefs.rateLimitedUntilEpochMs.first()).isEqualTo(130_000L)

            // During cooldown, no sources are called and remaining seconds are returned.
            val duringCooldown = engine.runSync(isManual = false, now = Instant.ofEpochMilli(40_000L))
            assertThat(duringCooldown).isEqualTo(SyncRunOutcome.Retry(retryAfterSeconds = 90L))
            assertThat(api.syncCalls).isEqualTo(1)

            // Once cooldown expires, sync resumes and clears the cooldown.
            currentResult = SyncApiResult.Success("2026-12-23", 60)
            val afterCooldown = engine.runSync(isManual = false, now = Instant.ofEpochMilli(130_000L))
            assertThat(afterCooldown).isEqualTo(
                SyncRunOutcome.Completed(syncedCount = 2, skippedCount = 0, nextRecommendedSyncMinutes = 60),
            )
            assertThat(prefs.rateLimitedUntilEpochMs.first()).isNull()
            assertThat(api.syncCalls).isEqualTo(3)
        }

    @Test
    fun `resetPairingState resets dedup hashes so first background upload on a new pairing is not skipped`() =
        runTest {
            val payload = """{"schemaVersion":1,"date":"2026-12-23"}"""
            val hash = ContentHasher.sha256Hex(payload)
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.HEALTH_CONNECT))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.Success("2026-12-23", 60))
            val scheduler = FakeSyncScheduler()
            val source =
                FakeSyncSource(
                    id = SyncSourceId.HEALTH_CONNECT,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success(payload, payload.length, hash),
                )
            val engine = SyncEngine(store, prefs, api, scheduler, setOf(source))

            assertThat(engine.runSync(isManual = false, now = Instant.ofEpochMilli(5_000L)))
                .isEqualTo(SyncRunOutcome.Completed(syncedCount = 1, skippedCount = 0, nextRecommendedSyncMinutes = 60))
            assertThat(api.syncCalls).isEqualTo(1)

            // Re-pairing resets pairing-scoped sync state & dedup hashes.
            prefs.resetPairingState()

            // Identical payload must upload on the new pairing instead of being skipped as UNCHANGED.
            assertThat(engine.runSync(isManual = false, now = Instant.ofEpochMilli(6_000L)))
                .isEqualTo(SyncRunOutcome.Completed(syncedCount = 1, skippedCount = 0, nextRecommendedSyncMinutes = 60))
            assertThat(api.syncCalls).isEqualTo(2)
        }

    @Test
    fun `extreme Retry-After value is clamped to avoid millisecond overflow`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val prefs = FakeSyncPreferencesRepository(enabled = setOf(SyncSourceId.SCREEN_TIME))
            val api = FakeCompanionApiClient(syncResult = SyncApiResult.RateLimited(Long.MAX_VALUE, "Rate limited"))
            val source =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "hash-1"),
                )
            val engine = SyncEngine(store, prefs, api, FakeSyncScheduler(), setOf(source))

            val now = Instant.ofEpochMilli(10_000L)
            val outcome = engine.runSync(isManual = false, now = now)

            assertThat(outcome).isEqualTo(SyncRunOutcome.Retry(retryAfterSeconds = SyncEngine.MAX_RETRY_AFTER_SECONDS))
            assertThat(prefs.rateLimitedUntilEpochMs.first())
                .isEqualTo(10_000L + SyncEngine.MAX_RETRY_AFTER_SECONDS * 1_000L)
        }

    @Test
    fun `manual runs record typed results while background runs remain quiet`() =
        runTest {
            val store = FakeCredentialStore(credentials)
            val prefs =
                FakeSyncPreferencesRepository(
                    enabled = setOf(SyncSourceId.HEALTH_CONNECT, SyncSourceId.SCREEN_TIME),
                )
            var healthResult: SyncApiResult = SyncApiResult.Success("2026-12-23", 60)
            var screenResult: SyncApiResult = SyncApiResult.Success("2026-12-23", 60)
            val api =
                FakeCompanionApiClient(
                    syncResult = SyncApiResult.Success("2026-12-23", 60),
                    onSync = { id -> if (id == SyncSourceId.HEALTH_CONNECT) healthResult else screenResult },
                )
            val healthSource =
                FakeSyncSource(
                    id = SyncSourceId.HEALTH_CONNECT,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "hc-1"),
                )
            val screenSource =
                FakeSyncSource(
                    id = SyncSourceId.SCREEN_TIME,
                    status = SourceStatus.Ready,
                    collectResult = CollectResult.Success("{}", 2, "st-1"),
                )
            val engine = SyncEngine(store, prefs, api, FakeSyncScheduler(), setOf(healthSource, screenSource))

            // Background run does not emit a manual result
            engine.runSync(isManual = false, now = Instant.ofEpochMilli(1_000L))
            assertThat(prefs.lastManualSyncResult.first()).isNull()

            // Manual run with unchanged hashes emits UP_TO_DATE
            engine.runSync(isManual = true, now = Instant.ofEpochMilli(2_000L))
            val upToDate = prefs.lastManualSyncResult.first()
            assertThat(upToDate?.kind).isEqualTo(ManualSyncResultKind.UP_TO_DATE)
            assertThat(upToDate?.deviceId).isEqualTo(credentials.deviceId)

            // Fresh manual run after pairing reset emits SENT with monotonically increasing eventId
            prefs.resetPairingState()
            engine.runSync(isManual = true, now = Instant.ofEpochMilli(2_000L))
            val sent = prefs.lastManualSyncResult.first()
            assertThat(sent?.kind).isEqualTo(ManualSyncResultKind.SENT)
            assertThat(sent?.message).isEqualTo("Synced 2 summaries with TRMNL plugin")
            assertThat(sent!!.eventId).isGreaterThan(upToDate!!.eventId)

            // Mixed success + failure emits PARTIAL_FAILURE with affectedSourceId (never SENT)
            screenResult = SyncApiResult.ClientError("BAD_REQUEST", "Bad payload")
            engine.runSync(isManual = true, now = Instant.ofEpochMilli(3_000L))
            val partial = prefs.lastManualSyncResult.first()
            assertThat(partial?.kind).isEqualTo(ManualSyncResultKind.PARTIAL_FAILURE)
            assertThat(partial?.affectedSourceId).isEqualTo(SyncSourceId.SCREEN_TIME)
        }
}
