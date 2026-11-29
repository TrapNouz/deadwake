"""Generates Deadwake's 3D medical item models, their shared texture and item definitions.

Run from the repository root:  python3 tools/generate_medical_models.py .
"""
import json, os, random, sys
from PIL import Image

ROOT = sys.argv[1]
TEX_DIR = os.path.join(ROOT, "src/main/resources/assets/deadwake/textures/item/model")
MODEL_DIR = os.path.join(ROOT, "src/main/resources/assets/deadwake/models/item")
ITEMS_DIR = os.path.join(ROOT, "src/main/resources/assets/deadwake/items")
os.makedirs(TEX_DIR, exist_ok=True)

# ---- shared texture: 64x64, a grid of 8x8 swatches (each swatch = 2x2 UV units in a 16-unit UV space)
rnd = random.Random(11)
SW = {}  # name -> (col,row)
img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))

def swatch(name, col, row, base, noise=10, pattern=None):
    SW[name] = (col, row)
    for y in range(8):
        for x in range(8):
            r, g, b = base[:3]
            a = base[3] if len(base) > 3 else 255
            n = rnd.randint(-noise, noise)
            c = (max(0, min(255, r + n)), max(0, min(255, g + n)), max(0, min(255, b + n)), a)
            if pattern:
                c = pattern(x, y, c)
            img.putpixel((col * 8 + x, row * 8 + y), c)

def edge_shade(x, y, c, amt=30):
    if x in (0, 7) or y in (0, 7):
        return (max(0, c[0] - amt), max(0, c[1] - amt), max(0, c[2] - amt), c[3])
    return c

def cross_label(x, y, c):
    if (x in (3, 4) and 1 <= y <= 6) or (y in (3, 4) and 1 <= x <= 6):
        return (200, 30, 30, 255)
    return c

def stripes(x, y, c):
    return (c[0] - 25, c[1] - 25, c[2] - 25, c[3]) if y % 3 == 0 else c

def gauze(x, y, c):
    return (c[0] - 18, c[1] - 18, c[2] - 22, c[3]) if (x + y) % 3 == 0 else c

def stain(x, y, c):
    if (x - 4) ** 2 + (y - 5) ** 2 < 5:
        return (150, 40, 35, 255)
    return gauze(x, y, c)

def liquid_shine(x, y, c):
    return (min(255, c[0] + 40), min(255, c[1] + 40), min(255, c[2] + 40), c[3]) if x == 1 else c

swatch("gauze", 0, 0, (236, 232, 222), 6, gauze)
swatch("gauze_stain", 1, 0, (236, 232, 222), 6, stain)
swatch("gauze_end", 2, 0, (214, 208, 196), 8, lambda x, y, c: (120, 110, 100, 255) if 3 <= x <= 4 and 3 <= y <= 4 else c)
swatch("amber", 3, 0, (130, 72, 22), 10, liquid_shine)
swatch("amber_dark", 4, 0, (98, 52, 16), 8)
swatch("label_white", 5, 0, (238, 238, 232), 4, cross_label)
swatch("cap_white", 6, 0, (240, 240, 240), 5, stripes)
swatch("orange", 7, 0, (214, 112, 30), 10, liquid_shine)
swatch("orange_label", 0, 1, (240, 238, 230), 4, lambda x, y, c: (60, 60, 160, 255) if y in (2, 5) and 1 <= x <= 6 else c)
swatch("glass", 1, 1, (200, 225, 230), 6, liquid_shine)
swatch("serum", 2, 1, (90, 200, 90), 12, liquid_shine)
swatch("plunger", 3, 1, (60, 60, 66), 6)
swatch("rubber", 4, 1, (30, 30, 34), 4)
swatch("steel", 5, 1, (190, 196, 204), 10, lambda x, y, c: (235, 240, 245, 255) if x == 3 else c)
swatch("blood", 6, 1, (110, 12, 14), 10, liquid_shine)
swatch("cork", 7, 1, (150, 110, 70), 14, edge_shade)
swatch("glass_top", 0, 2, (220, 236, 240), 5)
swatch("serum_dark", 1, 2, (60, 150, 60), 8)
swatch("glass_clear", 2, 2, (205, 230, 236, 120), 5, liquid_shine)
swatch("needle_cap", 3, 2, (235, 140, 40), 8, edge_shade)
swatch("pill", 4, 2, (245, 242, 236), 4, lambda x, y, c: (205, 60, 50, 255) if x >= 4 else c)
img.save(os.path.join(TEX_DIR, "medical.png"))

