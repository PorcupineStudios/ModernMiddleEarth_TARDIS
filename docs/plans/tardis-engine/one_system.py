#!/usr/bin/env python3
"""One engine system: every source and machine shares heat, pressure, spin and charge.

There are no engine types here. An engine is a dict saying which parts are fitted and how big they are; the same few
physical rules run for all of them. Numbers are invented (1 power = what a small ship cruises on; spin 1 = right speed).

  one_system.py engines   five plumbings: fuel use, how fast they answer, what a sudden drop does
  one_system.py drop      the big ember, load suddenly gone, saved (or not) in different ways
  one_system.py build     start with a burner on a turbine and add one part at a time
  one_system.py trace NAME  second by second through the drop
  one_system.py doctor [N] [SEED]   N random engines, eight causes, eight cures: does the same cause break the same kind of
                            part, and does the cure that belongs to that breakage save it?
"""
import copy
import random
import sys
from collections import Counter
from multiprocessing import Pool

PARTS = dict(
    burner=0.0,      # most heat it can make; answers in about a second, needs air from the blower on the shaft
    gas=0.0,         # turbine in the burner's exhaust, as the most heat it can swallow
    ember=0.0,       # most heat from the glowing ore; its cover works slowly and it never goes fully dark
    boiler=0.0,      # room for steam: small answers fast and bursts fast
    steam=0.0,       # steam turbine: steam it can swallow at pressure 1
    recover=0.0,     # share of the gas turbine's exhaust led through the boiler
    cooler=0.0,      # radiator that turns used steam back to water
    flywheel=0.0,    # extra weight on the shaft
    wheel=0.0,       # vortex wheel clamped to the same shaft
    plates=0.0,      # makes charge straight from fuel
    ring=0.0,        # charge it can hold
    link=0.0,        # how much power can pass between the ring and the shaft
    dump=0.0,        # relief valve size
    dump_at=1.6,     # pressure it opens at
    dump_to="out",   # out (outside), cooler, hull
    shut=True,       # False: the steam valve sticks where it was when the load goes
    strong=2.2,      # pressure the boiler stands when cool
    pipe=0.0,        # width of the steam pipe (0: half again what the steam turbine needs)
    wire=0.0,        # thickness of the wires (0: plenty)
    filter=0.3,      # how fast grit is caught
    damper=0.5,      # rubber feet under the shaft
    brake=0.0,       # resistor bank: dummy load that comes in when the shaft runs fast
)

# Every part has its own limit for each value that can hurt it: (part, value): (limit, seconds over it before it breaks, damage)
LIMITS = {
    ("boiler", "pressure"): (2.2, 1, "bursts"),
    ("pipe", "pressure"): (2.3, 1, "bursts"),
    ("turbine", "spin"): (1.33, 1, "throws its blades"),
    ("cooler", "heat"): (1.0, 10, "melts"),
    ("bearing", "heat"): (1.0, 10, "seizes"),
    ("bearing", "shaking"): (1.0, 8, "shakes loose"),
    ("seal", "shaking"): (1.15, 8, "shakes loose"),
    ("cooler", "grit"): (1.0, 10, "clogs"),
    ("filter", "grit"): (1.1, 10, "clogs"),
    ("wire", "charge"): (1.0, 6, "burns through"),
    ("ring", "charge"): (1.0, 0.5, "lets go"),
    ("pipe", "flow"): (1.0, 15, "wears through"),
    ("boiler", "shock"): (1.0, 2, "cracks"),
}
DT = 0.04
ROOM = 6.0   # heat one block-size of boiler takes for each step of pressure


def clamp(x, a, b):
    return max(a, min(b, x))


