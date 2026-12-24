package us.trmnl.companion.source.healthconnect

import dev.zacsweers.metro.Inject
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.sync.ContentHasher
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Collects a compact, opt-in Health Connect snapshot matching `POST /api/v1/health/sync`.
 */
@Inject
class HealthConnectCollector(
    private val reader: HealthDataReader,
) {
    suspend fun collect(
        now: Instant,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): CollectResult {
        if (reader.getAvailability() != HealthAvailability.Available) {
            return CollectResult.Skipped("Health Connect is unavailable")
        }

        val perms = reader.getPermissionsSnapshot().grantedPermissions
        val hasAnyForeground = perms.any { it in HealthConnectPermissions.FOREGROUND_PERMISSIONS }
        if (!hasAnyForeground) {
            return CollectResult.PermissionDenied
        }

        val zonedNow = now.atZone(zoneId)
        val today = zonedNow.toLocalDate()
        val startOfToday = today.atStartOfDay(zoneId).toInstant()
        val sleepWindowStart = startOfToday.minusSeconds(SLEEP_LOOKBACK_HOURS * 3_600L)

        return try {
            val stepsPayload =
                if (HealthConnectPermissions.READ_STEPS in perms) {
                    val last7Days =
                        (6 downTo 0).map { daysAgo ->
                            val day = today.minusDays(daysAgo.toLong())
                            val dayStart = day.atStartOfDay(zoneId).toInstant()
                            val dayEnd = if (daysAgo == 0) now else day.plusDays(1).atStartOfDay(zoneId).toInstant()
                            reader.readStepsTotal(dayStart, dayEnd) ?: 0
                        }
                    StepsPayload(
                        today = last7Days.last(),
                        last7Days = last7Days,
                    )
                } else {
                    null
                }

            val activeCalories =
                if (HealthConnectPermissions.READ_ACTIVE_CALORIES in perms) {
                    reader.readActiveCaloriesKcal(startOfToday, now)
                } else {
                    null
                }

            val sleep =
                if (HealthConnectPermissions.READ_SLEEP in perms) {
                    reader.readSleepSummary(sleepWindowStart, now)
                } else {
                    null
                }

            val heartRate =
                if (HealthConnectPermissions.READ_HEART_RATE in perms) {
                    reader.readHeartRateSummary(startOfToday, now)
                } else {
                    null
                }

            val hrv =
                if (HealthConnectPermissions.READ_HRV in perms) {
                    reader.readLatestHrvRmssdMs(startOfToday, now)
                        ?: reader.readLatestHrvRmssdMs(now.minusSeconds(HRV_FALLBACK_LOOKBACK_HOURS * 3_600L), now)
                } else {
                    null
                }

            val workouts =
                if (HealthConnectPermissions.READ_EXERCISE in perms) {
                    reader.readWorkouts(startOfToday, now).ifEmpty { null }
                } else {
                    null
                }

            val request =
                HealthSyncRequest(
                    date = today.format(DateTimeFormatter.ISO_LOCAL_DATE),
                    timezone = zoneId.id.take(MAX_TIMEZONE_LENGTH),
                    capturedAt = zonedNow.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                    steps = stepsPayload,
                    activeCaloriesKcal = activeCalories,
                    sleep = sleep,
                    heartRate = heartRate,
                    hrvRmssdMs = hrv,
                    workouts = workouts,
                )

            val (jsonPayload, byteSize) = HealthPayloadSerializer.encodeWithinLimit(request)
            CollectResult.Success(
                jsonPayload = jsonPayload,
                byteSize = byteSize,
                contentHash = ContentHasher.sha256Hex(jsonPayload),
            )
        } catch (e: SecurityException) {
            CollectResult.PermissionDenied
        } catch (e: Exception) {
            CollectResult.Error(message = e.message ?: "Failed to read Health Connect data", cause = e)
        }
    }

    companion object {
        private const val SLEEP_LOOKBACK_HOURS = 12L
        private const val HRV_FALLBACK_LOOKBACK_HOURS = 24L
        private const val MAX_TIMEZONE_LENGTH = 64
    }
}
