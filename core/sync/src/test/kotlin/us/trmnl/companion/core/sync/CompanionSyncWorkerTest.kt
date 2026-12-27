package us.trmnl.companion.core.sync

import android.content.Context
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.CompanionDefaults
import us.trmnl.companion.core.model.PairingCredentials
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.network.SyncApiResult
import us.trmnl.companion.core.security.FakeCredentialStore

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class CompanionSyncWorkerTest {
    private val credentials =
        PairingCredentials(
            deviceId = "test-device",
            ingestToken = "test-token",
            baseUrl = CompanionDefaults.DEFAULT_BASE_URL,
            pairedAtEpochMs = 1_000L,
        )

    @Test
    fun `missing manual flag runs periodic sync and a skipped source succeeds`() =
        runTest {
            val api = FakeCompanionApiClient(SyncApiResult.Success("2026-12-23", 60))

            val worker = worker(api, status = SourceStatus.BackgroundPermissionMissing)

            assertThat(worker.doWork()).isEqualTo(ListenableWorker.Result.success())
            assertThat(api.syncCalls).isEqualTo(0)
        }

    @Test
    fun `manual work can sync without background permission`() =
        runTest {
            val api = FakeCompanionApiClient(SyncApiResult.Success("2026-12-23", 60))
            val worker =
                worker(
                    api,
                    status = SourceStatus.BackgroundPermissionMissing,
                    input = workDataOf(CompanionSyncWorker.KEY_IS_MANUAL to true),
                )

            assertThat(worker.doWork()).isEqualTo(ListenableWorker.Result.success())
            assertThat(api.syncCalls).isEqualTo(1)
        }

    @Test
    fun `transient upload failure returns a WorkManager retry`() =
        runTest {
            val api = FakeCompanionApiClient(SyncApiResult.RetryableError("offline"))

            assertThat(worker(api).doWork()).isEqualTo(ListenableWorker.Result.retry())
            assertThat(api.syncCalls).isEqualTo(1)
        }

    @Test
    fun `revoked token stops retries and cancels scheduled sync`() =
        runTest {
            val api = FakeCompanionApiClient(SyncApiResult.Unauthorized("Revoked"))
            val scheduler = FakeSyncScheduler()

            assertThat(worker(api, scheduler = scheduler).doWork()).isEqualTo(ListenableWorker.Result.success())
            assertThat(scheduler.cancelled).isTrue()
        }

    @Test
    fun `rate limited sync with Retry-After schedules delayed retry instead of WorkManager backoff`() =
        runTest {
            val api = FakeCompanionApiClient(SyncApiResult.RateLimited(retryAfterSeconds = 180L, message = "Slow down"))
            val scheduler = FakeSyncScheduler()

            assertThat(worker(api, scheduler = scheduler).doWork()).isEqualTo(ListenableWorker.Result.success())
            assertThat(scheduler.delayedRetrySeconds).isEqualTo(180L)
            assertThat(scheduler.delayedRetryIsManual).isFalse()
            assertThat(api.syncCalls).isEqualTo(1)
        }

    @Test
    fun `unpaired sync completes without uploading`() =
        runTest {
            val api = FakeCompanionApiClient(SyncApiResult.Success("2026-12-23", 60))

            assertThat(worker(api, paired = false).doWork()).isEqualTo(ListenableWorker.Result.success())
            assertThat(api.syncCalls).isEqualTo(0)
        }

    private fun worker(
        api: FakeCompanionApiClient,
        status: SourceStatus = SourceStatus.Ready,
        input: Data = Data.EMPTY,
        scheduler: FakeSyncScheduler = FakeSyncScheduler(),
        paired: Boolean = true,
    ): CompanionSyncWorker {
        val source =
            FakeSyncSource(
                id = SyncSourceId.HEALTH_CONNECT,
                status = status,
                collectResult = CollectResult.Success("{}", 2, "test-hash"),
            )
        val engine =
            SyncEngine(
                FakeCredentialStore(credentials.takeIf { paired }),
                FakeSyncPreferencesRepository(enabled = setOf(source.id)),
                api,
                scheduler,
                setOf(source),
            )
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker =
                    CompanionSyncWorker(
                        appContext,
                        workerParameters,
                        engine,
                        FakeStaleSyncNotifier(),
                        scheduler,
                    )
            }

        return TestListenableWorkerBuilder<CompanionSyncWorker>(RuntimeEnvironment.getApplication(), inputData = input)
            .setWorkerFactory(factory)
            .build()
    }
}
