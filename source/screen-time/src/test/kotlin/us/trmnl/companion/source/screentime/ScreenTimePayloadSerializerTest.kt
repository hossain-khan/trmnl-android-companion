package us.trmnl.companion.source.screentime

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class ScreenTimePayloadSerializerTest {
    @Test
    fun `minimal summary keeps zero minutes and omits unset fields`() {
        val request = ScreenTimeSyncRequest(date = "2026-12-23", screenTime = ScreenTimePayload(todayMinutes = 0))

        val (payload, size) = ScreenTimePayloadSerializer.encodeWithinLimit(request)

        val expected = """{"schemaVersion":1,"date":"2026-12-23","screenTime":{"todayMinutes":0}}"""
        assertThat(Json.parseToJsonElement(payload)).isEqualTo(Json.parseToJsonElement(expected))
        assertThat(size).isEqualTo(payload.encodeToByteArray().size)
    }

    @Test
    fun `category is retained at the byte limit and omitted when one byte over`() {
        val request =
            ScreenTimeSyncRequest(
                date = "2026-12-23",
                screenTime = ScreenTimePayload(todayMinutes = 15, categories = listOf(ScreenTimeCategoryPayload("é", 15))),
            )
        val (_, initialSize) = ScreenTimePayloadSerializer.encodeWithinLimit(request)
        val paddedName = "é" + "x".repeat(2_048 - initialSize)
        val atLimit = request.copy(screenTime = request.screenTime.copy(categories = listOf(ScreenTimeCategoryPayload(paddedName, 15))))
        val overLimit =
            request.copy(
                screenTime =
                    request.screenTime.copy(
                        categories = listOf(ScreenTimeCategoryPayload(paddedName.replaceFirst("é", "€"), 15)),
                    ),
            )

        val (accepted, acceptedSize) = ScreenTimePayloadSerializer.encodeWithinLimit(atLimit)
        val (trimmed, trimmedSize) = ScreenTimePayloadSerializer.encodeWithinLimit(overLimit)

        assertThat(acceptedSize).isEqualTo(2_048)
        assertThat(accepted.encodeToByteArray().size).isEqualTo(acceptedSize)
        assertThat(accepted).contains(paddedName)
        val expected = """{"schemaVersion":1,"date":"2026-12-23","screenTime":{"todayMinutes":15}}"""
        assertThat(Json.parseToJsonElement(trimmed)).isEqualTo(Json.parseToJsonElement(expected))
        assertThat(trimmedSize).isEqualTo(trimmed.encodeToByteArray().size)
    }
}
