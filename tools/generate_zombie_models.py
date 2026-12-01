"""Builds Deadwake's crawler, runner and sburg: their geometry and their skins.

For each kind it writes
  assets/deadwake/models/entity/<kind>.json      parts, pivots and cubes, with packed box UVs
  assets/deadwake/textures/entity/<kind>/*.png   the skin, three levels of blood, the stumps left
                                                 by a lost head or arm, and (sburg) a glow layer
The game builds the models from the JSON, so the geometry and the painting always line up.

Textures are painted at twice Minecraft's usual density (2 pixels per model unit) for a grittier,
more detailed look. Everything is procedural: 3D noise evaluated at each pixel's position on the
body, so patterns run on across the edges of the boxes. The look is the rotting, ordinary-clothes
infected of modern zombie drama, in Deadwake's own designs.

Run from the repository root:  python3 tools/generate_zombie_models.py .
Needs numpy and Pillow.
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
ASSETS = os.path.join(ROOT, "src/main/resources/assets/deadwake")
S = 2  # pixels per model unit


# ------------------------------------------------------------------ noise

def _hash(ix, iy, iz, seed):
    h = (ix * 374761393 + iy * 668265263 + iz * 2147483647 + seed * 144665) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def vnoise(p, scale, seed):
    """Smooth value noise in 3D, p is (..., 3)."""
    q = p / scale
    i = np.floor(q).astype(np.int64)
    f = q - i
    f = f * f * (3 - 2 * f)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                h = _hash(i[..., 0] + dx, i[..., 1] + dy, i[..., 2] + dz, seed)
                w = (f[..., 0] if dx else 1 - f[..., 0]) * (f[..., 1] if dy else 1 - f[..., 1]) * (f[..., 2] if dz else 1 - f[..., 2])
                out = out + h * w
    return out


def fbm(p, scale, seed, octaves=4):
    total, amp, norm = 0, 1.0, 0
    for o in range(octaves):
        total = total + vnoise(p, scale / (2 ** o), seed + o * 17) * amp
        norm += amp
        amp *= 0.5
    return total / norm


def ridged(p, scale, seed):
    """Thin dark lines (veins, cracks): 1 on a line, 0 away from it."""
    n = fbm(p, scale, seed, 3)
    return np.clip(1 - np.abs(n - 0.5) * 14, 0, 1)


def cells(p, scale, seed):
    """Distance to the edge between Voronoi cells (0 on an edge): cracked, stretched skin."""
    q = p / scale
    i = np.floor(q).astype(np.int64)
    d1 = np.full(q.shape[:-1], 9.0)
    d2 = np.full(q.shape[:-1], 9.0)
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                c = i + np.array([dx, dy, dz])
                jitter = np.stack([_hash(c[..., 0], c[..., 1], c[..., 2], seed + k) for k in range(3)], -1)
                d = np.linalg.norm(c + jitter - q, axis=-1)
                d2 = np.where(d < d1, d1, np.minimum(d2, d))
                d1 = np.minimum(d1, d)
    return d2 - d1


def mix(a, b, t):
    t = np.clip(t, 0, 1)[..., None]
    return a * (1 - t) + b * t


def col(*rgb):
    return np.array(rgb, dtype=float)


# ------------------------------------------------------------------ geometry

class Cube:
    def __init__(self, frm, size, mat, inflate=0.0, name=""):
        self.frm, self.size, self.mat, self.inflate, self.name = frm, size, mat, inflate, name
        self.uv = None


class Part:
    def __init__(self, name, pivot, cubes=(), children=(), rot=(0, 0, 0)):
        self.name, self.pivot, self.cubes, self.children, self.rot = name, pivot, list(cubes), list(children), rot


def pack(parts, tex_w, fixed):
    """Shelf-packs every cube's box-UV footprint. `fixed` pins some cubes (the head at 0,0)."""
    all_cubes = []

    def walk(p):
        for c in p.cubes:
            all_cubes.append(c)
        for ch in p.children:
            walk(ch)
    for p in parts:
        walk(p)
    used = []
    for c in all_cubes:
        if c.name in fixed:
            c.uv = fixed[c.name]
            w, h, d = c.size
            used.append((c.uv[0], c.uv[1], 2 * (w + d), d + h))
    x = y = row = 0
    for c in sorted([c for c in all_cubes if c.uv is None], key=lambda c: -(c.size[2] + c.size[1])):
        w, h, d = c.size
        fw, fh = 2 * (w + d), d + h
        while True:
            if x + fw > tex_w:
                x, y, row = 0, y + max(row, 1), 0
            clash = [u for u in used if x < u[0] + u[2] and u[0] < x + fw and y < u[1] + u[3] and u[1] < y + fh]
            if not clash:
                break
            x = max(u[0] + u[2] for u in clash)
        c.uv = (x, y)
        used.append((x, y, fw, fh))
        x += fw
        row = max(row, fh)
    height = max(u[1] + u[3] for u in used)
    return height


def to_json(parts, tex_w, tex_h):
    def part(p):
        return {
            "pivot": list(p.pivot),
            "rotation": list(p.rot),
            "cubes": [{"uv": list(c.uv), "from": list(c.frm), "size": list(c.size), "inflate": c.inflate} for c in p.cubes],
            "children": {ch.name: part(ch) for ch in p.children},
        }
    return {"texture_size": [tex_w, tex_h], "parts": {p.name: part(p) for p in parts}}


# ------------------------------------------------------------------ face sampling

FACES = ("top", "bottom", "right", "front", "left", "back")


