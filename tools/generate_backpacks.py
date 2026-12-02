#!/usr/bin/env python3
"""Builds the backpacks' looks, one survivor's rucksack in five tiers:
  - the worn model (assets/deadwake/models/entity/backpack.json): a pack with a top lid, a front
    zip pocket, a mesh side pocket, a felt-covered canteen and a rolled bedroll strapped on top,
    plus the harness over the shoulders, split so the game can grow the pack without the straps;
  - its texture for each tier (textures/entity/backpack/<tier>.png): leather is a worn brown hide
    daypack with brass buckles; iron an olive drab canvas pack with steel-riveted trim; gold a tan
    canvas pack with gold trim; diamond a teal ripstop pack with diamond-blue trim; netherite a black
    ripstop pack with netherite trim and dark red stitching;
  - the 3D item model held in the hand or lying on the ground, from the same boxes and texture;
  - a 16x16 inventory icon for each tier, and the back slot's frame and empty-slot icon.

    python3 tools/generate_backpacks.py [repo root]
"""
import json
import math
import os
import shutil
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_zombie_models as g  # noqa: E402
from generate_zombie_models import Cube, Part, col, fbm, mix, rgba, vnoise  # noqa: E402

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
ASSETS = os.path.join(ROOT, "src/main/resources/assets/deadwake")

TIERS = {
    "leather": dict(canvas=(128, 84, 50), dark=(92, 60, 36), weave="leather", trim=(74, 46, 28), metal=(200, 164, 84),
                    roll=(86, 104, 62), webbing=(58, 42, 28), stitch=(210, 184, 140), rivets=False),
    "iron": dict(canvas=(92, 98, 64), dark=(64, 68, 44), weave="canvas", trim=(150, 152, 156), metal=(218, 220, 224),
                 roll=(120, 116, 106), webbing=(46, 48, 42), stitch=(168, 166, 132), rivets=True),
    "gold": dict(canvas=(168, 144, 100), dark=(128, 106, 70), weave="canvas", trim=(228, 186, 62), metal=(252, 228, 120),
                 roll=(126, 44, 38), webbing=(84, 64, 40), stitch=(240, 220, 170), rivets=False),
    "diamond": dict(canvas=(38, 92, 100), dark=(24, 62, 70), weave="ripstop", trim=(62, 174, 168), metal=(170, 232, 228),
                    roll=(58, 60, 70), webbing=(22, 34, 40), stitch=(120, 230, 224), rivets=False),
    "netherite": dict(canvas=(54, 50, 52), dark=(34, 31, 33), weave="ripstop", trim=(86, 78, 82), metal=(156, 102, 78),
                      roll=(106, 34, 30), webbing=(22, 20, 22), stitch=(156, 52, 44), rivets=True),
}
ORDER = ["leather", "iron", "gold", "diamond", "netherite"]


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA").save(path)


# ------------------------------------------------------------------ geometry
# Model units in the player's body space: x to the player's left, y down from the shoulders, z out of
# the back (the body's back face is at z = 2). Sizes are multiples of half a unit so every box lands
# on whole texture pixels (2 per unit).

def pack_part():
    return Part("pack", (0, 0, 0), [
        Cube((-4.0, 1.0, 2.05), (8, 10, 4.5), "pack"),
        Cube((-4.25, 0.25, 1.9), (8.5, 3.5, 5.0), "lid"),
        Cube((-3.0, 5.5, 6.45), (6, 4.5, 1.5), "pocket"),
        Cube((-5.25, 4.5, 2.75), (1.5, 5.5, 3.0), "side"),
        Cube((3.9, 5.0, 3.0), (1.5, 4.0, 2.5), "canteen"),
        Cube((4.15, 4.5, 3.75), (1.0, 0.5, 1.0), "cap"),
        Cube((-5.0, -2.5, 3.0), (10, 3, 3), "roll"),
        Cube((-3.0, -2.75, 2.75), (1.0, 3.5, 3.5), "band"),
        Cube((2.0, -2.75, 2.75), (1.0, 3.5, 3.5), "band"),
    ])


def harness_part():
    return Part("harness", (0, 0, 0), [
        Cube((-3.5, -0.5, -2.25), (1.5, 0.5, 4.5), "strap"),
        Cube((2.0, -0.5, -2.25), (1.5, 0.5, 4.5), "strap"),
        Cube((-3.5, 0.0, -2.5), (1.5, 7.0, 0.5), "front_strap"),
        Cube((2.0, 0.0, -2.5), (1.5, 7.0, 0.5), "front_strap"),
    ])


