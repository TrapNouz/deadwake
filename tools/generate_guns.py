#!/usr/bin/env python3
"""Builds Deadwake's guns: detailed models and textures, in the style of Blockbench gun packs.

Each gun is many small boxes (down to a quarter unit), grouped into named parts that the game moves
when it animates: the slide, the magazine, the trigger, the hammer, the cylinder on its crane, the
pump, the bolt... Textures are painted at 4 pixels a unit from materials (blued and nitrided steel,
anodised aluminium, polymer with stippling, oiled walnut with grain, brass, rubber, glass), with
worn edges, scratches and panel details.

Model space: 1 unit is about 6 mm. x points to the gun's LEFT, y DOWN, z to the BACK (the muzzle is
at -z). The origin sits on the line of the sights, at the rear sight.

Writes, per gun:
  models/entity/gun/<gun>.json   parts, pivots and boxes, plus "anchors": named points the
                                 animations use (where the sights line up, the muzzle, the ejection
                                 port, where each hand holds it...)
  textures/entity/gun/<gun>.png

    python3 tools/generate_guns.py [repo root]
"""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import generate_zombie_models as g  # noqa: E402
from generate_zombie_models import col, fbm, mix, rgba, vnoise, ridged  # noqa: E402

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
ASSETS = os.path.join(ROOT, "src/main/resources/assets/deadwake")
S = 4
g.S = S


class Cube(g.Cube):
    pass


class Part(g.Part):
    pass


def B(x0, y0, z0, x1, y1, z1, mat, inflate=0.0):
    """A box from one corner to the other."""
    return Cube((x0, y0, z0), (round(x1 - x0, 4), round(y1 - y0, 4), round(z1 - z0, 4)), mat, inflate)


def P(name, pivot, cubes=(), children=(), rot=(0, 0, 0)):
    return Part(name, pivot, list(cubes), list(children), rot)


# ------------------------------------------------------------------ the guns

def pistol():
    """A polymer-framed 9 mm service pistol: squared nitrided slide with rear serrations, a stippled
    grip with finger grooves, an accessory rail, white-dot sights."""
    grip = P("grip", (0, 3.0, 0.4), [
        B(-2.5, 0, -1.2, 2.5, 12.0, 5.0, "grip"),
        B(-2.2, -0.6, 4.4, 2.2, 1.6, 6.4, "polymer"),            # beavertail
        B(-2.6, 1.0, -1.4, 2.6, 2.2, 4.6, "polymer"),            # top of the grip, smooth
    ], [
        P("magazine", (0, 0, 0), [
            B(-1.8, 0.8, -0.6, 1.8, 12.0, 4.4, "mag_steel"),
            B(-2.2, 12.0, -0.9, 2.2, 13.2, 4.9, "polymer_dark"),  # baseplate
            B(-0.8, 0.2, -0.2, 0.8, 1.0, 3.0, "brass"),           # the top round
            B(-0.8, 0.2, -0.75, 0.8, 1.0, -0.2, "copper"),
        ]),
    ], rot=(0.30, 0, 0))
    frame = P("frame", (0, 0, 0), [
        B(-2.4, 1.4, -15.4, 2.4, 3.4, 2.6, "polymer"),           # dust cover
        B(-2.5, 2.6, -15.0, 2.5, 3.6, -8.5, "rail"),             # accessory rail
        B(-0.8, 3.4, -7.6, 0.8, 7.4, -6.6, "polymer"),           # trigger guard front
        B(-0.8, 6.6, -7.6, 0.8, 7.4, -1.6, "polymer"),           # trigger guard bottom
        B(-2.7, 3.7, -1.9, -2.4, 4.7, -0.7, "polymer_dark"),     # magazine release (right side, x < 0)
        B(2.4, 2.3, -6.4, 2.75, 2.9, -2.2, "steel_dark"),        # slide stop (left side)
        B(2.4, 1.5, -12.0, 2.65, 2.3, -10.5, "steel_dark"),      # takedown lever
    ], [grip])
    slide = P("slide", (0, 0, 0), [
        B(-2.6, -2.2, -15.8, 2.6, 1.4, 3.6, "slide"),
        B(-2.2, -2.0, -16.4, 2.2, 1.2, -15.8, "slide"),          # nose bevel
        B(-2.65, -1.7, -7.0, -2.6, 0.6, -2.0, "port"),           # ejection port (right side)
        B(-1.7, -3.2, 1.6, -0.45, -2.2, 3.0, "sight"),           # rear sight, either side of the notch
        B(0.45, -3.2, 1.6, 1.7, -2.2, 3.0, "sight"),
        B(-0.45, -2.7, 1.6, 0.45, -2.2, 3.0, "sight"),
        B(-0.4, -3.1, -15.2, 0.4, -2.2, -14.0, "front_sight"),
    ])
    barrel = P("barrel", (0, 0, 0), [
        B(-1.0, -0.6, -16.6, 1.0, 1.0, -15.8, "bore"),
        B(-1.4, -1.6, -6.8, -1.2, 0.4, -2.2, "brass_hood"),      # barrel hood seen through the port
    ])
    trigger = P("trigger", (0, 3.4, -4.8), [
        B(-0.5, 0, -0.7, 0.5, 2.8, 0.3, "polymer_dark"),
        B(-0.2, 0.4, -0.9, 0.2, 2.0, -0.7, "steel_dark"),        # the safety blade
    ])
    gun = P("gun", (0, 0, 0), [], [frame, slide, barrel, trigger])
    anchors = {
        "sight": (0, -3.0, 3.0), "front_sight": (0, -3.0, -15.0), "muzzle": (0, 0.2, -16.6), "port": (-2.6, -0.6, -4.5),
        "grip": (0, 8.0, 2.6), "support": (0, 8.0, 2.6), "mag": (0, 16.0, 4.0), "slide_rear": (0, -1.0, 3.6),
    }
    return gun, anchors, 160


