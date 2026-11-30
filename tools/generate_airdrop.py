#!/usr/bin/env python3
"""Builds the airdrop's looks:
  - the supply crate block: olive drab military crate textures at Minecraft's 16 pixels (slatted
    sides with a darker frame and steel corner brackets, a yellow stencil band, a lid with a rope
    handle), and its block model, block states and item model;
  - the cargo plane: a four-engine high-wing transport (a long fuselage with a raised tail and a
    rear cargo ramp, a long straight wing, four engine nacelles with propeller discs, a tall fin and
    a tailplane), as an entity model and texture;
  - the parachute canopy texture: olive and sand panels.

    python3 tools/generate_airdrop.py [repo root]
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_zombie_models as g  # noqa: E402
from generate_zombie_models import Cube, Part, col, fbm, mix, rgba, vnoise  # noqa: E402

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
ASSETS = os.path.join(ROOT, "src/main/resources/assets/deadwake")


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA").save(path)


# ------------------------------------------------------------------ the crate (16 x 16 block textures)

OLIVE = np.array([86, 92, 54], float)
OLIVE_DARK = np.array([58, 62, 36], float)
STEEL = np.array([118, 120, 118], float)
STEEL_DARK = np.array([70, 72, 72], float)
YELLOW = np.array([196, 168, 60], float)


def wood(seed, horizontal):
    """Olive-painted planks: per-pixel grain, a darker seam between planks, worn paint."""
    rng = np.random.default_rng(seed)
    img = np.zeros((16, 16, 3))
    for y in range(16):
        for x in range(16):
            across = y if horizontal else x
            plank = across // 4
            c = OLIVE * (0.92 + 0.12 * ((plank * 37 + seed) % 5) / 4)
            c = c * (0.94 + 0.1 * rng.random())                       # grain
            if across % 4 == 3:
                c = OLIVE_DARK * 0.8                                   # the seam
            if rng.random() < 0.05:
                c = c * 1.25                                           # chipped paint
            img[y, x] = c
    return img


def frame_and_brackets(img):
    """A darker frame round the face and steel brackets at the corners, with rivets."""
    out = img.copy()
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                out[y, x] = OLIVE_DARK * 0.9
            elif x in (1, 14) or y in (1, 14):
                out[y, x] = out[y, x] * 0.85
    for cy, cx in ((0, 0), (0, 13), (13, 0), (13, 13)):
        out[cy:cy + 3, cx:cx + 3] = STEEL_DARK
        out[cy + 1, cx + 1] = STEEL * 1.2                              # rivet
    return out


def crate_side(seed):
    img = frame_and_brackets(wood(seed, horizontal=True))
    # A yellow stencil band across the middle, worn through in places.
    rng = np.random.default_rng(seed + 9)
    for x in range(2, 14):
        for y in (7, 8):
            if rng.random() > 0.12:
                img[y, x] = YELLOW * (0.9 + 0.1 * rng.random())
    return img


def crate_front(seed):
    img = frame_and_brackets(wood(seed, horizontal=True))
    # A white stencilled ring marking, and a latch below it.
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 6.5)
            if d < 3.2:
                img[y, x] = np.array([214, 214, 200]) if d > 1.4 else OLIVE_DARK
    img[11:13, 6:10] = STEEL_DARK                                      # the latch
    img[12, 7:9] = STEEL * 1.15
    return img


def crate_top(seed):
    img = frame_and_brackets(wood(seed, horizontal=False))
    # A rope handle across the lid.
    for x in range(5, 11):
        img[7, x] = np.array([150, 128, 88]) * (0.9 + 0.1 * (x % 2))
        img[8, x] = np.array([120, 100, 66])
    img[6:10, 4] = STEEL_DARK
    img[6:10, 11] = STEEL_DARK
    return img


def crate():
    tex = os.path.join(ASSETS, "textures/block")
    for name, img in (("supply_crate_side", crate_side(3)), ("supply_crate_front", crate_front(5)), ("supply_crate_top", crate_top(7))):
        save(rgba(img), os.path.join(tex, name + ".png"))
    model = {
        "parent": "minecraft:block/orientable",
        "textures": {
            "top": "deadwake:block/supply_crate_top",
            "front": "deadwake:block/supply_crate_front",
            "side": "deadwake:block/supply_crate_side",
        },
    }
    os.makedirs(os.path.join(ASSETS, "models/block"), exist_ok=True)
    json.dump(model, open(os.path.join(ASSETS, "models/block/supply_crate.json"), "w"), indent=2)
    variants = {"facing=%s" % f: {"model": "deadwake:block/supply_crate", **({"y": r} if r else {})}
                for f, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}
    os.makedirs(os.path.join(ASSETS, "blockstates"), exist_ok=True)
    json.dump({"variants": variants}, open(os.path.join(ASSETS, "blockstates/supply_crate.json"), "w"), indent=2)
    json.dump({"model": {"type": "minecraft:model", "model": "deadwake:block/supply_crate"}},
              open(os.path.join(ASSETS, "items/supply_crate.json"), "w"), indent=2)


# ------------------------------------------------------------------ the cargo plane

def plane_parts():
    """Units are a quarter block at the renderer's scale. x to the left, y down, z back."""
    def engine(name, x):
        return Part(name, (x, 3.0, -8.0), [
            Cube((-2.5, -2.5, -6.0), (5, 5, 16), "nacelle"),
            Cube((-1.2, -1.2, -7.0), (2.4, 2.4, 1), "spinner"),
        ], [Part(name + "_prop", (0, 0, -7.5), [Cube((-7, -7, -0.25), (14, 14, 0.5), "prop")])])
    body = Part("body", (0, 0, 0), [
        Cube((-8, -6, -60), (16, 16, 96), "fuselage"),
        Cube((-6.5, -4.5, -68), (13, 12, 8), "nose"),
        Cube((-4.5, -3.0, -72), (9, 8, 4), "nose_tip"),
        Cube((-6, -4, -66), (12, 3, 4), "cockpit"),
        Cube((-6, -4.5, 36), (12, 12, 20), "tail_cone"),
        Cube((-4, -4.0, 56), (8, 8, 10), "tail_end"),
        Cube((-10, 4, -24), (20, 6, 30), "sponson"),                # landing gear pods
        Cube((-80, -7.5, -18), (160, 2.5, 18), "wing"),
        Cube((-1.5, -36, 46), (3, 30, 16), "fin"),
        Cube((-28, -10, 54), (56, 2, 10), "tailplane"),
    ], [engine("engine_l1", 22), engine("engine_l2", 48), engine("engine_r1", -22), engine("engine_r2", -48)])
    return [body]


