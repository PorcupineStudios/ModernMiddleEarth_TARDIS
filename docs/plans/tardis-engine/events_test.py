"""Flight events that hit the ship's own machines, start small and grow. See ../tardis-engine-parts.md.

Each event feeds itself: left alone it grows faster and faster, and it stops only when its cause is dealt with.
Flown against: nobody, a simple automatic engine, a circuit for heat only, circuits for all four, and a person.
Every node of a circuit answers one tick late, as on the logic panels; the nodes used all exist there (pull request 303).
Run: python3 events_test.py [flights] [first seed]
"""
import math
import multiprocessing
import random
import sys

STEP = 0.05
NEEDS = {"drive": 3.0, "shield": 1.5, "lights": 0.5}
KINDS = ("hot spot", "crack", "surging", "leech")
FLIGHT = 420.0


class Ship:
    def __init__(self, seed, events):
        pick = random.Random(seed)
        self.time, self.temp, self.cell, self.pool, self.reserve = 0.0, 37.0, 40.0, 40.0, 200.0
        self.level = {k: 0.0 for k in KINDS}          # how strong each event is, 0 = none
        self.where = {"crack": pick.choice("AB"), "leech": pick.choice(list(NEEDS))}
        kinds = events if isinstance(events, (list, tuple)) else [events]
        self.starts = [(40.0 + 120.0 * i + pick.uniform(0, 30), k) for i, k in enumerate(kinds)]
        self.grow = {k: pick.uniform(0.8, 1.25) for k in KINDS}
        # what the crew or a circuit can set
        self.fuel, self.dump, self.open, self.lines = 0.6, 0.0, {"A": True, "B": True}, {k: True for k in NEEDS}
        self.flow_lost, self.draw = {"A": 0.0, "B": 0.0}, dict(NEEDS)
        self.unmet = self.asked = self.flow = 0.0
        self.end = None

    def step(self):
        t, lv = self.time, self.level
        for at, kind in self.starts:
            if t <= at < t + STEP:
                lv[kind] = max(lv[kind], {"hot spot": 0.5, "crack": 0.1, "surging": 0.1, "leech": 0.2}[kind])

        def change(kind, fed, up, down):
            if lv[kind] > 0:
                lv[kind] *= math.exp(STEP / up * self.grow[kind]) if fed else math.exp(-STEP / down)
                lv[kind] = min(lv[kind], 1000.0)
                if lv[kind] < 0.03:
                    lv[kind] = 0.0
        change("hot spot", self.temp > 28, 15.0, 2.0)                       # stays alive until the chamber is really cold
        change("crack", self.open[self.where["crack"]], 18.0, 4.0)          # grows while anything flows through that pipe
        change("surging", self.fuel > 0.3, 18.0, 5.0)                       # the flame swings until it is choked down
        change("leech", self.lines[self.where["leech"]], 15.0, 4.0)  # grows while it is fed

        swing = 1.0 + lv["surging"] * math.sin(2 * math.pi * t / 4.0)
        self.flow = self.fuel * max(swing, 0.0)
        ways = sum(self.open.values())
        for side in "AB":
            leak = lv["crack"] if side == self.where["crack"] and self.open[side] else 0.0
            self.flow_lost[side] = leak
            self.pool = max(self.pool - leak * STEP, 0.0)
        used = min(4.0 * self.dump, self.reserve / STEP)
        self.reserve -= used * STEP
        spilt = 0.95 if self.flow_lost[self.where["crack"]] > 0.3 else 0.0   # a dump into a cracked pipe mostly runs out
        cool = 0.05 + 0.0035 * self.pool * (1.0 if ways == 2 else 0.8 if ways else 0.0) + 0.12 * used * (1 - spilt)
        self.temp += (10.0 * self.flow + 1.0 * (self.flow > 0) + lv["hot spot"] - cool * self.temp) * STEP / 8.0
        self.cell = min(self.cell + 10.0 * self.flow * STEP, 40.0)
        for line, need in NEEDS.items():
            self.draw[line] = (need + (lv["leech"] if line == self.where["leech"] else 0.0)) if self.lines[line] else 0.0
        want = sum(self.draw.values()) * STEP
        share = min(1.0, self.cell / want) if want else 0.0
        self.cell -= want * share
        self.asked += sum(NEEDS.values()) * STEP
        self.unmet += sum(n * (1 - (share if self.lines[k] else 0.0)) for k, n in NEEDS.items()) * STEP
        self.time += STEP
        if self.temp >= 100:
            self.end = "overheats"
        elif lv["surging"] > 1.5:
            self.end = "flame blows out"
        elif self.unmet > 0.25 * sum(NEEDS.values()) * FLIGHT:
            self.end = "out of power"