def revolver():
    """A .357 double action revolver: blued steel, a four inch barrel with a full underlug and a
    ventilated rib, a fluted six-shot cylinder that swings out to the left, walnut grips."""
    rounds = []
    speedloader_rounds = []
    for i in range(6):
        a = math.radians(i * 60)
        cx, cy = math.sin(a) * 1.55, -math.cos(a) * 1.55
        # A case head in each chamber, flush with the back of the cylinder.
        rounds.append(P("round%d" % i, (cx, cy, 3.4), [B(-0.55, -0.55, 0.0, 0.55, 0.55, 0.25, "brass_head")]))
        speedloader_rounds.append(P("sl_round%d" % i, (cx, cy, 0), [
            B(-0.5, -0.5, -4.6, 0.5, 0.5, 0.0, "brass"),
            B(-0.45, -0.45, -5.6, 0.45, 0.45, -4.6, "lead"),
        ]))
    cylinder = P("cylinder", (0, 0, 0), [
        B(-2.3, -0.95, -3.4, 2.3, 0.95, 3.4, "cylinder"),
        B(-0.95, -2.3, -3.4, 0.95, 2.3, 3.4, "cylinder"),
        B(-1.85, -1.85, -3.3, 1.85, 1.85, 3.3, "cylinder"),
    ], [
        P("cyl45", (0, 0, 0), [B(-1.7, -1.7, -3.35, 1.7, 1.7, 3.35, "cylinder")], rot=(0, 0, math.pi / 4)),
        P("ejector", (0, 0, 0), [
            B(-0.35, -0.35, -8.8, 0.35, 0.35, -3.4, "steel_bright"),   # the ejector rod, under the barrel
            B(-0.6, -0.6, -9.3, 0.6, 0.6, -8.8, "steel_knurl"),
            B(-1.2, -1.2, 3.3, 1.2, 1.2, 3.55, "steel_bright"),        # the star
        ]),
    ] + rounds + [
        # The speedloader rides on the cylinder's axis, so it always lines up with the chambers.
        P("speedloader", (0, 0, 3.6), [
            B(-1.3, -1.3, 0.0, 1.3, 1.3, 1.4, "polymer_dark"),
            B(-0.7, -0.7, 1.4, 0.7, 0.7, 3.0, "steel_knurl"),    # the twist knob
        ], speedloader_rounds),
    ])
    # The crane hinges on a pin low on the left front of the frame; the cylinder sits on it.
    crane = P("crane", (1.6, 3.0, 0), [
        B(-0.6, -0.6, -6.6, 0.6, 0.2, -5.6, "blued"),
    ], [P("cyl_mount", (-1.6, -1.4, -2.2), [], [cylinder])])
    frame = P("frame", (0, 0, 0), [
        B(-1.7, -3.2, -6.4, 1.7, -2.2, 1.8, "blued"),            # top strap
        B(-1.9, 2.4, -6.4, 1.9, 3.8, 1.2, "blued"),              # under the cylinder
        B(-2.3, -2.6, 1.2, 2.3, 3.4, 3.0, "blued"),              # recoil shield
        B(-1.9, -2.6, -7.4, 1.9, 1.2, -6.4, "blued"),            # front of the window
        B(-1.2, -3.8, 0.8, -0.35, -3.2, 2.0, "blued"),           # rear sight
        B(0.35, -3.8, 0.8, 1.2, -3.2, 2.0, "blued"),
        B(-0.35, -3.4, 0.8, 0.35, -3.2, 2.0, "blued"),
        B(1.9, -1.4, 0.0, 2.25, -0.4, 1.4, "steel_knurl"),       # cylinder release (left side)
        B(-0.7, 3.8, -5.0, 0.7, 7.6, -4.0, "blued"),             # trigger guard
        B(-0.7, 6.8, -5.0, 0.7, 7.6, 0.8, "blued"),
    ])
    barrel = P("barrel", (0, 0, 0), [
        B(-1.05, -1.5, -22.0, 1.05, 0.6, -7.4, "blued"),
        B(-1.05, 0.6, -22.0, 1.05, 2.3, -9.4, "blued"),          # full underlug
        B(-0.75, -2.4, -22.0, 0.75, -1.5, -7.4, "rib"),          # ventilated rib
        B(-0.4, -3.6, -21.4, 0.4, -2.4, -19.2, "front_sight"),
        B(-0.85, -1.3, -22.4, 0.85, 0.4, -22.0, "bore"),
    ])
    grip = P("grip", (0, 3.2, 2.0), [
        B(-2.5, 0, -0.9, 2.5, 10.8, 4.6, "walnut_grip"),
        B(-1.3, -0.4, 4.0, 1.3, 10.4, 5.0, "blued"),             # backstrap
        B(-1.4, 10.4, -0.6, 1.4, 11.2, 4.8, "blued"),            # butt
        B(-2.6, 4.8, 1.4, 2.6, 5.6, 2.2, "screw"),               # grip screw
    ], rot=(0.42, 0, 0))
    trigger = P("trigger", (0, 3.7, -2.2), [B(-0.5, 0, -0.6, 0.5, 3.0, 0.5, "steel_bright")])
    hammer = P("hammer", (0, -0.8, 2.6), [
        B(-0.6, -2.0, -0.3, 0.6, 0.6, 1.2, "case_hardened"),
        B(-0.6, -2.8, 0.6, 0.6, -2.0, 2.4, "steel_knurl"),       # spur
    ])
    gun = P("gun", (0, 0, 0), [], [frame, barrel, grip, trigger, hammer, crane])
    anchors = {
        "sight": (0, -3.6, 2.0), "front_sight": (0, -3.6, -20.0), "muzzle": (0, -0.4, -22.4), "port": (0, 0, 0),
        "grip": (0, 9.0, 4.4), "support": (0, 9.0, 4.4), "cylinder": (0, 1.6, -2.2), "crane_pin": (1.6, 3.0, 0),
        "knob": (0, 1.6, 3.8),
    }
    return gun, anchors, 192