def face_pixels(cube, origin):
    """For every face: its pixel rectangle in the texture and each pixel's 3D model position,
    plus coordinates across the face (0..1) and the face's outward normal."""
    (fx, fy, fz), (w, h, d) = cube.frm, cube.size
    x0, y0, z0 = fx + origin[0], fy + origin[1], fz + origin[2]
    x1, y1, z1 = x0 + w, y0 + h, z0 + d
    u, v = cube.uv
    out = {}

    def grid(cols, rows):
        i = (np.arange(cols * S) + 0.5) / S
        j = (np.arange(rows * S) + 0.5) / S
        return np.meshgrid(i, j)

    # (texture rect in units, position function of (i, j), normal)
    specs = {
        "top": ((u + d, v, w, d), lambda i, j: (x0 + i, np.full_like(i, y0), z1 - j), (0, -1, 0)),
        "bottom": ((u + d + w, v, w, d), lambda i, j: (x0 + i, np.full_like(i, y1), z1 - j), (0, 1, 0)),
        "right": ((u, v + d, d, h), lambda i, j: (np.full_like(i, x0), y0 + j, z1 - i), (-1, 0, 0)),
        "front": ((u + d, v + d, w, h), lambda i, j: (x0 + i, y0 + j, np.full_like(i, z0)), (0, 0, -1)),
        "left": ((u + d + w, v + d, d, h), lambda i, j: (np.full_like(i, x1), y0 + j, z0 + i), (1, 0, 0)),
        "back": ((u + 2 * d + w, v + d, w, h), lambda i, j: (x1 - i, y0 + j, np.full_like(i, z1)), (0, 0, 1)),
    }
    for name, (rect, fn, normal) in specs.items():
        cols, rows = rect[2], rect[3]
        if cols <= 0 or rows <= 0:
            continue
        i, j = grid(cols, rows)
        px, py, pz = fn(i, j)
        pos = np.stack([px, py, pz], -1)
        fu = i / cols
        fv = j / rows
        out[name] = (rect, pos, fu, fv, np.array(normal, dtype=float))
    return out


class Canvas:
    def __init__(self, w, h):
        self.img = np.zeros((h * S, w * S, 4))

    def put(self, rect, rgba):
        x, y = int(round(rect[0] * S)), int(round(rect[1] * S))
        hh, ww = rgba.shape[:2]
        self.img[y:y + hh, x:x + ww] = rgba

    def save(self, path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        Image.fromarray(np.clip(self.img, 0, 255).astype(np.uint8), "RGBA").save(path)


def paint(parts, tex_w, tex_h, painter, path):
    """Paints every face of every cube with painter(ctx) -> RGBA array."""
    canvas = Canvas(tex_w, tex_h)

    def walk(p, origin, chain):
        o = (origin[0] + p.pivot[0], origin[1] + p.pivot[1], origin[2] + p.pivot[2])
        for c in p.cubes:
            for face, (rect, pos, fu, fv, normal) in face_pixels(c, o).items():
                ctx = {"part": p.name, "chain": chain + [p.name], "cube": c, "mat": c.mat, "face": face,
                       "pos": pos, "u": fu, "v": fv, "normal": normal, "size": c.size}
                rgba = painter(ctx)
                if rgba is not None:
                    canvas.put(rect, rgba)
        for ch in p.children:
            walk(ch, o, chain + [p.name])
    for p in parts:
        walk(p, (0, 0, 0), [])
    canvas.save(path)


def rgba(rgb, alpha=255.0):
    a = np.broadcast_to(np.asarray(alpha, dtype=float), rgb.shape[:-1])
    return np.concatenate([rgb, a[..., None]], -1)


# ------------------------------------------------------------------ materials

def skin(pos, palette, seed, rot=0.5):
    """Dead skin: a mottled base, bruising, rot, dark veins and grime."""
    base, dark, rotten, vein = palette
    n = fbm(pos, 3.0, seed)
    c = mix(base, dark, (n - 0.35) * 2.2)
    c = mix(c, rotten, (fbm(pos, 5.0, seed + 5) - 0.58) * 5 * rot)
    c = mix(c, vein, ridged(pos, 7.0, seed + 9) * 0.55)
    # Fine pores and speckle.
    c = c * (0.9 + 0.2 * vnoise(pos, 0.35, seed + 21)[..., None])
    return c


def wound(c, pos, seed, amount=0.5, scale=2.0):
    """Open sores: raw red centres with dark, dried edges."""
    n = fbm(pos, scale, seed, 3)
    t = (n - (1 - amount * 0.45)) * 9
    edge = np.clip(t, 0, 1) * (1 - np.clip(t - 1.2, 0, 1))
    c = mix(c, col(58, 14, 12), edge)
    return mix(c, col(120, 22, 20) * (0.8 + 0.4 * vnoise(pos, 0.4, seed + 3)[..., None]), np.clip(t - 1.2, 0, 1))


def dried_blood(c, pos, seed, amount, drip=True):
    """Dried blood: dark brown-red stains, running downwards when drip is set."""
    p = pos.copy()
    if drip:
        p[..., 1] = p[..., 1] * 0.25  # stretched vertically: drips and runs
    n = fbm(p, 2.6, seed, 4)
    t = np.clip((n - (1 - amount)) * 6, 0, 1)
    shade = col(66, 10, 8) * (0.75 + 0.5 * vnoise(pos, 0.6, seed + 1)[..., None])
    return mix(c, shade, t * 0.9)


def grime(c, pos, seed, amount=0.4):
    n = fbm(pos, 4.0, seed, 3)
    return mix(c, col(58, 50, 40), np.clip((n - 0.45) * 2, 0, 1) * amount)


def plaid(pos, normal, seed, colours=((96, 26, 24), (44, 30, 28), (130, 112, 86))):
    """A faded flannel check, following whichever two axes the face spans."""
    ax = [k for k in range(3) if normal[k] == 0]
    a, b = pos[..., ax[0]], pos[..., ax[1]]
    red, dark, light = (col(*c) for c in colours)
    stripes_a = (np.floor(a * 1.0) % 3 == 0)
    stripes_b = (np.floor(b * 1.0) % 3 == 0)
    c = np.where((stripes_a & stripes_b)[..., None], dark, np.where((stripes_a | stripes_b)[..., None], mix(red, dark, np.full(a.shape, 0.5)), red))
    thin = (np.abs((a * 2) % 3 - 1.5) < 0.12) | (np.abs((b * 2) % 3 - 1.5) < 0.12)
    c = np.where(thin[..., None], mix(c, light, np.full(a.shape, 0.4)), c)
    c = c * (0.8 + 0.3 * fbm(pos, 1.2, seed, 2)[..., None])
    return mix(c, col(90, 84, 74), fbm(pos, 5, seed + 4) * 0.45)


def denim(pos, seed, tint=(58, 66, 82)):
    diag = (pos[..., 0] + pos[..., 1] * 1.0 + pos[..., 2]) * 3.0
    c = col(*tint) * (0.88 + 0.12 * np.sin(diag * math.pi)[..., None])
    c = c * (0.85 + 0.3 * fbm(pos, 1.5, seed)[..., None])
    return mix(c, col(118, 124, 130), np.clip((fbm(pos, 3, seed + 3) - 0.6) * 3, 0, 1))  # worn, faded patches


def knit(pos, seed, tint=(46, 46, 50)):
    c = col(*tint) * (0.85 + 0.3 * vnoise(pos, 0.3, seed)[..., None])
    return c * (0.85 + 0.25 * fbm(pos, 2.0, seed + 1)[..., None])


def tears(pos, seed, amount):
    """True where cloth is torn away."""
    return fbm(pos, 2.2, seed, 4) > 1 - amount


def ribs(pos, normal):
    """Bare ribs between strips of torn skin (sides and front of a torso)."""
    y = pos[..., 1]
    rib = (np.abs((y % 1.6) - 0.8) < 0.32)
    return rib


# ------------------------------------------------------------------ faces

def paint_face(c, u, v, kind, seed):
    """Eyes, nose and mouth on the front of a head (u, v across the face, 0..1)."""
    out = c.copy()
    # Sunken, bruised eye sockets.
    for ex in (0.30, 0.70):
        d = np.sqrt(((u - ex) / 0.13) ** 2 + ((v - 0.47) / 0.085) ** 2)
        out = mix(out, col(40, 30, 32), np.clip(1.6 - d, 0, 1) * 0.85)
        if kind == "runner":
            # Bloodshot, staring.
            eye = np.sqrt(((u - ex) / 0.07) ** 2 + ((v - 0.48) / 0.045) ** 2) < 1
            out = np.where(eye[..., None], col(196, 170, 150), out)
            iris = np.sqrt(((u - ex) / 0.03) ** 2 + ((v - 0.48) / 0.035) ** 2) < 1
            out = np.where(iris[..., None], col(150, 28, 24), out)
        elif kind == "crawler":
            # Clouded, milky eyes deep in the sockets.
            eye = np.sqrt(((u - ex) / 0.055) ** 2 + ((v - 0.48) / 0.04) ** 2) < 1
            out = np.where(eye[..., None], col(176, 182, 170), out)
        else:
            # Tiny eyes squeezed shut in swollen flesh.
            slit = (np.abs(v - 0.49) < 0.02) & (np.abs(u - ex) < 0.07)
            out = np.where(slit[..., None], col(30, 14, 10), out)
    # Nose: the crawler's has rotted away.
    if kind == "crawler":
        hole = (np.abs(u - 0.5) < 0.06) & (v > 0.56) & (v < 0.66)
        out = np.where(hole[..., None], col(26, 12, 10), out)
    else:
        nose = (np.abs(u - 0.5) < 0.07) & (v > 0.55) & (v < 0.68)
        out = np.where(nose[..., None], out * 0.82, out)
    # Mouth.
    if kind == "crawler":
        # Lips gone: a full set of teeth, gaps and black gums.
        m = (np.abs(u - 0.5) < 0.3) & (v > 0.72) & (v < 0.9)
        out = np.where(m[..., None], col(36, 14, 12), out)
        teeth = m & (np.abs(v - 0.81) < 0.06) & ((np.floor(u * 16) % 2) == 0)
        out = np.where(teeth[..., None], col(196, 180, 140), out)
    elif kind == "runner":
        m = (np.abs(u - 0.5) < 0.22) & (v > 0.74) & (v < 0.86)
        out = np.where(m[..., None], col(52, 10, 10), out)
        teeth = (np.abs(u - 0.5) < 0.2) & (np.abs(v - 0.755) < 0.02)
        out = np.where(teeth[..., None], col(200, 186, 160), out)
        # Blood running from the mouth down the chin.
        run = (np.abs(u - 0.43) < 0.05) & (v > 0.84)
        out = np.where(run[..., None], col(96, 12, 10), out)
    else:
        m = (np.abs(u - 0.5) < 0.3) & (v > 0.72) & (v < 0.92)
        out = np.where(m[..., None], col(46, 14, 8), out)
    return out


# ------------------------------------------------------------------ kinds

def runner_parts():
    head = Part("head", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "head", name="head")],
                [Part("hat", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "hair", 0.5, name="hat")])])
    body = Part("body", (0, 0, 0), [Cube((-4, 0, -2), (8, 12, 4), "hoodie")],
                [Part("hood", (0, 0, 0), [Cube((-4, -1.5, 1), (8, 2, 3), "hood")])])
    rarm = Part("right_arm", (-5, 2, 0), [Cube((-2, -2, -2), (3, 12, 4), "arm")])
    larm = Part("left_arm", (5, 2, 0), [Cube((-1, -2, -2), (3, 12, 4), "arm")])
    rleg = Part("right_leg", (-1.9, 12, 0), [Cube((-2, 0, -2), (4, 12, 4), "jeans")])
    lleg = Part("left_leg", (1.9, 12, 0), [Cube((-2, 0, -2), (4, 12, 4), "jeans")])
    return [head, body, rarm, larm, rleg, lleg]


