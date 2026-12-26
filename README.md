<picture>
  <source media="(prefers-color-scheme: dark)" srcset="project-resources/github-banner/readme-banner-dark.png" />
  <source media="(prefers-color-scheme: light)" srcset="project-resources/github-banner/readme-banner-light.png" />
  <img alt="TRMNL Companion for Android" src="project-resources/github-banner/readme-banner-dark.png" />
</picture>

# TRMNL Companion (Android)

[![Android CI](https://github.com/hossain-khan/trmnl-android-companion/actions/workflows/android.yml/badge.svg)](https://github.com/hossain-khan/trmnl-android-companion/actions/workflows/android.yml) [![Android Release Build](https://github.com/hossain-khan/trmnl-android-companion/actions/workflows/android-release.yml/badge.svg)](https://github.com/hossain-khan/trmnl-android-companion/actions/workflows/android-release.yml) [![codecov](https://codecov.io/gh/hossain-khan/trmnl-android-companion/graph/badge.svg?token=VO6TRPMZPL)](https://codecov.io/gh/hossain-khan/trmnl-android-companion)

A calm, privacy-first Android app that syncs optional daily **Health Connect** and **Screen Time** summaries to your **TRMNL e-paper display**.

Learn more, set up the plugin, and review full privacy details at **[companion.trmnl.us](https://companion.trmnl.us/)**. Both this Android app and the **[API Gateway & e-paper renderer (`trmnl-companion-worker`)](https://github.com/hossain-khan/trmnl-companion-worker)** are open source under Apache 2.0.

---

## What It Does

- **Pair in seconds** - Scan a single-use QR code (or type the 8-character code) from your TRMNL plugin settings. No TRMNL password is ever entered in this app.
- **Health Connect (optional, read-only)** - Share daily totals for steps, sleep stages, heart rate, active calories, workouts, and HRV.
- **Screen Time (optional)** - Share daily total screen time, unlock count, 7-day trend, and high-level categories (`Social`, `Video`, `Productivity`, `Other`).
- **Preview before syncing** - Inspect the exact compact JSON summary right on your phone before anything is sent.
- **Light & Dark Mode** - Styled with TRMNL's Warm Paper and Obsidian palettes so it feels right at home beside your display.

---

## Screenshots

Explore all 27 Light & Dark Mode screens and live e-paper syncs in the **[Interactive 3D User-Flow Showcase](https://hossain-khan.github.io/trmnl-android-companion/)**, or browse highlights below (screens automatically switch between Light Mode and Dark Mode based on your GitHub theme).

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
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-dark/06_pairing.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/06_pairing.png" />
        <img alt="Pair TRMNL Display screen" src="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/06_pairing.png" width="160" />
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-dark/24_dashboard_synced.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/24_dashboard_synced.png" />
        <img alt="Connected Dashboard screen" src="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/24_dashboard_synced.png" width="160" />
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-dark/20b_health_connect_ready.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/20b_health_connect_ready.png" />
        <img alt="Health Connect settings screen" src="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/20b_health_connect_ready.png" width="160" />
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-dark/21_screen_time_ready.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/21_screen_time_ready.png" />
        <img alt="Screen Time settings screen" src="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/21_screen_time_ready.png" width="160" />
      </picture>
    </td>
    <td align="center">
      <picture>
        <source media="(prefers-color-scheme: dark)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-dark/20_health_connect_json.png" />
        <source media="(prefers-color-scheme: light)" srcset="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/20_health_connect_json.png" />
        <img alt="Verified JSON payload preview" src="project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/20_health_connect_json.png" width="160" />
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

## TRMNL Display Layouts

Example **Combined (Daily Goals)** layouts rendered on TRMNL OG (1-bit e-paper, 800x480 landscape):

<p align="center">
  <img alt="TRMNL Full layout - Daily Goals" src="project-resources/trmnl-displays/combined-og_png-landscape-full.png" width="760" />
  <br />
  <sub><strong>Full</strong> - Daily step, sleep, and screen time goals with progress bars, distance, resting heart rate, and unlocks</sub>
</p>

<table>
  <tr>
    <th align="center">Half Horizontal</th>
    <th align="center">Half Vertical</th>
    <th align="center">Quadrant</th>
  </tr>
  <tr>
    <td align="center">
      <img alt="TRMNL Half Horizontal layout" src="project-resources/trmnl-displays/combined-og_png-landscape-half_horizontal.png" width="320" />
    </td>
    <td align="center">
      <img alt="TRMNL Half Vertical layout" src="project-resources/trmnl-displays/combined-og_png-landscape-half_vertical.png" width="200" />
    </td>
    <td align="center">
      <img alt="TRMNL Quadrant layout" src="project-resources/trmnl-displays/combined-og_png-landscape-quadrant.png" width="240" />
    </td>
  </tr>
</table>

### Other Full-Screen Dashboard Modes

<table>
  <tr>
    <th align="center">Combined (Breakdown)</th>
    <th align="center">Health Only</th>
    <th align="center">Screen Time Only</th>
  </tr>
  <tr>
    <td align="center">
      <img alt="TRMNL Combined Screen Time Breakdown layout" src="project-resources/trmnl-displays/breakdown_combined-og_png-landscape-full.png" width="260" />
    </td>
    <td align="center">
      <img alt="TRMNL Health Connect only layout" src="project-resources/trmnl-displays/health-og_png-landscape-full.png" width="260" />
    </td>
    <td align="center">
      <img alt="TRMNL Screen Time only layout" src="project-resources/trmnl-displays/screen_time-og_png-landscape-full.png" width="260" />
    </td>
  </tr>
  <tr>
    <td align="center"><sub>Screen time categories + steps, sleep, and resting HR</sub></td>
    <td align="center"><sub>Steps, sleep stages, 7-day trend, and active energy</sub></td>
    <td align="center"><sub>Daily budget, category bars, unlocks, and 7-day trend</sub></td>
  </tr>
</table>

---

## Get Started

1. Install the **TRMNL Companion** plugin from your TRMNL dashboard (details at [companion.trmnl.us](https://companion.trmnl.us/)).
2. Open the plugin's **Settings** page to generate a single-use pairing QR code.
3. Scan the QR code in the **TRMNL Companion** Android app and choose which summaries to share.

---

## Privacy at a Glance

- **Zero ads, zero tracking, zero data selling.**
- **No camera permission** (QR scanning uses Google Code Scanner) and **no raw app names or notification text** uploaded.
- **Rolling 30-day retention** - manage devices and erase synced data in the TRMNL plugin settings. **Disconnect This Device** in the app stops sync from that phone. See the [setup and privacy guide](https://companion.trmnl.us/docs).
- Kept separate from [`trmnl-android-buddy`](https://github.com/hossain-khan/trmnl-android-buddy) so optional health and screen time permissions stay isolated and transparent.

---

## For Developers

All architecture, module layout, build commands, and contributor docs live in `docs/`:

- [**Developer Guide (`docs/DEVELOPMENT.md`)**](docs/DEVELOPMENT.md) - Module structure, tech stack, local setup, adding new data sources, and testing commands.
- [**Design Guidelines (`docs/DESIGN.md`)**](docs/DESIGN.md) - TRMNL Material 3 / Material 3 Expressive design system.
- [**Play Store Checklist (`docs/PLAY_STORE_CHECKLIST.md`)**](docs/PLAY_STORE_CHECKLIST.md) - Permission audit, declarations, and Data Safety answers.
- [**Release Signing (`keystore/RELEASE.md`)**](keystore/RELEASE.md) - CI/CD keystore configuration for signed builds.

---

## License

Licensed under the Apache License 2.0 - see [LICENSE](LICENSE).
Bundled **TRMNL Sans** variable font is licensed under the SIL Open Font License 1.1 - see [docs/licenses/TRMNL_SANS_OFL.txt](docs/licenses/TRMNL_SANS_OFL.txt).