GREY = col(104, 112, 104)
GREY_DARK = col(70, 76, 70)


def plane_painter(ctx):
    mat, face, pos, u, v = ctx["mat"], ctx["face"], ctx["pos"], ctx["u"], ctx["v"]
    shape = pos.shape[:-1]
    base = mix(GREY, GREY_DARK, fbm(pos, 12.0, 701) * 0.7)
    panels = (np.abs(((pos[..., 2] + 400) % 8.0) - 4.0) > 3.8) | (np.abs(((pos[..., 0] + 400) % 10.0) - 5.0) > 4.85)
    c = np.where(panels[..., None], base * 0.8, base)
    if face == "bottom":
        c = c * 1.15                                                     # lighter underside
    if mat == "fuselage" and face in ("left", "right"):
        win = (v > 0.3) & (v < 0.38) & ((((pos[..., 2] + 400) % 9.0)) < 1.5) & (pos[..., 2] < 20)
        c = np.where(win[..., None], col(30, 34, 40), c)
        roundel = np.sqrt((pos[..., 2] - 10) ** 2 + (pos[..., 1] - 1) ** 2) < 3.0
        c = np.where(roundel[..., None], col(200, 200, 190), c)
    if mat == "cockpit":
        c = np.broadcast_to(col(34, 42, 52), shape + (3,)) * (1.0 + 0.4 * (u > 0.5)[..., None])
    if mat == "tail_cone" and face == "bottom":
        ramp = (u > 0.1) & (u < 0.9)
        c = np.where(ramp[..., None], c * 0.75, c)                       # the cargo ramp
    if mat == "prop":
        # A blurred spinning disc: see-through except for a faint ring and the blade blur.
        r = np.sqrt((u - 0.5) ** 2 + (v - 0.5) ** 2) * 2
        alpha = np.where(r < 1.0, 70 + 60 * (r > 0.8), 0)
        return rgba(np.broadcast_to(col(40, 40, 40), shape + (3,)), alpha)
    if mat == "spinner":
        c = np.broadcast_to(col(40, 40, 42), shape + (3,))
    if mat == "nacelle" and face == "front":
        c = c * 0.5
    return rgba(c)


def plane():
    parts = plane_parts()
    tex_w = 512
    tex_h = g.pack(parts, tex_w, {})
    tex_h = int(math.ceil(tex_h / 16.0) * 16)
    model = g.to_json(parts, tex_w, tex_h)
    os.makedirs(os.path.join(ASSETS, "models/entity"), exist_ok=True)
    json.dump(model, open(os.path.join(ASSETS, "models/entity/cargo_plane.json"), "w"), indent=1)
    g.S = 1
    g.paint(parts, tex_w, tex_h, plane_painter, os.path.join(ASSETS, "textures/entity/cargo_plane.png"))
    g.S = 2


# ------------------------------------------------------------------ the parachute

def parachute():
    """Eight gores round the canopy, olive and sand in turn, with darker seams."""
    n = 64
    img = np.zeros((n, n, 4))
    yy, xx = np.mgrid[0:n, 0:n] + 0.5
    gore = (xx // 8).astype(int)
    c = np.where((gore % 2 == 0)[..., None], np.array([92, 100, 62], float), np.array([178, 164, 120], float))
    c = c * (0.92 + 0.12 * vnoise(np.stack([xx, yy, np.zeros_like(xx)], -1), 3.0, 901)[..., None])
    seam = (xx % 8) < 0.8
    c = np.where(seam[..., None], c * 0.7, c)
    img[..., :3] = c
    img[..., 3] = 255
    save(img, os.path.join(ASSETS, "textures/entity/parachute.png"))


def main():
    crate()
    plane()
    parachute()
    print("airdrop textures and models written")


if __name__ == "__main__":
    main()
