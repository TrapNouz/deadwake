#!/usr/bin/env python3
"""Builds the helicopter's model and texture: an olive-drab military utility helicopter (a long
cabin with sliding doors, a glazed nose, twin engine housings, a tapering tail boom with a fin and
a tail rotor, skids, and a four-blade main rotor).

Uses the cube, packing and painting helpers of generate_zombie_models.py. Writes
models/entity/helicopter.json and textures/entity/helicopter.png. The model is built at half size;
the renderer scales it up twice.

    python3 tools/generate_helicopter.py [repo root]
"""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_zombie_models as g  # noqa: E402
from generate_zombie_models import Cube, Part, col, fbm, mix, rgba, vnoise, ridged  # noqa: E402

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
ASSETS = os.path.join(ROOT, "src/main/resources/assets/deadwake")


def parts():
    # Model space: x to the left, y down, z toward the tail. The origin is the rotor mast's foot.
    body = Part("body", (0, 0, 0), [
        Cube((-10, 0, -20), (20, 15, 36), "cabin"),
        Cube((-9, 1, -30), (18, 13, 10), "nose"),
        Cube((-7, 3, -35), (14, 9, 5), "nose_tip"),
        Cube((-6, -4, -12), (12, 4, 22), "engine"),
        Cube((-11, 2, -6), (1, 9, 14), "door"),
        Cube((10, 2, -6), (1, 9, 14), "door"),
        Cube((-8, 15, -16), (16, 2, 28), "belly"),
    ], [
        Part("exhausts", (0, 0, 0), [Cube((-8, -3, 6), (3, 3, 5), "exhaust"), Cube((5, -3, 6), (3, 3, 5), "exhaust")]),
        Part("boom", (0, 0, 0), [
            Cube((-3, 2, 16), (6, 6, 26), "boom"),
            Cube((-2, 3, 42), (4, 4, 16), "boom"),
            Cube((-1, -9, 52), (2, 14, 7), "fin"),
            Cube((-9, 4, 50), (18, 1, 5), "stabilizer"),
        ], [
            Part("tail_rotor", (2.5, -5, 56), [
                Cube((-0.5, -0.5, -0.5), (1.5, 1, 1), "hub"),
                Cube((0, -9, -0.75), (0.5, 18, 1.5), "blade"),
                Cube((0, -0.75, -9), (0.5, 1.5, 18), "blade"),
            ]),
        ]),
        Part("skids", (0, 0, 0), [
            Cube((-12, 20, -22), (2, 1.5, 38), "skid"),
            Cube((10, 20, -22), (2, 1.5, 38), "skid"),
            Cube((-11, 15, -13), (1.5, 5, 1.5), "strut"),
            Cube((9.5, 15, -13), (1.5, 5, 1.5), "strut"),
            Cube((-11, 15, 8), (1.5, 5, 1.5), "strut"),
            Cube((9.5, 15, 8), (1.5, 5, 1.5), "strut"),
        ]),
        Part("mast", (0, 0, 0), [Cube((-1.5, -8, -1.5), (3, 4, 3), "hub")], [
            Part("rotor", (0, -8, 0), [
                Cube((-3, -1.5, -3), (6, 2, 6), "hub"),
                Cube((-64, -0.5, -1.75), (128, 0.75, 3.5), "rotor_blade"),
            ], [
                Part("rotor_cross", (0, 0, 0), [Cube((-64, -0.5, -1.75), (128, 0.75, 3.5), "rotor_blade")],
                     rot=(0, math.pi / 2, 0)),
            ]),
        ]),
    ])
    return [body]


OLIVE = col(84, 90, 58)
OLIVE_DARK = col(56, 60, 40)


def paint_metal(pos, seed):
    base = mix(OLIVE, OLIVE_DARK, fbm(pos, 6.0, seed) * 0.8)
    # Faded, chalky paint in patches and streaks of grime running back from the front.
    fade = fbm(pos, 9.0, seed + 1)
    base = mix(base, col(118, 120, 92), np.clip(fade - 0.55, 0, 1) * 1.5)
    streak = vnoise(pos * np.array([1.0, 0.25, 4.0]), 1.2, seed + 2)
    base = mix(base, col(40, 38, 30), np.clip(streak - 0.62, 0, 1) * 1.6)
    return base


def panel_lines(pos, normal, spacing=6.0):
    """Riveted panel seams every few units along the length and height."""
    z = pos[..., 2]
    y = pos[..., 1]
    seam = (np.abs((z + 0.3) % spacing - spacing / 2) > spacing / 2 - 0.35) | (np.abs((y + 0.3) % 5.0 - 2.5) > 2.15)
    return seam


