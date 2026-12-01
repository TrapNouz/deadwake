#!/usr/bin/env python3
"""Synthesises the rotcap's sounds (a fungus-ridden, blind infected):
  - ambient: a wet, rattling croak from a throat half full of growth: a rough, irregular voice
    through a closed vowel, rattled by phlegm, with bubbling gurgles;
  - alert: when it finds you, a strangled rasp that rises and breaks;
  - death: a gurgling collapse and the crackle of the growth giving way;
  - spores: the burst as it dies, a soft dusty puff and fibrous pops.

    python3 tools/generate_rotcap_sounds.py [repo root]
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

OUT = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds/entity/rotcap")
SOUNDS_JSON = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds.json")


def voice(rng, length, pitch, jitter=0.18, roughness=0.6):
    """A raw voice: glottal pulses whose pitch follows `pitch` (Hz per sample), wandering and rough."""
    n = int(length * SR)
    wander = np.cumsum(rng.standard_normal(n)) / np.sqrt(SR) * 4.0
    f = np.maximum(30.0, pitch * (1 + jitter * np.tanh(wander)))
    phase = np.cumsum(f / SR)
    # Narrow pulses (a strained, pressed throat), sometimes skipping a cycle.
    frac = phase % 1.0
    pulses = np.exp(-frac / 0.06) - 0.1
    skip = (rng.random(int(phase[-1]) + 2) < roughness * 0.25)[phase.astype(int)]
    pulses[skip] *= 0.25
    return pulses


def formants(x, peaks):
    """Shapes a voice into a vowel: a sum of band-passes at the formant frequencies."""
    out = np.zeros_like(x)
    for f, width, gain in peaks:
        out += band(x, f - width, f + width) * gain
    return out


def rattle(rng, n, rate):
    """The phlegm rattle: the sound chopped at an irregular buzzing rate."""
    t = np.arange(n) / SR
    rate_t = rate * (1 + 0.2 * np.sin(2 * np.pi * rng.uniform(1, 3) * t))
    phase = np.cumsum(rate_t / SR)
    return 0.55 + 0.45 * np.sign(np.sin(2 * np.pi * phase)) * (0.6 + 0.4 * rng.random(n) ** 3)


def gurgles(rng, n, count, low=280, high=900):
    """Bubbles: short pitch-rising blips scattered through the sound."""
    out = np.zeros(n)
    for _ in range(count):
        at = rng.integers(0, max(1, n - 3000))
        m = int(rng.uniform(0.02, 0.05) * SR)
        tt = np.arange(m) / SR
        f0 = rng.uniform(low, high)
        blip = np.sin(2 * np.pi * (f0 * tt + f0 * 6 * tt * tt)) * np.exp(-tt / 0.012)
        out[at:at + m] += blip[: n - at] * rng.uniform(0.3, 0.8)
    return out


def shape(n, attack, release):
    e = np.ones(n)
    a, r = int(attack * SR), int(release * SR)
    e[:a] = np.linspace(0, 1, a) ** 0.7
    e[n - r:] *= np.linspace(1, 0, r) ** 1.5
    return e


def finish(x, peak_db=-2.0):
    x = x - x.mean()
    return x / (np.max(np.abs(x)) + 1e-9) * 10 ** (peak_db / 20)


def ambient(rng):
    length = rng.uniform(1.4, 2.3)
    n = int(length * SR)
    t = np.arange(n) / SR
    pitch = rng.uniform(62, 85) * (1 - 0.15 * t / length)
    v = voice(rng, length, pitch, jitter=0.25, roughness=0.8)
    v = formants(v, [(480, 160, 1.0), (900, 220, 0.6), (2400, 400, 0.25)])
    v *= rattle(rng, n, rng.uniform(18, 28))
    breath = band(rng.standard_normal(n), 600, 3200) * 0.18
    x = (v + breath) * shape(n, 0.12, 0.4) + gurgles(rng, n, rng.integers(4, 9)) * 0.35
    return finish(band(x, 50, 6000))


def alert(rng):
    length = rng.uniform(1.0, 1.3)
    n = int(length * SR)
    t = np.arange(n) / SR
    rise = np.clip(t / (length * 0.7), 0, 1)
    pitch = 110 + 190 * rise ** 1.4
    v = voice(rng, length, pitch, jitter=0.12, roughness=0.5)
    v = formants(v, [(700, 220, 1.0), (1200, 300, 0.8), (2900, 500, 0.5)])
    # The voice breaks into a hiss at the top.
    hiss = band(rng.standard_normal(n), 1800, 6500) * np.clip((rise - 0.6) * 2.5, 0, 1) * 0.6
    x = (v * rattle(rng, n, 34) + hiss) * shape(n, 0.05, 0.25) + gurgles(rng, n, 5, 400, 1200) * 0.25
    return finish(band(x, 70, 8000), -1.5)


def death(rng):
    length = 1.6
    n = int(length * SR)
    t = np.arange(n) / SR
    v = voice(rng, 0.9, 90 * (1 - 0.4 * np.arange(int(0.9 * SR)) / (0.9 * SR)), jitter=0.3, roughness=0.9)
    v = formants(v, [(420, 150, 1.0), (850, 200, 0.5)])
    x = np.zeros(n)
    x[: len(v)] += v * shape(len(v), 0.03, 0.5) * rattle(rng, len(v), 22)
    x += gurgles(rng, n, 14, 200, 700) * 0.5 * np.exp(-t / 0.9)
    # The growth tearing and crackling as it goes down.
    for _ in range(30):
        at = rng.integers(int(0.3 * SR), n - 2000)
        m = int(0.004 * SR)
        x[at:at + m] += band(rng.standard_normal(m), 1500, 7000) * np.exp(-np.arange(m) / SR / 0.0012) * rng.uniform(0.2, 0.6)
    return finish(band(x, 50, 8000))


def spores(rng):
    length = 1.3
    n = int(length * SR)
    t = np.arange(n) / SR
    puff = band(rng.standard_normal(n), 150, 2500) * np.exp(-t / 0.35) * (1 - np.exp(-t / 0.015))
    dust = band(rng.standard_normal(n), 2500, 9000) * np.exp(-t / 0.6) * 0.25
    pops = np.zeros(n)
    for _ in range(40):
        at = rng.integers(0, n - 1000)
        m = int(0.003 * SR)
        pops[at:at + m] += band(rng.standard_normal(m), 900, 5000) * np.exp(-np.arange(m) / SR / 0.0008) * rng.uniform(0.1, 0.4)
    return finish(puff + dust + pops * np.exp(-t / 0.7), -3.0)


def main():
    os.makedirs(OUT, exist_ok=True)
    with open(SOUNDS_JSON) as f:
        sounds = json.load(f)
    for name, make, variants, seed in (("ambient", ambient, 3, 701), ("alert", alert, 2, 711), ("death", death, 2, 721), ("spores", spores, 2, 731)):
        files = []
        for v in range(variants):
            path = os.path.join(OUT, "%s_%d.ogg" % (name, v + 1))
            write_ogg(path, make(np.random.default_rng(seed + v)))
            files.append("deadwake:entity/rotcap/%s_%d" % (name, v + 1))
        sounds["entity.rotcap." + name] = {"subtitle": "subtitles.deadwake.entity.rotcap." + name, "sounds": files}
    with open(SOUNDS_JSON, "w") as f:
        json.dump(sounds, f, indent=2)
        f.write("\n")
    print("rotcap sounds written")


if __name__ == "__main__":
    main()
