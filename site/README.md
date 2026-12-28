# TRMNL Companion - Interactive 3D Showcase (`site/`)

A zero-build **Three.js** web experience deployed to GitHub Pages that lets visitors explore all 27 Light & Dark Mode screens of **TRMNL Companion**, trigger live 3D e-paper syncs, and inspect the app's privacy architecture.

---

## Quick Start (Local Preview)

Requires **Python 3.9+** (no Node.js or `npm install` needed):

```bash
python3 scripts/site/stage_site.py --serve
```

Open `http://127.0.0.1:8080/` in your browser.
- Every time you edit files in `site/`, re-run `python3 scripts/site/stage_site.py --out _site` (or restart `--serve`) and refresh the browser.
- `_site/` is gitignored and rebuilt automatically by `.github/workflows/pages.yml` on every push to `main` so screenshots are never duplicated in git.

---

## Architecture & File Guide

```text
site/
├── index.html                  # Semantic HUD shell, FOUC-free theme script, Three.js importmap
├── styles/
│   └── main.css                # TRMNL Warm Paper + Obsidian + Vermilion tokens (light-dark()), TRMNL Sans font
└── js/
    ├── app.js                  # Main controller: raycasting, hover tooltips, keyboard shortcuts, HUD sync
    ├── screens.js              # Declarative 27-screen flow graph, chapters, camera presets, UV hotspots
    ├── sound.js                # Procedural Web Audio API tactile sounds (zero external audio files)
    └── scene/
        ├── studio.js           # Three.js renderer, RoomEnvironment IBL, OrbitControls, desk grid, Day/Night lights
        ├── phone3d.js          # Sculpted Pixel 11 Pro Light-Gray chassis, rounded glass & screen shader, tap recoil, X-Ray
        ├── trmnlDisplay3d.js   # Real TRMNL OG CAD enclosure (STLLoader) + GLSL 1-bit Bayer e-paper shader
        └── syncBeam3d.js       # 3D Bezier Vermilion pixel-packet stream + mid-air Gateway Cloud node
```

