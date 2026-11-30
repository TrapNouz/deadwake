"""Paints the "Deadwake Walkers" resource pack: realistic skins for regular zombies and husks.

Every walker is someone who used to have a life: an office worker, a builder in a hi-vis vest, a
nurse, a police officer, a farmer, a jogger, a teenager, a soldier... Each has its own clothes,
hair, face and state of decay. They're painted on vanilla's zombie texture layout (at twice the
resolution), so Deadwake's blood, stumps, weapon marks and severed parts all line up with them.
All designs are Deadwake's own.

Writes src/main/resources/resourcepacks/walkers/ (pack.mcmeta, pack.png and the skins under
assets/deadwake/textures/entity/walker/). Run from the repository root:
    python3 tools/generate_walker_skins.py .
Needs numpy and Pillow; uses the painters in generate_zombie_models.py.
"""
import importlib.util
import json
import os
import sys

import numpy as np
from PIL import Image

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
_spec = importlib.util.spec_from_file_location("zm", os.path.join(os.path.dirname(os.path.abspath(__file__)), "generate_zombie_models.py"))
zm = importlib.util.module_from_spec(_spec)
sys.argv = sys.argv[:1] + [ROOT]
_spec.loader.exec_module(zm)
fbm, vnoise, ridged, mix, col, rgba = zm.fbm, zm.vnoise, zm.ridged, zm.mix, zm.col, zm.rgba
Cube, Part = zm.Cube, zm.Part

PACK = os.path.join(ROOT, "src/main/resources/resourcepacks/walkers")
OUT = os.path.join(PACK, "assets/deadwake/textures/entity/walker")


# ------------------------------------------------------------------ the vanilla zombie layout

def vanilla_parts():
    """Vanilla's zombie boxes with their fixed texture spots. The left limbs reuse the right ones."""
    head = Part("head", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "head", name="head")],
                [Part("hat", (0, 0, 0), [Cube((-4, -8, -4), (8, 8, 8), "hat", 0.5, name="hat")])])
    body = Part("body", (0, 0, 0), [Cube((-4, 0, -2), (8, 12, 4), "torso", name="body")])
    arm = Part("right_arm", (-5, 2, 0), [Cube((-3, -2, -2), (4, 12, 4), "arm", name="arm")])
    leg = Part("right_leg", (-1.9, 12, 0), [Cube((-2, 0, -2), (4, 12, 4), "leg", name="leg")])
    parts = [head, body, arm, leg]
    fixed = {"head": (0, 0), "hat": (32, 0), "body": (16, 16), "arm": (40, 16), "leg": (0, 16)}
    for p in parts:
        stack = [p]
        while stack:
            q = stack.pop()
            for c in q.cubes:
                c.uv = fixed[c.name]
            stack.extend(q.children)
    return parts


# ------------------------------------------------------------------ skin and faces

SKINS = {
    # base, darker, rot, vein
    "ashen": (col(150, 152, 140), col(104, 106, 98), col(120, 128, 92), col(70, 66, 84)),
    "grey_green": (col(128, 140, 116), col(86, 96, 80), col(110, 104, 70), col(60, 58, 66)),
    "pale": (col(176, 168, 156), col(132, 124, 116), col(150, 150, 110), col(96, 80, 104)),
    "brown_dead": (col(116, 98, 82), col(78, 64, 54), col(100, 96, 64), col(54, 40, 48)),
    "dark": (col(92, 74, 62), col(62, 48, 42), col(84, 80, 56), col(40, 30, 36)),
    "blue_dead": (col(126, 136, 146), col(84, 92, 104), col(112, 118, 94), col(64, 60, 90)),
    "sunbaked": (col(160, 132, 96), col(116, 92, 64), col(140, 120, 70), col(84, 60, 46)),
}