def pack_uvs(parts, tex_w):
    """Shelf-packs the box-UV footprints on whole units (the game reads the UV origin as integers)."""
    cubes = []

    def walk(p):
        cubes.extend(p.cubes)
        for ch in p.children:
            walk(ch)
    for p in parts:
        walk(p)
    x = y = row = 0
    for c in sorted(cubes, key=lambda c: -(c.size[2] + c.size[1])):
        w, h, d = c.size
        fw, fh = int(math.ceil(2 * (w + d))), int(math.ceil(d + h))
        if x + fw > tex_w:
            x, y, row = 0, y + row, 0
        c.uv = (x, y)
        x += fw
        row = max(row, fh)
    return y + row


# ------------------------------------------------------------------ materials

def fabric(t, pos, normal, base=None):
    """The pack's cloth (or hide, for leather) at these points."""
    base = col(*(base or t["canvas"]))
    ax = [k for k in range(3) if normal[k] == 0]
    a, b = pos[..., ax[0]], pos[..., ax[1]]
    if t["weave"] == "leather":
        c = mix(base, col(*t["dark"]), (fbm(pos, 2.5, 41) - 0.4) * 1.6)
        crease = g.ridged(pos, 3.0, 43)
        c = mix(c, col(*t["dark"]) * 0.8, crease * 0.45)
        c = mix(c, base * 1.25, np.clip((fbm(pos, 1.2, 47) - 0.62) * 4, 0, 1) * 0.6)   # rubbed shiny spots
    elif t["weave"] == "ripstop":
        grid = (np.abs((a % 1.0) - 0.5) > 0.4) | (np.abs((b % 1.0) - 0.5) > 0.4)
        c = base * (0.92 + 0.12 * fbm(pos, 2.0, 51)[..., None])
        c = np.where(grid[..., None], c * 1.18, c)
    else:
        weave = ((np.floor(a * 4) + np.floor(b * 4)) % 2)[..., None]
        c = base * (0.9 + 0.08 * weave) * (0.9 + 0.16 * fbm(pos, 2.0, 61)[..., None])
    # Dirt and scuffs: this pack has been through a lot.
    c = g.grime(c, pos, 71, 0.35)
    c = mix(c, col(150, 140, 120), np.clip((fbm(pos, 0.7, 73) - 0.72) * 5, 0, 1) * 0.35)
    return c


def webbing(t, pos, along):
    """Nylon or leather strapping: lengthwise weave lines along axis `along`."""
    other = [k for k in range(3) if k != along]
    lines = np.sin(pos[..., other[0]] * 18 + pos[..., other[1]] * 18) * 0.06
    c = col(*t["webbing"]) * (0.95 + lines[..., None]) * (0.9 + 0.15 * vnoise(pos, 0.5, 81)[..., None])
    return c


def edge_dist(u, v, size_u, size_v):
    """Distance from each pixel to the face's nearest edge, in model units."""
    return np.minimum(np.minimum(u, 1 - u) * size_u, np.minimum(v, 1 - v) * size_v)


def face_dims(cube, face):
    w, h, d = cube.size
    return {"top": (w, d), "bottom": (w, d), "front": (w, h), "back": (w, h), "right": (d, h), "left": (d, h)}[face]


def seams(t, c, u, v, cube, face, trim=False):
    """Piped edges and a line of stitches just inside them."""
    su, sv = face_dims(cube, face)
    e = edge_dist(u, v, su, sv)
    if trim:
        band = e < 0.5
        tc = col(*t["trim"]) * (0.88 + 0.18 * vnoise(np.stack([u * su, v * sv, np.zeros_like(u)], -1), 0.4, 91)[..., None])
        c = np.where(band[..., None], tc, c)
        if t["rivets"]:
            along = np.where(np.minimum(u, 1 - u) * su < np.minimum(v, 1 - v) * sv, v * sv, u * su)
            rivet = band & (np.abs((along % 1.5) - 0.75) < 0.26) & (np.abs(e - 0.25) < 0.26)
            c = np.where(rivet[..., None], col(*t["metal"]), c)
        stitch_at = 0.75
    else:
        c = np.where((e < 0.25)[..., None], c * 0.72, c)
        stitch_at = 0.5
    along = np.where(np.minimum(u, 1 - u) * su < np.minimum(v, 1 - v) * sv, v * sv, u * su)
    stitch = (np.abs(e - stitch_at) < 0.26) & ((along * 2).astype(int) % 2 == 0)
    return np.where(stitch[..., None], mix(c, col(*t["stitch"]), np.full(u.shape, 0.4)), c)