def pump_shotgun():
    """A 12 gauge pump-action: blued receiver and barrel with a brass bead, a tube magazine, a
    grooved walnut forend that slides, and a walnut stock with a rubber recoil pad."""
    stock = P("stock", (0, 1.0, 13.0), [
        B(-1.7, -1.6, 0, 1.7, 4.0, 8.0, "walnut"),               # wrist
        B(-1.9, -2.2, 8.0, 1.9, 6.0, 20.0, "walnut"),
        B(-1.95, -2.4, 20.0, 1.95, 7.6, 30.0, "walnut"),
        B(-2.0, -2.6, 30.0, 2.0, 8.0, 31.6, "rubber"),           # recoil pad
    ], rot=(0.10, 0, 0))
    forend = P("forend", (0, 0, 0), [
        B(-1.9, 0.0, -32.0, 1.9, 3.6, -16.0, "walnut_grooved"),
        B(-1.4, 0.2, -16.0, 1.4, 1.4, -9.0, "steel_dark"),       # action bars
    ])
    receiver = P("receiver", (0, 0, 0), [
        B(-1.9, -2.2, -7.0, 1.9, 3.2, 13.0, "blued"),
        B(-1.95, -1.4, -2.0, -1.9, 0.6, 5.0, "port"),            # ejection port (right side)
        B(-1.2, 3.2, -2.0, 1.2, 3.3, 6.0, "port"),               # loading port (underneath)
        B(-0.8, 3.2, 7.0, 0.8, 6.6, 8.0, "steel_dark"),          # trigger guard
        B(-0.8, 5.8, 7.0, 0.8, 6.6, 13.0, "steel_dark"),
        B(-2.0, 3.8, 11.0, 2.0, 4.4, 11.8, "steel_dark"),        # cross-bolt safety
        B(1.9, 3.0, 5.6, 2.1, 3.6, 7.0, "steel_dark"),           # action release (left)
    ])
    barrel = P("barrel", (0, 0, 0), [
        B(-0.95, -1.7, -76.0, 0.95, 0.2, -7.0, "blued"),
        B(-0.4, -2.4, -75.0, 0.4, -1.7, -74.2, "bead"),
        B(-0.95, -1.7, -76.4, 0.95, 0.2, -76.0, "bore"),
        B(-0.85, 0.4, -62.0, 0.85, 2.2, -7.0, "blued"),          # magazine tube
        B(-1.0, 0.25, -64.0, 1.0, 2.35, -62.0, "steel_knurl"),   # magazine cap
        B(-0.95, 0.2, -66.0, 0.95, 0.6, -64.0, "blued"),         # barrel ring
    ])
    trigger = P("trigger", (0, 3.4, 9.6), [B(-0.45, 0, -0.5, 0.45, 2.6, 0.4, "steel_bright")])
    shell = P("shell", (0, 0, 0), [
        B(-0.85, -0.85, -2.4, 0.85, 0.85, 2.0, "hull_red"),
        B(-0.9, -0.9, 2.0, 0.9, 0.9, 2.8, "brass"),
    ])
    gun = P("gun", (0, 0, 0), [], [receiver, barrel, forend, stock, trigger, shell])
    anchors = {
        "sight": (0, -2.4, 13.0), "front_sight": (0, -2.4, -74.6), "muzzle": (0, -0.75, -76.4), "port": (-1.9, -0.4, 1.5),
        "grip": (0, 4.0, 16.0), "support": (0, 4.0, -24.0), "load": (0, 3.4, 2.0), "shell": (0, 0, 2.4),
    }
    return gun, anchors, 112


