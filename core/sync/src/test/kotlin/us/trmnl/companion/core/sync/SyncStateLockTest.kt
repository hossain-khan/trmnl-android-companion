package us.trmnl.companion.core.sync

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SyncStateLockTest {
    @Test
    fun `pairing update completes when its caller is cancelled while waiting for the lock`() =
        runTest {
            val stateLock = SyncStateLock()
            var updated = false

            val pairing =
                stateLock.mutex.withLock {
                    val job = launch { stateLock.updatePairing { updated = true } }
                    testScheduler.runCurrent()
                    job.cancel()
                    testScheduler.runCurrent()
                    assertThat(updated).isFalse()
                    job
                }

            pairing.join()
            assertThat(pairing.isCancelled).isTrue()
            assertThat(updated).isTrue()
        }
}