class Board:
    """Nodes that each answer one tick after what they read, and a count of how many there are."""

    def __init__(self):
        self.work, self.value = {}, {}

    def node(self, name, work):
        self.work[name], self.value[name] = work, 0.0

    def tick(self):
        self.value.update({k: float(w()) for k, w in self.work.items()})

    def above(self, name, source, on, off):
        self.node(name, lambda: source() >= (off if self.value[name] else on))

    def wait(self, name, source, seconds):
        """Hold: stays on until its input has been off for some seconds."""
        left = [0.0]

        def work():
            left[0] = seconds if source() else max(left[0] - STEP, 0.0)
            return left[0] > 0
        self.node(name, work)


def nobody(ship):
    return Board(), lambda: None


def simple(ship):
    """The cell's charge sets the throttle; too hot opens the coolant."""
    b = Board()
    b.node("throttle", lambda: min(max((1 - ship.cell / 40.0) * 2.0, 0.0), 1.0))
    b.above("hot", lambda: ship.temp, 80, 60)

    def act():
        ship.fuel, ship.dump = b.value["throttle"], b.value["hot"]
    return b, act


def heat_circuit(b, ship, over=7):
    """Too hot for this throttle, so something else makes heat: shut the fuel, flood it, and hold until it is really cold."""
    v = b.value
    b.node("usual heat", lambda: 10.0 * ship.flow + 34.0)
    b.node("over", lambda: ship.temp - v["usual heat"])
    b.above("too hot", lambda: v["over"], over, over - 1)
    b.node("still warm", lambda: ship.temp > 18)
    b.node("flood", lambda: v["too hot"] or (v["flood"] and v["still warm"]))
    b.wait("held", lambda: v["flood"], 8.0)


def only_heat(ship):
    b = Board()
    heat_circuit(b, ship)

    def act():
        ship.fuel, ship.dump = (0.0 if b.value["held"] else 0.6), b.value["held"]
    return b, act


def everything(ship, over=7):
    b = Board()
    v = b.value
    heat_circuit(b, ship, over)
    for side in "AB":                                                       # flow in minus flow out of each pipe
        b.node(f"lost {side}", lambda s=side: ship.flow_lost[s])
        b.above(f"leak {side}", lambda s=side: v[f"lost {s}"], 0.3, 0.05)
        b.wait(f"shut {side}", lambda s=side: v[f"leak {s}"], 25.0)
    for line, need in NEEDS.items():                                        # what a line draws against what it should
        b.node(f"extra {line}", lambda k=line, n=need: ship.draw[k] - n)
        b.above(f"fed {line}", lambda k=line: v[f"extra {k}"], 0.6, 0.3)
        b.wait(f"cut {line}", lambda k=line: v[f"fed {k}"], 18.0)
    b.node("before", lambda: ship.flow)                                     # how fast the flow changes while the valve doesn't move
    b.node("change", lambda: abs(ship.flow - v["before"]) / STEP if ship.fuel == v["valve was"] else 0.0)
    b.node("valve was", lambda: ship.fuel)
    b.above("swinging", lambda: v["change"], 0.25, 0.1)
    b.wait("choke", lambda: v["swinging"], 15.0)

    def act():
        ship.fuel = 0.0 if v["held"] else 0.25 if v["choke"] else 0.6 if ship.cell > 30 else 0.8
        ship.dump = v["held"] and not (v["leak A"] or v["leak B"])
        ship.open = {s: not v[f"shut {s}"] for s in "AB"}
        ship.lines = {k: not v[f"cut {k}"] for k in NEEDS}
    return b, act