def crawler_parts():
    head = Part("head", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "head", name="head")],
                [Part("hat", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "hair", 0.5, name="hat")]),
                 Part("jaw", (0, -1, 0), [Cube((-3, -0.5, -4.3), (6, 2, 5), "jaw")])])
    body = Part("body", (0, 0, 0), [Cube((-4, 0, -2), (8, 10, 4), "torso")],
                [Part("spine", (0, 10, 1), [Cube((-1, -0.5, -1), (2, 4, 2), "spine")]),
                 Part("gut", (-2, 10, -0.5), [Cube((-0.5, -0.5, -0.5), (1, 5, 1), "guts")]),
                 Part("gut2", (2.2, 10, 0), [Cube((-0.5, -0.5, -0.5), (1, 3, 1), "guts")]),
                 Part("rags", (0, 0, 0), [Cube((-4, 8.5, -2), (8, 3, 4), "rags", 0.35)])])
    rarm = Part("right_arm", (-5, 2, 0), [Cube((-2, -2, -1.5), (3, 12, 3), "arm")])
    larm = Part("left_arm", (5, 2, 0), [Cube((-1, -2, -1.5), (3, 12, 3), "arm")])
    rleg = Part("right_leg", (-1.9, 12, 0))
    lleg = Part("left_leg", (1.9, 12, 0))
    return [head, body, rarm, larm, rleg, lleg]