def uv(name):
    c, r = SW[name]
    return [c * 2, r * 2, c * 2 + 2, r * 2 + 2]

def box(frm, to, side, top=None, bottom=None, north=None, south=None):
    faces = {}
    for f in ("north", "south", "east", "west"):
        faces[f] = {"uv": uv(side), "texture": "#all"}
    if north:
        faces["north"] = {"uv": uv(north), "texture": "#all"}
    if south:
        faces["south"] = {"uv": uv(south), "texture": "#all"}
    faces["up"] = {"uv": uv(top or side), "texture": "#all"}
    faces["down"] = {"uv": uv(bottom or side), "texture": "#all"}
    return {"from": [round(v, 3) for v in frm], "to": [round(v, 3) for v in to], "faces": faces}

def display(scale_fp=0.85, scale_tp=0.6):
    return {
        "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 2.5, 1.5], "scale": [scale_tp] * 3},
        "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 2.5, 1.5], "scale": [scale_tp] * 3},
        "firstperson_righthand": {"rotation": [0, -20, 0], "translation": [0, 3.5, 0], "scale": [scale_fp] * 3},
        "firstperson_lefthand": {"rotation": [0, -20, 0], "translation": [0, 3.5, 0], "scale": [scale_fp] * 3},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5] * 3},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
        "head": {"rotation": [0, 0, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
    }

def write_model(name, elements, scale_fp=0.55):
    model = {"textures": {"all": "deadwake:item/model/medical", "particle": "deadwake:item/model/medical"},
             "elements": elements, "display": display(scale_fp)}
    with open(os.path.join(MODEL_DIR, name + ".json"), "w") as f:
        json.dump(model, f, indent=1)

# ---- Bandage roll (axis along X), shrinking as it unrolls; the loose end grows.
def bandage(stage):
    r = [3.2, 2.7, 2.2, 1.7][stage]
    tail = [3, 5, 7, 9][stage]
    cy = cz = 8
    els = []
    els.append(box([5, cy - r, cz - r * 0.6], [11, cy + r, cz + r * 0.6], "gauze", north="gauze_stain"))
    els.append(box([5, cy - r * 0.6, cz - r], [11, cy + r * 0.6, cz + r], "gauze"))
    els.append(box([4.95, cy - 0.7, cz - 0.7], [11.05, cy + 0.7, cz + 0.7], "gauze_end"))
    # loose end hanging from the front, flat strip
    els.append(box([5.5, cy - r - tail, cz + r * 0.6 - 0.3], [10.5, cy - r + 0.5, cz + r * 0.6 + 0.2], "gauze"))
    return els

for s in range(4):
    write_model("bandage_3d_%d" % s, bandage(s))

# ---- Disinfectant: amber bottle, white cap, red-cross label.
write_model("disinfectant_3d", [
    box([5, 0, 5], [11, 9, 11], "amber", top="amber_dark", bottom="amber_dark", north="label_white", south="label_white"),
    box([5.5, 9, 5.5], [10.5, 10, 10.5], "amber"),
    box([7, 10, 7], [9, 11.5, 9], "amber"),
    box([6.5, 11.5, 6.5], [9.5, 13.5, 9.5], "cap_white"),
])

# ---- Antibiotics: orange pill bottle, white ridged cap, label band.
write_model("antibiotics_3d", [
    box([5.5, 0, 5.5], [10.5, 7.5, 10.5], "orange", north="orange_label", south="orange_label"),
    box([5, 0.5, 6], [11, 7, 10], "orange"),
    box([6, 0.5, 5], [10, 7, 11], "orange", north="orange_label", south="orange_label"),
    box([5, 7.5, 5], [11, 10, 11], "cap_white"),
], scale_fp=0.55)

# ---- Serum syringe: the plunger presses in and the liquid drops as it injects.
def syringe(stage):
    level = [7.5, 5.5, 3.5, 1.2][stage]      # liquid height inside the barrel
    rod = [5.0, 3.2, 1.6, 0.4][stage]        # plunger rod sticking out above the flange
    els = [
        box([7.65, -3.5, 7.65], [8.35, 1, 8.35], "steel"),                 # needle
        box([7.25, 1, 7.25], [8.75, 2, 8.75], "steel"),                     # hub
        box([6.8, 2, 6.8], [9.2, 2 + level, 9.2], "serum", bottom="serum_dark"),
        box([6.8, 2 + level, 6.8], [9.2, 10.5, 9.2], "glass", top="glass_top"),
        box([7.1, 2 + level, 7.1], [8.9, 2.6 + level, 8.9], "rubber"),     # plunger seal
        box([5.3, 10.5, 7.4], [10.7, 11.1, 8.6], "steel"),                  # finger flange
        box([7.6, 11.1, 7.6], [8.4, 11.1 + rod, 8.4], "plunger"),           # rod
        box([6.6, 11.1 + rod, 6.6], [9.4, 11.6 + rod, 9.4], "plunger"),    # thumb press
    ]
    return els

for s in range(4):
    write_model("zombie_cure_serum_3d_%d" % s, syringe(s))

# ---- Zombie blood: corked glass vial with dark blood.
write_model("zombie_blood_3d", [
    box([7.3, 0.4, 7.3], [8.7, 1, 8.7], "blood"),
    box([7, 1, 7], [9, 7, 9], "blood"),
    box([7, 7, 7], [9, 10, 9], "glass", top="glass_top"),
    box([6.8, 10, 6.8], [9.2, 12, 9.2], "cork"),
])

# ---- Item definitions: flat icon in the inventory, 3D everywhere else.
def flat(name):
    return {"type": "minecraft:model", "model": "deadwake:item/" + name}

def gui_flat(name, held):
    return {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
                      "cases": [{"when": ["gui"], "model": flat(name)}], "fallback": held}}

