#!/usr/bin/env python3
"""Render GitHub README 4:1 hero banners (dark + light) and 1280x640 Open Graph social card.

Uses headless Chrome + Pillow (zero npm deps) with exact TRMNL palette and cropped Pixel 11 Pro captures.
"""

from __future__ import annotations

import base64
import os
import shutil
import subprocess
import tempfile
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw

REPO_ROOT = Path(__file__).resolve().parents[2]
OUT_DIR = REPO_ROOT / "project-resources" / "github-banner"

APP_ICON = REPO_ROOT / "project-resources" / "app-icon" / "play_store_512.png"
SHOT_DASH_LIGHT = REPO_ROOT / "project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/24_dashboard_synced.png"
SHOT_DASH_DARK = REPO_ROOT / "project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-dark/24_dashboard_synced.png"
SHOT_HC_LIGHT = REPO_ROOT / "project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/20b_health_connect_ready.png"
SHOT_ST_LIGHT = REPO_ROOT / "project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light/21_screen_time_ready.png"

TRMNL_WHITE_FRAME = REPO_ROOT / "project-resources/trmnl-frame/trmnl-frame-og-model-white.webp"
LAYOUT_COMBINED = REPO_ROOT / "project-resources/trmnl-displays/combined-og_png-landscape-full.png"

CROP_TOP = 0.072
CROP_BOTTOM = 0.025

GRAIN_SVG = (
    "data:image/svg+xml;utf8,"
    "%3Csvg viewBox='0 0 200 200' xmlns='http://www.w3.org/2000/svg'%3E"
    "%3Cfilter id='n'%3E%3CfeTurbulence type='fractalNoise' baseFrequency='0.85' numOctaves='3' stitchTiles='stitch'/%3E%3C/filter%3E"
    "%3Crect width='100%25' height='100%25' filter='url(%23n)' opacity='1'/%3E%3C/svg%3E"
)


def find_chrome() -> str:
    env_bin = os.environ.get("CHROME_BIN")
    if env_bin and Path(env_bin).exists():
        return env_bin
    for candidate in (
        "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
        "/Applications/Chromium.app/Contents/MacOS/Chromium",
        shutil.which("google-chrome"),
        shutil.which("chromium"),
    ):
        if candidate and Path(candidate).exists():
            return str(candidate)
    raise FileNotFoundError("Google Chrome or Chromium not found. Set CHROME_BIN.")


def file_to_data_uri(path: Path) -> str:
    return f"data:image/png;base64,{base64.b64encode(path.read_bytes()).decode('ascii')}"


def crop_phone_to_uri(src: Path, tmp_dir: Path) -> str:
    im = Image.open(src).convert("RGB")
    w, h = im.size
    top = int(h * CROP_TOP)
    bottom = int(h * (1.0 - CROP_BOTTOM))
    cropped = im.crop((0, top, w, bottom))
    dst = tmp_dir / f"cropped_{src.parent.name}_{src.name}"
    cropped.save(dst, "PNG")
    return file_to_data_uri(dst)


def composite_trmnl_white_frame_to_uri(layout_png: Path, tmp_dir: Path) -> str:
    """Composite an 800x480 1-bit e-paper layout inside the recessed white TRMNL OG frame.

    Uses multiply blending over the frame's warm e-paper interior so the natural inner
    bezel shadow falls realistically across the rendered layout, then trims outer empty padding.
    """
    frame = Image.open(TRMNL_WHITE_FRAME).convert("RGBA")
    layout = Image.open(layout_png).convert("RGB")

    # Inner recessed window of trmnl-frame-og-model-white.webp (1556x1162):
    # outer frame body is x=180..1375, y=180..981; recessed screen is x=232..1324, y=236..908.
    screen_w, screen_h = 1068, 641  # exact 800:480 (5:3) aspect ratio
    screen_x = 228 + (1102 - screen_w) // 2
    screen_y = 226 + (692 - screen_h) // 2

    resized_layout = layout.resize((screen_w, screen_h), Image.LANCZOS)
    region_rgba = frame.crop((screen_x, screen_y, screen_x + screen_w, screen_y + screen_h))
    blended_rgb = ImageChops.multiply(region_rgba.convert("RGB"), resized_layout)
    blended_rgba = blended_rgb.convert("RGBA")
    blended_rgba.putalpha(region_rgba.getchannel("A"))
    frame.paste(blended_rgba, (screen_x, screen_y))

    # Crop tightly to the solid white frame body (x=180..1376, y=180..982) and apply a
    # clean rounded-corner mask so the source WebP's baked-in shadow is completely removed.
    # CSS box-shadow then renders a smooth, unclipped shadow in both Light and Dark themes.
    tight = frame.crop((180, 180, 1376, 982))
    mask = Image.new("L", tight.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        (0, 0, tight.size[0] - 1, tight.size[1] - 1),
        radius=16,
        fill=255,
    )
    tight.putalpha(mask)

    dst = tmp_dir / f"framed_{layout_png.stem}.png"
    tight.save(dst, "PNG")
    return file_to_data_uri(dst)