def sburg_parts():
    head = Part("head", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "head", name="head")],
                [Part("hat", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "boils", 0.5, name="hat")]),
                 Part("jowl", (0, 0, 0), [Cube((-4.5, -1.5, -4.6), (9, 3, 6), "fat")])])
    body = Part("body", (0, 0, 0), [Cube((-7, -1, -4.5), (14, 13, 9), "torso")],
                [Part("belly", (0, 7, -4.5), [Cube((-6, -4.5, -3), (12, 9, 3), "belly")]),
                 Part("hump", (0, 0, 0), [Cube((-5.5, -1, 4.5), (11, 7, 2), "back")]),
                 Part("neck", (0, 0, 0), [Cube((-5, -3, -3.5), (10, 3, 7), "fat")])])
    rarm = Part("right_arm", (-8.5, 1, 0), [Cube((-4, -2, -3), (5, 14, 6), "arm")])
    larm = Part("left_arm", (8.5, 1, 0), [Cube((-1, -2, -3), (5, 14, 6), "arm")])
    rleg = Part("right_leg", (-3.5, 12, 0), [Cube((-3, 0, -3), (6, 12, 6), "trousers")])
    lleg = Part("left_leg", (3.5, 12, 0), [Cube((-3, 0, -3), (6, 12, 6), "trousers")])
    return [head, body, rarm, larm, rleg, lleg]


def rotcap_parts():
    """Taken over by a fungus: the skull has split open and layered shelf-fungus plates fan out of
    the crown and the face; lumpy growths on a shoulder, the back and a forearm. Thin, wasted limbs."""
    plates = [
        Part("cap_crown_l", (-1.5, -8, 0), [Cube((-5.5, -0.5, -3.5), (5.5, 1, 7), "plate")], rot=(0, 0, -0.45)),
        Part("cap_crown_r", (1.5, -8, 0.5), [Cube((0, -0.5, -3), (5, 1, 6), "plate")], rot=(0.1, 0, 0.5)),
        Part("cap_crown_top", (0, -8.2, 1), [Cube((-2.5, -0.5, -2.5), (5, 1, 5), "plate")], rot=(-0.35, 0.3, 0)),
        Part("cap_face_l", (-1, -5.5, -4), [Cube((-4.5, -0.5, -3), (4.5, 1, 3.5), "plate")], rot=(0.3, 0.45, -0.25)),
        Part("cap_face_r", (1, -6, -4), [Cube((0, -0.5, -3), (4, 1, 3), "plate")], rot=(0.25, -0.5, 0.25)),
        Part("cap_face_low", (0, -3, -4), [Cube((-2.5, -0.5, -3), (5, 1, 3), "plate")], rot=(0.55, 0, 0.05)),
        Part("cap_back", (0, -5, 4), [Cube((-3, -2, -0.5), (6, 4, 2), "lump")]),
    ]
    head = Part("head", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "head", name="head")],
                [Part("hat", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "growth", 0.45, name="hat")])] + plates)
    body = Part("body", (0, 0, 0), [Cube((-4, 0, -2), (8, 12, 4), "shirt")],
                [Part("growth_shoulder", (-3, 0, 0), [Cube((-2, -1.5, -2), (4, 2.5, 3.5), "lump")]),
                 Part("growth_back", (1, 4, 2), [Cube((-2, -2, 0), (3.5, 4.5, 1.5), "lump")]),
                 Part("plate_back", (2, 3, 2), [Cube((0, -0.5, 0), (4, 1, 3), "plate")], rot=(0, 0, 0.6))])
    rarm = Part("right_arm", (-5, 2, 0), [Cube((-2, -2, -1.5), (3, 12, 3), "arm")])
    larm = Part("left_arm", (5, 2, 0), [Cube((-1, -2, -1.5), (3, 12, 3), "arm")],
                [Part("growth_arm", (1, 7, 0), [Cube((-0.5, -1.5, -2), (2, 3, 2.5), "lump")])])
    rleg = Part("right_leg", (-1.9, 12, 0), [Cube((-2, 0, -2), (4, 12, 4), "trousers")])
    lleg = Part("left_leg", (1.9, 12, 0), [Cube((-2, 0, -2), (4, 12, 4), "trousers")])
    return [head, body, rarm, larm, rleg, lleg]


ROTCAP_SKIN = (col(150, 150, 128), col(100, 102, 88), col(122, 130, 94), col(66, 58, 70))
FUNGUS = col(196, 168, 112)
FUNGUS_DARK = col(120, 84, 44)
GILLS = col(226, 204, 160)


def fungus(pos, seed):
    """Bumpy fungal flesh: beige and ochre, with darker pits."""
    c = mix(FUNGUS, FUNGUS_DARK, fbm(pos, 1.6, seed) * 0.9)
    pits = cells(pos, 1.2, seed + 3)
    c = mix(c, col(84, 58, 34), np.clip(0.35 - pits, 0, 1) * 2.2)
    return c * (0.88 + 0.22 * vnoise(pos, 0.3, seed + 7)[..., None])


