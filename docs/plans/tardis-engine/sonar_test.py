"""Can a sonar that players build from plain blocks and logic find dangers in time to go around them? See ../tardis-sensors.md.

The blocks give the raw signal: emitters (loudness), dish plates (width narrows the beam, area hears fainter echoes), a turntable that
is slower the heavier the dish, and noise from machines nearby. The receiver only says how loud it is now. The circuit does what a
player's nodes would. "First echo": start a stopwatch with the pulse, stop it when the receiver is above a level, remember that time for
this bearing, steer where it stays clear longest. "Whole echo": turn the receiver up as the echo gets older (multiply by the time
squared, as real sonar does), add it all up, and steer where the sum is smallest.
The ship flies the maps of vortex_places.py; currents don't push it here. All numbers are test numbers. Needs numpy.
Run: python3 sonar_test.py
"""
import math
import multiprocessing

import numpy as np

from vortex_places import places, straight

CELL, SPEED = 40, 20.0
PULSE_SPEED = 1000.0               # blocks a second, slow enough to time with a stopwatch
REACH = 4e4                        # one emitter and one plate hear a full echo at 200 blocks, before losses
WAVE = {"low": 4.0, "middle": 2.0, "high": 1.0}                    # blocks
FADES = {"low": 2500, "middle": 1200, "high": 500}                 # blocks over which a pitch fades to a third
ECHO = {"low": (.3, .5, 1, .6, .4, 1), "middle": (.6, 1, .6, .4, .8, 1), "high": (1, .5, .3, .3, 1, 1)}     # by danger, in the order of PLACES


