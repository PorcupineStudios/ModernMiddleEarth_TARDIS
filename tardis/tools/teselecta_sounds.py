"""Makes the Teselecta's sounds from nothing but arithmetic: no samples, so nothing here is anyone else's recording.

Run `python3 tardis/tools/teselecta_sounds.py` from the repo root (needs numpy and ffmpeg with libvorbis). Writes mono
.ogg files (mono, so the game can place them) and sounds.json into assets/tardis_rb_teselecta.
"""
import json
import os
import subprocess

import numpy as np

RATE = 44100
OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                   "src/main/resources/assets/tardis_rb_teselecta")
rnd = np.random.default_rng(6018)


def t(seconds):
    return np.arange(int(RATE * seconds)) / RATE


def tone(freq, seconds):
    """A sine whose frequency may change over time."""
    f = np.broadcast_to(np.asarray(freq, float), t(seconds).shape)
    return np.sin(2 * np.pi * np.cumsum(f) / RATE)


def noise(seconds, low, high):
    """Hiss between two frequencies."""
    n = len(t(seconds))
    spec = np.fft.rfft(rnd.standard_normal(n))
    f = np.fft.rfftfreq(n, 1 / RATE)
    spec *= 1 / (1 + (low / np.maximum(f, 1)) ** 4) / (1 + (f / high) ** 4)
    out = np.fft.irfft(spec, n)
    return out / np.abs(out).max()


def fade(x, attack, release):
    n = len(x)
    a, r = max(1, int(attack * RATE)), max(1, int(release * RATE))
    env = np.minimum(1, np.minimum(np.arange(n) / a, (n - 1 - np.arange(n)) / r))
    return x * np.sin(env * np.pi / 2) ** 2


def ring(freqs, seconds, decay):
    """Struck metal: partials that die away, the high ones first."""
    x = t(seconds)
    return sum(np.sin(2 * np.pi * f * x + i) * np.exp(-x * decay * (1 + i * 0.6)) / (1 + i)
               for i, f in enumerate(freqs))


def place(into, sound, at):
    i = int(at * RATE)
    n = min(len(sound), len(into) - i)
    if n > 0:
        into[i:i + n] += sound[:n]


def room(x, size=0.045, wet=0.3, tail=0.35):
    """The inside of a small metal hull: a few short echoes."""
    out = np.concatenate([x, np.zeros(int(tail * RATE))])
    dry = out.copy()
    for i, k in enumerate((1, 1.37, 1.93, 2.61, 3.7)):
        d = int(size * k * RATE)
        out[d:] += dry[:-d] * wet * 0.62 ** i
    return out


def tiles(seconds=2.0):
    """Thousands of little plates turning over, feet to head: clicks that crowd together, rise and thin out."""
    out = np.zeros(len(t(seconds)))
    for at in np.sort(rnd.beta(2.0, 2.2, 420)) * (seconds - 0.15):
        up = at / seconds
        f = rnd.uniform(1500, 2600) * (1 + up * 0.9)
        place(out, ring((f, f * 2.76), 0.035, 170) * rnd.uniform(0.15, 1) ** 2, at)
    out += fade(noise(seconds, 700, 3500), 0.6, 0.9) * 0.10
    x = t(seconds)
    out += fade(tone(120 + 90 * x / seconds, seconds), 0.3, 0.7) * 0.16
    return room(out, wet=0.22)


def scan():
    s = 1.5
    x = t(s)
    sweep = tone(900 + 500 * np.sin(2 * np.pi * 1.1 * x), s) * (0.6 + 0.4 * np.sin(2 * np.pi * 26 * x))
    out = fade(sweep, 0.05, 0.3) * 0.5 + fade(tone(220, s) + 0.5 * tone(331, s), 0.1, 0.4) * 0.2
    for i in range(2):
        place(out, fade(tone(1760 * (1 + i / 3), 0.09), 0.004, 0.05) * 0.6, 1.2 + i * 0.12)
    return room(out, wet=0.15)


def beam_start():
    s = 0.9
    x = t(s)
    out = tone(90 + 700 * (x / s) ** 3, s) * 0.5 + noise(s, 300, 5000) * (x / s) ** 2 * 0.6
    place(out, ring((190, 317, 541), 0.3, 14) * 0.6, 0)
    return fade(out, 0.02, 0.06)


def beam(seed_shift):
    """Half a second of furnace; the game plays them end over end, so the ends are soft and long."""
    s = 0.75
    x = t(s)
    roar = noise(s, 120, 1400) * (0.75 + 0.25 * np.sin(2 * np.pi * (31 + seed_shift) * x))
    buzz = np.tanh(3 * tone(98 + seed_shift, s) + 1.5 * tone(147 + seed_shift, s))
    return fade(roar * 0.8 + buzz * 0.28 + noise(s, 3000, 9000) * 0.18, 0.12, 0.25)


def shrink():
    s = 1.6
    x = t(s)
    f = 260 * 2 ** (3.2 * (x / s) ** 1.3)
    out = tone(f, s) * 0.4 + tone(f * 1.5, s) * 0.2 + tone(f * 1.01, s) * 0.3
    return room(fade(out * (0.7 + 0.3 * np.sin(2 * np.pi * (6 + 18 * x / s) * x)), 0.08, 0.12), wet=0.3)


def tractor():
    """The ride in: a held chord that climbs and narrows, with a pulse that quickens."""
    s = 3.0
    x = t(s)
    up = 2 ** (1.6 * (x / s) ** 2)
    pulse = 0.65 + 0.35 * np.sin(2 * np.pi * np.cumsum(4 + 14 * (x / s) ** 2) / RATE)
    out = sum(tone(f * up * (1 + 0.003 * np.sin(2 * np.pi * (2 + i) * x)), s) / (i + 1.5)
              for i, f in enumerate((110, 165, 277, 415))) * pulse
    out += noise(s, 800, 5000) * (x / s) ** 2 * 0.35 * pulse + tone(55, s) * 0.3
    return room(fade(out, 0.25, 0.15), wet=0.3)


