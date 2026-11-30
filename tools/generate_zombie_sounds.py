"""Synthesises the crawler, runner and sburg voices, the distant horde and the fallen door crash.

Same approach as generate_medical_sounds.py (whose building blocks it uses): everything is built
from filtered noise, oscillators and resonances, so there is nothing to license. Voices are made
the way a throat makes them: a buzzing source (a rough pulse at the voice's pitch, plus breath
noise) shaped by formants (the resonances of a mouth), with jitter so no two are alike. Three
variations of each; mono so the game places them in 3D.

Run from the repository root:  python3 tools/generate_zombie_sounds.py .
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
SR, t, noise, band, env, place, finish, write_ogg = med.SR, med.t, med.noise, med.band, med.env, med.place, med.finish, med.write_ogg

OUT = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds")
SOUNDS_JSON = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds.json")
VARIANTS = 3


# ------------------------------------------------------------------ voice building blocks

def glottal(rng, seconds, f0, jitter=0.03, roughness=0.3):
    """A rough voiced source: a pulse train at a wandering pitch, with breath noise mixed in."""
    n = int(seconds * SR)
    if np.isscalar(f0):
        f0 = np.full(n, float(f0))
    wobble = 1 + jitter * np.cumsum(rng.standard_normal(n)) / np.sqrt(SR) * 8
    phase = np.cumsum(f0 * wobble) / SR
    pulse = (phase % 1.0)
    src = np.exp(-pulse * 9.0) - 0.11  # a sharp click each cycle, like vocal folds snapping shut
    src += roughness * rng.standard_normal(n) * (0.5 + 0.5 * np.sin(2 * np.pi * phase))
    return src


def formants(sig, peaks):
    """Shapes a source with mouth resonances: (frequency, width, gain) for each."""
    out = np.zeros_like(sig)
    for f, w, g in peaks:
        out += g * band(sig, f - w / 2, f + w / 2, soft=0.25)
    return out


def tremble(rng, n, rate, depth):
    x = np.arange(n) / SR
    return 1 + depth * np.sin(2 * np.pi * rate * x + rng.uniform(0, 6.28)) * (0.6 + 0.4 * np.sin(2 * np.pi * rate * 0.37 * x))


def reverb(sig, seconds=1.2, wet=0.35, rng=None):
    """A cheap room/outdoor tail: convolve with decaying noise."""
    rng = rng or np.random.default_rng(1)
    ir = rng.standard_normal(int(seconds * SR)) * np.exp(-np.arange(int(seconds * SR)) / (SR * seconds / 5))
    ir = band(ir, 150, 4000)
    tail = np.convolve(sig, ir)[: len(sig) + len(ir) - 1]
    out = np.zeros(len(tail))
    out[: len(sig)] += sig * (1 - wet)
    tail = tail / (np.max(np.abs(tail)) or 1) * (np.max(np.abs(sig)) or 1)
    return out + tail * wet


# ------------------------------------------------------------------ sounds

def crawler_ambient(rng):
    """A low, wet, broken groan from a throat full of rot, catching and rattling."""
    dur = rng.uniform(1.3, 1.8)
    n = int(dur * SR)
    f0 = np.linspace(rng.uniform(85, 100), rng.uniform(65, 80), n)
    src = glottal(rng, dur, f0, jitter=0.06, roughness=0.55)
    v = formants(src, [(480, 260, 1.0), (900, 300, 0.6), (2300, 600, 0.2)])
    # The rattle: the voice breaks up into a gargle.
    rattle = (np.sin(2 * np.pi * 17 * np.arange(n) / SR) > 0.2).astype(float) * 0.5 + 0.5
    v *= rattle * env(n, 0.12, dur * 0.6, 0.3, 0.3) * tremble(rng, n, 3.1, 0.3)
    v += 0.25 * band(noise(rng, dur), 200, 900) * env(n, 0.05, 0.4, 0.1, 0.2)
    return finish(v, -6)


def crawler_drag(rng):
    """Cloth and flesh scraping over the ground as it pulls itself along."""
    dur = rng.uniform(0.3, 0.45)
    n = int(dur * SR)
    s = band(noise(rng, dur), 250, 2600) * env(n, 0.04, 0.18, 0.15, 0.1)
    grit = (rng.random(n) > 0.995) * rng.standard_normal(n) * 3
    s += band(grit, 1500, 6000)
    return finish(s, -10)


def runner_ambient(rng):
    """Ragged, panting snarls: quick breaths in and out through bared teeth."""
    dur = 1.1
    out = np.zeros(int(dur * SR))
    at = 0.0
    while at < dur - 0.2:
        b = rng.uniform(0.12, 0.2)
        n = int(b * SR)
        f0 = np.linspace(rng.uniform(150, 190), rng.uniform(120, 150), n)
        v = formants(glottal(rng, b, f0, 0.05, 0.9), [(700, 300, 1.0), (1250, 400, 0.7), (2800, 900, 0.4)])
        v += 0.6 * band(noise(rng, b), 1200, 5000)
        place(out, v * env(n, 0.02, b * 0.5, 0.2, 0.03), at)
        at += b + rng.uniform(0.04, 0.12)
    return finish(out, -7)


def runner_scream(rng):
    """The shriek when it spots you: a voice torn ragged, rising, then cracking."""
    dur = rng.uniform(1.0, 1.3)
    n = int(dur * SR)
    x = np.arange(n) / SR
    f0 = 380 + 320 * np.clip(x / (dur * 0.35), 0, 1) - 120 * np.clip((x - dur * 0.6) / (dur * 0.4), 0, 1)
    src = glottal(rng, dur, f0, jitter=0.08, roughness=0.7)
    v = formants(src, [(950, 400, 1.0), (1700, 500, 0.8), (3200, 900, 0.5)])
    v = np.tanh(v * 3.5)  # strained to distortion
    v += 0.5 * band(noise(rng, dur), 2000, 7000) * env(n, 0.03, dur * 0.4, 0.2, 0.2)
    v *= env(n, 0.06, dur * 0.7, 0.4, 0.25) * tremble(rng, n, 9.0, 0.25)
    return finish(reverb(v, 0.8, 0.25, rng), -3)


def sburg_ambient(rng):
    """A deep, bubbling gurgle from a huge swollen belly, with slow wet pops."""
    dur = rng.uniform(1.8, 2.3)
    n = int(dur * SR)
    f0 = np.linspace(rng.uniform(55, 65), rng.uniform(45, 52), n)
    v = formants(glottal(rng, dur, f0, 0.04, 0.4), [(260, 160, 1.0), (520, 220, 0.6), (1100, 400, 0.15)])
    v *= env(n, 0.25, dur * 0.7, 0.4, 0.4) * tremble(rng, n, 2.2, 0.35)
    for _ in range(rng.integers(5, 10)):
        bub = rng.uniform(0.05, 0.12)
        bn = int(bub * SR)
        bx = np.arange(bn) / SR
        f = rng.uniform(120, 320)
        pop = np.sin(2 * np.pi * (f + 900 * bx) * bx) * np.exp(-bx / (bub * 0.25))
        place(v, 0.5 * pop, rng.uniform(0.1, dur - 0.15))
    return finish(v, -4)


def sburg_spit(rng):
    """Heaving up a glob: a rising, gargling retch, then the wet hurl, then a sizzle."""
    dur = 1.1
    n = int(dur * SR)
    out = np.zeros(n)
    heave = 0.55
    hn = int(heave * SR)
    f0 = np.linspace(60, 130, hn)
    g = formants(glottal(rng, heave, f0, 0.06, 0.8), [(350, 200, 1.0), (800, 300, 0.7)])
    g *= np.linspace(0.3, 1.0, hn) * (0.6 + 0.4 * (np.sin(2 * np.pi * 21 * np.arange(hn) / SR) > 0))
    place(out, g, 0.0)
    hurl = 0.25
    un = int(hurl * SR)
    h = band(noise(rng, hurl), 200, 2500) * env(un, 0.005, 0.08, 0.0, 0.02) * 2.0
    h += 0.8 * np.sin(2 * np.pi * 90 * np.arange(un) / SR) * env(un, 0.003, 0.05)
    place(out, h, heave)
    sizzle = band(noise(rng, 0.35), 3000, 9000) * env(int(0.35 * SR), 0.01, 0.15, 0.1, 0.1) * 0.4
    place(out, sizzle, heave + 0.12)
    return finish(out, -3)


def sburg_splat(rng):
    """The glob landing: a heavy wet splat, then hissing and crackling as it burns."""
    dur = 1.2
    n = int(dur * SR)
    out = np.zeros(n)
    splat = band(noise(rng, 0.2), 120, 2200) * env(int(0.2 * SR), 0.002, 0.05) * 2.5
    splat += np.sin(2 * np.pi * 70 * np.arange(int(0.2 * SR)) / SR) * env(int(0.2 * SR), 0.002, 0.04)
    place(out, splat, 0.0)
    hiss = band(noise(rng, dur - 0.05), 2500, 9000) * env(int((dur - 0.05) * SR), 0.05, 0.4, 0.1, 0.3) * 0.5
    place(out, hiss, 0.05)
    for _ in range(25):
        c = band(noise(rng, 0.01), 1500, 8000) * np.exp(-np.arange(int(0.01 * SR)) / (0.002 * SR))
        place(out, c * rng.uniform(0.3, 1.0), rng.uniform(0.1, dur - 0.05))
    return finish(out, -4)


def horde_distant(rng):
    """Many of them, far off: a swell of overlapping groans, softened by distance and echo."""
    dur = 4.0
    n = int(dur * SR)
    out = np.zeros(n)
    for _ in range(14):
        vd = rng.uniform(1.0, 2.2)
        vn = int(vd * SR)
        f0 = np.linspace(rng.uniform(80, 140), rng.uniform(60, 110), vn)
        v = formants(glottal(rng, vd, f0, 0.06, 0.6), [(rng.uniform(400, 600), 250, 1.0), (rng.uniform(850, 1100), 300, 0.5)])
        v *= env(vn, 0.3, vd * 0.6, 0.3, 0.4)
        place(out, v * rng.uniform(0.4, 1.0), rng.uniform(0.0, dur - vd))
    out = band(out, 80, 1400)  # distance takes the top off
    out *= np.concatenate([np.linspace(0, 1, n // 3), np.ones(n - n // 3 - n // 4), np.linspace(1, 0, n // 4)])
    return finish(reverb(out, 1.6, 0.5, rng)[:n + int(0.8 * SR)], -5)


def door_fall(rng):
    """A door slamming flat onto the floor: a deep wooden boom, a slap, rattling and settling."""
    dur = 1.0
    n = int(dur * SR)
    out = np.zeros(n)
    x = np.arange(int(0.5 * SR)) / SR
    boom = np.sin(2 * np.pi * (75 - 25 * x) * x) * np.exp(-x / 0.12)
    boom += 0.5 * np.sin(2 * np.pi * 190 * x) * np.exp(-x / 0.06)  # the panel's own ring
    place(out, boom * 1.4, 0.0)
    slap = band(noise(rng, 0.08), 300, 4000) * env(int(0.08 * SR), 0.001, 0.02) * 1.8
    place(out, slap, 0.0)
    # The bounce, and loose bits rattling.
    place(out, boom[: int(0.2 * SR)] * 0.35, 0.16)
    for _ in range(8):
        k = band(noise(rng, 0.03), 800, 5000) * env(int(0.03 * SR), 0.001, 0.008)
        place(out, k * rng.uniform(0.2, 0.6), rng.uniform(0.2, 0.7))
    return finish(out, -2)


def new_day(rng):
    """A new day: one deep, far-off bell toll over a low wind, with a faint groan in the distance."""
    dur = 3.2
    n = int(dur * SR)
    x = np.arange(n) / SR
    out = np.zeros(n)
    f = rng.uniform(98, 104)
    # A struck bell: inharmonic partials, the higher ones dying away faster.
    for ratio, gain, decay in ((0.5, 0.6, 2.4), (1.0, 1.0, 1.8), (1.19, 0.5, 1.3), (1.5, 0.35, 1.0), (2.0, 0.4, 0.8), (2.74, 0.2, 0.5)):
        out += gain * np.sin(2 * np.pi * f * ratio * x + rng.uniform(0, 6.28)) * np.exp(-x / decay)
    out *= np.minimum(1, x / 0.004)
    strike = band(noise(rng, 0.05), 800, 5000) * env(int(0.05 * SR), 0.001, 0.01)
    place(out, strike * 0.4, 0.0)
    wind = band(noise(rng, dur), 80, 500) * (0.5 + 0.5 * np.sin(2 * np.pi * 0.3 * x)) * 0.25
    out += wind * np.minimum(1, x / 0.6) * np.minimum(1, (dur - x) / 0.8)
    groan = formants(glottal(rng, 1.4, np.linspace(95, 70, int(1.4 * SR)), 0.05, 0.5), [(480, 250, 1.0), (900, 300, 0.5)])
    groan = band(groan * env(len(groan), 0.4, 0.8, 0.2, 0.4), 100, 1200) * 0.12
    place(out, groan, 1.4)
    return finish(reverb(out, 1.8, 0.4, rng)[:n], -4)


def breacher_ambient(rng):
    """A giant's breathing: slow, deep, rasping, with a groan in its chest."""
    dur = rng.uniform(2.0, 2.6)
    n = int(dur * SR)
    f0 = np.linspace(rng.uniform(42, 50), rng.uniform(36, 42), n)
    v = formants(glottal(rng, dur, f0, 0.05, 0.7), [(220, 140, 1.0), (450, 200, 0.6), (900, 300, 0.2)])
    v *= env(n, 0.4, dur * 0.6, 0.3, 0.5) * tremble(rng, n, 1.4, 0.4)
    v += 0.5 * band(noise(rng, dur), 100, 700) * env(n, 0.3, 0.8, 0.2, 0.4)
    return finish(v, -4)


