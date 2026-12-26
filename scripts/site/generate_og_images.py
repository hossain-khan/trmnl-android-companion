#!/usr/bin/env python3
"""Generate 3 Open Graph (1200x630) variations for the TRMNL Companion 3D GitHub Pages site.

Captures real Three.js WebGL renders from the staged 3D showcase (Silver Pixel 11 Pro +
real CAD TRMNL OG e-paper display on the 3D drafting grid), then composites editorial
Open Graph typography using headless Chrome + Pillow (zero npm dependencies).
"""

from __future__ import annotations

import base64
import functools
import http.server
import os
import shutil
import subprocess
import sys
import tempfile
import threading
import time
from pathlib import Path
from PIL import Image, ImageDraw

REPO_ROOT = Path(__file__).resolve().parents[2]
STAGE_SCRIPT = REPO_ROOT / "scripts" / "site" / "stage_site.py"
OUT_DIR = REPO_ROOT / "project-resources" / "github-banner" / "pages-og-variants"
APP_ICON = REPO_ROOT / "project-resources" / "app-icon" / "play_store_512.png"
FONT_TTF = REPO_ROOT / "core" / "ui" / "src" / "main" / "res" / "font" / "trmnl_sans_variable.ttf"

OG_W, OG_H = 1200, 630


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


def to_data_uri(path: Path, mime: str = "image/png") -> str:
    return f"data:{mime};base64,{base64.b64encode(path.read_bytes()).decode('ascii')}"


def capture_url(chrome: str, url: str, out_png: Path, width: int, height: int, budget_ms: int = 5000) -> None:
    cmd = [
        chrome,
        "--headless=new",
        "--disable-gpu-sandbox",
        "--use-gl=angle",
        "--use-angle=swiftshader",
        "--enable-webgl",
        "--hide-scrollbars",
        f"--window-size={width},{height}",
        f"--virtual-time-budget={budget_ms}",
        f"--screenshot={out_png}",
        url,
    ]
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    # Normalize to exact RGB 24-bit PNG
    im = Image.open(out_png).convert("RGB")
    if im.size != (width, height):
        im = im.resize((width, height), Image.LANCZOS)
    im.save(out_png, "PNG")


def render_html_to_png(chrome: str, html: str, tmp_dir: Path, name: str, out_png: Path) -> None:
    html_path = tmp_dir / f"{name}.html"
    html_path.write_text(html, encoding="utf-8")
    capture_url(chrome, html_path.as_uri(), out_png, OG_W, OG_H, budget_ms=2000)


def common_css(font_uri: str) -> str:
    return f"""
      @font-face {{
        font-family: "TRMNL Sans";
        src: url("{font_uri}") format("truetype");
        font-weight: 100 900;
        font-style: normal;
      }}
      * {{ box-sizing: border-box; margin: 0; padding: 0; }}
      html, body {{
        width: {OG_W}px;
        height: {OG_H}px;
        overflow: hidden;
        font-family: "TRMNL Sans", -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
        -webkit-font-smoothing: antialiased;
      }}
    """