def receive():
    s = 1.5
    x = t(s)
    out = sum(tone(f * (1 + 0.004 * np.sin(2 * np.pi * (3 + i) * x)), s) / (i + 1)
              for i, f in enumerate((196, 294, 440, 661)))
    return room(fade(out * 0.4 + noise(s, 1500, 6000) * np.exp(-((x - 0.5) / 0.22) ** 2) * 0.35, 0.35, 0.8), wet=0.35)


def start():
    s = 2.2
    x = t(s)
    f = 48 + 72 * (1 - np.exp(-x * 1.8))
    hum = np.tanh(2 * tone(f, s)) * 0.4 + tone(f * 3, s) * 0.12 * x / s
    for i, at in enumerate((0.05, 0.6, 1.05, 1.4)):
        place(hum, ring((330 * (1 + i * 0.12), 870, 1410), 0.25, 22) * 0.45, at)
    place(hum, fade(tone(880, 0.35) + 0.6 * tone(1320, 0.35), 0.01, 0.25) * 0.3, 1.6)
    return room(fade(hum, 0.05, 0.5), wet=0.25)


def stop():
    s = 2.4
    x = t(s)
    f = 130 * np.exp(-x * 1.1) + 22
    out = np.tanh(2.5 * tone(f, s)) * 0.5 * np.exp(-x * 0.7)
    for at in np.cumsum(rnd.exponential(0.16, 14)):
        place(out, ring((rnd.uniform(240, 700), rnd.uniform(900, 1500)), 0.2, 26) * rnd.uniform(0.2, 0.6), at)
    out += noise(s, 1800, 7000) * np.exp(-((x - 0.9) / 0.5) ** 2) * 0.22
    return room(fade(out, 0.01, 0.6), wet=0.3)


def station(n):
    s = 0.32
    out = np.zeros(len(t(s)))
    for i, f in enumerate(((1046, 1568), (1318, 1175, 1568), (1568, 1046))[n]):
        place(out, fade(tone(f, 0.06) + 0.3 * tone(f * 2, 0.06), 0.003, 0.03) * 0.5, i * 0.075)
    return room(out, size=0.02, wet=0.15, tail=0.1)


def alarm():
    out = np.zeros(len(t(2.1)))
    for i in range(3):
        blare = np.tanh(2.2 * tone(np.where(t(0.55) < 0.27, 466, 349), 0.55))
        place(out, fade(blare, 0.01, 0.08) * 0.45, i * 0.68)
    return room(out, wet=0.35)


def sabotage():
    s = 1.8
    x = t(s)
    out = noise(s, 900, 8000) * np.exp(-x * 1.7) * 0.7 + tone(300 * np.exp(-x * 1.4) + 40, s) * 0.35
    for at in rnd.uniform(0, 0.8, 16):
        place(out, noise(0.03, 2000, 12000) * rnd.uniform(0.3, 0.9), at)
    return room(fade(out, 0.004, 0.5), wet=0.2)


def antibody_hum():
    s = 2.4
    x = t(s)
    out = tone(82 + 3 * np.sin(2 * np.pi * 0.8 * x), s) * 0.4 + tone(123.5, s) * 0.2
    out += tone(1240 + 30 * np.sin(2 * np.pi * 5 * x), s) * 0.03 * (1 + np.sin(2 * np.pi * 2.5 * x))
    return fade(out, 0.6, 0.8)


def antibody_warn():
    s = 1.1
    x = t(s)
    voice = np.tanh(2 * tone(np.where((x * 6).astype(int) % 2 == 0, 392, 330), s)) * tone(47, s)
    return room(fade(voice, 0.02, 0.2) * 0.6 + fade(tone(784, s), 0.02, 0.8) * 0.12, wet=0.25)


def antibody_beam():
    s = 0.45
    x = t(s)
    return fade(tone(2100 * np.exp(-x * 5) + 380, s) * 0.55 + noise(s, 1500, 9000) * np.exp(-x * 14) * 0.5, 0.003, 0.2)


SOUNDS = {
    "tiles": [tiles()], "scan": [scan()], "beam_start": [beam_start()], "beam": [beam(0), beam(1.5), beam(-1)],
    "shrink": [shrink()], "receive": [receive()], "start": [start()], "stop": [stop()],
    "station": [station(0), station(1), station(2)], "alarm": [alarm()], "sabotage": [sabotage()],
    "antibody_hum": [antibody_hum()], "antibody_warn": [antibody_warn()], "antibody_beam": [antibody_beam()],
    "tractor": [tractor()],
}


def main():
    os.makedirs(os.path.join(OUT, "sounds"), exist_ok=True)
    index = {}
    for name, cuts in SOUNDS.items():
        files = []
        for i, cut in enumerate(cuts):
            file = name if len(cuts) == 1 else f"{name}_{i + 1}"
            pcm = (cut / np.abs(cut).max() * 0.85 * 32767).astype("<i2").tobytes()
            subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-",
                            "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-c:a", "libvorbis",
                            "-q:a", "4", os.path.join(OUT, "sounds", file + ".ogg")], input=pcm, check=True)
            files.append("tardis_rb_teselecta:" + file)
        index[name] = {"subtitle": "subtitles.tardis_rb.teselecta_" + name, "sounds": files}
    with open(os.path.join(OUT, "sounds.json"), "w") as f:
        json.dump(index, f, indent=2)
        f.write("\n")


if __name__ == "__main__":
    main()
