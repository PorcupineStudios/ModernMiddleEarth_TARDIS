"""Flight events that hit the ship's own machines, start small and grow. See ../tardis-engine-parts.md.

Two symptoms, three causes each, and every cause needs its own cure:
  the engine runs hot   hot spot (flood it), cracked pipe (shut that pipe), crusted fins (shut the fins, let the crust melt)
  power runs low        surging fuel (choke it), clogged fuel pipe (blow it back), power leech (cut the machine it sits on)
Each event feeds itself and stops only when its cause is dealt with. Circuits are tried with better and better sensors.
Every node answers one tick late, as on the logic panels; the nodes used all exist there (pull request 303).
Run: python3 events_test.py [flights] [first seed]
"""
import math
import multiprocessing
import random
import sys

STEP = 0.05
NEEDS = {"drive": 3.0, "shield": 1.5, "lights": 0.5}
KINDS = ("hot spot", "crack", "crust", "surging", "clog", "leech")
FLIGHT = 420.0
FIRST = {"hot spot": 0.5, "crack": 0.1, "crust": 0.05, "surging": 0.1, "clog": 0.05, "leech": 0.2}


class Ship:
    pipes, valves, usual, tank, length = "AB", True, 0.6, 200.0, FLIGHT     # designs_test.py tries other ships

    def __init__(self, seed, events):
        pick = random.Random(seed)
        self.needs = {k: n * self.usual / 0.6 for k, n in NEEDS.items()}
        self.time, self.temp, self.cell, self.pool, self.reserve = 0.0, 37.0, 40.0, 40.0, self.tank
        self.level = {k: 0.0 for k in KINDS}          # how strong each event is, 0 = none
        self.where = {"crack": pick.choice(self.pipes), "leech": pick.choice(list(NEEDS))}
        self.starts = [(40.0 + 120.0 * i + pick.uniform(0, 30), k) for i, k in enumerate(events)]
        self.grow = {k: pick.uniform(0.8, 1.25) * self.usual / 0.6 for k in KINDS}      # trouble grows faster in an engine run harder
        self.still()
        self.flow_lost, self.draw = {p: 0.0 for p in self.pipes}, dict(self.needs)
        self.unmet = self.asked = 0.0
        self.flow = self.fuel
        self.end = None

    def still(self):
        """Everything a crew or a circuit can set, at its usual place."""
        self.fuel, self.dump, self.back, self.fins = self.usual, 0.0, False, True
        self.open, self.lines = {p: True for p in self.pipes}, {k: True for k in NEEDS}

    def step(self):
        t, lv = self.time, self.level
        for at, kind in self.starts:
            if t <= at < t + STEP:
                lv[kind] = max(lv[kind], FIRST[kind])

        def change(kind, fed, up, down):
            if lv[kind] > 0:
                lv[kind] *= math.exp(STEP / up * self.grow[kind]) if fed else math.exp(-STEP / down)
                lv[kind] = min(lv[kind], 1000.0)
                if lv[kind] < 0.03:
                    lv[kind] = 0.0
        change("hot spot", self.temp > 28, 15.0, 2.0)                       # stays alive until the chamber is really cold
        change("crack", self.open[self.where["crack"]], 18.0, 4.0)          # grows while anything flows through that pipe
        change("crust", self.fins, 9.0 if self.dump else 16.0, 4.0)         # grows on working fins, faster on colder ones
        change("surging", self.fuel > 0.3, 18.0, 5.0)                       # the flame swings until it is choked down
        change("clog", not self.back, 18.0, 2.0)                            # packs tighter until it is blown back
        change("leech", self.lines[self.where["leech"]], 15.0, 4.0)         # grows while it is fed

        swing = max(1.0 + lv["surging"] * math.sin(2 * math.pi * t / 4.0), 0.0) / (1.0 + 0.5 * lv["surging"])
        self.flow = 0.0 if self.back else self.fuel * swing / (1.0 + lv["clog"])
        ways = sum(self.open.values())
        for side in self.pipes:
            leak = lv["crack"] if side == self.where["crack"] and self.open[side] else 0.0
            self.flow_lost[side] = leak
            self.pool = max(self.pool - leak * STEP, 0.0)
        used = min(4.0 * self.dump, self.reserve / STEP)
        self.reserve -= used * STEP
        spilt = 0.95 if self.flow_lost[self.where["crack"]] > 0.3 else 0.0  # a dump into a cracked pipe runs out
        cool = 0.05 + 0.0035 * self.pool * (0.0, 0.8, 1.0, 1.1)[ways]
        cool = (cool + 0.12 * used * (1 - spilt)) / (1.0 + lv["crust"]) if self.fins else 0.02
        self.temp += (10.0 * self.flow + 1.0 * (self.flow > 0) + lv["hot spot"] - cool * self.temp) * STEP / 8.0
        self.cell = min(self.cell + 10.0 * self.flow * STEP, 40.0)
        for line, need in self.needs.items():
            self.draw[line] = (need + (lv["leech"] if line == self.where["leech"] else 0.0)) if self.lines[line] else 0.0
        want = sum(self.draw.values()) * STEP
        share = min(1.0, self.cell / want) if want else 0.0
        self.cell -= want * share
        self.asked += sum(self.needs.values()) * STEP
        self.unmet += sum(n * (1 - (share if self.lines[k] else 0.0)) for k, n in self.needs.items()) * STEP
        self.time += STEP
        if self.temp >= 100:
            self.end = "overheats"
        elif lv["surging"] > 1.5:
            self.end = "flame blows out"
        elif self.unmet > 0.2 * sum(self.needs.values()) * self.length:
            self.end = "out of power"

    def damage(self, part):
        """What an integrity sensor on one part reads, 0 = whole. It says how bad, never what is wrong."""
        lv = self.level
        worn = {"chamber": lv["hot spot"] / 8, "fins": lv["crust"], "fuel pipe": lv["clog"], "A": 0.0, "B": 0.0, **{k: 0.0 for k in NEEDS}}
        worn[self.where["crack"]] = lv["crack"]
        worn[self.where["leech"]] = lv["leech"] / 2
        return worn[part] / (1 + worn[part])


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


