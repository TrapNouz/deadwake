#!/usr/bin/env python3
"""Synthesises the airdrop sounds:
  - the cargo plane: four turboprops heard from the ground, a deep throbbing drone. Each engine is a
    propeller tone (blade passes at about 68 Hz, with harmonics) plus turbine whine, each a little
    detuned from the others so they beat slowly against each other, over a broad rushing roar. A
    seamless 4 second loop (every layer is built round the loop).
  - the crate landing: a heavy wooden crash, the boards creaking and settling.

    python3 tools/generate_airdrop_sounds.py [repo root]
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

OUT = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds/event")
SOUNDS_JSON = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds.json")
LOOP = 4.0


def plane(rng):
    n = int(LOOP * SR)
    t = np.arange(n) / SR
    out = np.zeros(n)
    # Frequencies are whole cycles in the loop (multiples of 0.25 Hz), so it repeats without a seam.
    for k, base in enumerate((68.0, 68.5, 67.25, 68.75)):
        for h, level in ((1, 1.0), (2, 0.55), (3, 0.3), (4, 0.16), (6, 0.08)):
            out += level * np.sin(2 * np.pi * base * h * t + rng.uniform(0, 6.28))
        out += 0.05 * np.sin(2 * np.pi * (1450.0 + 25 * k) * t)              # turbine whine
    # The roar of the air, filtered through the spectrum so it loops.
    roar = band(rng.standard_normal(n), 60, 900) * 2.2 + band(rng.standard_normal(n), 900, 4000) * 0.4
    # Distance takes the top off, and the throb swells slowly as the engines beat.
    swell = 1.0 + 0.12 * np.sin(2 * np.pi * 0.5 * t)
    out = (out * 0.6 + roar) * swell
    out = band(out, 30, 3000)
    out -= out.mean()
    return out / np.max(np.abs(out)) * 10 ** (-3 / 20)


def crate_land(rng):
    n = int(1.6 * SR)
    t = np.arange(n) / SR
    out = np.zeros(n)
    # The impact: a deep thump and the crack of boards.
    thump = np.sin(2 * np.pi * 55 * t * (1 - 0.25 * t)) * np.exp(-t / 0.09)
    crack = band(rng.standard_normal(n), 300, 3500) * np.exp(-t / 0.03)
    out += thump * 1.6 + crack * 0.9
    # Wood knocking as it settles, and a creak.
    for k in range(5):
        at = int((0.08 + k * rng.uniform(0.05, 0.12)) * SR)
        m = int(0.08 * SR)
        knock = band(rng.standard_normal(m), 200, 2000) * np.exp(-np.arange(m) / SR / 0.012) * (0.5 / (k + 1))
        out[at:at + m] += knock[: n - at]
    creak_t = t[: int(0.5 * SR)]
    creak = np.sin(2 * np.pi * (320 + 40 * np.sin(2 * np.pi * 3 * creak_t)) * creak_t) * np.exp(-creak_t / 0.2) * 0.15
    at = int(0.35 * SR)
    out[at:at + len(creak)] += creak
    out -= out.mean()
    return out / np.max(np.abs(out)) * 10 ** (-2 / 20)


def main():
    os.makedirs(OUT, exist_ok=True)
    with open(SOUNDS_JSON) as f:
        sounds = json.load(f)
    write_ogg(os.path.join(OUT, "cargo_plane.ogg"), plane(np.random.default_rng(511)))
    sounds["event.cargo_plane"] = {"subtitle": "subtitles.deadwake.event.cargo_plane",
                                   "sounds": [{"name": "deadwake:event/cargo_plane"}]}
    files = []
    for v in range(3):
        write_ogg(os.path.join(OUT, "crate_land_%d.ogg" % (v + 1)), crate_land(np.random.default_rng(611 + v)))
        files.append("deadwake:event/crate_land_%d" % (v + 1))
    sounds["event.crate_land"] = {"subtitle": "subtitles.deadwake.event.crate_land", "sounds": files}
    with open(SOUNDS_JSON, "w") as f:
        json.dump(sounds, f, indent=2)
        f.write("\n")
    print("airdrop sounds written")


if __name__ == "__main__":
    main()
