"""An autopilot is only maths a player wires up: does it arrive, and does a detour button work? See ../tardis-engine-parts.md.

The ship only ever takes a heading and a throttle. The circuit uses nodes the logic panels have (pull request 303):
  Subtract, Subtract   target X and Z minus the ship's own
  Heading              those two into compass degrees
  Distance, Above, Not close enough? then the throttle goes to 0
  Toggle, Switch       the detour button: while it is on, a hand dial steers instead
with two Constants for the target: ten nodes. The currents push the ship all the time and the circuit isn't told about them.
Needs numpy. Run: python3 autopilot_test.py
"""
import math

import numpy as np

from vortex_places import FULL_SPEED, currents

NODES = ("constant", "constant", "subtract", "subtract", "heading", "distance", "above", "not", "toggle", "switch")
STEP = 0.5
CLOSE = 20.0


def fly(seed, start, target, fix_every, detour=None):
    """fix_every: seconds between position fixes, 0 = always on, None = only before the start. detour: (from, until, degrees off)."""
    x, z = start
    known, since, time, flown = start, 0.0, 0.0, 0.0
    while time < 900:
        if fix_every == 0 or fix_every and since >= fix_every:
            known, since = (x, z), 0.0
        dx, dz = target[0] - known[0], target[1] - known[1]
        # with an old fix the circuit counts the seconds since (Stopwatch and Divide, two more nodes) to know when to stop
        if math.hypot(dx, dz) - since * FULL_SPEED < CLOSE:
            break
        heading = math.atan2(dx, -dz)
        if detour and detour[0] <= time < detour[1]:
            heading += math.radians(detour[2])
        px, pz, _ = currents(seed, np.array([x]), np.array([z]))
        x += (math.sin(heading) * FULL_SPEED + px[0]) * STEP
        z += (-math.cos(heading) * FULL_SPEED + pz[0]) * STEP
        time, since, flown = time + STEP, since + STEP, flown + FULL_SPEED * STEP
    return math.hypot(target[0] - x, target[1] - z), time


if __name__ == "__main__":
    rng = np.random.default_rng(5)
    trips = []
    while len(trips) < 25:
        a, b = rng.uniform(500, 5500, 2), rng.uniform(500, 5500, 2)
        if math.dist(a, b) > 2000:
            trips.append((len(trips), tuple(a), tuple(b)))
    print(f"{len(NODES)} nodes, 25 trips of {np.mean([math.dist(a, b) for _, a, b in trips]):.0f} blocks on average")
    for name, fix, detour in (("one fix before leaving", None, None), ("a fix every 30 s", 30, None), ("a fix every 10 s", 10, None),
                              ("position always on", 0, None), ("always on, with a 25 s detour", 0, (20, 45, 60)),
                              ("one fix, with a 25 s detour", None, (20, 45, 60))):
        out = np.array([fly(s, a, b, fix, detour) for s, a, b in trips])
        print(f"{name:32} lands {np.median(out[:, 0]):5.0f} blocks off (worst {out[:, 0].max():5.0f}), {out[:, 1].mean():4.0f} s")