def staged(prefix, thresholds):
    """Swaps model stages by how many ticks the item has been used."""
    return {"type": "minecraft:condition", "property": "minecraft:using_item",
            "on_false": {"type": "minecraft:model", "model": "deadwake:item/%s_0" % prefix},
            "on_true": {"type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": 1.0,
                        "fallback": {"type": "minecraft:model", "model": "deadwake:item/%s_0" % prefix},
                        "entries": [{"threshold": t, "model": {"type": "minecraft:model", "model": "deadwake:item/%s_%d" % (prefix, i + 1)}}
                                    for i, t in enumerate(thresholds)]}}

defs = {
    "bandage": gui_flat("bandage", staged("bandage_3d", [25, 38, 52])),
    "disinfectant": gui_flat("disinfectant", {"type": "minecraft:model", "model": "deadwake:item/disinfectant_3d"}),
    "antibiotics": gui_flat("antibiotics", {"type": "minecraft:model", "model": "deadwake:item/antibiotics_3d"}),
    "zombie_cure_serum": gui_flat("zombie_cure_serum", staged("zombie_cure_serum_3d", [40, 46, 52])),
    "zombie_blood": gui_flat("zombie_blood", {"type": "minecraft:model", "model": "deadwake:item/zombie_blood_3d"}),
}
for name, d in defs.items():
    with open(os.path.join(ITEMS_DIR, name + ".json"), "w") as f:
        json.dump(d, f, indent=2)
        f.write("\n")
print("models written")


