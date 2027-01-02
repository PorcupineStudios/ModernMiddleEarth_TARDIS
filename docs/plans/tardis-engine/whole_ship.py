#!/usr/bin/env python3
"""The shared engine (one_system.py) feeding a pusher and a turner (moves_deep.py) through whole flights.

The engine only makes power. The pusher and turner only take it: each moment they say what they want, the engine gives what it can, and
what is missing makes them weaker. Nothing else passes, except shaking through the frame and the ship's speed at a vortex wheel's blades.

  whole_ship.py table          every engine (three sizes) with every pusher and turner on five routes; about five minutes on four cores
  whole_ship.py machines       breed several pushers and turners of each kind, each good at something else, into whole_ship_machines.json
  whole_ship.py swap           one ship that bursts when it stops, and what saves it; each row changes one thing
  whole_ship.py search [seed]  mix those with engines of three sizes and look for the best ship for every route and wish
  whole_ship.py search 0 cold "one calm"   the same, starting cold, with a calm on the way (either can be left out)
"""
import functools
import itertools
import json
import pathlib
import sys
from multiprocessing import Pool

import numpy as np

import moves_deep as moves
import one_system as one

UNIT = 3.0          # one engine power is this many of the movers' power
ENGINES = {**one.ENGINES}
ENGINES["big ember"] = {**ENGINES["big ember"], "dump": 30}      # with a vent that can take a sudden drop
ENGINES["plates alone"] = dict(plates=3, flywheel=5, brake=3)
ROOM = 130          # blocks for engine, pusher and turner together
SIZED = ("burner", "gas", "ember", "boiler", "steam", "cooler", "wheel", "plates", "ring", "link", "dump", "brake", "flywheel")
SWIVELS = {"screw": 0, "vent": 1, "coil": 2}

# legs: distance, then how far the course bends (radians). A stop: the pilot shuts the pusher off for that many moments first
STORE = pathlib.Path(__file__).with_name("whole_ship_machines.json")
WANTED = {**{p: ("fast", "heavy", "thrifty", "quiet", "lasting") for p in moves.PUSHERS}, **{t: ("sharp", "thrifty", "steady", "quiet") for t in moves.TURNERS}}


@functools.lru_cache(None)
def machines():
    return json.loads(STORE.read_text())


ROUTES = {
    "straight": [(1500, 0, 0)] * 3,
    "winding": [(260, a, 0) for a in (1.0, -1.2, 1.3, -0.9, -1.0, 1.2, 1.0, -1.3, 0.9, -1.0)],
    "zigzag": [(95, a, 0) for a in (0.9, -1.0) * 10],
    "stop and go": [(350, 0, 0)] + [(350, 0, 18)] * 6,
    "hide and run": [(900, 0, 0), (900, 0, 90)],
}


# How hard the vortex blows. Currents are fixed and can be charted: this is one trip across them. (share of the way, how hard)
CALM = {"even": [(1, 1.0)], "one calm": [(.4, 1.0), (.3, .35), (.3, 1.0)], "three calms": [(.15, 1.0), (.1, .35)] * 3 + [(.25, 1.0)], "wide calm": [(.2, 1.0), (.6, .35), (.2, 1.0)]}
VORTEX = next((c for c in CALM if c in sys.argv), "even")


def blows(way, vortex):
    """it changes over 5% of the trip, not at a line"""
    ends = np.cumsum([s for s, _ in CALM[vortex]])
    now = lambda x: CALM[vortex][min(int(np.searchsorted(ends, x)), len(ends) - 1)][1]
    return float(np.mean([now(np.clip(way + d, 0, 1)) for d in (-.025, -.0125, 0, .0125, .025)]))


def genes(name, **change):
    """a machine by name: "screw" is the one from the stories, "screw/quiet" one bred for a job"""
    if "/" in name:
        return {k: np.array([float(v)]) for k, v in machines()[name].items()}
    kind = moves.machine(name)
    good = {k: v[0] for k, v in kind.genes.items()} | moves.STORIES[name][0] | change
    return {k: np.array([float(v)]) for k, v in good.items()}