def rotcap_painter(ctx):
    pos, face, mat = ctx["pos"], ctx["face"], ctx["mat"]
    s = skin(pos, ROTCAP_SKIN, 81, rot=0.8)
    if mat == "head":
        c = mix(s, fungus(pos, 83), np.clip((fbm(pos, 1.4, 85) - 0.55) * 4, 0, 1))
        if face == "front":
            u, v = ctx["u"], ctx["v"]
            # The face is split down the middle: the fissure is packed with pale gills.
            split = np.abs(u - 0.5 + 0.04 * np.sin(v * 9)) < 0.07 + 0.08 * (1 - v)
            gill = (np.floor(v * 22) % 2 == 0)
            c = np.where(split[..., None], np.where(gill[..., None], GILLS, FUNGUS_DARK), c)
            # Eyes long gone under growth; a slack, dark mouth with a few teeth.
            for ex in (0.28, 0.72):
                d = np.sqrt(((u - ex) / 0.12) ** 2 + ((v - 0.46) / 0.09) ** 2)
                c = mix(c, fungus(pos, 87), np.clip(1.3 - d, 0, 1))
            m = (np.abs(u - 0.5) < 0.26) & (v > 0.74) & (v < 0.93) & ~split
            c = np.where(m[..., None], col(34, 18, 14), c)
            teeth = m & (np.abs(v - 0.77) < 0.03) & (np.floor(u * 14) % 3 != 0)
            c = np.where(teeth[..., None], col(190, 176, 140), c)
        return rgba(dried_blood(c, pos, 89, 0.12))
    if mat == "growth":
        # Fungus creeping over the scalp, sides and back of the head (the face has its own).
        n = fbm(pos, 1.3, 91)
        cover = n > (0.62 if face != "front" else 0.9)
        if face == "top":
            cover = n > 0.35
        return rgba(fungus(pos, 93), np.where(cover, 255, 0))
    if mat == "plate":
        # Shelf fungus: banded brown and ochre on top with a pale rim, pale gills underneath.
        r = np.sqrt(pos[..., 0] ** 2 + pos[..., 2] ** 2)
        band = 0.5 + 0.5 * np.sin(r * 2.6 + fbm(pos, 1.0, 95) * 3)
        top = mix(col(148, 98, 52), col(206, 170, 108), band)
        top = mix(top, col(70, 46, 26), np.clip((fbm(pos, 2.0, 97) - 0.6) * 3, 0, 1))
        if face == "bottom":
            gills = (np.floor((np.arctan2(pos[..., 2], pos[..., 0]) + math.pi) * 9) % 2 == 0)
            return rgba(np.where(gills[..., None], GILLS, col(184, 160, 116)))
        if face in ("front", "back", "left", "right"):
            return rgba(mix(col(232, 214, 170), col(160, 124, 74), fbm(pos, 0.8, 99)))
        return rgba(top * (0.9 + 0.2 * vnoise(pos, 0.4, 101)[..., None]))
    if mat == "lump":
        return rgba(fungus(pos, 103))
    if mat == "shirt":
        # A torn grey work shirt, stained, with fungus bursting through.
        c = knit(pos, 105, tint=(92, 98, 104))
        c = dried_blood(c, pos, 107, 0.3)
        c = np.where(tears(pos, 109, 0.25)[..., None], mix(s, fungus(pos, 111), np.full(pos.shape[:-1], 0.6)), c)
        return rgba(grime(c, pos, 113, 0.5))
    if mat == "arm":
        y = pos[..., 1]
        sleeve = y < 4.0 + fbm(pos, 0.8, 115) * 2
        c = np.where(sleeve[..., None], knit(pos, 105, tint=(92, 98, 104)), s)
        streak = (fbm(pos * np.array([1.0, 0.25, 1.0]), 1.4, 117) > 0.62) & ~sleeve
        c = np.where(streak[..., None], fungus(pos, 119), c)
        hand = y > 11.5
        c = np.where(hand[..., None], dried_blood(s, pos, 121, 0.6), c)
        return rgba(grime(c, pos, 123))
    if mat == "trousers":
        y = pos[..., 1]
        c = knit(pos, 125, tint=(64, 66, 50)) * 1.05
        c = np.where(tears(pos, 127, 0.15)[..., None], s, c)
        boot = y > 21.0
        c = np.where(boot[..., None], col(42, 34, 28) * (0.85 + 0.3 * vnoise(pos, 0.4, 129)[..., None]), c)
        return rgba(grime(dried_blood(c, pos, 131, 0.15), pos, 133, 0.6))
    return None


def breacher_parts():
    """A hulking giant: a small head sunk between huge shoulders, a broad hunched body, long arms
    ending in heavy fists, bone plates along the back."""
    head = Part("head", (0, 0, 0), [Cube((-4, -8, -5), (8, 8, 8), "head", name="head")],
                [Part("hat", (0, 0, 0), [Cube((-4, -8, -5), (8, 8, 8), "brow", 0.5, name="hat")]),
                 Part("jaw", (0, 0, 0), [Cube((-3.5, -1, -5.6), (7, 3, 6), "jaw")])])
    body = Part("body", (0, 0, 0), [Cube((-8, -2, -5), (16, 14, 10), "muscle")],
                [Part("traps", (0, 0, 0), [Cube((-7, -5, -3), (14, 4, 7), "muscle")]),
                 Part("plates", (0, 0, 0), [Cube((-5, -3, 5), (10, 9, 3), "bone")]),
                 Part("spine", (0, 0, 0), [Cube((-1, 5, 5), (2, 7, 2), "bone")])])
    rarm = Part("right_arm", (-11, 0, 0), [Cube((-4, -2, -4), (7, 18, 7), "arm")],
                [Part("right_fist", (-0.5, 16, 0), [Cube((-4.5, 0, -4.5), (8, 6, 8), "fist")])])
    larm = Part("left_arm", (11, 0, 0), [Cube((-3, -2, -4), (7, 18, 7), "arm")],
                [Part("left_fist", (0.5, 16, 0), [Cube((-3.5, 0, -4.5), (8, 6, 8), "fist")])])
    rleg = Part("right_leg", (-4.5, 12, 0), [Cube((-3.5, 0, -3.5), (7, 12, 7), "leg")])
    lleg = Part("left_leg", (4.5, 12, 0), [Cube((-3.5, 0, -3.5), (7, 12, 7), "leg")])
    return [head, body, rarm, larm, rleg, lleg]


BREACHER_SKIN = (col(150, 112, 108), col(104, 70, 68), col(120, 104, 80), col(70, 40, 52))


