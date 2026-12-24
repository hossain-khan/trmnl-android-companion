<picture>
  <source media="(prefers-color-scheme: dark)" srcset="project-resources/github-banner/readme-banner-dark.png" />
  <source media="(prefers-color-scheme: light)" srcset="project-resources/github-banner/readme-banner-light.png" />
  <img alt="TRMNL Companion for Android" src="project-resources/github-banner/readme-banner-dark.png" />
</picture>

# TRMNL Companion (Android)

[![Android CI](https://github.com/hossain-khan/trmnl-android-companion/actions/workflows/android.yml/badge.svg)](https://github.com/hossain-khan/trmnl-android-companion/actions/workflows/android.yml) [![Android Release Build](https://github.com/hossain-khan/trmnl-android-companion/actions/workflows/android-release.yml/badge.svg)](https://github.com/hossain-khan/trmnl-android-companion/actions/workflows/android-release.yml)

A focused, privacy-first Android companion app that pushes opt-in, aggregated personal telemetry to **TRMNL e-paper displays** via a Cloudflare Workers 3P Native Plugin gateway ([`https://wellbeing.trmnl.us`](https://wellbeing.trmnl.us)).

Keeping this app separate from [`trmnl-android-buddy`](https://github.com/hossain-khan/trmnl-android-buddy) isolates sensitive Google Play permissions (`Health Connect`, `PACKAGE_USAGE_STATS`) from device management and lets any TRMNL user pair in seconds with a single-use QR code.

---

## Features

- **Zero-Permission QR & Deep-Link Pairing** - Scans `trmnlcompanion://pair?code=XXXX-XXXX&api=...` using Google Code Scanner (zero `CAMERA` permission), supports manual 8-character code entry, and works with both `https://wellbeing.trmnl.us` and custom/self-hosted gateways.
- **Encrypted Credentials at Rest** - Stores revocable device Bearer tokens (`deviceId`, `ingestToken`, `baseUrl`) in **Jetpack DataStore + Google Tink (`AES256_GCM` / Android Keystore)** with automatic corruption recovery. No TRMNL `user_id` or `user_uuid` is ever stored on Android.
- **Health Connect Source (`:source:health-connect`)** - Read-only, opt-in daily summaries (`< 4 KB`): 7-day steps, sleep with real stages (`awake`, `light`, `deep`, `rem`), resting/peak heart rate, active calories, workouts, and optional HRV, with optional background sync (`READ_HEALTH_DATA_IN_BACKGROUND`) and Android 14+ `VIEW_PERMISSION_USAGE` rationale support.
- **Screen Time Source (`:source:screen-time`)** - Opt-in `UsageStatsManager` summaries (`< 2 KB`): daily screen time, `KEYGUARD_HIDDEN` unlock count, 7-day rolling trend, and high-level category breakdown (`Social`, `Video`, `Productivity`, `Other`). Never collects notification text, window titles, or raw app histories, and never declares `QUERY_ALL_PACKAGES`.
- **Battery-Friendly Background Sync** - Shared `WorkManager` worker (`CompanionSyncWorker`) with SHA-256 content-hash deduplication, automatic token wipe on `401 UNAUTHORIZED`, and exponential backoff on `429`/`5xx`.
- **TRMNL Design Language** - Material 3 Expressive UI styled with Warm Archival Paper (light), Obsidian (dark), TRMNL Vermilion accents, and the bundled **TRMNL Sans** variable font (SIL OFL 1.1).

---

## Screenshots

Screens automatically switch between Light Mode and Dark Mode based on your GitHub theme.

<table>
  <tr>
    <th align="center">1. Pair Display</th>
    <th align="center">2. Dashboard</th>
    <th align="center">3. Health Connect</th>
    <th align="center">4. Screen Time</th>
    <th align="center">5. Verify Payload</th>
  </tr>
  <tr>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-dark/11_pairing_empty.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/05_pairing.png" />
        <img alt="Pair TRMNL Display screen" src="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/05_pairing.png" width="160" />
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-dark/01_dashboard_paired.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/17_dashboard_synced.png" />
        <img alt="Connected Dashboard screen" src="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/17_dashboard_synced.png" width="160" />
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-dark/04_health_connect_ready.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/16_health_connect_ready.png" />
        <img alt="Health Connect settings screen" src="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/16_health_connect_ready.png" width="160" />
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-dark/06_screen_time_ready.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/13_screen_time_ready.png" />
        <img alt="Screen Time settings screen" src="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/13_screen_time_ready.png" width="160" />
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-dark/05_health_connect_json.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/12_health_connect_json.png" />
        <img alt="Verified JSON payload preview" src="project-resources/screenshots/pixel-11-pro-2026.12.24-v0.1.0-light/12_health_connect_json.png" width="160" />
      </picture>
    </td>
  </tr>
  <tr>
    <td align="center"><sub>Scan QR or enter 8-char code</sub></td>
    <td align="center"><sub>Status, toggles &amp; last sync</sub></td>
    <td align="center"><sub>Read-only wellness access</sub></td>
    <td align="center"><sub>Categories only, no app names</sub></td>
    <td align="center"><sub>Inspect compact JSON before sync</sub></td>
  </tr>
</table>

---

## Architecture & Module Structure

Designed around a pluggable **`SyncSource`** SPI wired via **Metro DI (`@ContributesIntoSet`)** and **Circuit UDF**: adding a new data source means adding one `:source:<name>` module with zero changes to `:core:*` or `:feature:*`.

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
│   ├── dashboard/               # Unified source list, pairing status, toggles, and "Sync Now"
│   ├── pairing/                 # Google Code Scanner QR + manual 8-char code + Disconnect flow
│   └── privacy/                 # Privacy policy & OS permission disclosures (Health Connect rationale target)
├── source/
│   ├── health-connect/          # Health Connect SyncSource plugin, collector & settings screen
│   └── screen-time/             # UsageStatsManager SyncSource plugin, collector & settings screen
└── docs/
    ├── DESIGN.md                # TRMNL Material 3 / Material 3 Expressive design system guidelines
    ├── DEVELOPMENT.md           # Developer guide, adding new :source:* modules, local testing & adb tips
    ├── PLAY_STORE_CHECKLIST.md  # Play Console declarations, Data Safety form, and rollout checklist
    └── licenses/                # Bundled font licenses (TRMNL Sans SIL OFL 1.1)
```

---

## Quick Start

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
```

### Optional: Override Default Gateway URL Locally
By default the app targets `https://wellbeing.trmnl.us/`. You can override the default `BuildConfig.COMPANION_API_BASE_URL` in `local.properties` (or directly in the Pairing screen under **Custom gateway URL**):

```properties
COMPANION_API_BASE_URL=http://10.0.2.2:8787/
```

---

## Documentation

- [**Design Guidelines (`docs/DESIGN.md`)**](docs/DESIGN.md) - TRMNL Warm Paper & Obsidian palette, typography, shapes, and Material 3 Expressive component rules.
- [**Developer Guide (`docs/DEVELOPMENT.md`)**](docs/DEVELOPMENT.md) - Convention plugins, Circuit + Metro patterns, how to add a new `:source:*` module, and emulator testing commands.
- [**Play Store Checklist (`docs/PLAY_STORE_CHECKLIST.md`)**](docs/PLAY_STORE_CHECKLIST.md) - Permission audit, Health Connect & `PACKAGE_USAGE_STATS` declarations, and Data Safety answers.
- [**Release Signing (`RELEASE.md`)**](RELEASE.md) - Automated CI/CD keystore configuration for signed APK/AAB builds.

---

## License

Licensed under the MIT License - see [LICENSE](LICENSE).
Bundled **TRMNL Sans** variable font is licensed under the SIL Open Font License 1.1 - see [docs/licenses/TRMNL_SANS_OFL.txt](docs/licenses/TRMNL_SANS_OFL.txt).
