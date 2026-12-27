"""Is a person on a switch better than automation, on the same engine? See ../tardis-engine-parts.md.

One chamber, two fins, a small power cell, a throttle valve and a second fuel valve for boost. Gusts come every 60 s, last 15 s
and are seen coming. The person flips the boost switch early; the automation can only react to the cell running down.
Run: python3 hands_test.py
"""
import random

from parts_test import FUEL, STEP, Node, above
from trips_test import RAMP, Flying

EVERY, GUST, CALM_NEED, GUST_NEED = 60.0, 15.0, 4.0, 16.0
FLIGHT = 600.0


def ramped(want):
    held = {"open": 0.0}

    def work():
        held["open"] += max(min(want() - held["open"], STEP / RAMP), -STEP / RAMP)
        return held["open"]
    return Node(work)


def fly(boost_for, throttle=None, cell=20.0):
    """boost_for(ship) says whether the boost valve is wanted open. throttle: fixed, or None to follow the cell's charge."""
    ship = Flying(lambda t: GUST_NEED if t % EVERY > EVERY - GUST else CALM_NEED, lambda t: False)
    ship.cell_size = ship.cell = cell
    fuel, c = ship.tank(FUEL, FUEL), ship.chamber(fins=2)
    base = ramped(lambda: throttle if throttle is not None else min(max((1.0 - ship.cell / cell) * 2.0, 0.0), 1.0))
    boost = ramped(lambda: boost_for(ship))
    ship.link("valve", fuel, c, base, wide=1.0)
    ship.link("valve", fuel, c, boost, wide=1.2)
    hottest = 0.0
    while ship.time < FLIGHT and not c.dead:
        for n in (base, boost):
            n.tick()
        for n in (base, boost):
            n.value = n.next
        ship.step()
        hottest = max(hottest, c.temp)
    return ship, hottest, c.dead


def person(early, late, slip, seed=1):
    """Flips on `early` seconds before a gust and off `late` seconds before it ends, each up to `slip` seconds wrong."""
    pick = random.Random(seed)
    slips = [(pick.uniform(-slip, slip), pick.uniform(-slip, slip)) for _ in range(int(FLIGHT / EVERY) + 2)]

    def switch(ship):
        for i, (a, b) in enumerate(slips):
            start, end = EVERY * (i + 1) - GUST - early + a, EVERY * (i + 1) - late + b
            if start <= ship.time < end:
                return 1.0
        return 0.0
    return switch


def automatic(on, off, lag=0.0):
    """Boost when the charge falls under `on`, stop when it is back over `off`. The gauge sends a reading every `lag` seconds."""
    state = {"open": 0.0, "seen": 1.0, "next": 0.0}

    def work(ship):
        if ship.time >= state["next"]:
            state["seen"], state["next"] = ship.cell / ship.cell_size, ship.time + lag
        charge = state["seen"]
        state["open"] = 1.0 if charge < (off if state["open"] else on) else 0.0
        return state["open"]
    return work


def show(name, flight):
    ship, hottest, dead = flight
    text = f"overheats at {ship.time:.0f} s" if dead else f"{ship.unmet / ship.asked:4.0%} short of power, hottest {hottest:.0f}"
    print(f"{name:44} {text}, {ship.burnt:.0f} Artron")


def best_automatic(lag, throttle=0.4):
    """The best of 55 settings: first one that survives, then the least short of power."""
    tries = [(fly(automatic(on / 10, off / 10, lag), throttle), on, off) for on in range(1, 11) for off in range(on, 11)]
    return min(tries, key=lambda r: (r[0][2], r[0][0].unmet / r[0][0].asked))


if __name__ == "__main__":
    show("nobody touches it: fixed throttle", fly(lambda s: 0.0, 0.4))
    show("automatic throttle, no boost valve", fly(lambda s: 0.0))
    for lag in (0.0, 5.0, 10.0, 15.0):
        flight, on, off = best_automatic(lag)
        show(f"boost by gauge every {lag:.0f} s, tuned ({on}0/{off}0%)", flight)
    flight, on, off = best_automatic(0.0, None)
    show(f"instant gauge on boost and throttle ({on}0/{off}0%)", flight)
    for slip in (0.0, 1.0, 2.0, 3.0):
        runs = [fly(person(7, 4, slip, seed), 0.4) for seed in range(20)]
        lost = sum(r[2] for r in runs)
        short = sum(r[0].unmet / r[0].asked for r in runs) / len(runs)
        burnt = sum(r[0].burnt for r in runs) / len(runs)
        print(f"{f'boost by hand, up to {slip:.0f} s off, 20 flights':44} {short:4.1%} short of power, hottest {max(r[1] for r in runs):.0f}, {burnt:.0f} Artron, {lost} overheat")