def face(c, u, v, eyes, mouth, nose, seed):
    """A dead face on the front of the head; u and v run across it (0..1)."""
    out = c.copy()
    for side, ex in enumerate((0.30, 0.70)):
        socket = np.sqrt(((u - ex) / 0.14) ** 2 + ((v - 0.47) / 0.09) ** 2)
        out = mix(out, col(36, 26, 28), np.clip(1.5 - socket, 0, 1) * 0.8)
        kind = eyes[side] if isinstance(eyes, tuple) else eyes
        eye = np.sqrt(((u - ex) / 0.065) ** 2 + ((v - 0.48) / 0.042) ** 2) < 1
        if kind == "milky":
            out = np.where(eye[..., None], col(178, 184, 172), out)
            out = np.where((eye & (np.abs(u - ex) < 0.02))[..., None], col(140, 146, 140), out)
        elif kind == "bloodshot":
            out = np.where(eye[..., None], col(196, 176, 160), out)
            iris = np.sqrt(((u - ex) / 0.028) ** 2 + ((v - 0.48) / 0.03) ** 2) < 1
            out = np.where(iris[..., None], col(130, 20, 18), out)
        elif kind == "dark":
            out = np.where(eye[..., None], col(20, 14, 14), out)
            out = np.where((np.sqrt(((u - ex) / 0.02) ** 2 + ((v - 0.48) / 0.02) ** 2) < 1)[..., None], col(200, 196, 180), out)
        elif kind == "gone":
            out = np.where(eye[..., None], col(14, 6, 6), out)
            drip = (np.abs(u - ex) < 0.03) & (v > 0.5) & (v < 0.62 + 0.1 * fbm(np.stack([u * 9, v, u], -1), 0.5, seed))
            out = np.where(drip[..., None], col(70, 10, 8), out)
    if nose == "rotted":
        hole = (np.abs(u - 0.5) < 0.06) & (v > 0.56) & (v < 0.66)
        out = np.where(hole[..., None], col(22, 10, 8), out)
    else:
        shade = (np.abs(u - 0.5) < 0.06) & (v > 0.55) & (v < 0.67)
        out = np.where(shade[..., None], out * 0.8, out)
    if mouth == "teeth":
        m = (np.abs(u - 0.5) < 0.26) & (v > 0.73) & (v < 0.89)
        out = np.where(m[..., None], col(34, 14, 12), out)
        teeth = m & (np.abs(v - 0.81) < 0.055) & ((np.floor(u * 16) % 2) == 0)
        out = np.where(teeth[..., None], col(194, 178, 140), out)
    elif mouth == "gape":
        m = (np.abs(u - 0.5) < 0.2) & (v > 0.72) & (v < 0.92)
        out = np.where(m[..., None], col(30, 8, 8), out)
        teeth = (np.abs(u - 0.5) < 0.18) & (np.abs(v - 0.735) < 0.02)
        out = np.where(teeth[..., None], col(190, 176, 150), out)
    elif mouth == "torn":
        # The cheek torn open on one side, the teeth showing through.
        m = (u > 0.42) & (u < 0.86) & (v > 0.72) & (v < 0.88)
        out = np.where(m[..., None], col(90, 16, 14), out)
        teeth = m & (np.abs(v - 0.8) < 0.05) & ((np.floor(u * 16) % 2) == 0)
        out = np.where(teeth[..., None], col(190, 172, 136), out)
    else:  # "bloody": a closed, blood-smeared mouth
        m = (np.abs(u - 0.5) < 0.18) & (np.abs(v - 0.79) < 0.025)
        out = np.where(m[..., None], col(50, 12, 10), out)
        run = (np.abs(u - 0.42) < 0.05) & (v > 0.8)
        out = np.where(run[..., None], col(96, 12, 10), out)
    return out


def hair_mask(pos, face_name, style, seed):
    """Where hair covers the head (used on both the head and the outer hat layer)."""
    x, y, z = pos[..., 0], pos[..., 1], pos[..., 2]
    ragged = fbm(pos, 1.0, seed) * 1.6
    if style == "bald":
        return np.zeros(x.shape, dtype=bool)
    if style == "patchy":
        return (y < -6.0 + ragged) & (vnoise(pos, 0.6, seed + 1) > 0.5) & (face_name != "front")
    crown = y < -6.6 + ragged * 0.6
    if style == "buzz":
        return crown | ((face_name in ("left", "right", "back")) & (y < -4.5 + ragged * 0.5))
    if style == "short":
        return crown | ((face_name in ("left", "right")) & (y < -3.2 + ragged)) | ((face_name == "back") & (y < -1.0 + ragged))
    if style == "long":
        # Down the back and sides to the jaw, a fringe on the forehead.
        return crown | (face_name in ("left", "right", "back")) & (y < 0.5) | ((face_name == "front") & (y < -6.8 + ragged * 0.5))
    if style == "bun":
        return crown | ((face_name in ("left", "right", "back")) & (y < -3.0 + ragged))
    return crown