def buckle(t, c, mask_outer, mask_inner):
    metal = col(*t["metal"])
    c = np.where(mask_outer[..., None], metal * 0.8, c)
    return np.where(mask_inner[..., None], metal, c)


def painter_for(t):
    def paint(ctx):
        mat, face, pos, u, v, normal, cube = ctx["mat"], ctx["face"], ctx["pos"], ctx["u"], ctx["v"], ctx["normal"], ctx["cube"]
        x, y, z = pos[..., 0], pos[..., 1], pos[..., 2]
        if mat == "pack":
            c = fabric(t, pos, normal)
            if face == "bottom":
                c = mix(c, col(*t["trim"]) * 0.7, np.full(u.shape, 0.7))          # reinforced base
            c = seams(t, c, u, v, cube, face)
            if face == "back":
                # Two straps from the lid down to the pocket, each with a buckle.
                for sx in (-2.1, 2.1):
                    s = (np.abs(x - sx) < 0.5) & (y < 6.0)
                    c = np.where(s[..., None], webbing(t, pos, 1), c)
                    c = buckle(t, c, s & (np.abs(y - 4.6) < 0.5), s & (np.abs(y - 4.6) < 0.25) & (np.abs(x - sx) < 0.25))
                # A strip of reinforced trim along the bottom.
                c = np.where((y > 10.0)[..., None], col(*t["trim"]) * 0.85, c)
            if face in ("left", "right"):
                s = np.abs(y - 3.0) < 0.4                                         # compression strap
                c = np.where(s[..., None], webbing(t, pos, 2), c)
                c = buckle(t, c, s & (np.abs(z - 4.3) < 0.45), s & (np.abs(z - 4.3) < 0.2))
            return rgba(c)
        if mat == "lid":
            c = fabric(t, pos, normal, t["dark"])
            c = seams(t, c, u, v, cube, face, trim=True)
            if face == "back":
                for sx in (-2.1, 2.1):
                    s = (np.abs(x - sx) < 0.5) & (y > 1.0)
                    c = np.where(s[..., None], webbing(t, pos, 1), c)
            if face == "top":
                # A sewn-on patch: the tier's colour on the lid.
                patch = (np.abs(x) < 1.6) & (np.abs(z - 4.4) < 1.0)
                c = np.where(patch[..., None], mix(col(*t["trim"]), col(*t["stitch"]), np.full(u.shape, 0.25)), c)
                c = np.where((patch & ((np.abs(np.abs(x) - 1.35) < 0.25) | (np.abs(np.abs(z - 4.4) - 0.75) < 0.25)))[..., None],
                             col(*t["stitch"]), c)
            return rgba(c)
        if mat == "pocket":
            c = fabric(t, pos, normal)
            c = seams(t, c, u, v, cube, face)
            if face == "back":
                zip_line = np.abs(y - 6.2) < 0.25
                c = np.where(zip_line[..., None], col(30, 30, 30), c)
                teeth = zip_line & ((x * 4).astype(int) % 2 == 0)
                c = np.where(teeth[..., None], col(*t["metal"]) * 0.85, c)
                pull = (np.abs(x - 1.6) < 0.25) & (y > 6.0) & (y < 7.2)
                c = np.where(pull[..., None], col(*t["metal"]), c)
                # A reflective strip across the lower pocket.
                strip = np.abs(y - 8.6) < 0.25
                c = np.where(strip[..., None], mix(c, col(220, 220, 210), np.full(u.shape, 0.6)), c)
            return rgba(c)
        if mat == "side":
            c = fabric(t, pos, normal) * 0.85
            mesh = ((np.floor(y * 2) + np.floor(z * 2)) % 2 == 0)
            if face in ("right", "back", "front"):
                c = np.where(mesh[..., None], c * 0.7, c)
            top_band = y < 5.0
            c = np.where(top_band[..., None], webbing(t, pos, 2), c)
            return rgba(seams(t, c, u, v, cube, face))
        if mat == "canteen":
            felt = col(86, 92, 60) * (0.85 + 0.25 * fbm(pos, 1.0, 101)[..., None])
            c = np.where((np.abs(y - 7.0) < 0.2)[..., None], felt * 0.7, felt)    # the cover's seam
            snap = (np.abs(y - 5.6) < 0.25) & (np.abs(z - 4.25) < 0.25)
            c = np.where(snap[..., None], col(*t["metal"]) * 0.9, c)
            return rgba(c)
        if mat == "cap":
            return rgba(np.broadcast_to(col(70, 72, 70), pos.shape[:-1] + (3,)) * (0.9 + 0.2 * vnoise(pos, 0.3, 111)[..., None]))
        if mat == "roll":
            base = col(*t["roll"])
            if face in ("left", "right"):
                # The rolled end: a spiral of layers.
                r = np.sqrt((y + 1.0) ** 2 + (z - 4.5) ** 2)
                ring = 0.5 + 0.5 * np.sin(r * 7.5 + np.arctan2(y + 1.0, z - 4.5) * 0.6)
                c = mix(base * 0.6, base * 1.1, ring)
                c = np.where((r > 1.45)[..., None], base * 0.5, c)
            else:
                c = base * (0.88 + 0.18 * fbm(pos, 1.0, 121)[..., None])
                c = np.where((np.abs(((z if face in ("top", "bottom") else y) * 2) % 1.5 - 0.75) < 0.12)[..., None], c * 0.82, c)
            return rgba(g.grime(c, pos, 123, 0.25))
        if mat == "band":
            c = webbing(t, pos, 0)
            return rgba(buckle(t, c, (face == "back") & (np.abs(y + 1.0) < 0.5), (face == "back") & (np.abs(y + 1.0) < 0.25)))
        if mat in ("strap", "front_strap"):
            c = webbing(t, pos, 2 if mat == "strap" else 1)
            c = np.where((edge_dist(u, v, *face_dims(cube, face)) < 0.2)[..., None], c * 0.75, c)
            if mat == "front_strap" and face == "front":
                c = buckle(t, c, np.abs(y - 3.5) < 0.5, np.abs(y - 3.5) < 0.25)     # sternum clip
            return rgba(c)
        return rgba(np.broadcast_to(col(255, 0, 255), pos.shape[:-1] + (3,)))
    return paint


