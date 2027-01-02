"""A small simulator for the general engine parts in ../tardis-engine-parts.md.

Every contraption below is built only from the general parts and from nodes the logic panels already have.
Run: python3 parts_test.py
Numbers are for testing the idea, not a balance proposal.
"""
import random

STEP = 0.05                 # seconds, one game tick
POWER_PER_ARTRON = 10.0     # and as much again becomes heat
HEAT_PER_ARTRON = 10.0
CHAMBER_MASS = 8.0          # heat needed to warm a chamber by 1 degree
COOLANT_MASS = 0.2          # the same, for one unit of coolant
MOST_BURN = 3.0             # Artron a second
FUEL = 1e7                  # a tank this big keeps its pressure, so long runs stay at full flow
TURBINE_FROM = 40.0         # a turbine only works with fluid hotter than this
TURBINE_SHARE = 0.4         # of the heat above that, how much becomes power


class Tank:
    """Holds a fluid. A chamber's jacket is a small one that touches the chamber."""

    def __init__(self, size, amount=0.0, heat=0.0):
        self.size, self.amount, self.temp, self.fins = size, amount, heat, 0

    @property
    def fill(self):
        return self.amount / self.size

    def add(self, amount, temp):
        if amount > 0:
            self.temp = (self.temp * self.amount + temp * amount) / (self.amount + amount)
            self.amount += amount


class Chamber:
    """Burns whatever Artron reaches it. It has no throttle: a valve on its fuel pipe is the throttle."""

    def __init__(self, fins=0, jacket=0.0):
        self.fuel, self.temp, self.fins, self.dead = 0.0, 0.0, fins, False
        self.jacket = Tank(jacket) if jacket else None


class Ship:
    def __init__(self):
        self.links, self.tanks, self.chambers = [], [], []
        self.power = self.made = self.used = self.vented = self.push = self.burnt = self.radiated = 0.0
        self.cell, self.cell_size, self.time = 0.0, 0.0, 0.0

    def tank(self, *args, **more):
        self.tanks.append(Tank(*args, **more))
        return self.tanks[-1]

    def chamber(self, **more):
        self.chambers.append(Chamber(**more))
        if self.chambers[-1].jacket:
            self.tanks.append(self.chambers[-1].jacket)
        return self.chambers[-1]

    def link(self, kind, start, end, wire=lambda: 0.0, wide=2.0):
        """kind: valve, pump or turbine. An end of None is a vent, open to the outside. wire gives 0 to 1."""
        self.links.append((kind, start, end, wire, wide))

    def step(self):
        moves = []
        for kind, start, end, wire, wide in self.links:
            set_to = min(max(float(wire()), 0.0), 1.0)
            level = 0.0 if end is None or isinstance(end, Chamber) else end.fill
            if kind == "pump":
                rate = wide * set_to
                need = rate * 0.5 * STEP
                if self.cell < need:
                    rate = 0.0
                else:
                    self.cell -= need
                    self.used += need
            else:
                rate = wide * set_to * max(start.fill - level, 0.0)
            moves.append((kind, start, end, rate * STEP))
        for kind, start, end, amount in moves:
            amount = min(amount, start.amount)
            if isinstance(end, Tank):
                amount = min(amount, end.size - end.amount)
            start.amount -= amount
            temp = start.temp
            if kind == "turbine" and temp > TURBINE_FROM:
                gain = amount * COOLANT_MASS * (temp - TURBINE_FROM) * TURBINE_SHARE
                temp -= gain / (amount * COOLANT_MASS) if amount > 0 else 0
                self.store(gain)
            if end is None:
                self.vented += amount * COOLANT_MASS * temp
                self.push += amount * temp / 100
            elif isinstance(end, Chamber):
                end.fuel += amount
            else:
                end.add(amount, temp)
        for c in self.chambers:
            burn = 0.0 if c.dead else min(c.fuel, MOST_BURN * STEP)
            c.fuel -= burn
            self.burnt += burn
            self.store(burn * POWER_PER_ARTRON)
            c.temp += burn * HEAT_PER_ARTRON / CHAMBER_MASS
            lost = c.fins * 0.06 * c.temp * STEP
            c.temp -= lost / CHAMBER_MASS
            self.radiated += lost
            j = c.jacket
            if j and j.amount > 0:
                mass = j.amount * COOLANT_MASS
                even = (c.temp * CHAMBER_MASS + j.temp * mass) / (CHAMBER_MASS + mass)
                moved = min(0.6 * STEP, 1.0) * (even - j.temp) * mass
                j.temp += moved / mass
                c.temp -= moved / CHAMBER_MASS
            c.dead = c.dead or c.temp >= 100
        for t in self.tanks:
            if t.fins and t.amount > 0:
                lost = min(t.fins * 0.06 * STEP, t.amount * COOLANT_MASS) * t.temp
                t.temp -= lost / (t.amount * COOLANT_MASS)
                self.radiated += lost
        self.time += STEP

    def store(self, power):
        self.made += power
        self.cell = min(self.cell + power, self.cell_size)

    def held(self):
        """All energy still in the ship as heat."""
        return sum(c.temp * CHAMBER_MASS for c in self.chambers) + sum(t.temp * t.amount * COOLANT_MASS for t in self.tanks)


