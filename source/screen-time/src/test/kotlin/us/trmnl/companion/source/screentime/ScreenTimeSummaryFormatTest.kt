package us.trmnl.companion.source.screentime

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ScreenTimeSummaryFormatTest {
    @Test
    fun `formats screen time with optional unlocks and notifications`() {
        val payload =
            """{"schemaVersion":1,"date":"2026-12-24","screenTime":{"todayMinutes":71,"unlocks":25,"notificationsCount":83}}"""

        assertThat(ScreenTimePayloadSerializer.formatSummary(payload))
            .isEqualTo("71m screen time · 25 unlocks · 83 notifications")
    }

    @Test
    fun `omits absent optional metrics`() {
        val payload =
            """{"schemaVersion":1,"date":"2026-12-24","screenTime":{"todayMinutes":42}}"""

        assertThat(ScreenTimePayloadSerializer.formatSummary(payload)).isEqualTo("42m screen time")
    }

    @Test
    fun `ledger distinguishes explicit zero from absent optional fields`() {
        val payload =
            """{"schemaVersion":1,"date":"2026-12-24","screenTime":{"todayMinutes":0,"unlocks":0}}"""

        assertThat(ScreenTimePayloadSerializer.formatLedgerEntries(payload))
            .containsExactly(
                "Screen time" to "0m",
                "Unlocks" to "0",
            ).inOrder()
    }

    @Test
    fun `ledger formats screen time hours unlocks notifications and categories`() {
        val payload =
            """
            {
              "schemaVersion": 1,
              "date": "2026-12-24",
              "screenTime": {
                "todayMinutes": 135,
                "unlocks": 42,
                "notificationsCount": 18,
                "categories": [
                  { "name": "Social", "minutes": 50 },
                  { "name": "Productivity", "minutes": 40 }
                ]
              }
            }
            """.trimIndent()

        assertThat(ScreenTimePayloadSerializer.formatLedgerEntries(payload))
            .containsExactly(
                "Screen time" to "2h 15m",
                "Unlocks" to "42",
                "Notifications" to "18",
                "Categories" to "Social 50m, Productivity 40m",
            ).inOrder()
    }
}