class Engine:
    def __init__(self, **parts):
        self.p = {**PARTS, **parts}
        p = self.p
        self.spin, self.burn, self.glow = 1.0, 0.0, p["ember"] * 0.07
        self.press = 1.0 if p["boiler"] else 0.0
        self.cold, self.hull, self.held = 0.2, 0.0, p["ring"] * 0.5
        self.flow, self.integral, self.plate = 0.0, 0.5, 0.0
        self.valve, self.fuel, self.made, self.wear = 0.5, 0.0, 0.0, 0.0
        self.stuck = False
        self.grit, self.shake, self.shock, self.bearing = 0.05, 0.1, 0.0, 0.3
        self.pipe = p["pipe"] or 1.5 * max(p["steam"], 0.1)
        self.wire = p["wire"] or 1e9
        self.over, self.stress = {}, {}
        # what goes wrong from outside, and what the crew can do about it
        self.dirt, self.bent, self.short, self.cold_water, self.fins, self.worn_pipe = 0.0, 0.0, 0.0, 0.0, 1.0, 1.0
        self.broken, self.loud = None, dict(heat=0.0, sound=0.0, light=0.0, trace=0.0)
        self.cover, self.last = 0.07, self.press

    def step(self, want):
        p = self.p
        if self.broken:
            self.made = 0.0
            return
        inertia = 1.0 + 0.5 * p["gas"] * 0.3 + 0.8 * p["steam"] + p["flywheel"]
        error = 1.0 - self.spin
        self.integral = clamp(self.integral + error * DT * 0.8, 0, 1)
        ask = clamp(self.integral + 4 * error, 0, 1)

        # burner: fuel in, but it only burns with the air the shaft's own blower brings
        air = clamp(self.spin, 0, 1.3) ** 2
        asked = clamp((ask - 0.55) / 0.45, 0, 1) if p["ember"] else ask   # beside an ember, the burner only covers what the steam can't
        self.burn += (asked * p["burner"] - self.burn) * DT / 0.8
        heat = min(self.burn, p["burner"] * air) if p["burner"] else 0.0
        self.fuel += self.burn * DT
        # leading exhaust through a boiler pushes back on the gas turbine
        into_gas = min(heat, p["gas"])
        gas_work = into_gas * 0.34 * (1 - 0.15 * min(self.grit, 2)) * (1 - 0.12 * p["recover"])
        exhaust = heat - gas_work
        caught = exhaust * p["recover"] if p["boiler"] else 0.0
        straight = heat if p["boiler"] and not p["gas"] else 0.0   # burner under the boiler, no gas turbine
        if straight:
            caught, exhaust = straight * 0.85, straight * 0.15
        blower = 0.10 * p["burner"] * self.spin ** 3 if p["gas"] else 0.0

        # ember: the cover crawls toward what the boiler needs; the ore follows later still; never under 7%
        if p["ember"]:
            climbing = (self.press - self.last) / DT
            self.last = self.press
            goal = clamp(self.cover + 0.6 * (1.2 - self.press) - 12 * climbing, 0.07, 1.0)
            self.cover += clamp(goal - self.cover, -0.02 * DT, 0.02 * DT)
            self.glow += (p["ember"] * max(0.07, self.cover) - self.glow) * DT / 12
            self.fuel += 0.25 * self.glow * DT
        heat_in = self.glow + caught

        # boiler: steam's pressure and heat are one number. hotter steam works better, but weakens the boiler
        steam_work = used = dumped = 0.0
        if p["boiler"]:
            aim = self.valve if self.stuck else ask
            self.valve += clamp(aim - self.valve, -1.5 * DT, 1.5 * DT)
            used = p["steam"] * self.valve * self.press
            leak = 0.03 + 0.1 * p["steam"] * max(0, self.shake - 0.7)      # shaken seals let steam by
            hot = 1.0 + 0.55 * self.press ** 0.5
            good = clamp(1 - (0.75 + self.cold) / hot, 0, 0.5) * 0.85 * (1 - 0.15 * min(self.grit, 2))
            steam_work = used * good
            if p["dump"] and self.press > p["dump_at"]:
                dumped = p["dump"] * self.press * clamp((self.press - p["dump_at"]) / 0.15, 0, 1)
            self.press = max(0.0, self.press + (heat_in - used - dumped - leak * self.press - self.cold_water * 0.2 * p["steam"]) * DT / (ROOM * p["boiler"]))
        to_cooler = used - steam_work + (dumped if p["dump_to"] == "cooler" else 0)
        shed = p["cooler"] * self.cold * self.fins / (1 + 0.6 * self.grit)   # grit coats the fins
        self.cold = clamp(self.cold + (to_cooler - shed) * DT / (1 + 2 * p["cooler"]), 0, 1.2)
        if p["dump_to"] == "hull":
            self.hull += dumped * DT / 6
        self.hull -= self.hull * DT / 15

        # charge: plates fill it, the ring lends to or borrows from the shaft
        self.plate += (ask * p["plates"] - self.plate) * DT / 2.0
        self.fuel += self.plate / 0.5 * DT
        swap = 0.0
        if p["ring"]:
            swap = clamp((self.spin - 1.0) * 12 * p["link"] + 0.15 * (0.5 * p["ring"] - self.held), -p["link"], p["link"])
            if swap < 0 and self.held <= 0:
                swap = 0.0
            self.held += (swap * (0.95 if swap > 0 else 1.05)) * DT

        wind = p["wheel"] * clamp(1.6 - 0.6 * self.spin, 0, 1.2)
        given = (want + self.short) * clamp((self.spin - 0.45) / 0.5, 0, 1)
        dummy = p["brake"] * clamp((self.spin - 1.06) / 0.05, 0, 1)
        push = gas_work + steam_work + wind + self.plate - blower - given - swap - dummy - (0.04 + 0.05 * self.bearing) * self.spin ** 2
        self.spin = max(0.05, self.spin + push * DT / (inertia * max(self.spin, 0.3)))
        self.others(inertia, used, dumped, given, swap, heat, air)
        self.made = given
        self.wear += (max(0, self.press - 1.4) + max(0, self.spin - 1.1) * 5 + max(0, self.cold - 0.5)) * DT / 60
        l = self.loud
        now = dict(heat=shed + dummy + 0.5 * self.hull * 3 + 0.3 * (exhaust - caught if not straight else exhaust),
                   sound=0.8 * (exhaust - caught if p["gas"] else 0) + 0.15 * used + (3.0 * dumped if p["dump_to"] == "out" else 0.5 * dumped),
                   light=0.4 * self.hull * 3 + 0.05 * self.glow, trace=0.1 * self.held + 1.0 * abs(swap) + 0.6 * self.plate)
        for k in l:
            l[k] = max(l[k] * (1 - DT / 2), now[k])


