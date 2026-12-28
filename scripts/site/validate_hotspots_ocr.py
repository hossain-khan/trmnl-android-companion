#!/usr/bin/env python3
"""OCR-based visual validator for 3D showcase hotspots in site/js/screens.js.

Uses RapidOCR (PaddleOCR ONNX) + Pillow to read the actual rendered text inside each
cropped 3D phone screenshot and verify that every text-bearing hotspot UV rectangle
lands on the expected button, chip, or card. When a hotspot misses, prints the OCR
text actually found inside the box and suggests the UV coordinates where the expected
text was detected on screen.

Usage:
    python3 scripts/site/validate_hotspots_ocr.py
    python3 scripts/site/validate_hotspots_ocr.py --theme both --debug-dir /tmp/hotspot-debug
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageDraw
from rapidocr_onnxruntime import RapidOCR

REPO_ROOT = Path(__file__).resolve().parents[2]
SCREENS_JS = REPO_ROOT / "site/js/screens.js"
LIGHT_SRC = REPO_ROOT / "project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-light"
DARK_SRC = REPO_ROOT / "project-resources/screenshots/pixel-11-pro-2026.12.26-v0.8.0-dark"

# Words in hotspot labels that describe navigation intent rather than literal on-screen UI text.
STOP_WORDS = {
    "a",
    "all",
    "an",
    "and",
    "back",
    "cadence",
    "card",
    "device",
    "disclosure",
    "display",
    "filter",
    "first",
    "for",
    "form",
    "go",
    "in",
    "info",
    "inspect",
    "into",
    "live",
    "my",
    "of",
    "onboarding",
    "open",
    "or",
    "paired",
    "pairing",
    "ready",
    "restore",
    "sample",
    "set",
    "settings",
    "sheet",
    "sync",
    "the",
    "to",
    "trmnl",
    "unpaired",
    "view",
    "3d",
}

# Top-bar icon-only controls that have no text inside their UV box.
ICON_ONLY_LABELS = {
    "back",
    "sync settings",
    "privacy & disclosures",
    "about trmnl companion",
}


def load_screens_data() -> dict:
    node = shutil.which("node")
    if not node:
        print("ERROR: 'node' is required to evaluate site/js/screens.js", file=sys.stderr)
        sys.exit(1)

    eval_script = (
        f"import * as m from {json.dumps(SCREENS_JS.resolve().as_uri())};"
        "console.log(JSON.stringify({crop: m.SCREEN_CROP, screens: m.SCREENS}));"
    )
    proc = subprocess.run(
        [node, "--input-type=module", "-e", eval_script],
        capture_output=True,
        text=True,
        check=True,
    )
    return json.loads(proc.stdout)


def tokenize(text: str) -> set[str]:
    # Split camelCase OCR merges (e.g. 'AllowBackground' -> 'allow', 'background')
    # without matching inflected prefixes like 'grant' inside 'granting'.
    parts = re.findall(r"[A-Z]+(?=[A-Z][a-z]|\b)|[A-Z]?[a-z]+|\d+[a-z]*", text)
    return {p.lower() for p in parts}


def is_top_bar_icon(label: str, uv: list[float]) -> bool:
    x, y, w, h = uv
    low = label.lower().strip()
    if y <= 0.03 and h <= 0.09:
        if low.startswith("back"):
            return True
        if low.startswith("sync settings") and x >= 0.7:
            return True
        if low in ICON_ONLY_LABELS and (x <= 0.1 or x >= 0.7):
            return True
    return False


def expected_keywords(hotspot: dict) -> set[str]:
    if "expectText" in hotspot and hotspot["expectText"]:
        return tokenize(hotspot["expectText"])

    label = hotspot.get("label", "")
    # Take the part before "->" if present (e.g. "Allow Background Read -> Ready" -> "Allow Background Read")
    primary = label.split("->")[0].strip()
    tokens = tokenize(primary) - STOP_WORDS
    if not tokens:
        tokens = tokenize(primary)
    return tokens


def box_overlap_ratio(a: tuple[float, float, float, float], b: tuple[float, float, float, float]) -> float:
    ax1, ay1, ax2, ay2 = a
    bx1, by1, bx2, by2 = b
    ix = max(0.0, min(ax2, bx2) - max(ax1, bx1))
    iy = max(0.0, min(ay2, by2) - max(ay1, by1))
    inter = ix * iy
    area_a = max((ax2 - ax1) * (ay2 - ay1), 1e-9)
    return inter / area_a


def ocr_screen(ocr: RapidOCR, img_path: Path, crop_top: float, crop_bottom: float) -> tuple[Image.Image, list[dict]]:
    im = Image.open(img_path).convert("RGB")
    w, h = im.size
    y0 = int(round(h * crop_top))
    y1 = int(round(h * (1.0 - crop_bottom)))
    cropped = im.crop((0, y0, w, y1))
    cw, ch = cropped.size

    results, _ = ocr(cropped)
    detections: list[dict] = []
    if results:
        for quad, text, score in results:
            xs = [pt[0] / cw for pt in quad]
            ys = [pt[1] / ch for pt in quad]
            detections.append(
                {
                    "text": text,
                    "score": float(score),
                    "bbox": (min(xs), min(ys), max(xs), max(ys)),
                }
            )
    return cropped, detections


def validate_theme(
    ocr: RapidOCR,
    data: dict,
    theme: str,
    src_dir: Path,
    debug_dir: Path | None,
) -> tuple[int, int, list[str]]:
    crop_top = float(data["crop"]["top"])
    crop_bottom = float(data["crop"]["bottom"])
    passed = 0
    failed = 0
    failures: list[str] = []

    if debug_dir:
        (debug_dir / theme).mkdir(parents=True, exist_ok=True)

    for screen in data["screens"]:
        sid = screen["id"]
        fname = screen["file"]
        img_path = src_dir / fname
        cropped, detections = ocr_screen(ocr, img_path, crop_top, crop_bottom)
        cw, ch = cropped.size
        draw = ImageDraw.Draw(cropped) if debug_dir else None

        for hs in screen.get("hotspots", []):
            label = hs["label"]
            raw_uv = hs["uvDark"] if (theme == "dark" and hs.get("uvDark")) else hs["uv"]
            uv = [float(v) for v in raw_uv]
            x, y, w, h = uv
            hs_box = (x, y, x + w, y + h)

            if is_top_bar_icon(label, uv):
                passed += 1
                if draw:
                    draw.rectangle([x * cw, y * ch, (x + w) * cw, (y + h) * ch], outline=(40, 160, 80), width=4)
                continue

            # Collect all OCR detections whose bbox overlaps >= 30% with the hotspot rectangle
            inside_texts = [
                d["text"]
                for d in detections
                if box_overlap_ratio(d["bbox"], hs_box) >= 0.30
            ]
            inside_joined = " ".join(inside_texts)
            inside_low = inside_joined.lower()
            inside_tokens = tokenize(inside_joined)
            want_tokens = expected_keywords(hs)

            # Strict whole-word match (substring fallback only for 2-3 char tokens like '30m'/'1h'
            # or explicit expectText overrides for clipped chips like 'Scre').
            allow_substring = bool(hs.get("expectText"))
            matched = bool(want_tokens) and all(
                (tok in inside_tokens) or ((allow_substring or len(tok) <= 3) and tok in inside_low)
                for tok in want_tokens
            )

            if matched:
                passed += 1
                color = (40, 180, 90)
            else:
                failed += 1
                color = (220, 40, 40)
                # Search whole screen for where the expected tokens actually live
                candidates = []
                for d in detections:
                    dtoks = tokenize(d["text"])
                    if (want_tokens & dtoks) or any(tok in d["text"].lower() for tok in want_tokens if len(tok) >= 2):
                        bx1, by1, bx2, by2 = d["bbox"]
                        candidates.append(
                            f"'{d['text']}' @ uv=[{bx1:.3f}, {by1:.3f}, {bx2 - bx1:.3f}, {by2 - by1:.3f}]"
                        )
                hint = "; ".join(candidates[:3]) if candidates else "no matching text found anywhere on screen"
                failures.append(
                    f"[{theme}] Screen {sid} ({fname}) | hotspot '{label}' uv={uv}\n"
                    f"    expected keywords: {sorted(want_tokens)}\n"
                    f"    OCR inside box   : {inside_texts or ['<EMPTY>']}\n"
                    f"    suggested match  : {hint}"
                )

            if draw:
                draw.rectangle([x * cw, y * ch, (x + w) * cw, (y + h) * ch], outline=color, width=5)

        if debug_dir:
            cropped.save(debug_dir / theme / f"{sid}_{fname}")

    return passed, failed, failures


def main() -> None:
    parser = argparse.ArgumentParser(description="Validate 3D showcase hotspot UVs against screenshot OCR")
    parser.add_argument("--theme", choices=("light", "dark", "both"), default="light")
    parser.add_argument("--debug-dir", type=Path, default=None, help="Optional dir to save green/red overlay PNGs")
    args = parser.parse_args()

    data = load_screens_data()
    ocr = RapidOCR()

    themes = [("light", LIGHT_SRC), ("dark", DARK_SRC)] if args.theme == "both" else [
        ("light", LIGHT_SRC) if args.theme == "light" else ("dark", DARK_SRC)
    ]

    total_passed = 0
    total_failed = 0
    all_failures: list[str] = []

    for theme_name, src_dir in themes:
        p, f, fails = validate_theme(ocr, data, theme_name, src_dir, args.debug_dir)
        total_passed += p
        total_failed += f
        all_failures.extend(fails)

    if all_failures:
        print(f"\nOCR hotspot validation found {total_failed} mismatch(es) ({total_passed} passed):\n")
        for msg in all_failures:
            print(msg)
        sys.exit(1)

    print(f"OCR hotspot validation PASSED: {total_passed}/{total_passed} hotspots matched across {args.theme} theme(s).")


if __name__ == "__main__":
    main()