def html_v1_obsidian_split(render_uri: str, icon_uri: str, font_uri: str) -> str:
    return f"""<!DOCTYPE html>
<html><head><meta charset="utf-8"><style>
  {common_css(font_uri)}
  body {{
    position: relative;
    background: #161615;
    color: #EFEBE4;
  }}
  .bg {{
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    object-fit: cover;
  }}
  .scrim {{
    position: absolute;
    inset: 0;
    background: linear-gradient(
      95deg,
      rgba(22, 22, 21, 0.94) 0%,
      rgba(22, 22, 21, 0.84) 28%,
      rgba(22, 22, 21, 0.08) 44%,
      rgba(22, 22, 21, 0.0) 56%
    );
  }}
  .content {{
    position: relative;
    z-index: 2;
    width: 460px;
    height: 100%;
    padding: 54px 0 50px 54px;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
  }}
  .eyebrow-row {{
    display: flex;
    align-items: center;
    gap: 14px;
  }}
  .icon {{
    width: 52px;
    height: 52px;
    border-radius: 14px;
    box-shadow: 0 10px 26px rgba(0, 0, 0, 0.45);
  }}
  .eyebrow {{
    display: inline-flex;
    align-items: center;
    gap: 8px;
    padding: 7px 14px;
    border-radius: 999px;
    background: rgba(248, 101, 75, 0.18);
    border: 1px solid rgba(248, 101, 75, 0.42);
    color: #FF9A85;
    font-size: 13px;
    font-weight: 600;
    letter-spacing: 0.08em;
    text-transform: uppercase;
  }}
  .dot {{
    width: 7px;
    height: 7px;
    border-radius: 999px;
    background: #F8654B;
  }}
  .headline {{
    font-size: 56px;
    font-weight: 600;
    line-height: 1.04;
    letter-spacing: -0.03em;
    color: #F7F5F0;
    margin-bottom: 18px;
  }}
  .headline span {{
    color: #F8654B;
  }}
  .sub {{
    font-size: 18.5px;
    line-height: 1.44;
    color: rgba(239, 235, 228, 0.78);
    max-width: 390px;
  }}
  .pills {{
    display: flex;
    gap: 10px;
    flex-wrap: wrap;
  }}
  .pill {{
    padding: 8px 14px;
    border-radius: 999px;
    background: rgba(239, 235, 228, 0.08);
    border: 1px solid rgba(239, 235, 228, 0.18);
    color: #EFEBE4;
    font-size: 13px;
    font-weight: 500;
    letter-spacing: 0.04em;
  }}
  .badge-3d {{
    position: absolute;
    top: 30px;
    right: 34px;
    z-index: 3;
    display: inline-flex;
    align-items: center;
    gap: 8px;
    padding: 8px 15px;
    border-radius: 999px;
    background: rgba(30, 29, 28, 0.82);
    border: 1px solid rgba(239, 235, 228, 0.22);
    color: #EFEBE4;
    font-size: 13px;
    font-weight: 600;
    letter-spacing: 0.04em;
  }}
</style></head><body>
  <img class="bg" src="{render_uri}" />
  <div class="scrim"></div>
  <div class="badge-3d"><span class="dot"></span> 360&deg; INTERACTIVE 3D</div>
  <div class="content">
    <div class="eyebrow-row">
      <img class="icon" src="{icon_uri}" />
      <div class="eyebrow"><span class="dot"></span> 3D PLAYGROUND</div>
    </div>
    <div>
      <h1 class="headline">TRMNL<br/>Companion <span>Demo</span></h1>
      <p class="sub">Tap through 31 real Android screens, inspect compact JSON payloads, and watch live e-paper syncs.</p>
    </div>
    <div class="pills">
      <div class="pill">THREE.JS STUDIO</div>
      <div class="pill">LIGHT &amp; DARK</div>
      <div class="pill">LIVE E-PAPER SYNC</div>
    </div>
  </div>
</body></html>"""


def html_v2_warm_paper_studio(render_uri: str, icon_uri: str, font_uri: str) -> str:
    return f"""<!DOCTYPE html>
<html><head><meta charset="utf-8"><style>
  {common_css(font_uri)}
  body {{
    position: relative;
    background: #E5DFD4;
    color: #22201E;
  }}
  .bg {{
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    object-fit: cover;
  }}
  .scrim {{
    position: absolute;
    inset: 0;
    background: linear-gradient(
      95deg,
      rgba(229, 223, 212, 0.94) 0%,
      rgba(229, 223, 212, 0.84) 28%,
      rgba(229, 223, 212, 0.08) 44%,
      rgba(229, 223, 212, 0.0) 56%
    );
  }}
  .content {{
    position: relative;
    z-index: 2;
    width: 460px;
    height: 100%;
    padding: 54px 0 50px 54px;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
  }}
  .eyebrow-row {{
    display: flex;
    align-items: center;
    gap: 14px;
  }}
  .icon {{
    width: 52px;
    height: 52px;
    border-radius: 14px;
    box-shadow: 0 10px 24px rgba(34, 32, 30, 0.16);
  }}
  .eyebrow {{
    display: inline-flex;
    align-items: center;
    gap: 8px;
    padding: 7px 14px;
    border-radius: 999px;
    background: rgba(224, 91, 68, 0.14);
    border: 1px solid rgba(224, 91, 68, 0.34);
    color: #B23A26;
    font-size: 13px;
    font-weight: 600;
    letter-spacing: 0.08em;
    text-transform: uppercase;
  }}
  .dot {{
    width: 7px;
    height: 7px;
    border-radius: 999px;
    background: #E05B44;
  }}
  .headline {{
    font-size: 56px;
    font-weight: 600;
    line-height: 1.04;
    letter-spacing: -0.03em;
    color: #22201E;
    margin-bottom: 18px;
  }}
  .headline span {{
    color: #E05B44;
  }}
  .sub {{
    font-size: 18.5px;
    line-height: 1.44;
    color: rgba(34, 32, 30, 0.76);
    max-width: 390px;
  }}
  .pills {{
    display: flex;
    gap: 10px;
    flex-wrap: wrap;
  }}
  .pill {{
    padding: 8px 14px;
    border-radius: 999px;
    background: rgba(246, 244, 240, 0.85);
    border: 1px solid rgba(72, 68, 62, 0.22);
    color: #22201E;
    font-size: 13px;
    font-weight: 500;
    letter-spacing: 0.04em;
  }}
  .badge-3d {{
    position: absolute;
    top: 30px;
    right: 34px;
    z-index: 3;
    display: inline-flex;
    align-items: center;
    gap: 8px;
    padding: 8px 15px;
    border-radius: 999px;
    background: rgba(246, 244, 240, 0.88);
    border: 1px solid rgba(72, 68, 62, 0.22);
    color: #22201E;
    font-size: 13px;
    font-weight: 600;
    letter-spacing: 0.04em;
  }}
</style></head><body>
  <img class="bg" src="{render_uri}" />
  <div class="scrim"></div>
  <div class="badge-3d"><span class="dot"></span> 360&deg; INTERACTIVE 3D</div>
  <div class="content">
    <div class="eyebrow-row">
      <img class="icon" src="{icon_uri}" />
      <div class="eyebrow"><span class="dot"></span> 3D PLAYGROUND</div>
    </div>
    <div>
      <h1 class="headline">TRMNL<br/>Companion <span>Demo</span></h1>
      <p class="sub">Interactive studio walkthrough of the Android companion app and TRMNL e-paper display.</p>
    </div>
    <div class="pills">
      <div class="pill">31 SCREENS</div>
      <div class="pill">PRIVACY X-RAY</div>
      <div class="pill">LIVE E-PAPER SYNC</div>
    </div>
  </div>
</body></html>"""


