package us.trmnl.companion.core.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/**
 * Schedules periodic and immediate WorkManager sync jobs and exposes running state for manual syncs.
 */
interface SyncScheduler {
    fun observeManualSyncRunning(): Flow<Boolean>

    /** Tracks the separate delayed retry job until it finishes or is cancelled. */
    fun observeDelayedRetryActive(): Flow<Boolean>

    fun schedulePeriodicSync(
        intervalMinutes: Long = DEFAULT_INTERVAL_MINUTES,
        replace: Boolean = false,
    )

    fun triggerImmediateSync()

    /**
     * Schedules a unique delayed one-time sync after a server-specified `Retry-After` interval
     * instead of relying on WorkManager's fixed exponential backoff.
     */
    fun scheduleDelayedRetry(
        delaySeconds: Long,
        isManual: Boolean = false,
    )

    fun cancelAll()

    companion object {
        const val DEFAULT_INTERVAL_MINUTES = 60L
        const val MIN_INTERVAL_MINUTES = 15L
        const val INITIAL_BACKOFF_MINUTES = 5L
        const val PERIODIC_WORK_NAME = "companion_periodic_sync"
        const val MANUAL_WORK_NAME = "companion_manual_sync"
        const val RETRY_WORK_NAME = "companion_rate_limit_retry"
    }
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class WorkManagerSyncScheduler(
    private val workManager: WorkManager,
) : SyncScheduler {
    override fun observeManualSyncRunning(): Flow<Boolean> = observeActiveWork(SyncScheduler.MANUAL_WORK_NAME)

    override fun observeDelayedRetryActive(): Flow<Boolean> = observeActiveWork(SyncScheduler.RETRY_WORK_NAME)

    private fun observeActiveWork(name: String): Flow<Boolean> =
        workManager.getWorkInfosForUniqueWorkFlow(name).map { infos ->
            infos.any { info -> info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.RUNNING }
        }

    override fun schedulePeriodicSync(
        intervalMinutes: Long,
        replace: Boolean,
    ) {
        val clampedMinutes = intervalMinutes.coerceAtLeast(SyncScheduler.MIN_INTERVAL_MINUTES)
        val request =
            PeriodicWorkRequestBuilder<CompanionSyncWorker>(
                repeatInterval = clampedMinutes,
                repeatIntervalTimeUnit = TimeUnit.MINUTES,
            ).setConstraints(connectedConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    SyncScheduler.INITIAL_BACKOFF_MINUTES,
                    TimeUnit.MINUTES,
                ).build()

        val policy =
            if (replace) {
                ExistingPeriodicWorkPolicy.UPDATE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            }
        workManager.enqueueUniquePeriodicWork(
            SyncScheduler.PERIODIC_WORK_NAME,
            policy,
            request,
        )
    }

    override fun triggerImmediateSync() {
        val request =
            OneTimeWorkRequestBuilder<CompanionSyncWorker>()
                .setInputData(workDataOf(CompanionSyncWorker.KEY_IS_MANUAL to true))
                .setConstraints(connectedConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    SyncScheduler.INITIAL_BACKOFF_MINUTES,
                    TimeUnit.MINUTES,
                ).build()
        workManager.enqueueUniqueWork(
            SyncScheduler.MANUAL_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override fun scheduleDelayedRetry(
        delaySeconds: Long,
        isManual: Boolean,
    ) {
        val clampedSeconds = delaySeconds.coerceIn(1L, SyncEngine.MAX_RETRY_AFTER_SECONDS)
        val request =
            OneTimeWorkRequestBuilder<CompanionSyncWorker>()
                .setInputData(workDataOf(CompanionSyncWorker.KEY_IS_MANUAL to isManual))
                .setInitialDelay(clampedSeconds, TimeUnit.SECONDS)
                .setConstraints(connectedConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    SyncScheduler.INITIAL_BACKOFF_MINUTES,
                    TimeUnit.MINUTES,
                ).build()
        workManager.enqueueUniqueWork(
            SyncScheduler.RETRY_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancelAll() {
        workManager.cancelUniqueWork(SyncScheduler.PERIODIC_WORK_NAME)
        workManager.cancelUniqueWork(SyncScheduler.MANUAL_WORK_NAME)
        workManager.cancelUniqueWork(SyncScheduler.RETRY_WORK_NAME)
    }

    private fun connectedConstraints(): Constraints =
        Constraints
            .Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
}
