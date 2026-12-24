package us.trmnl.companion.source.healthconnect

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord

/**
 * Read-only Health Connect permission constants requested by the Health Connect sync source.
 */
object HealthConnectPermissions {
    val READ_STEPS: String = HealthPermission.getReadPermission(StepsRecord::class)
    val READ_SLEEP: String = HealthPermission.getReadPermission(SleepSessionRecord::class)
    val READ_HEART_RATE: String = HealthPermission.getReadPermission(HeartRateRecord::class)
    val READ_ACTIVE_CALORIES: String = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
    val READ_EXERCISE: String = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    val READ_HRV: String = HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class)
    const val READ_BACKGROUND: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    val FOREGROUND_PERMISSIONS: Set<String> =
        setOf(
            READ_STEPS,
            READ_SLEEP,
            READ_HEART_RATE,
            READ_ACTIVE_CALORIES,
            READ_EXERCISE,
            READ_HRV,
        )
}