def breacher_painter(ctx):
    """Swollen, flayed muscle where the skin has split off, grey dead skin in torn patches, bone
    breaking through on the back, and fists worn down to knuckle bone."""
    pos, face, mat = ctx["pos"], ctx["face"], ctx["mat"]
    muscle = mix(col(132, 52, 48), col(86, 26, 26), fbm(pos, 1.6, 501))
    fibres = np.abs(np.sin(pos[..., 1] * 3.0 + fbm(pos, 2, 502) * 4))
    muscle = muscle * (0.8 + 0.25 * fibres[..., None])
    skin_ = skin(pos, BREACHER_SKIN, 503, rot=0.7)
    skin_ = mix(skin_, col(150, 150, 140), 0.25)
    patches = fbm(pos, 3.0, 504) > 0.48
    flesh = np.where(patches[..., None], skin_, muscle)
    flesh = mix(flesh, col(60, 30, 40), ridged(pos, 4.0, 505) * 0.5)
    bone = col(210, 198, 168) * (0.8 + 0.25 * vnoise(pos, 0.5, 506)[..., None])
    if mat == "bone":
        cracks = ridged(pos, 1.5, 507) > 0.6
        return rgba(np.where(cracks[..., None], bone * 0.6, bone))
    if mat == "head":
        c = flesh
        if face == "front":
            c = paint_face(c, ctx["u"], ctx["v"], "crawler", 508)
        return rgba(dried_blood(c, pos, 509, 0.3))
    if mat == "brow":
        # A heavy ridge of bone over the eyes.
        ridge = (pos[..., 1] < -5.6) & (face in ("front", "left", "right", "top"))
        return rgba(bone, np.where(ridge, 255, 0))
    if mat == "jaw":
        c = flesh
        if face == "front":
            teeth = (ctx["v"] < 0.45) & ((np.floor(ctx["u"] * 14) % 2) == 0)
            c = np.where(teeth[..., None], bone, col(40, 10, 10))
        return rgba(c)
    if mat == "fist":
        knuckles = (face in ("bottom", "front")) & (vnoise(pos, 0.7, 510) > 0.45)
        return rgba(dried_blood(np.where(knuckles[..., None], bone, flesh), pos, 511, 0.5))
    if mat in ("muscle", "arm", "leg"):
        c = flesh
        if mat == "leg":
            rags = (pos[..., 1] > 13) & (pos[..., 1] < 18 + fbm(pos, 0.8, 512) * 3)
            c = np.where(rags[..., None], col(58, 56, 50) * (0.8 + 0.3 * vnoise(pos, 0.3, 513)[..., None]), c)
        return rgba(dried_blood(c, pos, 514, 0.35))
    return None


RUNNER_SKIN = (col(170, 160, 146), col(118, 112, 106), col(132, 140, 104), col(70, 64, 92))
CRAWLER_SKIN = (col(112, 116, 96), col(70, 70, 60), col(96, 82, 58), col(50, 46, 44))
SBURG_SKIN = (col(178, 168, 140), col(132, 118, 98), col(160, 150, 90), col(92, 60, 84))


def runner_painter(ctx):
    pos, face, mat, n = ctx["pos"], ctx["face"], ctx["mat"], ctx["normal"]
    s = skin(pos, RUNNER_SKIN, 11, rot=0.25)
    if mat == "head":
        c = s
        if face == "front":
            c = paint_face(c, ctx["u"], ctx["v"], "runner", 3)
        if face in ("top",):
            c = mix(c, col(34, 28, 24), np.full(pos.shape[:-1], 0.85))  # hair on the crown
        return rgba(dried_blood(c, pos, 5, 0.18))
    if mat == "hair":
        # Matted dark hair: the crown and back, ragged at the edges.
        y = pos[..., 1]
        hair = (y < -6.2 + fbm(pos, 1.2, 8) * 2.5) | ((face == "back") & (y < -2.5 + fbm(pos, 1.0, 9) * 2))
        if face in ("front",):
            hair = y < -7.2 + fbm(pos, 0.8, 10) * 1.6
        if face == "bottom":
            hair = np.zeros_like(y, dtype=bool)
        c = col(30, 24, 20) * (0.7 + 0.6 * vnoise(pos, 0.25, 12)[..., None])
        return rgba(c, np.where(hair, 255, 0))
    if mat in ("hoodie", "hood"):
        c = knit(pos, 21)
        c = dried_blood(c, pos, 23, 0.42 if face == "front" else 0.25)
        torn = tears(pos, 25, 0.22) & (mat == "hoodie")
        c = np.where(torn[..., None], wound(s, pos, 27, 0.5), c)
        # Zip and drawstrings down the front.
        if mat == "hoodie" and face == "front":
            zip_ = np.abs(pos[..., 0]) < 0.25
            c = np.where(zip_[..., None], col(80, 80, 84), c)
        return rgba(grime(c, pos, 29))
    if mat == "arm":
        # Sleeve torn off at the elbow: bitten, bruised forearm and bloody hands.
        y = pos[..., 1]
        sleeve = y < 6.5 + fbm(pos, 0.9, 31) * 1.5
        c = np.where(sleeve[..., None], knit(pos, 21), wound(s, pos, 33, 0.45))
        c = dried_blood(c, pos, 35, 0.55 if True else 0.3)
        hand = y > 11.5
        c = np.where(hand[..., None], dried_blood(s, pos, 37, 0.7), c)
        return rgba(grime(c, pos, 39))
    if mat == "jeans":
        y = pos[..., 1]
        c = denim(pos, 41)
        c = np.where(tears(pos, 43, 0.15)[..., None], wound(s, pos, 45, 0.4), c)
        shoe = y > 21.5
        c = np.where(shoe[..., None], mix(col(70, 70, 74), col(150, 146, 136), (y > 23.4).astype(float)), c)
        c = dried_blood(c, pos, 47, 0.2)
        return rgba(grime(c, pos, 49, 0.55))
    return None


