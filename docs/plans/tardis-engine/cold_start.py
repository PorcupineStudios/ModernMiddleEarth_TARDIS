#!/usr/bin/env python3
"""Starting the shared engine (one_system.py) from cold. No timer anywhere: starting is slow because of what cold does to each part.

  chamber   cold walls burn badly. Unburnt fuel pools, and goes off at once when the walls warm up. Too little air makes it too hot
  ember     asleep: it wakes by doubling, and the cover is slow. Open it far and it wakes fast, but then can't be held back
  boiler    thick metal warms slower than the water in it. Too big a difference cracks it, and big boilers are thicker
  pipe      the first steam turns back to water in a cold pipe, and the water hammers it. Steam on a shaft that stands still bends it
  plates    cold plates give little, and their damp stays put
  ring      must be cold before it can hold anything, and its chiller needs power that nobody makes yet
  wheel     hardly any vortex blows through a parked ship

  cold_start.py learn [NAME]   look for each engine's own numbers, and one safe set for all, into cold_start_numbers.json
  cold_start.py table    every engine started by a practised person, a new person, and circuits; also half warm
  cold_start.py swap     what makes the small ember and ring start sooner
  cold_start.py trace NAME
"""
import json
import pathlib
import sys
from multiprocessing import Pool

import numpy as np

import one_system as one
from one_system import DT, ROOM, clamp

READY = 1.2         # power it must hold for 15 seconds: what a small ship cruises on
CRANK, CELL, FULL = .07, .5, 20.0      # power of a hand crank, power of a start cell, what a full cell holds
STORE = pathlib.Path(__file__).with_name("cold_start_numbers.json")
ENGINES = {**one.ENGINES}
ENGINES["big ember"] = {**ENGINES["big ember"], "dump": 30}
ENGINES["plates alone"] = dict(plates=3, flywheel=5, brake=3)


class Chill:
    """how cold everything still is. off: seconds since it was shut down"""

    def __init__(self, e, off=1e9):
        p, left = e.p, lambda tau: float(np.exp(-off / tau))
        self.kiln, self.pool = left(60), 0.0
        self.asleep = p["ember"] > 0
        self.metal = left(100 + 20 * p["boiler"])
        self.water, self.pipe = min(1, 2 * self.metal), left(90)
        self.plates = left(150)
        self.ring_off = p["ring"] > 0
        self.bow = self.flare = self.hot = self.hammer = self.gap = 0.0
        e.glow = p["ember"] * max(.0008, .07 * left(120))
        e.press, e.spin, e.burn, e.valve, e.cover = max(0, 2 * self.metal - 1) if p["boiler"] else 0.0, .05, 0.0, 0.0, 0.0
        e.held, e.coil, e.cold, e.bearing, e.plate = 0.0, 3 - 2.7 * left(200), .1, .1, 0.0
        e.integral, e.damp, e.seed, e.soot = .5, .4, 0.0, .05
        e.gust = .3 if p["wheel"] else 1.0
        self.chilling, self.coldring = False, 0.0

    def flame(self, e, heat, fed, air):
        burner = e.p["burner"]
        got = heat * (.25 + .75 * self.kiln)
        self.pool += max(0, fed - got) * DT
        self.flare = self.pool * .8 * max(0, self.kiln - .4) * min(1, air + .1)
        self.pool = max(0, self.pool - (self.flare + .02 * self.pool) * DT)
        self.kiln += (clamp((got + self.flare) / (.15 * burner), 0, 1) - self.kiln) * DT / 12
        self.hot = (got + self.flare + .3 * (fed - got)) / (burner * (.08 + air))
        return got + self.flare

    def wake(self, e):
        e.glow *= 1 + .5 * (e.cover - .08) * DT
        if e.glow > .07 * e.p["ember"]:
            self.asleep = False

    def soak(self, e, heat):
        if self.water < 1:
            self.water += heat * DT / (ROOM * .6 * e.p["boiler"])
            return 0.0
        return heat

    def warm_plates(self, e):
        share = e.plate / e.p["plates"]
        self.plates += (clamp(2.5 * share + .15 * e.p["dryer"], 0, 1) - self.plates) * DT / 30
        e.damp += .05 * share * (1 - self.plates) * DT
        return .12 + .88 * self.plates

    def cool_ring(self, e):
        """the chiller works on whatever power there is: the shaft once it runs, or the start cell"""
        size = e.p["ring"]
        need = .10 * size ** .4 * e.p["chill"]
        if self.chilling and e.spin > .85:
            e.starter -= need
            e.coil += (.12 - e.coil) * e.p["chill"] * DT / (13 * size ** .4)

    def feel(self, e, used):
        p = e.p
        if p["boiler"]:
            heat = .6 * self.water + .4 * e.press ** .5
            self.gap = heat - self.metal
            self.metal += self.gap * DT / (14 + 2 * p["boiler"])
            e.shock += max(0, self.gap) / .35
            e.stress["boiler", "shock"] = e.shock
            through = used / e.pipe
            self.hammer = through * (1 - self.pipe) / .06
            self.pipe += (heat - self.pipe) * min(1, through / .03) * DT / 14
            if e.spin < .12:
                self.bow += through * DT
            e.stress["pipe", "hammer"] = self.hammer
        if p["burner"]:
            if e.spin < .12:
                self.bow += .02 * e.burn / p["burner"] * DT
            e.stress["chamber", "heat"], e.stress["chamber", "flare"] = self.hot, self.flare / (.6 * p["burner"])
        self.bow -= self.bow * e.spin * DT / 25
        e.bent = 6 * self.bow
        if self.ring_off:
            e.stress = {k: v for k, v in e.stress.items() if k[0] != "ring"}


