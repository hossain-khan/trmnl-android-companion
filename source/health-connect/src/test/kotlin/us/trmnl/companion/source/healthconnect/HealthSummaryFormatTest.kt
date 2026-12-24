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
    }
}