def crawler_painter(ctx):
    pos, face, mat = ctx["pos"], ctx["face"], ctx["mat"]
    s = skin(pos, CRAWLER_SKIN, 61, rot=0.9)
    s = wound(s, pos, 63, 0.45)
    if mat == "head":
        c = s
        if face == "front":
            c = paint_face(c, ctx["u"], ctx["v"], "crawler", 3)
        if face == "top":
            # Patchy scalp: skin split open on the crown.
            c = wound(c, pos, 65, 0.8, 1.4)
        return rgba(dried_blood(c, pos, 67, 0.25))
    if mat == "jaw":
        c = s
        if face == "front":
            u, v = ctx["u"], ctx["v"]
            gums = v < 0.55
            c = np.where(gums[..., None], col(40, 16, 14), c)
            teeth = (v < 0.5) & ((np.floor(u * 12) % 2) == 0)
            c = np.where(teeth[..., None], col(186, 170, 130), c)
        return rgba(dried_blood(c, pos, 69, 0.4))
    if mat == "hair":
        y = pos[..., 1]
        strands = (y < -6.5) & (vnoise(pos, 0.35, 70) > 0.62)
        if face in ("front", "bottom"):
            strands = np.zeros_like(y, dtype=bool)
        return rgba(col(52, 46, 40) * np.ones(pos.shape[:-1] + (1,)), np.where(strands, 255, 0))
    if mat == "torso":
        c = plaid(pos, ctx["normal"], 71)
        rag = tears(pos, 73, 0.35)
        bare = np.where(ribs(pos, ctx["normal"])[..., None], col(196, 184, 152) * (0.85 + 0.2 * vnoise(pos, 0.4, 74)[..., None]), col(92, 24, 20))
        sides = face in ("left", "right")
        under = np.where((rag & sides)[..., None], bare, s)
        c = np.where(rag[..., None], under, c)
        if face == "bottom":
            # Where the body was torn in half.
            c = col(110, 22, 18) * (0.7 + 0.5 * fbm(pos, 0.7, 75)[..., None])
        return rgba(grime(dried_blood(c, pos, 77, 0.45), pos, 79))
    if mat == "rags":
        # Shredded skin and shirt hanging off the torn waist, jagged at the bottom.
        y = pos[..., 1]
        edge = 10.0 + fbm(pos * np.array([1, 0, 1]) + np.array([0, 0, 0]), 0.7, 81) * 2.2
        keep = (y < edge) & (y > 9.0)
        if face in ("top", "bottom"):
            keep = np.zeros_like(y, dtype=bool)
        c = mix(col(110, 22, 18), plaid(pos, ctx["normal"], 71), (fbm(pos, 1.0, 83) > 0.5).astype(float))
        c = dried_blood(c, pos, 85, 0.6)
        return rgba(c, np.where(keep, 255, 0))
    if mat == "spine":
        y = pos[..., 1]
        disc = (np.floor(y * 2) % 2 == 0)
        c = np.where(disc[..., None], col(200, 190, 160), col(150, 60, 50))
        return rgba(dried_blood(c * (0.85 + 0.2 * vnoise(pos, 0.3, 86)[..., None]), pos, 87, 0.5))
    if mat == "guts":
        c = mix(col(140, 52, 60), col(86, 20, 24), fbm(pos, 0.6, 88))
        return rgba(c * (0.85 + 0.3 * vnoise(pos, 0.25, 89)[..., None]))
    if mat == "arm":
        y = pos[..., 1]
        sleeve = y < 3.0 + fbm(pos, 0.7, 91) * 2
        c = np.where(sleeve[..., None], plaid(pos, ctx["normal"], 71), s)
        # Fingers worn down to the bone from dragging.
        c = np.where((y > 11.2)[..., None], mix(s, col(186, 172, 140), (vnoise(pos, 0.3, 92) > 0.55).astype(float)), c)
        return rgba(grime(dried_blood(c, pos, 93, 0.45), pos, 95, 0.6))
    return None


def sburg_painter(ctx, glow=False):
    pos, face, mat = ctx["pos"], ctx["face"], ctx["mat"]
    # Skin split open in a few places by the swelling: sparse seams, mostly over the belly.
    seam_zone = fbm(pos, 5.0, 131) > {"belly": 0.38, "torso": 0.55, "back": 0.5}.get(mat, 0.62)
    seam = np.clip(1 - cells(pos, 3.6, 101) * 9, 0, 1) * seam_zone
    if glow:
        # Molten bile glowing through those splits, and in the mouth.
        if mat in ("hair", "boils", "trousers"):
            return rgba(np.zeros(pos.shape[:-1] + (3,)), 0)
        strength = {"belly": 1.0, "torso": 0.7, "back": 0.6, "fat": 0.45, "head": 0.4, "arm": 0.35}.get(mat, 0)
        lit = seam * strength
        c = mix(col(255, 110, 16), col(255, 214, 110), seam ** 2)
        if mat == "head" and face == "front":
            u, v = ctx["u"], ctx["v"]
            mouth = (np.abs(u - 0.5) < 0.24) & (v > 0.76) & (v < 0.88)
            lit = np.maximum(lit, mouth * 0.85)
        return rgba(c, np.clip(lit, 0, 1) * 255)
    base, dark, rotten, vein = SBURG_SKIN
    # Waxy, swollen and filthy: blotchy bruising, a web of veins, grime in the folds.
    n = fbm(pos, 4.0, 105)
    s = mix(base, dark, (n - 0.38) * 2.0)
    s = mix(s, rotten, (fbm(pos, 6.0, 106) - 0.5) * 2.5)
    s = mix(s, col(120, 90, 120), np.clip((fbm(pos, 3.0, 112) - 0.62) * 4, 0, 1) * 0.6)  # bruises
    s = mix(s, vein, ridged(pos, 6.0, 107) * 0.6)
    s = mix(s, vein * 0.8, ridged(pos, 2.5, 114) * 0.35)
    s = grime(s, pos, 116, 0.45)
    s = s * (0.88 + 0.2 * vnoise(pos, 0.4, 108)[..., None])
    # Stretch marks across the swelling.
    marks = (np.abs(np.sin(pos[..., 1] * 2.2 + fbm(pos, 2, 109) * 3)) < 0.08) & (fbm(pos, 4, 110) > 0.5)
    s = np.where(marks[..., None], s * 1.08 + 6, s)
    # The raw, dark-red edges of the splits.
    s = mix(s, col(96, 28, 20), seam * 0.9)
    if mat == "head":
        c = s
        if face == "front":
            c = paint_face(c, ctx["u"], ctx["v"], "sburg", 3)
            run = (np.abs(ctx["u"] - 0.56) < 0.05) & (ctx["v"] > 0.88)
            c = np.where(run[..., None], col(160, 70, 20), c)
        return rgba(c)
    if mat == "boils":
        # Blisters standing out of the scalp.
        b = (vnoise(pos, 0.9, 109) > 0.8) & (pos[..., 1] < -3)
        if face in ("bottom", "front"):
            b = np.zeros_like(b)
        c = mix(col(214, 196, 150), col(170, 110, 86), vnoise(pos, 0.3, 110))
        return rgba(c, np.where(b, 255, 0))
    if mat in ("fat", "back"):
        return rgba(wound(s, pos, 111, 0.22))
    if mat in ("torso", "belly"):
        # What's left of a vest, stretched and torn over the belly.
        vest = (fbm(pos, 2.5, 113) > 0.5) & (face != "bottom")
        if mat == "belly":
            vest = vest & (pos[..., 1] < 4.5)
        cloth = col(150, 140, 116) * (0.8 + 0.3 * fbm(pos, 0.8, 115)[..., None])
        cloth = mix(cloth, col(110, 96, 60), fbm(pos, 3, 117) * 0.6)  # sweat and filth stains
        c = np.where(vest[..., None], cloth, s)
        # Burnt bile stains running down from the mouth over the chest.
        if face == "front":
            p = pos.copy()
            p[..., 1] *= 0.2
            bile = np.clip((fbm(p, 1.6, 118) - 0.5) * 4, 0, 1) * np.clip(1 - np.abs(pos[..., 0] - 0.6) / 3.5, 0, 1)
            c = mix(c, col(110, 52, 18), bile * 0.8)
        return rgba(dried_blood(c, pos, 119, 0.3))
    if mat == "arm":
        y = pos[..., 1]
        c = wound(s, pos, 121, 0.25)
        c = np.where((y > 11)[..., None], mix(c, col(70, 50, 40), np.full(y.shape, 0.45)), c)  # filthy, blackened hands
        return rgba(c)
    if mat == "trousers":
        y = pos[..., 1]
        c = mix(col(70, 74, 52), col(46, 48, 36), fbm(pos, 1.2, 123))  # olive work trousers
        torn = tears(pos, 125, 0.3)
        c = np.where(torn[..., None], s, c)
        boots = y > 21
        c = np.where(boots[..., None], col(40, 32, 26) * (0.8 + 0.3 * vnoise(pos, 0.4, 126)[..., None]), c)
        return rgba(grime(c, pos, 127, 0.6))
    return None