def _others(self, inertia, used, dumped, given, swap, heat, air):
    """flow, grit, shaking, shock and the bearing: what the first four do to each other through the parts"""
    p = self.p
    flow = used / (self.pipe * self.worn_pipe)
    # soot from a burner short of air, dust from the ore, metal torn off by fast steam; venting blows some of it out
    made = 0.004 + 0.02 * max(0, 1 - air) * (heat > 0) + 0.01 * max(0, flow - 0.8) + self.dirt
    self.grit += (made - (0.02 + 0.1 * p["filter"]) * self.grit - 0.002 * dumped * self.grit) * DT
    # every shaft has a speed it hums at: heavy ones low, light ones just above running speed
    hum = 1.75 / inertia ** 0.12
    near = 1 / (1 + 40 * (self.spin - hum) ** 2)
    shake = (0.12 + self.bent) * self.spin ** 2 * (1 + 1.5 * near) + 0.25 * self.grit * self.spin + 0.25 * max(0, self.bearing - 0.6)
    self.shake += (shake / (0.7 + 0.6 * p["damper"]) - self.shake) * DT / 2
    # the bearing warms with shaking, grit and stray charge, and warm grease carries less
    stray = 0.15 * (given + abs(swap)) / self.wire + 0.01 * abs(swap)
    warm = 0.18 * self.spin ** 2 + 0.3 * self.shake + 0.15 * self.grit + 0.1 * stray + 0.2 * max(0, self.cold - 0.3)
    self.bearing += (warm - self.bearing) * DT / 15
    self.shock = self.cold_water * (0.4 + 0.5 * self.press)
    tired = 0.25 * max(0, self.press - 1)          # hot metal is weaker, and steam's heat rises with its pressure
    have = dict(boiler=p["boiler"], pipe=p["boiler"], turbine=1, cooler=p["boiler"], bearing=1, seal=p["boiler"], filter=1, wire=1, ring=p["ring"])
    values = {
        ("boiler", "pressure"): (self.press + tired) / (LIMITS["boiler", "pressure"][0] + p["strong"] - PARTS["strong"]),
        ("pipe", "pressure"): (self.press + tired) / LIMITS["pipe", "pressure"][0],
        ("turbine", "spin"): self.spin / LIMITS["turbine", "spin"][0],
        ("cooler", "heat"): self.cold / LIMITS["cooler", "heat"][0],
        ("bearing", "heat"): self.bearing / LIMITS["bearing", "heat"][0],
        ("bearing", "shaking"): self.shake / LIMITS["bearing", "shaking"][0],
        ("seal", "shaking"): self.shake / LIMITS["seal", "shaking"][0],
        ("cooler", "grit"): self.grit / LIMITS["cooler", "grit"][0],
        ("filter", "grit"): self.grit / LIMITS["filter", "grit"][0],
        ("wire", "charge"): (given + 0.5 * abs(swap)) / self.wire,
        ("ring", "charge"): self.held / max(p["ring"], 1e-9),
        ("pipe", "flow"): flow,
        ("boiler", "shock"): self.shock,
    }
    self.stress = {k: v for k, v in values.items() if have[k[0]]}
    for k, v in self.stress.items():
        self.over[k] = max(0.0, self.over.get(k, 0.0) + (DT if v > 1 else -DT / 4))
        if self.over[k] > LIMITS[k][1]:
            self.broken, self.cause = f"{k[0]} {LIMITS[k][2]}", k
            return


