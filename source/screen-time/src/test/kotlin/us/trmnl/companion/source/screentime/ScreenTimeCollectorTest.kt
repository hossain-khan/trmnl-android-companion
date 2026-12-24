package us.trmnl.companion.source.screentime

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import us.trmnl.companion.core.model.CollectResult
import us.trmnl.companion.core.model.SyncSourceId
import java.time.Instant
import java.time.ZoneId

class ScreenTimeCollectorTest {
    private val zone = ZoneId.of("America/New_York")
    private val now = Instant.parse("2026-12-24T02:00:00Z") // 2026-12-23 21:00 EST

    @Test
    fun `aggregates foreground durations unlocks and categories without leaking package names`() {
        val todayStartMs =
            now
                .atZone(zone)
                .toLocalDate()
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

        val todayEvents =
            listOf(
                UsageEventRecord("system", todayStartMs + 1_000, UsageEventType.KEYGUARD_HIDDEN),
                UsageEventRecord("com.social.secretapp", todayStartMs + 60_000, UsageEventType.ACTIVITY_RESUMED),
                UsageEventRecord("com.social.secretapp", todayStartMs + 60_000 + (48 * 60_000L), UsageEventType.ACTIVITY_PAUSED),
                UsageEventRecord("system", todayStartMs + 4_000_000, UsageEventType.KEYGUARD_HIDDEN),
                UsageEventRecord("com.video.player", todayStartMs + 4_100_000, UsageEventType.ACTIVITY_RESUMED),
                UsageEventRecord(
                    "system",
                    todayStartMs + 4_100_000 + (36 * 60_000L),
                    UsageEventType.SCREEN_NON_INTERACTIVE,
                ),
            )

        val reader =
            FakeUsageEventReader(
                granted = true,
                eventsForRange = { startMs, _ -> if (startMs == todayStartMs) todayEvents else emptyList() },
                categories =
                    mapOf(
                        "com.social.secretapp" to "Social",
                        "com.video.player" to "Video",
                    ),
            )
        val collector = ScreenTimeCollector(reader)

        val result = collector.collect(now = now, zoneId = zone)

        assertThat(result).isInstanceOf(CollectResult.Success::class.java)
        val success = result as CollectResult.Success
        assertThat(success.byteSize).isLessThan(SyncSourceId.SCREEN_TIME.maxPayloadBytes)
        assertThat(success.contentHash).hasLength(64)

        // Privacy assertion: raw package names must never appear in the serialized JSON
        assertThat(success.jsonPayload).doesNotContain("com.social.secretapp")
        assertThat(success.jsonPayload).doesNotContain("com.video.player")
        assertThat(success.jsonPayload).doesNotContain("null")

        val jsonObj = Json.parseToJsonElement(success.jsonPayload).jsonObject
        assertThat(jsonObj["schemaVersion"].toString()).isEqualTo("1")
        assertThat(jsonObj["date"].toString()).isEqualTo("\"2026-12-23\"")
        assertThat(success.jsonPayload).contains("\"todayMinutes\":84")
        assertThat(success.jsonPayload).contains("\"unlocks\":2")
        assertThat(success.jsonPayload).contains("\"name\":\"Social\",\"minutes\":48")
        assertThat(success.jsonPayload).contains("\"name\":\"Video\",\"minutes\":36")
    }

    @Test
    fun `returns permission denied when usage access not granted`() {
        val reader = FakeUsageEventReader(granted = false)
        val collector = ScreenTimeCollector(reader)

        assertThat(collector.collect(now = now, zoneId = zone)).isEqualTo(CollectResult.PermissionDenied)
    }

    private class FakeUsageEventReader(
        private val granted: Boolean,
        private val eventsForRange: (Long, Long) -> List<UsageEventRecord> = { _, _ -> emptyList() },
        private val categories: Map<String, String> = emptyMap(),
    ) : UsageEventReader {
        override fun hasUsageAccessPermission(): Boolean = granted

        override fun readEvents(
            startMs: Long,
            endMs: Long,
        ): List<UsageEventRecord> = eventsForRange(startMs, endMs)

        override fun resolveCategoryName(packageName: String): String = categories[packageName] ?: AndroidUsageEventReader.CATEGORY_OTHER
    }
}
