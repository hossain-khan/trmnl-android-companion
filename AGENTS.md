# Project Overview

TRMNL Companion - Privacy-first Android companion app using Jetpack Compose (Material 3 Expressive), Circuit UDF (Unidirectional Data Flow), Metro DI, DataStore + Google Tink, and WorkManager to push opt-in daily telemetry summaries to `https://companion.trmnl.us/`.

## Project Structure

```
trmnl-android-companion/
├── build-logic/                 # Composite Gradle convention plugins (AGP 9.5, Compose, Metro, Kotlinter)
├── app/                         # Application shell (TRMNLCompanionApp, MainActivity, AppGraph, Manifest)
├── core/
│   ├── model/                   # Pure Kotlin JVM models (SyncSourceId, PairingLinkParser, CollectResult, PairingCredentials)
│   ├── security/                # Encrypted credential storage (DataStore + Tink AEAD) & @ApplicationContext
│   ├── network/                 # Retrofit + OkHttp CompanionApiClient (/api/v1/pair, /api/v1/{source}/sync)
│   ├── sync/                    # SyncSource SPI, SyncEngine, SyncPreferencesRepository, CompanionSyncWorker, SyncScheduler
│   └── ui/                      # Material 3 Expressive TRMNL theme, bundled TRMNL Sans font, shared components
├── feature/
│   ├── dashboard/               # Dashboard, Onboarding, Sync Settings & Sync Activity (Circuit screens)
│   ├── pairing/                 # Google Code Scanner QR + manual 8-char code + Gateway info + Disconnect
│   └── privacy/                 # Privacy policy, OS permission disclosures & About screen (Circuit screens)
├── source/
│   ├── health-connect/          # Health Connect SyncSource plugin, collector & settings screen
│   └── screen-time/             # UsageStatsManager SyncSource plugin, collector & settings screen
├── docs/
│   ├── DESIGN.md                # TRMNL Material 3 / Material 3 Expressive design guidelines
│   ├── DEVELOPMENT.md           # Developer guide, adding new :source:* modules, and adb testing tips
│   └── PLAY_STORE_CHECKLIST.md  # Play Console declarations, Data Safety form, and rollout checklist
└── gradle/libs.versions.toml    # Centralized dependency & plugin versions
```

## Build & Toolchain

Dependency and Gradle versions live in `gradle/libs.versions.toml` and `gradle/wrapper/gradle-wrapper.properties`:
- **AGP 9.5+ built-in Kotlin**: Do NOT apply `kotlin-android` or `kotlin-kapt`. Use `kotlin.compilerOptions {}` (not `android.kotlinOptions {}`) and `android.sourceSets.kotlin {}` for custom source dirs.
- **Convention plugins (`build-logic/`)**: All library modules use `companion.jvm.library`, `companion.android.library`, `companion.android.compose`, and `companion.metro`, which enforce `allWarningsAsErrors.set(true)`, Kotlinter, `generateContributionProviders.set(true)`, and `enableCircuitCodegen.set(true)` (no KSP/KAPT needed).

## Architecture Patterns

### Circuit UDF
1. **Screens**: `@Serializable` + `@CircuitSerializable(AppScope::class)` types implementing `Screen` (with nested `@Stable`/`@Immutable` `State : CircuitUiState` and `Event : CircuitUiEvent`).
2. **Presenters**: `@CircuitInject(MyScreen::class, AppScope::class)` with `@Inject` (or `@AssistedInject` when injecting `Navigator` / `Screen`) on a `Presenter<State>` class. Events flow up, state flows down.
3. **UI**: `@CircuitInject(MyScreen::class, AppScope::class) @Composable fun MyContent(state: MyScreen.State, modifier: Modifier = Modifier)`.

### Metro Dependency Injection
- **Interface bindings**: Use `@ContributesBinding(AppScope::class)` (`@Inject` is implicit since Metro 0.10.0). Implementation classes can be `internal` because `generateContributionProviders.set(true)` is enabled.
- **Pluggable `SyncSource`s**: Each `:source:*` module binds its `SyncSource` implementation with `@SingleIn(AppScope::class)` + `@ContributesIntoSet(AppScope::class, binding = binding<SyncSource>())` and provides its own Circuit `settingsScreen`. Source modules must never depend on each other or on `:feature:*`.
- **Binding modules**: Use `@ContributesTo(AppScope::class)` + `@BindingContainer`. Avoid leaking internal library types (like `DataStore` or `Aead`) onto `:app`'s compile classpath - expose domain interfaces (`CredentialStore`, `SyncPreferencesRepository`) instead.
- **`metrox-android`**: `AppGraph` extends `MetroAppComponentProviders` and `TRMNLCompanionApp` implements `MetroApplication` so `MetroAppComponentFactory` constructor-injects `MainActivity` via `@ActivityKey`.
- **Qualifiers & map keys**: `@ApplicationContext` (`us.trmnl.companion.core.di`), `@ActivityKey`, and `@WorkerKey`.

### WorkManager Workers
1. Annotate the `CoroutineWorker` class with `@AssistedInject` and inject `@ApplicationContext context: Context` and `@Assisted params: WorkerParameters`.
2. Add a nested `@WorkerKey(MyWorker::class)`, `@ContributesIntoMap(AppScope::class, binding = binding<WorkerInstanceFactory<*>>())`, `@AssistedFactory` `interface Factory : WorkerInstanceFactory<MyWorker>`.
3. Enqueue work via `SyncScheduler` / `WorkManager`.

