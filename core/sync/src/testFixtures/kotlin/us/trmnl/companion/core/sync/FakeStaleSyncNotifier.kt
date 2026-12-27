package us.trmnl.companion.core.sync

import java.time.Instant

class FakeStaleSyncNotifier : StaleSyncNotifier {
    var evaluateCount = 0
        private set

    var clearCount = 0
        private set

    override suspend fun evaluateAndNotify(now: Instant) {
        evaluateCount++
    }

    override fun clearNotification() {
        clearCount++
    }
}
