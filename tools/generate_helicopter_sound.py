#!/usr/bin/env python3
"""Synthesises the helicopter's rotor loop: the heavy "chop" of the main rotor's blades slapping the
air (four blades, a little under 4.4 turns a second, so 17.5 slaps a second), the faster buzz of the
tail rotor, and the turbines' whine and roar underneath.

The loop is exactly 2 seconds of whole blade passes, and every layer is built round the loop
(noise is filtered through the spectrum, slaps wrap round the end), so it repeats without a seam.

Run from the repository root:  python3 tools/generate_helicopter_sound.py .
Needs numpy and ffmpeg (with the libvorbis encoder).
"""
import importlib.util
import json
import os
import sys

import numpy as np

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
_spec = importlib.util.spec_from_file_location("medical", os.path.join(os.path.dirname(os.path.abspath(__file__)), "generate_medical_sounds.py"))
med = importlib.util.module_from_spec(_spec)
sys.argv = sys.argv[:1] + [ROOT]
_spec.loader.exec_module(med)
SR, band, write_ogg = med.SR, med.band, med.write_ogg

OUT = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds/event/helicopter.ogg")
SOUNDS_JSON = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds.json")
LOOP = 2.0
BLADE_PASS = 17.5


def wrap_add(out, sound, at):
    n = len(out)
    start = int(round(at * SR)) % n
    idx = (np.arange(len(sound)) + start) % n
    np.add.at(out, idx, sound)


def rotor(rng):
    n = int(LOOP * SR)
    out = np.zeros(n)
    x = np.arange(int(0.09 * SR)) / SR
    # The main rotor's slaps: a low thump with a burst of broadband air, every 4th (the same blade)
    # a touch louder, so the rhythm has the lilt of a real rotor.
    slaps = int(LOOP * BLADE_PASS)
    for i in range(slaps):
        strength = (1.0 if i % 4 == 0 else 0.82) * rng.uniform(0.92, 1.05)
        thump = np.sin(2 * np.pi * (62 + rng.uniform(-3, 3)) * x) * np.exp(-x / 0.022)
        air = band(rng.standard_normal(len(x)), 120, 900) * np.exp(-x / 0.012)
        crack = band(rng.standard_normal(len(x)), 900, 3200) * np.exp(-x / 0.004) * 0.35
        wrap_add(out, strength * (1.3 * thump + 0.9 * air + crack), i / BLADE_PASS)
    # The tail rotor: a quicker, thinner buzz.
    tail = int(LOOP * 82)
    xt = np.arange(int(0.02 * SR)) / SR
    for i in range(tail):
        wrap_add(out, 0.12 * band(rng.standard_normal(len(xt)), 300, 2000) * np.exp(-xt / 0.004), i / 82.0)
    tt = np.arange(n) / SR
    # The turbines: a steady roar and a whine (whole cycles in the loop, so it stays seamless).
    roar = band(rng.standard_normal(n), 60, 700) * 0.35
    whine = 0.05 * np.sin(2 * np.pi * 1850 * tt) + 0.025 * np.sin(2 * np.pi * 3700 * tt) + 0.02 * np.sin(2 * np.pi * 925 * tt)
    hiss = band(rng.standard_normal(n), 2500, 7000) * 0.05
    out = out + roar + whine + hiss
    out -= np.mean(out)
    return out / np.max(np.abs(out)) * 10 ** (-3 / 20)


def main():
    rng = np.random.default_rng(4401)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    write_ogg(OUT, rotor(rng))
    with open(SOUNDS_JSON) as f:
        sounds = json.load(f)
    sounds["event.helicopter"] = {
        "subtitle": "subtitles.deadwake.event.helicopter",
        "sounds": [{"name": "deadwake:event/helicopter", "attenuation_distance": 16}],
    }
    with open(SOUNDS_JSON, "w") as f:
        json.dump(sounds, f, indent=2)
        f.write("\n")
    print("helicopter rotor loop written")


if __name__ == "__main__":
    main()
