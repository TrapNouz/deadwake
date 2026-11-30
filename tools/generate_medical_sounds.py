"""Synthesises Deadwake's medical item sounds and writes them as OGG Vorbis plus sounds.json.

Every sound is built from scratch (filtered noise, clicks, resonances), so there is nothing to
license. Following the usual layering for game sound effects, each one has an attack (the first
transient), a body (its main character), a tail (decay) and sometimes a sweetener, and each comes
in three variations so repeated use doesn't sound copied. Files are mono, so Minecraft places them
in 3D for other players.

Run from the repository root:  python3 tools/generate_medical_sounds.py .
Needs numpy and ffmpeg (with the libvorbis encoder).
"""
import json
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
OUT = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds/item/medical")
SOUNDS_JSON = os.path.join(ROOT, "src/main/resources/assets/deadwake/sounds.json")
SR = 44100
VARIANTS = 3


# ------------------------------------------------------------------ building blocks

def t(seconds):
    return np.arange(int(seconds * SR)) / SR


def noise(rng, seconds):
    return rng.standard_normal(int(seconds * SR))


def band(signal, low, high, soft=0.15):
    """Band-pass through the spectrum, with soft edges so it doesn't ring."""
    spec = np.fft.rfft(signal)
    freqs = np.fft.rfftfreq(len(signal), 1 / SR)
    lo = 1 / (1 + np.exp(-(freqs - low) / max(1.0, low * soft)))
    hi = 1 / (1 + np.exp((freqs - high) / max(1.0, high * soft)))
    return np.fft.irfft(spec * lo * hi, len(signal))


def env(length, attack, decay, sustain=0.0, release=None):
    """Attack / decay envelope (seconds), shaped exponentially."""
    n = length
    e = np.zeros(n)
    a = max(1, int(attack * SR))
    e[:a] = np.linspace(0, 1, a) ** 0.5
    rest = np.arange(n - a) / SR
    e[a:] = sustain + (1 - sustain) * np.exp(-rest / max(decay, 1e-4))
    if release:
        r = int(release * SR)
        e[-r:] *= np.linspace(1, 0, r)
    return e


def place(out, sound, at):
    """Mixes a layer in at a time, fading its last 3 ms so a layer that stops early doesn't click."""
    start = int(at * SR)
    end = min(len(out), start + len(sound))
    layer = sound[: end - start].copy()
    f = min(len(layer), int(0.003 * SR))
    if f > 1:
        layer[-f:] *= np.linspace(1, 0, f)
    out[start:end] += layer


def click(rng, freq, decay=0.004, seconds=0.03):
    x = t(seconds)
    s = np.sin(2 * np.pi * freq * x) * np.exp(-x / decay)
    s += 0.4 * band(noise(rng, seconds), freq * 0.6, freq * 2.5) * np.exp(-x / (decay * 0.6))
    return s


def finish(sig, peak_db=-4.0, fade=0.01):
    """Normalise to a peak level (player sounds sit a few dB under full scale) and fade the ends."""
    sig = sig - np.mean(sig)
    f = int(fade * SR)
    sig[:f] *= np.linspace(0, 1, f)
    sig[-f:] *= np.linspace(1, 0, f)
    peak = np.max(np.abs(sig)) or 1.0
    return sig / peak * (10 ** (peak_db / 20))


# ------------------------------------------------------------------ sounds

def bandage_tear(rng):
    """Cloth ripping: a sharp snag, then a crackling tear of fibres giving way."""
    length = 0.42 + rng.uniform(-0.04, 0.05)
    out = np.zeros(int(length * SR))
    # Attack: the first fibres snap.
    place(out, 0.8 * click(rng, rng.uniform(2200, 2800), 0.003), 0.0)
    # Body: grains of noise, denser and brighter as the tear runs.
    pos = 0.01
    while pos < length - 0.05:
        g = 0.006 + rng.uniform(0, 0.01)
        grain = band(noise(rng, g), 900, rng.uniform(4000, 7000)) * np.hanning(int(g * SR))
        place(out, grain * rng.uniform(0.4, 1.0), pos)
        pos += rng.uniform(0.004, 0.012)
    body_env = env(len(out), 0.02, length * 0.6, sustain=0.2, release=0.06)
    out *= body_env
    # Tail: a soft fabric rustle.
    rustle = band(noise(rng, length), 300, 1800) * env(len(out), 0.05, 0.15) * 0.25
    return finish(out + rustle)


def bandage_wrap(rng):
    """A turn of bandage round the arm: a soft swish of cloth over skin."""
    length = 0.32 + rng.uniform(-0.03, 0.04)
    n = int(length * SR)
    x = np.arange(n) / n
    swish = band(noise(rng, length), 500, 3500) * np.sin(np.pi * x) ** 1.5
    fibre = band(noise(rng, length), 2500, 6500) * np.sin(np.pi * x) ** 3 * 0.35
    return finish(swish + fibre, peak_db=-8.0)