def hunting_rifle():
    """A bolt-action .308 deer rifle: a long blued barrel, a walnut stock with a cheekpiece and
    checkered grip, a scope in rings, and a bolt with a round knob."""
    stock = P("stock", (0, 0, 0), [
        B(-1.8, 0.6, -44.0, 1.8, 3.4, -8.0, "walnut"),           # forend
        B(-2.0, 0.2, -8.0, 2.0, 4.2, 12.0, "walnut"),            # action
        B(-0.8, 4.2, -4.0, 0.8, 4.6, 6.0, "steel_dark"),         # floorplate
        B(-0.8, 4.2, 6.0, 0.8, 7.4, 7.0, "steel_dark"),          # trigger guard
        B(-0.8, 6.6, 7.0, 0.8, 7.4, 12.0, "steel_dark"),
    ], [
        P("butt", (0, 1.0, 12.0), [
            B(-1.8, -0.8, 0, 1.8, 5.6, 8.0, "walnut_check"),     # wrist (checkered)
            B(-1.9, -1.8, 8.0, 1.9, 7.0, 20.0, "walnut"),
            B(-1.95, -2.4, 20.0, 1.95, 8.6, 32.0, "walnut"),
            B(1.95, -1.8, 18.0, 2.3, 2.6, 28.0, "walnut"),       # cheekpiece (left)
            B(-2.0, -2.6, 32.0, 2.0, 9.0, 33.6, "rubber"),
        ], rot=(0.08, 0, 0)),
    ])
    barrel = P("barrel", (0, 0, 0), [
        B(-0.8, -0.8, -84.0, 0.8, 0.8, -8.0, "blued"),
        B(-0.7, -0.7, -84.4, 0.7, 0.7, -84.0, "bore"),
    ])
    receiver = P("receiver", (0, 0, 0), [
        B(-1.4, -1.6, -8.0, 1.4, 1.2, 10.0, "blued"),
        B(-1.45, -1.4, -2.0, -1.4, 0.4, 4.0, "port"),
        B(1.4, -0.6, 4.0, 1.7, 0.2, 7.0, "steel_dark"),          # safety (left)
    ])
    handle = P("handle", (0, 0, 9.0), [
        B(-4.2, -0.6, -0.5, -0.8, 0.2, 0.5, "steel_bright"),
        B(-5.6, -0.3, -0.9, -4.0, 1.3, 0.7, "steel_bright"),     # the knob
    ])
    bolt = P("bolt", (0, -0.6, 0), [
        B(-0.85, -0.85, -0.5, 0.85, 0.85, 10.0, "steel_bright"),
        B(-0.95, -0.95, 10.0, 0.95, 0.95, 11.6, "blued"),        # shroud
    ], [handle])
    scope = P("scope", (0, 0, 0), [
        B(-1.15, -4.9, -10.0, 1.15, -2.6, 10.0, "scope"),
        B(-1.8, -5.5, -17.0, 1.8, -2.0, -10.0, "scope"),         # objective bell
        B(-1.7, -5.4, -17.2, 1.7, -2.1, -17.0, "lens"),
        B(-1.55, -5.3, 10.0, 1.55, -2.2, 15.0, "scope"),         # eyepiece
        B(-1.4, -5.15, 15.0, 1.4, -2.35, 15.2, "lens"),
        B(-0.75, -6.2, -1.2, 0.75, -4.9, 1.2, "turret"),         # elevation turret
        B(-2.4, -4.5, -1.2, -1.15, -3.0, 1.2, "turret"),         # windage turret (right)
        B(-1.0, -2.6, -5.0, 1.0, -1.6, -3.6, "steel_dark"),      # rings
        B(-1.0, -2.6, 4.0, 1.0, -1.6, 5.4, "steel_dark"),
        B(-1.25, -5.0, -5.0, 1.25, -4.7, -3.6, "steel_dark"),
        B(-1.25, -5.0, 4.0, 1.25, -4.7, 5.4, "steel_dark"),
    ])
    trigger = P("trigger", (0, 4.2, 8.6), [B(-0.45, 0, -0.5, 0.45, 2.4, 0.4, "steel_bright")])
    rnd = P("round", (0, 0, 0), [
        B(-0.55, -0.55, -3.0, 0.55, 0.55, 2.6, "brass"),
        B(-0.4, -0.4, -4.4, 0.4, 0.4, -3.0, "copper"),
    ])
    gun = P("gun", (0, 0, 0), [], [stock, barrel, receiver, bolt, scope, trigger, rnd])
    anchors = {
        "sight": (0, -3.75, 15.0), "front_sight": (0, -3.75, -17.0), "muzzle": (0, 0, -84.4), "port": (-1.4, -0.5, 1.0),
        "grip": (0, 4.6, 16.0), "support": (0, 3.4, -24.0), "load": (0, -1.6, 1.0), "bolt_knob": (-4.8, -0.1, 9.0),
        "round": (0, 0, 2.6),
    }
    return gun, anchors, 128


