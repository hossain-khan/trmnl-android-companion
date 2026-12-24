package us.trmnl.companion.source.healthconnect

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import us.trmnl.companion.core.di.ApplicationContext
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt

sealed interface HealthAvailability {
    data object Available : HealthAvailability

    data object ProviderUpdateRequired : HealthAvailability

    data object Unavailable : HealthAvailability
}

data class HealthPermissionsSnapshot(
    val grantedPermissions: Set<String>,
    val supportsBackgroundRead: Boolean,
)

/**
 * Abstraction over [HealthConnectClient] so [HealthConnectCollector] and
 * [HealthConnectSyncSource] can be 100% unit-tested on JVM with fake records.
 */
interface HealthDataReader {
    fun getAvailability(): HealthAvailability

    suspend fun getPermissionsSnapshot(): HealthPermissionsSnapshot

    suspend fun readStepsTotal(
        start: Instant,
        end: Instant,
    ): Int?

    suspend fun readActiveCaloriesKcal(
        start: Instant,
        end: Instant,
    ): Int?

    suspend fun readSleepSummary(
        start: Instant,
        end: Instant,
    ): SleepPayload?

    suspend fun readHeartRateSummary(
        start: Instant,
        end: Instant,
    ): HeartRatePayload?

    suspend fun readLatestHrvRmssdMs(
        start: Instant,
        end: Instant,
    ): Double?

    suspend fun readWorkouts(
        start: Instant,
        end: Instant,
    ): List<WorkoutPayload>
}

internal interface HealthRecordClient {
    suspend fun getGrantedPermissions(): Set<String>

    fun supportsBackgroundRead(): Boolean

    suspend fun aggregate(request: AggregateRequest): AggregationResult

    suspend fun <T : Record> readRecords(request: ReadRecordsRequest<T>): List<T>
}