Engine.others = _others

ENGINES = {
    "burner + gas turbine": dict(burner=16, gas=16),
    "+ exhaust boiler": dict(burner=10, gas=10, recover=0.8, boiler=6, steam=5, cooler=9, dump=6),
    "big ember": dict(ember=30, boiler=12, steam=22, cooler=60, dump=2.5),
    "small ember + ring": dict(ember=11, boiler=6, steam=9, cooler=22, ring=70, link=5, dump=9),
    "wheel + plates": dict(wheel=1.5, plates=2.5, flywheel=5, brake=3),
    "ember + burner": dict(ember=11, boiler=6, steam=9, cooler=22, burner=8, gas=8, dump=9),
}


def run(parts, plan):
    """plan: list of (seconds, power wanted). Returns the engine and one record per tick."""
    e, out, t = Engine(**parts), [], 0.0
    for i, (secs, want) in enumerate(plan):
        e.stuck = not e.p["shut"] and i == len(plan) - 1 and len(plan) > 16
        for _ in range(int(secs / DT)):
            e.step(want)
            t += DT
            out.append((t, want, e.made, e.spin, e.press, e.glow, e.cold, e.hull, e.held, dict(e.loud), e.fuel))
    return e, out


def climb(power, hold=100):
    """from cold and nearly idle up to a power, slowly: fifteen steps of 15 seconds"""
    return [(15, power * i / 15) for i in range(1, 16)] + [(hold, power)]


UP = 325   # seconds climb() takes


def holds(parts, power, secs=UP):
    e, out = run(parts, climb(power))
    tail = [o for o in out if o[0] > secs - 40]
    return not e.broken and min(o[2] for o in tail) > 0.97 * power


def most(parts):
    lo, hi = 0.0, 12.0
    for _ in range(9):
        mid = (lo + hi) / 2
        lo, hi = (mid, hi) if holds(parts, mid) else (lo, mid)
    return lo


def fuel_use(parts, power):
    if power <= 0:
        return float("nan")
    e, out = run(parts, climb(power) + [(100, power)])
    n = -int(100 / DT)
    if e.broken:
        return float("nan")
    return (out[-1][10] - out[n][10]) / 100 / power


