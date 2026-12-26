package us.trmnl.companion.core.sync

import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class WorkManagerSyncSchedulerTest {
    private lateinit var workManager: WorkManager
    private lateinit var scheduler: SyncScheduler

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
        scheduler = WorkManagerSyncScheduler(workManager)
    }

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    @Test
    fun `periodic work clamps the interval requires connectivity and keeps existing work`() {
        scheduler.schedulePeriodicSync(intervalMinutes = 1)

        val original = workInfo(SyncScheduler.PERIODIC_WORK_NAME)
        assertThat(original.state).isEqualTo(WorkInfo.State.ENQUEUED)
        assertThat(original.workerClassName).isEqualTo(CompanionSyncWorker::class.java.name)
        assertThat(original.constraints.requiredNetworkType).isEqualTo(NetworkType.CONNECTED)
        assertThat(original.periodicityInfo?.repeatIntervalMillis).isEqualTo(TimeUnit.MINUTES.toMillis(15))

        scheduler.schedulePeriodicSync(intervalMinutes = 90)
        assertThat(workInfo(SyncScheduler.PERIODIC_WORK_NAME)).isEqualTo(original)
    }

    @Test
    fun `manual sync is unique one-time work and reports pending until cancelled`() =
        runTest {
            assertThat(scheduler.observeManualSyncRunning().first()).isFalse()

            scheduler.triggerImmediateSync()
            val original = workInfo(SyncScheduler.MANUAL_WORK_NAME)
            assertThat(original.state).isEqualTo(WorkInfo.State.ENQUEUED)
            assertThat(original.workerClassName).isEqualTo(CompanionSyncWorker::class.java.name)
            assertThat(original.constraints.requiredNetworkType).isEqualTo(NetworkType.CONNECTED)
            assertThat(original.periodicityInfo).isNull()
            assertThat(scheduler.observeManualSyncRunning().first()).isTrue()

            scheduler.triggerImmediateSync()
            assertThat(workInfo(SyncScheduler.MANUAL_WORK_NAME)).isEqualTo(original)

            scheduler.schedulePeriodicSync(intervalMinutes = 90)
            assertThat(workInfo(SyncScheduler.PERIODIC_WORK_NAME).periodicityInfo?.repeatIntervalMillis)
                .isEqualTo(TimeUnit.MINUTES.toMillis(90))

            scheduler.cancelAll()

            assertThat(workInfo(SyncScheduler.MANUAL_WORK_NAME).state).isEqualTo(WorkInfo.State.CANCELLED)
            assertThat(workInfo(SyncScheduler.PERIODIC_WORK_NAME).state).isEqualTo(WorkInfo.State.CANCELLED)
            assertThat(scheduler.observeManualSyncRunning().first()).isFalse()
        }

    @Test
    fun `scheduleDelayedRetry enqueues unique delayed work and cancelAll cancels it`() =
        runTest {
            assertThat(scheduler.observeDelayedRetryActive().first()).isFalse()

            scheduler.scheduleDelayedRetry(delaySeconds = 180L, isManual = true)

            val retryWork = workInfo(SyncScheduler.RETRY_WORK_NAME)
            assertThat(retryWork.state).isEqualTo(WorkInfo.State.ENQUEUED)
            assertThat(retryWork.workerClassName).isEqualTo(CompanionSyncWorker::class.java.name)
            assertThat(retryWork.constraints.requiredNetworkType).isEqualTo(NetworkType.CONNECTED)
            assertThat(retryWork.initialDelayMillis).isEqualTo(TimeUnit.SECONDS.toMillis(180L))

            assertThat(scheduler.observeDelayedRetryActive().first()).isTrue()

            scheduler.cancelAll()
            assertThat(workInfo(SyncScheduler.RETRY_WORK_NAME).state).isEqualTo(WorkInfo.State.CANCELLED)
            assertThat(scheduler.observeDelayedRetryActive().first()).isFalse()
        }

    private fun workInfo(name: String): WorkInfo = workManager.getWorkInfosForUniqueWork(name).get(5, TimeUnit.SECONDS).single()
}