def assault_rifle():
    """A 5.56 carbine on the familiar pattern: anodised upper and lower, a free-floating slotted
    handguard, a front sight post and flip-up rear aperture, a curved magazine, a collapsible stock."""
    mag = P("magazine", (0, 2.4, -1.4), [
        B(-1.2, 0.0, -2.4, 1.2, 6.0, 2.6, "mag_alu"),
    ], [
        P("mag_low", (0, 6.0, 0), [B(-1.2, 0.0, -2.0, 1.2, 6.5, 2.8, "mag_alu"),
                                   B(-1.35, 6.5, -2.2, 1.35, 7.3, 3.0, "polymer_dark")], rot=(-0.30, 0, 0)),
        P("mag_round", (0, 0, 0), [B(-0.55, -0.6, -2.2, 0.55, 0.2, 2.0, "brass"), B(-0.4, -0.55, -3.0, 0.4, 0.15, -2.2, "copper")]),
    ])
    grip = P("grip", (0, 2.6, 6.6), [
        B(-1.3, 0, -1.2, 1.3, 8.0, 2.6, "grip"),
        B(-1.35, 7.6, -1.4, 1.35, 8.2, 2.8, "polymer_dark"),
    ], rot=(0.38, 0, 0))
    lower = P("lower", (0, 0, 0), [
        B(-1.45, 0.4, -4.0, 1.45, 2.8, 12.0, "alu"),
        B(-1.6, 0.4, -4.2, 1.6, 4.6, 0.8, "alu"),                # magazine well
        B(-0.7, 2.8, 2.0, 0.7, 5.8, 3.0, "alu"),                 # trigger guard
        B(-0.7, 5.2, 3.0, 0.7, 5.8, 7.0, "alu"),
        B(1.45, 1.2, 0.8, 1.75, 2.2, 2.6, "steel_dark"),         # bolt catch (left)
        B(-1.75, 2.0, -1.2, -1.45, 3.0, 0.0, "steel_dark"),      # magazine release (right)
        B(1.45, 1.0, 7.4, 1.8, 1.8, 9.0, "steel_dark"),          # selector (left)
    ], [grip, mag])
    upper = P("upper", (0, 0, 0), [
        B(-1.5, -2.4, -5.4, 1.5, 0.4, 13.0, "alu"),
        B(-1.1, -3.4, -5.4, 1.1, -2.4, 9.6, "rail"),             # top rail
        B(-1.55, -1.8, 1.0, -1.5, 0.0, 8.0, "port"),             # ejection port (right)
        B(-2.1, -1.6, 9.6, -1.5, -0.6, 11.4, "steel_dark"),      # forward assist (right)
        B(-1.0, -5.4, 9.6, 1.0, -3.4, 11.4, "alu"),              # rear sight base
        B(-0.8, -6.6, 10.2, -0.3, -5.4, 10.8, "steel_dark"),     # aperture
        B(0.3, -6.6, 10.2, 0.8, -5.4, 10.8, "steel_dark"),
        B(-0.3, -6.6, 10.2, 0.3, -6.3, 10.8, "steel_dark"),
        B(-0.3, -5.7, 10.2, 0.3, -5.4, 10.8, "steel_dark"),
    ])
    handguard = P("handguard", (0, 0, 0), [
        B(-1.95, -3.0, -30.0, 1.95, 1.9, -5.4, "handguard"),
        B(-1.1, -3.4, -30.0, 1.1, -3.0, -5.4, "rail"),
    ])
    barrel = P("barrel", (0, 0, 0), [
        B(-0.6, -1.6, -44.0, 0.6, -0.4, -30.0, "blued"),
        B(-0.85, -1.85, -48.4, 0.85, -0.15, -44.0, "flash_hider"),
        B(-0.7, -1.7, -48.6, 0.7, -0.3, -48.4, "bore"),
        B(-0.7, -2.6, -35.8, 0.7, 0.2, -34.0, "blued"),          # front sight block
        B(-0.25, -6.7, -35.2, 0.25, -2.6, -34.6, "steel_dark"),  # front sight post
        B(-0.9, -6.0, -35.4, -0.6, -2.6, -34.4, "blued"),        # sight wings
        B(0.6, -6.0, -35.4, 0.9, -2.6, -34.4, "blued"),
    ])
    stock = P("stock", (0, 0, 0), [
        B(-1.0, -1.6, 13.0, 1.0, 0.6, 30.0, "alu"),              # buffer tube
        B(-1.6, -2.4, 20.0, 1.6, 2.6, 31.0, "polymer"),
        B(-1.3, 2.6, 22.0, 1.3, 6.4, 31.0, "polymer"),
        B(-1.7, -2.6, 31.0, 1.7, 6.6, 32.0, "rubber"),
    ])
    charging = P("charging_handle", (0, 0, 0), [
        B(-0.6, -2.3, 13.0, 0.6, -1.7, 14.6, "steel_dark"),
        B(-1.8, -2.4, 14.0, 1.8, -1.6, 14.8, "steel_dark"),      # the T handle
    ])
    carrier = P("bolt_carrier", (0, 0, 0), [B(-1.45, -1.6, 1.4, -1.0, -0.2, 7.6, "steel_bright")])
    trigger = P("trigger", (0, 2.8, 4.8), [B(-0.4, 0, -0.4, 0.4, 2.3, 0.4, "steel_dark")])
    gun = P("gun", (0, 0, 0), [], [lower, upper, handguard, barrel, stock, charging, carrier, trigger])
    anchors = {
        "sight": (0, -6.0, 10.8), "front_sight": (0, -6.0, -34.9), "muzzle": (0, -1.0, -48.6), "port": (-1.5, -0.9, 4.5),
        "grip": (0, 7.6, 9.4), "support": (0, 1.9, -18.0), "mag": (0, 14.0, -1.4), "charging": (0, -2.0, 14.4),
    }
    return gun, anchors, 128