def answers(parts, top):
    """share of the asked power really delivered in the 10 s after jumping from a third to nine tenths of its best"""
    if top <= 0:
        return float("nan")
    e, out = run(parts, climb(top * 0.3) + [(10, top * 0.9)])
    got = [o[2] / o[1] for o in out[-int(10 / DT):]]
    return sum(got) / len(got)


def burst(parts, top):
    """most power it can give for 10 seconds from a cruise at half"""
    best = 0
    for i in range(1, 40):
        want = top * 0.5 + i * 0.3
        e, out = run(parts, climb(top * 0.5) + [(10, want)])
        if e.broken or min(o[2] for o in out[-int(10 / DT):]) < 0.9 * want:
            break
        best = want
    return best


def drop(parts, before, after=0.2, secs=120):
    e, out = run(parts, climb(before) + [(secs, after)])
    late = out[-int(secs / DT):] if not e.broken or out[-int(secs / DT)][2] else out
    if before < 0.1 or out[-int(secs / DT) - 2][2] == 0:
        return dict(broken="never got there: " + str(e.broken), at=0, spin=0, press=0, cold=0, hull=0, left=0, loud={}, before={})
    return dict(broken=e.broken, at=next((i * DT for i, o in enumerate(late) if o[2] == 0), 0),
                spin=max(o[3] for o in late), press=max(o[4] for o in late), cold=max(o[6] for o in late),
                hull=max(o[7] for o in late), left=late[-1][5],
                loud={k: max(o[9][k] for o in late) for k in ("heat", "sound", "light", "trace")},
                before={k: out[-int(secs / DT) - 5][9][k] for k in ("heat", "sound", "light", "trace")})


# --- the doctor: same cause, same kind of breakage, same cure? ---------------------------------------------------------
def random_engine(rng):
    """parts of random size and mix; only kept if it runs for five minutes with every value inside its limit"""
    steam = rng.uniform(6, 22)
    kind = rng.choice(["ember", "burner boiler", "combined", "ember + burner"])
    parts = dict(boiler=rng.uniform(4, 14), steam=steam, cooler=steam * rng.uniform(1.6, 3.2), pipe=steam * rng.uniform(1.0, 1.6),
                 flywheel=rng.choice([0, 0, 3, 10]), filter=rng.uniform(0.2, 0.5), damper=rng.uniform(0.3, 0.8), dump=0.12 * steam)
    if "ember" in kind:
        parts["ember"] = steam * rng.uniform(1.1, 1.4)
    if kind == "burner boiler":
        parts["burner"] = steam * rng.uniform(1.1, 1.5)
    if kind == "combined":
        parts.update(burner=steam * 1.6, gas=steam * 1.6, recover=rng.uniform(0.6, 0.95))
    if kind == "ember + burner":
        parts.update(burner=steam * 0.5, gas=steam * 0.5)
    if rng.random() < 0.4:
        parts.update(ring=rng.uniform(30, 90), link=rng.uniform(1, 4))
    if rng.random() < 0.3:
        parts["wheel"] = rng.uniform(0.3, 1)
    power = steam * rng.uniform(0.16, 0.24)
    parts["wire"] = power * rng.uniform(1.25, 1.8)
    return kind, parts, power


CAUSES = {
    "load suddenly gone": lambda e: dict(want=0.05),
    "load gone, valve stuck": lambda e: dict(want=0.05, stuck=True),
    "fins torn off": lambda e: dict(fins=0.12),
    "dirty fuel": lambda e: dict(dirt=0.09),
    "bent shaft": lambda e: dict(bent=0.75),
    "short circuit": lambda e: dict(short=1.0),
    "cold water in a hot boiler": lambda e: dict(cold_water=1.4),
    "pipe squashed": lambda e: dict(worn_pipe=0.45),
}


