package us.trmnl.companion.core.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.binding
import us.trmnl.companion.core.di.ApplicationContext

/**
 * Shared WorkManager worker delegating orchestration to [SyncEngine].
 */
@AssistedInject
class CompanionSyncWorker(
    @ApplicationContext context: Context,
    @Assisted params: WorkerParameters,
    private val syncEngine: SyncEngine,
    private val staleSyncNotifier: StaleSyncNotifier,
    private val syncScheduler: SyncScheduler,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val isManual = inputData.getBoolean(KEY_IS_MANUAL, false)
        return syncEngine.runSync(isManual = isManual, supersededResult = Result.success()) { outcome ->
            finishSync(outcome, isManual)
        }
    }

    private suspend fun finishSync(
        outcome: SyncRunOutcome,
        isManual: Boolean,
    ): Result {
        if (outcome is SyncRunOutcome.Unpaired || outcome is SyncRunOutcome.TokenRevoked) {
            staleSyncNotifier.clearNotification()
        } else {
            staleSyncNotifier.evaluateAndNotify()
        }
        return when (outcome) {
            is SyncRunOutcome.Retry -> {
                val delaySeconds = outcome.retryAfterSeconds
                if (delaySeconds != null && delaySeconds > 0L) {
                    // Honor the server's Retry-After interval instead of WorkManager's fixed 5-minute backoff.
                    syncScheduler.scheduleDelayedRetry(delaySeconds = delaySeconds, isManual = isManual)
                    Result.success()
                } else {
                    Result.retry()
                }
            }

            is SyncRunOutcome.Completed,
            SyncRunOutcome.Unpaired,
            SyncRunOutcome.TokenRevoked,
            -> {
                Result.success()
            }
        }
    }

    @WorkerKey(CompanionSyncWorker::class)
    @ContributesIntoMap(AppScope::class, binding = binding<WorkerInstanceFactory<*>>())
    @AssistedFactory
    interface Factory : WorkerInstanceFactory<CompanionSyncWorker>

    companion object {
        const val KEY_IS_MANUAL = "is_manual"
    }
}