def flight(engine, pusher, turner, route, size=1.0, ramp=0.06, most=600, change=None, log=None, fall=1.0, vortex=None, longer=1.0):
    """longer: a detour. vortex: a row of CALM"""
    vortex, whole, been = vortex or VORTEX, sum(x[0] for x in ROUTES[route]) * longer, 0.0
    parts = {k: v * size if k in SIZED else v for k, v in ENGINES[engine].items()} | (change or {})
    e = one.Engine(**parts)
    push_g, turn_g = genes(pusher), genes(turner)
    pusher, turner = pusher.split("/")[0], turner.split("/")[0]
    if turner == "swivel" and pusher not in SWIVELS:
        return dict(done=False, why="nothing to swivel", time=0)
    if turner == "swivel":
        turn_g["kind"][:] = SWIVELS[pusher]
    _, blocks, start, push = moves.PUSHERS[pusher]
    ps = start(push_g, 1)
    _, tblocks, tstart, steer = moves.TURNERS[turner]
    ts = tstart(turn_g, 1)
    engine_blocks = sum(e.p[k] * w for k, w in dict(burner=.5, gas=.4, ember=.7, boiler=1.2, steam=.7, cooler=.25, wheel=4, plates=5, ring=.12, link=1, flywheel=.6, dump=.1, brake=.4).items())
    weight = 16 + .15 * (blocks(push_g)[0] + tblocks(turn_g)[0] + engine_blocks)
    v, turn, course, throttle, share, last = np.array([1.0]), np.array([0.0]), 0.0, 0.05, 1.0, 1.0
    taken = np.array([0.0])
    for _ in range(int(40 / one.DT)):
        e.step(0.15)
    e.loud = dict.fromkeys(e.loud, 0.0)
    fuel0, own_fuel, wear, stray, t = e.fuel, 0.0, 0.0, 0.0, 0
    peak = dict.fromkeys(e.loud, 0.0)
    total = dict.fromkeys(e.loud, 0.0)
    for far, bend, stop in ROUTES[route]:
        course, gone, wait, far = course + bend, 0.0, stop, far * longer
        while gone < far:
            if t >= most:
                return dict(done=False, why="too slow", time=most)
            wait -= 1
            off = -course                                                              # course: how much of the bend is still to turn
            # the pilot eases off in a bend, and backs off when the engine sags
            aim = 0.0 if wait > 0 else float(np.clip(1 - .5 * abs(off), .4, 1))
            if aim > throttle:
                throttle = min(aim, throttle + ramp) if e.spin > .93 else throttle - .04
            else:
                throttle = max(aim, throttle - fall) if wait > 0 else max(aim, throttle - .25)
            throttle = max(throttle, 0.0 if wait > 0 else .05)
            want = np.array([float(np.clip(-off * 2.0, -1, 1)) if abs(off) > .04 else 0.0])
            force, tp, tn, tw, drag = steer(turn_g, ts, want * share, turn, v, t)
            p, pp, pn, pw = push(push_g, ps, np.array([max(throttle, .001) * share]), v, blows(been / whole, vortex), t)
            if turner == "swivel":
                turn_g["push"] = np.clip(p, .5, 14)
            own = 1.6 * ps["into"][0] if pusher == "vent" else 0.0                         # fuel a vent throws out is not power
            asks = (max(pp[0], 0) - own) / max(share, .3) + max(tp[0], 0)
            e.outside = min(.05 * (pn[0] + tn[0]), .5)
            e.gust = blows(been / whole, vortex) * float(np.clip(.7 + .015 * v[0], .7, 1.4)) if parts.get("wheel") else 1.0
            made = 0.0
            for _ in range(int(1 / one.DT)):
                e.step(asks / UNIT)
                made += e.made * one.DT
            if e.broken:
                return dict(done=False, why=e.broken, time=t)
            share = float(np.clip(made * UNIT / max(asks, .01), 0, 1))
            held = 20 * UNIT * parts.get("wheel", 0) * e.gust ** 2 * .6 / max(v[0], 6)         # what the wheel takes from the vortex, it takes from the ship
            v = np.clip(v + (p - drag - held - (.007 + .00002 * blocks(push_g)) * v ** 2 - .02 * v) / weight, .5, 80)
            turn = np.clip(turn + (force - (1.5 + .12 * v) * turn * 3) / (weight * .8), -3, 3)
            course -= turn[0] * .12
            gone += v[0] * max(np.cos(course), 0)
            been += v[0] * max(np.cos(course), 0)
            stray += abs(v[0] * np.sin(course))
            own_fuel, wear, t = own_fuel + own / UNIT, wear + (pw[0] + tw[0]), t + 1
            now = dict(e.loud)
            now["sound"] += 1.5 * (pn[0] + tn[0])
            for k in now:
                peak[k], total[k] = max(peak[k], now[k]), total[k] + now[k]
            if log is not None:
                log.append((t, throttle, asks / UNIT, made, e.spin, e.press, v[0], course, share))
    return dict(done=True, why="", time=t, fuel=e.fuel - fuel0 + own_fuel, wear=wear / t + e.wear, stray=stray, blocks=engine_blocks + blocks(push_g)[0] + tblocks(turn_g)[0],
                scar=e.scar, peak=peak, loud=sum(total.values()) / t, sound=total["sound"] / t)


