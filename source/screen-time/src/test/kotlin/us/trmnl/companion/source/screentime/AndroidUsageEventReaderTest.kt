package us.trmnl.companion.source.screentime

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AndroidUsageEventReaderTest {
    private val platform = FakeUsageEventPlatform()
    private val reader = AndroidUsageEventReader(platform)

    @Test
    fun `usage access requires an explicitly allowed app op`() {
        assertThat(reader.hasUsageAccessPermission()).isFalse()

        platform.mode = AppOpsManager.MODE_DEFAULT
        assertThat(reader.hasUsageAccessPermission()).isFalse()

        platform.mode = AppOpsManager.MODE_IGNORED
        assertThat(reader.hasUsageAccessPermission()).isFalse()

        platform.mode = AppOpsManager.MODE_ALLOWED
        assertThat(reader.hasUsageAccessPermission()).isTrue()
    }

    @Test
    fun `missing and empty event streams return no records`() {
        assertThat(reader.readEvents(100, 200)).isEmpty()

        platform.events = emptyList()
        assertThat(reader.readEvents(100, 200)).isEmpty()
    }

    @Test
    fun `supported events retain order and timestamps and unsupported events are skipped`() {
        platform.events =
            listOf(
                PlatformUsageEvent("example.app", 110, UsageEvents.Event.ACTIVITY_RESUMED),
                PlatformUsageEvent("example.app", 120, UsageEvents.Event.CONFIGURATION_CHANGE),
                PlatformUsageEvent("example.app", 130, UsageEvents.Event.ACTIVITY_PAUSED),
                PlatformUsageEvent(null, 140, UsageEvents.Event.SCREEN_INTERACTIVE),
                PlatformUsageEvent(null, 150, UsageEvents.Event.KEYGUARD_HIDDEN),
                PlatformUsageEvent("example.mail", 160, 12), // Android notification interruption event.
                PlatformUsageEvent(null, 170, UsageEvents.Event.SCREEN_NON_INTERACTIVE),
            )

        assertThat(reader.readEvents(100, 200))
            .containsExactly(
                UsageEventRecord("example.app", 110, UsageEventType.ACTIVITY_RESUMED),
                UsageEventRecord("example.app", 130, UsageEventType.ACTIVITY_PAUSED),
                UsageEventRecord("", 140, UsageEventType.SCREEN_INTERACTIVE),
                UsageEventRecord("", 150, UsageEventType.KEYGUARD_HIDDEN),
                UsageEventRecord("example.mail", 160, UsageEventType.NOTIFICATION_INTERRUPTION),
                UsageEventRecord("", 170, UsageEventType.SCREEN_NON_INTERACTIVE),
            ).inOrder()
        assertThat(platform.queriedWindow).isEqualTo(100L to 200L)
    }

    @Test
    fun `known Android categories map to display names`() {
        val names =
            mapOf(
                ApplicationInfo.CATEGORY_SOCIAL to "Social",
                ApplicationInfo.CATEGORY_VIDEO to "Video",
                ApplicationInfo.CATEGORY_GAME to "Games",
                ApplicationInfo.CATEGORY_PRODUCTIVITY to "Productivity",
                ApplicationInfo.CATEGORY_AUDIO to "Audio",
                ApplicationInfo.CATEGORY_NEWS to "News",
                ApplicationInfo.CATEGORY_MAPS to "Maps",
                ApplicationInfo.CATEGORY_IMAGE to "Photo",
            )
        for ((category, name) in names) {
            platform.categories["example.app"] = category
            assertThat(reader.resolveCategoryName("example.app")).isEqualTo(name)
        }
    }

    @Test
    fun `blank packages missing apps and undefined categories fall back to Other`() {
        assertThat(reader.resolveCategoryName("  ")).isEqualTo("Other")
        assertThat(platform.categoryLookups).isEmpty()

        assertThat(reader.resolveCategoryName("example.missing")).isEqualTo("Other")
        platform.categories["example.uncategorized"] = ApplicationInfo.CATEGORY_UNDEFINED
        assertThat(reader.resolveCategoryName("example.uncategorized")).isEqualTo("Other")
    }

    private class FakeUsageEventPlatform : UsageEventPlatform {
        var mode: Int? = null
        var events: List<PlatformUsageEvent>? = null
        var queriedWindow: Pair<Long, Long>? = null
        val categories = mutableMapOf<String, Int>()
        val categoryLookups = mutableListOf<String>()

        override fun usageAccessMode(): Int? = mode

        override fun queryEvents(
            startMs: Long,
            endMs: Long,
        ): Sequence<PlatformUsageEvent>? {
            queriedWindow = startMs to endMs
            return events?.asSequence()
        }

        override fun appCategory(packageName: String): Int {
            categoryLookups += packageName
            return categories[packageName] ?: throw PackageManager.NameNotFoundException(packageName)
        }
    }
}