def bandage_tighten(rng):
    """Pulled tight: a quick tug of fabric and a creak as the knot cinches."""
    length = 0.26
    out = np.zeros(int(length * SR))
    tug = band(noise(rng, 0.07), 400, 2500) * env(int(0.07 * SR), 0.002, 0.02)
    place(out, tug, 0.0)
    creak_len = 0.16
    x = t(creak_len)
    f0 = rng.uniform(380, 460)
    creak = np.sin(2 * np.pi * (f0 * x + 120 * x * x)) * (0.5 + 0.5 * np.sign(np.sin(2 * np.pi * 38 * x)))
    creak = band(creak, 300, 2200) * env(len(x), 0.01, 0.06) * 0.5
    place(out, creak, 0.05)
    return finish(out, peak_db=-6.0)


def disinfectant_uncap(rng):
    """Plastic cap: a short ratchet as it twists, then the pop of the seal."""
    length = 0.24
    out = np.zeros(int(length * SR))
    for i in range(4):
        place(out, 0.35 * click(rng, rng.uniform(3000, 3800), 0.002, 0.02), 0.012 * i + rng.uniform(0, 0.004))
    pop_len = 0.08
    x = t(pop_len)
    pop = np.sin(2 * np.pi * (rng.uniform(500, 650) * x - 1500 * x * x)) * np.exp(-x / 0.015)
    place(out, pop, 0.075)
    place(out, 0.3 * band(noise(rng, 0.05), 2000, 8000) * env(int(0.05 * SR), 0.001, 0.01), 0.075)
    return finish(out, peak_db=-5.0)


def disinfectant_pour(rng):
    """Liquid glugging out of the bottle onto the wound, which fizzes (antiseptic on a cut)."""
    length = 1.05 + rng.uniform(-0.05, 0.05)
    n = int(length * SR)
    out = np.zeros(n)
    # Body: the stream, a band of water noise.
    stream = band(noise(rng, length), 250, 2200) * 0.35
    # Glugs: bubbles leaving the bottle, rising resonances.
    pos = 0.02
    while pos < length - 0.1:
        g = rng.uniform(0.04, 0.07)
        x = t(g)
        f = rng.uniform(260, 420)
        glug = np.sin(2 * np.pi * (f * x + 1800 * x * x)) * np.exp(-x / (g * 0.35))
        place(out, glug * rng.uniform(0.6, 1.0), pos)
        pos += rng.uniform(0.07, 0.12)
    out += stream
    out *= env(n, 0.03, length * 0.7, sustain=0.5, release=0.12)
    # Sweetener: the fizz of antiseptic on raw skin, building as the pour goes on.
    fizz = band(noise(rng, length), 4500, 11000)
    crackle = (rng.random(n) < 0.004) * rng.uniform(0.5, 1.0, n)
    fizz = (fizz * 0.25 + band(crackle, 3000, 10000) * 2.0) * np.linspace(0, 1, n) ** 1.5
    return finish(out + fizz)


def antibiotics_rattle(rng):
    """Pills rattling in a plastic bottle as it's shaken: bursts of tiny hard clicks."""
    length = 0.55 + rng.uniform(-0.04, 0.04)
    out = np.zeros(int(length * SR))
    shakes = [0.0, length * 0.33, length * 0.66]
    for s in shakes:
        count = rng.integers(10, 16)
        for _ in range(count):
            at = s + abs(rng.normal(0, 0.03))
            if at < length - 0.03:
                place(out, rng.uniform(0.3, 1.0) * click(rng, rng.uniform(2500, 5200), 0.0015, 0.015), at)
        # The bottle itself knocks on each shake.
        place(out, 0.25 * click(rng, rng.uniform(700, 900), 0.01, 0.05), s)
    return finish(out, peak_db=-6.0)


def antibiotics_swallow(rng):
    """Pills knocked back and swallowed: a soft clack of the bottle, then a gulp."""
    length = 0.42
    out = np.zeros(int(length * SR))
    place(out, 0.4 * click(rng, rng.uniform(2800, 3400), 0.002, 0.02), 0.0)
    gl = 0.22
    x = t(gl)
    f = rng.uniform(170, 210)
    gulp = np.sin(2 * np.pi * (f * x - 180 * x * x)) * np.exp(-x / 0.05)
    gulp += 0.3 * band(noise(rng, gl), 150, 900) * np.exp(-x / 0.04)
    place(out, gulp, 0.13)
    return finish(out, peak_db=-6.0)