# what a person or circuit decides. The numbers are what players have to find for their own engine
NUMBERS = dict(light=(.08, .5), feed=(.05, .5), ramp=(.003, .1), open1=(.1, .7), open2=(.05, .8), crack=(.02, .4), through=(.2, 1), plates=(.05, 1), ring=(.2, .9), hold=(.4, .98), take=(.8, .99), turn=(.0005, .1))


def start(name, n, parts=None, off=1e9, watch=True, late=0.4, slip=0.0, rng=None, cell=True, most=600, log=None):
    """watch: it reads the stress gauges and holds back at `hold`. late: seconds between looking and moving. slip: how far off a hand is"""
    p = {**one.PARTS, **ENGINES[name], **(parts or {})}
    e = one.Engine(**p)
    c = e.chilly = Chill(e, off)
    store, fuel, good, first, t, peak, seen = FULL if cell else 0.0, 0.0, 0.0, None, 0.0, dict.fromkeys(e.loud, 0.0), None
    done = None
    every = max(1, int(late / DT))
    h = e.hands
    if p["burner"]: h["fuel"] = 0.0
    if p["ember"]: h["cover"] = 0.0
    if p["boiler"]: h["valve"] = 0.0
    if p["plates"]: h["plates"] = 0.0
    if p["recover"]: e.p["recover"] = 0.0
    running, load = False, 0.0
    off_by = lambda: 1 + slip * rng.normal() if slip else 1.0
    for i in range(int(most / DT)):
        if i % every == 0:
            worst = lambda *w: max((v for k, v in (seen or {}).items() if k in w), default=0)
            fine = lambda *w: not watch or worst(*w) < n["hold"]
            if p["burner"] and "fuel" in h:
                if e.spin > n["light"] and fuel == 0:
                    fuel = n["feed"] * off_by()
                elif fuel:
                    ok = fine(("chamber", "heat"), ("chamber", "flare"), ("boiler", "shock"))
                    fuel = clamp(fuel + (n["ramp"] if ok else -2 * n["ramp"]) * late * off_by(), .02, 1)
                h["fuel"] = fuel
                if e.spin > .95:
                    del h["fuel"]
            if p["ember"] and "cover" in h:
                if c.asleep:
                    h["cover"] = clamp(n["open1"] * off_by(), 0, 1)
                else:
                    h["cover"] = clamp(n["open2"] * off_by(), 0, 1) if fine(("boiler", "shock")) else .05
                if e.press > .4 and "valve" not in h:
                    del h["cover"]
            if p["boiler"] and "valve" in h:
                turning = e.spin > .12
                if e.press > .15 and turning:
                    h["valve"] = clamp(n["crack"] * off_by(), 0, 1) if fine(("pipe", "hammer")) else 0.0
                if c.pipe > n["through"] * .8 and (e.press > .7 or not p["ember"]):
                    del h["valve"]
            if p["recover"] and e.p["recover"] < p["recover"]:        # exhaust goes past the boiler until someone turns it in, bit by bit
                if e.spin > .95:
                    e.p["recover"] = clamp(e.p["recover"] + (n["turn"] if fine(("boiler", "shock")) else -4 * n["turn"]) * late * off_by(), 0, p["recover"])
            if p["plates"] and "plates" in h:
                h["plates"] = clamp(n["plates"] + c.plates, 0, 1) if fine(("plates", "damp")) else .05
                if c.plates > .9:
                    del h["plates"]
            if p["ring"] and c.ring_off:
                c.chilling = True
                if e.coil < n["ring"]:
                    c.ring_off = False
            if e.spin > n["take"]:
                running = True
            seen = dict(e.stress)
        # someone at the crank until it runs by itself, and the cell for as long as it lasts
        e.starter = 0.0
        if e.spin < .45 and not running:
            e.starter = CRANK
            wanted = p["burner"] or p["plates"] or e.press > .15
            if store > 0 and wanted:
                e.starter, store = CELL, store - CELL * DT
        load = min(READY, load + .1 * DT) if running and e.spin > .9 else max(0, load - .3 * DT)
        e.step(load)
        t += DT
        for k in peak:
            peak[k] = max(peak[k], float(e.loud[k]))
        if log is not None and i % 125 == 0:
            log.append(f"{t:5.0f} spin {e.spin:.2f} fuel {h.get('fuel', -1):.2f} glow {e.glow:.2f} cover {e.cover:.2f} water {c.water:.2f} press {e.press:.2f} metal {c.metal:.2f} pipe {c.pipe:.2f} valve {e.valve:.2f} coil {e.coil:.2f} plates {c.plates:.2f} damp {e.damp:.2f} made {e.made:.2f} worst {max(e.stress, key=e.stress.get)} {max(e.stress.values()):.2f}")
        if e.broken:
            return dict(ok=False, why=e.broken, time=t, first=first, fuel=e.fuel, loud=peak)
        good = good + DT if e.made > .97 * READY else 0.0
        if good > 15 and first is None:
            first = t - 15
        if good > 15 and done is None and not c.ring_off and not (p["boiler"] and (e.press < .5 or "valve" in h or c.metal < .8)) and e.p["recover"] >= p["recover"]:
            done = dict(ok=True, why="", time=max(t - 15, first), first=first, fuel=e.fuel, loud=dict(peak))
        if done and t > done["time"] + 100:          # it has to stay up by itself, with nobody holding a lever
            return done
    return dict(ok=False, why="never ready", time=most, first=first, fuel=e.fuel, loud=peak)


