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

### 5. Upgrade to a Newer Screenshot Release

1. Update `LIGHT_SRC` and `DARK_SRC` in `scripts/site/stage_site.py` to the new `project-resources/screenshots/...` folder.
2. Update the matching `paths:` filter in `.github/workflows/pages.yml`.
3. Update `file:` names in `site/js/screens.js` if any filenames changed, then run `python3 scripts/site/stage_site.py --out _site` (the script automatically verifies every referenced PNG exists).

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

## Enabling GitHub Pages (One-Time Repo Setup)

Once merged to `main`:
1. Open **Repository Settings -> Pages**.
2. Under **Build and deployment -> Source**, select **GitHub Actions**.
3. The **Deploy 3D Showcase to GitHub Pages** workflow will publish automatically to `https://hossain-khan.github.io/trmnl-android-companion/`.
