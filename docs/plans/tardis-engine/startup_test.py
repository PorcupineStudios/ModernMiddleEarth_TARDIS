"""Starting a cold engine: by hand, with simple logic, and with logic that has this engine's own numbers. See ../tardis-engine-loop.md.

One rule makes it hard: a cold chamber burns badly. Fuel it can't burn yet piles up, and when the chamber warms up all of it goes at once.
So whoever starts it feeds a little, waits for the glow, and feeds more as it warms, with the fins shut at first and open in time.
Fuel runs down from a tank above, so a full tank pushes harder than a nearly empty one, and a warm engine is not started like a cold one:
every start is tried with a full and a low tank, from cold and half warm.
Heating faster than the walls can take cracks them; too much unburnt fuel drowns the flame. Everybody, person or logic, sees the same needles.
All numbers are invented. Run: python3 startup_test.py
"""
import multiprocessing
import random

STEP = 0.1
# walls: heat it takes to warm up; bite: how fast warm fuel burns; crack: fastest safe heating, degrees a second; and where the zones start
ENGINES = {
    "pocket": dict(walls=1.0, bite=.8, feed=1.2, cool=.030, crack=4.0, drown=9.0, zones=(45, 70, 85, 100)),
    "high output": dict(walls=1.8, bite=.9, feed=4.0, cool=.060, crack=4.5, drown=14.0, zones=(55, 78, 90, 100)),
    "miser": dict(walls=1.6, bite=.25, feed=1.0, cool=.018, crack=1.6, drown=7.0, zones=(60, 68, 80, 100)),
    "steady": dict(walls=4.5, bite=.5, feed=4.0, cool=.060, crack=1.6, drown=22.0, zones=(40, 72, 88, 100)),
}                                                                       # zones: green, yellow, red, danger
HEAT, LIMIT = 10.0, 600.0
CASES = [(level, warm) for level in (1.0, .4) for warm in (0.0, .5)]     # how full the tank is; how warm the engine still is, as a share of green
FUELS = {"plain": (1, 1), "bright": (2.5, .8), "thick": (.35, 1.4), "cool": (.8, .6)}      # how fast it burns, how much heat it gives


class Engine:
    def __init__(self, name, case=(1.0, 0.0), fuel="plain"):
        self.__dict__.update(ENGINES[name])
        self.level, warm = case
        self.quick, self.hot = FUELS[fuel]
        self.bucket = 0.0
        self.temp, self.fuel, self.rate, self.time, self.lit, self.calm = warm * self.zones[0], 0.0, 0.0, 0.0, False, 0.0
        self.valve, self.fins, self.spark, self.end = 0.0, 0.0, False, None

    def step(self):
        self.fuel += self.feed * self.valve * self.level ** .5 * STEP
        down = min(.18 * self.bucket * STEP, self.bucket)                   # a scoop in the hopper runs down fast at first, then slower
        self.bucket, self.fuel = self.bucket - down, self.fuel + down
        if self.spark and self.fuel > .1 * self.drown:
            self.lit = True
        warm = min(max(self.temp / self.zones[0], 0), 1.3)
        burn = min(self.quick * self.bite * self.fuel * (.06 + .94 * warm ** 1.5), self.fuel / STEP) if self.lit else 0.0
        self.fuel -= burn * STEP
        if self.lit and burn < .03 * self.feed and not self.spark:
            self.lit = False
        self.rate = (HEAT * self.hot * burn - self.cool * (.15 + .85 * self.fins) * self.temp * 5) / self.walls / 5
        self.temp += self.rate * STEP
        self.time += STEP
        self.calm = self.calm + STEP if self.zones[0] <= self.temp < self.zones[1] and burn > .25 * self.feed else 0.0
        if self.fuel > self.drown:
            self.end = "drowned"
        elif self.rate > self.crack:
            self.end = "cracked"
        elif self.temp > self.zones[2]:
            self.end = "too hot"
        elif self.calm > 8:
            self.end = "running"
        elif self.time > LIMIT:
            self.end = "never got going"


def start(name, crew, case=(1.0, 0.0), fuel="plain"):
    engine = Engine(name, case, fuel)
    while not engine.end:
        crew(engine)
        engine.step()
    return engine.end, engine.time


def every(names, act):
    """The same circuit on every case; a circuit counts only when all of them work."""
    total = 0.0
    for name in names:
        for case in CASES:
            end, time = start(name, act, case)
            if end != "running":
                return end, 1e9
            total += time
    return "running", total / len(CASES) / len(names)


def simple(numbers):
    """A gauge and two Aboves: one trickle until it is warm, then the running setting. Six nodes."""
    trickle, warm, running = numbers

    def act(e):
        e.spark = e.temp < 10 or not e.lit
        e.valve = trickle if e.temp < warm else running
        e.fins = 1.0 if e.temp >= warm else 0.0
    return act


def full(numbers):
    """Gauges for heat and flow: more fuel the warmer it is, less when it heats too fast, fins opened bit by bit. About twenty nodes."""
    trickle, slope, fastest, open_at, running = numbers

    def act(e):
        e.spark = e.temp < 10 or not e.lit
        want = min(trickle + slope * e.temp / 100, running)
        e.valve = want * min(max(2 - 2 * e.rate / fastest, 0), 1)
        e.fins = min(max((e.temp - open_at) / 12, 0), 1)
    return act