def serum_flick(rng):
    """A fingernail flicking the syringe to clear the bubbles: a bright glass tick."""
    length = 0.14
    x = t(length)
    f = rng.uniform(3800, 4600)
    ping = (np.sin(2 * np.pi * f * x) + 0.4 * np.sin(2 * np.pi * f * 2.7 * x)) * np.exp(-x / 0.02)
    tap = band(noise(np.random.default_rng(rng.integers(1 << 30)), length), 2000, 9000) * np.exp(-x / 0.003)
    return finish(ping + 0.6 * tap, peak_db=-8.0)


def serum_inject(rng):
    """The needle goes in (a tight prick), then the plunger slides down with a rubbery squeak
    and the serum hisses through the needle."""
    length = 1.0 + rng.uniform(-0.05, 0.05)
    n = int(length * SR)
    out = np.zeros(n)
    # Attack: the prick.
    place(out, click(rng, rng.uniform(1600, 2000), 0.004, 0.04), 0.0)
    place(out, 0.4 * band(noise(rng, 0.03), 4000, 12000) * env(int(0.03 * SR), 0.0005, 0.006), 0.0)
    # Body: the plunger seal squeaking down the barrel, a slowly rising tone with stick-slip.
    sq_len = length - 0.15
    x = t(sq_len)
    f0 = rng.uniform(650, 800)
    phase = 2 * np.pi * (f0 * x + 90 * x * x)
    stick = 0.6 + 0.4 * np.sin(2 * np.pi * rng.uniform(17, 23) * x)
    squeak = (np.sin(phase) + 0.35 * np.sin(2 * phase) + 0.2 * np.sin(3 * phase)) * stick
    squeak *= env(len(x), 0.08, sq_len, sustain=0.7, release=0.1) * 0.45
    place(out, squeak, 0.1)
    # Sweetener: the serum forced through the needle.
    hiss = band(noise(rng, sq_len), 5000, 12000) * env(len(x), 0.1, sq_len, sustain=0.6, release=0.1) * 0.25
    place(out, hiss, 0.1)
    return finish(out, peak_db=-5.0)


def serum_withdraw(rng):
    """Needle pulled out and the syringe set down: a little slide and a plastic click."""
    length = 0.3
    out = np.zeros(int(length * SR))
    slide = band(noise(rng, 0.12), 3000, 9000) * np.sin(np.pi * np.arange(int(0.12 * SR)) / int(0.12 * SR)) * 0.4
    place(out, slide, 0.0)
    place(out, click(rng, rng.uniform(1800, 2300), 0.004, 0.05), 0.15)
    return finish(out, peak_db=-7.0)


SOUNDS = {
    "bandage_tear": (bandage_tear, "Bandage tears"),
    "bandage_wrap": (bandage_wrap, "Bandage wraps"),
    "bandage_tighten": (bandage_tighten, "Bandage tightens"),
    "disinfectant_uncap": (disinfectant_uncap, "Bottle opens"),
    "disinfectant_pour": (disinfectant_pour, "Disinfectant pours"),
    "antibiotics_rattle": (antibiotics_rattle, "Pills rattle"),
    "antibiotics_swallow": (antibiotics_swallow, "Pills swallowed"),
    "serum_flick": (serum_flick, "Syringe flicked"),
    "serum_inject": (serum_inject, "Serum injected"),
    "serum_withdraw": (serum_withdraw, "Syringe withdrawn"),
}


def write_ogg(path, sig):
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav_path = tmp.name
    with wave.open(wav_path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(sig, -1, 1) * 32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav_path, "-c:a", "libvorbis", "-q:a", "5", path], check=True)
    os.remove(wav_path)


def main():
    os.makedirs(OUT, exist_ok=True)
    # Other generators add their own entries to sounds.json: keep those.
    sounds_json = {}
    if os.path.exists(SOUNDS_JSON):
        with open(SOUNDS_JSON) as f:
            sounds_json = {k: v for k, v in json.load(f).items() if not k.startswith("item.medical.")}
    for name, (make, subtitle) in SOUNDS.items():
        files = []
        for v in range(VARIANTS):
            rng = np.random.default_rng(sum(map(ord, name)) * 131 + v)
            write_ogg(os.path.join(OUT, "%s_%d.ogg" % (name, v + 1)), make(rng))
            files.append("deadwake:item/medical/%s_%d" % (name, v + 1))
        sounds_json["item.medical." + name] = {"subtitle": "subtitles.deadwake.item.medical." + name, "sounds": files}
        print("%-22s %d variants  (%s)" % (name, VARIANTS, subtitle))
    # The consume sound the items carry is silent: the timed sounds above replace vanilla's
    # repeating eat/drink noise.
    sounds_json["item.medical.silent"] = {"sounds": []}
    with open(SOUNDS_JSON, "w") as f:
        json.dump(sounds_json, f, indent=2)
        f.write("\n")
    return {name: subtitle for name, (_, subtitle) in SOUNDS.items()}


if __name__ == "__main__":
    main()
