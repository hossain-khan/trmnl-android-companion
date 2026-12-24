package us.trmnl.companion.source.healthconnect

import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

class AndroidHealthDataReaderTest {
    private val start = Instant.parse("2026-12-23T00:00:00Z")
    private val end = start.plusSeconds(86_400)
    private val client = FakeHealthRecordClient()
    private val reader = AndroidHealthDataReader({ HealthConnectClient.SDK_AVAILABLE }) { client }

    @Test
    fun `unavailable providers return empty data without creating a client`() =
        runTest {
            val unavailable = AndroidHealthDataReader({ HealthConnectClient.SDK_UNAVAILABLE }) { error("Unexpected client creation") }
            val needsUpdate =
                AndroidHealthDataReader({ HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED }) {
                    error("Unexpected client creation")
                }

            assertThat(unavailable.getAvailability()).isEqualTo(HealthAvailability.Unavailable)
            assertThat(needsUpdate.getAvailability()).isEqualTo(HealthAvailability.ProviderUpdateRequired)
            assertThat(needsUpdate.getPermissionsSnapshot()).isEqualTo(HealthPermissionsSnapshot(emptySet(), false))
            assertThat(unavailable.readStepsTotal(start, end)).isNull()
            assertThat(unavailable.readActiveCaloriesKcal(start, end)).isNull()
            assertThat(unavailable.readSleepSummary(start, end)).isNull()
            assertThat(unavailable.readHeartRateSummary(start, end)).isNull()
            assertThat(unavailable.readLatestHrvRmssdMs(start, end)).isNull()
            assertThat(unavailable.readWorkouts(start, end)).isEmpty()
        }

    @Test
    fun `permission and feature lookups fall back independently`() =
        runTest {
            client.grantedPermissions = { setOf("android.permission.health.READ_STEPS") }
            client.backgroundRead = { true }
            assertThat(reader.getPermissionsSnapshot())
                .isEqualTo(HealthPermissionsSnapshot(setOf("android.permission.health.READ_STEPS"), true))

            client.grantedPermissions = { throw SecurityException("Access revoked") }
            assertThat(reader.getPermissionsSnapshot()).isEqualTo(HealthPermissionsSnapshot(emptySet(), true))

            client.grantedPermissions = { setOf("android.permission.health.READ_STEPS") }
            client.backgroundRead = { error("Feature lookup failed") }
            assertThat(reader.getPermissionsSnapshot())
                .isEqualTo(HealthPermissionsSnapshot(setOf("android.permission.health.READ_STEPS"), false))
        }

    @Test
    fun `empty responses produce no health measurements`() =
        runTest {
            assertThat(reader.readStepsTotal(start, end)).isNull()
            assertThat(reader.readActiveCaloriesKcal(start, end)).isNull()
            assertThat(reader.readSleepSummary(start, end)).isNull()
            assertThat(reader.readHeartRateSummary(start, end)).isNull()
            assertThat(reader.readLatestHrvRmssdMs(start, end)).isNull()
            assertThat(reader.readWorkouts(start, end)).isEmpty()
        }

    @Test
    fun `aggregates clamp outliers and keep resting heart rate absent`() =
        runTest {
            client.aggregateResult =
                AggregationResult(
                    longValues =
                        mapOf(
                            StepsRecord.COUNT_TOTAL.metricKey to 300_000L,
                            HeartRateRecord.BPM_MIN.metricKey to 15L,
                            HeartRateRecord.BPM_MAX.metricKey to 280L,
                        ),
                    doubleValues = mapOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL.metricKey to 123.6),
                    dataOrigins = emptySet(),
                )

            assertThat(reader.readStepsTotal(start, end)).isEqualTo(250_000)
            assertThat(reader.readActiveCaloriesKcal(start, end)).isEqualTo(124)
            assertThat(reader.readHeartRateSummary(start, end))
                .isEqualTo(HeartRatePayload(minBpm = 20, maxBpm = 260, peakBpm = 260))
        }

    @Test
    fun `sleep combines sessions while keeping stage totals optional`() =
        runTest {
            val nap = sleepSession(480, 510)
            client.records = listOf(nap)
            assertThat(reader.readSleepSummary(start, end)).isEqualTo(SleepPayload(totalMinutes = 30))

            client.records =
                listOf(
                    nap,
                    sleepSession(
                        0,
                        240,
                        listOf(
                            sleepStage(0, 10, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED),
                            sleepStage(10, 100, SleepSessionRecord.STAGE_TYPE_LIGHT),
                            sleepStage(100, 160, SleepSessionRecord.STAGE_TYPE_DEEP),
                            sleepStage(160, 240, SleepSessionRecord.STAGE_TYPE_REM),
                        ),
                    ),
                )
            assertThat(reader.readSleepSummary(start, end))
                .isEqualTo(SleepPayload(270, SleepStagesPayload(awake = 10, light = 90, deep = 60, rem = 80)))
        }

    @Test
    fun `HRV uses the latest reading and rounds to one decimal place`() =
        runTest {
            client.records =
                listOf(
                    HeartRateVariabilityRmssdRecord(minute(30), null, 42.26, Metadata.manualEntry()),
                    HeartRateVariabilityRmssdRecord(minute(20), null, 65.0, Metadata.manualEntry()),
                )

            assertThat(reader.readLatestHrvRmssdMs(start, end)).isEqualTo(42.3)
        }

    @Test
    fun `workouts are sorted by end time and short sessions are skipped`() =
        runTest {
            client.records =
                listOf(
                    workout(0, 20, ExerciseSessionRecord.EXERCISE_TYPE_YOGA),
                    workout(35, 65, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL),
                    workout(20, 35, ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT),
                    ExerciseSessionRecord(
                        minute(65),
                        null,
                        minute(65).plusSeconds(59),
                        null,
                        Metadata.manualEntry(),
                        ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
                    ),
                )

            assertThat(reader.readWorkouts(start, end))
                .containsExactly(
                    WorkoutPayload("running", 30),
                    WorkoutPayload("workout", 15),
                    WorkoutPayload("yoga", 20),
                ).inOrder()
        }

    private fun minute(offset: Long): Instant = start.plusSeconds(offset * 60)

    private fun sleepSession(
        startMinute: Long,
        endMinute: Long,
        stages: List<SleepSessionRecord.Stage> = emptyList(),
    ): SleepSessionRecord = SleepSessionRecord(minute(startMinute), null, minute(endMinute), null, Metadata.manualEntry(), stages = stages)

    private fun sleepStage(
        startMinute: Long,
        endMinute: Long,
        type: Int,
    ): SleepSessionRecord.Stage = SleepSessionRecord.Stage(minute(startMinute), minute(endMinute), type)

    private fun workout(
        startMinute: Long,
        endMinute: Long,
        type: Int,
    ): ExerciseSessionRecord = ExerciseSessionRecord(minute(startMinute), null, minute(endMinute), null, Metadata.manualEntry(), type)

    private class FakeHealthRecordClient : HealthRecordClient {
        var grantedPermissions: () -> Set<String> = { emptySet() }
        var backgroundRead: () -> Boolean = { false }
        var aggregateResult = AggregationResult(emptyMap(), emptyMap(), emptySet())
        var records: List<Record> = emptyList()

        override suspend fun getGrantedPermissions(): Set<String> = grantedPermissions()

        override fun supportsBackgroundRead(): Boolean = backgroundRead()

        override suspend fun aggregate(request: AggregateRequest): AggregationResult = aggregateResult

        override suspend fun <T : Record> readRecords(request: ReadRecordsRequest<T>): List<T> =
            records.filterIsInstance(request.recordType.java)
    }
}