def hair_colour(name, pos, seed):
    base = {"black": col(26, 22, 20), "brown": col(70, 48, 32), "grey": col(130, 128, 122), "blond": col(150, 126, 80),
            "red": col(110, 50, 30), "dirty": col(80, 66, 50)}[name]
    return base * (0.7 + 0.6 * vnoise(pos, 0.25, seed)[..., None])


def headwear(kind, pos, face_name, u, v):
    """Hats and helmets on the outer layer: (colour, mask) or None."""
    y = pos[..., 1]
    if kind == "hardhat":
        mask = (y < -5.6) | ((face_name == "front") & (y < -5.0))
        return col(220, 180, 40) * (0.85 + 0.2 * vnoise(pos, 0.5, 3)[..., None]), mask
    if kind == "helmet":
        mask = y < -4.6
        camo = fbm(pos, 1.2, 9)
        c = mix(col(74, 82, 52), col(52, 56, 38), (camo > 0.5).astype(float))
        return c, mask
    if kind == "cap":
        mask = (y < -6.0) | ((face_name == "front") & (y < -5.3))
        return col(40, 60, 110) * (0.8 + 0.3 * vnoise(pos, 0.4, 5)[..., None]), mask
    if kind == "beanie":
        mask = y < -5.2
        return col(110, 30, 30) * (0.8 + 0.3 * vnoise(pos, 0.3, 7)[..., None]), mask
    if kind == "surgical":
        mask = y < -6.0
        return col(120, 160, 170), mask
    if kind == "bandana":
        mask = (y > -6.4) & (y < -5.2)
        return col(130, 30, 26), mask
    if kind == "wide_hat":
        mask = (y < -5.0)
        return col(150, 120, 80) * (0.8 + 0.3 * vnoise(pos, 0.4, 11)[..., None]), mask
    return None


# ------------------------------------------------------------------ clothes

def cloth(colour, pos, seed, weave=0.3):
    return col(*colour) * (0.85 + 0.2 * vnoise(pos, weave, seed)[..., None]) * (0.85 + 0.25 * fbm(pos, 2.0, seed + 1)[..., None])