HANDS = {"person": dict(watch=True, late=1.0, slip=.12), "full circuit": dict(watch=True, late=.2), "simple circuit": dict(watch=False, late=.2)}


def score(name, n, how, tries=1, **kw):
    """typical time; a failed try costs its time, half a minute to clean up, and another try"""
    rng = np.random.default_rng(5)
    got = [start(name, n, rng=rng, **HANDS[how], **kw) for _ in range(tries)]
    ok = sum(g["ok"] for g in got) / tries
    if not ok:
        return 5000 - max(g["time"] for g in got)
    return float(np.mean([g["time"] + 30 * (not g["ok"]) for g in got])) / ok


def tuned(a):
    name, how, seed, parts, off = a
    rng = np.random.default_rng(seed)
    lo, hi = np.array(list(NUMBERS.values())).T
    tries = 3 if HANDS[how].get("slip") else 1
    f = lambda x: score(name, dict(zip(NUMBERS, x)), how, tries, parts=parts, off=off)
    pop = [(f(x), x) for x in np.exp(rng.uniform(np.log(lo), np.log(hi), (40, len(lo))))]
    for turn in range(7):
        pop.sort(key=lambda z: z[0])
        pop = pop[:8]
        for _ in range(16):
            a_, b_ = pop[rng.integers(len(pop))][1], pop[rng.integers(len(pop))][1]
            x = np.clip(np.where(rng.random(len(lo)) < .5, a_, b_) * np.exp(rng.normal(0, .3 * .75 ** turn, len(lo))), lo, hi)
            pop.append((f(x), x))
    best = min(pop, key=lambda z: z[0])
    return best[0], {k: round(float(v), 4) for k, v in zip(NUMBERS, best[1])}


def one_try(a):
    return score(*a[:3])


