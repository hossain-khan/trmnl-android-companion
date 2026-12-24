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
}