private class PlatformHealthRecordClient(
    private val client: HealthConnectClient,
) : HealthRecordClient {
    override suspend fun getGrantedPermissions(): Set<String> = client.permissionController.getGrantedPermissions()

    override fun supportsBackgroundRead(): Boolean =
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

    override suspend fun aggregate(request: AggregateRequest): AggregationResult = client.aggregate(request)

    override suspend fun <T : Record> readRecords(request: ReadRecordsRequest<T>): List<T> = client.readRecords(request).records
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class AndroidHealthDataReader(
    private val sdkStatus: () -> Int,
    private val createClient: () -> HealthRecordClient,
) : HealthDataReader {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(
        sdkStatus = { HealthConnectClient.getSdkStatus(context) },
        createClient = { PlatformHealthRecordClient(HealthConnectClient.getOrCreate(context)) },
    )

    override fun getAvailability(): HealthAvailability =
        when (sdkStatus()) {
            HealthConnectClient.SDK_AVAILABLE -> HealthAvailability.Available
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthAvailability.ProviderUpdateRequired
            else -> HealthAvailability.Unavailable
        }

    private fun clientOrNull(): HealthRecordClient? =
        if (getAvailability() == HealthAvailability.Available) {
            createClient()
        } else {
            null
        }

    override suspend fun getPermissionsSnapshot(): HealthPermissionsSnapshot {
        val client =
            clientOrNull() ?: return HealthPermissionsSnapshot(
                grantedPermissions = emptySet(),
                supportsBackgroundRead = false,
            )
        val granted =
            try {
                client.getGrantedPermissions()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptySet()
            }
        val supportsBg = runCatching { client.supportsBackgroundRead() }.getOrDefault(false)
        return HealthPermissionsSnapshot(
            grantedPermissions = granted,
            supportsBackgroundRead = supportsBg,
        )
    }

    override suspend fun readStepsTotal(
        start: Instant,
        end: Instant,
    ): Int? {
        val client = clientOrNull() ?: return null
        val response =
            client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                ),
            )
        return response[StepsRecord.COUNT_TOTAL]?.toInt()?.coerceIn(0, MAX_STEPS)
    }

    override suspend fun readActiveCaloriesKcal(
        start: Instant,
        end: Instant,
    ): Int? {
        val client = clientOrNull() ?: return null
        val response =
            client.aggregate(
                AggregateRequest(
                    metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                ),
            )
        return response[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]
            ?.inKilocalories
            ?.roundToInt()
            ?.coerceIn(0, MAX_CALORIES_KCAL)
    }

    override suspend fun readSleepSummary(
        start: Instant,
        end: Instant,
    ): SleepPayload? {
        val client = clientOrNull() ?: return null
        val records =
            client.readRecords(
                ReadRecordsRequest(
                    recordType = SleepSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                ),
            )
        if (records.isEmpty()) return null

        var totalMinutes = 0
        var awakeMinutes = 0
        var lightMinutes = 0
        var deepMinutes = 0
        var remMinutes = 0
        var hasStages = false

        for (session in records) {
            val sessionMins =
                Duration
                    .between(session.startTime, session.endTime)
                    .toMinutes()
                    .toInt()
                    .coerceAtLeast(0)
            totalMinutes += sessionMins
            if (session.stages.isNotEmpty()) {
                hasStages = true
                for (stage in session.stages) {
                    val mins =
                        Duration
                            .between(stage.startTime, stage.endTime)
                            .toMinutes()
                            .toInt()
                            .coerceAtLeast(0)
                    when (stage.stage) {
                        SleepSessionRecord.STAGE_TYPE_AWAKE,
                        SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
                        SleepSessionRecord.STAGE_TYPE_OUT_OF_BED,
                        -> awakeMinutes += mins

                        SleepSessionRecord.STAGE_TYPE_DEEP -> deepMinutes += mins

                        SleepSessionRecord.STAGE_TYPE_REM -> remMinutes += mins

                        else -> lightMinutes += mins
                    }
                }
            }
        }

        val clampedTotal = totalMinutes.coerceIn(0, MAX_MINUTES_PER_DAY)
        if (clampedTotal == 0) return null

        val stages =
            if (hasStages) {
                SleepStagesPayload(
                    awake = awakeMinutes.coerceIn(0, MAX_MINUTES_PER_DAY),
                    light = lightMinutes.coerceIn(0, MAX_MINUTES_PER_DAY),
                    deep = deepMinutes.coerceIn(0, MAX_MINUTES_PER_DAY),
                    rem = remMinutes.coerceIn(0, MAX_MINUTES_PER_DAY),
                )
            } else {
                null
            }
        return SleepPayload(totalMinutes = clampedTotal, stages = stages)
    }

    override suspend fun readHeartRateSummary(
        start: Instant,
        end: Instant,
    ): HeartRatePayload? {
        val client = clientOrNull() ?: return null
        val response =
            client.aggregate(
                AggregateRequest(
                    metrics = setOf(HeartRateRecord.BPM_MIN, HeartRateRecord.BPM_MAX, HeartRateRecord.BPM_AVG),
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                ),
            )
        val minBpm = response[HeartRateRecord.BPM_MIN]?.toInt()?.coerceIn(MIN_BPM, MAX_PEAK_BPM)
        val maxBpm = response[HeartRateRecord.BPM_MAX]?.toInt()?.coerceIn(MIN_BPM, MAX_PEAK_BPM)
        val avgBpm = response[HeartRateRecord.BPM_AVG]?.toInt()?.coerceIn(MIN_BPM, MAX_PEAK_BPM)
        if (minBpm == null && maxBpm == null && avgBpm == null) return null
        // Do not report HeartRateRecord.BPM_MIN as restingBpm (it is often a deep-sleep low);
        // true restingBpm comes from RestingHeartRateRecord once READ_RESTING_HEART_RATE is added.
        return HeartRatePayload(
            minBpm = minBpm,
            maxBpm = maxBpm,
            avgBpm = avgBpm,
            peakBpm = maxBpm,
        )
    }

    override suspend fun readLatestHrvRmssdMs(
        start: Instant,
        end: Instant,
    ): Double? {
        val client = clientOrNull() ?: return null
        val records =
            client.readRecords(
                ReadRecordsRequest(
                    recordType = HeartRateVariabilityRmssdRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                ),
            )
        val latest = records.maxByOrNull { it.time } ?: return null
        val clamped = latest.heartRateVariabilityMillis.coerceIn(0.0, MAX_HRV_MS)
        return (clamped * 10.0).roundToInt() / 10.0
    }

    override suspend fun readWorkouts(
        start: Instant,
        end: Instant,
    ): List<WorkoutPayload> {
        val client = clientOrNull() ?: return emptyList()
        val records =
            client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, end),
                ),
            )
        return records
            .sortedByDescending { it.endTime }
            .take(MAX_WORKOUTS)
            .mapNotNull { session ->
                val durationMinutes =
                    Duration.between(session.startTime, session.endTime).toMinutes().toInt()
                if (durationMinutes < 1) return@mapNotNull null
                WorkoutPayload(
                    type = mapExerciseType(session.exerciseType),
                    durationMinutes = durationMinutes.coerceAtMost(MAX_MINUTES_PER_DAY),
                )
            }
    }

    private fun mapExerciseType(exerciseType: Int): String =
        when (exerciseType) {
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL,
            -> "running"

            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "walking"

            ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY,
            -> "cycling"

            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER,
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
            -> "swimming"

            ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            -> "strength"

            ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "yoga"

            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "hiking"

            ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "pilates"

            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "rowing"

            else -> "workout"
        }

    companion object {
        private const val MAX_STEPS = 250_000
        private const val MAX_CALORIES_KCAL = 25_000
        private const val MAX_MINUTES_PER_DAY = 1_440
        private const val MIN_BPM = 20
        private const val MAX_PEAK_BPM = 260
        private const val MAX_HRV_MS = 500.0
        private const val MAX_WORKOUTS = 7
    }
}
