package us.trmnl.companion.core.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.first
import us.trmnl.companion.core.di.ApplicationContext
import us.trmnl.companion.core.model.SourceSyncMetadata
import us.trmnl.companion.core.model.SyncSourceId
import java.time.Instant

/**
 * Evaluates and posts at most one opt-in local notification when enabled sync sources
 * go stale or fail repeatedly. Never sends unsolicited alerts when the toggle is off.
 */
interface StaleSyncNotifier {
    suspend fun evaluateAndNotify(now: Instant = Instant.now())

    fun clearNotification()

    companion object {
        const val CHANNEL_ID = "stale_sync_alerts"
        const val NOTIFICATION_ID = 4_101
        const val STALE_THRESHOLD_MS = 24L * 60L * 60L * 1_000L
        const val FAILURE_THRESHOLD = 3

        /**
         * Pure helper deciding whether any enabled source warrants a stale-sync alert.
         */
        fun findAlertMessage(
            metadataMap: Map<SyncSourceId, SourceSyncMetadata>,
            consecutiveFailures: Map<SyncSourceId, Int>,
            nowEpochMs: Long,
        ): String? {
            val enabled = metadataMap.values.filter { it.enabled }
            if (enabled.isEmpty()) return null

            val failing =
                enabled.filter { (consecutiveFailures[it.sourceId] ?: 0) >= FAILURE_THRESHOLD }
            if (failing.isNotEmpty()) {
                val names = failing.joinToString(", ") { it.sourceId.displayLabel() }
                return "$names failed to sync repeatedly. Open TRMNL Companion to check permissions or connection."
            }

            val stale =
                enabled.filter { meta ->
                    val lastSync = meta.lastSyncEpochMs ?: return@filter false
                    (nowEpochMs - lastSync) >= STALE_THRESHOLD_MS
                }
            if (stale.isNotEmpty()) {
                val names = stale.joinToString(", ") { it.sourceId.displayLabel() }
                return "$names hasn't synced in over 24 hours. Open TRMNL Companion to refresh."
            }

            return null
        }

        private fun SyncSourceId.displayLabel(): String =
            when (this) {
                SyncSourceId.HEALTH_CONNECT -> "Health Connect"
                SyncSourceId.SCREEN_TIME -> "Screen Time"
            }
    }
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class AndroidStaleSyncNotifier(
    @ApplicationContext private val context: Context,
    private val syncPreferences: SyncPreferencesRepository,
) : StaleSyncNotifier {
    override suspend fun evaluateAndNotify(now: Instant) {
        val alertsEnabled = syncPreferences.staleSyncAlertsEnabled.first()
        if (!alertsEnabled) {
            clearNotification()
            return
        }

        val metadata = syncPreferences.observeAllMetadata().first()
        val failures = syncPreferences.observeConsecutiveFailures().first()
        val message =
            StaleSyncNotifier.findAlertMessage(
                metadataMap = metadata,
                consecutiveFailures = failures,
                nowEpochMs = now.toEpochMilli(),
            )

        if (message == null) {
            clearNotification()
            return
        }

        if (!canPostNotifications()) return

        ensureChannel()
        val launchIntent =
            context.packageManager
                .getLaunchIntentForPackage(context.packageName)
                ?.apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        val pendingIntent =
            launchIntent?.let {
                PendingIntent.getActivity(
                    context,
                    0,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

        val notification =
            NotificationCompat
                .Builder(context, StaleSyncNotifier.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("TRMNL sync needs attention")
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

        NotificationManagerCompat.from(context).notify(StaleSyncNotifier.NOTIFICATION_ID, notification)
    }

    override fun clearNotification() {
        NotificationManagerCompat.from(context).cancel(StaleSyncNotifier.NOTIFICATION_ID)
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted =
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(StaleSyncNotifier.CHANNEL_ID)
        if (existing != null) return
        val channel =
            NotificationChannel(
                StaleSyncNotifier.CHANNEL_ID,
                "Sync health alerts",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Optional alert when an enabled TRMNL sync source stalls or fails repeatedly."
            }
        manager.createNotificationChannel(channel)
    }
}