# ---- Parts for the two-handed first-person animations (client/anim). Drawn on their own at the
# player arm's scale (the arm is 4 units wide), centred on the model's middle so they turn about it.
PART_MODEL_DIR = os.path.join(MODEL_DIR, "anim")
PART_ITEMS_DIR = os.path.join(ITEMS_DIR, "anim")
os.makedirs(PART_MODEL_DIR, exist_ok=True)
os.makedirs(PART_ITEMS_DIR, exist_ok=True)

def write_part(name, elements):
    model = {"textures": {"all": "deadwake:item/model/medical", "particle": "deadwake:item/model/medical"}, "elements": elements}
    with open(os.path.join(PART_MODEL_DIR, name + ".json"), "w") as f:
        json.dump(model, f, indent=1)
    with open(os.path.join(PART_ITEMS_DIR, name + ".json"), "w") as f:
        json.dump({"model": {"type": "minecraft:model", "model": "deadwake:item/anim/" + name}}, f, indent=2)
        f.write("\n")

C = 8.0  # model centre
def cbox(cx, cy, cz, w, h, d, side, **faces):
    return box([cx - w / 2, cy - h / 2, cz - d / 2], [cx + w / 2, cy + h / 2, cz + d / 2], side, **faces)

# Disinfectant: the bottle without its cap (neck open), and the cap on its own.
write_part("disinfectant_bottle", [
    cbox(C, C - 0.6, C, 3.4, 4.6, 3.4, "amber", top="amber_dark", bottom="amber_dark", north="label_white", south="label_white"),
    cbox(C, C + 1.95, C, 2.6, 0.5, 2.6, "amber"),
    cbox(C, C + 2.6, C, 1.2, 0.9, 1.2, "amber_dark"),
])
write_part("disinfectant_cap", [cbox(C, C, C, 1.7, 1.1, 1.7, "cap_white")])

# Antibiotics: the pill bottle without its cap, the cap, and one pill.
write_part("antibiotics_bottle", [
    cbox(C, C - 0.5, C, 3.0, 4.2, 3.0, "orange", north="orange_label", south="orange_label"),
    cbox(C, C - 0.5, C, 3.3, 3.6, 2.4, "orange"),
    cbox(C, C - 0.5, C, 2.4, 3.6, 3.3, "orange", north="orange_label", south="orange_label"),
])
write_part("antibiotics_cap", [cbox(C, C, C, 3.4, 1.3, 3.4, "cap_white")])
write_part("pill", [cbox(C, C, C, 0.9, 0.9, 1.9, "pill")])

# Bandage: the roll (axis along X), and the wrapping round the forearm (along Z, the arm's length).
write_part("bandage_roll", [
    cbox(C, C, C, 2.6, 2.4, 1.6, "gauze", north="gauze_stain"),
    cbox(C, C, C, 2.6, 1.6, 2.4, "gauze"),
    cbox(C, C, C, 2.7, 0.7, 0.7, "gauze_end"),
])
write_part("bandage_wrap", [cbox(C, C, C, 4.6, 4.6, 1.0, "gauze")])

# Serum syringe: barrel and needle (needle points down -Y), the serum inside, the plunger, the needle cap.
write_part("syringe_body", [
    cbox(C, C, C, 1.3, 6.0, 1.3, "glass_clear", top="glass_top"),
    cbox(C, C - 3.25, C, 0.8, 0.5, 0.8, "steel"),
    cbox(C, C - 5.0, C, 0.22, 3.0, 0.22, "steel"),
    cbox(C, C + 3.15, C, 3.4, 0.3, 0.9, "steel"),
])
write_part("syringe_serum", [cbox(C, C, C, 1.1, 1.0, 1.1, "serum", bottom="serum_dark")])
write_part("syringe_plunger", [
    cbox(C, C, C, 1.1, 0.35, 1.1, "rubber"),
    cbox(C, C + 3.0, C, 0.4, 5.6, 0.4, "plunger"),
    cbox(C, C + 5.9, C, 1.9, 0.3, 1.9, "plunger"),
])
write_part("needle_cap", [cbox(C, C, C, 0.7, 3.4, 0.7, "needle_cap")])
print("animation parts written")