# seconds and fuel to get everything running from cold, with a circuit that has the engine's own numbers (cold_start.py table)
COLD = {"burner + gas turbine": (16, 244), "+ exhaust boiler": (121, 766), "big ember": (228, 61), "small ember + ring": (300, 200), "wheel + plates": (33, 414), "plates alone": (28, 435), "ember + burner": (184, 1080)}
FROM_COLD = "cold" in sys.argv


def one_flight(a):
    o = flight(*a)
    if FROM_COLD and o["done"]:
        secs, fuel = COLD[a[0]]
        o.update(time=o["time"] + secs, fuel=o["fuel"] + fuel)
    return a, o


def all_ships():
    return [(e, p, t, r, s) for e, p, t, r, s in itertools.product(ENGINES, moves.PUSHERS, moves.TURNERS, ROUTES, (.7, 1.0, 1.5)) if t != "swivel" or p in SWIVELS]


def table():
    with Pool(4) as pool:
        got = pool.map(one_flight, all_ships(), chunksize=8)
    got = [(a, o) for a, o in got if not o["done"] or o["blocks"] <= ROOM]
    good = [(a, o) for a, o in got if o["done"]]
    print(f"{len(got)} flights, {len(good)} arrive")
    from collections import Counter
    print(Counter(o["why"] for _, o in got if not o["done"]))
    for r in ROUTES:
        here = [(a, o) for a, o in good if a[3] == r]
        print(f"\n{r}: {len(here)} of {sum(a[3] == r for a, _ in got)} arrive")
        for goal in ("time", "fuel", "sound", "wear"):
            here.sort(key=lambda x: x[1][goal])
            print(f"  best {goal:6s}" + "\n             ".join(f"{a[0]} x{a[4]}, {a[1]}, {a[2]}: {o['time']} s, fuel {o['fuel']:.0f}, sound {o['sound']:.1f}, wear {o['wear']:.2f}, blocks {o['blocks']:.0f}" for a, o in here[:3]))
        for i, what in ((0, "engine"), (1, "pusher"), (2, "turner")):
            print(f"  fastest / least fuel by {what}: " + "; ".join(f"{n} {min((o['time'] for a, o in here if a[i] == n), default=0)}/{min((o['fuel'] for a, o in here if a[i] == n), default=0):.0f}" for n in dict.fromkeys(a[i] for a, _ in got)))
    print("\nloudest moment of a typical flight, and waiting for ten minutes")
    for n in ENGINES:
        p = {k: float(np.median([o["peak"][k] for a, o in good if a[0] == n])) for k in ("sound", "heat", "light", "trace")}
        print(f"  {n:22s}" + "  ".join(f"{k} {v:4.1f}" for k, v in p.items()) + "   waiting: fuel {:.0f}, sound {:.1f}, trace {:.1f}".format(*wait(n)))


