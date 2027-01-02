"""Is the second concept (remains.py) more varied, does every passenger have a way out, and does the ship's floor plan matter? See ../tardis-dangers-flat.md.

The currents say where things settle (vortex_places.py); what lies in each such place is picked once, from what fits that current. A
trip crosses places in a straight line. Each place leaves its passenger in the room on the side the ship ran into it, and the passenger
walks through open doors to what it wants, here always the engine room, the worst case. A person clears one after another.
All numbers are test numbers. Needs numpy and scipy. Run: python3 remains_test.py
"""
import collections
import math
import random

import numpy as np
from scipy import ndimage

import dangers
import variety_test
from remains import MEET, REMAINS
from vortex_places import LANES, PLACES, masks, straight

CELL, SPEED = 40, 20.0
WALKS, CLEARS = 20.0, 25.0         # seconds a passenger needs for one room, and a person to get rid of one passenger, on the way included
SMALL = 6                          # squares: smaller places count as calm
PLANS = {                          # rooms, front row first; E is the engine room, # is nothing, doors between all neighbours
    "engine in front": ("E..", "...", "..."),
    "engine in the middle": ("...", ".E.", "..."),
    "engine at the back": ("...", "...", ".E."),
    "engine at the end of a corridor": ("...", "...", ".#.", ".#.", "..E"),
}


def check():
    for name, r in REMAINS.items():
        assert set(r["faults"]) <= set(dangers.FAULTS) and set(r["lies"]) <= set(PLACES) and set(r["cured"]) <= set(REMAINS), name
    used = {f for r in REMAINS.values() for f in r["faults"]}
    assert used == set(dangers.FAULTS), set(dangers.FAULTS) - used
    words = {w for pair in MEET for w in pair}
    print(f"{len(REMAINS)} remains, all {len(used)} kinds of damage kept, {len(MEET)} pairs of the {len(words)} passengers do something to each other (of {math.comb(len(words), 2)})")
    print("  what gets rid of most: " + ", ".join(f"{k} {n}" for k, n in collections.Counter(c for r in REMAINS.values() for c in r["cured"]).most_common(3)))
    print("  no place gets rid of: " + ", ".join(k for k, r in REMAINS.items() if not r["cured"]))


def world(seed):
    """The remains on each square, or None."""
    found, _ = masks(seed, rules=LANES)
    out = np.full(found[0].shape, None, object)
    for i, place in enumerate(PLACES):
        fits = [k for k, r in REMAINS.items() if place in r["lies"]]
        lumps, n = ndimage.label(found[i])
        for k in range(1, n + 1):
            here = lumps == k
            if here.sum() >= SMALL:
                out[here] = random.Random(f"{seed} {place} {k}").choice(fits)
    return out


def trips(count=60):
    for seed in range(count // 5):
        at, rng = world(seed), np.random.default_rng(seed)
        kind = np.where(at == None, -1, 0)                       # noqa: E711, compares every square
        for _ in range(5):
            while True:
                a, b = (tuple(int(v) for v in rng.integers(5, 145, 2)) for _ in range(2))
                if np.hypot(a[0] - b[0], a[1] - b[1]) > 60 and kind[a] < 0 and kind[b] < 0:
                    break
            path = straight(kind, a, b)[0]
            step = math.hypot(a[0] - b[0], a[1] - b[1]) * CELL / SPEED / max(len(path) - 1, 1)
            met, last = [], None
            for i, p in enumerate(path):
                if at[p] is not None and at[p] != last:
                    met.append((i * step, at[p]))
                last = at[p]
            yield met


def crossings(found, path):
    """The nine dangers in the order a trip meets them, with the second it happens; places smaller than two squares of the path don't count."""
    for name, m in found.items():
        for i in range(1, len(path) - 1):
            if m[path[i]] and m[path[i + 1]] and not m[path[i - 1]]:
                yield i * CELL / SPEED, name


def variety(flights):
    flights = [sorted(t) for t in flights]
    flat = [k for t in flights for _, k in t]
    again = np.mean([k in flat[max(i - 3, 0):i] for i, k in enumerate(flat)])
    together = lambda t: {frozenset((a, b)) for i, (s, a) in enumerate(t) for q, b in t[:i] if s - q < 60 and a != b}
    first = lambda n: (len({k for t in flights[:n] for _, k in t}), len({p for t in flights[:n] for p in together(t)}))
    print(f"{len(flat) / len(flights):.1f} places a trip; one of the last three again {again:.0%}; most common {collections.Counter(flat).most_common(1)[0][1] / len(flat):.0%}")
    print("different places, and different pairs aboard within a minute, after 5, 15, 60 trips: " + ", ".join("{} and {}".format(*first(n)) for n in (5, 15, 60)))


def cures():
    far = collections.defaultdict(list)
    for seed in range(12):
        at = world(seed)
        spots = {k: np.argwhere(at == k) for k in REMAINS}
        for k, r in REMAINS.items():
            if not len(spots[k]) or not r["cured"]:
                continue
            for p in spots[k][:: max(len(spots[k]) // 20, 1)]:
                d = [CELL * np.sqrt(((spots[c] - p) ** 2).sum(axis=1).min()) for c in r["cured"] if len(spots[c])]
                far[k].append(min(d) if d else 9999)
    print("blocks to the nearest place that gets rid of it, half of the time and nine times in ten")
    for k, d in far.items():
        print(f"  {k:20}{np.median(d):6.0f}{np.percentile(d, 90):7.0f}")


def reach(plan, side):
    """Rooms between the side that was hit and the engine room, for every room on that side."""
    rooms = {(i, j) for i, row in enumerate(plan) for j, c in enumerate(row) if c != "#"}
    engine = next(p for p in rooms if plan[p[0]][p[1]] == "E")
    far, queue = {engine: 0}, collections.deque([engine])
    while queue:
        i, j = queue.popleft()
        for q in ((i + 1, j), (i - 1, j), (i, j + 1), (i, j - 1)):
            if q in rooms and q not in far:
                far[q] = far[i, j] + 1
                queue.append(q)
    edge = {"front": [p for p in rooms if p[0] == 0], "side": [p for p in rooms if p[1] == 0]}[side]
    return [far[p] for p in sorted(edge)]


def layouts(flights):
    print("passengers that get to the engine room before one person has dealt with them, a trip")
    for name, plan in PLANS.items():
        line = []
        for doors in (1, 3):                                     # shut doors make each room take three times as long
            for side in ("front", "side"):
                far, pick, got = reach(plan, side), random.Random(1), 0
                for t in flights:
                    free = 0.0
                    for time, _ in t:
                        arrives = time + pick.choice(far) * WALKS * doors
                        done = max(free, time) + CLEARS
                        free = min(done, arrives + CLEARS)
                        got += done > arrives
                line.append(got / len(flights))
        print("  {:32}open doors: from the front {:.1f}, from the side {:.1f}; shut doors: {:.1f}, {:.1f}".format(name, *line))


if __name__ == "__main__":
    check()
    flights = list(trips())
    variety(flights)
    print("the nine dangers of dangers.py, counted the same way")
    variety([[(i, k) for i, k in crossings(found, path)] for found, path, _ in variety_test.trips()[0]])
    cures()
    layouts(flights)