Supporting files outside `site/`:
- `scripts/site/stage_site.py` - Copies `site/`, `v0.8.0` Light/Dark screenshots, TRMNL display PNGs, TRMNL OG STL meshes, app icon, and `trmnl_sans_variable.ttf` into `_site/`, and verifies every file referenced in `screens.js` exists.
- `project-resources/trmnl-frame/og_model/` - Official TRMNL OG 3D CAD enclosure STLs (`ENCLOSURE_FRONT-2.4.stl`, `ENCLOSURE_BACK-2.4.stl`, `KICKSTAND-2.4.stl`) sourced from **[usetrmnl/mounts](https://github.com/usetrmnl/mounts)** under the **MIT License**.
- `.github/workflows/pages.yml` - Builds `_site/` and deploys via `actions/deploy-pages`.

---

## How to Customize Common Things

### 1. Edit or Add Screen Hotspots (`site/js/screens.js`)

Each screen entry in `SCREENS` looks like this:

```js
{
  id: "24",
  file: "24_dashboard_synced.png",
  chapter: "sync",
  title: "Calmly synced to e-paper",
  desc: "Both Health Connect and Screen Time are Ready...",
  camera: "dualDesk",        // Key from CAMERA_PRESETS
  display: "combined",       // Key from DISPLAY_LAYOUTS
  hotspots: [
    {
      label: "Sync Now -> Replay 3D E-Paper Refresh!",
      uv: [0.08, 0.27, 0.55, 0.08], // [x, y, width, height]
      target: "24",
      action: "sync",        // Optional: triggers 3D Sync Beam + e-paper refresh
    },
  ],
}
```

**Understanding `uv: [x, y, w, h]`:**
- All values are normalized `0.0` to `1.0` inside the **cropped** phone screen (Android status bar top `7.2%` and bottom gesture pill `2.5%` are cropped out by the shader in `phone3d.js`).
- `x = 0.0` is the left edge of the screen; `x = 1.0` is the right edge.
- `y = 0.0` is the **top** of the app bar (just below the status bar); `y = 1.0` is the **bottom** of the screen.
- Tip: To convert a raw Pixel 11 Pro (`1080x2410`) pixel rect `(px, py, pw, ph)` into `uv`:
  - `x = px / 1080`
  - `y = (py - 2410 * 0.072) / (2410 * (1 - 0.072 - 0.025))`
  - `w = pw / 1080`
  - `h = ph / (2410 * 0.903)`

### 2. Adjust Camera Angles (`site/js/screens.js` -> `CAMERA_PRESETS`)

World coordinates on the 3D studio desk:
- **Phone center:** `(-1.12, -0.05, 0.16)`
- **TRMNL Display center:** `(1.42, -0.28, -0.18)`
- **Desk surface:** `y = -1.32`

Each preset specifies `{ pos: [x, y, z], target: [x, y, z] }`. Keeping `target.x` slightly negative on desktop shifts both devices right so they stay clear of the left-hand Story Card.

### 3. Tweak the 1-Bit E-Paper Refresh Shader (`site/js/scene/trmnlDisplay3d.js`)

`EPAPER_FRAG` implements a 4x4 ordered Bayer dithering matrix (`bayer4`) sweeping left-to-right across `vUv.x` as `uProgress` goes from `0.0` to `1.0`.
- Change `speed` in `TrmnlDisplay3D.update()` to make the sweep faster or slower.
- Change `paperTint` in `EPAPER_FRAG` to adjust the warm e-paper substrate hue.

### 4. Tweak Ambient Music & Tactile Sound Effects (`site/js/sound.js`)

Sound is **enabled by default** and fades in smoothly on the visitor's first pointer or keyboard interaction (respecting browser autoplay policies), pausing automatically when the tab is hidden. Everything is synthesized live with the browser's native **Web Audio API** (zero external audio files or third-party licensing):
- **Calm Ambient Studio Music** - Continuous constant-energy overlapping `Cmaj9 / Am9 / Fmaj7 / Dm9` pads routed through a `145 Hz` rumble-cut high-pass filter and a procedurally generated `4.0s` stereo convolution reverb, paired with sparse felt-piano notes and subtle tape echo.
- **Easy Tuning Constants (top of `site/js/sound.js`):**
  - `MUSIC_MASTER_GAIN` (`0.048`) - overall background music volume
  - `PAD_ROOT_GAIN` (`0.06`) & `PAD_HARMONY_GAIN` (`0.045`) - background pad warmth / low-end hum balance
  - `FELT_PIANO_GAIN` (`0.16`) - delicate felt-piano note level
  - `REVERB_WET_GAIN` (`0.72`) - acoustic room reverb lushness
  - `CHORD_INTERVAL_MS` (`11000`) - pacing of seamless overlapping chord crossfades
- **Tactile SFX:** `playTap()`, `playSyncStart()`, `playEpaperRefresh()`, and `playXrayToggle(opening)`.

### 5. Upgrade to a Newer Screenshot Release (Full 31-Screen Checklist)

When recapturing screenshots for a new release (with Android Demo Mode enabled: `5:00`, `LTE`, `Wifi`, `100%`), capture **every variation in both Light Mode and Dark Mode** across 4 stages so no interactive state breaks:

- **Stage 1 - Before Pairing (10 screens):**
  - `01_onboarding_welcome.png`, `02_onboarding_sources.png`, `03_onboarding_privacy.png`, `04_onboarding_ready.png`
  - `05_dashboard_unpaired.png`, `06_pairing.png`, `07_pairing_gateway_expanded.png`, `08_pairing_gateway_info_sheet.png`
  - `09_privacy_policy.png`, `11_about_app.png`
- **Stage 2 - Paired, Before Sources (5 screens):**
  - `12_dashboard_paired_guided.png`, `13_manage_paired.png`, `14_manage_paired_expanded.png`
  - `15_health_connect_ungranted.png`, `16_screen_time_ungranted.png`
- **Stage 3 - Sources Connected, Before First Sync (8 screens):**
  - `17_dashboard_send_first_summary.png` (Screen Time `Ready`, Health Connect `Permission needed`)
  - `18_health_connect_foreground_only.png`, `19_health_connect_what_gets_shared.png`, `20_health_connect_json.png`, `20b_health_connect_ready.png` (after granting Background Read)
  - `21_screen_time_ready.png`, `22_screen_time_what_gets_shared.png`, `23_screen_time_json.png`
- **Stage 4 - After Syncs, All 5 Sync Frequencies & Sync Activity Filters (13 screens):**
  - `10a_sync_settings_30m.png`, `10_sync_settings.png` (`1h`), `10b_sync_settings_3h.png`, `10c_sync_settings_6h.png`, `10d_sync_settings_12h.png`
  - `24_dashboard_synced.png`, `25_sync_settings_activity.png`, `26_sync_activity_all.png`, `26a_sync_activity_health.png`, `26b_sync_activity_screen_time.png`, `26c_sync_activity_sent.png`, `26d_sync_activity_up_to_date.png`, `26e_sync_activity_empty.png`

After capturing:
1. Update `LIGHT_SRC` and `DARK_SRC` in `scripts/site/stage_site.py` to the new `project-resources/screenshots/...` folder (and `scripts/site/validate_hotspots_ocr.py`).
2. Update the matching `paths:` filter in `.github/workflows/pages.yml`.
3. Add or update entries in `site/js/screens.js` for any new screens or changed button positions.
4. Run both automated validators locally (both also run automatically in `.github/workflows/pages.yml` on every PR and gate deployment):
   - **Parity & navigation graph validator:** `python3 scripts/site/stage_site.py --out _site` - verifies 1-to-1 Light/Dark parity, missing/unwired PNGs, valid `chapter`/`camera`/`display`/`target` IDs, UV bounds in `[0, 1]`, overlap warnings, and BFS reachability across all screens.
   - **Visual OCR hotspot validator:** `python3 scripts/site/validate_hotspots_ocr.py --theme both` (requires Python 3.12 with `rapidocr-onnxruntime` and `pillow`; pass `--debug-dir /tmp/hotspot-debug` to render green/red UV overlay PNGs) - reads rendered text inside each cropped Light & Dark screenshot and verifies every text-bearing hotspot lands on its expected button/chip/card (printing suggested `[x, y, w, h]` UV coordinates on any mismatch). Use optional `expectText` on a hotspot in `site/js/screens.js` when a label paraphrases on-screen UI copy.

---

## Keyboard Shortcuts

| Key | Action |
|---|---|
| `Left` / `Right` | Previous / Next screen |
| `S` | Trigger Live 3D Sync Beam & e-paper refresh |
| `T` | Toggle Day / Night studio & phone theme |
| `X` | Toggle Privacy X-Ray exploded view |
| `G` | Show / hide tappable hotspot rings |
| `M` | Mute / unmute tactile sound effects |
| `R` | Reset 3D camera framing |

---

## Deployment (Cloudflare Workers Static Assets & GitHub Pages)

- **Primary live URL (Cloudflare Workers Static Assets):** `https://demo.companion.trmnl.us/` (built with `python3 scripts/site/stage_site.py --out _site` and deployed via `npx wrangler deploy --assets=_site --compatibility-date=2026-01-01 --name=trmnl-android-companion`).
- **GitHub Pages mirror:** `.github/workflows/pages.yml` also deploys `_site/` automatically to `https://hossain-khan.github.io/trmnl-android-companion/`.
