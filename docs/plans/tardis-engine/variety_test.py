"""How repetitive do the dangers get, and does getting ready help? See ../tardis-dangers.md for the rules, dangers.py for the lists.

Flies trips over the current maps of vortex_places.py. Each danger has its own beat; a beat turns one card of that danger's
deck, and the card only hits when its way into the ship is open. A deck is gone through before it is shuffled again.
A hit strains the part; the part breaks when it has taken as many hits as its integrity, and calm water lets strain fade.
The machine's own malfunctions come by time alone: on average one every `stable` seconds, wherever the ship is.
Only counts damage: it doesn't run the engine. Needs numpy. Run: python3 variety_test.py
"""
import collections
import random

import numpy as np

from dangers import DANGERS, DECK, FAULTS, MALFUNCTIONS, WAYS
from vortex_places import currents, noise, route, straight

CELL, SIZE, SPEED = 40, 6000, 20.0
FADE = 20.0                        # seconds of calm that take one hit's strain off every part
OLD = {                            # the first version: five groups, each damage as likely as the next, everything can always be hit
    "heat": ("hot water", ("hot spot", "burst pipe", "stiff valve")),
    "rough water": ("time wind", ("cracked pipe", "surging fuel", "knocked off heading")),
    "rough water 2": ("shear", ("cracked pipe", "surging fuel", "knocked off heading")),
    "cold": ("thin water", ("crusted fins", "clogged pipe", "cracked pipe")),
    "growths": ("still water", ("power leech", "clogged pipe", "crusted fins")),
    "static": ("storm", ("blind gauge", "arcing cell", "repeating valve")),
}


def check():
    used = collections.Counter(f for d in DANGERS.values() for f, _, _ in d["cards"])
    assert set(used) == set(FAULTS), set(used) ^ set(FAULTS)
    for name, d in DANGERS.items():
        assert sum(n for _, _, n in d["cards"]) <= DECK and all(w in WAYS for _, w, _ in d["cards"]), name
    symptoms = collections.Counter(f[1] for f in FAULTS.values())
    cures = {f[3] for f in FAULTS.values()}
    assert min(symptoms.values()) >= 3 and len(cures) == len(FAULTS)
    print(f"{len(DANGERS)} dangers, {len(FAULTS)} kinds of damage on {len({f[0] for f in FAULTS.values()})} parts, {len(cures)} different cures")
    print("  what the needles show: " + ", ".join(f"{s} {n}" for s, n in symptoms.most_common()))
    print(f"  {sum(n > 1 for n in used.values())} kinds of damage come from more than one danger")


def world(seed):
    """Every danger's places. The first six follow from the current; wreckage, rifts and storms are stand-ins of a likely size."""
    at = np.arange(0, SIZE, CELL) + CELL / 2
    x, z = np.meshgrid(at, at)
    vx, vz, _ = currents(seed, x, z)
    fast = np.hypot(vx, vz)
    xz, xx = np.gradient(vx, CELL)
    zz, zx = np.gradient(vz, CELL)
    shear, gather, spin = np.hypot(xz + zx, xx - zz), xx + zz, np.abs(zx - xz)
    rng = np.random.default_rng(seed + 500)
    blobs = lambda n, r: np.any([np.hypot(x - a, z - b) < r for a, b in rng.uniform(0, SIZE, (n, 2))], axis=0)
    drift = noise((seed, 77))(x / 500, z / 500)
    masks = {"time wind": fast > 6.3, "shear": shear > .072, "hot water": gather < -.026, "thin water": gather > .026,
             "still water": (fast < 1.4) & (spin < .045), "echo": (spin > .06) & (fast < 3.5),
             "storm": blobs(6, 300), "wreckage": drift > .72, "bloom": blobs(8, 180)}
    kind = np.full(x.shape, -1)
    for m in masks.values():
        kind[m] = 0
    return masks, kind