def torso_outfit(o, pos, face_name, u, v, skin, seed):
    x, y = pos[..., 0], pos[..., 1]
    kind = o["torso"]
    if kind == "shirt_tie":
        c = cloth((200, 198, 190), pos, seed)
        if face_name == "front":
            tie = (np.abs(x) < 0.7 + y * 0.05) & (y < 9)
            c = np.where(tie[..., None], cloth((90, 30, 40), pos, seed + 2), c)
            collar = (y < 1.0) & (np.abs(x) > 0.6)
            c = np.where(collar[..., None], cloth((220, 218, 210), pos, seed), c)
        return c
    if kind == "hivis":
        tee = cloth((90, 92, 96), pos, seed)
        vest = (np.abs(x) > 1.2) | (face_name in ("left", "right", "back"))
        c = np.where(vest[..., None], cloth((230, 120, 30), pos, seed + 3), tee)
        stripe = (np.abs(y - 7.0) < 0.5) | (np.abs(y - 9.5) < 0.5)
        c = np.where((vest & stripe)[..., None], col(210, 210, 200), c)
        return c
    if kind == "scrubs":
        c = cloth((110, 150, 160), pos, seed)
        if face_name == "front":
            vneck = (y < 3.5 - np.abs(x) * 1.2)
            c = np.where(vneck[..., None], skin, c)
            pocket = (x > 1.2) & (x < 3.2) & (y > 3.0) & (y < 5.0)
            c = np.where(pocket[..., None], c * 0.85, c)
        return c
    if kind == "police":
        c = cloth((34, 42, 66), pos, seed)
        if face_name == "front":
            buttons = (np.abs(x) < 0.25) & ((np.floor(y * 2) % 4) == 0)
            c = np.where(buttons[..., None], col(170, 160, 110), c)
            badge = (x < -1.4) & (x > -2.8) & (y > 2.4) & (y < 3.8)
            c = np.where(badge[..., None], col(200, 180, 90), c)
        belt = (y > 10.6)
        return np.where(belt[..., None], col(24, 22, 22), c)
    if kind == "flannel_overalls":
        c = zm.plaid(pos, o["normal"], seed, ((120, 40, 30), (40, 30, 28), (150, 120, 90)))
        bib = (face_name == "front") & (np.abs(x) < 2.6) & (y > 2.5)
        straps = (np.abs(np.abs(x) - 2.3) < 0.5)
        over = bib | ((face_name in ("front", "back")) & straps) | (y > 9)
        return np.where(over[..., None], zm.denim(pos, seed + 4, (70, 84, 110)), c)
    if kind == "tank":
        c = cloth((190, 186, 170), pos, seed)
        bare = (face_name == "front") & (y < 2.0) & (np.abs(x) < 2.5)
        return np.where(bare[..., None], skin, c)
    if kind == "hoodie":
        c = zm.knit(pos, seed, (130, 34, 34))
        if face_name == "front":
            pocket = (np.abs(x) < 2.8) & (y > 7.0) & (y < 10.0)
            c = np.where(pocket[..., None], c * 0.82, c)
            strings = (np.abs(np.abs(x) - 0.9) < 0.2) & (y < 4.0)
            c = np.where(strings[..., None], col(210, 205, 195), c)
        return c
    if kind == "dress":
        flowers = (vnoise(pos, 0.6, seed) > 0.72)
        c = np.where(flowers[..., None], col(210, 190, 120), cloth((60, 80, 120), pos, seed))
        neck = (face_name == "front") & (y < 1.6 - np.abs(x) * 0.4)
        return np.where(neck[..., None], skin, c)
    if kind == "camo":
        camo = fbm(pos, 1.4, seed)
        c = np.where((camo > 0.58)[..., None], col(46, 50, 34), np.where((camo > 0.45)[..., None], col(84, 90, 58), col(110, 104, 72)))
        return c * (0.9 + 0.2 * vnoise(pos, 0.3, seed + 1)[..., None])
    if kind == "cardigan":
        c = zm.knit(pos, seed, (120, 104, 84))
        if face_name == "front":
            shirt = np.abs(x) < 1.0
            c = np.where(shirt[..., None], cloth((170, 170, 160), pos, seed + 1), c)
            buttons = (np.abs(x + 1.4) < 0.25) & ((np.floor(y * 2) % 4) == 0)
            c = np.where(buttons[..., None], col(60, 44, 30), c)
        return c
    if kind == "khaki_pack":
        c = cloth((150, 136, 100), pos, seed)
        straps = (np.abs(np.abs(x) - 2.0) < 0.55) & (face_name in ("front",))
        c = np.where(straps[..., None], col(60, 56, 50), c)
        if face_name == "back":
            pack = (np.abs(x) < 3.2) & (y > 1.0) & (y < 9.5)
            c = np.where(pack[..., None], cloth((80, 90, 60), pos, seed + 5), c)
        return c
    if kind == "denim_shirt":
        c = zm.denim(pos, seed, (80, 100, 130))
        if face_name == "front":
            buttons = (np.abs(x) < 0.25) & ((np.floor(y * 2) % 4) == 0)
            c = np.where(buttons[..., None], col(200, 196, 180), c)
        return c
    if kind == "coverall":
        c = cloth((70, 80, 92), pos, seed)
        oil = fbm(pos, 1.5, seed + 7) > 0.62
        c = np.where(oil[..., None], c * 0.45, c)
        if face_name == "front":
            zip_ = np.abs(x) < 0.25
            c = np.where(zip_[..., None], col(150, 150, 150), c)
        return c
    return cloth((120, 120, 120), pos, seed)