SEEN = {"hot spot": 2.5, "crack": 0.6, "surging": 0.3, "leech": 1.2}        # how strong before a person notices


def person(slow):
    """Tells the causes apart by looking, needs `slow` seconds to react, and does one thing at a time."""
    def make(ship):
        pick, b = random.Random(ship.starts[0][0]), Board()
        job = {"kind": None, "at": 0.0, "until": 0.0}

        def act():
            lv, now = ship.level, ship.time
            if job["kind"] is None:
                seen = [k for k in KINDS if lv[k] > SEEN[k]]
                if seen:
                    job["kind"], job["at"] = max(seen, key=lambda k: lv[k] / SEEN[k]), now + pick.uniform(0.6, 1.4) * slow
            elif now >= job["at"]:
                k = job["kind"]
                gone = lv[k] == 0.0
                if gone and job["until"] == 0.0:
                    job["until"] = now + pick.uniform(0.6, 1.4) * slow
                busy = not (gone and now >= job["until"])
                if k == "hot spot":
                    ship.fuel, ship.dump = (0.0, 1.0) if busy else (0.6, 0.0)
                elif k == "crack":
                    ship.open[ship.where["crack"]] = not busy
                elif k == "surging":
                    ship.fuel = 0.25 if busy else 0.6
                else:
                    ship.lines[ship.where["leech"]] = not busy
                if not busy:
                    job.update(kind=None, until=0.0)
        return b, act
    return make


CREWS = {"nobody": nobody, "simple automatic": simple, "circuit for heat only": only_heat, "circuits for all four": everything,
         "all four, tuned finer": lambda ship: everything(ship, 3),
         "a person, 3 s to react": person(3.0), "a person, 8 s to react": person(8.0), "a person, 20 s to react": person(20.0)}


def fly(seed, events, crew):
    ship = Ship(seed, events)
    board, act = crew(ship)
    for _ in range(5):          # the nodes settle while the ship is parked
        ship.flow = ship.fuel
        board.tick()
    while ship.time < FLIGHT and not ship.end:
        board.tick()
        act()
        ship.step()
    return ship, len(board.work)


def fly_all(job):
    """One crew on one kind of trip: how many got through, how short of power on average, how many nodes."""
    name, events, first, flights = job
    good, short = 0, 0.0
    for seed in range(first, first + flights):
        ship, nodes = fly(seed, events or random.Random(seed).choices(KINDS, k=3), CREWS[name])
        good += ship.end is None
        short += ship.unmet / ship.asked
    return good / flights, short / flights, nodes


if __name__ == "__main__":
    flights = int(sys.argv[1]) if len(sys.argv) > 1 else 40
    first = int(sys.argv[2]) if len(sys.argv) > 2 else 0
    trips = [(k, [k]) for k in KINDS] + [("three at random", None)]
    with multiprocessing.Pool() as pool:
        results = pool.map(fly_all, [(name, events, first, flights) for name in CREWS for _, events in trips], 1)
    print(f"{'':26}" + "".join(f"{name:>17}" for name, _ in trips) + "    nodes")
    for i, name in enumerate(CREWS):
        row = results[i * len(trips):(i + 1) * len(trips)]
        print(f"{name:26}" + "".join(f"{good:>10.0%} {short:>5.0%} " for good, short, _ in row) + f"{row[0][2]:>8}")
    print("Each pair: flights that got through, and how short of power they were on average.")
