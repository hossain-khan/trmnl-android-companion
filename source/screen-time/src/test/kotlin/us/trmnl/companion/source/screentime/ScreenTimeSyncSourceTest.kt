package us.trmnl.companion.source.screentime

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import java.time.Instant

class ScreenTimeSyncSourceTest {
    @Test
    fun `exposes metadata and reports Ready or PermissionRequired from reader`() =
        runTest {
            val grantedReader = FakeReader(granted = true)
            val grantedSource = ScreenTimeSyncSource(grantedReader, ScreenTimeCollector(grantedReader))

            assertThat(grantedSource.id).isEqualTo(SyncSourceId.SCREEN_TIME)
            assertThat(grantedSource.displayName).isEqualTo("Screen Time")
            assertThat(grantedSource.description).isNotEmpty()
            assertThat(grantedSource.defaultIntervalHours).isEqualTo(3L)
            assertThat(grantedSource.settingsScreen).isEqualTo(ScreenTimeSettingsScreen)
            assertThat(grantedSource.checkStatus()).isEqualTo(SourceStatus.Ready)

            val deniedReader = FakeReader(granted = false)
            val deniedSource = ScreenTimeSyncSource(deniedReader, ScreenTimeCollector(deniedReader))
            assertThat(deniedSource.checkStatus()).isEqualTo(SourceStatus.PermissionRequired)
        }

    @Test
    fun `collectSnapshot delegates to collector for granted and denied states`() =
        runTest {
            val now = Instant.parse("2026-12-27T15:00:00Z")
            val grantedReader = FakeReader(granted = true)
            val grantedSource = ScreenTimeSyncSource(grantedReader, ScreenTimeCollector(grantedReader))
            assertThat(grantedSource.collectSnapshot(now)).isInstanceOf(CollectResult.Success::class.java)

            val deniedReader = FakeReader(granted = false)
            val deniedSource = ScreenTimeSyncSource(deniedReader, ScreenTimeCollector(deniedReader))
            assertThat(deniedSource.collectSnapshot(now)).isEqualTo(CollectResult.PermissionDenied)
        }

    private class FakeReader(
        private val granted: Boolean,
    ) : UsageEventReader {
        override fun hasUsageAccessPermission(): Boolean = granted

        override fun readEvents(
            startMs: Long,
            endMs: Long,
        ): List<UsageEventRecord> = emptyList()

        override fun resolveCategoryName(packageName: String): String = AndroidUsageEventReader.CATEGORY_OTHER
    }
}