def html_v3_cinema_card(render_uri: str, icon_uri: str, font_uri: str) -> str:
    return f"""<!DOCTYPE html>
<html><head><meta charset="utf-8"><style>
  {common_css(font_uri)}
  body {{
    position: relative;
    background: #161615;
    color: #EFEBE4;
  }}
  .bg {{
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    object-fit: cover;
  }}
  .scrim {{
    position: absolute;
    inset: 0;
    background: linear-gradient(
      180deg,
      rgba(22, 22, 21, 0.14) 0%,
      rgba(22, 22, 21, 0.0) 42%,
      rgba(22, 22, 21, 0.86) 100%
    );
  }}
  .top-pill {{
    position: absolute;
    top: 28px;
    left: 34px;
    z-index: 3;
    display: inline-flex;
    align-items: center;
    gap: 10px;
    padding: 8px 16px 8px 10px;
    border-radius: 999px;
    background: rgba(24, 23, 22, 0.82);
    border: 1px solid rgba(239, 235, 228, 0.2);
    font-size: 14px;
    font-weight: 600;
    color: #F7F5F0;
  }}
  .top-pill img {{
    width: 28px;
    height: 28px;
    border-radius: 8px;
  }}
  .top-right {{
    position: absolute;
    top: 28px;
    right: 34px;
    z-index: 3;
    display: inline-flex;
    align-items: center;
    gap: 8px;
    padding: 9px 16px;
    border-radius: 999px;
    background: #F8654B;
    color: #FFFFFF;
    font-size: 13.5px;
    font-weight: 600;
    letter-spacing: 0.03em;
    box-shadow: 0 10px 26px rgba(248, 101, 75, 0.35);
  }}
  .bottom-bar {{
    position: absolute;
    left: 34px;
    right: 34px;
    bottom: 28px;
    z-index: 3;
    display: flex;
    align-items: flex-end;
    justify-content: space-between;
    gap: 24px;
  }}
  .title-block h1 {{
    font-size: 40px;
    font-weight: 600;
    letter-spacing: -0.025em;
    line-height: 1.08;
    color: #F7F5F0;
    margin-bottom: 6px;
  }}
  .title-block p {{
    font-size: 17px;
    color: rgba(239, 235, 228, 0.8);
  }}
  .meta-pills {{
    display: flex;
    gap: 8px;
    flex-shrink: 0;
  }}
  .meta-pill {{
    padding: 8px 14px;
    border-radius: 999px;
    background: rgba(30, 29, 28, 0.84);
    border: 1px solid rgba(239, 235, 228, 0.22);
    color: #EFEBE4;
    font-size: 13px;
    font-weight: 500;
  }}
</style></head><body>
  <img class="bg" src="{render_uri}" />
  <div class="scrim"></div>
  <div class="top-pill">
    <img src="{icon_uri}" />
    <span>TRMNL Companion</span>
  </div>
  <div class="top-right">Launch 3D Playground &rarr;</div>
  <div class="bottom-bar">
    <div class="title-block">
      <h1>Interactive User-Flow Demo</h1>
      <p>Orbit both devices, click live Android hotspots, and trigger real 1-bit e-paper refreshes.</p>
    </div>
    <div class="meta-pills">
      <div class="meta-pill">31 Screens</div>
      <div class="meta-pill">Light &amp; Dark</div>
      <div class="meta-pill">Three.js</div>
    </div>
  </div>
</body></html>"""