GUNS = {
    "pistol": pistol,
    "revolver": revolver,
    "pump_shotgun": pump_shotgun,
    "hunting_rifle": hunting_rifle,
    "assault_rifle": assault_rifle,
}


# ------------------------------------------------------------------ texture packing

def pack(parts, tex_w):
    """Shelf-packs every box's UV footprint at whole-unit positions."""
    cubes = []

    def walk(p):
        cubes.extend(p.cubes)
        for c in p.children:
            walk(c)
    for p in parts:
        walk(p)
    # Wide enough for the longest box's strip (a long barrel).
    tex_w = max(tex_w, max(int(math.ceil(2 * (c.size[0] + c.size[2]))) for c in cubes))
    used = []
    x = y = row = 0
    for c in sorted(cubes, key=lambda c: -(c.size[2] + c.size[1])):
        w, h, d = c.size
        fw, fh = int(math.ceil(2 * (w + d))), int(math.ceil(d + h))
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
    return tex_w, max(u[1] + u[3] for u in used)


# ------------------------------------------------------------------ materials

def edges(ctx, width=0.35):
    """1 at the edges of a face, falling to 0 a little way in: where finishes wear."""
    w, h, d = ctx["size"]
    face = ctx["face"]
    cols, rows = {"top": (w, d), "bottom": (w, d), "front": (w, h), "back": (w, h), "left": (d, h), "right": (d, h)}[face]
    u = ctx["u"] * cols
    v = ctx["v"] * rows
    dist = np.minimum(np.minimum(u, cols - u), np.minimum(v, rows - v))
    return np.clip(1.0 - dist / width, 0, 1)


def scratches(pos, seed, amount=0.5):
    lines = ridged(pos * np.array([1.0, 3.0, 0.3]), 2.5, seed)
    return np.clip(lines * (vnoise(pos, 1.5, seed + 3) > 0.55) * amount, 0, 1)


def shade(c, normal):
    """A little baked light: tops brighter, bottoms darker, so the shape reads in any light."""
    k = 1.0 + (-normal[1]) * 0.08 + normal[0] * 0.02
    return c * k


def metal(ctx, base, wear, seed, brushed=True):
    pos = ctx["pos"]
    n = fbm(pos, 1.2, seed, 3)
    c = base * (0.88 + 0.22 * n[..., None])
    if brushed:
        c = c * (0.95 + 0.07 * vnoise(pos * np.array([0.15, 4.0, 4.0]), 0.6, seed + 1)[..., None])
    e = edges(ctx)
    c = mix(c, wear, e * 0.75)
    c = mix(c, wear * 1.15, scratches(pos, seed + 5, 0.45))
    return shade(c, ctx["normal"])


def polymer(ctx, base, seed):
    pos = ctx["pos"]
    c = base * (0.92 + 0.12 * vnoise(pos, 0.18, seed)[..., None])
    c = mix(c, base * 1.6, edges(ctx, 0.25) * 0.4)
    return shade(c, ctx["normal"])


def stipple(ctx, base, seed):
    pos = ctx["pos"]
    dots = vnoise(pos, 0.12, seed) > 0.58
    c = base * np.where(dots[..., None], 0.7, 1.0) * (0.95 + 0.1 * vnoise(pos, 0.5, seed + 1)[..., None])
    return shade(c, ctx["normal"])


def walnut(ctx, seed, grooves=False, checker=False):
    pos = ctx["pos"]
    # Grain runs along the length (z), with gentle waves and darker rings.
    warp = fbm(pos * np.array([1.0, 1.0, 0.2]), 2.0, seed, 3) * 3.0
    rings = np.sin((pos[..., 1] * 1.6 + pos[..., 0] * 0.9 + warp) * 2.2)
    grain = 0.5 + 0.5 * rings
    light, dark = col(132, 78, 42), col(70, 36, 18)
    c = mix(dark, light, grain * 0.7 + 0.3 * fbm(pos, 0.6, seed + 2, 2))
    c = c * (0.94 + 0.1 * vnoise(pos * np.array([3, 3, 0.15]), 0.4, seed + 4)[..., None])   # pores
    # Oil finish: a soft sheen, worn lighter at the edges.
    c = mix(c, c * 1.25, edges(ctx, 0.6) * 0.35)
    if grooves:
        ring = (np.abs(((pos[..., 2] + 100) % 1.6) - 0.8) < 0.28)
        c = np.where(ring[..., None], c * 0.55, c)
    if checker:
        a = ((pos[..., 2] + pos[..., 1]) * 3.0) % 1.0 < 0.22
        b = ((pos[..., 2] - pos[..., 1]) * 3.0) % 1.0 < 0.22
        c = np.where((a | b)[..., None], c * 0.6, c)
    return shade(c, ctx["normal"])


BLUED = col(38, 40, 48)
BLUED_WEAR = col(120, 124, 132)
NITRIDE = col(30, 31, 33)
STEEL_DARK = col(44, 45, 48)
ALU = col(52, 53, 55)
POLY = col(36, 36, 35)