def wait(name, seconds=600):
    """a parked ship still wants a trickle of power, and an ember never goes out"""
    e = one.Engine(**ENGINES[name])
    for _ in range(int(40 / one.DT)):
        e.step(.15)
    fuel, sound, trace, n = e.fuel, 0.0, 0.0, int(seconds / one.DT)
    for _ in range(n):
        e.step(.03)
        sound, trace = sound + e.loud["sound"] / n, trace + e.loud["trace"] / n
    return e.fuel - fuel, sound, trace


def breed_all():
    moves.Pusher.people, moves.Pusher.rounds = 300, 18
    jobs = [(moves.machine, n, j, 0) for n, js in WANTED.items() for j in js]
    with Pool(4) as pool:
        best = pool.map(moves.deep.breed, jobs, chunksize=1)
    STORE.write_text(json.dumps({f"{n}/{j}": {k: round(float(v), 3) for k, v in zip(moves.machine(n).names, x)} for (_, n, j, _), (x, _) in zip(jobs, best)}, indent=1))


GOALS = {"fast": lambda o: o["time"], "thrifty": lambda o: o["fuel"] * o["time"] ** .5, "quiet": lambda o: (o["sound"] + .1) * o["time"] ** .5, "lasting": lambda o: (o["wear"] + .05) * o["time"] ** .5}


def allround(known, route, room):
    """the ships closest to every record at once: their worst share of the four records"""
    ok = {x: o for x, o in known.items() if x[3] == route and o["done"] and o["blocks"] <= room}
    record = {g: min(f(o) for o in ok.values()) for g, f in GOALS.items()}
    worst = {x: {g: record[g] / f(o) for g, f in GOALS.items()} for x, o in ok.items()}
    return sorted(worst.items(), key=lambda z: -min(z[1].values()))


def swap():
    small = {k: v * (.7 if k in SIZED else 1) for k, v in one.ENGINES["big ember"].items()}
    rows = [("fly straight instead", {}, "coil/heavy", "straight"), ("stop and go", {}, "coil/heavy", "stop and go"),
            ("stronger boiler", dict(boiler=small["boiler"] * 1.5), "coil/heavy", "stop and go"), ("more cooling", dict(cooler=60), "coil/heavy", "stop and go"),
            ("bigger turbine", dict(steam=22), "coil/heavy", "stop and go"), ("bigger vent on the boiler", dict(dump=21), "coil/heavy", "stop and go"),
            ("power bank", dict(ring=70, link=5), "coil/heavy", "stop and go"), ("smaller ember", dict(ember=14), "coil/heavy", "stop and go"),
            ("heavier flywheel", dict(flywheel=8), "coil/heavy", "stop and go"), ("brake on the shaft", dict(brake=3), "coil/heavy", "stop and go"),
            ("a screw instead", {}, "screw/heavy", "stop and go"), ("a thrifty coil", {}, "coil/thrifty", "stop and go")]
    rows = [(*x, 1.0) for x in rows] + [(f"the pilot takes {n} s to ease off", {}, "coil/heavy", "stop and go", 1 / n) for n in (5, 10, 15)]
    for name, change, pusher, route, fall in rows:
        log = []
        o = flight("big ember", pusher, "gyro/thrifty", route, 1.0, change={**small, **change}, log=log, fall=fall)
        print(f"{name:34s}" + (f"arrives in {o['time']} s, fuel {o['fuel']:.0f}, loudest {o['peak']['sound']:.0f}, wear {o['wear']:.2f}, blocks {o['blocks']:.0f}" if o["done"] else f"{o['why']} after {o['time']} s") + f"  (pressure up to {max(x[5] for x in log):.2f}, asks up to {max(x[2] for x in log):.1f})")
    for engine in ENGINES:
        o = flight(engine, "coil/heavy", "gyro/thrifty", "stop and go", .7)
        print(f"{engine:28s}" + (f"arrives in {o['time']} s, fuel {o['fuel']:.0f}, loudest {o['peak']['sound']:.0f}, wear {o['wear']:.2f}" if o["done"] else f"{o['why']} after {o['time']} s"))


