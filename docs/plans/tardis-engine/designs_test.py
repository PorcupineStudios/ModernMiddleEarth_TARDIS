"""Can an engine be fast but fragile, or slow but safe, just from how it is built? See ../tardis-engine-parts.md.

Nothing is labelled fast or safe. Every part weighs something; more fuel gives more power, more heat and trouble that grows
faster; and speed is power for its weight. A slower ship spends longer in the vortex, so it meets more events. The crew is a person who reacts in 8 seconds.
Run: python3 designs_test.py [flights]
"""
import multiprocessing
import random
import sys

import events_test as events

HULL, PIPE, VALVE, COOLANT = 10.0, 1.0, 0.25, 0.01     # weights: the rest of the ship, a coolant pipe, its valves, one unit of coolant
EVERY = 120.0                                          # seconds between events
TRIPS = {"short": 2.4, "medium": 12.0, "long": 30.0, "one crack": 24.0}    # distance; speed 0.05 covers 2.4 in 48 s

DESIGNS = {                                            # pipes, valves on them, throttle, spare coolant
    "high output: one pipe, no valves, no spare": ("A", False, 1.0, 0.0),
    "high output with two pipes, no valves": ("AB", False, 1.0, 0.0),
    "high output with two pipes and valves": ("AB", True, 1.0, 0.0),
    "high output, two valved pipes, spare coolant": ("AB", True, 1.0, 200.0),
    "middle: two valved pipes, spare coolant": ("AB", True, 0.6, 200.0),
    "tank: three valved pipes, much coolant": ("ABC", True, 0.45, 400.0),
}


def weight(design):
    pipes, valves, _, tank = design
    return HULL + len(pipes) * (PIPE + VALVE * valves) + tank * COOLANT


def speed(design):
    return design[2] / weight(design)


def crew(ship):
    """The person of events_test.py. Without valves a cracked pipe can't be shut; with no pipe left the fuel is turned down."""
    board, act = events.person(8.0)(ship)

    def do():
        act()
        if not ship.valves:
            ship.open = {p: True for p in ship.pipes}
        if not any(ship.open.values()):
            ship.fuel = min(ship.fuel, 0.25)
    return board, do


def fly(job):
    name, trip, flights = job
    design = DESIGNS[name]
    length = TRIPS[trip] / speed(design)

    class Built(events.Ship):
        pass
    Built.pipes, Built.valves, Built.usual, Built.tank = design
    Built.length = length
    good = 0
    for seed in range(flights):
        pick = random.Random(seed)
        count = int(length / EVERY) + (pick.random() < length / EVERY % 1)
        if trip == "one crack":
            count = 1
        ship = Built(seed, ["crack"] if trip == "one crack" else pick.choices(events.KINDS, k=count) if count else ["none"])
        ship.starts = [(EVERY * i + pick.uniform(5, 60), k) for i, (_, k) in enumerate(ship.starts)] if count else [(1e9, "crack")]
        _, act = crew(ship)
        while ship.time < length and not ship.end:
            act()
            ship.step()
        good += ship.end is None
    return good / flights, length


if __name__ == "__main__":
    flights = int(sys.argv[1]) if len(sys.argv) > 1 else 40
    jobs = [(name, trip, flights) for name in DESIGNS for trip in TRIPS]
    with multiprocessing.Pool() as pool:
        results = pool.map(fly, jobs, 1)
    print(f"{'':42}{'weight':>7}" + "".join(f"{t:>15}" for t in TRIPS))
    for i, name in enumerate(DESIGNS):
        row = results[i * len(TRIPS):(i + 1) * len(TRIPS)]
        print(f"{name:42}{weight(DESIGNS[name]):>7.1f}" + "".join(f"{good:>8.0%} {length:>4.0f} s" for good, length in row))
