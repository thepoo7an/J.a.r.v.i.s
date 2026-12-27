#!/usr/bin/env python3
"""Regenerates the Jarvis launcher icons (legacy mipmaps + adaptive icon layers).

Design: near-black OLED canvas with a subtle radial blue glow, a thin HUD reticle
ring (two bright arc sweeps), and a geometric "J" (vertical stem + hook arc) in
Jarvis cyan (#00E5FF), drawn with a soft glow. Deterministic, no external assets.

Run:  python3 JarvisAndroid/scripts/generate_launcher_icons.py
Outputs into JarvisAndroid/app/src/main/res/mipmap-*dpi and mipmap-anydpi-v26.
"""

from pathlib import Path
import math

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

MASTER = 1024  # supersampled master, resized down per density
RES = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "res"

CYAN = (0, 229, 255)        # JarvisColors.ElectricCyan
CYAN_DIM = (0, 90, 110)     # hairline arc base
BG_CENTER = (11, 22, 38)    # radial glow center (#0B1626)
BG_EDGE = (4, 8, 18)        # JarvisColors.OledBackground

# Legacy launcher sizes (px) per density bucket
LEGACY = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
# Adaptive icon layers are 108dp per density bucket
ADAPTIVE = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}


def radial_background(size: int) -> Image.Image:
    """Vertical-radial gradient: lit center fading to OLED black at the corners."""
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32)
    cx = cy = (size - 1) / 2.0
    dist = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / (size * 0.72)
    dist = np.clip(dist, 0.0, 1.0) ** 1.35
    center = np.array(BG_CENTER, dtype=np.float32)
    edge = np.array(BG_EDGE, dtype=np.float32)
    img = center[None, None, :] + (edge - center)[None, None, :] * dist[..., None]
    return Image.fromarray(img.astype(np.uint8), "RGB")


def draw_glyph(draw: ImageDraw.ImageDraw, size: int, opaque: bool) -> None:
    """Draws ring + arc sweeps + J onto [draw] (coordinates in [size] space)."""
    s = size / MASTER  # scale factor
    cx = size // 2
    ring_r = int(290 * s)
    ring_w = max(2, int(9 * s))

    # Base reticle ring (dim) + two bright arc sweeps, diametrically opposed
    draw.ellipse([cx - ring_r, cx - ring_r, cx + ring_r, cx + ring_r],
                 outline=CYAN_DIM, width=ring_w)
    arc_w = max(3, int(16 * s))
    draw.arc([cx - ring_r, cx - ring_r, cx + ring_r, cx + ring_r],
             start=-35, end=55, fill=CYAN, width=arc_w)
    draw.arc([cx - ring_r, cx - ring_r, cx + ring_r, cx + ring_r],
             start=145, end=235, fill=CYAN, width=arc_w)

    # Geometric "J": vertical stem with rounded cap, hook sweeping down-left
    stem_x = cx
    stem_top = int(size * 0.27)
    stem_bottom = int(size * 0.615)
    stem_w = max(4, int(34 * s))
    cyan_solid = CYAN if opaque else CYAN
    draw.line([(stem_x, stem_top), (stem_x, stem_bottom)], fill=cyan_solid, width=stem_w)
    draw.ellipse([stem_x - stem_w // 2, stem_top - stem_w // 2,
                  stem_x + stem_w // 2, stem_top + stem_w // 2], fill=cyan_solid)

    # Hook arc: left half of an ellipse whose right side touches the stem bottom
    hook_r = int(size * 0.175)
    hook_cy = stem_bottom
    hook_bbox = [stem_x - 2 * hook_r, hook_cy - hook_r, stem_x, hook_cy + hook_r]
    draw.arc(hook_bbox, start=0, end=175, fill=cyan_solid, width=stem_w)

    # Small dot above the stem (Jarvis "eye")
    dot_r = int(14 * s)
    dot_cy = int(size * 0.195)
    draw.ellipse([cx - dot_r, dot_cy - dot_r, cx + dot_r, dot_cy + dot_r], fill=CYAN)


def glyph_layer(size: int) -> Image.Image:
    """Transparent layer with the glowing glyph."""
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    draw_glyph(gd, size, opaque=False)
    glow = glow.filter(ImageFilter.GaussianBlur(size / 42))
    sharp = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sharp)
    draw_glyph(sd, size, opaque=True)
    layer = Image.alpha_composite(layer, glow)
    # reinforce glow by compositing the blurred layer twice (soft neon)
    layer = Image.alpha_composite(layer, glow)
    layer = Image.alpha_composite(layer, sharp)
    return layer


def square_icon(size: int) -> Image.Image:
    bg = radial_background(size).convert("RGBA")
    return Image.alpha_composite(bg, glyph_layer(size)).convert("RGB")


def round_icon(size: int) -> Image.Image:
    square = square_icon(size).convert("RGBA")
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(1))
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(square, (0, 0), mask)
    return out.convert("RGB")


def foreground_layer(size: int) -> Image.Image:
    """Adaptive foreground: glyph only, centered, respecting the inner 2/3 safe zone."""
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    # scale glyph canvas down so ring diameter (~59% of canvas) stays inside safe zone
    return Image.alpha_composite(layer, glyph_layer(size))


def background_layer(size: int) -> Image.Image:
    return radial_background(size).convert("RGB")


def save(image: Image.Image, density_dir: str, name: str) -> None:
    out_dir = RES / density_dir
    out_dir.mkdir(parents=True, exist_ok=True)
    image.save(out_dir / name, "PNG")


def main() -> None:
    for density, px in LEGACY.items():
        square = square_icon(MASTER).resize((px, px), Image.LANCZOS)
        round_ = round_icon(MASTER).resize((px, px), Image.LANCZOS)
        save(square, f"mipmap-{density}", "ic_launcher.png")
        save(round_, f"mipmap-{density}", "ic_launcher_round.png")

    for density, px in ADAPTIVE.items():
        fg = foreground_layer(MASTER).resize((px, px), Image.LANCZOS)
        bg = background_layer(MASTER).resize((px, px), Image.LANCZOS)
        save(fg, f"mipmap-{density}", "ic_launcher_foreground.png")
        save(bg, f"mipmap-{density}", "ic_launcher_background.png")

    anydpi = RES / "mipmap-anydpi-v26"
    anydpi.mkdir(parents=True, exist_ok=True)
    adaptive = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@mipmap/ic_launcher_background" />\n'
        '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
        '</adaptive-icon>\n'
    )
    (anydpi / "ic_launcher.xml").write_text(adaptive, encoding="utf-8")
    (anydpi / "ic_launcher_round.xml").write_text(adaptive, encoding="utf-8")


if __name__ == "__main__":
    main()