def sleeves(o, pos, skin, seed):
    """Arms: how far down the sleeve goes, and what's below it."""
    y = pos[..., 1]
    length = {"long": 9.0, "short": 3.0, "none": -9.0, "rolled": 5.5}[o["sleeve"]]
    edge = length + fbm(pos, 0.8, seed) * 1.2
    sleeve = torso_outfit(o, pos, "left", None, None, skin, seed)
    c = np.where((y < edge)[..., None], sleeve, skin)
    if o.get("gloves"):
        c = np.where((y > 7.5)[..., None], cloth(o["gloves"], pos, seed + 9), c)
    return c


def legs(o, pos, skin, seed):
    y = pos[..., 1]
    kind = o["legs"]
    if kind == "jeans":
        c = zm.denim(pos, seed)
    elif kind == "slacks":
        c = cloth((70, 70, 74), pos, seed)
    elif kind == "scrubs":
        c = cloth((110, 150, 160), pos, seed)
    elif kind == "navy":
        c = cloth((34, 42, 66), pos, seed)
    elif kind == "overalls":
        c = zm.denim(pos, seed + 4, (70, 84, 110))
    elif kind == "camo":
        camo = fbm(pos, 1.4, seed)
        c = np.where((camo > 0.58)[..., None], col(46, 50, 34), np.where((camo > 0.45)[..., None], col(84, 90, 58), col(110, 104, 72)))
    elif kind == "khaki":
        c = cloth((150, 136, 100), pos, seed)
    elif kind == "cords":
        c = cloth((96, 70, 46), pos, seed) * (0.9 + 0.1 * np.sin(pos[..., 0] * 9)[..., None])
    elif kind == "coverall":
        c = cloth((70, 80, 92), pos, seed)
    else:
        c = cloth((120, 120, 120), pos, seed)
    hem = {"shorts": 17.0, "dress": 18.5}.get(o.get("hem"), 99.0)
    edge = hem + fbm(pos, 0.8, seed) * 1.2
    if kind in ("shorts_red", "shorts_black"):
        c = cloth((150, 40, 40) if kind == "shorts_red" else (30, 30, 34), pos, seed)
        edge = 17.0 + fbm(pos, 0.8, seed) * 0.8
    if kind == "dress":
        c = torso_outfit(o, pos, "left", None, None, skin, seed)
    c = np.where((y > edge)[..., None], skin, c)
    shoes = o["shoes"]
    if shoes == "sneakers":
        c = np.where((y > 21.6)[..., None], mix(col(200, 200, 196), col(60, 60, 66), (y > 23.3).astype(float) * 0 + (y < 22.4).astype(float) * 0.0), c)
        c = np.where((y > 23.2)[..., None], col(90, 86, 80), c)
    elif shoes == "boots":
        c = np.where((y > 20.0)[..., None], cloth((52, 40, 30), pos, seed + 3), c)
    elif shoes == "dress":
        c = np.where((y > 22.0)[..., None], col(26, 22, 20), c)
    elif shoes == "work":
        c = np.where((y > 20.6)[..., None], cloth((110, 80, 46), pos, seed + 3), c)
    # bare feet: the skin carries on down
    return c


# ------------------------------------------------------------------ the variants

