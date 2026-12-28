"""Nanites keep chewing after the ship has left their field. Can a person keep up, and is a hot place near enough to burn them off?

Every few seconds in the field one nest takes hold of the hull. A nest eats one hull block after another and splits when it has eaten enough, so a few
are a chore and many get away from you. A person clears one nest at a time and puts its blocks back; blocks eaten elsewhere wait. In a
hot place every nest dies after a while. When all hull blocks are gone the ship comes down where it is. The distances to a hot place are
measured on the maps of vortex_places.py. See ../tardis-dangers.md. All numbers are test numbers. Needs numpy.
Run: python3 nanite_test.py
"""

import numpy as np

from vortex_places import PLACES, places

HULL = 120                         # hull blocks
EATS, SPLITS = 15.0, 4             # seconds a block, blocks until a nest becomes two
CLEARS, PLACES_ONE = 10.0, 1.5     # seconds to scrape off a nest, and to put one block back
CATCH = 6.0                        # seconds in the field for each nest that takes hold
BURNS = 15.0                       # seconds in a hot place until all nests are dead
SPEED, LIMIT = 20.0, 1200


def trip(seconds, crew=1, late=0.0, hot=None):
    """From entering the field: (came down, seconds until free of nests, most hull blocks missing at once)."""
    nests = []                                                   # seconds eaten, for each
    missing, busy, worst, time = 0, 0.0, 0, 0.0
    heat_at = None if hot is None else seconds + hot / SPEED
    while time < LIMIT:
        time += .5
        if time <= seconds and time % CATCH < .5:
            nests.append(0.0)
        for i in range(len(nests)):
            nests[i] += .5
            if nests[i] % EATS == 0:
                missing += 1
            if nests[i] >= EATS * SPLITS:
                nests[i] = 0.0
                nests.append(0.0)
        if heat_at is not None and time >= heat_at + BURNS:
            nests = []
        if time > late:
            busy += .5 * crew
            if nests and busy >= CLEARS:
                nests.pop(0)
                busy -= CLEARS
            elif not nests and missing and busy >= PLACES_ONE:
                missing -= 1
                busy -= PLACES_ONE
        worst = max(worst, missing)
        if missing >= HULL:
            return True, time, HULL
        if not nests and time > seconds:
            return False, time, worst
    return False, LIMIT, worst


def to_heat(seeds=12, picks=200):
    """Blocks from a random calm spot to the nearest hot place."""
    hot, out = list(PLACES).index("pressed together"), []
    for seed in range(seeds):
        kind = places(seed)[0]
        rng, at = np.random.default_rng(seed), np.argwhere(kind == hot)
        inner = np.argwhere(kind[30:-30, 30:-30] < 0) + 30
        for p in inner[rng.integers(0, len(inner), picks)]:
            out.append(40 * np.sqrt(((at - p) ** 2).sum(axis=1).min()))
    return np.array(out)


if __name__ == "__main__":
    far = to_heat()
    near, usual, long = np.percentile(far, (10, 50, 90))
    print(f"to the nearest hot place: 10% within {near:.0f} blocks, half within {usual:.0f}, 90% within {long:.0f} ({usual / SPEED:.0f} s and {long / SPEED:.0f} s at {SPEED:.0f} blocks/s)")
    for blocks in (160, 320, 640, 1280):
        s = blocks / SPEED
        print(f"{blocks} blocks through the field ({s:.0f} s)")
        for name, k in (("nobody does anything", dict(crew=0)), ("one person, at once", {}), ("one person, a minute late", dict(late=s + 60)), ("two people, at once", dict(crew=2)),
                        ("nobody, usual way to the heat", dict(crew=0, hot=usual)), ("nobody, long way to the heat", dict(crew=0, hot=long)), ("one person and the usual way to the heat", dict(hot=usual))):
            down, t, worst = trip(s, **k)
            print(f"  {name:42} {'comes down after' if down else 'rid of them after'} {t:4.0f} s, {worst:3} of {HULL} hull blocks gone")
