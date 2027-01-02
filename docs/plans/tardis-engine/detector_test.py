"""Can a detector that only flashes when its signal comes back still steer a ship around danger? See ../tardis-sensors.md.

A pulse goes out one way. The first thing it hits, if the filters let that through, sends it back and Detection flashes once. So one
pulse tells two things: something is there, and (with a stopwatch) how far. Not what it is, nor how big. A detector held on instead of
pulsed says at once whether anything is within reach, but not how far.
Emitters and receiver plates make it reach further, a narrower scope too; the scope is also how exact the direction is. A heavy
detector turns slowly. Some of what drifts in the vortex is harmless, and without filters it flashes just the same.
The circuit: of all directions known to be free far enough, take the one nearest the goal; if none is, the one free the longest.
The ship flies the maps of vortex_places.py; currents don't push it here. All numbers are test numbers. Needs numpy.
Run: python3 detector_test.py
"""
import dataclasses
import functools
import math
import multiprocessing

import numpy as np

from vortex_places import CROWDED, LANES, places, straight

CELL, SPEED = 40, 20.0
PULSE_SPEED = 1000.0               # blocks a second, slow enough to time with a stopwatch
HELD = 5                           # a second held on costs as much as this many pulses
REACH = 200                        # one emitter, one plate, a scope of 60 degrees
HARMLESS = 6                       # after the dangers in the order of PLACES
JUNK = .08                         # share of the calm water with something harmless in it
DANGERS = frozenset(range(6))


