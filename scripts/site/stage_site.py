#!/usr/bin/env python3
"""Stage the interactive 3D TRMNL Companion GitHub Pages site into an output directory.

Copies site/ plus the v0.8.0 Light/Dark screenshots, TRMNL display layouts, app icon,
and bundled TRMNL Sans font without duplicating binary assets in git.
"""

from __future__ import annotations

import argparse
import functools
import http.server
import re
import shutil
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[2]
SITE_SRC = REPO_ROOT / "site"
LIGHT_SRC = REPO_ROOT / "project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light"
DARK_SRC = REPO_ROOT / "project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-dark"
DISPLAYS_SRC = REPO_ROOT / "project-resources/trmnl-displays"
OG_MODEL_SRC = REPO_ROOT / "project-resources/trmnl-frame/og_model"
ICON_SRC = REPO_ROOT / "project-resources/app-icon/play_store_512.png"
OG_IMAGE_SRC = REPO_ROOT / "project-resources/github-banner/pages-og-variants/og-3d-v1-obsidian-split.png"
FONT_SRC = REPO_ROOT / "core/ui/src/main/res/font/trmnl_sans_variable.ttf"


def stage(out_dir: Path) -> None:
    if out_dir.exists():
        shutil.rmtree(out_dir)
    shutil.copytree(SITE_SRC, out_dir)

    assets = out_dir / "assets"
    shutil.copytree(LIGHT_SRC, assets / "screens" / "light")
    shutil.copytree(DARK_SRC, assets / "screens" / "dark")
    shutil.copytree(DISPLAYS_SRC, assets / "displays")
    models_dst = assets / "models" / "trmnl-og"
    models_dst.mkdir(parents=True, exist_ok=True)
    for stl_name in ("ENCLOSURE_FRONT-2.4.stl", "ENCLOSURE_BACK-2.4.stl", "KICKSTAND-2.4.stl"):
        shutil.copy2(OG_MODEL_SRC / stl_name, models_dst / stl_name)
    (assets / "fonts").mkdir(parents=True, exist_ok=True)
    shutil.copy2(ICON_SRC, assets / "app-icon.png")
    if OG_IMAGE_SRC.exists():
        shutil.copy2(OG_IMAGE_SRC, assets / "og-image.png")
    shutil.copy2(FONT_SRC, assets / "fonts" / "trmnl_sans_variable.ttf")

    # Add .nojekyll so GitHub Pages serves everything as-is
    (out_dir / ".nojekyll").write_text("", encoding="utf-8")

    # Verify every asset referenced in screens.js exists in the staged output
    screens_js = (SITE_SRC / "js" / "screens.js").read_text(encoding="utf-8")
    screen_files = re.findall(r'file:\s*"([^"]+\.png)"', screens_js)
    missing: list[str] = []
    referenced_screens: set[str] = set()
    for fname in screen_files:
        if "og_png" in fname:
            if not (assets / "displays" / fname).exists():
                missing.append(f"displays/{fname}")
        else:
            referenced_screens.add(fname)
            for theme in ("light", "dark"):
                if not (assets / "screens" / theme / fname).exists():
                    missing.append(f"screens/{theme}/{fname}")

    if missing:
        print(f"ERROR: Missing staged assets: {missing}", file=sys.stderr)
        sys.exit(1)

    # Verify strict 1-to-1 filename parity between Light and Dark screenshot folders
    light_files = {p.name for p in (assets / "screens" / "light").glob("*.png")}
    dark_files = {p.name for p in (assets / "screens" / "dark").glob("*.png")}
    if light_files != dark_files:
        only_light = sorted(light_files - dark_files)
        only_dark = sorted(dark_files - light_files)
        print(
            f"ERROR: Light/Dark screenshot mismatch! only_light={only_light}, only_dark={only_dark}",
            file=sys.stderr,
        )
        sys.exit(1)

    unwired = sorted(light_files - referenced_screens)
    if unwired:
        print(f"WARNING: Captured screenshots not yet wired in site/js/screens.js: {unwired}")

    print(
        f"Staged site to {out_dir} "
        f"({len(light_files)} light + {len(dark_files)} dark screens, "
        f"{len(list((assets / 'displays').glob('*.png')))} TRMNL displays)."
    )


def serve(out_dir: Path, port: int) -> None:
    handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(out_dir))
    with http.server.ThreadingHTTPServer(("127.0.0.1", port), handler) as httpd:
        print(f"Serving 3D site at http://127.0.0.1:{port}/ (Ctrl+C to stop)")
        try:
            httpd.serve_forever()
        except KeyboardInterrupt:
            pass


def main() -> None:
    parser = argparse.ArgumentParser(description="Stage TRMNL Companion 3D GitHub Pages site")
    parser.add_argument("--out", default="_site", help="Output directory (relative to repo root or absolute)")
    parser.add_argument("--serve", action="store_true", help="Serve the staged site locally after staging")
    parser.add_argument("--port", type=int, default=8080, help="Local HTTP server port")
    args = parser.parse_args()

    out_path = Path(args.out)
    if not out_path.is_absolute():
        out_path = REPO_ROOT / out_path

    stage(out_path)
    if args.serve:
        serve(out_path, args.port)


if __name__ == "__main__":
    main()
