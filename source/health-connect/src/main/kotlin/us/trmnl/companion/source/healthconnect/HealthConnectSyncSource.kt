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

/**
 * [SyncSource] plugin for Health Connect daily wellness summaries (`< 4 KB`).
 */
@SingleIn(AppScope::class)
@ContributesIntoSet(AppScope::class, binding = binding<SyncSource>())
internal class HealthConnectSyncSource(
    private val reader: HealthDataReader,
    private val collector: HealthConnectCollector,
) : SyncSource {
    override val id: SyncSourceId = SyncSourceId.HEALTH_CONNECT
    override val displayName: String = "Health Connect"
    override val description: String = "Steps, sleep stages, heart rate, active energy, workouts & HRV."
    override val defaultIntervalHours: Long = 2L
    override val settingsScreen: Screen = HealthConnectSettingsScreen

    override suspend fun checkStatus(): SourceStatus =
        when (reader.getAvailability()) {
            HealthAvailability.Unavailable -> {
                SourceStatus.Unavailable("Health Connect not supported")
            }

            HealthAvailability.ProviderUpdateRequired -> {
                SourceStatus.Unavailable("Install or update Health Connect")
            }

            HealthAvailability.Available -> {
                val perms = reader.getPermissionsSnapshot()
                val hasAnyForeground = perms.grantedPermissions.any { it in HealthConnectPermissions.FOREGROUND_PERMISSIONS }
                val hasBackground = HealthConnectPermissions.READ_BACKGROUND in perms.grantedPermissions
                when {
                    !hasAnyForeground -> SourceStatus.PermissionRequired
                    perms.supportsBackgroundRead && !hasBackground -> SourceStatus.BackgroundPermissionMissing
                    else -> SourceStatus.Ready
                }
            }
        }

    override suspend fun collectSnapshot(now: Instant): CollectResult = collector.collect(now)
}
