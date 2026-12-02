#!/usr/bin/env python3
"""Paints the HUD's apocalypse look, all at twice the GUI's pixel density so it stays crisp:
  - day_panel.png: the day panel, a battered steel plate screwed on at the corners, scratched and
    rusting, with a strip of duct tape over one corner, a chipped corner and a smear of dried blood
    running off its bottom edge (with a 4-pixel margin all round for the tape and the drips);
  - plate.png: the same steel, for panels of any size (drawn as nine slices, its middle tiled);
  - tape.png: a torn strip of grey duct tape;
  - skull.png: a small skull for a deadly threat or a horde;
  - vignette.png: grimy splatters round the screen's edges (white, tinted in game: red for blood when
    you're badly hurt, sickly green when the infection takes hold).

    python3 tools/generate_hud_art.py [repo root]
"""
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from generate_zombie_models import fbm, vnoise  # noqa: E402

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
OUT = os.path.join(ROOT, "src/main/resources/assets/deadwake/textures/gui/hud")
S = 2                      # texture pixels per GUI pixel
PANEL_W, PANEL_H = 118, 30  # the day panel, in GUI pixels (DayHud.W, DayHud.H)
MARGIN = 4


def save(img, name):
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(OUT, name))


def grid(w, h, seed=0):
    yy, xx = np.mgrid[0:h, 0:w].astype(float) + 0.5
    return xx, yy, np.stack([xx / S, yy / S, np.full_like(xx, seed)], -1)


def steel(w, h, seed):
    """Dark, worn steel: brushed streaks, rust blooming from the edges and scratches."""
    xx, yy, p = grid(w, h, seed)
    base = np.array([38, 37, 35], float)
    streak = vnoise(np.stack([xx / S * 0.08, yy / S * 2.0, np.full_like(xx, seed)], -1), 1.0, seed + 3)
    c = base * (0.82 + 0.3 * fbm(p, 6.0, seed + 1)[..., None]) * (0.92 + 0.12 * streak[..., None])
    # Rust: brown-orange, heavier towards the edges and in blotches.
    ex = np.minimum(xx, w - xx) / S
    ey = np.minimum(yy, h - yy) / S
    edge = np.clip(1.0 - np.minimum(ex, ey) / 7.0, 0, 1)
    rust_amount = np.clip((fbm(p, 4.0, seed + 7) - 0.55 + edge * 0.35) * 2.4, 0, 1)
    rust = np.array([92, 50, 28], float) * (0.75 + 0.5 * vnoise(p, 0.6, seed + 9)[..., None])
    c = c * (1 - rust_amount[..., None] * 0.75) + rust * rust_amount[..., None] * 0.75
    # Scratches: thin bright lines at random angles.
    rng = np.random.default_rng(seed)
    for _ in range(int(w * h / 900)):
        x0, y0 = rng.uniform(0, w), rng.uniform(0, h)
        ang = rng.uniform(-0.5, 0.5) + (math.pi if rng.random() < 0.5 else 0)
        length = rng.uniform(6, 26) * S
        for t in np.linspace(0, length, int(length)):
            x = int(x0 + math.cos(ang) * t)
            y = int(y0 + math.sin(ang) * t * 0.35)
            if 0 <= x < w and 0 <= y < h:
                c[y, x] = c[y, x] * 0.6 + np.array([120, 118, 112]) * 0.4
    return c


def bevel(c, alpha, x0, y0, x1, y1):
    """A raised rim: lit along the top and left, shadowed along the bottom and right."""
    c[y0:y0 + S, x0:x1] = c[y0:y0 + S, x0:x1] * 0.5 + np.array([96, 92, 86]) * 0.5
    c[y0:y1, x0:x0 + S] = c[y0:y1, x0:x0 + S] * 0.5 + np.array([80, 76, 70]) * 0.5
    c[y1 - S:y1, x0:x1] = c[y1 - S:y1, x0:x1] * 0.35
    c[y0:y1, x1 - S:x1] = c[y0:y1, x1 - S:x1] * 0.4
    alpha[y0:y1, x0:x1] = 255


