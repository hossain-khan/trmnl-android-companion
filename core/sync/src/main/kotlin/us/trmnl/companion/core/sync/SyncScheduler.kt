package us.trmnl.companion.core.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import java.util.concurrent.TimeUnit

interface SyncScheduler {
    fun schedulePeriodicSync(intervalMinutes: Long = DEFAULT_INTERVAL_MINUTES)

    fun triggerImmediateSync()

    fun cancelAll()

    companion object {
        const val DEFAULT_INTERVAL_MINUTES = 60L
        const val MIN_INTERVAL_MINUTES = 15L
        const val INITIAL_BACKOFF_MINUTES = 5L
        const val PERIODIC_WORK_NAME = "companion_periodic_sync"
    }
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class WorkManagerSyncScheduler(
    private val workManager: WorkManager,
) : SyncScheduler {
    override fun schedulePeriodicSync(intervalMinutes: Long) {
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

        workManager.enqueueUniquePeriodicWork(
            SyncScheduler.PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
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
        workManager.enqueue(request)
    }

    override fun cancelAll() {
        workManager.cancelUniqueWork(SyncScheduler.PERIODIC_WORK_NAME)
    }

    private fun connectedConstraints(): Constraints =
        Constraints
            .Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
}
