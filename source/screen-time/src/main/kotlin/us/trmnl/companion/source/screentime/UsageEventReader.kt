package us.trmnl.companion.source.screentime

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import us.trmnl.companion.core.di.ApplicationContext

enum class UsageEventType {
    ACTIVITY_RESUMED,
    ACTIVITY_PAUSED,
    SCREEN_INTERACTIVE,
    SCREEN_NON_INTERACTIVE,
    KEYGUARD_HIDDEN,
    NOTIFICATION_INTERRUPTION,
}

data class UsageEventRecord(
    val packageName: String,
    val timestampMs: Long,
    val type: UsageEventType,
)

/**
 * Abstraction over [UsageStatsManager], [AppOpsManager], and [android.content.pm.PackageManager]
 * so [ScreenTimeCollector] can be 100% unit-tested on JVM with synthetic event streams.
 */
interface UsageEventReader {
    fun hasUsageAccessPermission(): Boolean

    fun readEvents(
        startMs: Long,
        endMs: Long,
    ): List<UsageEventRecord>

    fun resolveCategoryName(packageName: String): String
}

internal data class PlatformUsageEvent(
    val packageName: String?,
    val timestampMs: Long,
    val eventType: Int,
)

internal interface UsageEventPlatform {
    fun usageAccessMode(): Int?

    fun queryEvents(
        startMs: Long,
        endMs: Long,
    ): Sequence<PlatformUsageEvent>?

    fun appCategory(packageName: String): Int
}

private class AndroidUsageEventPlatform(
    private val context: Context,
) : UsageEventPlatform {
    @Suppress("DEPRECATION")
    override fun usageAccessMode(): Int? {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
    }

    override fun queryEvents(
        startMs: Long,
        endMs: Long,
    ): Sequence<PlatformUsageEvent>? {
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val usageEvents = usageStatsManager.queryEvents(startMs, endMs) ?: return null

        return sequence {
            val event = UsageEvents.Event()
            while (usageEvents.getNextEvent(event)) {
                if (mapUsageEventType(event.eventType) != null) {
                    yield(PlatformUsageEvent(event.packageName, event.timeStamp, event.eventType))
                }
            }
        }
    }

    override fun appCategory(packageName: String): Int = context.packageManager.getApplicationInfo(packageName, 0).category
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class AndroidUsageEventReader(
    private val platform: UsageEventPlatform,
) : UsageEventReader {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(AndroidUsageEventPlatform(context))

    override fun hasUsageAccessPermission(): Boolean = platform.usageAccessMode() == AppOpsManager.MODE_ALLOWED

    override fun readEvents(
        startMs: Long,
        endMs: Long,
    ): List<UsageEventRecord> =
        platform
            .queryEvents(startMs, endMs)
            .orEmpty()
            .mapNotNull { event ->
                val mappedType = mapUsageEventType(event.eventType) ?: return@mapNotNull null
                UsageEventRecord(event.packageName.orEmpty(), event.timestampMs, mappedType)
            }.toList()

    override fun resolveCategoryName(packageName: String): String {
        if (packageName.isBlank()) return CATEGORY_OTHER
        val category = runCatching { platform.appCategory(packageName) }.getOrNull()

        return when (category) {
            ApplicationInfo.CATEGORY_SOCIAL -> "Social"
            ApplicationInfo.CATEGORY_VIDEO -> "Video"
            ApplicationInfo.CATEGORY_GAME -> "Games"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
            ApplicationInfo.CATEGORY_AUDIO -> "Audio"
            ApplicationInfo.CATEGORY_NEWS -> "News"
            ApplicationInfo.CATEGORY_MAPS -> "Maps"
            ApplicationInfo.CATEGORY_IMAGE -> "Photo"
            else -> CATEGORY_OTHER
        }
    }

    companion object {
        const val CATEGORY_OTHER = "Other"
    }
}

@Suppress("DEPRECATION")
internal fun mapUsageEventType(eventType: Int): UsageEventType? =
    when (eventType) {
        UsageEvents.Event.ACTIVITY_RESUMED,
        UsageEvents.Event.MOVE_TO_FOREGROUND,
        -> UsageEventType.ACTIVITY_RESUMED

        UsageEvents.Event.ACTIVITY_PAUSED,
        UsageEvents.Event.MOVE_TO_BACKGROUND,
        -> UsageEventType.ACTIVITY_PAUSED

        UsageEvents.Event.SCREEN_INTERACTIVE -> UsageEventType.SCREEN_INTERACTIVE

        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEventType.SCREEN_NON_INTERACTIVE

        UsageEvents.Event.KEYGUARD_HIDDEN -> UsageEventType.KEYGUARD_HIDDEN

        EVENT_NOTIFICATION_INTERRUPTION -> UsageEventType.NOTIFICATION_INTERRUPTION

        else -> null
    }

// AOSP UsageEvents.Event.NOTIFICATION_INTERRUPTION = 12 (hidden @SystemApi constant)
private const val EVENT_NOTIFICATION_INTERRUPTION = 12