def build_contact_sheet(images: list[tuple[str, Path]], out_png: Path) -> None:
    thumb_w, thumb_h = 600, 315
    pad = 28
    label_h = 34
    cols = 2
    rows = 2
    sheet = Image.new("RGB", (cols * thumb_w + (cols + 1) * pad, rows * (thumb_h + label_h) + (rows + 1) * pad), (24, 23, 22))
    draw = ImageDraw.Draw(sheet)
    for idx, (label, path) in enumerate(images):
        r, c = divmod(idx, cols)
        x = pad + c * (thumb_w + pad)
        y = pad + r * (thumb_h + label_h + pad)
        im = Image.open(path).convert("RGB").resize((thumb_w, thumb_h), Image.LANCZOS)
        sheet.paste(im, (x, y))
        draw.text((x, y + thumb_h + 8), label, fill=(239, 235, 228))
    sheet.save(out_png, "PNG")


def main() -> None:
    chrome = find_chrome()
    OUT_DIR.mkdir(parents=True, exist_ok=True)

    # Ensure _site is freshly staged
    subprocess.run([sys.executable, str(STAGE_SCRIPT), "--out", "_site"], check=True)
    site_dir = REPO_ROOT / "_site"

    # Start temporary local HTTP server for WebGL capture
    handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(site_dir))
    httpd = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
    port = httpd.server_address[1]
    thread = threading.Thread(target=httpd.serve_forever, daemon=True)
    thread.start()
    time.sleep(0.3)

    try:
        with tempfile.TemporaryDirectory() as td:
            tmp = Path(td)
            raw_dark = tmp / "raw_dark.png"
            raw_light = tmp / "raw_light.png"
            raw_cinema = tmp / "raw_cinema.png"

            base = f"http://127.0.0.1:{port}"
            capture_url(chrome, f"{base}/?og=split-dark&screen=24", raw_dark, OG_W, OG_H, 5500)
            capture_url(chrome, f"{base}/?og=split-light&screen=24", raw_light, OG_W, OG_H, 5500)
            capture_url(chrome, f"{base}/?og=cinema&screen=24", raw_cinema, OG_W, OG_H, 5500)

            icon_uri = to_data_uri(APP_ICON, "image/png")
            font_uri = to_data_uri(FONT_TTF, "font/ttf")

            v1 = OUT_DIR / "og-3d-v1-obsidian-split.png"
            v2 = OUT_DIR / "og-3d-v2-warm-paper-studio.png"
            v3 = OUT_DIR / "og-3d-v3-cinema-stage.png"

            render_html_to_png(chrome, html_v1_obsidian_split(to_data_uri(raw_dark), icon_uri, font_uri), tmp, "v1", v1)
            render_html_to_png(chrome, html_v2_warm_paper_studio(to_data_uri(raw_light), icon_uri, font_uri), tmp, "v2", v2)
            render_html_to_png(chrome, html_v3_cinema_card(to_data_uri(raw_cinema), icon_uri, font_uri), tmp, "v3", v3)

            sheet = OUT_DIR / "og-variants-preview.png"
            build_contact_sheet(
                [
                    ("V1 - Obsidian Dark Split (1200x630)", v1),
                    ("V2 - Warm Paper Drafting Studio (1200x630)", v2),
                    ("V3 - Full-Bleed Cinema 3D Stage (1200x630)", v3),
                ],
                sheet,
            )
            for p in (v1, v2, v3, sheet):
                im = Image.open(p)
                print(f"✓ {p.relative_to(REPO_ROOT)} ({im.size[0]}x{im.size[1]}, {im.mode})")
    finally:
        httpd.shutdown()


if __name__ == "__main__":
    main()
