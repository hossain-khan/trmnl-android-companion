package us.trmnl.companion.source.healthconnect

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SourceStatus
import us.trmnl.companion.core.model.SyncSourceId
import java.time.Instant
import java.time.ZoneId

class HealthConnectCollectorTest {
    private val zone = ZoneId.of("America/New_York")
    private val now = Instant.parse("2026-12-24T02:00:00Z") // 2026-12-23 21:00 EST

    @Test
    fun `collects full snapshot with sleep stages and stays under 4 KB`() =
        runTest {
            val reader =
                FakeHealthDataReader(
                    grantedPermissions = HealthConnectPermissions.FOREGROUND_PERMISSIONS,
                    stepsByCall = listOf(9100, 10250, 7400, 11020, 6800, 9540, 8420),
                    activeCalories = 465,
                    sleep =
                        SleepPayload(
                            totalMinutes = 438,
                            stages = SleepStagesPayload(awake = 24, light = 212, deep = 96, rem = 106),
                        ),
                    heartRate = HeartRatePayload(restingBpm = 58, peakBpm = 146),
                    hrv = 52.4,
                    workouts = listOf(WorkoutPayload(type = "running", durationMinutes = 35, caloriesKcal = 340)),
                )
            val collector = HealthConnectCollector(reader)

            val result = collector.collect(now = now, zoneId = zone)

            assertThat(result).isInstanceOf(CollectResult.Success::class.java)
            val success = result as CollectResult.Success
            assertThat(success.byteSize).isLessThan(SyncSourceId.HEALTH_CONNECT.maxPayloadBytes)
            assertThat(success.contentHash).hasLength(64)

            val jsonObj = Json.parseToJsonElement(success.jsonPayload).jsonObject
            assertThat(jsonObj["schemaVersion"].toString()).isEqualTo("1")
            assertThat(jsonObj["date"].toString()).isEqualTo("\"2026-12-23\"")
            assertThat(jsonObj["timezone"].toString()).isEqualTo("\"America/New_York\"")
            assertThat(success.jsonPayload).contains("\"today\":8420")
            assertThat(success.jsonPayload).contains("\"deep\":96")
            assertThat(success.jsonPayload).contains("\"rem\":106")
            assertThat(success.jsonPayload).contains("\"hrvRmssdMs\":52.4")
            assertThat(success.jsonPayload).doesNotContain("null")
        }

    @Test
    fun `capture time is sent but only changes in the health summary change its hash`() =
        runTest {
            val reader =
                FakeHealthDataReader(
                    grantedPermissions = setOf(HealthConnectPermissions.READ_STEPS),
                    stepsByCall = List(20) { 100 } + 101,
                )
            val collector = HealthConnectCollector(reader)

            val first = collector.collect(now, zone) as CollectResult.Success
            val second = collector.collect(now.plusSeconds(60), zone) as CollectResult.Success
            val updated = collector.collect(now.plusSeconds(120), zone) as CollectResult.Success

            val firstPayload = Json.parseToJsonElement(first.jsonPayload).jsonObject
            val secondPayload = Json.parseToJsonElement(second.jsonPayload).jsonObject
            assertThat(firstPayload.getValue("capturedAt").toString()).isEqualTo("\"2026-12-23T21:00:00-05:00\"")
            assertThat(secondPayload.getValue("capturedAt").toString()).isEqualTo("\"2026-12-23T21:01:00-05:00\"")
            assertThat(second.contentHash).isEqualTo(first.contentHash)
            assertThat(updated.jsonPayload).contains("\"today\":101")
            assertThat(updated.contentHash).isNotEqualTo(first.contentHash)
        }

    @Test
    fun `omits ungranted metrics instead of serializing nulls`() =
        runTest {
            val reader =
                FakeHealthDataReader(
                    grantedPermissions = setOf(HealthConnectPermissions.READ_STEPS),
                    stepsByCall = listOf(1000, 2000, 3000, 4000, 5000, 6000, 7000),
                )
            val collector = HealthConnectCollector(reader)

            val result = collector.collect(now = now, zoneId = zone) as CollectResult.Success

            val jsonObj = Json.parseToJsonElement(result.jsonPayload).jsonObject
            assertThat(jsonObj.containsKey("steps")).isTrue()
            assertThat(jsonObj.containsKey("sleep")).isFalse()
            assertThat(jsonObj.containsKey("heartRate")).isFalse()
            assertThat(jsonObj.containsKey("activeCaloriesKcal")).isFalse()
            assertThat(jsonObj.containsKey("hrvRmssdMs")).isFalse()
            assertThat(jsonObj.containsKey("workouts")).isFalse()
        }