def breacher_roar(rng):
    """A huge roar: low, wide, distorted, building and tearing off."""
    dur = rng.uniform(1.6, 2.0)
    n = int(dur * SR)
    x = np.arange(n) / SR
    f0 = 70 + 40 * np.clip(x / (dur * 0.4), 0, 1) - 25 * np.clip((x - dur * 0.6) / (dur * 0.4), 0, 1)
    v = formants(glottal(rng, dur, f0, 0.07, 0.9), [(320, 200, 1.0), (700, 300, 0.8), (1500, 600, 0.4)])
    v = np.tanh(v * 4.0)
    v += 0.6 * band(noise(rng, dur), 150, 2500) * env(n, 0.1, dur * 0.5, 0.3, 0.3)
    v *= env(n, 0.15, dur * 0.7, 0.4, 0.35)
    return finish(reverb(v, 1.2, 0.35, rng), -2)


def breacher_smash(rng):
    """Fists through a wall: a deep impact, cracking, and rubble falling."""
    dur = 1.4
    n = int(dur * SR)
    out = np.zeros(n)
    x = np.arange(int(0.6 * SR)) / SR
    boom = np.sin(2 * np.pi * (55 - 20 * x) * x) * np.exp(-x / 0.15)
    place(out, boom * 1.6, 0.0)
    crack = band(noise(rng, 0.25), 400, 6000) * env(int(0.25 * SR), 0.001, 0.05) * 2.0
    place(out, crack, 0.0)
    for _ in range(30):
        k = band(noise(rng, 0.04), 300, 4000) * env(int(0.04 * SR), 0.001, 0.012)
        place(out, k * rng.uniform(0.2, 0.8), rng.uniform(0.1, 1.2))
    return finish(out, -1)