def cure(e, name):
    """what one player can do in one go once a gauge is in the red"""
    p = e.p
    if name == "open a big vent":
        p.update(dump=1.5 * p["steam"], dump_at=1.4)
    elif name == "brake with a dummy load":
        p["brake"] = 1.0 * p["steam"]
    elif name == "spare cooler on":
        e.fins += 0.9
    elif name == "flush the grit":
        p["filter"] += 1.5
        e.grit *= 0.4
    elif name == "stiffen the mounts":
        p["damper"] += 3.0
    elif name == "cut the bad wire":
        e.short = 0.0
    elif name == "ground the ring":
        p["link"], e.held = 0.0, min(e.held, 0.5 * p["ring"])
    elif name == "warm the feed water":
        e.cold_water *= 0.3
    elif name == "open a second pipe":
        e.pipe *= 2.2


CURES = ["ground the ring", "open a big vent", "brake with a dummy load", "spare cooler on", "flush the grit", "stiffen the mounts", "cut the bad wire",
         "warm the feed water", "open a second pipe"]


# the manual: which value is in the red says what to do, whatever caused it
MANUAL = dict(pressure="open a big vent", spin="brake with a dummy load", heat="spare cooler on", grit="flush the grit",
              shaking="stiffen the mounts", charge="cut the bad wire", shock="warm the feed water", flow="open a second pipe")
MANUAL_RING = "ground the ring"
WARN = 0.9       # a gauge shows red from here on


def remedy(k):
    return MANUAL_RING if k == ("ring", "charge") else MANUAL[k[1]]


def suffer(ready, power, cause, fix=None, secs=240, late=0):
    """late: seconds the crew needs. fix: one cure, given at the first red gauge; or "manual", answering every red gauge with its own cure"""
    e = copy.deepcopy(ready)
    change = dict(CAUSES[cause](e))
    want = power * change.pop("want", 1.0)
    for k, v in change.items():
        setattr(e, k, v * power if k == "short" else v)
    first, given, seen = None, set(), {}
    for i in range(int(secs / DT)):
        e.step(want)
        if e.broken:
            return e.cause, first, len(given)
        red = [(v, k) for k, v in e.stress.items() if v > WARN]
        if red and first is None:
            first = max(red)[1]
            if fix and fix != "manual":
                cure(e, fix)
        if fix == "manual":
            for _, k in red:
                if remedy(k) not in given and i * DT - seen.setdefault(remedy(k), i * DT) >= late:
                    given.add(remedy(k))
                    cure(e, remedy(k))
    return None, first, len(given)


def patient(seed):
    rng = random.Random(seed)
    while True:
        kind, parts, power = random_engine(rng)
        e, out = run(parts, climb(power))
        if not e.broken and out[-1][2] > 0.95 * power and max(e.stress.values()) < 0.85:
            break
    rows = {}
    for cause in CAUSES:
        rows[cause] = (suffer(e, power, cause), {c: suffer(e, power, cause, c)[0] is None for c in CURES}, suffer(e, power, cause, "manual"),
                       {d: suffer(e, power, cause, "manual", late=d)[0] is None for d in (2, 5, 10, 20)})
    return kind, rows


def doctor(n, seed):
    with Pool() as pool:
        patients = pool.map(patient, range(seed * 10000, seed * 10000 + n), chunksize=1)
    print(dict(Counter(k for k, _ in patients)))
    name = lambda k: " ".join((k[0], LIMITS[k][2], f"({k[1]})"))
    print("\nBY CAUSE")
    by_red = {}
    for cause in CAUSES:
        hurt = [rows[cause] for _, rows in patients if rows[cause][0][0]]
        ends = Counter(name(h[0][0]) for h in hurt)
        print(f"{cause}: breaks {len(hurt)} of {n}; " + ", ".join(f"{k} {v / len(hurt):.0%}" for k, v in ends.most_common()))
        print(f"      following the manual saves {sum(h[2][0] is None for h in hurt)} of {len(hurt)}; it takes "
              + ", ".join(f"{k} cures: {v}" for k, v in sorted(Counter(h[2][2] for h in hurt).items())))
        print("      crew late by " + ", ".join(f"{d} s: {sum(h[3][d] for h in hurt) / max(1, len(hurt)):.0%}" for d in (2, 5, 10, 20)))
        for h in hurt:
            by_red.setdefault(h[0][1], []).append(h)
    print("\nBY FIRST RED GAUGE")
    for k, hurt in sorted(by_red.items(), key=lambda x: -len(x[1])):
        ends = Counter(h[0][0] for h in hurt)
        print(f"{k[0]} {k[1]}: {len(hurt)} engines; that same part and value breaks {ends[k] / len(hurt):.0%}; single cures: "
              + ", ".join(f"{c} {v:.0%}" for c in CURES if (v := sum(h[1][c] for h in hurt) / len(hurt)) > 0.004))
        rest = {name(j): v for j, v in ends.items() if j != k}
        if rest:
            print("      otherwise:", rest)
        lost = Counter(name(h[2][0]) for h in hurt if h[2][0])
        if lost:
            print("      lost even with the manual:", dict(lost))