WALKERS = [
    dict(name="office worker", skin="ashen", eyes="milky", mouth="teeth", nose="normal", hair="short", hair_colour="brown",
         torso="shirt_tie", sleeve="long", legs="slacks", shoes="dress", blood=0.35, rot=0.5, wounds=0.4),
    dict(name="builder", skin="brown_dead", eyes="dark", mouth="gape", nose="normal", hair="buzz", hair_colour="black", hat="hardhat",
         torso="hivis", sleeve="short", gloves=(150, 120, 70), legs="jeans", shoes="work", blood=0.3, rot=0.55, wounds=0.45),
    dict(name="nurse", skin="pale", eyes=("milky", "gone"), mouth="bloody", nose="normal", hair="bun", hair_colour="blond",
         torso="scrubs", sleeve="short", legs="scrubs", shoes="sneakers", blood=0.55, rot=0.4, wounds=0.5),
    dict(name="police officer", skin="grey_green", eyes="bloodshot", mouth="torn", nose="normal", hair="short", hair_colour="black",
         hat="cap", torso="police", sleeve="long", legs="navy", shoes="boots", blood=0.45, rot=0.6, wounds=0.5),
    dict(name="farmer", skin="sunbaked", eyes="milky", mouth="teeth", nose="rotted", hair="patchy", hair_colour="grey",
         torso="flannel_overalls", sleeve="rolled", legs="overalls", shoes="boots", blood=0.3, rot=0.75, wounds=0.55),
    dict(name="jogger", skin="dark", eyes="dark", mouth="gape", nose="normal", hair="short", hair_colour="black", hat="bandana",
         torso="tank", sleeve="none", legs="shorts_black", shoes="sneakers", blood=0.5, rot=0.5, wounds=0.6),
    dict(name="teenager", skin="blue_dead", eyes="bloodshot", mouth="bloody", nose="normal", hair="long", hair_colour="brown",
         torso="hoodie", sleeve="long", legs="jeans", shoes="sneakers", blood=0.45, rot=0.35, wounds=0.4),
    dict(name="summer dress", skin="pale", eyes="milky", mouth="torn", nose="normal", hair="long", hair_colour="red",
         torso="dress", sleeve="none", legs="dress", hem="dress", shoes="bare", blood=0.5, rot=0.55, wounds=0.5),
    dict(name="soldier", skin="ashen", eyes="dark", mouth="teeth", nose="normal", hair="buzz", hair_colour="brown", hat="helmet",
         torso="camo", sleeve="long", gloves=(50, 46, 40), legs="camo", shoes="boots", blood=0.4, rot=0.6, wounds=0.5),
    dict(name="pensioner", skin="grey_green", eyes=("gone", "milky"), mouth="gape", nose="rotted", hair="bald", hair_colour="grey",
         torso="cardigan", sleeve="long", legs="cords", shoes="dress", blood=0.3, rot=0.85, wounds=0.55),
    dict(name="surgeon", skin="dark", eyes="milky", mouth="bloody", nose="normal", hair="short", hair_colour="black", hat="surgical",
         torso="scrubs", sleeve="short", gloves=(150, 170, 190), legs="scrubs", shoes="sneakers", blood=0.65, rot=0.4, wounds=0.45),
    dict(name="mechanic", skin="brown_dead", eyes="bloodshot", mouth="teeth", nose="normal", hair="short", hair_colour="dirty", hat="beanie",
         torso="coverall", sleeve="long", legs="coverall", shoes="work", blood=0.35, rot=0.6, wounds=0.5),
]

HUSKS = [
    dict(name="hiker", skin="sunbaked", eyes="dark", mouth="teeth", nose="rotted", hair="short", hair_colour="dirty", hat="wide_hat",
         torso="khaki_pack", sleeve="rolled", legs="khaki", hem="shorts", shoes="boots", blood=0.25, rot=0.9, wounds=0.6, dry=True),
    dict(name="rancher", skin="sunbaked", eyes="milky", mouth="gape", nose="normal", hair="patchy", hair_colour="grey",
         torso="denim_shirt", sleeve="long", legs="jeans", shoes="boots", blood=0.2, rot=0.9, wounds=0.55, dry=True),
    dict(name="mechanic", skin="brown_dead", eyes=("gone", "dark"), mouth="torn", nose="rotted", hair="bald", hair_colour="black",
         torso="coverall", sleeve="rolled", legs="coverall", shoes="work", blood=0.25, rot=0.95, wounds=0.6, dry=True),
    dict(name="tourist", skin="sunbaked", eyes="milky", mouth="teeth", nose="normal", hair="long", hair_colour="blond", hat="cap",
         torso="tank", sleeve="none", legs="shorts_red", shoes="sneakers", blood=0.2, rot=0.85, wounds=0.5, dry=True),
]