def painter(ctx):
    pos, face, mat, u, v = ctx["pos"], ctx["face"], ctx["mat"], ctx["u"], ctx["v"]
    metal = paint_metal(pos, 801)
    seams = panel_lines(pos, ctx["normal"])
    hull = np.where(seams[..., None], metal * 0.72, metal)
    rivets = (vnoise(pos, 0.25, 802) > 0.86) & seams
    hull = np.where(rivets[..., None], metal * 1.15, hull)
    glass = mix(col(32, 44, 52), col(96, 120, 132), np.clip(v * 0.6 + fbm(pos, 4, 803) * 0.4 - 0.1, 0, 1))
    frame = col(46, 48, 36)
    if mat in ("cabin", "belly", "boom"):
        c = hull
        if mat == "cabin" and face in ("left", "right"):
            # Square cabin windows behind the doors.
            win = (v > 0.14) & (v < 0.42) & (((u > 0.72) & (u < 0.86)) | ((u > 0.07) & (u < 0.2)))
            c = np.where(win[..., None], glass, c)
            # A pale star roundel and a stencilled number.
            d = np.sqrt((u - 0.5) ** 2 * 4 + (v - 0.62) ** 2 * 2.2)
            c = np.where((d < 0.1)[..., None], col(150, 150, 132), c)
            stencil = (v > 0.82) & (v < 0.92) & (u > 0.25) & (u < 0.6) & ((np.floor(u * 40) % 3) != 0)
            c = np.where(stencil[..., None], col(30, 30, 24), c)
        if mat == "boom" and face in ("left", "right"):
            warn = (u > 0.05) & (u < 0.15) & (v > 0.2) & (v < 0.8)
            c = np.where(warn[..., None], col(150, 40, 30), c)
        return rgba(c)
    if mat == "door":
        c = hull
        win = (v > 0.12) & (v < 0.45) & (u > 0.15) & (u < 0.85)
        c = np.where(win[..., None], glass, c)
        rail = (v > 0.9)
        c = np.where(rail[..., None], frame, c)
        return rgba(c)
    if mat in ("nose", "nose_tip"):
        c = hull
        if face in ("top", "front") or (face in ("left", "right") and mat == "nose"):
            # The glazed cockpit: big panes with dark frames between.
            if face == "top":
                pane = (u > 0.06) & (u < 0.94) & (v > 0.08)
                bars = np.abs(u - 0.5) < 0.04
            elif face == "front":
                pane = (v < 0.7) & (u > 0.05) & (u < 0.95)
                bars = (np.abs(u - 0.5) < 0.05) | (np.abs(v - 0.35) < 0.04)
            else:
                pane = (v < 0.55) & (u > 0.08) & (u < 0.92)
                bars = np.abs(u - 0.5) < 0.05
            c = np.where((pane & ~bars)[..., None], glass, c)
        return rgba(c)
    if mat == "engine":
        grille = (face in ("left", "right")) & (v > 0.3) & (v < 0.8) & ((np.floor(u * 24) % 2) == 0)
        return rgba(np.where(grille[..., None], col(30, 30, 26), hull))
    if mat == "exhaust":
        soot = mix(col(46, 42, 38), col(16, 14, 14), fbm(pos, 2, 804))
        if face == "back":
            return rgba(col(10, 10, 10) * np.ones_like(soot))
        return rgba(soot)
    if mat in ("fin", "stabilizer"):
        c = hull
        if mat == "fin" and face in ("left", "right"):
            band = (v > 0.1) & (v < 0.2)
            c = np.where(band[..., None], col(150, 150, 132), c)
        return rgba(c)
    if mat in ("skid", "strut"):
        return rgba(mix(col(52, 54, 44), col(30, 30, 26), fbm(pos, 3, 805)))
    if mat == "hub":
        return rgba(mix(col(60, 60, 58), col(36, 36, 34), fbm(pos, 1.5, 806)))
    if mat in ("rotor_blade", "blade"):
        c = mix(col(40, 40, 38), col(24, 24, 22), fbm(pos, 4, 807))
        # Yellow tips so you can see them spin.
        tip = np.abs(pos[..., 0]) > 58 if mat == "rotor_blade" else (np.abs(pos[..., 1] + 5) > 7.5) | (np.abs(pos[..., 2] - 56) > 7.5)
        c = np.where(tip[..., None], col(200, 170, 40), c)
        return rgba(c)
    return None


def main():
    ps = parts()
    tex_w = 320
    tex_h = g.pack(ps, tex_w, {})
    tex_h = int(math.ceil(tex_h / 16.0) * 16)
    model = g.to_json(ps, tex_w, tex_h)
    path = os.path.join(ASSETS, "models/entity/helicopter.json")
    with open(path, "w") as f:
        json.dump(model, f, indent=1)
    g.ASSETS = ASSETS
    g.paint(ps, tex_w, tex_h, painter, os.path.join(ASSETS, "textures/entity/helicopter.png"))
    print("helicopter texture", tex_w, "x", tex_h, "units")


if __name__ == "__main__":
    main()
