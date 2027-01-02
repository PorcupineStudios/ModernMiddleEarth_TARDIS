"""What is a scope that changes good for? Finding the exact heading of something hidden or moving. See ../tardis-sensors.md.

The search as players would wire it. Memory holds a direction and an angle. Ping one half of that; a flash means it is in there, so keep
that half; no flash before a Delay runs out means try the other half; nothing there either means it moved, so widen and go again.
Without the Delay the search stops at the first half that is empty, which is nearly always within a ping or two.
Compared with fixed scopes swept round by the same Delay. The target answers whenever it is within reach of the scope used. A ship that
moves while the signal is out gets its distances a little wrong; the last table says how much. All numbers are test numbers.
Run: python3 homing_test.py
"""
import math
import random

from detector_test import PULSE_SPEED, Detector, turned

EXACT = 4                          # degrees: the narrowest scope
SHIP = 20.0


class Search:
    """One search from a ship at 0, 0 that flies at the target once it knows the way."""

    def __init__(self, seed, detector, distance, speed, wait, ship=SHIP):
        rng = random.Random(seed)
        a, b = rng.uniform(0, 2 * math.pi), rng.uniform(0, 2 * math.pi)
        self.d, self.wait_for, self.ship = detector, wait, ship
        self.target, self.drift = [math.sin(a) * distance, math.cos(a) * distance], (math.sin(b) * speed, math.cos(b) * speed)
        self.at, self.facing, self.course, self.time, self.pings = [0.0, 0.0], 0.0, None, 0.0, 0

    def pass_time(self, seconds):
        for i, way in enumerate((math.sin, math.cos)):
            self.target[i] += self.drift[i] * seconds
            if self.course is not None:
                self.at[i] += way(math.radians(self.course)) * self.ship * seconds
        self.time += seconds

    def where(self):
        x, z = self.target[0] - self.at[0], self.target[1] - self.at[1]
        return math.degrees(math.atan2(x, z)), math.hypot(x, z)

    def ping(self, bearing, scope):
        self.pass_time(abs(turned(bearing, self.facing)) / self.d.turn())
        self.facing = bearing
        way, far = self.where()
        hit = abs(turned(way, bearing)) <= scope / 2 + .01 and far <= self.d.reach(scope) and 2 * far / PULSE_SPEED < self.wait_for
        self.pass_time(max(2 * far / PULSE_SPEED if hit else self.wait_for, .1))
        self.pings += 1
        return hit

    def halves(self, widest=120, limit=600):
        """The scope that changes."""
        middle, width = 0.0, 360.0
        while width > EXACT and self.time < limit:
            if width > widest:
                for turn in range(math.ceil(360 / widest)):
                    if self.ping(turn * widest, widest):
                        middle, width = turn * widest, widest
                        break
                continue
            half = width / 2
            for side in (-1, 1):
                if self.ping(middle + side * half / 2, half):
                    middle, width = middle + side * half / 2, half
                    break
            else:
                width *= 4                                       # it moved
        return self.done(middle, width <= EXACT)

    def sweep(self, *scopes, limit=600):
        """Fixed scopes, wide to narrow, each sweeping what the one before it found."""
        middle, width = 0.0, 360.0
        while self.time < limit:
            for scope in scopes:
                for i in range(math.ceil(width / scope)):
                    b = middle - width / 2 + scope * (i + .5)
                    if self.ping(b, scope):
                        middle, width = b, scope
                        break
                else:
                    middle, width = 0.0, 360.0
                    break
            else:
                return self.done(middle, True)
        return self.done(middle, False)

    def done(self, middle, found):
        return found, self.time, self.pings, abs(turned(self.where()[0], middle))


def tell(name, how, detector, distance=1000, speed=0.0, wait=3.0):
    out = [how(Search(s, detector, distance, speed, wait)) for s in range(200)]
    found = [o for o in out if o[0]]
    if not found:
        return print(f"  {name:44} never")
    mean = [sum(o[i] for o in found) / len(found) for i in (1, 2, 3)]
    print(f"  {name:44} found {len(found) / len(out):4.0%}, {mean[0]:5.0f} s, {mean[1]:4.0f} pings, off by {mean[2]:4.1f} deg")


if __name__ == "__main__":
    small, big = Detector(emitters=2, plates=2), Detector(emitters=8, plates=8)
    print(f"reach with a scope of 120, 60 and 4: small {small.reach(120):.0f}, {small.reach(60):.0f}, {small.reach(4):.0f}; big {big.reach(120):.0f}, {big.reach(60):.0f}, {big.reach(4):.0f}")
    halves = Search.halves
    for title, speed in (("standing still", 0), ("moving 5 blocks a second", 5), ("moving 15 blocks a second", 15)):
        print(f"something 1,000 blocks away, {title}")
        tell("big, scope that changes", halves, big, speed=speed)
        tell("big, fixed 4", lambda s: s.sweep(4), big, speed=speed)
        tell("big, fixed 60 and fixed 4", lambda s: s.sweep(60, 4), big, speed=speed)
        tell("big, fixed 60, 16 and 4", lambda s: s.sweep(60, 16, 4), big, speed=speed)
    print("the same standing still, other choices")
    tell("small, scope that changes, starts at 120", halves, small)
    tell("small, starts at 8 (that reaches it)", lambda s: s.halves(8), small)
    tell("big, waits 10 s for a flash", halves, big, wait=10.0)
    tell("big, waits 1 s (too short)", halves, big, wait=1.0)
    print("distance read from the flash, with something straight ahead")
    for ship in (20, 100):
        for far in (200, 1000):
            back = 2 * far / (PULSE_SPEED + ship)
            print(f"  ship {ship:3} blocks/s, {far:5} away when it pinged: reads {back * PULSE_SPEED / 2:4.0f}, is {far - ship * back:4.0f} when it flashes")
