#!/usr/bin/env python3
"""Synthesises every gun sound: the shots and all the handling (magazines, slides, cylinders, pump,
bolt, brass), from filtered noise and resonances, so there is nothing to license.

A shot is built the way one sounds outdoors from behind the gun:
  - the crack: a split-millisecond broadband snap (the bullet breaking the sound barrier, sharp for
    rifles, slight for pistol rounds);
  - the blast: the muzzle's boom, a low thump and a burst of rumbling noise, longer and deeper for
    bigger cartridges;
  - the action: the slide or bolt carrier cycling a few milliseconds later (not for revolvers);
  - the tail: the shot rolling off the land, slapback echoes and a long low decay.
Handling sounds are struck and scraped metal and polymer: inharmonic ringing partials for steel,
higher brighter ones for brass, dull thuds for polymer.

Three variations of each, mono so the game places them in 3D.

Run from the repository root:  python3 tools/generate_gun_sounds.py .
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

OUT = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds/gun")
SOUNDS_JSON = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds.json")
VARIANTS = 3


def silence(seconds):
    return np.zeros(int(seconds * SR))


def at(out, sound, seconds, gain=1.0):
    i = int(seconds * SR)
    n = min(len(sound), len(out) - i)
    if n > 0:
        out[i:i + n] += sound[:n] * gain


def add(*parts):
    """Mixes sounds of different lengths, each from the start."""
    n = max(len(p) for p in parts)
    out = np.zeros(n)
    for p in parts:
        out[:len(p)] += p
    return out


def decay(n, seconds):
    t = np.arange(n) / SR
    return np.exp(-t / max(seconds, 1e-4))


def attack(n, seconds):
    k = max(1, int(seconds * SR))
    a = np.ones(n)
    a[:k] = np.linspace(0, 1, k)
    return a


def ring(rng, partials, seconds, length=None, spread=0.02):
    """Struck metal: decaying sine partials (frequency, relative level), slightly detuned."""
    length = length or seconds * 5
    n = int(length * SR)
    t = np.arange(n) / SR
    out = np.zeros(n)
    for f, level in partials:
        f = f * (1 + rng.uniform(-spread, spread))
        out += np.sin(2 * np.pi * f * t + rng.uniform(0, 6.28)) * level * np.exp(-t / (seconds * rng.uniform(0.7, 1.2)))
    return out


def click(rng, low, high, seconds, length=0.06):
    n = int(length * SR)
    return band(rng.standard_normal(n), low, high) * decay(n, seconds) * attack(n, 0.0004)


def scrape(rng, low, high, length, grain=0.004):
    """Metal sliding on metal: noise through a band, chattering."""
    n = int(length * SR)
    s = band(rng.standard_normal(n), low, high)
    chatter = np.repeat(rng.uniform(0.4, 1.0, n // int(grain * SR) + 1), int(grain * SR))[:n]
    env = np.sin(np.linspace(0, np.pi, n)) ** 0.6
    return s * chatter * env


def thud(rng, freq, seconds, length=0.15):
    n = int(length * SR)
    t = np.arange(n) / SR
    return np.sin(2 * np.pi * freq * t * (1 - 0.3 * t / length)) * decay(n, seconds) + 0.3 * band(rng.standard_normal(n), 80, 600) * decay(n, seconds * 0.5)


def steel(rng, base=2400, seconds=0.025):
    return add(ring(rng, [(base, 1.0), (base * 1.47, 0.6), (base * 2.09, 0.4), (base * 2.76, 0.25)], seconds), click(rng, 1500, 9000, 0.002) * 0.6)


def brass(rng, seconds=0.07):
    return ring(rng, [(4200, 1.0), (6100, 0.7), (8300, 0.4), (11200, 0.2)], seconds)


def poly(rng, seconds=0.02):
    return add(click(rng, 300, 2500, seconds), thud(rng, rng.uniform(180, 260), seconds * 1.5, 0.08) * 0.5)


def norm(sig, peak_db):
    sig = sig - np.mean(sig)
    sig = sig / max(1e-9, np.max(np.abs(sig))) * 10 ** (peak_db / 20)
    fade = int(0.004 * SR)
    sig[-fade:] *= np.linspace(1, 0, fade)
    return sig


# ------------------------------------------------------------------ shots

def shot(rng, crack, blast_len, blast_freq, tail_len, action=None, low=60):
    length = tail_len + 0.3
    out = silence(length)
    # The crack.
    n = int(0.004 * SR)
    c = band(rng.standard_normal(n), 1800, 14000) * decay(n, 0.0007)
    at(out, c, 0.0, crack)
    # The blast: a falling thump and rumbling noise.
    n = int(blast_len * 3 * SR)
    t = np.arange(n) / SR
    sweep = np.sin(2 * np.pi * np.cumsum(blast_freq * (1.6 - 0.8 * np.minimum(t / blast_len, 1))) / SR)
    rumble = band(rng.standard_normal(n), low, 1400) * decay(n, blast_len * 0.6)
    mid = band(rng.standard_normal(n), 700, 4000) * decay(n, blast_len * 0.25)
    blast = sweep * decay(n, blast_len) * 1.4 + rumble * 1.6 + mid * 0.7
    at(out, blast * attack(n, 0.0008), 0.0006)
    # The action cycling.
    if action:
        at(out, action(rng), rng.uniform(0.012, 0.02), 0.25)
    # The tail: slapback off the land and a long low roll.
    n = int(tail_len * SR)
    roll = band(rng.standard_normal(n), 40, 900) * decay(n, tail_len * 0.3) * attack(n, 0.05)
    at(out, roll, 0.06, 0.55)
    for delay, gain in ((0.11 + rng.uniform(0, 0.04), 0.35), (0.27 + rng.uniform(0, 0.06), 0.22), (0.5 + rng.uniform(0, 0.1), 0.12)):
        echo = band(blast[: int(0.12 * SR)], 80, 1800)
        at(out, echo, delay, gain)
    return norm(out, -0.5)


def pistol_fire(rng):
    return shot(rng, 0.5, 0.05, 140, 0.9, action=lambda r: add(steel(r, 2600, 0.012), click(r, 800, 5000, 0.004) * 0.6))


def revolver_fire(rng):
    return shot(rng, 0.7, 0.075, 110, 1.1)


def shotgun_fire(rng):
    return shot(rng, 0.25, 0.13, 70, 1.4, low=40)


def rifle_fire(rng):
    return shot(rng, 1.0, 0.1, 90, 1.7, low=45)


def assault_rifle_fire(rng):
    return shot(rng, 0.85, 0.055, 120, 0.75, action=lambda r: add(steel(r, 2100, 0.01), click(r, 600, 4000, 0.003) * 0.5))


# ------------------------------------------------------------------ handling

def dry_fire(rng):
    out = silence(0.12)
    at(out, steel(rng, 3200, 0.012), 0.0, 1.0)
    at(out, click(rng, 2000, 9000, 0.002), 0.0, 0.8)
    return norm(out, -8)


def impact(rng):
    out = silence(0.35)
    at(out, thud(rng, 90, 0.04, 0.2), 0, 1.0)
    at(out, click(rng, 1200, 7000, 0.006, 0.1), 0, 0.8)
    for _ in range(6):
        at(out, click(rng, 2500, 9000, 0.003, 0.03), rng.uniform(0.02, 0.2), rng.uniform(0.1, 0.3))
    return norm(out, -4)


def mag_out(rng):
    out = silence(0.4)
    at(out, poly(rng), 0.0, 0.7)                                  # the release button
    at(out, scrape(rng, 1500, 6000, 0.07), 0.01, 0.35)            # sliding out of the well
    at(out, steel(rng, 1900, 0.03), 0.07, 0.4)
    return norm(out, -6)


def mag_in(rng):
    out = silence(0.4)
    at(out, scrape(rng, 1200, 5000, 0.06), 0.0, 0.35)
    at(out, steel(rng, 2300, 0.02), 0.06, 1.0)                    # seated
    at(out, thud(rng, 220, 0.02, 0.08), 0.06, 0.6)
    return norm(out, -5)


def slide_release(rng):
    out = silence(0.4)
    at(out, scrape(rng, 1200, 6000, 0.03), 0.0, 0.4)
    at(out, steel(rng, 1700, 0.05), 0.03, 1.0)                    # the slide slams home
    at(out, thud(rng, 160, 0.03, 0.12), 0.03, 0.5)
    return norm(out, -4)


def rifle_mag_out(rng):
    out = silence(0.45)
    at(out, click(rng, 1000, 6000, 0.004), 0.0, 0.8)
    at(out, scrape(rng, 900, 4500, 0.1), 0.01, 0.4)
    at(out, poly(rng, 0.03), 0.1, 0.5)
    return norm(out, -6)


def rifle_mag_in(rng):
    out = silence(0.45)
    at(out, scrape(rng, 900, 4000, 0.08), 0.0, 0.35)
    at(out, steel(rng, 1800, 0.025), 0.08, 1.0)
    at(out, poly(rng, 0.02), 0.08, 0.6)
    at(out, thud(rng, 150, 0.03, 0.1), 0.18, 0.5)                 # a slap on the base to be sure
    return norm(out, -5)


def charging_handle(rng):
    out = silence(0.6)
    at(out, scrape(rng, 1000, 6000, 0.12), 0.0, 0.5)              # back...
    at(out, steel(rng, 1500, 0.03), 0.12, 0.5)
    at(out, scrape(rng, 1400, 6500, 0.04), 0.2, 0.5)              # ...and it springs forward
    at(out, steel(rng, 1900, 0.05), 0.24, 1.0)
    at(out, thud(rng, 140, 0.03, 0.12), 0.24, 0.5)
    return norm(out, -4)


def cylinder_open(rng):
    out = silence(0.4)
    at(out, steel(rng, 3000, 0.012), 0.0, 0.7)                    # the latch
    at(out, scrape(rng, 1500, 5000, 0.06), 0.02, 0.3)
    at(out, steel(rng, 2200, 0.02), 0.08, 0.6)                    # the crane stops
    for k in range(4):
        at(out, brass(rng, 0.02), 0.09 + k * 0.012, 0.12)         # rounds rattle in the chambers
    return norm(out, -6)


def cylinder_close(rng):
    out = silence(0.35)
    at(out, scrape(rng, 1500, 5000, 0.04), 0.0, 0.3)
    at(out, steel(rng, 2500, 0.025), 0.04, 1.0)
    at(out, thud(rng, 200, 0.02, 0.08), 0.04, 0.4)
    return norm(out, -5)


def ejector(rng):
    out = silence(1.0)
    at(out, scrape(rng, 1500, 6000, 0.05), 0.0, 0.3)
    # Six empties tumbling out and bouncing on the ground.
    for k in range(6):
        t0 = 0.05 + rng.uniform(0, 0.08)
        for b in range(3):
            at(out, brass(rng, 0.05 / (b + 1)), t0 + 0.25 + b * rng.uniform(0.07, 0.12), 0.5 / (b + 1))
    return norm(out, -6)


def speedloader(rng):
    out = silence(0.5)
    at(out, scrape(rng, 2000, 7000, 0.08), 0.0, 0.4)              # rounds slide in
    for k in range(3):
        at(out, brass(rng, 0.015), 0.04 + k * 0.015, 0.2)
    at(out, click(rng, 1500, 6000, 0.005), 0.12, 0.7)             # the twist
    at(out, poly(rng, 0.02), 0.2, 0.5)
    return norm(out, -6)


def pump(rng):
    out = silence(0.55)
    at(out, scrape(rng, 900, 5000, 0.07), 0.0, 0.45)              # back
    at(out, steel(rng, 1500, 0.04), 0.07, 1.0)
    at(out, thud(rng, 130, 0.03, 0.12), 0.07, 0.6)
    at(out, scrape(rng, 900, 5000, 0.06), 0.16, 0.45)             # forward
    at(out, steel(rng, 1800, 0.04), 0.22, 1.0)
    at(out, thud(rng, 150, 0.03, 0.12), 0.22, 0.6)
    return norm(out, -3)


def shell_insert(rng):
    out = silence(0.3)
    at(out, scrape(rng, 700, 4000, 0.05), 0.0, 0.5)               # pushed past the lifter
    at(out, poly(rng, 0.02), 0.05, 0.7)
    at(out, steel(rng, 2600, 0.015), 0.06, 0.6)                   # the shell latch
    return norm(out, -6)


def bolt_open(rng):
    out = silence(0.4)
    at(out, steel(rng, 2800, 0.015), 0.0, 0.8)                    # the handle lifts
    at(out, scrape(rng, 1200, 6000, 0.1), 0.04, 0.5)              # and slides back
    at(out, steel(rng, 2000, 0.03), 0.14, 0.7)
    return norm(out, -5)


def bolt_close(rng):
    out = silence(0.4)
    at(out, scrape(rng, 1200, 6000, 0.08), 0.0, 0.5)
    at(out, steel(rng, 2100, 0.03), 0.08, 0.9)
    at(out, steel(rng, 3000, 0.015), 0.14, 0.8)                   # the handle turns down and locks
    return norm(out, -5)


def round_insert(rng):
    out = silence(0.25)
    at(out, brass(rng, 0.03), 0.0, 0.7)
    at(out, scrape(rng, 1500, 6000, 0.04), 0.01, 0.3)
    at(out, click(rng, 2000, 7000, 0.004), 0.05, 0.6)
    return norm(out, -7)


def casing(rng):
    out = silence(0.6)
    t0 = 0.0
    for b in range(4):
        at(out, brass(rng, 0.06 / (b + 1)), t0, 1.0 / (b + 1))
        t0 += rng.uniform(0.06, 0.12) / (b + 1) ** 0.3
    return norm(out, -10)


def inspect_sound(rng):
    out = silence(0.5)
    at(out, scrape(rng, 400, 2500, 0.2), 0.0, 0.4)
    at(out, poly(rng, 0.02), 0.25, 0.5)
    return norm(out, -14)


SOUNDS = {
    "gun.pistol.fire": (pistol_fire, "pistol_fire"),
    "gun.revolver.fire": (revolver_fire, "revolver_fire"),
    "gun.shotgun.fire": (shotgun_fire, "shotgun_fire"),
    "gun.rifle.fire": (rifle_fire, "rifle_fire"),
    "gun.assault_rifle.fire": (assault_rifle_fire, "assault_rifle_fire"),
    "gun.dry_fire": (dry_fire, "dry_fire"),
    "gun.impact": (impact, "impact"),
    "gun.mag_out": (mag_out, "mag_out"),
    "gun.mag_in": (mag_in, "mag_in"),
    "gun.slide_release": (slide_release, "slide_release"),
    "gun.rifle_mag_out": (rifle_mag_out, "rifle_mag_out"),
    "gun.rifle_mag_in": (rifle_mag_in, "rifle_mag_in"),
    "gun.charging_handle": (charging_handle, "charging_handle"),
    "gun.cylinder_open": (cylinder_open, "cylinder_open"),
    "gun.cylinder_close": (cylinder_close, "cylinder_close"),
    "gun.ejector": (ejector, "ejector"),
    "gun.speedloader": (speedloader, "speedloader"),
    "gun.pump": (pump, "pump"),
    "gun.shell_insert": (shell_insert, "shell_insert"),
    "gun.bolt_open": (bolt_open, "bolt_open"),
    "gun.bolt_close": (bolt_close, "bolt_close"),
    "gun.round_insert": (round_insert, "round_insert"),
    "gun.casing": (casing, "casing"),
    "gun.inspect": (inspect_sound, "inspect"),
}


def main():
    os.makedirs(OUT, exist_ok=True)
    with open(SOUNDS_JSON) as f:
        sounds_json = json.load(f)
    for name, (make, path) in SOUNDS.items():
        files = []
        for v in range(VARIANTS):
            rng = np.random.default_rng(sum(map(ord, name)) * 131 + v)
            write_ogg(os.path.join(OUT, "%s_%d.ogg" % (path, v + 1)), make(rng))
            files.append("deadwake:gun/%s_%d" % (path, v + 1))
        sounds_json[name] = {"subtitle": "subtitles.deadwake." + name, "sounds": files}
        print("%-24s %d variants" % (name, VARIANTS))
    with open(SOUNDS_JSON, "w") as f:
        json.dump(sounds_json, f, indent=2)
        f.write("\n")


if __name__ == "__main__":
    main()