SPANS = {simple: ((.01, .6), (15, 75), (.2, 1)), full: ((.01, .8), (0, 3), (.3, 5), (10, 75), (.2, 1))}


def tune(names, kind, tries=1500, pick=None):
    """A player's test starts: keep the numbers that got this engine going soonest, with a little room for error."""
    pick, best, score = pick or random.Random(3), None, 1e9
    for i in range(tries):
        if best and i > tries / 3:
            numbers = [min(max(v + pick.gauss(0, .06) * (b - a), a), b) for v, (a, b) in zip(best, SPANS[kind])]
        else:
            numbers = [pick.uniform(a, b) for a, b in SPANS[kind]]
        end, time = every(names, kind(numbers))
        if end == "running" and time < score:
            if all(every(names, kind([v * k for v in numbers]))[0] == "running" for k in (.97, 1.03)):
                best, score = numbers, time
    return best, score


def person(seed, skill):
    """Looks once in a while, judges the heating roughly, moves one thing at a time. Knows this engine's green and yellow from testing it."""
    pick = random.Random(seed)
    look, wrong, dare = {"new": (2.5, .35, .45), "practised": (1.0, .15, .7)}[skill]
    state = dict(next=0.0)

    def act(e):
        e.spark = e.temp < 10 or not e.lit
        if e.time < state["next"]:
            return
        state["next"] = e.time + look * pick.uniform(.7, 1.3)
        judged = e.rate * pick.uniform(1 - wrong, 1 + wrong)
        full_, middle = e.fuel / e.drown * pick.uniform(1 - wrong, 1 + wrong), (e.zones[0] + e.zones[1]) / 2
        if e.temp > middle - 12:
            e.fins = min(e.fins + .25, 1) if e.temp > middle - 4 or judged > .5 else max(e.fins - .1, 0)
        if full_ > .5 * dare or judged > dare * e.crack or e.temp > middle + 6:
            e.valve = max(e.valve * .5, .02)
        elif judged < .5 * dare * e.crack and e.temp < middle:
            e.valve = min(e.valve * 1.3 + .04, 1)
    return act


def scoops(seed, skill, size=.22):
    """The first engine: no valve, only a hopper above the chamber. The one choice is how much to pour, and when."""
    pick = random.Random(seed)
    look, wrong, dare = {"new": (2.5, .35, .45), "practised": (1.0, .15, .7)}[skill]
    state = dict(next=0.0)

    def act(e):
        e.spark = e.temp < 10 or not e.lit
        if e.time < state["next"]:
            return
        state["next"] = e.time + look * pick.uniform(.7, 1.3)
        judged, middle = e.rate * pick.uniform(1 - wrong, 1 + wrong), (e.zones[0] + e.zones[1]) / 2
        waiting = (e.fuel + e.bucket) / e.drown * pick.uniform(1 - wrong, 1 + wrong)
        e.fins = 1.0 if e.temp > middle else (0.0 if e.temp < middle - 8 else e.fins)           # a flap, open or shut
        if waiting < .4 * dare and judged < .7 * dare * e.crack and e.temp < middle:
            e.bucket += size * e.drown * pick.uniform(1 - wrong, 1 + wrong)
    return act


def job(args):
    names, kind = args
    return tune(names, kind)


def people(name, kind, skill, fuel="plain", flights=30):
    runs = [start(name, kind(s, skill), case, fuel) for s in range(flights) for case in CASES]
    good = [t for end, t in runs if end == "running"]
    return f"{sum(good) / max(len(good), 1):.0f} s {len(good) / len(runs):.0%}"


if __name__ == "__main__":
    all_names = tuple(ENGINES)
    jobs = [((n,), k) for n in all_names for k in (simple, full)] + [(all_names, full)]
    with multiprocessing.Pool(4) as pool:
        tuned = dict(zip(jobs, pool.map(job, jobs, 1)))
    shared = tuned[all_names, full][0]
    heads = ("scoops, new", "scoops, practised", "valve, new", "valve, practised", "shared circuit", "simple, own", "full, own")
    print(f"{'':8}" + "".join(f"{h:>19}" for h in heads))
    for name in all_names:
        cells = [people(name, k, s) for k in (scoops, person) for s in ("new", "practised")]
        cells.append(f"{every((name,), full(shared))[1]:.0f} s" if shared else "none")
        cells += [f"{tuned[(name,), k][1]:.0f} s" if tuned[(name,), k][0] else "can't" for k in (simple, full)]
        print(f"{name:8}" + "".join(f"{c:>19}" for c in cells))
    print("\nfull circuit with another engine's numbers (down: engine, across: whose numbers)\n" + " " * 8 + "".join(f"{n:>19}" for n in all_names))
    for name in all_names:
        cells = []
        for other in all_names:
            numbers = tuned[(other,), full][0]
            end, time = every((name,), full(numbers)) if numbers else ("none", 0)
            cells.append(f"{time:.0f} s" if end == "running" else end)
        print(f"{name:8}" + "".join(f"{c:>19}" for c in cells))
    print("\nfuels, a practised person with a valve\n" + " " * 8 + "".join(f"{f:>19}" for f in FUELS))
    for name in all_names:
        print(f"{name:8}" + "".join(f"{people(name, person, 'practised', f):>19}" for f in FUELS))
    for key, (numbers, _) in tuned.items():
        print("+".join(key[0]), key[1].__name__, [round(v, 2) for v in numbers] if numbers else None)