def rivet(c, cx, cy):
    for y in range(int(cy - 3), int(cy + 4)):
        for x in range(int(cx - 3), int(cx + 4)):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if 0 <= y < c.shape[0] and 0 <= x < c.shape[1]:
                if d < 2.6:
                    light = 1.0 - (x - cx + y - cy) / 6.0
                    c[y, x] = np.array([110, 106, 98]) * np.clip(light, 0.45, 1.3)
                elif d < 3.4:
                    c[y, x] = c[y, x] * 0.45


def blood(rgba, cx, cy, radius, seed, drips=()):
    """Dried blood: a dark red splat with flecks, and drips running down."""
    h, w = rgba.shape[:2]
    xx, yy, p = grid(w, h, seed)
    d = np.hypot(xx - cx, yy - cy) / radius
    n = fbm(p, 1.6, seed)
    splat = (d + (n - 0.5) * 1.1) < 1.0
    rng = np.random.default_rng(seed)
    for _ in range(14):
        a, r = rng.uniform(0, 2 * math.pi), radius * rng.uniform(1.1, 2.2)
        fx, fy, fr = cx + math.cos(a) * r, cy + math.sin(a) * r * 0.7, rng.uniform(0.8, 2.6)
        splat |= np.hypot(xx - fx, yy - fy) < fr
    for dx, length in drips:
        x = cx + dx
        width = 1.6 + rng.uniform(0, 0.8)
        run = (np.abs(xx - x) < width) & (yy > cy) & (yy < cy + length)
        bead = np.hypot(xx - x, yy - (cy + length)) < width + 0.9
        splat |= run | bead
    shade = np.array([86, 8, 8], float) * (0.7 + 0.5 * fbm(p, 0.8, seed + 2)[..., None])
    rgba[..., :3] = np.where(splat[..., None], shade, rgba[..., :3])
    rgba[..., 3] = np.maximum(rgba[..., 3], np.where(splat, 225 + 30 * n, 0))