@dataclasses.dataclass(frozen=True)
class Detector:
    emitters: int = 1
    plates: int = 1
    scope: float = 60                          # degrees
    fixed: tuple = ()                          # several detectors that never turn, by their angle from the course
    sweep: float = 0                           # one that swings this far to both sides
    ask: bool = False                          # one that looks where the ship wants to go, and only searches when that is not free
    zoom: bool = False                         # a scope that changes: one wide look, and narrow ones only when that flashes
    held: bool = False                         # held on instead of pulsed
    filters: frozenset = DANGERS | {HARMLESS}  # what it can hear; no filters is everything
    noise: float = 1.0
    need: float = 180                          # free blocks that are enough; asking for more makes long detours

    def reach(self, scope=None):
        """Twice as far takes four times the emitters or plates, or a quarter of the scope."""
        return REACH * math.sqrt(self.emitters * self.plates * 60 / (scope or self.scope) / self.noise)

    def turn(self):
        return 240 / (self.emitters + self.plates)               # degrees a second

    def blocks(self):
        return (self.emitters + self.plates + 2) * max(len(self.fixed), 1) + (not self.fixed)          # scope, receiver, swivel

    def ping(self, kind, x, z, bearing, scope=None):
        """Blocks to the first thing that sends the signal back, else how far it would have heard something."""
        scope = scope or self.scope
        reach = self.reach(scope)
        r = np.arange(20, reach, 20.0)[:, None]
        a = np.radians(bearing + np.linspace(-.5, .5, max(int(scope / 5), 3)) * scope)[None, :]
        n = kind.shape[0]
        i, j = ((z - np.cos(a) * r) // CELL).astype(int), ((x + np.sin(a) * r) // CELL).astype(int)
        k = np.where((i >= 0) & (i < n) & (j >= 0) & (j < n), kind[np.clip(i, 0, n - 1), np.clip(j, 0, n - 1)], -1)
        share = np.isin(k, list(self.filters)).mean(axis=1)                 # the less of the beam it fills, the nearer it must be
        hit = share >= np.maximum((r[:, 0] / reach) ** 2, .01)
        return (0 if self.held else r[hit.argmax(), 0]) if hit.any() else reach


def turned(a, b):
    return (a - b + 180) % 360 - 180


def fly(kind, start, end, d, speed=SPEED, stubborn=.5):
    x, z = start[1] * CELL + 20.0, start[0] * CELL + 20.0
    tx, tz = end[1] * CELL + 20.0, end[0] * CELL + 20.0
    n, there = kind.shape[0], math.hypot(tx - x, tz - z)
    heard, at, way, flown, trouble, power = {}, 0.0, 1, 0.0, 0.0, 0
    heading = math.degrees(math.atan2(tx - x, -(tz - z)))
    facing = heading
    while math.hypot(tx - x, tz - z) > 60 and flown < 3 * there:
        goal = math.degrees(math.atan2(tx - x, -(tz - z)))
        # a direction nearer the goal is better, and so is one near the course already flown
        order = sorted((goal + o for o in range(-120, 121, 15)), key=lambda b: abs(turned(b, goal)) + stubborn * abs(turned(b, heading)))
        looks = []                                               # (bearing, scope) one after another; fixed ones all at once
        if d.fixed:
            looks = [(heading + f, d.scope) for f in d.fixed] + [(goal, d.scope)] * (d.sweep > 0)
        elif d.ask:
            looks = [(b, d.scope) for b in order]
        elif d.sweep:
            step = max(d.scope * .7, 8)
            looks = [(goal + at, d.scope)]
            at += way * step
            if abs(at) > d.sweep:
                at, way = max(min(at, d.sweep), -d.sweep), -way
        if d.zoom:
            looks = [(goal, 60.0)] + looks
        wait = 0.0
        for b, scope in looks:
            free = d.ping(kind, x, z, b, scope)
            swing = 0 if d.fixed else abs(turned(b, facing)) / d.turn()
            facing = b
            wait += 0 if d.fixed else max(swing, .1 if d.held else 2 * free / PULSE_SPEED)
            power += d.emitters * (HELD * max(swing, .1) if d.held else 1)
            heard[round(b / 5) * 5 % 360] = (free, flown + wait * speed)
            if (d.ask or d.zoom and scope == 60) and free >= min(d.need, d.reach(scope) * .99):
                break
        if d.fixed:
            wait = 2 * d.reach() / PULSE_SPEED
        heard = {b: v for b, v in heard.items() if flown - v[1] < 300}
        known = [(b, free - max(flown - when, 0)) for b, (free, when) in heard.items() if abs(turned(b, goal)) <= 125]
        enough = [b for b, free in known if free >= min(d.need, d.reach() * .8)]
        if enough:
            heading = min(enough, key=lambda b: abs(turned(b, goal)) + stubborn * abs(turned(b, heading)))
        elif known and max(f for _, f in known) > 60:
            heading = max(known, key=lambda v: v[1] - abs(turned(v[0], goal)))[0]
        else:                                                    # everything flashes at once: the ship is in it, so straight on
            heading = goal
        for _ in range(max(round(wait / .25), 2)):
            x += math.sin(math.radians(heading)) * speed * .25
            z -= math.cos(math.radians(heading)) * speed * .25
            x, z = min(max(x, 0), n * CELL - 1), min(max(z, 0), n * CELL - 1)
            flown += speed * .25
            trouble += speed * .25 * (0 <= kind[int(z // CELL), int(x // CELL)] < HARMLESS)
            if math.hypot(tx - x, tz - z) < 60:
                break
    return flown / there, trouble, power / (flown / speed), flown < 3 * there


@functools.lru_cache
def trips(crowded, junk=JUNK):
    out = []
    for seed in range(12):
        kind = places(seed, rules=CROWDED if crowded else LANES)[0].copy()
        rng = np.random.default_rng(seed)
        flights = []
        while len(flights) < 3:
            a, b = (tuple(int(v) for v in rng.integers(5, 145, 2)) for _ in range(2))
            if np.hypot(a[0] - b[0], a[1] - b[1]) > 75 and kind[a] < 0 and kind[b] < 0:
                flights.append((a, b))
        lumps = rng.random(kind.shape) < junk
        kind[lumps & (kind < 0)] = HARMLESS
        out += [(kind, a, b) for a, b in flights]
    return out


FAN3, FAN7 = (-50, 0, 50), (-90, -60, -30, 0, 30, 60, 90)
WIDE = Detector(emitters=2, plates=2, scope=60, ask=True, filters=DANGERS)
NARROW = dataclasses.replace(WIDE, scope=20)
SWING = Detector(emitters=2, plates=2, scope=20, sweep=90, filters=DANGERS)
SETS = {
    "one, turned by hand": Detector(ask=True),
    "  with danger filters": Detector(ask=True, filters=DANGERS),
    "  held on instead of pulsed": Detector(ask=True, filters=DANGERS, held=True),
    "  scope 120": dataclasses.replace(WIDE, scope=120),
    "  scope 60": WIDE,
    "  scope 20": NARROW,
    "  scope 20, half speed": NARROW,
    "  scope 8": dataclasses.replace(WIDE, scope=8),
    "  scope that changes, 60 then 20": dataclasses.replace(NARROW, zoom=True),
    "  scope 20, 16 emitters and plates": dataclasses.replace(NARROW, emitters=8, plates=8),
    "  scope 20, beside the engine": dataclasses.replace(NARROW, noise=6),
    "swinging by itself": SWING,
    "  no filters": dataclasses.replace(SWING, filters=DANGERS | {HARMLESS}),
    "  three of the six filters": dataclasses.replace(SWING, filters=frozenset((0, 1, 4))),
    "  beside the engine": dataclasses.replace(SWING, noise=6),
    "  16 emitters and plates": dataclasses.replace(SWING, emitters=8, plates=8),
    "three fixed": Detector(emitters=2, plates=2, scope=40, fixed=FAN3, filters=DANGERS),
    "seven fixed": Detector(emitters=2, plates=2, scope=30, fixed=FAN7, filters=DANGERS),
}


def run(job):
    name, d, crowded, slow = job
    flights = trips(crowded)
    out = np.array([fly(k, a, b, d, SPEED * slow) for k, a, b in flights])
    plain = np.mean([straight(np.where(k == HARMLESS, -1, k), a, b)[2] for k, a, b in flights])
    return (f"  {name:36} {d.blocks():3} blocks, reach {d.reach():4.0f}; danger {out[:, 1].mean():5.0f} ({out[:, 1].mean() / plain - 1:+4.0%}), "
            f"trip x{out[:, 0].mean():.2f}, {out[:, 2].mean():5.1f} power a second, arrived {out[:, 3].mean():.0%}"), plain


if __name__ == "__main__":
    jobs = [(n, d, c, .5 if "half speed" in n else 1.0) for c in (False, True) for n, d in SETS.items()]
    with multiprocessing.Pool() as pool:
        last = None
        for (_, _, crowded, _), (line, plain) in zip(jobs, pool.imap(run, jobs)):
            if crowded != last:
                print(f"{'first map' if crowded else 'map with lanes'}: straight there {plain:.0f} blocks in danger")
                last = crowded
            print(line)
    print("which of 6 or 9 dangers is it, once something flashes? one filter at a time: up to 5 or 8 more pulses; "
          f"half of the filters at a time: {math.ceil(math.log2(6))} or {math.ceil(math.log2(9))}")