def learn(only=None):
    jobs = [(n, h, s, None, 1e9) for n in ENGINES if only in (None, n) for h in HANDS for s in (0,)]
    with Pool(4) as pool:
        best = {}
        for (n, h, *_), b in zip(jobs, pool.map(tuned, jobs, chunksize=1)):
            best[f"{n}/{h}"] = min(best.get(f"{n}/{h}", (9e9, {})), b, key=lambda z: z[0])
        if only:
            STORE.write_text(json.dumps({**numbers(), **{k: v[1] for k, v in best.items()}}, indent=1))
            print(best)
            return
        # one set for every engine: least bad on all six, no gauges
        rng = np.random.default_rng(1)
        lo, hi = np.array(list(NUMBERS.values())).T
        pop = [list(b[1].values()) for k, b in best.items() if "simple" in k] + list(np.exp(rng.uniform(np.log(lo), np.log(hi), (60, len(lo)))))
        kept = []
        for turn in range(7):
            got = pool.map(one_try, [(n, dict(zip(NUMBERS, x)), "simple circuit") for x in pop for n in ENGINES], chunksize=4)
            kept = sorted(kept + [(sum(got[6 * i:6 * i + 6]), list(map(float, x))) for i, x in enumerate(pop)], key=lambda z: z[0])[:8]
            pop = [np.clip(np.where(rng.random(len(lo)) < .5, kept[rng.integers(8)][1], kept[rng.integers(8)][1]) * np.exp(rng.normal(0, .3, len(lo))), lo, hi) for _ in range(30)]
        best["safe"] = (kept[0][0], {k: round(float(v), 4) for k, v in zip(NUMBERS, kept[0][1])})
    STORE.write_text(json.dumps({k: v[1] for k, v in best.items()}, indent=1))
    for k, v in best.items():
        print(f"{k:42s}{v[0]:6.0f} s  {v[1]}")


def new_person(a):
    """has only a rough idea of the numbers, is slow, and learns nothing between tries"""
    name, seed = a
    rng = np.random.default_rng(seed)
    n = numbers()[name + "/person"]
    n = {k: float(np.clip(v * np.exp(rng.normal(0, .6)), *NUMBERS[k])) for k, v in n.items()}
    return start(name, n, rng=rng, watch=True, late=2.0, slip=.25)


def hand(a):
    name, seed, off = a
    return start(name, numbers()[name + "/person"], rng=np.random.default_rng(seed), off=off, **HANDS["person"])


def numbers():
    return json.loads(STORE.read_text())


def say(got):
    ok = [g for g in got if g["ok"]]
    if not ok:
        return "never"
    return f"{np.median([g['first'] for g in ok]):.0f} / {np.median([g['time'] for g in ok]):.0f} s ({len(ok) / len(got):.0%})"


def table():
    from collections import Counter
    n = numbers()
    with Pool(4) as pool:
        print("first power / everything running (share of tries that work)")
        for e in ENGINES:
            new = pool.map(new_person, [(e, i) for i in range(40)])
            print(f"{e:22s} practised {say(pool.map(hand, [(e, i, 1e9) for i in range(24)]))} | new {say(new)} | own full circuit {say([start(e, n[e + '/full circuit'], **HANDS['full circuit'])])}"
                  f" | own simple circuit {say([start(e, n[e + '/simple circuit'], **HANDS['simple circuit'])])} | safe for all {say([start(e, n['safe'], **HANDS['simple circuit'])])}")
            print("     new people's trouble:", dict(Counter(g["why"] for g in new if not g["ok"])))
            g = start(e, n[e + "/full circuit"], **HANDS["full circuit"])
            print(f"     fuel {g['fuel']:.0f}, loudest " + ", ".join(f"{k} {v:.1f}" for k, v in g["loud"].items()) + "; practised after a rest of "
                  + ", ".join(f"{m} min: {say(pool.map(hand, [(e, i, m * 60) for i in range(12)]))}" for m in (1, 5, 20)))
        print("\nanother engine's numbers, simple circuit")
        for e in ENGINES:
            print(f"  {e:22s}" + " | ".join(say([start(e, n[o + "/simple circuit"], **HANDS["simple circuit"])]) for o in ENGINES))


def swap():
    ways = {"as it is": {}, "small burner beside it": dict(burner=8, gas=8), "smaller boiler": dict(boiler=3), "bigger boiler": dict(boiler=12), "smaller ring": dict(ring=30), "stronger chiller": dict(chill=2.5),
            "plates beside it": dict(plates=1.5), "no ring": dict(ring=0, link=0), "wider pipe": dict(pipe=27)}
    jobs = [("small ember + ring", "full circuit", s, w, 1e9) for w in ways.values() for s in (0,)]
    with Pool(4) as pool:
        for w, (_, n) in zip(ways, pool.imap(tuned, jobs, chunksize=1)):
            g = start("small ember + ring", n, parts=ways[w], **HANDS["full circuit"])
            print(f"{w:26s}{say([g])}  fuel {g['fuel']:.0f}  loudest {g['loud']['sound']:.1f} {g['why']}", flush=True)


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "table"
    if mode == "learn":
        learn(*sys.argv[2:3])
    elif mode == "table":
        table()
    elif mode == "swap":
        swap()
    elif mode == "trace":
        log = []
        n = json.loads(STORE.read_text())[sys.argv[2] + "/full circuit"]
        print({k: v for k, v in start(sys.argv[2], n, log=log, **HANDS["full circuit"]).items()})
        print("\n".join(log))