### Backend API & Privacy Guardrails
- **Strict API schemas (`companion.trmnl.us`)**: Always serialize with `Json { encodeDefaults = true; explicitNulls = false }`, never include unknown keys, and enforce per-source byte limits (`4096 B` Health Connect, `2048 B` Screen Time, `1024 B` Pair).
- **Privacy posture**: Never declare `CAMERA` (use Google Code Scanner), `QUERY_ALL_PACKAGES`, or `AD_ID`. Never upload raw package names, notification text, or store TRMNL `user_id`/`user_uuid` on Android.

## UI & Code Style

- **Design System**: Follow [`docs/DESIGN.md`](docs/DESIGN.md) for all new screens, components, and overlays (Warm Paper + Obsidian Dark + TRMNL Vermilion palette, `TrmnlTheme.extendedColors`, bundled `TRMNL Sans`, pill buttons, `12dp`/`16dp` paper-well cards with `1dp` `outlineVariant` borders, and tabular numerals).
- **Formatting**: Follow official Kotlin conventions; enforced by Kotlinter (`ktlint`).
- **No em-dashes**: Never use the em-dash character (`—`) anywhere in this project (code, comments, UI copy, docs, scripts, or workflows). Always use a normal ASCII hyphen/dash (`-`) instead.
- **Material 3**: Always use `androidx.compose.material3.*` (never Material 2). Never hardcode colors (e.g., `Color(0xFF...)`, `Color.Red`); always use `MaterialTheme.colorScheme.*`, `TrmnlTheme.extendedColors.*`, `MaterialTheme.shapes.*`, and `MaterialTheme.typography.*`.

## Commands & Testing

**Always run before committing:**
```bash
./gradlew formatKotlin
./gradlew assembleDebug testDebugUnitTest :core:model:test lintKotlin
```

**Release / R8 verification:**
```bash
./gradlew assembleRelease
```

**Compose Snapshot Tests (Roborazzi):**
```bash
./gradlew :app:verifyRoborazziDebug
./gradlew :app:recordRoborazziDebug   # or trigger 'Record Roborazzi Snapshot Baselines' workflow on GitHub Actions
```

### Release Tagging, Changelog & Artifact Naming
- **Tag format**: Always tag releases as bare SemVer without a `v` prefix (e.g., `0.1.0`, NOT `v0.1.0`).
- **Release artifact prefix**: Keep `APP_ARTIFACT_PREFIX: trmnl-companion` in `.github/workflows/android-release.yml` (hyphenated, matching the repo/product name).
- **Changelog (`CHANGELOG.md`)**: Follow [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/). Whenever adding a user-facing feature, bug fix, or notable change, add a concise entry under `## [Unreleased]` (`Added`, `Changed`, `Fixed`, `Removed`) in the same PR. Skip pure internal refactors or trivial formatting changes unless user-visible. When cutting a release, move `## [Unreleased]` entries under `## [X.Y.Z] - YYYY-MM-DD`, update the bottom compare links, and reuse those notes for the GitHub release body.

- Write unit tests for collectors, serializers, repositories, and presenters covering success, error, and edge cases.
- Use **Google Truth** (`Truth.assertThat(...)`) for all test assertions (avoid `org.junit.Assert.*`).
- **Always use Fakes, never Mocks**: Do NOT add or use mocking frameworks (e.g., Mockito, MockK). Always create lightweight fake implementations (e.g., `FakeCredentialStore`, `FakeHealthDataReader`, `FakeUsageEventReader`, `FakeNavigator`).

## Screenshots, Play Store & 3D GitHub Pages Showcase (`site/`)

- **Keep Light & Dark screenshot parity**: Whenever recapturing screenshots for a new release (under `project-resources/screenshots/<device>-<YYYY.MM.DD>-v<X.Y.Z>-{light,dark}/`), capture **every required screen variation in both Light Mode and Dark Mode** following the 4-stage checklist in `site/README.md` (including all 5 Sync Frequency states `30m / 1h / 3h / 6h / 12h`, all 6 Sync Activity filter & cleared states, foreground-only & full-ready Health Connect states, What Gets Shared ledgers, exact JSON previews, and Manage Display collapsed/expanded).
- **Keep the 3D showcase in sync**: Whenever adding a new Circuit screen, major UI state, or recapturing a release:
  1. Add/update the screen entry, hotspots (using optional `expectText` when a hotspot label paraphrases on-screen copy), and copy in `site/js/screens.js`.
  2. Point `LIGHT_SRC` / `DARK_SRC` in `scripts/site/stage_site.py` and `scripts/site/validate_hotspots_ocr.py` and the `paths:` filter in `.github/workflows/pages.yml` to the new screenshot version folder (and update `scripts/play-store/config.vX.Y.Z.json`, `scripts/play-store/generate_github_banners.py`, and `README.md` if regenerating marketing assets).
  3. Run `python3 scripts/site/stage_site.py --out _site` (verifies Light/Dark parity, unwired PNGs, and `screens.js` graph/UV integrity) and `scripts/site/validate_hotspots_ocr.py --theme both` (verifies hotspot UV boxes against rendered screenshot text; also enforced in `.github/workflows/pages.yml`).

## GitHub CLI (`gh`) Sandbox Workaround

If `gh` fails in an agent sandbox due to remote URL parsing (especially with SSH remotes):
```bash
zsh -f -c 'gh pr create --repo hossain-khan/trmnl-android-companion ...'
```