def painter(ctx):
    mat, face, pos, u, v = ctx["mat"], ctx["face"], ctx["pos"], ctx["u"], ctx["v"]
    shape = pos.shape[:-1]
    if mat in ("blued", "rib", "cylinder", "case_hardened"):
        base = BLUED if mat != "case_hardened" else col(70, 62, 58)
        c = metal(ctx, base, BLUED_WEAR, 11)
        if mat == "rib" and face == "top":
            c = np.where((((pos[..., 2] + 100) % 1.0) < 0.5)[..., None], c * 0.7, c)   # anti-glare lines
        if mat == "cylinder" and face in ("left", "right", "top", "bottom"):
            flute = (ctx["v"] > 0.25) & (ctx["v"] < 0.75) & (ctx["u"] > 0.2) & (ctx["u"] < 0.75)
            c = np.where(flute[..., None], c * 0.62, c)
        if mat == "cylinder" and face in ("front", "back"):
            # The six chambers.
            for i in range(6):
                a = math.radians(i * 60)
                cx, cy = math.sin(a) * 1.55, -math.cos(a) * 1.55
                dist = np.sqrt((pos[..., 0] - cx) ** 2 + (pos[..., 1] - cy) ** 2)
                c = np.where((dist < 0.5)[..., None], col(12, 12, 14), c)
            dist = np.sqrt(pos[..., 0] ** 2 + pos[..., 1] ** 2)
            c = np.where((dist < 0.4)[..., None], col(80, 80, 86), c)
        return rgba(c)
    if mat in ("slide",):
        c = metal(ctx, NITRIDE, col(96, 98, 104), 21)
        if face in ("left", "right"):
            # Rear and front cocking serrations.
            z = pos[..., 2]
            serr = (((z + 100) % 0.75) < 0.3) & (((z > -1.2) & (z < 3.2)) | ((z > -15.0) & (z < -12.0))) & (pos[..., 1] < 0.6)
            c = np.where(serr[..., None], c * 0.45, c)
            if face == "left":
                # A stamped marking on the left flat.
                mark = (pos[..., 1] > -1.0) & (pos[..., 1] < -0.4) & (z > -11.5) & (z < -5.5) & (((z + 100) % 0.6) < 0.38)
                c = np.where(mark[..., None], col(150, 150, 150), c)
        if face == "front":
            dist = np.sqrt(pos[..., 0] ** 2 + (pos[..., 1] - 0.2) ** 2)
            c = np.where((dist < 0.55)[..., None], col(10, 10, 10), c)
        return rgba(c)
    if mat == "port":
        return rgba(np.broadcast_to(col(18, 18, 20), shape + (3,)) * (0.9 + 0.2 * vnoise(pos, 0.3, 31)[..., None]))
    if mat in ("brass_hood", "brass", "brass_head"):
        c = mix(col(176, 132, 56), col(226, 190, 108), fbm(pos, 0.8, 41, 2))
        c = mix(c, col(120, 86, 40), edges(ctx, 0.2) * 0.5)
        if mat == "brass_head" and face == "back":
            dist = np.sqrt((u - 0.5) ** 2 + (v - 0.5) ** 2)
            c = np.where((dist < 0.16)[..., None], col(190, 150, 90), c)    # primer
        return rgba(shade(c, ctx["normal"]))
    if mat == "copper":
        return rgba(shade(mix(col(160, 88, 52), col(206, 124, 76), fbm(pos, 0.5, 43, 2)), ctx["normal"]))
    if mat == "lead":
        return rgba(shade(mix(col(96, 98, 104), col(140, 142, 148), fbm(pos, 0.5, 45, 2)), ctx["normal"]))
    if mat == "hull_red":
        c = mix(col(150, 24, 22), col(190, 40, 34), fbm(pos, 0.6, 47, 2))
        if face == "front":
            dist = np.sqrt((u - 0.5) ** 2 + (v - 0.5) ** 2)
            c = np.where((((np.arctan2(v - 0.5, u - 0.5) * 6 / math.pi) % 1.0) < 0.15)[..., None] & (dist < 0.45)[..., None], c * 0.6, c)
        return rgba(shade(c, ctx["normal"]))
    if mat in ("polymer", "polymer_dark", "rail", "handguard"):
        base = POLY if mat != "polymer_dark" else col(26, 26, 26)
        c = polymer(ctx, base, 51)
        if mat == "rail" and face in ("top", "left", "right"):
            slot = (((pos[..., 2] + 100) % 1.6) < 0.7)
            c = np.where(slot[..., None], c * 0.5, c)
        if mat == "handguard" and face in ("left", "right", "bottom"):
            # Long slots along the sides.
            slot = (((pos[..., 2] + 100) % 4.0) < 2.6) & (np.abs(v - 0.5) < 0.18)
            c = np.where(slot[..., None], col(14, 14, 14), c)
        return rgba(c)
    if mat == "grip":
        c = stipple(ctx, POLY, 53)
        if face == "front":
            # Finger grooves.
            ring = np.abs(((pos[..., 1] + 100) % 2.6) - 1.3) < 0.25
            c = np.where(ring[..., None], c * 0.65, c)
        return rgba(c)
    if mat in ("mag_steel",):
        c = metal(ctx, col(46, 46, 50), col(110, 112, 118), 61)
        if face == "back":
            # Witness holes showing the rounds.
            hole = (np.abs(u - 0.5) < 0.12) & ((((pos[..., 1] + 100) % 1.4) < 0.5))
            c = np.where(hole[..., None], col(150, 112, 50), c)
        return rgba(c)
    if mat == "mag_alu":
        c = metal(ctx, col(48, 50, 46), col(108, 110, 102), 63, brushed=False)
        if face in ("left", "right"):
            rib = np.abs(u - 0.5) < 0.08
            c = np.where(rib[..., None], c * 1.25, c)
        return rgba(c)
    if mat == "alu":
        c = metal(ctx, ALU, col(118, 118, 116), 71, brushed=False)
        return rgba(c)
    if mat in ("steel_dark",):
        return rgba(metal(ctx, STEEL_DARK, col(110, 110, 112), 81))
    if mat in ("steel_bright", "screw"):
        c = metal(ctx, col(150, 152, 158), col(200, 202, 206), 83)
        return rgba(c)
    if mat == "steel_knurl":
        c = metal(ctx, col(120, 122, 128), col(180, 182, 188), 85)
        knurl = ((((pos[..., 0] + pos[..., 2] + 100) * 3) % 1.0) < 0.3) | ((((pos[..., 0] - pos[..., 2] + 100) * 3) % 1.0) < 0.3)
        return rgba(np.where(knurl[..., None], c * 0.6, c))
    if mat == "sight":
        c = polymer(ctx, col(22, 22, 22), 91)
        if face == "back":
            # White dots either side of the notch.
            for cx in (-1.1, 1.1):
                dist = np.sqrt((pos[..., 0] - cx) ** 2 + (pos[..., 1] + 2.7) ** 2)
                c = np.where((dist < 0.28)[..., None], col(235, 235, 228), c)
        return rgba(c)
    if mat == "front_sight":
        c = metal(ctx, col(30, 30, 30), col(90, 90, 90), 93)
        if face == "back":
            top = pos[..., 1].min()
            dist = np.sqrt(pos[..., 0] ** 2 + (pos[..., 1] - (top + 0.45)) ** 2)
            c = np.where((dist < 0.3)[..., None], col(240, 240, 230), c)
        return rgba(c)
    if mat == "bead":
        return rgba(shade(mix(col(200, 160, 80), col(250, 220, 150), fbm(pos, 0.2, 95, 2)), ctx["normal"]))
    if mat == "bore":
        c = metal(ctx, BLUED, BLUED_WEAR, 97)
        if face == "front":
            dist = np.sqrt((u - 0.5) ** 2 + (v - 0.5) ** 2)
            c = np.where((dist < 0.32)[..., None], col(6, 6, 6), c)
        return rgba(c)
    if mat == "flash_hider":
        c = metal(ctx, col(34, 34, 36), col(90, 90, 94), 99)
        if face in ("left", "right", "top", "bottom"):
            slot = (np.abs(u - 0.5) < 0.12) & (v < 0.75)
            c = np.where(slot[..., None], col(8, 8, 8), c)
        return rgba(c)
    if mat in ("walnut", "walnut_grip", "walnut_grooved", "walnut_check"):
        c = walnut(ctx, 101 if mat != "walnut_grip" else 103, grooves=mat == "walnut_grooved",
                   checker=mat in ("walnut_check", "walnut_grip"))
        return rgba(c)
    if mat == "rubber":
        c = col(24, 24, 24) * (0.9 + 0.15 * vnoise(pos, 0.2, 105)[..., None])
        if face == "back":
            c = np.where(((((pos[..., 1] + 100) % 1.2) < 0.35))[..., None], c * 0.6, c)
        return rgba(c)
    if mat == "scope":
        return rgba(metal(ctx, col(26, 26, 28), col(80, 80, 84), 107, brushed=False))
    if mat == "turret":
        c = metal(ctx, col(30, 30, 32), col(90, 90, 94), 109, brushed=False)
        ticks = ((((pos[..., 0] + pos[..., 2] + 100) * 2) % 1.0) < 0.15)
        return rgba(np.where(ticks[..., None], col(200, 200, 200), c))
    if mat == "lens":
        d = np.sqrt((u - 0.5) ** 2 + (v - 0.5) ** 2)
        c = mix(col(40, 70, 90), col(8, 14, 24), d * 2)
        c = mix(c, col(180, 210, 230), np.clip(1 - np.abs((u + v) - 0.7) * 6, 0, 1) * 0.6)   # a glint
        return rgba(c)
    raise ValueError("unknown material " + mat)


def build(name, factory):
    gun, anchors, tex_w = factory()
    tex_w, tex_h = pack([gun], tex_w)
    tex_h = int(math.ceil(tex_h / 16.0) * 16)
    model = g.to_json([gun], tex_w, tex_h)
    model["anchors"] = {k: list(v) for k, v in anchors.items()}
    path = os.path.join(ASSETS, "models/entity/gun", name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(model, f, indent=1)
    g.paint([gun], tex_w, tex_h, painter, os.path.join(ASSETS, "textures/entity/gun", name + ".png"))
    print("%-14s %4d x %4d px" % (name, tex_w * S, tex_h * S))


def main():
    only = os.environ.get("ONLY")
    for name, factory in GUNS.items():
        if not only or only == name:
            build(name, factory)


if __name__ == "__main__":
    main()