def tape_strip(length, width, seed):
    """Grey duct tape: a cloth weave under the sheen, ragged torn ends."""
    w, h = int(length * S), int(width * S)
    xx, yy, p = grid(w, h, seed)
    c = np.array([150, 150, 146], float) * (0.85 + 0.2 * fbm(p, 2.0, seed)[..., None])
    weave = ((xx.astype(int) // 2 + yy.astype(int) // 2) % 2)[..., None]
    c = c * (0.94 + 0.06 * weave)
    c[:S] *= 1.15
    c[-S:] *= 0.8
    rng = np.random.default_rng(seed)
    alpha = np.full(xx.shape, 235.0)
    for y in range(h):
        alpha[y, :rng.integers(0, 3 * S)] = 0
        alpha[y, w - rng.integers(0, 3 * S):] = 0
    return np.concatenate([c, alpha[..., None]], -1)


def paste_rotated(dst, src, cx, cy, angle_deg):
    im = Image.fromarray(np.clip(src, 0, 255).astype(np.uint8), "RGBA").rotate(angle_deg, resample=Image.NEAREST, expand=True)
    arr = np.asarray(im).astype(float)
    x0, y0 = int(cx - arr.shape[1] / 2), int(cy - arr.shape[0] / 2)
    for y in range(arr.shape[0]):
        for x in range(arr.shape[1]):
            ty, tx = y0 + y, x0 + x
            if 0 <= ty < dst.shape[0] and 0 <= tx < dst.shape[1] and arr[y, x, 3] > 0:
                a = arr[y, x, 3] / 255.0
                dst[ty, tx, :3] = dst[ty, tx, :3] * (1 - a) + arr[y, x, :3] * a
                dst[ty, tx, 3] = max(dst[ty, tx, 3], arr[y, x, 3])


def day_panel():
    W, H = (PANEL_W + 2 * MARGIN) * S, (PANEL_H + 2 * MARGIN) * S
    img = np.zeros((H, W, 4))
    m = MARGIN * S
    x0, y0, x1, y1 = m, m, W - m, H - m
    img[y0:y1, x0:x1, :3] = steel(x1 - x0, y1 - y0, 301)
    bevel(img[..., :3], img[..., 3], x0, y0, x1, y1)
    # A chipped corner, bottom right.
    rng = np.random.default_rng(307)
    for y in range(y1 - 7 * S, y1):
        for x in range(x1 - 9 * S, x1):
            if (x - (x1 - 9 * S)) + (y - (y1 - 7 * S)) * 1.3 > 9 * S + rng.integers(0, 3):
                img[y, x, 3] = 0
    for rx, ry in ((x0 + 3 * S, y0 + 3 * S), (x1 - 3 * S, y0 + 3 * S), (x0 + 3 * S, y1 - 3 * S)):
        rivet(img[..., :3], rx, ry)
    # Dried blood smeared low on the plate and running off it, clear of the text.
    blood(img, x0 + 70 * S, y1 - 2 * S, 5.5 * S, 311, drips=((-3 * S, 6 * S), (4 * S, 4 * S)))
    blood(img, x1 - 2 * S, y0 + 13 * S, 2.6 * S, 313, drips=((0, 5 * S),))
    # Duct tape holding the top-left corner.
    paste_rotated(img, tape_strip(17, 6, 317), x0 + 2 * S, y0 + 1 * S, 32)
    save(img, "day_panel.png")


def plate():
    n = 32 * S
    img = np.zeros((n, n, 4))
    img[..., :3] = steel(n, n, 401)
    bevel(img[..., :3], img[..., 3], 0, 0, n, n)
    for rx, ry in ((3 * S, 3 * S), (n - 3 * S, 3 * S), (3 * S, n - 3 * S), (n - 3 * S, n - 3 * S)):
        rivet(img[..., :3], rx, ry)
    save(img, "plate.png")


def tape():
    save(tape_strip(22, 7, 501), "tape.png")


SKULL = [
    "..XXXXX..",
    ".XXXXXXX.",
    "XXXXXXXXX",
    "XX..X..XX",
    "XX..X..XX",
    "XXXX.XXXX",
    ".XXX.XXX.",
    "..X.X.X..",
    "..XXXXX..",
]


def skull():
    img = np.zeros((9, 9, 4))
    for y, row in enumerate(SKULL):
        for x, ch in enumerate(row):
            if ch == "X":
                shade = 1.0 - 0.18 * (y / 8) - (0.1 if x > 4 else 0)
                img[y, x] = [232 * shade, 222 * shade, 200 * shade, 255]
    save(img, "skull.png")


def vignette():
    """Splatters and grime crowding in from the edges, clear in the middle; white, for tinting."""
    W, H = 480, 270
    xx, yy, p = grid(W, H, 601)
    nx, ny = (xx / W - 0.5) * 2, (yy / H - 0.5) * 2
    r = np.sqrt((nx * 1.05) ** 2 + (ny * 1.25) ** 2)
    n = fbm(np.stack([xx / 30, yy / 30, np.zeros_like(xx)], -1), 2.0, 603)
    edge = np.clip((r - 0.98 + (n - 0.5) * 0.5) * 2.4, 0, 1) ** 1.5
    rng = np.random.default_rng(607)
    spots = np.zeros_like(xx)
    for _ in range(70):
        ang = rng.uniform(0, 2 * math.pi)
        rad = rng.uniform(0.92, 1.2)
        cx, cy = W / 2 + math.cos(ang) * rad * W / 2, H / 2 + math.sin(ang) * rad * H / 2
        size = rng.uniform(3, 16)
        d = np.hypot(xx - cx, yy - cy) / size + (vnoise(np.stack([xx / 4, yy / 4, np.full_like(xx, size)], -1), 1.0, 609) - 0.5) * 0.5
        spots = np.maximum(spots, np.clip((1.0 - d) * 4.0, 0, 1))
    # Drips running down from the top edge.
    for _ in range(14):
        # Drips run down near the corners, not across the middle of the view.
        x = rng.uniform(0, W * 0.2) if rng.random() < 0.5 else rng.uniform(W * 0.8, W)
        length = rng.uniform(18, 70)
        width = rng.uniform(1.2, 3.2)
        run = (np.abs(xx - x) < width) & (yy < length)
        bead = np.hypot(xx - x, yy - length) < width + 1.2
        spots = np.maximum(spots, (run | bead).astype(float))
    a = np.clip(np.maximum(edge * 0.85, spots * 0.95) * (0.75 + 0.4 * fbm(p, 0.6, 611)), 0, 1)
    c = 200 + 55 * fbm(p, 0.4, 613)
    save(np.stack([c, c, c, a * 255], -1), "vignette.png")


def main():
    day_panel()
    plate()
    tape()
    skull()
    vignette()
    print("HUD art written to", OUT)


if __name__ == "__main__":
    main()