# ------------------------------------------------------------------ the 3D item model

def item_elements(part, tex_w, tex_h):
    """Block-model boxes for the pack's cubes, textured from the same image as the worn pack.
    The pack's outside (the model's back) faces south; x is mirrored so it reads the same way."""
    su, sv = 16.0 / tex_w, 16.0 / tex_h

    def rect(r, flip_u=False, flip_v=False):
        u0, v0, w, h = r
        a = [u0 * su, v0 * sv, (u0 + w) * su, (v0 + h) * sv]
        if flip_u:
            a[0], a[2] = a[2], a[0]
        if flip_v:
            a[1], a[3] = a[3], a[1]
        return [round(k, 4) for k in a]

    out = []
    for c in part.cubes:
        (fx, fy, fz), (w, h, d) = c.frm, c.size
        u, v = c.uv
        x0, x1 = 8 - (fx + w), 8 - fx
        y0, y1 = 13 - (fy + h), 13 - fy
        z0, z1 = fz + 2.0, fz + d + 2.0
        faces = {
            "up": {"uv": rect((u + d, v, w, d), True, True)},
            "down": {"uv": rect((u + d + w, v, w, d), True, False)},
            "east": {"uv": rect((u, v + d, d, h))},
            "north": {"uv": rect((u + d, v + d, w, h))},
            "west": {"uv": rect((u + d + w, v + d, d, h))},
            "south": {"uv": rect((u + 2 * d + w, v + d, w, h))},
        }
        for f in faces.values():
            f["texture"] = "#pack"
        out.append({"from": [round(x0, 3), round(y0, 3), round(z0, 3)], "to": [round(x1, 3), round(y1, 3), round(z1, 3)], "faces": faces})
    return out