def painter(o, seed):
    pal = SKINS[o["skin"]]

    def paint(ctx):
        pos, face_name, mat = ctx["pos"], ctx["face"], ctx["mat"]
        o["normal"] = ctx["normal"]
        skin = zm.skin(pos, pal, seed, rot=o["rot"])
        skin = zm.wound(skin, pos, seed + 1, o["wounds"])
        if o.get("dry"):
            # Sun-dried: leathery, cracked, dusty.
            skin = mix(skin, skin * 0.75, np.clip(1 - zm.cells(pos, 1.6, seed + 2) * 7, 0, 1) * 0.6)
            skin = zm.grime(skin, pos, seed + 3, 0.5)
        if mat == "head":
            c = skin
            if face_name == "front":
                c = face(c, ctx["u"], ctx["v"], o["eyes"], o["mouth"], o["nose"], seed)
            hair = hair_mask(pos, face_name, o["hair"], seed + 4)
            c = np.where(hair[..., None], hair_colour(o["hair_colour"], pos, seed + 5), c)
            c = zm.dried_blood(c, pos, seed + 6, o["blood"] * 0.6)
            return rgba(c)
        if mat == "hat":
            # The outer layer: loose hair and headwear only.
            none = rgba(np.zeros(pos.shape[:-1] + (3,)), 0)
            if face_name == "bottom":
                return none
            alpha = np.zeros(pos.shape[:-1])
            c = np.zeros(pos.shape[:-1] + (3,))
            if o["hair"] in ("long", "bun", "short") and face_name != "front":
                loose = hair_mask(pos, face_name, o["hair"], seed + 4) & (vnoise(pos, 0.45, seed + 8) > 0.45)
                c = np.where(loose[..., None], hair_colour(o["hair_colour"], pos, seed + 5), c)
                alpha = np.where(loose, 255, alpha)
            hw = headwear(o.get("hat"), pos, face_name, ctx["u"], ctx["v"]) if o.get("hat") else None
            if hw is not None:
                colour, mask = hw
                c = np.where(mask[..., None], colour, c)
                alpha = np.where(mask, 255, alpha)
            return rgba(c, alpha)
        if mat == "torso":
            c = torso_outfit(o, pos, face_name, ctx["u"], ctx["v"], skin, seed)
            torn = zm.tears(pos, seed + 10, 0.18 + o["rot"] * 0.1)
            c = np.where(torn[..., None], skin, c)
            c = zm.dried_blood(c, pos, seed + 11, o["blood"])
            return rgba(zm.grime(c, pos, seed + 12, 0.35))
        if mat == "arm":
            c = sleeves(o, pos, skin, seed)
            c = zm.dried_blood(c, pos, seed + 13, o["blood"] * 1.1)
            return rgba(zm.grime(c, pos, seed + 14, 0.4))
        if mat == "leg":
            c = legs(o, pos, skin, seed)
            torn = zm.tears(pos, seed + 15, 0.12 + o["rot"] * 0.1)
            c = np.where(torn[..., None], skin, c)
            c = zm.dried_blood(c, pos, seed + 16, o["blood"] * 0.7)
            return rgba(zm.grime(c, pos, seed + 17, 0.55))
        return None
    return paint


def main():
    os.makedirs(OUT, exist_ok=True)
    for f in os.listdir(OUT):
        os.remove(os.path.join(OUT, f))
    parts = vanilla_parts()
    for prefix, variants in (("zombie", WALKERS), ("husk", HUSKS)):
        for i, o in enumerate(variants, 1):
            zm.paint(parts, 64, 64, painter(dict(o), 1000 * (prefix == "husk") + i * 37), os.path.join(OUT, "%s_%d.png" % (prefix, i)))
            print("%s_%d: %s" % (prefix, i, o["name"]))
    with open(os.path.join(PACK, "pack.mcmeta"), "w") as f:
        json.dump({"pack": {"description": "Deadwake: realistic walkers, each a different person they used to be",
                            "min_format": [97, 0], "max_format": [97, 99], "pack_format": 97}}, f, indent=2)
        f.write("\n")
    # The pack's icon: a few of the faces.
    icon = Image.new("RGBA", (128, 128), (20, 16, 16, 255))
    for k, i in enumerate((1, 3, 6, 9)):
        skin = Image.open(os.path.join(OUT, "zombie_%d.png" % i))
        head = skin.crop((16, 16, 32, 32)).resize((56, 56), Image.NEAREST)
        hat = skin.crop((80, 16, 96, 32)).resize((56, 56), Image.NEAREST)
        x, y = 6 + (k % 2) * 62, 6 + (k // 2) * 62
        icon.alpha_composite(head, (x, y))
        icon.alpha_composite(hat, (x, y))
    icon.save(os.path.join(PACK, "pack.png"))


if __name__ == "__main__":
    main()
