#!/usr/bin/env python3
"""Render Audiofy 2.0's two theme backgrounds (Aqua Glass light, Black + White dark).

The app draws ONE static image behind every screen instead of animating water live, which keeps
the glass look cheap on every phone. Output is deterministic (fixed seeds), so re-running the
script reproduces the committed files on the same numpy/Pillow versions.

    python scripts/gen_aqua_textures.py [out_dir]

Writes aqua_bg_light.webp and aqua_bg_dark.webp (default: android/app/src/main/res/drawable-nodpi).
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

W, H = 1080, 2400


def worley_edges(w, h, cell, seed, warp=0.0, perspective=None, width=0.06):
    """Bright thin lines along Voronoi cell borders (F2 - F1), the classic caustic net."""
    rng = np.random.default_rng(seed)
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    if perspective is not None:
        # Squash rows towards the bottom so the net looks like a water surface seen at an angle
        top, squash = perspective
        t = np.clip((ys - top) / max(h - top, 1), 0, 1)
        ys = top + (ys - top) * (1.0 + squash * t)
    if warp:
        xs2 = xs + warp * np.sin(ys / 47.0) + warp * 0.6 * np.sin((xs + ys) / 83.0)
        ys = ys + warp * np.cos(xs / 59.0) + warp * 0.5 * np.sin((xs - ys) / 71.0)
        xs = xs2
    gx, gy = xs / cell, ys / cell
    cx, cy = np.floor(gx).astype(np.int32), np.floor(gy).astype(np.int32)
    off = 2  # cells can go slightly negative after warping
    ncx, ncy = int(gx.max()) + 4 + off, int(gy.max()) + 4 + off
    jitter = rng.random((ncy, ncx, 2)).astype(np.float32)
    f1 = np.full((h, w), 1e9, np.float32)
    f2 = np.full((h, w), 1e9, np.float32)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            nx, ny = cx + dx, cy + dy
            jx = np.clip(nx + off, 0, ncx - 1)
            jy = np.clip(ny + off, 0, ncy - 1)
            px = nx + jitter[jy, jx, 0]
            py = ny + jitter[jy, jx, 1]
            d = (gx - px) ** 2 + (gy - py) ** 2
            closer = d < f1
            f2 = np.where(closer, f1, np.minimum(f2, d))
            f1 = np.where(closer, d, f1)
    edge = np.sqrt(f2) - np.sqrt(f1)
    return np.exp(-(edge / width) ** 2)  # 1 on the border, falling off fast


def soft_web(w, h, seed, top):
    """Caustic web seen in perspective: two warped Voronoi scales, softly glowing, with the
    brightness drifting across the surface so it never looks like a tiled pattern."""
    big = worley_edges(w, h, 95, seed=seed, warp=24, perspective=(top, 2.0), width=0.07)
    small = worley_edges(w, h, 52, seed=seed + 1, warp=16, perspective=(top, 2.0), width=0.09)
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    drift = 0.55 + 0.45 * np.sin(xs / 140.0 + 1.3) * np.cos(ys / 61.0 + xs / 300.0)
    return np.clip(big * 0.85 + small * 0.45, 0, 1) * drift


def smooth_band(h, start, end, soft):
    """0..1 column mask: 1 between start and end rows, soft edges."""
    y = np.arange(h, dtype=np.float32)[:, None]
    up = 1 / (1 + np.exp(-(y - start) / soft))
    down = 1 / (1 + np.exp((y - end) / soft))
    return up * down


def streaks(w, h, seed, count, y_range, amp, width, bright):
    """Silky liquid ribbons: sinuous gaussian lines, used for light shafts and silver smoke."""
    rng = np.random.default_rng(seed)
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    out = np.zeros((h, w), np.float32)
    for _ in range(count):
        base = rng.uniform(*y_range)
        tilt = rng.uniform(-0.25, 0.05)
        k1, k2 = rng.uniform(0.002, 0.006), rng.uniform(0.007, 0.014)
        p1, p2 = rng.uniform(0, 6.3), rng.uniform(0, 6.3)
        a = amp * rng.uniform(0.5, 1.0)
        centre = base + tilt * xs + a * np.sin(k1 * xs + p1) + a * 0.35 * np.sin(k2 * xs + p2)
        wd = width * rng.uniform(0.4, 1.4)
        line = np.exp(-((ys - centre) / wd) ** 2)
        glow = np.exp(-((ys - centre) / (wd * 6)) ** 2) * 0.25
        span = np.clip((xs / w) * rng.uniform(0.8, 1.3) + rng.uniform(-0.2, 0.2), 0, 1)
        fade = np.sin(np.pi * span)
        out += (line + glow) * fade * rng.uniform(0.5, 1.0) * bright
    return out


def vertical_gradient(h, w, stops):
    y = np.linspace(0, 1, h, dtype=np.float32)
    pos = np.array([s[0] for s in stops], np.float32)
    cols = np.array([s[1] for s in stops], np.float32)
    rgb = np.stack([np.interp(y, pos, cols[:, c]) for c in range(3)], axis=1)
    return np.repeat(rgb[:, None, :], w, axis=1)


def hex_rgb(h):
    h = h.lstrip("#")
    return [int(h[i:i + 2], 16) for i in (0, 2, 4)]


def light():
    img = vertical_gradient(H, W, [
        (0.00, hex_rgb("#D6F2FA")),
        (0.30, hex_rgb("#D3F0F8")),
        (0.70, hex_rgb("#C3EAF5")),
        (0.86, hex_rgb("#A8E0F0")),
        (1.00, hex_rgb("#5FC3E2")),
    ])
    # Caustic light: strong at the bottom (water under the nav bar), a soft shimmer at the top
    bottom_net = soft_web(W, H, seed=7, top=H * 0.84)
    top_net = worley_edges(W, H, 130, seed=11, warp=26, width=0.08)
    bottom_mask = smooth_band(H, H * 0.875, H * 1.3, 28)
    top_mask = smooth_band(H, -300, H * 0.14, 80) * 0.55
    mid_mask = smooth_band(H, H * 0.14, H * 0.875, 220) * 0.12
    net = bottom_net * bottom_mask + top_net * (top_mask + mid_mask)
    shafts = streaks(W, H, seed=3, count=5, y_range=(60, 520), amp=60, width=10, bright=0.35)
    shafts *= smooth_band(H, -100, H * 0.3, 60)
    white = np.array(hex_rgb("#FFFFFF"), np.float32)
    tint = np.array(hex_rgb("#E9FBFF"), np.float32)
    a = np.clip(net * 0.85, 0, 1)[..., None]
    img = img * (1 - a) + tint * a
    b = np.clip(shafts, 0, 1)[..., None]
    img = img * (1 - b) + white * b
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGB")


def dark():
    img = np.zeros((H, W, 3), np.float32) + np.array(hex_rgb("#040506"), np.float32)
    # Silky silver liquid at the top: thin bright ribbons over wide soft folds
    smoke = streaks(W, H, seed=21, count=8, y_range=(40, 560), amp=90, width=4, bright=0.6)
    folds = streaks(W, H, seed=22, count=6, y_range=(0, 600), amp=110, width=28, bright=0.16)
    smoke = (smoke + folds) * smooth_band(H, -100, H * 0.27, 70)
    haze = worley_edges(W, H, 170, seed=23, warp=34, width=0.1) * smooth_band(H, -100, H * 0.2, 90) * 0.07
    bottom_net = soft_web(W, H, seed=29, top=H * 0.85)
    bottom = bottom_net * smooth_band(H, H * 0.885, H * 1.3, 24) * 0.95
    glow = np.exp(-((np.arange(H, dtype=np.float32)[:, None] - H) / (H * 0.08)) ** 2) * 0.10
    silver = np.array(hex_rgb("#E6EBEF"), np.float32)
    a = np.clip(smoke + haze + bottom + glow, 0, 1)[..., None]
    img = img * (1 - a) + silver * a
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGB")


def main():
    root = Path(__file__).resolve().parents[1]
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else root / "android/app/src/main/res/drawable-nodpi"
    out.mkdir(parents=True, exist_ok=True)
    for name, render in (("aqua_bg_light.webp", light), ("aqua_bg_dark.webp", dark)):
        path = out / name
        render().save(path, "WEBP", quality=80, method=6)
        print(f"{path} {path.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