def display():
    return {
        # Carried by the top handle: upright along the arm, hanging below the hand, its outside turned away from the leg.
        "thirdperson_righthand": {"rotation": [90, 90, 0], "translation": [0, 1, -4.5], "scale": [0.55] * 3},
        "thirdperson_lefthand": {"rotation": [90, -90, 0], "translation": [0, 1, -4.5], "scale": [0.55] * 3},
        "firstperson_righthand": {"rotation": [0, 225, 0], "translation": [-1, 4, 0], "scale": [0.45] * 3},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [-1, 4, 0], "scale": [0.45] * 3},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5] * 3},
        "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.9] * 3},
        "head": {"rotation": [0, 0, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
    }


# ------------------------------------------------------------------ the inventory icons

ICON = [
    "................",
    ".oooooooooooooo.",
    "orrRrrRrrRrrRrro",
    "oRRRRRRRRRRRRRRo",
    ".oooooooooooooo.",
    "..offsffffsffo..",
    "..offsffffsffo..",
    "..oFFsFFFFsFFo..",
    "..ohbkbbbbkbBo..",
    "oPohbsbbbbsbBoPo",
    "oPohPPPPPPPPBoPo",
    "oPohpppkkpppBoPo",
    "oPohppppppppBoPo",
    ".ooBPPPPPPPPBoo.",
    "..oBBBBBBBBBBo..",
    "...oooooooooo...",
]


def icon_palette(t):
    canvas, dark, trim = col(*t["canvas"]), col(*t["dark"]), col(*t["trim"])
    return {
        "o": dark * 0.45, "b": canvas, "B": canvas * 0.78, "h": canvas * 1.18,
        "f": mix(dark, trim, np.array(0.35)), "F": mix(dark, trim, np.array(0.35)) * 0.78,
        "s": col(*t["webbing"]), "k": col(*t["metal"]),
        "p": canvas * 0.94, "P": canvas * 0.74,
        "r": col(*t["roll"]), "R": col(*t["roll"]) * 0.72,
    }


def icon(t, seed):
    pal = icon_palette(t)
    rng = np.random.default_rng(seed)
    img = np.zeros((16, 16, 4))
    for y, row in enumerate(ICON):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            c = pal[ch] * (0.95 + 0.1 * rng.random()) if ch not in "ok" else pal[ch]
            img[y, x, :3] = c
            img[y, x, 3] = 255
    return img


def slot_frame():
    img = np.zeros((18, 18, 4))
    img[..., :3] = 139
    img[..., 3] = 255
    img[0, :17, :3] = 55
    img[:17, 0, :3] = 55
    img[17, 1:, :3] = 255
    img[1:, 17, :3] = 255
    return img


def empty_icon():
    """The faint backpack shape shown in the empty back slot, like vanilla's empty armour slots."""
    img = np.zeros((16, 16, 4))
    for y, row in enumerate(ICON):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            edge = ch == "o"
            img[y, x, :3] = 255 if edge else 220
            img[y, x, 3] = 110 if edge else 46
    return img


# ------------------------------------------------------------------ main

def main():
    pack, harness = pack_part(), harness_part()
    tex_w = 64
    tex_h = pack_uvs([pack, harness], tex_w)
    tex_h = max(tex_w, int(math.ceil(tex_h / 16.0) * 16))
    model = g.to_json([pack, harness], tex_w, tex_h)
    os.makedirs(os.path.join(ASSETS, "models/entity"), exist_ok=True)
    with open(os.path.join(ASSETS, "models/entity/backpack.json"), "w") as f:
        json.dump(model, f, indent=1)

    elements = item_elements(pack, tex_w, tex_h)
    base_model = {"textures": {"particle": "#pack"}, "elements": elements, "display": display()}
    with open(os.path.join(ASSETS, "models/item/backpack_3d.json"), "w") as f:
        json.dump(base_model, f, indent=1)

    for i, name in enumerate(ORDER):
        t = TIERS[name]
        tex = os.path.join(ASSETS, "textures/entity/backpack/%s.png" % name)
        g.paint([pack, harness], tex_w, tex_h, painter_for(t), tex)
        held = os.path.join(ASSETS, "textures/item/backpack/%s.png" % name)
        os.makedirs(os.path.dirname(held), exist_ok=True)
        shutil.copyfile(tex, held)
        save(icon(t, 900 + i), os.path.join(ASSETS, "textures/item/%s_backpack.png" % name))
        with open(os.path.join(ASSETS, "models/item/%s_backpack.json" % name), "w") as f:
            json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "deadwake:item/%s_backpack" % name}}, f, indent=2)
        with open(os.path.join(ASSETS, "models/item/%s_backpack_3d.json" % name), "w") as f:
            json.dump({"parent": "deadwake:item/backpack_3d", "textures": {"pack": "deadwake:item/backpack/%s" % name}}, f, indent=2)
        item = {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
                          "cases": [{"when": ["gui"], "model": {"type": "minecraft:model", "model": "deadwake:item/%s_backpack" % name}}],
                          "fallback": {"type": "minecraft:model", "model": "deadwake:item/%s_backpack_3d" % name}}}
        with open(os.path.join(ASSETS, "items/%s_backpack.json" % name), "w") as f:
            json.dump(item, f, indent=2)
            f.write("\n")

    save(slot_frame(), os.path.join(ASSETS, "textures/gui/sprites/container/back_slot.png"))
    save(empty_icon(), os.path.join(ASSETS, "textures/gui/sprites/container/slot/backpack.png"))
    print("backpack models, textures and icons written (texture %dx%d units)" % (tex_w, tex_h))


if __name__ == "__main__":
    main()
