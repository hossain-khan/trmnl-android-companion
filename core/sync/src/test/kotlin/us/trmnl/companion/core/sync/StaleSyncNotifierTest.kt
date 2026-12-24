package us.trmnl.companion.core.sync

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncSourceId

class StaleSyncNotifierTest {
    @Test
    fun `returns null when no sources are enabled or all are healthy`() {
        val now = 100L * 60L * 60L * 1_000L
        val healthy =
            mapOf(
                SyncSourceId.HEALTH_CONNECT to
                    SourceSyncMetadata(
                        sourceId = SyncSourceId.HEALTH_CONNECT,
                        enabled = true,
                        lastSyncEpochMs = now - 60_000L,
                    ),
            )

        assertThat(StaleSyncNotifier.findAlertMessage(emptyMap(), emptyMap(), now)).isNull()
        assertThat(StaleSyncNotifier.findAlertMessage(healthy, emptyMap(), now)).isNull()
    }

    @Test
    fun `reports repeated failures for enabled sources`() {
        val meta =
            mapOf(
                SyncSourceId.SCREEN_TIME to
                    SourceSyncMetadata(sourceId = SyncSourceId.SCREEN_TIME, enabled = true),
            )
        val failures = mapOf(SyncSourceId.SCREEN_TIME to StaleSyncNotifier.FAILURE_THRESHOLD)

        val message = StaleSyncNotifier.findAlertMessage(meta, failures, nowEpochMs = 1_000L)

        assertThat(message).contains("Screen Time")
        assertThat(message).contains("failed")
    }

    @Test
    fun `reports stale source after 24 hours without sync`() {
        val now = StaleSyncNotifier.STALE_THRESHOLD_MS + 10_000L
        val meta =
            mapOf(
                SyncSourceId.HEALTH_CONNECT to
                    SourceSyncMetadata(
                        sourceId = SyncSourceId.HEALTH_CONNECT,
                        enabled = true,
                        lastSyncEpochMs = 1_000L,
                    ),
            )

        val message = StaleSyncNotifier.findAlertMessage(meta, emptyMap(), nowEpochMs = now)

        assertThat(message).contains("Health Connect")
        assertThat(message).contains("24 hours")
    }

    @Test
    fun `ignores disabled sources even when stale or failing`() {
        val now = StaleSyncNotifier.STALE_THRESHOLD_MS + 10_000L
        val meta =
            mapOf(
                SyncSourceId.HEALTH_CONNECT to
                    SourceSyncMetadata(
                        sourceId = SyncSourceId.HEALTH_CONNECT,
                        enabled = false,
                        lastSyncEpochMs = 1_000L,
                    ),
            )
        val failures = mapOf(SyncSourceId.HEALTH_CONNECT to 5)

        assertThat(StaleSyncNotifier.findAlertMessage(meta, failures, now)).isNull()
    }
}
