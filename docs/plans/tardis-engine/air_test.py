"""A hole in the hull lets the room's air out. How fast must the door be shut, and can one person repair a room without air? See ../tardis-dangers.md.

Eight rooms as in hull_test.py. Each missing hull block lets out a share of the room's air every second; air evens out through open doors.
The person repairs from inside on one breath, goes out to breathe and comes back; each time the door opens the next room loses air.
All numbers are test numbers. Run: python3 air_test.py
"""
from hull_test import JOINED

OUT = .03                          # share of a room's air each missing block lets out a second
FLOW = .25                         # share of the difference that goes through an open door a second
SUPPLY = .02                       # rooms' worth of air the ship makes a second, given to the emptiest room that isn't sealed
THIN = .2                          # below this nobody can breathe
BREATH, REFILL = 15.0, 4.0         # seconds one breath lasts, and to catch it again
WALK, DOOR, PLACE = 2.0, 1.0, 1.5  # seconds from the door to the hole, that the door stands open, and to put one block back
HURT = 2.0                         # health a second without breath; a player has 20


def step(air, holes, broken, sealed, dt=.25):
    new = air[:]
    new[broken] -= air[broken] * min(OUT * holes * dt, 1)
    for i, near in JOINED.items():
        for j in near:
            if i < j and not (sealed and broken in (i, j)):
                move = (air[i] - air[j]) * FLOW * dt
                new[i], new[j] = new[i] - move, new[j] + move
    low = min((i for i in JOINED if not (sealed and i == broken)), key=lambda i: new[i])
    new[low] = min(new[low] + SUPPLY * dt, 1)
    return new


def leak(holes, shut, seconds=120, broken=3):
    """Rooms nobody can breathe in after so many seconds, and the air left in the other rooms, when the door is shut after `shut` seconds."""
    air, t = [1.0] * len(JOINED), 0.0
    while t < seconds:
        air = step(air, holes, broken, shut is not None and t >= shut)
        t += .25
    return sum(a < THIN for a in air), sum(a for i, a in enumerate(air) if i != broken) / (len(air) - 1)


def repair(holes, lock=False, suit=False, reckless=False, broken=3):
    """(Trips in, seconds, health lost, air left in the other rooms). Reckless: stays until it is done, without breathing."""
    air, time, trips, hurt = [1.0] * len(JOINED), 0.0, 0, 0.0
    air[broken] = 0.0

    def wait(seconds, sealed=True):
        nonlocal air, time
        for _ in range(round(seconds / .25)):
            air = step(air, holes, broken, sealed)
        time += seconds

    while holes:
        trips += 1
        wait(DOOR, lock)                                         # an airlock never has both doors open
        inside = WALK
        wait(WALK)
        while holes and (suit or reckless or inside + PLACE + WALK <= BREATH):
            wait(PLACE)
            inside += PLACE
            holes -= 1
        wait(WALK)
        inside += WALK
        hurt += 0 if suit else max(inside - BREATH, 0) * HURT
        wait(DOOR, lock)
        if holes and not suit:
            wait(REFILL)
    return trips, time, hurt, sum(a for i, a in enumerate(air) if i != broken) / (len(air) - 1)


if __name__ == "__main__":
    print("two minutes after the hull breaks: rooms nobody can breathe in (of 8), and air left in the other seven")
    for holes in (1, 4, 12):
        print(f"  {holes:2} blocks missing: " + "; ".join(f"{n} {leak(holes, s)[0]} and {leak(holes, s)[1]:.0%}" for n, s in (("shut at once", 0), ("after 20 s", 20), ("after a minute", 60), ("never", None))))
    print("repairing a sealed room: trips in, seconds, health lost, air left in the other seven")
    for holes in (1, 6, 12, 30):
        for name, k in (("on one breath at a time", {}), ("without coming out", dict(reckless=True)), ("one breath, through an airlock", dict(lock=True)), ("in a suit", dict(suit=True))):
            print("  {:2} blocks, {:32}{:2} trips, {:4.0f} s, {:3.0f} of 20 health, {:.0%}".format(holes, name, *repair(holes, **k)))
