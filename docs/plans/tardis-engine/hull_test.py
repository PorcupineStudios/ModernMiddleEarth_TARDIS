"""The hull as a pumped system: does it stay a job at every level, and do choices matter? See ../tardis-dangers.md.

Every room is held open against the vortex by plasm in its walls. A hit always gets partly in and knocks plasm out. It also cracks the
wall unless it is a light hit on a full one; a softer wall cracks more. Through cracks plasm leaks out and raw time seeps in, spreads through open
doors and wears out the parts in the room. One pump feeds plasm from the store, one takes seepage out, and one person patches.
All numbers are test numbers. Needs numpy.
Run: python3 hull_test.py
"""
import math
import random

from dangers import VALUES
from shield_test import beats
from variety_test import trips

HOLDS, GRIP = 3.0, 1.5             # a full wall takes this much of a hit without cracking; each GRIP beyond that is a crack
HEAVY = 1000.0                     # this much plasm would halve the ship's speed
LEAST = .35                        # the share of a hit that gets through even a full wall
FULL = 10.0                        # as much plasm as a wall takes; more makes it bulge
STEP = 1.0
JOINED = {0: (1, 2, 3), 1: (0, 4), 2: (0, 5), 3: (0, 6), 4: (1, 7), 5: (2,), 6: (3,), 7: (4,)}      # room 0 is the console room


class Hull:
    def __init__(self, plasm=60, crew=True, doors=True, feed=1.0, drain=1.0, hold=None, rooms=8, shield=0.0, seed=0):
        self.pick, self.crew, self.doors, self.feed, self.drain, self.shield = random.Random(seed), crew, doors, feed, drain, shield
        self.n, self.hold = rooms, hold or (lambda i: 1.0)
        want = [self.hold(i) for i in range(rooms)]
        wall = [min(plasm * .7 * w / sum(want), FULL) for w in want]
        self.wall, self.store = wall, plasm - sum(wall)
        self.cracks, self.wet, self.lost = [0] * rooms, [0.0] * rooms, set()
        self.inside, self.busy, self.jobs = 0.0, 0.0, 0

    def rooms(self):
        return [i for i in range(self.n) if i not in self.lost]

    def hit(self, size):
        i = self.pick.choice(self.rooms())
        size = max(size - self.shield, 0)
        self.inside += size * (1 - (1 - LEAST) * self.wall[i] / FULL)
        if self.wall[i] <= 0 and self.cracks[i] >= 3 and i:
            self.lost.add(i)
            return
        self.cracks[i] += math.ceil(max(size - HOLDS * self.wall[i] / FULL, 0) / GRIP)
        self.wall[i] = max(self.wall[i] - size, 0)

    def tick(self):
        rooms = self.rooms()
        for i in rooms:
            leak = .1 * self.cracks[i] * STEP
            self.wall[i] = max(self.wall[i] - leak * .5, 0)
            self.wet[i] = min(self.wet[i] + leak, 10)
            self.inside += self.wet[i] * STEP / 150                    # seepage ages whatever is in the room
        for i in rooms:
            for j in JOINED[i]:
                if j in rooms and self.wet[i] > self.wet[j] and not (self.doors and self.cracks[i]):
                    move = (self.wet[i] - self.wet[j]) * .05 * STEP
                    self.wet[i] -= move
                    self.wet[j] += move
        low = min(rooms, key=lambda i: self.wall[i] / max(self.hold(i), .01))
        give = min(self.feed * STEP, self.store, FULL - self.wall[low])
        self.wall[low] += give
        self.store -= give
        wet = max(rooms, key=lambda i: self.wet[i])
        self.wet[wet] = max(self.wet[wet] - self.drain * STEP, 0)
        if self.crew and any(self.cracks[i] for i in rooms):
            self.busy += STEP
            if self.busy >= 8:
                worst = max(rooms, key=lambda i: self.cracks[i])
                self.cracks[worst] -= 1
                self.busy, self.jobs = 0.0, self.jobs + 1


def fly(paths, strength=1.0, **kinds):
    """Three trips' worth of dangers without landing: damage inside, patches made, rooms lost. Plasm is heavy, so a full hull flies slower."""
    speed = 20 / (1 + kinds.get("plasm", 60) / HEAVY)
    flights = beats(paths, speed)
    out = []
    for k in range(0, len(flights), 3):
        hull = Hull(seed=k, **kinds)
        for time, hits in flights[k:k + 3]:
            gap = time / (len(hits) + 1)
            for d in hits + [None]:
                for _ in range(int(gap)):
                    hull.tick()
                if d:
                    hull.hit(strength * sum(abs(v) for v in VALUES[d].values()))
        out.append((hull.inside, hull.jobs, len(hull.lost)))
    return [sum(c) / len(out) for c in zip(*out)]


if __name__ == "__main__":
    paths = trips(60)[0]
    show = lambda name, **k: print("  {:46}{:5.1f} damage inside, {:4.1f} patches, {:4.2f} rooms lost".format(name, *fly(paths, **k)))
    print("more and more plasm, one person patching")
    for p in (20, 40, 60, 100, 160, 300):
        show(f"{p} plasm", plasm=p)
    print("the same in places twice as strong")
    for p in (20, 60, 160, 300):
        show(f"{p} plasm", plasm=p, strength=2)
    print("60 plasm, different ways to run it")
    show("nobody patches", crew=False)
    show("nobody patches, doors open", crew=False, doors=False)
    show("no pumps", feed=0, drain=0)
    show("only the drain pump", feed=0)
    show("only the plasm pump", drain=0)
    print("30 plasm: spread it, or choose")
    show("spread evenly", plasm=30)
    show("engine and console rooms first (3 of 8)", plasm=30, hold=lambda i: 1.0 if i < 3 else .2)
    print("60 plasm, other ships")
    show("four rooms", rooms=4)
    show("a shield that takes 2 off each hit", shield=2)
    show("the same, 160 plasm", shield=2, plasm=160)
    show("the same, in places twice as strong", shield=2, plasm=160, strength=2)
    show("160 plasm, nobody patches", crew=False, plasm=160)
