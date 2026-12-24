package us.trmnl.companion.source.screentime

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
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
                UsageEventRecord("system", todayStartMs + 500, UsageEventType.SCREEN_INTERACTIVE),
                UsageEventRecord("system", todayStartMs + 1_000, UsageEventType.KEYGUARD_HIDDEN),
                UsageEventRecord("com.example.chat", todayStartMs + 2_000, UsageEventType.NOTIFICATION_INTERRUPTION),
                UsageEventRecord("com.social.secretapp", todayStartMs + 60_000, UsageEventType.ACTIVITY_RESUMED),
                UsageEventRecord("com.social.secretapp", todayStartMs + 60_000 + (48 * 60_000L), UsageEventType.ACTIVITY_PAUSED),
                UsageEventRecord("system", todayStartMs + 3_999_000, UsageEventType.SCREEN_NON_INTERACTIVE),
                UsageEventRecord("system", todayStartMs + 3_999_500, UsageEventType.SCREEN_INTERACTIVE),
                UsageEventRecord("system", todayStartMs + 4_000_000, UsageEventType.KEYGUARD_HIDDEN),
                UsageEventRecord("com.example.mail", todayStartMs + 4_050_000, UsageEventType.NOTIFICATION_INTERRUPTION),
                UsageEventRecord("com.video.player", todayStartMs + 4_100_000, UsageEventType.ACTIVITY_RESUMED),
                UsageEventRecord(
                    "system",
                    todayStartMs + 4_100_000 + (36 * 60_000L),
                    UsageEventType.SCREEN_NON_INTERACTIVE,
                ),
                // Spurious Android 17 lock-side KEYGUARD_HIDDEN must NOT be counted as an unlock
                UsageEventRecord("system", todayStartMs + 4_100_000 + (36 * 60_000L) + 1_000, UsageEventType.KEYGUARD_HIDDEN),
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
        assertThat(jsonObj.keys).containsExactly("schemaVersion", "date", "timezone", "capturedAt", "screenTime")
        val screenTime = jsonObj.getValue("screenTime").jsonObject
        assertThat(screenTime.keys).containsExactly(
            "todayMinutes",
            "unlocks",
            "notificationsCount",
            "last7DaysMinutes",
            "last7DaysUnlocks",
            "firstUnlockAt",
            "lastActiveAt",
            "categories",
        )
        for (category in screenTime.getValue("categories").jsonArray) {
            assertThat(category.jsonObject.keys).containsExactly("name", "minutes")
        }
        assertThat(jsonObj["schemaVersion"].toString()).isEqualTo("1")
        assertThat(jsonObj["date"].toString()).isEqualTo("\"2026-12-23\"")
        assertThat(success.jsonPayload).contains("\"todayMinutes\":84")
        assertThat(success.jsonPayload).contains("\"unlocks\":2")
        assertThat(success.jsonPayload).contains("\"notificationsCount\":2")
        assertThat(success.jsonPayload).contains("\"last7DaysUnlocks\":[0,0,0,0,0,0,2]")
        assertThat(success.jsonPayload).contains("\"firstUnlockAt\":")
        assertThat(success.jsonPayload).contains("\"lastActiveAt\":")
        assertThat(success.jsonPayload).doesNotContain("com.example.chat")
        assertThat(success.jsonPayload).doesNotContain("com.example.mail")
        assertThat(success.jsonPayload).contains("\"name\":\"Social\",\"minutes\":48")
        assertThat(success.jsonPayload).contains("\"name\":\"Video\",\"minutes\":36")
    }

    @Test
    fun `screen time hash stays stable across capture times and changes on a new day`() {
        val collector = ScreenTimeCollector(FakeUsageEventReader(granted = true, eventsForRange = { _, _ -> emptyList() }))

        val first = collector.collect(now, zone) as CollectResult.Success
        val second = collector.collect(now.plusSeconds(60), zone) as CollectResult.Success
        val nextDay = collector.collect(now.plusSeconds(86_400), zone) as CollectResult.Success

        val firstPayload = Json.parseToJsonElement(first.jsonPayload).jsonObject
        val secondPayload = Json.parseToJsonElement(second.jsonPayload).jsonObject
        assertThat(firstPayload.getValue("capturedAt").toString()).isEqualTo("\"2026-12-23T21:00:00-05:00\"")
        assertThat(secondPayload.getValue("capturedAt").toString()).isEqualTo("\"2026-12-23T21:01:00-05:00\"")
        assertThat(second.contentHash).isEqualTo(first.contentHash)
        assertThat(nextDay.contentHash).isNotEqualTo(first.contentHash)
    }

    @Test
    fun `returns permission denied when usage access not granted`() {
        val reader = FakeUsageEventReader(granted = false)
        val collector = ScreenTimeCollector(reader)

        assertThat(collector.collect(now = now, zoneId = zone)).isEqualTo(CollectResult.PermissionDenied)
    }

    @Test
    fun `caps category breakdown at max 7 items merging excess into Other`() {
        val todayStartMs =
            now
                .atZone(zone)
                .toLocalDate()
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

        val categories =
            mapOf(
                "pkg.1" to "Social",
                "pkg.2" to "Video",
                "pkg.3" to "Games",
                "pkg.4" to "Productivity",
                "pkg.5" to "Audio",
                "pkg.6" to "News",
                "pkg.7" to "Maps",
                "pkg.8" to "Photo",
            )
        val events =
            categories.keys.flatMapIndexed { idx, pkg ->
                val start = todayStartMs + (idx * 20L * 60_000L)
                val durationMin = (10 - idx).toLong()
                listOf(
                    UsageEventRecord(pkg, start, UsageEventType.ACTIVITY_RESUMED),
                    UsageEventRecord(pkg, start + durationMin * 60_000L, UsageEventType.ACTIVITY_PAUSED),
                )
            }
        val reader =
            FakeUsageEventReader(
                granted = true,
                eventsForRange = { startMs, _ -> if (startMs == todayStartMs) events else emptyList() },
                categories = categories,
            )

        val result = ScreenTimeCollector(reader).collect(now = now, zoneId = zone) as CollectResult.Success
        assertThat(result.byteSize).isLessThan(SyncSourceId.SCREEN_TIME.maxPayloadBytes)
        assertThat(result.jsonPayload).contains("\"name\":\"Other\"")
        // Top 6 + Other = 7 categories max
        val categoryMatches = Regex("\"name\":").findAll(result.jsonPayload).count()
        assertThat(categoryMatches).isAtMost(7)
    }

    @Test
    fun `excludes system UI launcher and hub packages from screen time and ignores non-interactive unlocks`() {
        val todayStartMs =
            now
                .atZone(zone)
                .toLocalDate()
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

        val events =
            listOf(
                UsageEventRecord("android", todayStartMs + 1_000, UsageEventType.SCREEN_INTERACTIVE),
                UsageEventRecord("android", todayStartMs + 2_000, UsageEventType.KEYGUARD_HIDDEN),
                UsageEventRecord("com.android.systemui", todayStartMs + 3_000, UsageEventType.ACTIVITY_RESUMED),
                UsageEventRecord("com.google.android.apps.nexuslauncher", todayStartMs + 10 * 60_000L, UsageEventType.ACTIVITY_RESUMED),
                UsageEventRecord("com.example.reader", todayStartMs + 20 * 60_000L, UsageEventType.ACTIVITY_RESUMED),
                UsageEventRecord("com.google.assistant.hubui", todayStartMs + 35 * 60_000L, UsageEventType.ACTIVITY_RESUMED),
                UsageEventRecord("android", todayStartMs + 40 * 60_000L, UsageEventType.SCREEN_NON_INTERACTIVE),
                UsageEventRecord("android", todayStartMs + 40 * 60_000L + 500, UsageEventType.KEYGUARD_HIDDEN),
            )
        val reader =
            FakeUsageEventReader(
                granted = true,
                eventsForRange = { startMs, _ -> if (startMs == todayStartMs) events else emptyList() },
                categories = mapOf("com.example.reader" to "Productivity"),
            )

        val result = ScreenTimeCollector(reader).collect(now = now, zoneId = zone) as CollectResult.Success
        assertThat(result.jsonPayload).contains("\"todayMinutes\":15")
        assertThat(result.jsonPayload).contains("\"unlocks\":1")
        assertThat(result.jsonPayload).contains("\"name\":\"Productivity\",\"minutes\":15")
        assertThat(result.jsonPayload).doesNotContain("\"name\":\"Other\"")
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
