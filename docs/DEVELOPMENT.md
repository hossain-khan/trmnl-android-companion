# Developer Guide - TRMNL Companion

This guide covers the multi-module build conventions, architecture patterns, how to add a new `:source:*` telemetry plugin, and local testing workflows.

---

## 1. Module Structure

```text
trmnl-android-companion/
├── build-logic/                 # Composite Gradle convention plugins (AGP 9.5, Compose, Metro, Kotlinter)
├── app/                         # Application shell (TRMNLCompanionApp, MainActivity, AppGraph, Manifest)
├── core/
│   ├── model/                   # Pure JVM models: SyncSourceId, PairingLinkParser, CollectResult, PairingCredentials
│   ├── security/                # Jetpack DataStore + Google Tink (Android Keystore AEAD) CredentialStore
│   ├── network/                 # Retrofit + OkHttp CompanionApiClient (/api/v1/pair, /api/v1/{source}/sync)
│   ├── sync/                    # SyncSource SPI, SyncEngine, SyncPreferencesRepository, CompanionSyncWorker, SyncScheduler
│   └── ui/                      # Material 3 Expressive TRMNL theme, bundled TRMNL Sans, shared components
├── feature/
│   ├── dashboard/               # Dashboard, Onboarding, Sync Settings & Sync Activity (Circuit screens)
│   ├── pairing/                 # Google Code Scanner QR + manual 8-char code + Gateway info + Disconnect
│   └── privacy/                 # Privacy policy & OS permission disclosures + About screen
├── source/
│   ├── health-connect/          # Health Connect SyncSource plugin, collector & settings screen
│   └── screen-time/             # UsageStatsManager SyncSource plugin, collector & settings screen
├── site/                        # Zero-build Three.js 3D interactive showcase (demo.companion.trmnl.us)
├── scripts/                     # Site staging (site/stage_site.py) & Play Store / OG asset generators
└── docs/
    ├── DESIGN.md                # TRMNL Material 3 / Material 3 Expressive design system guidelines
    ├── DEVELOPMENT.md           # Developer guide, adding new :source:* modules, local testing & adb tips
    ├── PLAY_STORE_CHECKLIST.md  # Play Console declarations, Data Safety form, and rollout checklist
    └── licenses/                # Bundled font licenses (TRMNL Sans SIL OFL 1.1)
```

---

## 2. Tech Stack & Conventions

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
| **Snapshot Tests** | Roborazzi (`1.84.0`) + ComposablePreviewScanner (`0.11.1`) | Centralized in `:app` (`app/src/test/snapshots/`), covering `@TrmnlScreenPreviews` & `@TrmnlComponentPreviews`. |

---

## 3. How to Add a New `:source:<name>` Data Source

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

## 4. Quick Start & Local Setup

### Prerequisites
- JDK 21 (for Gradle 9.9 / AGP 9.5)
- Android SDK 37 (`compileSdk = 37.1`, `minSdk = 28`)

### Build & Verify
```bash
# Format Kotlin sources (Kotlinter / ktlint)
./gradlew formatKotlin

# Build debug & minified R8 release APKs
./gradlew assembleDebug
./gradlew assembleRelease

# Run all JVM unit tests & formatting lint
./gradlew testDebugUnitTest :core:model:test lintKotlin

# Verify Compose preview snapshots (Roborazzi)
./gradlew :app:verifyRoborazziDebug

# Stage & verify the 3D interactive demo site (1-to-1 Light/Dark screenshot parity)
python3 scripts/site/stage_site.py --out _site
```

### Optional: Target a Local Gateway URL (Debug Builds)
By default the app targets `https://companion.trmnl.us/`. In debug builds, `http://` origins are permitted for local development (`10.0.2.2`, `127.0.0.1`, `localhost`). Enter your local gateway URL (for example `http://10.0.2.2:8787/`) in the Pairing screen under **Custom gateway URL**, or launch via the `trmnlcompanion://pair` deep link below.

---

## 5. Local Testing & Emulator Workflows

### Deep-Link Pairing (`trmnlcompanion://pair`)
Debug builds allow `http://` gateway URLs (e.g., local Wrangler dev server on `http://10.0.2.2:8787`), while release builds require `https://`:

```bash
# Test pairing deep link against production gateway
adb shell am start -W -a android.intent.action.VIEW \
  -d "trmnlcompanion://pair?code=XXXX-XXXX&api=https%3A%2F%2Fcompanion.trmnl.us"

# Test pairing deep link against local Cloudflare Worker (wrangler dev)
adb shell am start -W -a android.intent.action.VIEW \
  -d "trmnlcompanion://pair?code=XXXX-XXXX&api=http%3A%2F%2F10.0.2.2%3A8787"
```

### Granting / Revoking Usage Access (`PACKAGE_USAGE_STATS`) on Emulator
```bash
# Grant Usage Access without clicking through Settings
adb shell appops set ink.trmnl.android.companion GET_USAGE_STATS allow

# If a sideloaded APK on Android 13+ gets stuck with Uid mode=ignore after allowing Restricted Settings:
adb shell cmd appops set --uid ink.trmnl.android.companion GET_USAGE_STATS default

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

## 6. Pre-Commit Verification

Always run before committing:

```bash
./gradlew formatKotlin
./gradlew assembleDebug testDebugUnitTest :core:model:test lintKotlin
```

For release/R8 verification:

```bash
./gradlew assembleRelease
```

For Compose snapshot verification (or trigger the **Record Roborazzi Snapshot Baselines** GitHub Actions workflow to update Linux baselines):

```bash
./gradlew :app:verifyRoborazziDebug
```