def say_drop(d):
    end = f"{d['broken']} after {d['at']:.0f} s" if d["broken"] else "survives"
    return (f"{end:30s} spin {d['spin']:.2f} pressure {d['press']:.2f} cooler {d['cold']:.2f} hull {d['hull']:.1f}  "
            + " ".join(f"{k} {d['before'][k]:.1f}>{v:.1f}" for k, v in d["loud"].items()))


def main():
    mode = sys.argv[1] if len(sys.argv) > 1 else "engines"
    if mode == "engines":
        for name, parts in ENGINES.items():
            top = most(parts)
            print(f"{name:22s} most {top:.1f} fuel/power {fuel_use(parts, top * .8):.2f} (third: {fuel_use(parts, top * .33):.2f}) "
                  f"follows {answers(parts, top):.0%} burst {burst(parts, top):.1f}")
            print("    drop:", say_drop(drop(parts, top * 0.9)))
    elif mode == "drop":
        big = ENGINES["big ember"]
        top = most(big) * 0.9
        ways = {
            "steam valve sticks open": dict(shut=False), "shut the steam off": {},
            "heavier flywheel": dict(flywheel=20), "bigger boiler": dict(boiler=25), "stronger boiler": dict(strong=2.8),
            "vent outside": dict(dump=20), "vent into the cooler": dict(dump=20, dump_to="cooler"),
            "smaller cooler, vent into it": dict(dump=20, dump_to="cooler", cooler=35),
            "vent into the hull": dict(dump=20, dump_to="hull"), "small ring": dict(ring=40, link=6),
            "huge ring": dict(ring=400, link=6), "small ring + small vent": dict(ring=40, link=2, dump=20, dump_at=1.9),
        }
        for name, change in ways.items():
            print(f"{name:30s}", say_drop(drop({**big, **change}, top)))
    elif mode == "build":
        parts = dict(burner=10, gas=10)
        for name, change in [("start", {}), ("bigger burner only", dict(burner=16)), ("boiler on exhaust", dict(recover=.8, boiler=6, steam=5, cooler=9)),
                             ("same, tiny cooler", dict(recover=.8, boiler=6, steam=5, cooler=2)), ("same, tiny boiler", dict(recover=.8, boiler=1.5, steam=5, cooler=9)),
                             ("flywheel", dict(flywheel=15)), ("ring", dict(ring=40, link=4)), ("wheel", dict(wheel=1))]:
            q = {**parts, **change}
            top = most(q)
            print(f"{name:22s} most {top:.1f} fuel/power {fuel_use(q, top * .8):.2f} follows {answers(q, top):.0%} burst {burst(q, top):.1f} |", say_drop(drop(q, top * .9)))
    elif mode == "doctor":
        doctor(int(sys.argv[2]) if len(sys.argv) > 2 else 40, int(sys.argv[3]) if len(sys.argv) > 3 else 0)
    elif mode == "trace":
        parts = ENGINES[sys.argv[2]]
        top = most(parts)
        e, out = run(parts, climb(top * .9) + [(120, .2)])
        for o in out[::200]:
            print(f"{o[0] - UP:6.1f} want {o[1]:.1f} made {o[2]:.1f} spin {o[3]:.2f} press {o[4]:.2f} glow {o[5]:.1f} cold {o[6]:.2f} held {o[8]:.0f}")
        print(e.broken)


if __name__ == "__main__":
    main()
