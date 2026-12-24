# Developer Guide — TRMNL Companion

This guide covers the multi-module build conventions, architecture patterns, how to add a new `:source:*` telemetry plugin, and local testing workflows.

---

## 1. Tech Stack & Conventions

| Layer | Technology | Notes |
|---|---|---|
| **Build** | AGP 9.5.3 (built-in Kotlin 2.5.0), Gradle 9.9.4 | Do **not** apply `kotlin-android` or `kotlin-kapt`. All modules set `allWarningsAsErrors = true`. |
| **Convention Plugins** | `build-logic/convention` | `companion.jvm.library`, `companion.android.library`, `companion.android.compose`, `companion.metro`. |
| **UI** | Jetpack Compose + Material 3 Expressive | Always follow [`docs/DESIGN.md`](DESIGN.md); use `MaterialTheme.*` and `TrmnlTheme.extendedColors.*`. |
| **Architecture** | Circuit UDF (`0.40.0`) | Built-in Metro Circuit codegen (`enableCircuitCodegen = true`, no KSP). |
| **DI** | Metro (`1.6.1`) + `metrox-android` | `generateContributionProviders = true` allows contributed implementations to stay `internal`. |
| **Storage** | DataStore (`1.3.0`) + Google Tink (`datastore-tink`) | Encrypted `CredentialStore` (`AES256_GCM` + Android Keystore) and Preferences DataStore for sync metadata. |
| **Networking** | Retrofit `3.0.0` + OkHttp `5.5.1` + `kotlinx.serialization` | `Json { encodeDefaults = true; explicitNulls = false; ignoreUnknownKeys = true }`. |
| **Background Sync** | WorkManager (`2.12.0`) | Metro `@AssistedInject` + `@WorkerKey` + `AppWorkerFactory`. |
| **Formatting & Tests** | Kotlinter (`ktlint`), JUnit, Google Truth, `circuit-test`, `kotlinx-coroutines-test` | Prefer lightweight Fakes over mocking frameworks. |

---

## 2. How to Add a New `:source:<name>` Data Source

The app is structured so adding a future source (e.g., `:source:ankidroid` or `:source:loop-habits`) requires **zero changes** to `:core:sync`, `:core:network`, `:feature:pairing`, or `:feature:dashboard`:

1. **Register the source ID** in `core/model/.../CompanionModels.kt`:
   ```kotlin
   enum class SyncSourceId(val apiPath: String, val maxPayloadBytes: Int) {
       HEALTH_CONNECT("health", 4_096),
       SCREEN_TIME("screen-time", 2_048),
       ANKIDROID("ankidroid", 2_048), // new
   }
   ```
2. **Create `:source:<name>`** and include it in `settings.gradle.kts` and `app/build.gradle.kts`:
   ```kotlin
   plugins {
       alias(libs.plugins.companion.android.library)
       alias(libs.plugins.companion.android.compose)
       alias(libs.plugins.companion.metro)
       alias(libs.plugins.kotlin.serialization)
   }
   ```
3. **Implement `SyncSource`** and contribute it into Metro's multibinding `Set<SyncSource>`:
   ```kotlin
   @SingleIn(AppScope::class)
   @ContributesIntoSet(AppScope::class, binding = binding<SyncSource>())
   internal class AnkiDroidSyncSource(
       private val collector: AnkiDroidCollector,
   ) : SyncSource {
       override val id = SyncSourceId.ANKIDROID
       override val displayName = "AnkiDroid"
       override val description = "Due cards and daily review streak."
       override val defaultIntervalHours = 2L
       override val settingsScreen: Screen = AnkiDroidSettingsScreen

       override suspend fun checkStatus(): SourceStatus = ...
       override suspend fun collectSnapshot(now: Instant): CollectResult = collector.collect(now)
   }
   ```
4. **Implement the settings Circuit screen** (`@Serializable @CircuitSerializable(AppScope::class) data object AnkiDroidSettingsScreen : Screen`) with `@CircuitInject` Presenter + UI using `:core:ui` components (`TrmnlPaperCard`, `TrmnlSectionIconPlate`, `TrmnlStatusPill`, `TrmnlStatusBanner`).
5. **Wrap Android/OS APIs behind an internal reader interface** so the collector and JSON serializer are 100% JVM unit-tested (including payload-size assertions `<= id.maxPayloadBytes` and privacy checks).

---

## 3. Local Testing & Emulator Workflows

### Deep-Link Pairing (`trmnlcompanion://pair`)
Debug builds allow `http://` gateway URLs (e.g., local Wrangler dev server on `http://10.0.2.2:8787`), while release builds require `https://`:

```bash
# Test pairing deep link against production gateway
adb shell am start -W -a android.intent.action.VIEW \
  -d "trmnlcompanion://pair?code=XXXX-XXXX&api=https%3A%2F%2Fwellbeing.trmnl.us"

# Test pairing deep link against local Cloudflare Worker (wrangler dev)
adb shell am start -W -a android.intent.action.VIEW \
  -d "trmnlcompanion://pair?code=XXXX-XXXX&api=http%3A%2F%2F10.0.2.2%3A8787"
```

### Granting / Revoking Usage Access (`PACKAGE_USAGE_STATS`) on Emulator
```bash
# Grant Usage Access without clicking through Settings
adb shell appops set ink.trmnl.android.companion GET_USAGE_STATS allow

# Revoke Usage Access
adb shell appops set ink.trmnl.android.companion GET_USAGE_STATS deny
```

### Testing Health Connect Privacy Rationale Intents
```bash
# Android 13 and lower rationale intent
adb shell am start -W -a androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE \
  -n ink.trmnl.android.companion/us.trmnl.companion.MainActivity
```

### Testing Dark Mode (Obsidian Scale)
```bash
adb shell cmd uimode night yes   # Switch to Dark Mode
adb shell cmd uimode night no    # Switch back to Light Mode
```

---

## 4. Pre-Commit Verification

Always run before committing:

```bash
./gradlew formatKotlin
./gradlew assembleDebug testDebugUnitTest :core:model:test lintKotlin
```

For release/R8 verification:

```bash
./gradlew assembleRelease
```