# Nodes the logic panels have. Each answers one tick late, as there.
class Node:
    def __init__(self, work):
        self.work, self.value = work, 0.0

    def tick(self):
        self.next = self.work()

    def __call__(self):
        return self.value


def above(source, on, off):
    node = Node(None)
    node.work = lambda: 1.0 if source() >= (off if node.value else on) else 0.0
    return node


def run(ship, seconds, nodes=()):
    for _ in range(int(round(seconds / STEP))):
        for node in nodes:
            node.tick()
        for node in nodes:
            node.value = node.next
        ship.step()


def simple(throttle, fins=2, jacket=0.0):
    ship = Ship()
    ship.cell_size = 100.0
    fuel = ship.tank(FUEL, FUEL)
    c = ship.chamber(fins=fins, jacket=jacket)
    ship.link("valve", fuel, c, throttle, wide=1.0)
    return ship, fuel, c


def check(name, passed, words):
    print(f"{'works ' if passed else 'FAILED'} {name}: {words}")
    return passed


def contraptions():
    good = True
    ship, _, c = simple(lambda: 0.8)
    run(ship, 600)
    good &= check("simple engine, 3 parts and a lever", not c.dead, f"80% throttle for 10 minutes, settles at {c.temp:.0f} degrees")

    times = simple(lambda: 1.0, fins=1)
    while not times[2].dead:
        times[0].step()
    plain = times[0].time

    ship, _, c = simple(lambda: 1.0, fins=1, jacket=10.0)
    reserve = ship.tank(60.0, 60.0)
    hot = above(lambda: c.temp, 80, 60)
    ship.link("valve", reserve, c.jacket, hot, wide=6.0)
    ship.link("valve", c.jacket, None, hot, wide=6.0)
    while not c.dead and ship.time < 900:
        run(ship, 1, [hot])
    good &= check("emergency coolant dump", ship.time > plain * 1.3, f"full throttle lasts {ship.time:.0f} s instead of {plain:.0f} s, then the tank is empty")

    ship, _, c = simple(lambda: 1.0, fins=1, jacket=10.0)
    c.jacket.amount = 5.0
    pool = ship.tank(20.0, 15.0)
    pool.fins = 3
    speed = Node(lambda: c.temp / 100)
    ship.link("pump", pool, c.jacket, speed, wide=4.0)
    ship.link("valve", c.jacket, pool, lambda: 1.0, wide=20.0)
    run(ship, 900, [speed])
    good &= check("cooling loop that speeds up when hot", not c.dead, f"full throttle for 15 minutes, settles at {c.temp:.0f} degrees, costs {ship.used / ship.made:.0%} of the power")

    ship, _, c = simple(lambda: 0.6)
    shot = ship.tank(10.0, 10.0)
    button = lambda: 1.0 if 60 <= ship.time < 70 else 0.0
    ship.link("valve", shot, c, button, wide=3.0)
    run(ship, 60)
    usual = ship.made / 60
    before = ship.made
    run(ship, 10)
    good &= check("boost bottle on a button", ship.made - before > usual * 10 * 1.5 and not c.dead, f"{(ship.made - before) / 10 / usual:.1f} times the power for 10 s, chamber reaches {c.temp:.0f} degrees")

    def hidden(rigged):
        ship, _, c = simple(lambda: 0.4, fins=0, jacket=10.0)
        c.jacket.amount = 5.0
        store = ship.tank(120.0, 100.0 if rigged else 0.0)
        ship.link("pump", store, c.jacket, lambda: 1.0, wide=6.0)
        ship.link("valve", c.jacket, store, lambda: 1.0, wide=30.0)
        while not c.dead and ship.time < 1200:
            ship.step()
        return ship
    bare, rigged = hidden(False), hidden(True)
    good &= check("silent running, no heat leaves the ship", rigged.time > bare.time * 1.5 and rigged.vented + rigged.radiated == 0, f"{rigged.time:.0f} s hidden instead of {bare.time:.0f} s, by soaking heat into a big tank")

    ship, _, c = simple(lambda: 1.0, fins=0, jacket=10.0)
    c.jacket.amount = 8.0
    cold = ship.tank(40.0, 30.0)
    cold.fins = 4
    ship.link("pump", cold, c.jacket, lambda: 1.0, wide=1.5)
    ship.link("turbine", c.jacket, cold, lambda: 1.0, wide=30.0)
    run(ship, 900)
    extra = ship.made / (ship.burnt * POWER_PER_ARTRON) - 1
    net = (ship.made - ship.used) / (ship.burnt * POWER_PER_ARTRON) - 1
    good &= check("waste heat turbine", net > 0.03 and not c.dead, f"{extra:.0%} more power from the same fuel, {net:.0%} after the pump, chamber at {c.temp:.0f} degrees")

    ship, _, c = simple(lambda: 0.5, jacket=10.0)
    water = ship.tank(40.0, 40.0)
    ship.link("valve", water, c.jacket, lambda: 1.0, wide=4.0)
    run(ship, 120)
    ship.link("valve", c.jacket, None, lambda: 1.0, wide=8.0)
    run(ship, 10)
    good &= check("steam thruster from a vent", ship.push > 0, f"a push of {ship.push:.1f} in 10 s with no drive at all")

    ship = Ship()
    ship.cell_size = 100.0
    fuel = ship.tank(FUEL, FUEL)
    a, b = ship.chamber(fins=1), ship.chamber(fins=1)
    swap = above(lambda: a.temp, 85, 80)  # with a wide gap, 85 and 45, the second one overheats while the first cools
    rest = Node(lambda: 1.0 - swap())
    ship.link("valve", fuel, a, rest, wide=1.0)
    ship.link("valve", fuel, b, swap, wide=1.0)
    run(ship, 900, [swap, rest])
    good &= check("two chambers that take turns", not a.dead and not b.dead, f"full power for 15 minutes at {a.temp:.0f} and {b.temp:.0f} degrees; one alone lasts {plain:.0f} s")

    ship, _, c = simple(lambda: 1.0, fins=1, jacket=10.0)
    c.jacket.amount = 5.0
    pool = ship.tank(20.0, 15.0)
    pool.fins = 3
    ship.link("pump", pool, c.jacket, lambda: 1.0 if ship.time < 300 else 0.0, wide=4.0)
    ship.link("valve", c.jacket, pool, lambda: 1.0, wide=20.0)
    run(ship, 300)
    calm = c.temp
    while not c.dead and ship.time < 2000:
        ship.step()
    good &= check("a pump cut in a fight", c.dead, f"calm at {calm:.0f} degrees, then {ship.time - 300:.0f} s to fix it or shut the fuel valve")
    return good