def gateway_readme_banner_html(
    theme: str,
    icon_uri: str,
    phone_uri: str,
    framed_combined_uri: str,
) -> str:
    if theme == "dark":
        bg = "#171614"
        bg_accent = "radial-gradient(circle at 76% 46%, rgba(248, 101, 75, 0.22), transparent 54%)"
        ink = "#F7F5F0"
        ink_sub = "rgba(247, 245, 240, 0.76)"
        eyebrow_bg = "rgba(248, 101, 75, 0.18)"
        eyebrow_ink = "#FF9A85"
        eyebrow_border = "rgba(248, 101, 75, 0.38)"
        pill_bg = "rgba(255, 255, 255, 0.08)"
        pill_border = "rgba(255, 255, 255, 0.20)"
        grid_color = "rgba(255, 255, 255, 0.035)"
        grain_opacity = "0.045"
        frame_shadow = "0 24px 52px rgba(0, 0, 0, 0.58), 0 6px 18px rgba(0, 0, 0, 0.38)"
        phone_shadow = "0 22px 46px rgba(0, 0, 0, 0.62), 0 6px 16px rgba(0, 0, 0, 0.42)"
    else:
        bg = "#F7F5F0"
        bg_accent = "radial-gradient(circle at 76% 46%, rgba(248, 101, 75, 0.13), transparent 56%)"
        ink = "#171614"
        ink_sub = "rgba(23, 22, 20, 0.72)"
        eyebrow_bg = "rgba(248, 101, 75, 0.12)"
        eyebrow_ink = "#C8432B"
        eyebrow_border = "rgba(248, 101, 75, 0.28)"
        pill_bg = "rgba(23, 22, 20, 0.06)"
        pill_border = "rgba(23, 22, 20, 0.15)"
        grid_color = "rgba(23, 22, 20, 0.04)"
        grain_opacity = "0.03"
        frame_shadow = "0 20px 44px rgba(23, 22, 20, 0.18), 0 6px 14px rgba(23, 22, 20, 0.10)"
        phone_shadow = "0 20px 40px rgba(23, 22, 20, 0.24), 0 6px 14px rgba(23, 22, 20, 0.14)"

    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<link rel="preconnect" href="https://fonts.googleapis.com" />
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap" />
<style>
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
html, body {{ width: 1800px; height: 450px; overflow: hidden; background: {bg}; font-family: 'Inter', -apple-system, sans-serif; color: {ink}; }}
.canvas {{
  position: relative; width: 1800px; height: 450px;
  background: {bg_accent}, {bg};
  overflow: hidden;
}}
.grid-lines {{
  position: absolute; inset: 0;
  background-image:
    linear-gradient(to right, {grid_color} 1px, transparent 1px),
    linear-gradient(to bottom, {grid_color} 1px, transparent 1px);
  background-size: 54px 54px;
  pointer-events: none;
}}
.grain {{
  position: absolute; inset: 0;
  background-image: url("{GRAIN_SVG}");
  opacity: {grain_opacity};
  pointer-events: none;
}}
.copy {{
  position: absolute; left: 96px; top: 50%; transform: translateY(-50%);
  width: 760px; z-index: 5;
}}
.brand-row {{
  display: flex; align-items: center; gap: 18px; margin-bottom: 18px;
}}
.app-icon {{
  width: 68px; height: 68px; border-radius: 17px;
  box-shadow: 0 12px 28px rgba(0,0,0,0.32), 0 0 0 1px rgba(255,255,255,0.14);
}}
.eyebrow {{
  display: inline-flex; align-items: center; gap: 8px;
  padding: 6px 14px; border-radius: 999px;
  background: {eyebrow_bg}; color: {eyebrow_ink}; border: 1px solid {eyebrow_border};
  font-size: 13px; font-weight: 600; letter-spacing: 0.10em;
}}
.dot {{ width: 6px; height: 6px; border-radius: 50%; background: #F8654B; }}
h1 {{
  font-size: 68px; font-weight: 600; line-height: 1.03; letter-spacing: -0.03em; margin-bottom: 14px;
}}
.subtitle {{
  font-size: 23px; font-weight: 400; line-height: 1.36; color: {ink_sub}; max-width: 700px; margin-bottom: 22px;
}}
.pills {{ display: flex; gap: 10px; }}
.pill {{
  padding: 7px 16px; border-radius: 999px;
  background: {pill_bg}; border: 1px solid {pill_border}; color: {ink};
  font-size: 13px; font-weight: 600; letter-spacing: 0.06em;
}}
.stage {{
  position: absolute; right: 56px; top: 0; width: 850px; height: 450px; z-index: 3;
}}
.phone {{
  position: absolute;
  left: 26px; top: 44px; width: 196px;
  transform: rotate(-4deg);
  background: linear-gradient(145deg, #2E2A26 0%, #181614 100%);
  border: 1.5px solid rgba(255,255,255,0.22);
  padding: 5px; border-radius: 24px;
  box-shadow: {phone_shadow};
  overflow: hidden;
  z-index: 4;
}}
.phone-screen {{ width: 100%; border-radius: 19px; overflow: hidden; background: #F7F5F0; }}
.phone-screen img {{ display: block; width: 100%; height: auto; }}
.bridge-svg {{
  position: absolute; left: 224px; top: 185px; width: 108px; height: 80px; z-index: 3;
}}
.trmnl-hero {{
  position: absolute;
  right: 20px;
  top: 50%;
  transform: translateY(-50%);
  width: 516px;
  border-radius: 8px;
  box-shadow: {frame_shadow};
  z-index: 4;
}}
.trmnl-hero img {{
  display: block; width: 100%; height: auto;
}}
</style>
</head>
<body>
  <div class="canvas">
    <div class="grid-lines"></div>
    <div class="grain"></div>
    <div class="copy">
      <div class="brand-row">
        <img class="app-icon" src="{icon_uri}" alt="TRMNL Companion icon" />
        <div class="eyebrow"><span class="dot"></span>API GATEWAY · OPEN SOURCE</div>
      </div>
      <h1>TRMNL Companion</h1>
      <p class="subtitle">Cloudflare Worker API, D1 storage &amp; 1-bit e-paper renderer for TRMNL wellness displays.</p>
      <div class="pills">
        <span class="pill">CLOUDFLARE WORKERS</span>
        <span class="pill">1-BIT E-PAPER</span>
        <span class="pill">APACHE 2.0</span>
      </div>
    </div>
    <div class="stage">
      <div class="phone"><div class="phone-screen"><img src="{phone_uri}" alt="TRMNL Companion Android app" /></div></div>
      <svg class="bridge-svg" viewBox="0 0 108 80" fill="none" xmlns="http://www.w3.org/2000/svg">
        <path d="M6 44 C 34 22, 66 22, 96 40" stroke="#F8654B" stroke-width="3" stroke-dasharray="6 6" stroke-linecap="round"/>
        <polygon points="102,42 90,34 92,47" fill="#F8654B"/>
        <circle cx="52" cy="27" r="10" fill="#F8654B" fill-opacity="0.18"/>
        <circle cx="52" cy="27" r="4.5" fill="#F8654B"/>
      </svg>
      <div class="trmnl-hero"><img src="{framed_combined_uri}" alt="TRMNL OG Daily Goals display" /></div>
    </div>
  </div>
</body>
</html>"""


def render_html_to_png(chrome: str, html_str: str, width: int, height: int, out_png: Path, tmp_dir: Path, scale: int = 2) -> None:
    html_file = tmp_dir / f"{out_png.stem}.html"
    raw_png = tmp_dir / f"{out_png.stem}_raw.png"
    html_file.write_text(html_str, encoding="utf-8")
    cmd = [
        chrome,
        "--headless=new",
        "--disable-gpu",
        "--hide-scrollbars",
        f"--force-device-scale-factor={scale}",
        f"--window-size={width},{height}",
        f"--screenshot={raw_png}",
        html_file.as_uri(),
    ]
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    im = Image.open(raw_png).convert("RGB")
    if im.size != (width, height):
        im = im.resize((width, height), Image.LANCZOS)
    out_png.parent.mkdir(parents=True, exist_ok=True)
    im.save(out_png, "PNG", optimize=True)
    print(f"  ✓ {out_png} ({im.size[0]}x{im.size[1]}, {im.mode})")


def readme_banner_html(theme: str, icon_uri: str, dash_light_uri: str, dash_dark_uri: str, hc_uri: str) -> str:
    if theme == "dark":
        bg = "#171614"
        bg_accent = "radial-gradient(circle at 82% 28%, rgba(248, 101, 75, 0.22), transparent 52%)"
        ink = "#F7F5F0"
        ink_sub = "rgba(247, 245, 240, 0.76)"
        eyebrow_bg = "rgba(248, 101, 75, 0.18)"
        eyebrow_ink = "#FF9A85"
        eyebrow_border = "rgba(248, 101, 75, 0.38)"
        pill_bg = "rgba(255, 255, 255, 0.08)"
        pill_border = "rgba(255, 255, 255, 0.20)"
        grid_color = "rgba(255, 255, 255, 0.035)"
        grain_opacity = "0.045"
        shadow = "0 26px 56px rgba(0, 0, 0, 0.60), 0 8px 20px rgba(0, 0, 0, 0.42)"
    else:
        bg = "#F7F5F0"
        bg_accent = "radial-gradient(circle at 82% 28%, rgba(248, 101, 75, 0.12), transparent 54%)"
        ink = "#171614"
        ink_sub = "rgba(23, 22, 20, 0.72)"
        eyebrow_bg = "rgba(248, 101, 75, 0.12)"
        eyebrow_ink = "#C8432B"
        eyebrow_border = "rgba(248, 101, 75, 0.28)"
        pill_bg = "rgba(23, 22, 20, 0.06)"
        pill_border = "rgba(23, 22, 20, 0.15)"
        grid_color = "rgba(23, 22, 20, 0.04)"
        grain_opacity = "0.03"
        shadow = "0 24px 48px rgba(23, 22, 20, 0.22), 0 8px 18px rgba(23, 22, 20, 0.12)"

    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<link rel="preconnect" href="https://fonts.googleapis.com" />
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap" />
<style>
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
html, body {{ width: 1800px; height: 450px; overflow: hidden; background: {bg}; font-family: 'Inter', -apple-system, sans-serif; color: {ink}; }}
.canvas {{
  position: relative; width: 1800px; height: 450px;
  background: {bg_accent}, {bg};
  overflow: hidden;
}}
.grid-lines {{
  position: absolute; inset: 0;
  background-image:
    linear-gradient(to right, {grid_color} 1px, transparent 1px),
    linear-gradient(to bottom, {grid_color} 1px, transparent 1px);
  background-size: 54px 54px;
  pointer-events: none;
}}
.grain {{
  position: absolute; inset: 0;
  background-image: url("{GRAIN_SVG}");
  opacity: {grain_opacity};
  pointer-events: none;
}}
.copy {{
  position: absolute; left: 96px; top: 50%; transform: translateY(-50%);
  width: 820px; z-index: 5;
}}
.brand-row {{
  display: flex; align-items: center; gap: 18px; margin-bottom: 18px;
}}
.app-icon {{
  width: 68px; height: 68px; border-radius: 17px;
  box-shadow: 0 12px 28px rgba(0,0,0,0.32), 0 0 0 1px rgba(255,255,255,0.14);
}}
.eyebrow {{
  display: inline-flex; align-items: center; gap: 8px;
  padding: 6px 14px; border-radius: 999px;
  background: {eyebrow_bg}; color: {eyebrow_ink}; border: 1px solid {eyebrow_border};
  font-size: 13px; font-weight: 600; letter-spacing: 0.10em;
}}
.dot {{ width: 6px; height: 6px; border-radius: 50%; background: #F8654B; }}
h1 {{
  font-size: 72px; font-weight: 600; line-height: 1.02; letter-spacing: -0.03em; margin-bottom: 14px;
}}
.subtitle {{
  font-size: 24px; font-weight: 400; line-height: 1.35; color: {ink_sub}; max-width: 760px; margin-bottom: 22px;
}}
.pills {{ display: flex; gap: 10px; }}
.pill {{
  padding: 7px 16px; border-radius: 999px;
  background: {pill_bg}; border: 1px solid {pill_border}; color: {ink};
  font-size: 13px; font-weight: 600; letter-spacing: 0.06em;
}}
.stage {{
  position: absolute; right: 72px; top: 0; width: 760px; height: 450px; z-index: 3;
}}
.phone {{
  position: absolute;
  background: linear-gradient(145deg, #2E2A26 0%, #181614 100%);
  border: 1.5px solid rgba(255,255,255,0.20);
  padding: 6px; border-radius: 26px;
  box-shadow: {shadow};
  overflow: hidden;
}}
.phone-screen {{ width: 100%; border-radius: 20px; overflow: hidden; background: #171614; }}
.phone-screen img {{ display: block; width: 100%; height: auto; }}
.phone-left {{ left: 30px; top: 82px; width: 228px; transform: rotate(-6deg); z-index: 2; }}
.phone-center {{ left: 256px; top: 38px; width: 246px; transform: rotate(0deg); z-index: 4; }}
.phone-right {{ left: 496px; top: 90px; width: 228px; transform: rotate(6deg); z-index: 2; }}
</style>
</head>
<body>
  <div class="canvas">
    <div class="grid-lines"></div>
    <div class="grain"></div>
    <div class="copy">
      <div class="brand-row">
        <img class="app-icon" src="{icon_uri}" alt="TRMNL Companion icon" />
        <div class="eyebrow"><span class="dot"></span>ANDROID · OPEN SOURCE</div>
      </div>
      <h1>TRMNL Companion</h1>
      <p class="subtitle">Privacy-first Health Connect &amp; Screen Time summaries for your TRMNL e-paper display.</p>
      <div class="pills">
        <span class="pill">HEALTH CONNECT</span>
        <span class="pill">SCREEN TIME</span>
        <span class="pill">OPT-IN &amp; PRIVATE</span>
      </div>
    </div>
    <div class="stage">
      <div class="phone phone-left"><div class="phone-screen"><img src="{hc_uri}" alt="" /></div></div>
      <div class="phone phone-center"><div class="phone-screen"><img src="{dash_light_uri}" alt="" /></div></div>
      <div class="phone phone-right"><div class="phone-screen"><img src="{dash_dark_uri}" alt="" /></div></div>
    </div>
  </div>
</body>
</html>"""


def open_graph_html(icon_uri: str, dash_light_uri: str, dash_dark_uri: str) -> str:
    # GitHub recommends leaving an 80px safe border inside 1280x640 (40pt @2x)
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<link rel="preconnect" href="https://fonts.googleapis.com" />
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&display=swap" />
<style>
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
html, body {{ width: 1280px; height: 640px; overflow: hidden; background: #171614; font-family: 'Inter', -apple-system, sans-serif; color: #F7F5F0; }}
.canvas {{
  position: relative; width: 1280px; height: 640px;
  background: radial-gradient(circle at 80% 30%, rgba(248, 101, 75, 0.24), transparent 54%), #171614;
  overflow: hidden;
}}
.grid-lines {{
  position: absolute; inset: 0;
  background-image:
    linear-gradient(to right, rgba(255,255,255,0.035) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(255,255,255,0.035) 1px, transparent 1px);
  background-size: 48px 48px;
  pointer-events: none;
}}
.grain {{
  position: absolute; inset: 0;
  background-image: url("{GRAIN_SVG}");
  opacity: 0.045;
  pointer-events: none;
}}
/* Safe inner frame: x=88..1192, y=80..560 (clears GitHub 40pt border on all sides) */
.copy {{
  position: absolute; left: 88px; top: 50%; transform: translateY(-50%);
  width: 560px; z-index: 5;
}}
.brand-row {{
  display: flex; align-items: center; gap: 16px; margin-bottom: 24px;
}}
.app-icon {{
  width: 78px; height: 78px; border-radius: 19px;
  box-shadow: 0 14px 36px rgba(0,0,0,0.48), 0 0 0 1.5px rgba(255,255,255,0.16);
}}
.eyebrow {{
  display: inline-flex; align-items: center; gap: 7px;
  padding: 6px 14px; border-radius: 999px;
  background: rgba(248, 101, 75, 0.18); color: #FF9A85; border: 1px solid rgba(248, 101, 75, 0.38);
  font-size: 13px; font-weight: 600; letter-spacing: 0.10em;
}}
.dot {{ width: 6px; height: 6px; border-radius: 50%; background: #F8654B; }}
h1 {{
  font-size: 68px; font-weight: 600; line-height: 1.03; letter-spacing: -0.03em; margin-bottom: 18px;
}}
.subtitle {{
  font-size: 24px; font-weight: 400; line-height: 1.38; color: rgba(247, 245, 240, 0.76); margin-bottom: 28px;
}}
.pills {{ display: flex; flex-wrap: nowrap; gap: 10px; }}
.pill {{
  padding: 8px 16px; border-radius: 999px;
  background: rgba(255,255,255,0.08); border: 1px solid rgba(255,255,255,0.20); color: #F7F5F0;
  font-size: 13px; font-weight: 600; letter-spacing: 0.06em;
  white-space: nowrap;
}}
.stage {{
  position: absolute; left: 688px; top: 80px; width: 504px; height: 480px; z-index: 3;
}}
.phone {{
  position: absolute;
  background: linear-gradient(145deg, #2E2A26 0%, #181614 100%);
  border: 1.5px solid rgba(255,255,255,0.20);
  padding: 6px; border-radius: 26px;
  box-shadow: 0 32px 70px rgba(0,0,0,0.62), 0 10px 24px rgba(0,0,0,0.44);
  overflow: hidden;
}}
.phone-screen {{ width: 100%; border-radius: 20px; overflow: hidden; background: #171614; }}
.phone-screen img {{ display: block; width: 100%; height: auto; }}
.phone-back {{ left: 26px; top: 44px; width: 208px; transform: rotate(-5deg); z-index: 2; }}
.phone-front {{ left: 240px; top: 14px; width: 222px; transform: rotate(3deg); z-index: 4; }}
</style>
</head>
<body>
  <div class="canvas">
    <div class="grid-lines"></div>
    <div class="grain"></div>
    <div class="copy">
      <div class="brand-row">
        <img class="app-icon" src="{icon_uri}" alt="TRMNL Companion icon" />
        <div class="eyebrow"><span class="dot"></span>TRMNL · ANDROID</div>
      </div>
      <h1>TRMNL<br/>Companion</h1>
      <p class="subtitle">Privacy-first Health Connect &amp; Screen Time sync for your e-paper display.</p>
      <div class="pills">
        <span class="pill">WELLNESS</span>
        <span class="pill">OPT-IN</span>
        <span class="pill">PRIVATE</span>
      </div>
    </div>
    <div class="stage">
      <div class="phone phone-back"><div class="phone-screen"><img src="{dash_light_uri}" alt="" /></div></div>
      <div class="phone phone-front"><div class="phone-screen"><img src="{dash_dark_uri}" alt="" /></div></div>
    </div>
  </div>
</body>
</html>"""


def main() -> None:
    chrome = find_chrome()
    with tempfile.TemporaryDirectory() as tmp:
        tmp_dir = Path(tmp)
        icon_uri = file_to_data_uri(APP_ICON)
        dash_light_uri = crop_phone_to_uri(SHOT_DASH_LIGHT, tmp_dir)
        dash_dark_uri = crop_phone_to_uri(SHOT_DASH_DARK, tmp_dir)
        hc_uri = crop_phone_to_uri(SHOT_HC_LIGHT, tmp_dir)

        render_html_to_png(
            chrome,
            readme_banner_html("dark", icon_uri, dash_light_uri, dash_dark_uri, hc_uri),
            1800,
            450,
            OUT_DIR / "readme-banner-dark.png",
            tmp_dir,
            scale=2,
        )
        render_html_to_png(
            chrome,
            readme_banner_html("light", icon_uri, dash_light_uri, dash_dark_uri, hc_uri),
            1800,
            450,
            OUT_DIR / "readme-banner-light.png",
            tmp_dir,
            scale=2,
        )
        render_html_to_png(
            chrome,
            open_graph_html(icon_uri, dash_light_uri, dash_dark_uri),
            1280,
            640,
            OUT_DIR / "github-open-graph.png",
            tmp_dir,
            scale=2,
        )

        # API Gateway 4:1 README banners (dark + light): Bridge Flow using the light phone
        # dashboard on both themes to harmonize with the white TRMNL OG e-paper display.
        framed_combined_uri = composite_trmnl_white_frame_to_uri(LAYOUT_COMBINED, tmp_dir)

        render_html_to_png(
            chrome,
            gateway_readme_banner_html("dark", icon_uri, dash_light_uri, framed_combined_uri),
            1800,
            450,
            OUT_DIR / "gateway-readme-banner-dark.png",
            tmp_dir,
            scale=2,
        )
        render_html_to_png(
            chrome,
            gateway_readme_banner_html("light", icon_uri, dash_light_uri, framed_combined_uri),
            1800,
            450,
            OUT_DIR / "gateway-readme-banner-light.png",
            tmp_dir,
            scale=2,
        )


if __name__ == "__main__":
    main()
