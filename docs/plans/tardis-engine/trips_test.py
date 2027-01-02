"""Does one engine win every trip? Flies the engines of parts_test.py through trips that ask for different things.

Adds four rules to the parts, taken from how other games do it (see ../tardis-engine-parts.md):
- the ship asks for power, and the amount changes during a flight;
- a chamber takes RAMP seconds to go from idle to full;
- a lit chamber burns IDLE Artron a second just to stay lit, all of it into heat (Claude's own rule, not from a game);
- power nobody uses turns into heat in the engine, once the power cells are full.
Run: python3 trips_test.py [idle burn]
"""
import sys

from parts_test import FUEL, STEP, Node, Ship, above

RAMP = 10.0
IDLE = float(sys.argv[1]) if len(sys.argv) > 1 else 0.05
SMALL_CELL = 20.0


class Flying(Ship):
    def __init__(self, demand, closed):
        super().__init__()
        self.demand, self.closed, self.unmet, self.asked = demand, closed, 0.0, 0.0
        self.spare = 0.0

    def store(self, power):
        room = self.cell_size - self.cell
        self.spare += max(power - room, 0.0)
        super().store(power)

    def step(self):
        shut = self.closed(self.time)
        kept = [(x, x.fins) for x in self.chambers + self.tanks]
        if shut:
            for x, _ in kept:
                x.fins = 0
        super().step()
        for x, fins in kept:
            x.fins = fins
        for c in self.chambers:
            c.temp += self.spare / len(self.chambers) / 8.0
            if not c.dead:
                c.temp += IDLE * STEP * 20.0 / 8.0
                self.burnt += IDLE * STEP
        self.spare = 0.0
        need = self.demand(self.time) * STEP
        given = min(need, self.cell)
        self.cell -= given
        self.asked += need
        self.unmet += need - given


# name: (seconds, power asked for at a time, when no heat can leave the ship)
TRIPS = {
    "short hop": (120, lambda t: 6.0, lambda t: False),
    "gusts": (600, lambda t: 16.0 if t % 60 > 45 else 4.0, lambda t: False),
    "hot current": (600, lambda t: 6.0, lambda t: 200 < t < 400),
    "hunted": (900, lambda t: 4.0, lambda t: 200 < t < 700),
}


def build(trip, chambers=1, fins=2, cell=SMALL_CELL, steady=None, coolant=0.0):
    """steady: a fixed throttle; without it a wire from the cell's Charge sets the throttle. coolant: size of a tank in a pumped loop."""
    _, demand, closed = TRIPS[trip]
    ship = Flying(demand, closed)
    ship.cell_size, ship.cell = cell, cell
    fuel, nodes = ship.tank(FUEL, FUEL), []
    hand = {"open": 0.0}

    def ramp():
        want = steady if steady is not None else min(max((1.0 - ship.cell / cell) * 2.0, 0.0), 1.0)
        hand["open"] += max(min(want - hand["open"], STEP / RAMP), -STEP / RAMP)
        return hand["open"]

    throttle = Node(ramp)
    nodes.append(throttle)
    for _ in range(chambers):
        c = ship.chamber(fins=fins, jacket=10.0 if coolant else 0.0)
        ship.link("valve", fuel, c, throttle, wide=1.0)
        if coolant:
            c.jacket.amount = 5.0
            pool = ship.tank(coolant * 1.2, coolant)
            pool.fins = 3
            hot = above(lambda c=c: c.temp, 50, 40)
            nodes.append(hot)
            ship.link("pump", pool, c.jacket, hot, wide=4.0)
            ship.link("valve", c.jacket, pool, lambda: 1.0, wide=20.0)
    return ship, nodes


ENGINES = {
    "simple, fixed throttle": dict(steady=0.8),
    "twice as big, fixed throttle": dict(steady=0.8, chambers=2, fins=4),
    "looks after itself (Charge sets the throttle)": dict(),
    "the same, twice as big": dict(chambers=2),
    "the same, four times as big": dict(chambers=4),
    "the same, eight times as big": dict(chambers=8),
    "itself + big power cell": dict(cell=250.0),
    "itself + coolant store": dict(coolant=200.0),
    "itself + both": dict(cell=250.0, coolant=200.0),
    "itself + both, bigger coolant store": dict(cell=250.0, coolant=300.0),
}


def fly(trip, how):
    ship, nodes = build(trip, **how)
    for _ in range(int(TRIPS[trip][0] / STEP)):
        for n in nodes:
            n.tick()
        for n in nodes:
            n.value = n.next
        ship.step()
        if all(c.dead for c in ship.chambers):
            return f"overheats at {ship.time:.0f} s", ship.burnt
    short = ship.unmet / ship.asked
    return ("ok" if short < 0.02 else f"{short:.0%} short of power"), ship.burnt


if __name__ == "__main__":
    print(f"A lit chamber burns {IDLE} Artron a second to stay lit. Run with 0 to see it without that rule.")
    for name, how in ENGINES.items():
        print(name)
        for trip in TRIPS:
            result, burnt = fly(trip, how)
            print(f"    {trip:12} {result:26} {burnt:5.0f} Artron")
