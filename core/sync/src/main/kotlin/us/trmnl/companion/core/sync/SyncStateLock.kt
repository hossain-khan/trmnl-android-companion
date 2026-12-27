package us.trmnl.companion.core.sync

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Coordinates pairing changes and sync state commits within the app process. */
@SingleIn(AppScope::class)
@Inject
class SyncStateLock {
    internal val mutex = Mutex()

    /** A started pairing change must finish updating local state even if its screen closes. */
    suspend fun updatePairing(update: suspend () -> Unit) {
        withContext(NonCancellable) {
            mutex.withLock { update() }
        }
    }
}
