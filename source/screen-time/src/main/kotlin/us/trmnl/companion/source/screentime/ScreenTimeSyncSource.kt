package us.trmnl.companion.source.screentime

import com.slack.circuit.runtime.screen.Screen
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import us.trmnl.companion.core.sync.SyncSource
import java.time.Instant

/**
 * [SyncSource] plugin for daily Screen Time usage summaries (`< 2 KB`).
 */
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<SyncSource>())
internal class ScreenTimeSyncSource(
    private val reader: UsageEventReader,
    private val collector: ScreenTimeCollector,
) : SyncSource {
    override val id: SyncSourceId = SyncSourceId.SCREEN_TIME
    override val displayName: String = "Screen Time"
    override val description: String = "Daily total, unlock count, category breakdown & 7-day trend."
    override val defaultIntervalHours: Long = 3L
    override val settingsScreen: Screen = ScreenTimeSettingsScreen

    override suspend fun checkStatus(): SourceStatus =
        if (reader.hasUsageAccessPermission()) {
            SourceStatus.Ready
        } else {
            SourceStatus.PermissionRequired
        }

    override suspend fun collectSnapshot(now: Instant): CollectResult = collector.collect(now)
}