def breacher_step(rng):
    """A heavy footfall."""
    dur = 0.45
    x = np.arange(int(dur * SR)) / SR
    thud = np.sin(2 * np.pi * (60 - 25 * x) * x) * np.exp(-x / 0.08)
    thud += 0.4 * band(noise(rng, dur), 100, 900) * np.exp(-x / 0.05)
    return finish(thud, -5)


SOUNDS = {
    "entity.crawler.ambient": (crawler_ambient, "entity/crawler/ambient"),
    "entity.crawler.drag": (crawler_drag, "entity/crawler/drag"),
    "entity.runner.ambient": (runner_ambient, "entity/runner/ambient"),
    "entity.runner.scream": (runner_scream, "entity/runner/scream"),
    "entity.sburg.ambient": (sburg_ambient, "entity/sburg/ambient"),
    "entity.sburg.spit": (sburg_spit, "entity/sburg/spit"),
    "entity.sburg.splat": (sburg_splat, "entity/sburg/splat"),
    "event.horde.distant": (horde_distant, "event/horde_distant"),
    "block.door.fall": (door_fall, "block/door_fall"),
    "event.new_day": (new_day, "event/new_day"),
    "entity.breacher.ambient": (breacher_ambient, "entity/breacher/ambient"),
    "entity.breacher.roar": (breacher_roar, "entity/breacher/roar"),
    "entity.breacher.smash": (breacher_smash, "entity/breacher/smash"),
    "entity.breacher.step": (breacher_step, "entity/breacher/step"),
}


def main():
    with open(SOUNDS_JSON) as f:
        sounds_json = json.load(f)
    for name, (make, path) in SOUNDS.items():
        files = []
        os.makedirs(os.path.dirname(os.path.join(OUT, path)), exist_ok=True)
        for v in range(VARIANTS):
            rng = np.random.default_rng(sum(map(ord, name)) * 977 + v)
            write_ogg(os.path.join(OUT, "%s_%d.ogg" % (path, v + 1)), make(rng))
            files.append("deadwake:%s_%d" % (path, v + 1))
        entry = {"subtitle": "subtitles.deadwake." + name, "sounds": files}
        if name == "event.horde.distant":
            entry["sounds"] = [{"name": f, "attenuation_distance": 64} for f in files]
        sounds_json[name] = entry
        print("%-24s %d variants" % (name, VARIANTS))
    with open(SOUNDS_JSON, "w") as f:
        json.dump(sounds_json, f, indent=2)
        f.write("\n")


if __name__ == "__main__":
    main()
