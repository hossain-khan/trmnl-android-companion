package us.trmnl.companion.source.healthconnect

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

@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<SyncSource>())
internal class HealthConnectSyncSource : SyncSource {
    override val id: SyncSourceId = SyncSourceId.HEALTH_CONNECT
    override val displayName: String = "Health Connect"
    override val description: String = "Steps, sleep stages, heart rate, active energy, workouts & HRV."
    override val defaultIntervalHours: Long = 2L
    override val settingsScreen: Screen = HealthConnectSettingsScreen

    override suspend fun checkStatus(): SourceStatus = SourceStatus.PermissionRequired

    override suspend fun collectSnapshot(now: Instant): CollectResult =
        CollectResult.Skipped("Health Connect collector will be wired in Phase 2")
}