    @Test
    fun `returns permission denied when no foreground permissions granted`() =
        runTest {
            val reader = FakeHealthDataReader(grantedPermissions = emptySet())
            val collector = HealthConnectCollector(reader)

            assertThat(collector.collect(now = now, zoneId = zone)).isEqualTo(CollectResult.PermissionDenied)
        }

    @Test
    fun `falls back to 24h lookback for HRV when today has no reading yet`() =
        runTest {
            val reader =
                FakeHealthDataReader(
                    grantedPermissions = setOf(HealthConnectPermissions.READ_HRV),
                    hrvByCall = listOf(null, 48.7),
                )
            val collector = HealthConnectCollector(reader)

            val result = collector.collect(now = now, zoneId = zone) as CollectResult.Success
            assertThat(result.jsonPayload).contains("\"hrvRmssdMs\":48.7")
            assertThat(reader.hrvCalls).hasSize(2)
        }

    @Test
    fun `sync source reports background permission missing when foreground granted without background`() =
        runTest {
            val reader =
                FakeHealthDataReader(
                    grantedPermissions = setOf(HealthConnectPermissions.READ_STEPS),
                    supportsBackgroundRead = true,
                )
            val source = HealthConnectSyncSource(reader, HealthConnectCollector(reader))

            assertThat(source.checkStatus()).isEqualTo(SourceStatus.BackgroundPermissionMissing)
        }

    @Test
    fun `rethrows CancellationException instead of returning error`() =
        runTest {
            val reader =
                FakeHealthDataReader(
                    grantedPermissions = setOf(HealthConnectPermissions.READ_STEPS),
                    stepsError = CancellationException("cancelled"),
                )
            val collector = HealthConnectCollector(reader)

            var caught: CancellationException? = null
            try {
                collector.collect(now = now, zoneId = zone)
            } catch (e: CancellationException) {
                caught = e
            }

            assertThat(caught).isNotNull()
        }

    private class FakeHealthDataReader(
        private val availability: HealthAvailability = HealthAvailability.Available,
        private val grantedPermissions: Set<String> = emptySet(),
        private val supportsBackgroundRead: Boolean = true,
        private val stepsByCall: List<Int> = emptyList(),
        private val stepsError: Throwable? = null,
        private val activeCalories: Int? = null,
        private val sleep: SleepPayload? = null,
        private val heartRate: HeartRatePayload? = null,
        private val hrv: Double? = null,
        private val hrvByCall: List<Double?>? = null,
        private val workouts: List<WorkoutPayload> = emptyList(),
    ) : HealthDataReader {
        private var stepCallIdx = 0
        private var hrvCallIdx = 0
        val hrvCalls = mutableListOf<Pair<Instant, Instant>>()

        override fun getAvailability(): HealthAvailability = availability

        override suspend fun getPermissionsSnapshot(): HealthPermissionsSnapshot =
            HealthPermissionsSnapshot(
                grantedPermissions = grantedPermissions,
                supportsBackgroundRead = supportsBackgroundRead,
            )

        override suspend fun readStepsTotal(
            start: Instant,
            end: Instant,
        ): Int? {
            stepsError?.let { throw it }
            return stepsByCall.getOrNull(stepCallIdx++)
        }

        override suspend fun readActiveCaloriesKcal(
            start: Instant,
            end: Instant,
        ): Int? = activeCalories

        override suspend fun readSleepSummary(
            start: Instant,
            end: Instant,
        ): SleepPayload? = sleep

        override suspend fun readHeartRateSummary(
            start: Instant,
            end: Instant,
        ): HeartRatePayload? = heartRate

        override suspend fun readLatestHrvRmssdMs(
            start: Instant,
            end: Instant,
        ): Double? {
            hrvCalls.add(start to end)
            return hrvByCall?.getOrNull(hrvCallIdx++) ?: hrv
        }

        override suspend fun readWorkouts(
            start: Instant,
            end: Instant,
        ): List<WorkoutPayload> = workouts
    }
}