class Sonar:
    def __init__(self, emitters=1, wide=1, tall=1, pitch="middle", sweep=90, dishes=1, noise=1.0, listen=500, facing=0.0):
        self.emitters, self.area, self.pitch, self.sweep, self.dishes, self.noise, self.listen = emitters, wide * tall, pitch, sweep, dishes, noise, listen
        self.beam = min(max(60 * WAVE[pitch] / wide, 6), 120)      # degrees
        self.turn = 120 / self.area                                # degrees a second
        self.blocks = (emitters + self.area + 1) * dishes + (dishes == 1 and sweep > 0)

    def range(self):
        """How far it hears a danger that fills the beam and echoes well."""
        r = np.arange(20, 3000, 10.0)
        level = REACH * self.emitters * self.area * np.exp(-2 * r / FADES[self.pitch]) / r ** 2 / self.noise
        return r[level > 1].max() if (level > 1).any() else 0

    def ping(self, kind, x, z, bearing):
        """(Blocks to the first echo loud enough to stop the stopwatch, how much danger the whole echo adds up to, 0 to 1)."""
        r = np.arange(60, self.listen, 20.0)[:, None]
        a = np.radians(bearing + np.linspace(-.5, .5, 7) * self.beam)[None, :]
        n = kind.shape[0]
        i, j = ((z - np.cos(a) * r) // CELL).astype(int), ((x + np.sin(a) * r) // CELL).astype(int)
        inside = (i >= 0) & (i < n) & (j >= 0) & (j < n)
        k = np.where(inside, kind[np.clip(i, 0, n - 1), np.clip(j, 0, n - 1)], -1)
        back = np.append(np.array(ECHO[self.pitch]), 0)[k].mean(axis=1)                 # -1, calm, is the last entry: no echo
        r = r[:, 0]
        level = REACH * self.emitters * self.area * back * np.exp(-2 * r / FADES[self.pitch]) / r ** 2 / self.noise
        loud = level > 1
        clear = REACH * self.emitters * self.area * np.exp(-2 * r / FADES[self.pitch]) / r ** 2 / self.noise > 1      # beyond this only noise
        near = np.exp(-r / 250)
        return r[loud.argmax()] if loud.any() else self.listen, (np.where(clear, back, .5) * near).sum() / near.sum()


def turned(a, b):
    return (a - b + 180) % 360 - 180


def fly(kind, start, end, sonar, whole=True, turn_cost=.35, bold=1.0, speed=SPEED):
    x, z = start[1] * CELL + 20.0, start[0] * CELL + 20.0
    tx, tz = end[1] * CELL + 20.0, end[0] * CELL + 20.0
    heard, at, way, flown, trouble, pings = {}, 0.0, 1, 0.0, 0.0, 0
    n, straight_there = kind.shape[0], math.hypot(tx - x, tz - z)
    while math.hypot(tx - x, tz - z) > 60 and flown < 4 * straight_there:
        goal = math.degrees(math.atan2(tx - x, -(tz - z)))
        # which bearings get a pulse now: a fan of fixed dishes, or one dish on its way across the sweep
        if sonar.dishes > 1:
            now = [goal + (i - (sonar.dishes - 1) / 2) * sonar.sweep * 2 / (sonar.dishes - 1) for i in range(sonar.dishes)]
            wait = 2 * sonar.listen / PULSE_SPEED
        else:
            now = [goal + at]
            step = max(sonar.beam * .7, 8) if sonar.sweep else 0
            wait = max(2 * sonar.listen / PULSE_SPEED, step / sonar.turn)
            at += way * step
            if abs(at) > sonar.sweep:
                at, way = max(min(at, sonar.sweep), -sonar.sweep), -way
        for b in now:
            heard[round(b / 10) * 10 % 360] = (sonar.ping(kind, x, z, b), flown)
            pings += sonar.emitters
        # each bearing's free way, less what was flown since it was heard; then the best mix of free and in the right direction
        best, heading = None, goal
        for b, ((free, sum_), when) in heard.items():
            left, off = free - (flown - when), abs(turned(b, goal))
            if off <= 100 and flown - when < 600:
                worth = -sum_ - turn_cost * (1 - math.cos(math.radians(off))) - (flown - when) / 4000 if whole else min(left, 400) * (math.cos(math.radians(off)) + bold)
                if best is None or worth > best:
                    best, heading = worth, b
        if sonar.sweep == 0 and heard:                             # one fixed dish, a light and a person: something ahead, so turn aside
            free = heard[round(goal / 10) * 10 % 360][0][0]
            heading = goal + (45 if free < 200 else 0)
        for _ in range(max(int(wait / .5), 1)):
            x += math.sin(math.radians(heading)) * speed * .5
            z -= math.cos(math.radians(heading)) * speed * .5
            x, z = min(max(x, 0), n * CELL - 1), min(max(z, 0), n * CELL - 1)
            flown += speed * .5
            trouble += speed * .5 * (kind[int(z // CELL), int(x // CELL)] >= 0)
            if math.hypot(tx - x, tz - z) < 60:
                break
    return flown / straight_there, trouble, pings * 1.0, flown < 4 * straight_there


def smoothed(kind, need=.62):
    """The same map with only places where danger fills most of a 200-block square: no specks, wider lanes between."""
    n = kind.shape[0]
    full = np.pad((kind >= 0).astype(float), 2)
    share = sum(full[2 + a:2 + a + n, 2 + b:2 + b + n] for a in range(-2, 3) for b in range(-2, 3)) / 25
    out = np.where(share > need, kind, -1)
    for a, b in ((0, 1), (1, 0), (0, -1), (-1, 0)):                 # holes inside a danger take their neighbour's kind
        out = np.where((share > need) & (out < 0), np.roll(kind, (a, b), (0, 1)), out)
    return out


def trips(change=lambda k: k):
    for seed in range(12):
        kind = change(places(seed)[0])
        rng = np.random.default_rng(seed)
        for _ in range(3):
            while True:
                a, b = (tuple(int(v) for v in rng.integers(5, 145, 2)) for _ in range(2))
                if np.hypot(a[0] - b[0], a[1] - b[1]) > 75 and kind[a] < 0 and kind[b] < 0:
                    break
            yield kind, a, b


SETS = {
    "one small dish ahead, a light, a person": Sonar(sweep=0, listen=300),
    "three small fixed dishes": Sonar(wide=3, dishes=3, sweep=40, listen=400),
    "ring of seven": Sonar(wide=3, dishes=7, listen=400),
    "ring of seven, next to the engine": Sonar(wide=3, dishes=7, listen=400, noise=8),
    "wide dish 5x1, turning": Sonar(emitters=2, wide=5, sweep=60, listen=500),
    "tall dish 1x5, turning": Sonar(emitters=2, tall=5, sweep=60, listen=500),
    "wide dish 5x1, high pitch": Sonar(emitters=2, wide=5, pitch="high", sweep=60, listen=400),
    "big dish 5x3, turning": Sonar(emitters=2, wide=5, tall=3, sweep=60, listen=700),
    "huge dish 9x5, turning": Sonar(emitters=6, wide=9, tall=5, sweep=60, listen=1000),
}

PERFECT = Sonar(emitters=10 ** 9, wide=10, pitch="high", dishes=25, sweep=100, listen=500)


def run(job):
    name, sonar, whole, change, slow = job
    flights = list(trips(change))
    out = np.array([fly(k, a, b, sonar, whole, speed=SPEED * slow) for k, a, b in flights])
    plain = np.mean([straight(k, a, b)[2] for k, a, b in flights])
    seen = f"beam {sonar.beam:3.0f} deg, hears {sonar.range():5.0f}, {sonar.blocks:2.0f} blocks" if not name.startswith("knows") else " " * 37
    return (f"  {name:42}{seen}; danger {out[:, 1].mean():5.0f} ({out[:, 1].mean() / plain - 1:+5.0%}), trip x{out[:, 0].mean():.2f}, "
            f"{0 if name.startswith("knows") else out[:, 2].mean():5.0f} pulses' power, arrived {out[:, 3].mean():.0%}"), plain, np.mean([np.mean(k >= 0) for k, _, _ in flights])


def same(kind):
    return kind


if __name__ == "__main__":
    ring, wide = SETS["ring of seven"], SETS["wide dish 5x1, turning"]
    jobs = []
    for title, change in (("the map as it is", same), ("the map without specks", smoothed)):
        jobs += [(title, (n, s, True, change, 1.0)) for n, s in {**SETS, "knows everything within 500 blocks": PERFECT}.items()]
        jobs += [(title, ("ring of seven, first echo only", ring, False, change, 1.0)), (title, ("wide dish 5x1, flying at half speed", wide, True, change, .5))]
    with multiprocessing.Pool() as pool:
        last = None
        for (title, _), (line, plain, share) in zip(jobs, pool.imap(run, [j for _, j in jobs])):
            if title != last:
                print(f"{title}: {share:.0%} danger; straight there {plain:.0f} blocks in danger")
                last = title
            print(line)