def no_free_energy(machines=300):
    """Random machines must never give more energy than their fuel and starting power held."""
    pick = random.Random(7)
    worst = 0.0
    for _ in range(machines):
        ship = Ship()
        ship.cell_size = 1000.0
        ship.cell = start = 50.0
        fuel = ship.tank(50.0, 50.0)
        chambers = [ship.chamber(fins=pick.randint(0, 3), jacket=10.0) for _ in range(pick.randint(1, 2))]
        tanks = [ship.tank(pick.uniform(5, 40)) for _ in range(pick.randint(1, 4))]
        for t in tanks:
            t.amount, t.fins = pick.uniform(0, t.size), pick.randint(0, 2)
        for c in chambers:
            ship.link("valve", fuel, c, lambda v=pick.random(): v, wide=2.0)
        coolant = tanks + [c.jacket for c in chambers]
        for _ in range(pick.randint(2, 8)):
            a, b = pick.sample(coolant, 2)
            ship.link(pick.choice(("valve", "pump", "turbine")), a, pick.choice((b, b, b, None)), lambda v=pick.random(): v, wide=pick.uniform(1, 10))
        run(ship, 60)
        given = ship.burnt * (POWER_PER_ARTRON + HEAT_PER_ARTRON)
        out = ship.made + ship.held() + ship.vented + ship.radiated
        worst = max(worst, abs(out - given) / max(given, 1))
    return check(f"no free energy in {machines} random machines", worst < 1e-6, f"energy in and out differ by at most {worst:.1e}")


if __name__ == "__main__":
    ok = contraptions()
    ok &= no_free_energy()
    raise SystemExit(0 if ok else 1)
