package us.trmnl.companion.source.screentime

import dev.zacsweers.metro.Inject
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.sync.ContentHasher
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Computes local-midnight daily screen time, `KEYGUARD_HIDDEN` unlock count,
 * 7-day rolling trend, and high-level category breakdown from [UsageEventReader].
 *
 * Raw package names and notification texts are never included in the output payload.
 */
@Inject
class ScreenTimeCollector(
    private val reader: UsageEventReader,
) {
    fun collect(
        now: Instant,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): CollectResult {
        if (!reader.hasUsageAccessPermission()) {
            return CollectResult.PermissionDenied
        }

        val zonedNow = now.atZone(zoneId)
        val today = zonedNow.toLocalDate()
        val nowMs = now.toEpochMilli()

        return try {
            val last7DaysMinutes = mutableListOf<Int>()
            val last7DaysUnlocks = mutableListOf<Int>()
            var todayUnlocks = 0
            var todayNotifications = 0
            var todayFirstUnlockMs: Long? = null
            var todayLastActiveMs: Long? = null
            val todayPackageDurationsMs = mutableMapOf<String, Long>()

            for (daysAgo in 6 downTo 0) {
                val day = today.minusDays(daysAgo.toLong())
                val dayStartMs = day.atStartOfDay(zoneId).toInstant().toEpochMilli()
                val dayEndMs =
                    if (daysAgo == 0) {
                        nowMs
                    } else {
                        day
                            .plusDays(1)
                            .atStartOfDay(zoneId)
                            .toInstant()
                            .toEpochMilli()
                    }

                val events = reader.readEvents(dayStartMs, dayEndMs)
                val summary = aggregateDay(events, dayEndMs)
                last7DaysMinutes.add(msToClampedMinutes(summary.totalDurationMs))
                last7DaysUnlocks.add(summary.unlocks.coerceIn(0, MAX_UNLOCKS))

                if (daysAgo == 0) {
                    todayUnlocks = summary.unlocks.coerceIn(0, MAX_UNLOCKS)
                    todayNotifications = summary.notificationsCount.coerceIn(0, MAX_NOTIFICATIONS)
                    todayFirstUnlockMs = summary.firstUnlockMs
                    todayLastActiveMs = summary.lastActiveMs
                    todayPackageDurationsMs.putAll(summary.durationByPackageMs)
                }
            }

            val categories = buildCategoryBreakdown(todayPackageDurationsMs)
            val request =
                ScreenTimeSyncRequest(
                    date = today.format(DateTimeFormatter.ISO_LOCAL_DATE),
                    timezone = zoneId.id.take(MAX_TIMEZONE_LENGTH),
                    capturedAt = zonedNow.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                    screenTime =
                        ScreenTimePayload(
                            todayMinutes = last7DaysMinutes.last(),
                            unlocks = todayUnlocks,
                            notificationsCount = todayNotifications,
                            last7DaysMinutes = last7DaysMinutes,
                            last7DaysUnlocks = last7DaysUnlocks,
                            firstUnlockAt =
                                todayFirstUnlockMs?.let {
                                    Instant.ofEpochMilli(it).atZone(zoneId).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                                },
                            lastActiveAt =
                                todayLastActiveMs?.let {
                                    Instant.ofEpochMilli(it).atZone(zoneId).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                                },
                            categories = categories.ifEmpty { null },
                        ),
                )

            val (jsonPayload, byteSize) = ScreenTimePayloadSerializer.encodeWithinLimit(request)
            CollectResult.Success(
                jsonPayload = jsonPayload,
                byteSize = byteSize,
                contentHash = ContentHasher.sha256Hex(jsonPayload),
            )
        } catch (e: SecurityException) {
            CollectResult.PermissionDenied
        } catch (e: Exception) {
            CollectResult.Error(message = e.message ?: "Failed to read Screen Time usage stats", cause = e)
        }
    }

    private fun aggregateDay(
        events: List<UsageEventRecord>,
        dayEndMs: Long,
    ): DaySummary {
        var unlocks = 0
        var notificationsCount = 0
        var firstUnlockMs: Long? = null
        var lastActiveMs: Long? = null
        var screenInteractive = false
        var activePackage: String? = null
        var activeStartMs: Long? = null
        val durationByPackageMs = mutableMapOf<String, Long>()

        for (event in events.sortedBy { it.timestampMs }) {
            when (event.type) {
                UsageEventType.SCREEN_INTERACTIVE -> {
                    screenInteractive = true
                }

                UsageEventType.NOTIFICATION_INTERRUPTION -> {
                    notificationsCount++
                }

                UsageEventType.KEYGUARD_HIDDEN -> {
                    // Android 17+ also emits KEYGUARD_HIDDEN paired with SCREEN_NON_INTERACTIVE;
                    // only count genuine unlocks while the screen is interactive.
                    if (screenInteractive) {
                        unlocks++
                        if (firstUnlockMs == null) {
                            firstUnlockMs = event.timestampMs
                        }
                    }
                }

                UsageEventType.ACTIVITY_RESUMED -> {
                    val prevPkg = activePackage
                    val prevStart = activeStartMs
                    if (prevPkg != null && prevStart != null && event.timestampMs > prevStart) {
                        durationByPackageMs[prevPkg] =
                            (durationByPackageMs[prevPkg] ?: 0L) + (event.timestampMs - prevStart)
                    }
                    if (event.packageName in EXCLUDED_SYSTEM_PACKAGES) {
                        activePackage = null
                        activeStartMs = null
                    } else {
                        activePackage = event.packageName
                        activeStartMs = event.timestampMs
                        lastActiveMs = event.timestampMs
                    }
                }

                UsageEventType.ACTIVITY_PAUSED -> {
                    val prevPkg = activePackage
                    val prevStart = activeStartMs
                    if (prevPkg == event.packageName && prevStart != null && event.timestampMs > prevStart) {
                        durationByPackageMs[prevPkg] =
                            (durationByPackageMs[prevPkg] ?: 0L) + (event.timestampMs - prevStart)
                        activePackage = null
                        activeStartMs = null
                        lastActiveMs = event.timestampMs
                    }
                }

                UsageEventType.SCREEN_NON_INTERACTIVE -> {
                    val prevPkg = activePackage
                    val prevStart = activeStartMs
                    if (prevPkg != null && prevStart != null && event.timestampMs > prevStart) {
                        durationByPackageMs[prevPkg] =
                            (durationByPackageMs[prevPkg] ?: 0L) + (event.timestampMs - prevStart)
                        lastActiveMs = event.timestampMs
                    }
                    activePackage = null
                    activeStartMs = null
                    screenInteractive = false
                }
            }
        }

        val openPkg = activePackage
        val openStart = activeStartMs
        if (openPkg != null && openStart != null && dayEndMs > openStart) {
            durationByPackageMs[openPkg] =
                (durationByPackageMs[openPkg] ?: 0L) + (dayEndMs - openStart)
            lastActiveMs = dayEndMs
        }

        return DaySummary(
            totalDurationMs = durationByPackageMs.values.sum(),
            unlocks = unlocks,
            notificationsCount = notificationsCount,
            firstUnlockMs = firstUnlockMs,
            lastActiveMs = lastActiveMs,
            durationByPackageMs = durationByPackageMs,
        )
    }

    private fun buildCategoryBreakdown(durationByPackageMs: Map<String, Long>): List<ScreenTimeCategoryPayload> {
        val byCategoryMs = mutableMapOf<String, Long>()
        for ((pkg, durationMs) in durationByPackageMs) {
            if (durationMs <= 0L) continue
            val category = reader.resolveCategoryName(pkg).take(MAX_CATEGORY_NAME_LENGTH)
            byCategoryMs[category] = (byCategoryMs[category] ?: 0L) + durationMs
        }

        val sorted =
            byCategoryMs.entries
                .map { (name, ms) -> ScreenTimeCategoryPayload(name = name, minutes = msToClampedMinutes(ms)) }
                .filter { it.minutes > 0 }
                .sortedByDescending { it.minutes }

        if (sorted.size <= MAX_CATEGORIES) return sorted

        val top = sorted.take(MAX_CATEGORIES - 1)
        val remainderMinutes =
            sorted
                .drop(MAX_CATEGORIES - 1)
                .sumOf { it.minutes }
                .coerceAtMost(MAX_MINUTES_PER_DAY)
        val existingOther = top.firstOrNull { it.name == AndroidUsageEventReader.CATEGORY_OTHER }
        return if (existingOther != null) {
            top.map {
                if (it.name == AndroidUsageEventReader.CATEGORY_OTHER) {
                    it.copy(minutes = (it.minutes + remainderMinutes).coerceAtMost(MAX_MINUTES_PER_DAY))
                } else {
                    it
                }
            }
        } else {
            top + ScreenTimeCategoryPayload(name = AndroidUsageEventReader.CATEGORY_OTHER, minutes = remainderMinutes)
        }
    }

    private fun msToClampedMinutes(ms: Long): Int = (ms / 60_000.0).roundToInt().coerceIn(0, MAX_MINUTES_PER_DAY)

    private data class DaySummary(
        val totalDurationMs: Long,
        val unlocks: Int,
        val notificationsCount: Int,
        val firstUnlockMs: Long?,
        val lastActiveMs: Long?,
        val durationByPackageMs: Map<String, Long>,
    )

    companion object {
        private const val MAX_MINUTES_PER_DAY = 1_440
        private const val MAX_UNLOCKS = 5_000
        private const val MAX_NOTIFICATIONS = 10_000
        private const val MAX_CATEGORIES = 7
        private const val MAX_CATEGORY_NAME_LENGTH = 32
        private const val MAX_TIMEZONE_LENGTH = 64
        private val EXCLUDED_SYSTEM_PACKAGES =
            setOf(
                "com.android.systemui",
                "com.android.launcher",
                "com.android.launcher3",
                "com.google.android.apps.nexuslauncher",
                "com.google.assistant.hubui",
                "com.android.permissioncontroller",
                "com.google.android.permissioncontroller",
                "com.google.android.healthconnect.controller",
                "com.android.settings",
            )
    }
}
