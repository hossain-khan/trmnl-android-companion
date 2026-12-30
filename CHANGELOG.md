# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.10.0] - 2026-12-30

### Changed
- Display the bare gateway host (e.g. `companion.trmnl.us`) instead of the full URL with `https://` and trailing `/` on the Dashboard status card (#133).
- Show a compact health indicator dot (green when healthy, amber when restricted or missing permissions, red on sync errors) next to the `Syncs every …` row on the Dashboard (#133).

### Fixed
- Propagate coroutine cancellation (`CancellationException`) properly in `HealthConnectCollector` instead of reporting it as a sync error (#131).

## [0.9.0] - 2026-12-27

### Changed
- Highlight the **Health Connect** and **Screen Time** cards below with a staggered vermilion spotlight pulse, synced `SegmentTick` haptics, and an inline hint when tapping **Choose Data Sources** on the Dashboard (#117).
- Show an inline progress indicator (`Generating preview...`) on **Preview on this phone** in Health Connect and Screen Time while collecting local summaries, and move Screen Time preview collection off the main thread (#115).

## [0.8.5] - 2026-12-27

### Changed
- Show the category count as a single-line row in the Screen Time **What gets shared** preview ledger (with full per-category minutes available under **View exact JSON**) (#110).

### Fixed
- Prevent long values in the **What gets shared** preview ledger from crushing row labels vertically (#110).

## [0.8.4] - 2026-12-27

### Fixed
- Resolve Screen Time app categories (`Video`, `Social`, `Productivity`, etc.) locally on Android 11+ using launchable-app `<queries>` package visibility instead of collapsing third-party apps into `"Other"` (#107, #108).

## [0.8.3] - 2026-12-27

### Changed
- Moved **View App Intro** from **Sync Settings** to **About** (#103).

## [0.8.2] - 2026-12-27

### Changed
- Enlarged the privacy shield illustration in onboarding (#100).

### Fixed
- Skip uploads when a source is turned off or its display pairing changes during collection, and keep results from an old pairing out of the new pairing's sync activity (#98).
- Preserve the selected background sync interval when pairing another display (#97).

## [0.8.1] - 2026-12-27

### Fixed
- Aligned privacy overview checkmarks with the first line of each item at standard and enlarged text sizes (#90).

## [0.8.0] - 2026-12-26

### Added
- Added a **Data Sync Settings** shortcut card on **Manage TRMNL Display** when paired, showing the active sync cadence and returning directly to the Dashboard on Back (#72).

### Changed
- Animated the **Pair another device** replacement form expand/collapse and button label transition on **Manage TRMNL Display** (#73).
- Polished **Sync Settings** (R10): animated frequency chip transitions, crossfading approximate cadence copy with a proportional 12-hour cadence dial, serialized rapid frequency changes, animated background-access state changes on return, expandable stale-sync alert guidance, and smooth empty-state transitions after clearing activity (#71).
- Animated the 3-node **About Gateway Server** schematic (R07) with a single-pass Android -> HTTPS Gateway -> TRMNL ("Next refresh") packet flow, selectable endpoint URL, RTL-aware drawing, and stacked layout at large font scales (#70).
- Sync Activity (R09) groups events by local day, explains failures and skipped uploads on demand, and distinguishes an empty history from a filter with no matches. Activity recorded before this update starts fresh (#68).
- Privacy & Disclosures (R08) now opens with a short overview and separates local data, shared summaries, and steps to stop sync or delete synced history (#67).
- Health Connect and Screen Time (R05) explain how granting access affects sync and confirm new grants on return; partial Health Connect access remains valid, local previews are easier to find, and Screen Time disclosures explain that summaries include notification counts without notification text (#66).

## [0.7.0] - 2026-12-26

### Added
- Animated e-paper sync feedback on the Dashboard miniature TRMNL display (R01): rotating sync icon while sending, narrow 1-bit Bayer dithered ink sweep + confirmation check + light haptic on plugin sync, check-only confirmation when up to date, and typed pairing-scoped manual sync results (#59).
- New-pairing confirmation on the Dashboard (R02): short phone-to-display dotted path animation, confirmation check, `"You're connected!"` header transition, and immediate access to the next guided action (#61).

### Changed
- Guided Dashboard primary actions (R03): leads paired users through choosing data sources, resolving access, and sending their first summary before returning to **Sync Now** (#60).
- Device management keeps replacement pairing controls collapsed behind **Pair another device** while keeping **Disconnect Device** accessible (#61).
- Responsive Dashboard source cards (R04): retain valid status across refreshes without flashing back to checking, transition status pill text and semantic colors together, crossfade last-synced timestamps, animate error visibility without shifting the toggle, and add a subtle one-shot icon confirmation when enabling a source (#62).
- Upgraded local payload inspection to **What gets shared** (R06) on Health Connect and Screen Time settings with a **Preview on this phone** action, animated reveal, structured metric ledger, local verification mark, neutral byte budget meter, collapsible **View exact JSON** with smooth chevron motion, and one-shot copy confirmation (#63).

## [0.6.0] - 2026-12-25

### Added
- Added the **About** screen info icon to the Privacy & Disclosures top app bar (matching Sync Settings) (#54).
- Added a dedicated **Sync Activity** screen (`SyncHistoryScreen`) storing up to 100 on-device sync events with source and status filter chips and a one-tap Clear action (#55, #56).

### Changed
- Capped inline **Recent Activity** in Sync Settings to the 10 most recent events with a **View All Activity** button, aligned **Stale Sync Alerts** title casing, and respected the device's 12h/24h time format (#55, #56).

## [0.5.1] - 2026-12-25

### Added
- Linked the newly open-sourced API Gateway repository (`trmnl-companion-worker`) across the About screen, Privacy & Disclosures screen, About Gateway Server sheet, and README (#51).

### Changed
- Refreshed the README **TRMNL Display Layouts** showcase with the redesigned TRMNL OG 1-bit e-paper layouts across all dashboard modes (#49).

## [0.5.0] - 2026-12-25

### Added
- Dedicated **About** screen accessible via the info icon in Sync Settings, featuring an interactive animated TRMNL OG e-paper display illustration with periodic 1-bit dithered refresh flicker, version/build/commit metadata, and open-source repository links (#47).

### Changed
- Clarified Privacy & Disclosures and Disconnect copy to distinguish stopping local uploads on Android from revoking devices or deleting synced history in the TRMNL portal (#41).

### Fixed
- Guarded `SyncEngine` against stale/delayed HTTP 401 or in-flight responses wiping or polluting newly saved pairing credentials (#42).
- Stopped remaining sync sources immediately on shared-quota HTTP 429, persisted the `Retry-After` cooldown window, and scheduled delayed WorkManager retries honoring `Retry-After` (#42).
- Cleared per-source deduplication hashes and sync metadata on Disconnect and re-pairing so the first background upload on a new pairing is not skipped (#42).
- Removed unused `BuildConfig.COMPANION_API_BASE_URL` build config field (#42).

### Security
- Enforced strict origin-only validation in `PairingLinkParser.normalizeBaseUrl` (rejecting userinfo, query, fragment, and non-root paths) and gated `allowHttp` strictly to debug builds (#43).
- Added an explicit confirmation dialog on `PairingScreen` before pairing to any non-default gateway server (#43).
- Disabled automatic HTTP/HTTPS redirects on `OkHttpClient` and added `network_security_config.xml` forbidding cleartext traffic in release builds (#43).
- Added Keystore-invalidation recovery in `SecurityModule` so corrupted Tink keyset preferences reset cleanly to unpaired state (#43).

## [0.4.0] - 2026-12-25

### Added
- **Open Source & Auditable** card with GitHub icon and repository link on the Privacy & Disclosures screen (#37).
- Snackbar confirmation when toggling a data source's sync on or off on the Dashboard (#38, #39).

### Changed
- Relicensed repository from MIT to Apache License 2.0 to align with the TRMNL Companion API gateway repository (#36).

### Fixed
- Tapping the sync toggle on an ungranted data source on the Dashboard now redirects to that source's permission disclosure screen instead of flipping ON while permissions are still needed (#38, #39).

## [0.3.0] - 2026-12-25

### Added
- Hyperlinked "plugin settings" on the Pair TRMNL Display screen to `https://trmnl.com/plugins` so users can open TRMNL plugin settings directly from their phone (#28).
- Info icon on the Gateway Server URL field and an **About Gateway Server** bottom sheet with a 3-node data-flow diagram and future self-hosting note (#27, #29).
- One-tap **Paste** button, uppercase character keyboard, and IME Done submission on the 8-character pairing code field, plus animated expand/collapse with a flush-left chevron toggle for the gateway URL (#31).

### Changed
- Updated default Gateway Server URL from `https://wellbeing.trmnl.us/` to `https://companion.trmnl.us/` (#30).
- Upgraded the Dashboard display illustration (`TrmnlDisplayIllustration`) to use the iconic pure-vector TRMNL OG e-paper frame with a miniature sparkline (#32).

## [0.2.1] - 2026-12-24

### Fixed
- Release-build crash when opening the QR code scanner caused by R8 full mode stripping ML Kit's `ComponentRegistrar` no-arg constructors (#25).

## [0.2.0] - 2026-12-24

### Added
- Swipeable 4-page first-run onboarding experience explaining TRMNL Companion, opt-in data sources, privacy-first local aggregation, and QR pairing (#18).
- Replayable **View App Intro** entry in Sync Settings while automatically bypassing onboarding for already-paired users (#18).
- Pure-vector TRMNL OG device frame artwork and proportional Android phone illustration with center punch-hole camera cutout in onboarding, plus refined margin-free SVG asset (#21).
- **TRMNL Display Layouts** showcase in README featuring Combined mode across Full, Half Horizontal, Half Vertical, and Quadrant e-paper layouts (#16).
- Codecov coverage badge in README.

### Fixed
- Adaptive 2-pane landscape layout for `OnboardingScreen` on landscape phones, foldables, and tablets (#20).
- Onboarding top bar vertical jump on Page 4 when `Skip` disappears, and bumped the TRMNL Companion header glyph (`24.dp`) and wordmark (`titleMedium`) (#22).

## [0.1.0] - 2026-12-24

### Added
- Privacy-first Android companion app (`ink.trmnl.android.companion`) built with Jetpack Compose (Material 3 Expressive), Circuit UDF, Metro DI, DataStore + Google Tink AEAD, and WorkManager.
- **Device Pairing**: Google Code Scanner QR pairing (no `CAMERA` permission required), manual 8-character pairing code entry, and one-tap Disconnect.
- **Health Connect Sync Source**: Opt-in daily wellness summary collection (steps, sleep, resting heart rate, HRV with 24h fallback, active calories, exercise minutes) with strict `4096 B` payload cap and JSON payload preview.
- **Screen Time Sync Source**: Opt-in daily screen time summary via `UsageStatsManager` (total duration, unlocks, category breakdown without uploading raw package names) with strict `2048 B` payload cap and JSON payload preview.
- **Sync Settings & Diagnostics**: Dedicated Sync Settings screen with configurable background cadence (`30m`, `1h`, `3h`, `6h`, `12h`), capped 20-entry on-device sync history, conditional background battery restriction warning, and opt-in stale-sync local alerts (`POST_NOTIFICATIONS` requested on toggle) with TRMNL glyph notification icon (#8, #10, #11, #15).
- **Quick Settings Tile (`TRMNL Sync`)**: One-tap manual sync from the Android Quick Settings shade with TRMNL glyph icon (#8, #12).
- **Privacy Screen**: Built-in privacy policy and OS permission disclosures.
- **Payload Deduplication**: Skips redundant uploads when daily summaries have not changed and surfaces clear `"Up to date - no new changes"` feedback.
- **R8 Release Hardening & Signing**: Minified release builds, cryptographic signature verification in CI, and automated GitHub Release APK/AAB publishing (`trmnl-companion-v<version>`).

[Unreleased]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.10.0...HEAD
[0.10.0]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.9.0...0.10.0
[0.9.0]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.8.5...0.9.0
[0.8.5]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.8.4...0.8.5
[0.8.4]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.8.3...0.8.4
[0.8.3]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.8.2...0.8.3
[0.8.2]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.8.1...0.8.2
[0.8.1]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.8.0...0.8.1
[0.8.0]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.7.0...0.8.0
[0.7.0]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.6.0...0.7.0
[0.6.0]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.5.1...0.6.0
[0.5.1]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.5.0...0.5.1
[0.5.0]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.4.0...0.5.0
[0.4.0]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.3.0...0.4.0
[0.3.0]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.2.1...0.3.0
[0.2.1]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.2.0...0.2.1
[0.2.0]: https://github.com/hossain-khan/trmnl-android-companion/compare/0.1.0...0.2.0
[0.1.0]: https://github.com/hossain-khan/trmnl-android-companion/releases/tag/0.1.0