def trips(count=60):
    out, share = [], collections.Counter()
    for seed in range(count // 5):
        masks, kind = world(seed)
        for k, m in masks.items():
            share[k] += m.mean() / (count // 5)
        rng = np.random.default_rng(seed)
        for _ in range(5):
            while True:
                a, b = (tuple(int(v) for v in rng.integers(5, 145, 2)) for _ in range(2))
                if np.hypot(a[0] - b[0], a[1] - b[1]) > 60 and kind[a] < 0 and kind[b] < 0:
                    break
            out.append((masks, straight(kind, a, b)[0], route(kind, a, b, 6)[0]))
    return out, share


def decks(old):
    if old:
        return {name: (DANGERS[place], place, [(f, None) for f in faults for _ in range(DECK // 3)]) for name, (place, faults) in OLD.items()}
    out = {}
    for name, d in DANGERS.items():
        cards = [(f, w) for f, w, n in d["cards"] for _ in range(n)]
        out[name] = (d, name, cards + [(None, None)] * (DECK - len(cards)))
    return out


def fly(flights, which, ready=None, old=False, dice=False, seed=1, integrity=1, stable=None, speed=SPEED):
    """The damage of each trip, in order. ready(danger) gives the ways a crew shuts when that danger is ahead."""
    pick, log, piles = random.Random(seed), [], {}
    everything = decks(old)
    own = [f for f, n in MALFUNCTIONS for _ in range(n)]
    for masks, *paths in flights:
        path, clock, strain, got = paths[which], collections.Counter(), collections.Counter(), []
        due = stable and pick.uniform(.5, 1.5) * stable
        for a, b in zip(path, path[1:]):
            step = CELL * np.hypot(a[0] - b[0], a[1] - b[1]) / speed
            if stable:
                due -= step
                if due <= 0:
                    due += pick.uniform(.5, 1.5) * stable
                    if not piles.get("own"):
                        piles["own"] = pick.sample(own, len(own))
                    got.append(("own", piles["own"].pop()))
            if not any(m[b] for m in masks.values()):
                for part in strain:
                    strain[part] = max(strain[part] - step / FADE, 0)
            for name, (d, place, cards) in everything.items():
                if not masks[place][b]:
                    clock[name] = max(clock[name] - step, 0)          # calm water lets the beat run back
                    continue
                clock[name] += step
                if clock[name] < d["beat"]:
                    continue
                clock[name] -= d["beat"]
                if dice:
                    fault, way = pick.choice(cards)
                else:
                    if not piles.get(name):
                        piles[name] = pick.sample(cards, len(cards))
                    fault, way = piles[name].pop()
                if fault and not (ready and way in ready(place)):
                    part = FAULTS[fault][0]
                    strain[part] += 1
                    if strain[part] >= integrity:
                        strain[part] = 0
                        got.append((name, fault))
        log.append(got)
    return log


def tell(name, log):
    flat = [f for t in log for _, f in t]
    again = np.mean([f in flat[max(i - 3, 0):i] for i, f in enumerate(flat)])
    first = lambda n: len({f for t in log[:n] for _, f in t})
    top, n = collections.Counter(flat).most_common(1)[0]
    print(f"  {name:32}{len(flat) / len(log):4.1f} a trip; one of the last three again {again:4.0%}; most common {top} {n / len(flat):.0%}; "
          f"different kinds after 5, 15, 60 trips: {first(5)}, {first(15)}, {first(60)}")
    return len(flat) / len(log)


def main_ways(danger, count=2):
    """The ways that let in most of a danger's cards: what a crew that knows the category would shut."""
    n = collections.Counter()
    for _, w, k in DANGERS[danger]["cards"]:
        n[w] += k
    return [w for w, _ in n.most_common(count)]


if __name__ == "__main__":
    check()
    flights, share = trips()
    print("share of the map: " + ", ".join(f"{k} {v:.0%}" for k, v in share.items()))
    print("60 trips in a straight line, nobody getting ready")
    tell("first version (five groups)", fly(flights, 0, old=True))
    plain = tell("new version", fly(flights, 0))
    tell("new version, dice, not a deck", fly(flights, 0, dice=True))
    print("getting ready, new version")
    for name, way, ready in (("shut the main way in", 0, lambda d: main_ways(d, 1)), ("shut the two main ways in", 0, main_ways),
                             ("fins always shut", 0, lambda d: ["fins"]), ("fly around it", 1, None), ("fly around it and shut one", 1, lambda d: main_ways(d, 1))):
        n = np.mean([len(t) for t in fly(flights, way, ready)])
        print(f"  {name:32}{n:4.1f} a trip, {1 - n / plain:.0%} less")
    alike = np.mean([len({f for _, f in t}) / len(t) for t in fly(flights, 0) if len(t) > 1])
    print(f"different kinds within one trip: {alike:.0%} of the damage")
    for name, old in (("first version", True), ("new version", False)):
        sets = [frozenset(f for _, f in t) for t in fly(flights, 0, old=old) if t]
        print(f"trips with the same set of damage as an earlier trip, {name}: {sum(k in sets[:i] for i, k in enumerate(sets))} of 60")
    print("integrity and stability apart: damage from the vortex + the machine's own malfunctions, a trip")
    for name, integrity, stable, speed in (("weak parts, shaky engine", 1, 60, 20), ("sturdy parts, shaky engine", 3, 60, 20), ("weak parts, stable engine", 1, 240, 20),
                                           ("sturdy parts, stable engine", 3, 240, 20), ("weak and shaky, half speed", 1, 60, 10), ("weak and shaky, 1.5 x speed", 1, 60, 30)):
        log = [d for t in fly(flights, 0, integrity=integrity, stable=stable, speed=speed) for d, _ in t]
        print(f"  {name:32}{sum(d != 'own' for d in log) / len(flights):4.1f} + {log.count('own') / len(flights):.1f}")
    print("how many hits a part takes: " + ", ".join(f"{i}: {np.mean([len(t) for t in fly(flights, 0, integrity=i)]):.1f} a trip" for i in (1, 2, 3, 4)))
    tell("both, middling ship", fly(flights, 0, integrity=2, stable=120))
