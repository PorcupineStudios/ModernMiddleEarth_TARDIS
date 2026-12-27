"""Do invented hulls and shields beat the obvious ones? See ../tardis-dangers.md.

A beat throws a few kinds of damage at the ship (dangers.VALUES). The shield takes its share first and costs power while it is on.
What is left meets the hull: up to three layers, each a plain material that stops some kinds and lets others through. Stopping
wears a layer out. What is left after that is inside. Every build there is flies the same trips; the good ones are those no other
build beats on damage, weight and power together. All numbers are test numbers. Needs numpy. Run: python3 hull_test.py
"""
import collections
import itertools
import multiprocessing
import sys

import numpy as np

from dangers import DANGERS, VALUES
from variety_test import CELL, SPEED, trips

# material: how much it takes before it is gone, weight, carries charge, how much of each kind it stops a beat
MATERIALS = {
    "iron": (12, 3.0, True, dict(force=3, wear=2, life=1)),
    "copper": (6, 2.0, True, dict(force=1, wear=1, echo=3)),
    "glass": (5, 1.0, False, dict(charge=4, life=3, wear=1)),
    "cork": (5, 0.5, False, dict(heat=3, force=2)),
    "coolant pipe": (4, 1.5, True, dict(heat=3)),
    "cable": (2, 0.5, True, dict(life=3)),
}
FILTERS = [()] + [(m,) for m in MATERIALS] + list(itertools.combinations(MATERIALS, 2))
PULSE, SURGE = 2.0, 8              # seconds of field a beat needs; power to start the field each time
PUMP, BAIT = 2, 2                  # power for pumping heat away, for feeding a leech on a cable
CELL_GAIN, CRUST = 2, 3            # power a cell gets from one unit of charge; how much a crust of cold thickens the hull
HOLE = 3                           # this much getting in through one beat makes a hole


def beats(paths):
    """Per trip: the seconds it takes and the dangers that hit, in order."""
    out = []
    for masks, path, _ in paths:
        clock, hits, time = collections.Counter(), [], 0.0
        for a, b in zip(path, path[1:]):
            step = CELL * ((a[0] - b[0]) ** 2 + (a[1] - b[1]) ** 2) ** .5 / SPEED
            time += step
            for name, d in DANGERS.items():
                clock[name] = clock[name] + step if masks[name][b] else max(clock[name] - step, 0)
                if clock[name] >= d["beat"]:
                    clock[name] -= d["beat"]
                    hits.append(name)
        out.append((time, hits))
    return out


def field(filters):
    """A bare emitter stops a little of everything. A material in front of it makes the field like that material; two share it."""
    if not filters:
        return collections.defaultdict(lambda: 1)
    out = collections.Counter()
    for m in filters:
        for kind, n in MATERIALS[m][3].items():
            out[kind] += n / len(filters)
    return out


def fly(build, flights, only=None):
    """Damage inside, weight, power won or lost, holes: all a trip."""
    layers, cell, filters, when = build
    stops = field(filters) if when else {}
    inside = power = holes = 0.0
    for time, hits in flights:
        left = [MATERIALS[m][0] for m in layers]
        power -= time if when == "always" else (PULSE + SURGE) * len(hits) if when == "pulsed" else 0
        if only:
            hits = [only] * 6
        for danger in hits:
            got = 0.0
            for kind, n in VALUES[danger].items():
                cold, n = n < 0, max(abs(n) - (stops[kind] if when else 0), 0)
                for i, m in enumerate(layers):
                    if n <= 0:
                        break
                    if left[i] <= 0:
                        continue
                    stop = min(n, MATERIALS[m][3].get(kind, 0), left[i])
                    if not stop:
                        continue
                    n -= stop
                    if m == "coolant pipe":
                        if cold:
                            left[0] += CRUST
                        else:
                            power -= PUMP
                    elif m == "cable":
                        power -= BAIT
                    else:
                        left[i] -= stop
                if kind == "charge" and n > 0 and cell and any(k > 0 for k in left):
                    power += CELL_GAIN * n
                    n = 0
                got += n
            inside += got
            holes += got >= HOLE
    n = len(flights)
    return inside / n, sum(MATERIALS[m][1] for m in layers), power / n, holes / n


def name(build):
    layers, cell, filters, when = build
    shield = "" if not when else f"; {when} shield" + (f" through {' + '.join(filters)}" if filters else "")
    return (" / ".join(layers) or "bare") + (" + power cell" if cell else "") + shield


def work(chunk):
    return [fly(b, FLIGHTS) for b in chunk]


FLIGHTS = beats(trips(30)[0])

if __name__ == "__main__":
    print(f"{sum(len(h) for _, h in FLIGHTS) / len(FLIGHTS):.1f} beats a trip of {sum(t for t, _ in FLIGHTS) / len(FLIGHTS):.0f} s")
    hulls = [(l, c) for k in range(4) for l in itertools.product(MATERIALS, repeat=k) for c in ((False, True) if l and MATERIALS[l[-1]][2] else (False,))]
    builds = [(l, c, f, w) for l, c in hulls for f, w in [((), None)] + [(f, w) for f in FILTERS for w in ("always", "pulsed")]]
    chunks = [builds[i:i + 400] for i in range(0, len(builds), 400)]
    with multiprocessing.Pool() as pool:
        score = np.array([r for part in pool.map(work, chunks) for r in part])
    at = {b: i for i, b in enumerate(builds)}
    cost = score[:, :3] * (1, 1, -1)                              # lower is better in all three
    worse = lambda i: np.all(cost <= cost[i] + 1e-9, axis=1) & np.any(cost < cost[i] - 1e-9, axis=1)
    show = lambda i: print(f"  {name(builds[i]):78}{score[i][0]:5.1f} inside, {score[i][3]:3.1f} holes, weight {score[i][1]:4.1f}, power {score[i][2]:+5.0f}")
    print("the obvious builds, and how many builds beat each in every way")
    for b in (((), False, (), None), (("iron",), False, (), None), (("iron",) * 3, False, (), None), ((), False, (), "always"),
              (("iron",) * 3, False, (), "always"), (("iron",), False, (), "always")):
        show(at[b])
        print(f"      beaten by {worse(at[b]).sum()}")
    best = [i for i in range(len(builds)) if not worse(i).any()]
    print(f"{len(builds)} builds, {len(best)} that nothing beats outright")
    tight = [i for i in best if score[i][0] <= score[at[("iron",) * 3, False, (), None]][0]]
    print(f"of those, {len(tight)} let in no more than three iron plates; examples, lightest first")
    for i in sorted(tight, key=lambda i: tuple(cost[i][[1, 0]]))[:: max(len(tight) // 12, 1)]:
        show(i)
    print("how many of the best use each: " + ", ".join(f"{m} {sum(m in builds[i][0] or m in builds[i][2] for i in best)}" for m in MATERIALS)
          + f"; no shield {sum(not builds[i][3] for i in best)}, pulsed {sum(builds[i][3] == 'pulsed' for i in best)}, always {sum(builds[i][3] == 'always' for i in best)}")
    print("six beats of one danger and nothing else: the lightest hull without a shield that lets the least in")
    for danger in DANGERS:
        i = min(range(len(hulls)), key=lambda i: ((r := fly((*hulls[i], (), None), FLIGHTS[:1], danger))[0], r[1], -r[2]))
        r = fly((*hulls[i], (), None), FLIGHTS[:1], danger)
        print(f"  {danger:12}{name((*hulls[i], (), None)):44}{r[0]:4.1f} inside, weight {r[1]:.1f}, power {r[2]:+.0f}")
