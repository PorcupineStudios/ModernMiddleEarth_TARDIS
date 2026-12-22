"""The Vashta Nerada's sounds, made from noise and sine waves (nothing sampled), as mono Ogg Vorbis, with their
sounds.json. Run from the repo root (needs numpy and ffmpeg): python3 tardis/tools/vashta_sounds.py
"""
import json
import os
import subprocess
import tempfile
import wave

import numpy as np

RATE = 32000
OUT = "tardis/src/main/resources/assets/tardis_rb_vashta"


def band(n, lo, hi, rng):
    """Noise between two frequencies."""
    spec = np.fft.rfft(rng.standard_normal(n))
    f = np.fft.rfftfreq(n, 1 / RATE)
    spec *= 1 / (1 + (lo / np.maximum(f, 1)) ** 6) / (1 + (f / hi) ** 6)
    sig = np.fft.irfft(spec, n)
    return sig / (np.abs(sig).max() + 1e-9)


def t(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def clicks(n, times, lengths, rng, lo=1800, hi=9000):
    """Many tiny dry clicks: legs, jaws, dust on glass."""
    out = np.zeros(n)
    grain = band(4096, lo, hi, rng)
    for at, length in zip(times, lengths):
        i, m = int(at * RATE), int(length * RATE)
        m = min(m, n - i, 2000)
        if m > 0:
            off = rng.integers(0, 2000)
            out[i:i + m] += grain[off:off + m] * np.exp(-np.arange(m) / (m / 5)) * rng.uniform(0.2, 1)
    return out


def whisper(rng):
    """Breath shaped like speech that never makes a word, over a crawl of clicks."""
    x = t(2.6)
    n = len(x)
    out = np.zeros(n)
    at = 0.1
    while at < 2.2:
        length = rng.uniform(0.09, 0.26)
        i, m = int(at * RATE), int(length * RATE)
        centre = rng.uniform(900, 3800)
        syll = band(m, centre * 0.75, centre * 1.35, rng) * np.sin(np.pi * np.arange(m) / m) ** 1.5
        out[i:i + m] += syll[:n - i] * rng.uniform(0.4, 1)
        at += length + rng.uniform(-0.03, 0.12)
    crawl = clicks(n, rng.uniform(0, 2.5, 260), rng.uniform(0.002, 0.008, 260), rng)
    return (0.6 * out + 0.35 * crawl) * np.clip(np.minimum(x / 0.3, (2.6 - x) / 0.7), 0, 1)


def strip(rng):
    """A rush of tiny bites and a few dry cracks."""
    x = t(0.75)
    n = len(x)
    rush = clicks(n, np.abs(rng.normal(0.18, 0.12, 420)), rng.uniform(0.002, 0.007, 420), rng, 1200, 7000)
    crack = clicks(n, [0.1, 0.24, 0.31], [0.05, 0.06, 0.05], rng, 300, 1600)
    return (rush * 0.6 + crack * 1.3 + band(n, 200, 900, rng) * 0.3 * np.exp(-x * 9)) * np.clip((0.75 - x) / 0.2, 0, 1)


def latch(rng):
    """Something cold steps in behind you: a low swell, two heartbeats, breath."""
    x = t(2.4)
    swell = (np.sin(2 * np.pi * (52 * x - 3 * x ** 2)) + 0.5 * np.sin(2 * np.pi * 77.5 * x)) * np.sin(np.pi * x / 2.4) ** 2
    beat = sum(np.sin(2 * np.pi * 48 * np.maximum(x - a, 0)) * np.exp(-np.maximum(x - a, 0) * 14) * (x > a)
               for a in (0.5, 0.78, 1.5, 1.78))
    breath = band(len(x), 700, 2600, rng) * np.exp(-((x - 1.2) / 0.45) ** 2)
    return 0.6 * swell + 0.8 * beat + 0.35 * breath


def scatter(rng):
    """Sand blown off a table."""
    x = t(1.0)
    n = len(x)
    return (clicks(n, rng.uniform(0, 1, 350) ** 1.8 * 0.9, rng.uniform(0.002, 0.006, 350), rng, 2500, 11000) * 0.7
            + band(n, 2500, 9000, rng) * 0.5 * np.exp(-x * 5)) * np.clip((1 - x) / 0.3, 0, 1)


def snuff(rng):
    """A light drawn in and gone."""
    x = t(0.6)
    return band(len(x), 300, 3000, rng) * np.where(x < 0.3, (x / 0.3) ** 2, np.exp(-(x - 0.3) * 40)) \
        + 0.6 * np.sin(2 * np.pi * (190 * x - 140 * x ** 2)) * np.exp(-x * 7)


def tick(rng):
    x = t(0.06)
    return np.sin(2 * np.pi * 1350 * x) * np.exp(-x * 160) + 0.3 * band(len(x), 2000, 8000, rng) * np.exp(-x * 300)


def beam(rng):
    x = t(1.1)
    hum = sum(np.sin(2 * np.pi * f * x) / k for k, f in enumerate((220, 331, 440, 663, 881), 1))
    return hum * 0.4 * (1 + 0.15 * np.sin(2 * np.pi * 9 * x)) * np.clip(np.minimum(x / 0.08, (1.1 - x) / 0.15), 0, 1)


SOUNDS = {"whisper": (whisper, 3, 0.45), "strip": (strip, 3, 0.8), "latch": (latch, 1, 0.8), "scatter": (scatter, 2, 0.6),
          "snuff": (snuff, 2, 0.7), "tick": (tick, 1, 0.5), "beam": (beam, 1, 0.35)}


def write(sig, path, peak):
    sig = sig / np.abs(sig).max() * peak
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        wav = f.name
    with wave.open(wav, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes((sig * 32767).astype(np.int16).tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-map_metadata", "-1", "-fflags", "+bitexact",
                    "-c:a", "libvorbis", "-q:a", "3", path], check=True)
    os.unlink(wav)


if __name__ == "__main__":
    os.makedirs(OUT + "/sounds", exist_ok=True)
    events = {}
    for k, (name, (make, count, peak)) in enumerate(SOUNDS.items()):
        for i in range(1, count + 1):
            write(make(np.random.default_rng(100 * k + i)), f"{OUT}/sounds/{name}{i}.ogg", peak)
        events[name] = {"subtitle": f"subtitles.tardis_rb.vashta.{name}",
                        "sounds": [f"tardis_rb_vashta:{name}{i}" for i in range(1, count + 1)]}
    with open(OUT + "/sounds.json", "w") as f:
        json.dump(events, f, indent=2)
        f.write("\n")