def cures(ship, v):
    """Turns the circuits' answers into valve settings. Missing answers count as off."""
    def on(name):
        return bool(v.get(name))
    ship.still()
    ship.back = on("clogged")
    ship.fins = not on("crusted")
    ship.open = {s: not on(f"shut {s}") for s in "AB"}
    ship.lines = {k: not on(f"cut {k}") for k in NEEDS}
    ship.dump = on("flood") and not (on("leak A") or on("leak B"))
    ship.fuel = 0.0 if on("flood") else 0.25 if on("choke") or on("crusted") else 0.8 if ship.cell < 30 else 0.6


def basic(ship):
    """Temperature and charge only. It sees that something is wrong, not what, so it tries one cure after another."""
    b = Board()
    v = b.value
    b.above("hot", lambda: ship.temp, 48, 40)
    b.above("low", lambda: 40 - ship.cell, 8, 2)
    turn = {"hot": 0.0, "low": 0.0}
    for name, tries in (("hot", ("shut A", "shut B", "crusted", "flood")), ("low", ("choke", "clogged") + tuple(f"cut {k}" for k in NEEDS))):
        def clock(n=name, length=len(tries)):
            turn[n] = (turn[n] + STEP / 12.0) % length if v[n] else turn[n]
            return int(turn[n])
        b.node(f"turn {name}", clock)
        for i, cure in enumerate(tries):
            b.node(cure, lambda n=name, i=i: v[n] and v[f"turn {n}"] == i)
    return b, lambda: cures(ship, v)


def flows(b, ship):
    v = b.value
    for side in "AB":                                                       # flow in minus flow out of each pipe
        b.node(f"lost {side}", lambda s=side: ship.flow_lost[s])
        b.above(f"leak {side}", lambda s=side: v[f"lost {s}"], 0.3, 0.05)
        b.wait(f"shut {side}", lambda s=side: v[f"leak {s}"], 25.0)
    for line, need in NEEDS.items():                                        # what a line draws against what it should
        b.node(f"extra {line}", lambda k=line, n=need: ship.draw[k] - n)
        b.above(f"fed {line}", lambda k=line: v[f"extra {k}"], 0.6, 0.3)
        b.wait(f"cut {line}", lambda k=line: v[f"fed {k}"], 18.0)
    surge(b, ship)
    b.node("asked", lambda: ship.fuel)                                      # less fuel than the valve should give, and steady
    b.node("missing", lambda: 1 - ship.flow / v["asked"] if v["asked"] > 0.5 and not ship.back else 0.0)
    b.above("thin", lambda: v["missing"], 0.2, 0.1)
    b.node("steady thin", lambda: v["thin"] and not v["swinging"] and not v["choke"])
    b.wait("sure", lambda: not v["steady thin"], 3.0)
    b.wait("clogged", lambda: not v["sure"], 8.0)


