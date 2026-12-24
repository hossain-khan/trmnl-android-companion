package us.trmnl.companion.source.healthconnect

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class HealthPayloadSerializerTest {
    @Test
    fun `partial grants serialize only populated fields and the schema version`() {
        val request =
            HealthSyncRequest(
                date = "2026-12-23",
                steps = StepsPayload(today = 1_234),
                sleep = SleepPayload(totalMinutes = 420, stages = SleepStagesPayload(10, 200, 100, 110)),
                heartRate = HeartRatePayload(minBpm = 50, maxBpm = 105, peakBpm = 105),
                workouts = listOf(WorkoutPayload("walking", 40)),
            )

        val (payload, size) = HealthPayloadSerializer.encodeWithinLimit(request)

        val expected =
            """
            {
                "schemaVersion": 1,
                "date": "2026-12-23",
                "steps": {"today": 1234},
                "sleep": {"totalMinutes": 420, "stages": {"awake": 10, "light": 200, "deep": 100, "rem": 110}},
                "heartRate": {"minBpm": 50, "maxBpm": 105, "peakBpm": 105},
                "workouts": [{"type": "walking", "durationMinutes": 40}]
            }
            """.trimIndent()
        assertThat(Json.parseToJsonElement(payload)).isEqualTo(Json.parseToJsonElement(expected))
        assertThat(size).isEqualTo(payload.encodeToByteArray().size)
    }

    @Test
    fun `workouts are retained at the byte limit and trimmed when one byte over`() {
        val firstWorkout = WorkoutPayload("walking", 40)
        val request =
            HealthSyncRequest(
                date = "2026-12-23",
                steps = StepsPayload(today = 1_234),
                workouts = listOf(firstWorkout, WorkoutPayload("é", 20)),
            )
        val (_, initialSize) = HealthPayloadSerializer.encodeWithinLimit(request)
        val paddedType = "é" + "x".repeat(4_096 - initialSize)
        val atLimit = request.copy(workouts = listOf(firstWorkout, WorkoutPayload(paddedType, 20)))
        val overLimit = atLimit.copy(workouts = listOf(firstWorkout, WorkoutPayload(paddedType.replaceFirst("é", "€"), 20)))

        val (accepted, acceptedSize) = HealthPayloadSerializer.encodeWithinLimit(atLimit)
        val (trimmed, trimmedSize) = HealthPayloadSerializer.encodeWithinLimit(overLimit)

        assertThat(acceptedSize).isEqualTo(4_096)
        assertThat(accepted.encodeToByteArray().size).isEqualTo(acceptedSize)
        assertThat(accepted).contains(paddedType)
        val expected =
            """
            {
                "schemaVersion": 1,
                "date": "2026-12-23",
                "steps": {"today": 1234},
                "workouts": [{"type": "walking", "durationMinutes": 40}]
            }
            """.trimIndent()
        assertThat(Json.parseToJsonElement(trimmed)).isEqualTo(Json.parseToJsonElement(expected))
        assertThat(trimmedSize).isEqualTo(trimmed.encodeToByteArray().size)
    }
}
