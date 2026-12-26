package us.trmnl.companion.source.healthconnect

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HealthSummaryFormatTest {
    @Test
    fun `formats present metrics and omits missing optional fields`() {
        val payload =
            """{"schemaVersion":1,"date":"2026-12-24","steps":{"today":444},"activeCaloriesKcal":20}"""

        assertThat(HealthPayloadSerializer.formatSummary(payload)).isEqualTo("444 steps · 20 kcal")
    }

    @Test
    fun `returns null for invalid json`() {
        assertThat(HealthPayloadSerializer.formatSummary("not json")).isNull()
        assertThat(HealthPayloadSerializer.formatLedgerEntries("not json")).isEmpty()
    }

    @Test
    fun `ledger distinguishes explicit zero from absent optional metrics`() {
        val payload =
            """{"schemaVersion":1,"date":"2026-12-24","steps":{"today":0},"activeCaloriesKcal":0,"sleep":{"totalMinutes":0}}"""

        assertThat(HealthPayloadSerializer.formatLedgerEntries(payload))
            .containsExactly(
                "Steps" to "0",
                "Sleep" to "0m",
                "Active calories" to "0 kcal",
            ).inOrder()
    }

    @Test
    fun `ledger formats full health metrics and omits absent ones`() {
        val payload =
            """
            {
              "schemaVersion": 1,
              "date": "2026-12-24",
              "steps": { "today": 8420 },
              "sleep": { "totalMinutes": 455 },
              "heartRate": { "restingBpm": 58, "avgBpm": 72, "minBpm": 52, "maxBpm": 148, "peakBpm": 148 },
              "activeCaloriesKcal": 420,
              "distanceMeters": 6200,
              "hrvRmssdMs": 46.2,
              "workouts": [{ "type": "running", "durationMinutes": 30 }]
            }
            """.trimIndent()

        assertThat(HealthPayloadSerializer.formatLedgerEntries(payload))
            .containsExactly(
                "Steps" to "8,420",
                "Sleep" to "7h 35m",
                "Resting heart rate" to "58 bpm",
                "Average heart rate" to "72 bpm",
                "Heart rate range" to "52-148 bpm",
                "Active calories" to "420 kcal",
                "Distance" to "6.2 km",
                "HRV (RMSSD)" to "46 ms",
                "Workouts" to "1 session",
            ).inOrder()
    }
}
