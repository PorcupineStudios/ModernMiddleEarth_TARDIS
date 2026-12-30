"""When is it worth refining fuel? Each pass packs more power into the same tank but wastes some of the raw Artron. See ../tardis-engine-startup.md.

For each engine, trip and number of passes: the smallest tank that still gets there, and the raw Artron the trip really cost.
Run: python3 refine_test.py
"""
import numpy as np

import engine_loop as loop

PASSES = {"raw": (1.0, 1.0), "once": (1.6, .80), "twice": (2.5, .60), "three times": (3.6, .40)}     # power in the same tank; share of the raw kept
TRIPS = {"hop": 2400, "middle": 9000, "long": 24000, "very long": 60000}
ENGINES = {
    "pocket": dict(chambers=4, width=1, length=4, throttle=1, mix=1.14, squeeze=1.85, fins=7, lines=1, discs=2),
    "steady": dict(chambers=6, width=1, length=5, throttle=.6, mix=1, squeeze=1.57, flywheel=1, feet=2, warmer=1, fins=9, coolant=2, lines=2, valves=1, discs=3,
                   distance=3, shield=.07),
    "high output": dict(chambers=6, width=1, length=5, throttle=1, mix=1.1, squeeze=2.87, feet=1, turbine=1, fins=18, lines=2, valves=1, discs=3, distance=1),
}
ROOM = 85

for name, parts in ENGINES.items():
    tanks = np.arange(2, 61)
    x = np.zeros((len(tanks), len(loop.NAMES)))
    for k, v in parts.items():
        x[:, loop.NAMES.index(k)] = v
    x[:, loop.NAMES.index("tank")] = tanks
    print(f"{name:10}" + "".join(f"{t:>30}" for t in TRIPS) + "\n" + " " * 10 + "tank, whole engine, raw used  ".rjust(30) * len(TRIPS))
    for title, (packed, kept) in PASSES.items():
        loop.EXTRA["fuel"] = (1, 1, 1, 1 / packed, 0, 0)
        r, cells = loop.rules(8), []
        for trip, length in TRIPS.items():
            loop.TRIPS["this"] = (length, .3)
            f = loop.fly(x, 2, "this", 16, r)
            good = np.flatnonzero((f["arrives"] >= .8) & (f["e"]["blocks"] <= ROOM))
            if len(good):
                i = good[0]
                raw = f["fuel"][i] * length / 1000 * packed / kept
                cells.append(f"{tanks[i]}, {f['e']['blocks'][i]:.0f} blocks, {raw:,.0f}")
            else:
                cells.append("can't")
        print(f"{title:12}" + "".join(f"{c:>30}" for c in cells))