# ------------------------------------------------------------------ overlays

def blood_painter(level, seed):
    """Fresh blood soaked into the body; more and darker with each level."""
    amount = (0.3, 0.45, 0.62)[level - 1]

    def painter(ctx):
        pos, mat = ctx["pos"], ctx["mat"]
        if mat in ("hair", "boils", "rags", "spine", "guts", "growth", "plate", "lump"):
            return rgba(np.zeros(pos.shape[:-1] + (3,)), 0)
        p = pos.copy()
        p[..., 1] *= 0.3
        n = fbm(p, 2.4, seed + level, 4)
        t = np.clip((n - (1 - amount)) * 5, 0, 1)
        c = mix(col(150, 14, 12), col(80, 6, 6), vnoise(pos, 0.5, seed + 9))
        return rgba(c, t * 235)
    return painter


def stump_painter(which):
    """The raw end left by a lost head (top of the torso) or arm (the shoulder)."""
    def painter(ctx):
        pos, part, face, cube = ctx["pos"], ctx["part"], ctx["face"], ctx["cube"]
        none = rgba(np.zeros(pos.shape[:-1] + (3,)), 0)
        if part != "body" or cube.mat not in ("torso", "hoodie"):
            return none
        u, v = ctx["u"], ctx["v"]
        flesh = mix(col(150, 24, 20), col(90, 12, 10), fbm(pos, 0.6, 201))
        if which == "head" and face == "top":
            d = np.sqrt(((u - 0.5) / 0.32) ** 2 + ((v - 0.5) / 0.45) ** 2)
            c = np.where((d < 0.35)[..., None], col(214, 204, 176), flesh)  # the neck bone
            return rgba(c, np.where(d < 1.0, 255, 0))
        side = {"right_arm": "right", "left_arm": "left"}.get(which)
        if side == face:
            d = np.sqrt(((u - 0.5) / 0.45) ** 2 + (v / 0.22) ** 2)
            return rgba(flesh, np.where(d < 1.0, 240, 0))
        if which == "head" and face in ("front", "back"):
            run = (v < 0.25 * fbm(pos, 0.5, 205) + 0.05)
            return rgba(flesh, np.where(run, 220, 0))
        return none
    return painter


# ------------------------------------------------------------------ output

def build(kind, parts, tex_w, painter, glow=None):
    tex_h = pack(parts, tex_w, {"head": (0, 0), "hat": (32, 0)})
    tex_h = int(math.ceil(tex_h / 16.0) * 16)
    tex_h = max(tex_h, tex_w // 2)
    model = to_json(parts, tex_w, tex_h)
    path = os.path.join(ASSETS, "models/entity", kind + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(model, f, indent=1)
    tex = os.path.join(ASSETS, "textures/entity", kind)
    paint(parts, tex_w, tex_h, painter, os.path.join(tex, kind + ".png"))
    for level in (1, 2, 3):
        paint(parts, tex_w, tex_h, blood_painter(level, 300), os.path.join(tex, "blood_%d.png" % level))
    for which in ("head", "left_arm", "right_arm"):
        paint(parts, tex_w, tex_h, stump_painter(which), os.path.join(tex, "stump_%s.png" % which))
    if glow:
        paint(parts, tex_w, tex_h, glow, os.path.join(tex, kind + "_glow.png"))
    print(kind, "texture", tex_w, "x", tex_h, "units")


def lava_spit_texture():
    n = 16
    yy, xx = np.mgrid[0:n, 0:n] + 0.5
    d = np.sqrt((xx - n / 2) ** 2 + (yy - n / 2) ** 2) / (n / 2)
    pos = np.stack([xx, yy, np.zeros_like(xx)], -1)
    wob = fbm(pos, 3, 401, 3)
    inside = d < 0.78 + (wob - 0.5) * 0.4
    c = mix(col(255, 236, 140), col(220, 70, 10), np.clip(d * 1.3 + (wob - 0.5), 0, 1))
    c = mix(c, col(60, 20, 10), (vnoise(pos, 2.5, 402) > 0.72).astype(float) * 0.7)
    path = os.path.join(ASSETS, "textures/entity/lava_spit.png")
    Image.fromarray(np.clip(rgba(c, np.where(inside, 255, 0)), 0, 255).astype(np.uint8), "RGBA").save(path)


def main():
    build("runner", runner_parts(), 64, runner_painter)
    build("crawler", crawler_parts(), 64, crawler_painter)
    build("sburg", sburg_parts(), 128, sburg_painter, glow=lambda ctx: sburg_painter(ctx, glow=True))
    build("breacher", breacher_parts(), 128, breacher_painter)
    build("rotcap", rotcap_parts(), 64, rotcap_painter)
    lava_spit_texture()


if __name__ == "__main__":
    main()
