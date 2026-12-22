"""
The Ood's sounds, all synthesised here (nothing sampled, nothing from the show): a wordless choir over a slow mode, the
murmur of a mind heard through a sphere, the shock, the dampers.

Run from the repo root: python3 tardis/tools/ood_sounds.py (needs numpy and ffmpeg)
"""
import os
import subprocess
import wave

import numpy as np

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets",
                   "tardis_rb_ood", "sounds")
RATE = 44100
rng = np.random.default_rng(42)


def t(sec):
    return np.arange(int(sec * RATE)) / RATE


def fft_filter(x, gain):
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    return np.fft.irfft(np.fft.rfft(x) * gain(f), len(x))


def env(n, attack, release):
    e = np.ones(n)
    a, r = int(attack * RATE), int(release * RATE)
    e[:a] = np.sin(np.linspace(0, np.pi / 2, a)) ** 2
    e[-r:] *= np.cos(np.linspace(0, np.pi / 2, r)) ** 2
    return e


def voice(freq, sec, vowel):
    """A sung note: a harmonic series with drift and vibrato, through the formants of a vowel."""
    x = t(sec)
    drift = np.interp(x, np.linspace(0, sec, 12), rng.normal(0, 0.0025, 12))
    vib = 0.006 * np.sin(2 * np.pi * (4.6 + rng.random()) * x + rng.random() * 6) * np.clip(x / 0.8, 0, 1)
    phase = 2 * np.pi * np.cumsum(freq * (1 + drift + vib)) / RATE
    y = sum(np.sin(k * phase + rng.random() * 6) / k ** 1.1 for k in range(1, int(5000 / freq) + 1))
    y += 0.04 * rng.normal(size=len(x))
    return fft_filter(y, lambda f: 0.02 + sum(g * np.exp(-((f - c) / w) ** 2) for c, w, g in vowel))


AH = ((650, 130, 1), (1080, 160, 0.5), (2650, 260, 0.12))
OO = ((330, 90, 1), (800, 120, 0.35), (2400, 260, 0.05))
EE = ((300, 80, 1), (2200, 260, 0.2), (2900, 260, 0.12))


def hall(x, sec=2.6, wet=0.45):
    n = int(sec * RATE)
    ir = rng.normal(size=n) * np.exp(-np.arange(n) / RATE * 5 / sec)
    ir = fft_filter(ir, lambda f: 1 / (1 + (f / 2600) ** 2))
    size = len(x) + n
    y = np.fft.irfft(np.fft.rfft(x, size) * np.fft.rfft(ir, size), size)
    y *= np.max(np.abs(x)) / np.max(np.abs(y))
    out = np.zeros(size)
    out[:len(x)] = x * (1 - wet)
    return out + y * wet


def save(name, x, level=0.8):
    os.makedirs(OUT, exist_ok=True)
    x = x / np.max(np.abs(x)) * level
    fade = int(0.02 * RATE)
    x[-fade:] *= np.linspace(1, 0, fade)
    tmp = "/tmp/ood_" + name + ".wav"
    with wave.open(tmp, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes((x * 32767).astype("<i2").tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", tmp, "-map_metadata", "-1", "-fflags", "+bitexact",
                    "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "3", os.path.join(OUT, name + ".ogg")], check=True)
    os.remove(tmp)


def melody(notes, vowels, parts):
    """notes: (start, length, frequency); every note is sung by a few voices a little apart."""
    end = max(s + l for s, l, _ in notes)
    out = np.zeros(int((end + 0.1) * RATE))
    for i, (s, l, f) in enumerate(notes):
        for _ in range(parts):
            v = voice(f * (1 + rng.normal(0, 0.003)), l, vowels[i % len(vowels)]) * env(int(l * RATE), 0.35, 0.6)
            at = int((s + rng.random() * 0.06) * RATE)
            out[at:at + len(v)] += v[:len(out) - at]
    return out


# a mode with a flat second and a raised third, falling at the ends: grief that keeps climbing back
D = 146.83
step = lambda n: D * 2 ** (n / 12)
save("song1", hall(melody([(0, 6, step(0)), (0, 2.2, step(12)), (1.9, 1.6, step(13)), (3.2, 1.4, step(16)),
                           (4.3, 1.9, step(12)), (0.5, 5.4, step(7))], (OO, AH, AH, OO), 3)))
save("song2", hall(melody([(0, 6, step(0)), (0, 1.7, step(16)), (1.4, 1.6, step(17)), (2.7, 1.6, step(13)),
                           (4.0, 2.2, step(12)), (0.8, 5.0, step(5))], (OO, AH, OO, AH), 3)))
save("freedom", hall(melody([(0, 7, step(0)), (0.3, 6.6, step(7)), (0, 1.6, step(12)), (1.2, 1.6, step(16)),
                             (2.4, 1.6, step(19)), (3.6, 3.6, step(24)), (3.8, 3.3, step(16)), (4.0, 3.0, step(19))],
                            (OO, OO, AH), 4), 3.2, 0.5))

for i, (base, shape) in enumerate(((132, (0, 2, -1)), (118, (0, -2, 1, -3)), (140, (1, 0, 3)))):
    out = np.zeros(int(1.6 * RATE))
    at = 0.0
    for n in shape:
        l = 0.2 + rng.random() * 0.12
        v = voice(base * 2 ** (n / 12), l, (AH, OO, EE)[rng.integers(3)]) * env(int(l * RATE), 0.04, 0.09)
        a = int(at * RATE)
        out[a:a + len(v)] += v
        at += l * 0.95
    x = np.arange(len(out)) / RATE
    save("murmur%d" % (i + 1), hall(out[:int((at + 0.05) * RATE)] * (1 + 0.35 * np.sin(2 * np.pi * 58 * x[:int((at + 0.05) * RATE)])), 0.5, 0.25), 0.5)

for i, f in enumerate((190, 165)):
    x = t(0.55)
    y = voice(f, 0.55, AH) * env(len(x), 0.02, 0.4)
    y += 0.5 * voice(f * 1.06, 0.55, EE) * env(len(x), 0.05, 0.3)
    save("hurt%d" % (i + 1), hall(y, 0.6, 0.25), 0.6)

x = t(2.4)  # a low swell with a tritone in it
y = sum(voice(f, 2.4, v) for f, v in ((55, AH), (77.8, OO), (110, AH), (156, EE))) * np.clip(x / 1.5, 0, 1) ** 2
save("red_eye", hall(y * env(len(x), 0.05, 0.5), 1.4, 0.35), 0.8)

for i in range(2):
    x = t(0.6)
    gate = (rng.random(len(x) // 300 + 1) > 0.35).repeat(300)[:len(x)]
    y = np.sign(np.sin(2 * np.pi * 100 * x)) * 0.4 + rng.normal(size=len(x))
    y = fft_filter(y * gate, lambda f: np.exp(-((f - 2600) / 1900) ** 2) + 0.2 * np.exp(-((f - 200) / 120) ** 2))
    save("zap%d" % (i + 1), y * np.exp(-x * 6), 0.7)

for name, a, b in (("damper_off", 210, 42), ("damper_on", 50, 210)):
    x = t(1.5)
    f = a * (b / a) ** (x / 1.5)
    ph = 2 * np.pi * np.cumsum(f) / RATE
    y = np.sin(ph) + 0.4 * np.sin(2.01 * ph) + 0.25 * np.sin(3 * ph + 2 * np.sin(ph / 7))
    save(name, hall(y * env(len(x), 0.05, 0.6), 0.8, 0.2), 0.6)
