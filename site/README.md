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
        ├── studio.js           # Three.js renderer, OrbitControls, desk grid, Day/Night lights, camera flights
        ├── phone3d.js          # Procedural 3D Pixel phone, screen transition shader, tap recoil, X-Ray layers
        ├── trmnlDisplay3d.js   # Procedural 3D TRMNL OG white frame + custom GLSL 1-bit Bayer e-paper shader
        └── syncBeam3d.js       # 3D Bezier Vermilion pixel-packet stream + mid-air Gateway Cloud node
```

Supporting files outside `site/`:
- `scripts/site/stage_site.py` - Copies `site/`, `v0.8.0` Light/Dark screenshots, TRMNL display PNGs, app icon, and `trmnl_sans_variable.ttf` into `_site/`, and verifies every file referenced in `screens.js` exists.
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

### 4. Tweak Tactile Sound Effects (`site/js/sound.js`)

All sounds are synthesized on the fly with the browser's native **Web Audio API** (oscillators + bandpass-filtered noise bursts), so there are zero external audio files or licensing concerns:
- `playTap()` - short triangle-wave pitch drop for UI taps
- `playSyncStart()` - soft three-note ascending chime
- `playEpaperRefresh()` - bandpass-filtered paper shimmer + warm settle note
- `playXrayToggle(opening)` - gentle pitch glide for Privacy X-Ray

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