def surge(b, ship):
    v = b.value
    b.node("before", lambda: ship.flow)                                     # how fast the flow changes while the valve is still
    b.node("change", lambda: abs(ship.flow - v["before"]) / STEP if ship.fuel == v["valve was"] and not ship.back else 0.0)
    b.node("valve was", lambda: ship.fuel)
    b.above("swinging", lambda: v["change"] if v["change"] < 3 else 0.0, 0.2, 0.1)
    b.wait("choke", lambda: v["swinging"], 15.0)


def heat(b, ship):
    """Hotter than this throttle should make it, and no pipe leaks: it guesses a hot spot."""
    v = b.value
    b.node("usual heat", lambda: 10.0 * ship.flow + 34.0)
    b.node("over", lambda: ship.temp - v["usual heat"])
    b.above("too hot", lambda: v["over"], 4, 3)
    b.node("still warm", lambda: ship.temp > 18)
    b.node("cooling", lambda: v["too hot"] or (v["cooling"] and v["still warm"]))
    b.wait("flood", lambda: v["cooling"], 8.0)


def flow_sensors(ship):
    b = Board()
    flows(b, ship)
    heat(b, ship)
    return b, lambda: cures(ship, b.value)


def integrity(with_flow):
    def make(ship):
        """One integrity sensor on each part, so it knows where the trouble is."""
        b = Board()
        v = b.value
        cure = {"chamber": ("flood", 8.0), "fins": ("crusted", 10.0), "fuel pipe": ("clogged", 5.0), "A": ("shut A", 10.0), "B": ("shut B", 10.0)}
        cure.update({k: (f"cut {k}", 8.0) for k in NEEDS})
        for part, (name, seconds) in cure.items():
            b.above(f"hurt {part}", lambda p=part: ship.damage(p), 0.15, 0.04)
            b.wait(name, lambda p=part: v[f"hurt {p}"], seconds)
        if with_flow:
            surge(b, ship)
        return b, lambda: cures(ship, v)
    return make


SEEN = {"hot spot": 2.5, "crack": 0.6, "crust": 0.25, "surging": 0.3, "clog": 0.25, "leech": 1.2}   # when a person notices


def person(slow):
    """Tells the causes apart by looking, needs about `slow` seconds to react, and does one thing at a time."""
    def make(ship):
        pick = random.Random(ship.starts[0][0])
        job = {"kind": None, "at": 0.0, "until": 0.0}

        def act():
            lv, now = ship.level, ship.time
            if job["kind"] is None:
                seen = [k for k in KINDS if lv[k] > SEEN[k]]
                if seen:
                    job.update(kind=max(seen, key=lambda k: lv[k] / SEEN[k]), at=now + pick.uniform(0.6, 1.4) * slow, until=0.0)
                return
            if now < job["at"]:
                return
            k = job["kind"]
            if lv[k] == 0.0 and job["until"] == 0.0:
                job["until"] = now + pick.uniform(0.6, 1.4) * slow
            ship.still()
            if lv[k] == 0.0 and now >= job["until"]:
                job["kind"] = None
            elif k == "hot spot":
                ship.fuel, ship.dump = 0.0, 1.0
            elif k == "crack":
                ship.open[ship.where["crack"]] = False
            elif k == "crust":
                ship.fins, ship.fuel = False, 0.25
            elif k == "surging":
                ship.fuel = 0.25
            elif k == "clog":
                ship.back = True
            else:
                ship.lines[ship.where["leech"]] = False
        return Board(), act
    return make


CREWS = {"nobody": nobody, "simple automatic": simple, "basic gauges, tries in turn": basic, "flow sensors": flow_sensors,
         "integrity sensors": integrity(False), "integrity and flow": integrity(True),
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
    trips = [(k, [k]) for k in KINDS] + [("three random", None)]
    with multiprocessing.Pool() as pool:
        results = pool.map(fly_all, [(name, events, first, flights) for name in CREWS for _, events in trips], 1)
    print(f"{'':28}" + "".join(f"{name:>13}" for name, _ in trips) + "    nodes")
    for i, name in enumerate(CREWS):
        row = results[i * len(trips):(i + 1) * len(trips)]
        print(f"{name:28}" + "".join(f"{good:>7.0%} {short:>5.0%}" for good, short, _ in row) + f"{row[0][2]:>8}")
    print("Each pair: flights that got through, and how short of power they were on average.")
