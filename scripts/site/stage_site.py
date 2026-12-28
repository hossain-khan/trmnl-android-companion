#!/usr/bin/env python3
"""Stage the interactive 3D TRMNL Companion GitHub Pages site into an output directory.

Copies site/ plus the v0.8.0 Light/Dark screenshots, TRMNL display layouts, app icon,
and bundled TRMNL Sans font without duplicating binary assets in git.
"""

from __future__ import annotations

import argparse
import collections
import functools
import http.server
import json
import re
import shutil
import subprocess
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


def validate_screen_graph(screens_js_path: Path) -> None:
    """Validate screens.js navigation graph, hotspot targets, UV bounds, and reachability."""
    node = shutil.which("node")
    if not node:
        print("WARNING: 'node' not found on PATH; skipping screens.js graph validation.")
        return

    eval_script = (
        f"import * as m from {json.dumps(screens_js_path.resolve().as_uri())};"
        "console.log(JSON.stringify({"
        "chapters: m.CHAPTERS,"
        "displays: m.DISPLAY_LAYOUTS,"
        "cameras: Object.keys(m.CAMERA_PRESETS),"
        "screens: m.SCREENS"
        "}));"
    )
    proc = subprocess.run(
        [node, "--input-type=module", "-e", eval_script],
        capture_output=True,
        text=True,
        check=False,
    )
    if proc.returncode != 0:
        print(f"ERROR: Failed to evaluate {screens_js_path}:\n{proc.stderr}", file=sys.stderr)
        sys.exit(1)

    data = json.loads(proc.stdout)
    chapters = data["chapters"]
    valid_chapters = {c["id"] for c in chapters}
    valid_displays = {d["id"] for d in data["displays"]}
    valid_cameras = set(data["cameras"])
    screens = data["screens"]

    errors: list[str] = []
    warnings: list[str] = []

    screen_ids: list[str] = []
    seen_ids: set[str] = set()
    for s in screens:
        sid = s.get("id")
        if not sid:
            errors.append(f"Screen missing id: {s}")
            continue
        if sid in seen_ids:
            errors.append(f"Duplicate screen id: {sid!r}")
        seen_ids.add(sid)
        screen_ids.append(sid)

    for c in chapters:
        if c["startScreen"] not in seen_ids:
            errors.append(f"Chapter {c['id']!r} startScreen {c['startScreen']!r} does not exist")

    adjacency: dict[str, list[str]] = {sid: [] for sid in seen_ids}
    total_hotspots = 0
    for s in screens:
        sid = s["id"]
        if s.get("chapter") not in valid_chapters:
            errors.append(f"Screen {sid!r}: unknown chapter {s.get('chapter')!r}")
        if s.get("camera") not in valid_cameras:
            errors.append(f"Screen {sid!r}: unknown camera {s.get('camera')!r}")
        if s.get("display") not in valid_displays:
            errors.append(f"Screen {sid!r}: unknown display {s.get('display')!r}")

        hotspots = s.get("hotspots") or []
        if not hotspots:
            errors.append(f"Screen {sid!r} ({s.get('file')}): dead end (0 hotspots)")

        boxes: list[tuple[str, float, float, float, float]] = []
        for idx, hs in enumerate(hotspots):
            total_hotspots += 1
            label = hs.get("label", f"#{idx}")
            target = hs.get("target")
            if target not in seen_ids:
                errors.append(f"Screen {sid!r} hotspot {label!r}: unknown target {target!r}")
            else:
                adjacency[sid].append(target)

            uv = hs.get("uv")
            if not isinstance(uv, list) or len(uv) != 4 or not all(isinstance(v, (int, float)) for v in uv):
                errors.append(f"Screen {sid!r} hotspot {label!r}: invalid uv {uv!r}")
                continue
            x, y, w, h = (float(v) for v in uv)
            if w <= 0 or h <= 0 or x < 0 or y < 0 or x + w > 1.0 + 1e-6 or y + h > 1.0 + 1e-6:
                errors.append(f"Screen {sid!r} hotspot {label!r}: uv {[x, y, w, h]} out of [0, 1] bounds")

            uv_dark = hs.get("uvDark")
            if uv_dark is not None:
                if not isinstance(uv_dark, list) or len(uv_dark) != 4 or not all(isinstance(v, (int, float)) for v in uv_dark):
                    errors.append(f"Screen {sid!r} hotspot {label!r}: invalid uvDark {uv_dark!r}")
                else:
                    dx, dy, dw, dh = (float(v) for v in uv_dark)
                    if dw <= 0 or dh <= 0 or dx < 0 or dy < 0 or dx + dw > 1.0 + 1e-6 or dy + dh > 1.0 + 1e-6:
                        errors.append(f"Screen {sid!r} hotspot {label!r}: uvDark {[dx, dy, dw, dh]} out of [0, 1] bounds")

            for prev_label, px, py, pw, ph in boxes:
                ix = max(0.0, min(x + w, px + pw) - max(x, px))
                iy = max(0.0, min(y + h, py + ph) - max(y, py))
                inter = ix * iy
                min_area = min(w * h, pw * ph)
                if min_area > 0 and (inter / min_area) > 0.2:
                    warnings.append(
                        f"Screen {sid!r}: overlapping hotspots {prev_label!r} and {label!r} "
                        f"({inter / min_area:.0%} overlap)"
                    )
            boxes.append((label, x, y, w, h))

    # BFS reachability from first screen and all chapter startScreens
    roots = [screen_ids[0]] + [c["startScreen"] for c in chapters if c["startScreen"] in seen_ids]
    visited: set[str] = set()
    queue: collections.deque[str] = collections.deque(roots)
    while queue:
        cur = queue.popleft()
        if cur in visited:
            continue
        visited.add(cur)
        for nxt in adjacency.get(cur, ()):
            if nxt not in visited:
                queue.append(nxt)

    unreachable = [sid for sid in screen_ids if sid not in visited]
    if unreachable:
        errors.append(f"Unreachable screens in navigation graph: {unreachable}")

    for w in warnings:
        print(f"WARNING: {w}")

    if errors:
        for e in errors:
            print(f"ERROR: {e}", file=sys.stderr)
        sys.exit(1)

    print(
        f"Validated screens.js graph "
        f"({len(screens)} screens, {len(chapters)} chapters, {total_hotspots} hotspots, 0 errors)."
    )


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

    validate_screen_graph(SITE_SRC / "js" / "screens.js")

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