def search(seed=0, start=140, rounds=5):
    """random ships first, then from the best few change one thing at a time. A ship may be at most ROOM blocks"""
    rng = np.random.default_rng(seed)
    shelf = [list(ENGINES), [m for m in machines() if m.split("/")[0] in moves.PUSHERS], [m for m in machines() if m.split("/")[0] in moves.TURNERS], (.7, 1.0, 1.5)]
    pick = lambda c: c[int(rng.integers(len(c)))]
    known = {}
    with Pool(4) as pool:
        def fly(todo):
            todo = [x for x in dict.fromkeys(todo) if x not in known and not (x[2].startswith("swivel") and x[1].split("/")[0] not in SWIVELS)]
            known.update(pool.map(one_flight, todo, chunksize=2))
        fly([(pick(shelf[0]), pick(shelf[1]), pick(shelf[2]), r, pick(shelf[3])) for r in ROUTES for _ in range(start)])
        best = lambda r, g, n=1: sorted((x for x, o in known.items() if x[3] == r and o["done"] and o["blocks"] <= ROOM), key=lambda x: GOALS[g](known[x]))[:n]
        for _ in range(rounds):
            todo = []
            for r in ROUTES:
                for g in GOALS:
                    for x in best(r, g, 2):
                        for _ in range(5):
                            y, i = list(x), int(rng.integers(4))
                            i = 4 if i == 3 else i
                            y[i] = pick(shelf[min(i, 3)])
                            todo.append(tuple(y))
                for x, _ in allround(known, r, ROOM)[:4]:
                    for _ in range(5):
                        y, i = list(x), int(rng.integers(4))
                        i = 4 if i == 3 else i
                        y[i] = pick(shelf[min(i, 3)])
                        todo.append(tuple(y))
            fly(todo)
    if "keep" in sys.argv:
        pathlib.Path(sys.argv[-1]).write_text(json.dumps([[x, o] for x, o in known.items()], default=float))
    print(f"seed {seed}: {len(known)} flights")
    for r in ROUTES:
        for g in GOALS:
            for x in best(r, g, 2):
                o = known[x]
                print(f"{r:13s}{g:9s}{x[0]:21s} x{x[4]} {x[1]:16s}{x[2]:17s}{o['time']:4d} s  fuel {o['fuel']:5.0f}  sound {o['sound']:4.1f}  wear {o['wear']:.2f}  blocks {o['blocks']:.0f}")
        for x, p in allround(known, r, ROOM)[:2]:
            o = known[x]
            print(f"{r:13s}all-round {x[0]} x{x[4]} {x[1]} {x[2]} {o['time']} s, fuel {o['fuel']:.0f}, sound {o['sound']:.1f}, wear {o['wear']:.2f}: " + ", ".join(f"{g} {v:.0%}" for g, v in p.items()))
    for g in GOALS:           # how good is each kind at its best, against the winner?
        print(g)
        for i, what in ((0, "engine"), (1, "pusher"), (2, "turner")):
            kinds = dict.fromkeys(k.split("/")[0] for k in shelf[i])
            for k in kinds:
                row = []
                for r in ROUTES:
                    ok = [GOALS[g](o) for x, o in known.items() if x[3] == r and o["done"] and o["blocks"] <= ROOM and x[i].split("/")[0] == k]
                    row.append(GOALS[g](known[best(r, g)[0]]) / min(ok) if ok else 0)
                print(f"   {what:7s}{k:22s}" + "".join(f"{v:7.0%}" for v in row))


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "table"
    if mode == "machines":
        breed_all()
    elif mode == "swap":
        swap()
    elif mode == "search":
        search(int(sys.argv[2]) if len(sys.argv) > 2 else 0)
    else:
        table()
