package us.trmnl.companion.core.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Records scheduling requests. Tests drive the observed work state explicitly. */
class FakeSyncScheduler : SyncScheduler {
    data class PeriodicRequest(
        val intervalMinutes: Long,
        val replace: Boolean,
    )

    data class DelayedRetryRequest(
        val delaySeconds: Long,
        val isManual: Boolean,
    )

    private val recordedPeriodicRequests = mutableListOf<PeriodicRequest>()
    private val recordedDelayedRetryRequests = mutableListOf<DelayedRetryRequest>()
    private val manualSyncRunning = MutableStateFlow(false)
    private val delayedRetryActive = MutableStateFlow(false)

    val periodicRequests: List<PeriodicRequest> get() = recordedPeriodicRequests.toList()
    val delayedRetryRequests: List<DelayedRetryRequest> get() = recordedDelayedRetryRequests.toList()

    var immediateSyncCount = 0
        private set

    var cancelled = false
        private set

    override fun observeManualSyncRunning(): Flow<Boolean> = manualSyncRunning.asStateFlow()

    override fun observeDelayedRetryActive(): Flow<Boolean> = delayedRetryActive.asStateFlow()

    fun setManualSyncRunning(running: Boolean) {
        manualSyncRunning.value = running
    }

    fun setDelayedRetryActive(active: Boolean) {
        delayedRetryActive.value = active
    }

    override fun schedulePeriodicSync(
        intervalMinutes: Long,
        replace: Boolean,
    ) {
        recordedPeriodicRequests += PeriodicRequest(intervalMinutes, replace)
    }

    override fun triggerImmediateSync() {
        immediateSyncCount++
    }

    override fun scheduleDelayedRetry(
        delaySeconds: Long,
        isManual: Boolean,
    ) {
        recordedDelayedRetryRequests += DelayedRetryRequest(delaySeconds, isManual)
    }

    override fun cancelAll() {
        cancelled = true
    }
}
