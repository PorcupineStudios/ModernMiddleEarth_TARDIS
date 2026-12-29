"""Engines that work on different principles, built from the same few flows. See ../tardis-engine-families.md.

Every part needs some flows and gives others: fuel, heat, spin, charge and flow of the vortex past the ship. Whatever it can't use, somebody else has to
deal with. Nothing is told which family it is: `family` only looks at where the power came from. Breeds engines for ten jobs, on the same dangers and
systems as engine_loop.py. All numbers are invented: only comparisons mean anything.
Run: python3 families_test.py [round, default the last] [generations] [seed]      about a minute on four cores
"""
import multiprocessing
import sys

import numpy as np

import moves

from engine_loop import DANGERS, DECK, FAST_HURTS, OWN, SYSTEMS, WEAK

FUELS = ["plain", "bright", "thick", "cool"]
TANKS, SENSES = ["raised", "pressure", "bladder", "frozen"], ["looking", "gauges", "heat strips", "hum wire", "listening"]
FINS, PIPES, PUMPS, CHAMBERS = ["blade", "wax", "glow", "spray"], ["metal", "clay", "rubber"], ["piston", "screw", "wick"], ["pot", "sealed", "twin"]
# part: (least, most, whole number?)
GENES = {
    "chamber": (0, 24, 1), "plates": (0, 24, 1), "ember": (0, 10, 1), "wheel": (0, 10, 1), "ring": (0, 24, 1),   # five ways to make power
    "turbine": (0, 6, 1), "cells": (0, 16, 1), "flywheel": (0, 6, 1), "cooling": (0, 24, 1), "feet": (0, 6, 1), "discs": (0, 3, 1),
    "tank": (0, 30, 1), "lines": (1, 3, 1), "distance": (0, 6, 1), "throttle": (.3, 1, 0), "shield": (0, .4, 0),
    "fuel": (0, 3, 1), "fins": (0, 3, 1), "pipe": (0, 2, 1), "pump": (0, 2, 1), "chamber kind": (0, 2, 1),
    "store": (0, 3, 1), "sense": (0, 4, 1), "second sense": (0, 4, 1),
    "plate kind": (0, 2, 1), "core kind": (0, 2, 1), "wheel kind": (0, 2, 1), "ring kind": (0, 2, 1),
    "drive": (1, 6, 1), "rudder": (1, 6, 1), "rudder kind": (0, 2, 1),
    **moves.GENES,
}
NAMES = list(GENES)
LOW, HIGH, WHOLE = (np.array([g[i] for g in GENES.values()], float) for i in range(3))
# how long a fault stays unseen, by system, for each way of looking for it (order of SYSTEMS)
SEEN = np.array([[60, 70, 40, 60, 90, 50, 30, 60, 60, 120, 60], [15, 5, 60, 5, 90, 60, 60, 90, 90, 120, 5], [5, 25, 5, 60, 25, 60, 60, 60, 60, 60, 60],
                 [90, 90, 90, 90, 5, 50, 10, 5, 5, 5, 60], [10, 15, 50, 30, 40, 5, 20, 60, 60, 90, 20]], float)
SOURCES = ["chamber", "plates", "ember", "wheel", "ring"]
FAMILY = ["fire", "plate", "ember", "wheel", "ring"]
KINDS = {"fuel": FUELS, "fins": FINS, "pipe": PIPES, "pump": PUMPS, "chamber kind": CHAMBERS, "store": TANKS, "sense": SENSES, "second sense": SENSES, "plate kind": ["thin", "thick", "hot"], "core kind": ["steady", "quick", "slow"],
         "wheel kind": ["narrow", "broad", "caged"], "ring kind": ["even", "wide", "tight"], "rudder kind": ["vane", "gyro", "pusher"],
         "thrust kind": ["first", "second", "third"], "turn kind": ["first", "second", "third"], "feed": moves.FEEDS, "mount": moves.MOUNTS}
OWNER = {"chamber kind": "chamber", "plate kind": "plates", "core kind": "ember", "wheel kind": "wheel", "ring kind": "ring"}

HAND = {  # thought up by hand; every search may start from them
    "V6": dict(chamber=12, cooling=16, throttle=.8, lines=2, discs=2, feet=2, tank=8, distance=2),
    "V8": {"chamber": 15, "cooling": 24, "throttle": .8, "lines": 2, "tank": 8, "distance": 2, "chamber kind": 1, "fuel": 1},
    "diesel": dict(chamber=16, cooling=16, throttle=.7, lines=2, tank=5, discs=2, distance=2, fuel=2, flywheel=2),
    "plates": dict(plates=22, cooling=8, throttle=.7, tank=8, lines=1, fuel=1, pump=2, distance=1),
    "ember": dict(ember=6, turbine=4, cooling=16, lines=2, feet=1, distance=5, fins=2, discs=2, throttle=.6),
    "wheel": dict(wheel=9, cells=8, flywheel=2, feet=3, discs=2, throttle=1, tank=0),
    "ring": dict(ring=22, cells=3, cooling=8, feet=2, tank=5, lines=1, throttle=1, pump=2, pipe=1),
    "wheel with a fire starter": dict(wheel=7, chamber=5, cooling=8, cells=2, tank=3, flywheel=2, feet=2, throttle=.9),
    "fire and cells": dict(chamber=12, cooling=8, cells=12, tank=6, lines=2, throttle=.6, distance=2),
    "ring on ember": dict(ring=14, ember=3, turbine=2, cooling=12, distance=6, tank=3, pipe=1, fins=2, throttle=1),
    "plates and ember": dict(plates=14, ember=3, turbine=2, cooling=12, distance=5, tank=5, pipe=1, throttle=.8, fuel=1),
}


def by_hand(only=None):
    x = np.zeros((len(HAND), len(NAMES)))
    x[:, NAMES.index("drive")], x[:, NAMES.index("rudder")] = 4, 3
    for k, v in moves.START.items():
        x[:, NAMES.index(k)] = v
    for i, parts in enumerate(HAND.values()):
        for k, v in parts.items():
            x[i, NAMES.index(k)] = v
    x = tidy(x)
    if only is not None:
        src = [NAMES.index(s) for s in SOURCES]
        x = x[(x[:, src[only]] > 0) & (np.delete(x[:, src], only, 1).sum(1) == 0)]
    return x


RULES = dict(room=70.0, strain=.0012, limit=80.0, plate=.85, ember=2.6, wheel=2.2, ring=.8, dynamo=.9, fire=1.7, tank=1500.0, core=0.0, drag=0.0, dump=0.0, jolt=1.0, knock=0.0, soak=0.0, turbine=.12, lag=0.0, subs=0.0, kinds=0.0, hidden=.5, nav=0.0, move=0.0)
ROUNDS = [
    ("first rules", {}),
    ("an ember eats its core, a wheel drags, a ring is stronger and can dump its store", dict(core=.35, drag=.035, ring=1.25, dump=1.0, jolt=.6)),
    ("bright fuel knocks when hot and upsets plates, wax soaks up bursts, a wheel drags less", dict(knock=1.0, soak=1.0, drag=.018)),
    ("a turbine gives less and spins up slowly, a heavy ship picks up speed slowly", dict(turbine=.08, lag=1.0)),
    ("four ways to store fuel, five ways to find damage, spray cooling", dict(subs=1.0)),
    ("three kinds of plate, core, wheel and ring; a ring cares about its fuel and its cooling", dict(kinds=1.0)),
    ("damage hides three times as long unless something is looking for it", dict(hidden=1.6)),
    ("the engine only makes power: a drive and a rudder ask for it, and every source follows what they ask in its own way", dict(nav=1.0)),
    ("five ways to push and five ways to turn, with their own kinds, feeds and mounts", dict(move=1.0)),
]


def rules(number):
    out = dict(RULES)
    for _, change in ROUNDS[:number + 1]:
        out.update(change)
    return out


def genes(x):
    return {k: x[:, i] for i, k in enumerate(NAMES)}


def tidy(x):
    x = np.clip(x, LOW, HIGH)
    return np.where(WHOLE == 1, np.round(x), x)


def choose(kind, *values):
    return np.array(values, float)[kind.astype(int)]


def run(g, r, flow, alive, settled, speed):
    """One moment. `flow`: how hard the vortex runs past; `alive`: share of each source that works; `settled`: how far plates and ring have come up."""
    n, t = {k: g[k] for k in SOURCES}, g["throttle"]
    odd = r["kinds"] > 0                                                    # are there kinds of plate, core, wheel and ring yet?
    plate_kind, core_kind, wheel_kind, ring_kind = (np.where(odd, g[k], -1) for k in ("plate kind", "core kind", "wheel kind", "ring kind"))
    fuel, pipe, pump, pot = g["fuel"], g["pipe"], g["pump"], g["chamber kind"]
    # pumps: a piston pushes thick fuel but knocks, a screw is smooth but slips on thick fuel, a wick needs no power but carries little
    carried = np.where(pump == 2, 9 + 4 * g["lines"], 99) * np.where((pump == 1) & (fuel == 2), .5, 1)
    # stores: raised saves the pump half its work; pressure needs no pump and pushes anything; frozen fuel must be melted by somebody's heat
    store, subs = g["store"], r["subs"]
    carried = np.where((store == 1) & (subs > 0), 99, carried)
    melted = 3 + (.9 * n["ember"] + .7 * n["chamber"] * t) * choose(pipe, 1.4, .5, .8) * np.exp(-g["distance"] / 8)
    carried = np.where((store == 3) & (subs > 0), np.minimum(carried, melted), carried)
    # fire: likes it hot, takes any fuel. Pot: anything goes. Sealed: strong and hot, only with clean fuel. Twin: smooth, small
    fire = n["chamber"] * t * alive[:, 0] * choose(pot, 1, 1.35, .9) * choose(fuel, 1, 1.2, .8, .75) * np.where((pot == 1) & (fuel == 2), .55, 1)
    fire = np.minimum(fire, carried * 1.5)
    use = .7 * fire * choose(pot, 1, 1.15, .85) * choose(fuel, 1, 1.4, .62, 1.0)
    # plates: charge straight from the fuel, no flame. Cool and clean, or they choke. More plates at less throttle waste less
    clean = choose(fuel, .85, 1 - .2 * r["knock"], .35, 1.1)
    clean = np.where(plate_kind == 0, 1.2 * clean, np.where(plate_kind == 1, .85, np.where(plate_kind == 2, 1.1, clean)))    # thick and hot ones take any fuel
    still = n["plates"] * t * alive[:, 1] * clean * settled[:, 0]
    still = np.minimum(still, carried)
    use = use + still * (.40 + .35 * t) * choose(fuel, 1, 1.4, .9, .9)
    glow = n["ember"] * alive[:, 2] * np.where(core_kind == 1, 1.5, np.where(core_kind == 2, .7, 1))                                        # an ember is always on, throttle or not
    way = np.where(wheel_kind == 1, np.clip(speed / 22, .4, .9), np.clip(speed / 22, .05, 1.6)) ** 1.2      # a broad wheel turns even when you stand still
    turn = n["wheel"] * alive[:, 3] * flow * way * np.where(wheel_kind == 2, .8, 1)
    use = use + g["ember"] * core_rate(g, r)
    hum = n["ring"] * alive[:, 4] * settled[:, 1] * t * np.where(ring_kind == 1, 1.2, np.where(ring_kind == 2, .9, 1))
    use = use + hum * .16
    heat = 2.2 * fire * choose(pot, 1, 1.25, .9) * choose(fuel, 1, 1.15, 1, .6) + .45 * still + 2.6 * glow + np.where(odd, .4, .1) * turn + np.where(odd, .7, .25) * hum
    heat = np.maximum(heat - subs * (store == 3) * .8 * use, .5)            # melting it takes heat away
    base = .15
    blade, wax, shine = (g["fins"] == i for i in range(3))
    temp = np.full(len(t), 40.0)
    for _ in range(6):                                                      # glow panels do almost nothing until they are really hot
        cool = base + g["cooling"] * np.where(blade, .022, np.where(wax, .015, np.where(shine, .0045 * np.minimum(temp / 40, 4) ** 2.6, .05))) * (.8 + .1 * g["lines"])
        temp = .5 * temp + .5 * np.minimum(heat / cool, 200)
    use = use + (g["fins"] == 3) * g["cooling"] * .22                      # spray is thrown overboard, and it comes out of the tank
    # who feels whose heat: metal pipes and closeness share it, clay keeps it apart
    fin = np.where(odd, choose(g["fins"], .02, .032, .003, .03), .02)          # wax is best at keeping a cool thing cool, glow panels are useless at it
    share = choose(pipe, .55, .2, .4) * np.exp(-g["distance"] / 5)
    cold = 12 + share * temp + (still * .45 + hum * np.where(odd, .7, .25)) / (base + fin * g["cooling"]) * .5      # what plates and ring sit in
    warm = np.clip((temp - 5) / 45, .35, 1)                                # a cold chamber burns badly
    plate = np.clip(1.15 - np.abs(cold - 30) / 45, .1, 1)
    plate = np.where(plate_kind == 0, np.clip(1.15 - np.abs(cold - 30) / 28, .1, 1), np.where(plate_kind == 2, np.clip(1.15 - np.abs(cold - 65) / 35, .1, 1), plate))
    cold = cold - np.where(odd & (fuel == 3), 6, 0)                         # cool fuel cools what it runs through
    chill = np.clip(1.5 - cold / 40, 0, 1)                                  # the ring works only when it is cold
    spin = r["fire"] * fire * warm + 1.05 * turn * r["wheel"] + g["turbine"] * r["turbine"] * np.minimum(heat, 9 * g["turbine"] + .1) * np.clip((temp - 45) / 35, 0, 1)
    spin = spin + glow * r["ember"] * np.clip((temp - 30) / 40, 0, 1) * np.clip(g["turbine"] / np.maximum(glow, 1) * 1.5, .25, 1)
    charge = still * r["plate"] * 1.3 * plate + hum * r["ring"] * chill
    power = spin * r["dynamo"] + charge
    pumping = np.where(pump == 2, 0, .3 + .02 * use + np.where(pump == 0, .1, .2)) * ((use > .1) | (heat > 8)) * np.where(subs > 0, choose(store, .5, 0, 1, 1), 1)
    parts = np.stack([r["fire"] * fire * warm * r["dynamo"], still * r["plate"] * 1.3 * plate, np.zeros(len(t)), 1.05 * turn * r["wheel"] * r["dynamo"], hum * r["ring"] * chill], 1)
    parts[:, 2] = np.maximum(power - parts.sum(1), 0)
    shake = fire * choose(pot, 1, 1.3, .45) * .35 + turn * .25 + np.where(pump == 0, .5, .1) * (use > .1) + .1 * g["turbine"]
    knock = r["knock"] * (fuel == 1) * fire * np.clip((temp - 60) / 40, 0, 1.5) * .5      # bright fuel goes off early in a hot chamber
    shake = (shake + knock) / (1 + .45 * g["flywheel"]) * .85 ** g["feet"] * np.where(pipe == 2, .75, 1) * np.where((store == 2) & (subs > 0), .8, 1)
    shake = shake + .05 * g["cooling"] * (g["fins"] == 3)                   # and it hisses
    stray = .04 * fire * (fuel == 1) * r["knock"] + .05 * spin + .10 * hum * np.where(ring_kind == 2, 1.8, 1) * np.where(odd & (fuel == 1), 1.3, 1) + .05 * g["cells"] + .2 * (pump == 1)
    return dict(power=np.maximum(power - pumping - 1.2, .01), use=use, heat=heat, temp=temp, cold=cold, shake=shake, stray=stray, parts=parts)


def core_rate(g, r):
    return r["core"] * (choose(g["core kind"], 1, 2.2, .4) if r["kinds"] else 1)


def rising(g, r):
    """How quickly plates and ring come up. Bright fuel fills a ring faster; thick fuel feeds it in lumps."""
    if not r["kinds"]:
        return np.ones(len(g["ring"])), np.ones(len(g["ring"]))
    return choose(g["plate kind"], 1, .8, .5), choose(g["ring kind"], 1, .5, 2.2) * choose(g["fuel"], 1, 1.5, .6, .9)


def follows(g):
    """Seconds each source needs to follow what is asked of it: chamber, plates, ring. An ember and a wheel don't follow at all."""
    return np.stack([choose(g["chamber kind"], 12, 25, 5), choose(g["plate kind"], 45, 60, 90), np.full(len(g["fuel"]), 1.0)], 1)


def size(g, r):
    blocks = sum(g[k] for k in ("chamber", "plates", "ring", "cells", "feet", "discs", "tank")) + 2 * g["ember"] + 2.5 * g["wheel"] + 2.5 * g["turbine"]
    blocks = blocks + 2 * g["flywheel"] + .7 * g["cooling"] + 2 * g["lines"] + .5 * g["distance"] * g["lines"] + 3 + 1.0 * (g["sense"] > 0) + 1.0 * (g["second sense"] > 0)
    mass = 60 + g["chamber"] + 1.4 * g["plates"] + 4 * g["ember"] + 2 * g["wheel"] + 1.2 * g["ring"] + 3 * g["turbine"] + 1.3 * g["cells"] + 5 * g["flywheel"]
    if r["move"]:
        more = moves.size(g)
        blocks, mass = blocks - 8 + more[0], mass - 16 + more[1]
    elif r["nav"]:
        blocks, mass = blocks - 6 + 2 * g["drive"] + 1.5 * g["rudder"], mass - 10 + 3 * g["drive"] + 3.5 * g["rudder"]
    return blocks, mass + .5 * g["cooling"] + 1.5 * g["tank"] + 1.5 * g["lines"] + g["feet"]


TRIPS = {  # blocks, share in danger, how often you must slow down or turn hard, how the vortex runs
    "middle": (9000, .30, .1, 1.0), "long": (24000, .30, .1, 1.0), "rough": (9000, .85, .2, 1.0), "slack": (9000, .3, .1, .25), "winding": (6000, .3, .6, 1.0)}


def fly(x, trip, seeds, r, step=5.0):
    length, danger, turns, wind = TRIPS[trip]
    count, many = len(x), len(x) * seeds
    x = np.repeat(x, seeds, 0)
    g = genes(x)
    blocks, mass = size(g, r)
    rng = np.random.default_rng(5)
    spread = lambda draw: np.tile(np.stack([draw() for _ in range(seeds)]), (count,) + (1,) * draw().ndim)
    decks = spread(lambda: np.stack([rng.permutation(DECK) for _ in SYSTEMS]))
    places, which, gusts, bends = spread(lambda: rng.random(400)), spread(lambda: rng.integers(0, 8, 400)), spread(lambda: rng.uniform(.5, 1.5, 400)), spread(lambda: rng.random(400))
    table, row, near = np.array(list(DANGERS.values()), float), np.arange(many), np.exp(-g["distance"] / 4)[:, None]
    names = len(SYSTEMS)
    strain, cards = rng.random((1, names)) * .5 * np.ones((many, 1)), np.zeros((many, names), int)
    fault, age, work, known = (np.zeros((many, names)) for _ in range(4))
    settled = np.zeros((many, 2)) + .1
    rise = rising(g, r)
    store = 40.0 * g["cells"]
    load, peak = np.full((many, 3), .6), np.maximum(np.stack([1.4 * g["chamber"], g["plates"], 1.5 * g["ember"], 1.5 * g["wheel"], g["ring"]], 1), .01)
    spare = swung = asked_turn = np.zeros(many)
    full = 40.0 * g["cells"] + r["nav"] * 12.0 * g["flywheel"]
    gone, clock, burnt, jobs, urgent, noise, air = (np.zeros(many) for _ in range(7))
    ran_up, loaded, pushed, turned = np.zeros(many), np.zeros(many), np.zeros((many, 5)), np.zeros((many, 5))
    melt, core = np.zeros(many), np.zeros(many)
    made, dead, on = np.zeros((many, 5)), np.zeros(many, bool), np.ones(many, bool)
    speed, hold = np.full(many, 5.0), g["tank"] * r["tank"] * np.where(r["subs"] > 0, choose(g["store"], 1, .75, .85, 1.7), 1)
    source = np.stack([g[k] for k in SOURCES], 1)
    main = source / np.maximum(source.sum(1), 1)[:, None]
    # which systems a source leans on: fire on chamber and plumbing, plates on power, ember on fins, wheel outside on the drive, ring on wiring and power
    lean = main @ np.array([[1.5, 1.2, 1, .6, .4, 0, 0, 0, 0, 0, 0], [.3, .6, .2, .5, 1.3, 0, 0, 0, 0, .3, 0], [.7, .7, 1.5, 0, .4, 0, 0, 0, 0, 0, .3],
                            [1.6, .2, .1, 0, .3, 1.0, 0, 0, 0, 0, 0], [.4, .3, .3, .1, 1.2, 0, 0, 0, 0, 1.0, 0]])
    lean[:, 5:] += OWN[5:]
    weak_to = main @ np.array([[1, 1, .8, .7, .9, .8], [.8, .8, 1.6, 1.8, 1.2, .5], [.8, .7, 1.7, .3, .4, .4], [1.7, 1.6, .3, .5, .6, .5], [.4, 1.8, 1.5, 1.2, .5, 2.0]])
    while on.any() and clock.max() < length / 5.5:                       # slower than this and the crew gives up
        spot = np.minimum((gone / 150).astype(int), 399)
        spot2 = np.minimum((gone / 300).astype(int), 399)
        bend = bends[row, spot] < turns
        flow = wind * gusts[row, spot]
        hurt = np.array([0, .1, .4, 1.0])[fault.astype(int)]
        hurt[:, 1] /= g["lines"]
        ok = 1 - hurt
        alive = np.repeat((ok[:, 0] * (.6 + .4 * ok[:, 4]))[:, None], 5, 1)
        alive[:, :2] *= ok[:, 1:2]
        alive[:, 2] = np.sqrt(ok[:, 0])                                     # an ember needs nothing to keep going
        dry = burnt >= hold
        alive[:, [0, 1, 4]] *= (~dry)[:, None]
        if r["nav"]:                                                        # what drive and rudder ask for, and how hard each source works for it
            kind_r = g["rudder kind"]
            asked_turn = np.where(bend, g["rudder"] * choose(kind_r, .6, 2.0, 5.5), g["rudder"] * choose(kind_r, .05, .6, 0))
            asked_drive = 5.5 * g["drive"] * np.where(bend, .35, 1)
            if r["move"]:
                wish, lead = moves.ask(g, bend, speed)
                asked_drive, asked_turn = wish[:, :5].sum(1), wish[:, 5:].sum(1)
            asked = asked_turn + asked_drive
            free = peak[:, 2] + peak[:, 3]                                  # an ember and a wheel make what they make
            aim = np.clip((asked * 1.05 + 2 - free) / np.maximum(peak[:, 0] + peak[:, 1] + peak[:, 4], .1), .05, 1)
            before = load.copy()
            tau = follows(g)
            load = load + (aim[:, None] - load) * (1 - np.exp(-step / tau))
            swung = np.abs(load[:, 0] - before[:, 0]) * 10
            settled[:, 1] = np.clip(settled[:, 1] - np.abs(load[:, 2] - before[:, 2]) * .12, .02, 1)     # a ring follows at once, but it loses its tune
            alive[:, 0] *= load[:, 0]
            alive[:, 1] *= load[:, 1]
            alive[:, 4] *= load[:, 2]
        e = run(g, r, flow, alive, settled, speed)
        if r["nav"]:
            e["use"] = e["use"] + .22 * g["chamber"] * g["throttle"] * (1 - load[:, 0]) * (~dry)       # a chamber burns fuel even when it idles
            part = np.stack([load[:, 0], load[:, 1], np.ones(many), np.ones(many), load[:, 2]], 1)
            peak = np.maximum(e["parts"] / np.maximum(part, .05), .01)
        over = np.clip(e["temp"] / (1.25 * r["limit"]) - 1, 0, 1)                # far too hot: a fire stops itself, an ember can't
        melt = np.where((e["temp"] > 1.5 * r["limit"]) & (g["ember"] > 0), melt + step, 0)
        e["power"] = np.maximum(e["power"] * (1 - np.minimum(over * 3, .95)), .01)
        easy = np.where(bend, .45, 1.0)
        # storage fills the gaps: what is made and not needed goes in, and comes out when the engine can't keep up
        want = e["power"]
        got = e["power"] * np.where(bend, .8, 1)
        push = np.clip(store / 60, 0, 1) * np.where((e["power"] < .5 * (made.sum(1) / np.maximum(clock, 1))) | (clock < 120), .5 * g["cells"], 0)
        store_before = store.copy()
        store = np.clip(store - push * step + .05 * e["power"] * step, 0, full)
        got = got + push
        new_speed = np.maximum(30 * (np.maximum(got * (1 - g["shield"]), .01) / mass * 6) ** .6 / (1 + r["drag"] * g["wheel"]) * easy * (.6 + .4 * ok[:, 5]), 1.0)
        pick_up = (.35 + .08 * g["flywheel"]) * (1 - r["lag"] * .09 * g["turbine"]) * np.minimum((115 / mass) ** (2 * r["lag"]), 1.3)
        if r["nav"]:
            made_now = e["power"]
            short = np.maximum(asked - made_now, 0)
            lent = np.minimum(np.minimum(short, g["cells"] * 1.0 + g["flywheel"] * 1.0), store / step)
            spare = np.maximum(made_now - asked, 0)
            kept = np.minimum(np.minimum(spare, g["cells"] * .8 + g["flywheel"] * 1.0), (full - store) / step)
            store = store_before - lent * step + kept * step
            spare = spare - kept
            have = made_now + lent
            turn_got = np.minimum(asked_turn, have)                         # turning comes first
            drive_got = np.minimum(asked_drive, have - turn_got) * (1 - g["shield"])
            flat = 30 * (np.maximum(drive_got, .01) / mass * 6) ** .6 / (1 + r["drag"] * g["wheel"] + .012 * g["rudder"] * (kind_r == 0))
            force = g["rudder"] * choose(kind_r, 1.5, 1.3, 2.6) * np.where(kind_r == 0, np.clip(speed / 20, .1, 1.5) * np.clip(flow, .3, 1.3), 1)
            corner = 22 * np.sqrt(force * turn_got / np.maximum(asked_turn, .01) / (mass / 115) ** 1.5 / (5 if turns < .5 else 8)) * (.5 + .5 * ok[:, 6])
            if r["move"]:
                share = np.concatenate([np.repeat((drive_got / np.maximum(asked_drive, .01))[:, None], 5, 1), np.repeat((turn_got / np.maximum(asked_turn, .01))[:, None], 5, 1)], 1)
                spin_share = e["parts"][:, [0, 2, 3]].sum(1) / np.maximum(e["parts"].sum(1), .01)
                m = moves.move(g, wish * share * moves.feed(g, spin_share, e["temp"]), lead, bend, speed, flow, e["temp"], e["cold"], ran_up, loaded, step)
                ran_up, loaded = m["full"], m["store"]
                store = np.clip(store + m["back"] * step, 0, full)
                flat = 30 * (np.maximum(m["push"], .01) / mass * 6) ** .6 / (1 + r["drag"] * g["wheel"]) / m["drag"]
                corner = 27 * np.sqrt(m["turn"] / (mass / 115) ** 1.5 / (5 if turns < .5 else 8)) * (.5 + .5 * ok[:, 6])
                e["shake"], e["stray"], e["use"] = e["shake"] + m["shake"] * .85 ** g["feet"], e["stray"] + m["stray"], e["use"] + m["fuel"]
                pushed += m["pushes"] * step * on[:, None]
                turned += m["turns"] * step * on[:, None]
            new_speed = np.maximum(np.where(bend, np.minimum(np.maximum(flat, speed), corner), flat) * (.6 + .4 * ok[:, 5]), 1.0)
        speed = speed + (new_speed - speed) * (1 - (1 - np.clip(np.where(bend, .8, pick_up), .03, .95)) ** (step / 5))
        jolt = bend * .35 + .03 * e["shake"] + .5 * (hurt[:, 9] > .3)
        settled[:, 0] = np.clip(settled[:, 0] + step / 90 * rise[0] - bend * .05, .05, 1)
        settled[:, 1] = np.clip(settled[:, 1] + step / 240 * rise[1] - jolt * r["jolt"] * step / 20, .02, 1)
        sees = .55 * ok[:, 7] / (1 + .12 * e["shake"])
        inside = places[row, spot2] < danger * (1 - sees)
        kind = which[row, spot2]
        hit = 2 * (table[kind] @ WEAK.T) * inside[:, None] * np.where(FAST_HURTS[kind] > 0, (speed / 30) ** .8, 1)[:, None]
        hit[:, :5] *= (table[kind] * weak_to).sum(1)[:, None] / np.maximum(table[kind].sum(1), 1)[:, None]
        if r["kinds"]:                                                      # a broad wheel sticks out, a caged one is safe
            hit[:, 0] *= 1 + main[:, 3] * choose(g["wheel kind"], 0, .7, -.7)
        hit = hit / (1 + np.sqrt(e["power"] * g["shield"]) * .45 * ok[:, 8])[:, None]
        hot = np.where((e["temp"] > 0) & (g["pipe"] == 2), 60, r["limit"])      # rubber melts early
        leak = near * (np.outer(e["shake"], WEAK[:, 1]) * .3 + np.outer(np.clip(e["temp"] - 45, 0, 99), WEAK[:, 2]) * .012 + np.outer(e["stray"], WEAK[:, 3]) * .25)
        leak[:, 0] += (e["temp"] / hot) ** 6 * (main[:, 0] + main[:, 2]) + 1.5 * main[:, 1] * (g["fuel"] == 2)
        leak[:, 1] += (e["temp"] / hot) ** 3 + 1.0 * (g["fuel"] == 2) * (main[:, 0] + main[:, 1]) + .4 * (g["pipe"] == 1)      # clay cracks when shaken
        if r["subs"]:                                                       # raised slops about, pressure bursts when hit, bladder melts
            store_kind = g["store"]
            leak[:, 3] += (store_kind == 0) * e["shake"] * .5 + (store_kind == 2) * np.clip(e["cold"] - 30, 0, 60) * .12
            hit[:, 3] *= np.where(store_kind == 1, 2.2, 1)
            leak[:, 0] += (store_kind == 1) * hit[:, 3] * .3
        leak[:, 1] += (g["pipe"] == 1) * e["shake"] * .4 + (g["pump"] == 1) * (g["fuel"] == 2) * 1.0
        if r["nav"]:
            hit[:, 0] *= 1 + main[:, 2]                                     # a knock loosens an ember
            leak[:, 4] += .5 * spare                                        # power nobody wants has to go somewhere
            leak[:, 2] += .3 * spare
            leak[:, 0] += .8 * swung * main[:, 0] * choose(g["chamber kind"], .6, 1.8, .4)
            if r["move"]:
                leak[:, 5] += m["drive"]
                leak[:, 6] += m["helm"]
                sticks = moves.outside(g)
                hit[:, 5] *= 1 + sticks[0]
                hit[:, 6] *= 1 + sticks[1]
            else:
                leak[:, 6] += np.where(kind_r == 2, .22, .1) * asked_turn
        own = lean * (.4 + .6 * (g["throttle"] * (1 + .5 * main[:, 0]))[:, None])
        chain = np.zeros_like(own)
        chain[:, 0] = 20 * (hurt[:, 1] + .6 * hurt[:, 2] + .4 * hurt[:, 3]) * (main[:, 0] + main[:, 2] * .8 + .3 * main[:, 1])
        chain[:, 4] = 20 * (.3 * hurt[:, 0] + .6 * hurt[:, 9])
        chain[:, 10] = 10 * hurt[:, 4]
        strain += (own + leak + hit + chain) * r["strain"] / 1.6 * step * on[:, None]
        new = (strain >= 1) & (fault == 0)
        strain = np.where(strain >= 1, np.where(new, strain - 1, 1), strain)
        card = decks[row[:, None], np.arange(names), cards % 10]
        cards += new
        fault, age, work = np.where(new, card, fault), np.where(new, 0, age + step), np.where(new, 0, work)
        jobs += new.sum(1)
        urgent += (new & (card > 1)).sum(1)
        worse = (fault > 0) & (fault < 3) & (age > np.where(fault == 1, 240, 100))
        urgent += (worse & (fault == 1)).sum(1)
        fault, age = np.where(worse, fault + 1, fault), np.where(worse, 0, age)
        known = np.where(new, 0, known + step)
        if r["subs"]:                                                       # a hum wire is blinded by stray charge, listening is deafened by shaking
            find = SEEN[0]
            for eye in ("sense", "second sense"):
                k = g[eye].astype(int)
                find = np.minimum(find, SEEN[k] * np.where(k == 3, 1 + e["stray"], np.where(k == 4, .6 + e["shake"] * .7, 1))[:, None])
            seen = known >= find * r["hidden"]
        else:
            seen = True
        first = np.argmax((fault * 1000 + age) * ((fault > 0) & seen), 1)
        busy = (fault * seen)[row, first] > 0
        work[row, first] += step * busy
        done = busy & (work[row, first] >= 8 + 14 * fault[row, first])
        fault[row[done], first[done]] = 0
        air = np.where(fault[:, 10] == 3, air + step, 0)
        core += g["ember"] * core_rate(g, r) * step * on
        burnt += (e["use"] - g["ember"] * core_rate(g, r)) * step * on * (1 + .5 * (fault[:, 3] == 2) + 2 * (fault[:, 3] == 3))
        gone += speed * (1 - .5 * hurt[:, 6]) * step * on
        clock += step * on
        made += e["parts"] * step * on[:, None]
        noise += (e["shake"] + .6 * e["stray"] + .02 * np.clip(e["temp"] - 30, 0, 99)) * step * on
        dead |= on & ((air > 90) | (melt > 60) | ((fault > 1).sum(1) >= 5))
        on &= ~dead & (gone < length)
    dead |= on
    fold = lambda v: v.reshape((count, seeds) + v.shape[1:]).mean(1)
    return dict(time=fold(clock), fuel=fold((burnt + core) / np.maximum(gone, 1)) * 1000, jobs=fold(jobs / np.maximum(gone, 1)) * length, urgent=fold(urgent / np.maximum(gone, 1)) * length,
                arrives=fold(~dead), noise=fold(noise / np.maximum(clock, 1)), made=fold(made), pushed=fold(pushed), turned=fold(turned), blocks=blocks[::seeds], mass=mass[::seeds])


GOALS = ["fast", "thrifty", "calm", "tough", "small", "burst", "quiet", "winding", "ready", "hide"]


NEEDS = {"calm": "long", "tough": "rough", "winding": "winding"}


def measure(x, r, seeds=6, goal=None, step=5.0):
    trips = TRIPS if goal is None else {"middle", NEEDS.get(GOALS[goal], "middle")}
    f = {t: fly(x, t if t in trips else "middle", seeds, r, step) if t in trips else None for t in TRIPS}
    f = {t: v or f["middle"] for t, v in f.items()}
    mid, g = f["middle"], genes(x)
    fits = np.where(mid["blocks"] <= r["room"], 1.0, np.maximum(0, .9 - (mid["blocks"] - r["room"]) / 15))
    ok = {t: fits * (.01 + .99 * f[t]["arrives"] ** 2) for t in TRIPS}
    speed = {t: TRIPS[t][0] / np.maximum(f[t]["time"], 1) for t in TRIPS}
    brisk = np.minimum(speed["middle"] / (14 if r["move"] else 12), 1) ** (4 if r["move"] else 2)                        # a silent ship that hardly moves is no use
    n = len(x)
    one = np.ones(n)
    settled = np.ones((n, 2))
    e = run(g, r, one, np.ones((n, 5)), settled, np.full(n, 25.0))
    burst = 30 * ((e["power"] * (1 + (np.minimum(1.6, 1 / g["throttle"]) - 1) * (1 - r["soak"] * choose(g["fins"], .6, 0, .3, .1))) ** (g["chamber"] > 0) + .9 * g["cells"] + 1.6 * g["flywheel"] + r["dump"] * g["ring"] * (choose(g["ring kind"], 1, 1.6, .7) if r["kinds"] else 1)) / mid["mass"] * 6) ** .6
    # ready: power half a minute after a dead stop, standing still
    young = np.clip(np.stack([.3 * rising(g, r)[0], .12 * rising(g, r)[1]], 1), 0, 1)
    alive = np.ones((n, 5))
    alive[:, 0] = np.where(g["fuel"] == 1, .7, np.where(g["fuel"] == 2, .15, .35)) + .2 * (g["cells"] > 2)
    alive[:, :2] *= np.where((g["store"] == 3) & (r["subs"] > 0) & (g["ember"] < 1), .4, 1)[:, None]      # frozen fuel and nothing warm
    start = run(g, r, one, alive, young, np.full(n, 1.0))["power"] + np.minimum(.5 * g["cells"], 5)
    left = .5 * g["ember"] * (choose(g["core kind"], 1, 1.5, .7) if r["kinds"] else 1) + .25 * g["wheel"] + .06 * g["ring"] + .02 * g["cells"]        # what still gives you away with everything switched off
    return np.stack([
        ok["middle"] * speed["middle"], ok["middle"] * brisk * 100 / (mid["fuel"] + 60), ok["long"] * brisk * 100 / (f["long"]["jobs"] + 2 * f["long"]["urgent"] + 3),
        ok["rough"] * (10 + speed["rough"] / 3) / (f["rough"]["urgent"] + 3), ok["middle"] * brisk * 1000 / mid["blocks"], ok["middle"] * burst,
        ok["middle"] * brisk / (mid["noise"] + .25), ok["winding"] * speed["winding"], ok["middle"] * brisk * start, ok["middle"] * brisk * start / (left + 1)], 1)


def family(x, r):
    share = fly(x, "middle", 4, r)["made"]
    share = share / np.maximum(share.sum(1), .01)[:, None]
    out = []
    for s in share:
        order = np.argsort(-s)
        out.append("+".join(FAMILY[i] for i in order if s[i] > .2))
    return out


SEED = 0


def breed(job):
    goal, number, generations, pop, only, start = job
    r, rng = rules(number), np.random.default_rng([SEED, goal, 0 if only is None else only + 1])
    x = tidy(LOW + rng.random((pop, len(NAMES))) * (HIGH - LOW))
    src = [NAMES.index(s) for s in SOURCES]
    pick = rng.integers(0, 5, (pop, 5)) != np.arange(5)
    x[:, src] = np.where(pick & (rng.random((pop, 1)) < .75), 0, x[:, src])   # most start with one or two sources
    away = [i for k, i in enumerate(src) if only is not None and k != only]
    x[:, away] = 0
    hand = by_hand(only) if start is None else np.concatenate([by_hand(), start])
    x[:len(hand)] = hand
    score = lambda x: measure(x, r, goal=goal, step=9.0)[:, goal]
    s = score(x)
    for _ in range(generations):
        mates = [x[(p := rng.integers(0, pop, (pop, 3)))[np.arange(pop), np.argmax(s[p], 1)]] for _ in range(2)]
        kid = np.where(rng.random(x.shape) < .5, *mates)
        kid = tidy(kid + (rng.random(x.shape) < .15) * rng.normal(0, .25, x.shape) * (HIGH - LOW))
        kid[:, src] *= rng.random((pop, 5)) > .04
        kid[:, away] = 0
        t = score(kid)
        both, sb = np.concatenate([x, kid]), np.concatenate([s, t])
        _, once = np.unique(both, axis=0, return_index=True)
        keep = once[np.argsort(-sb[once])][:pop]
        x, s = both[keep], sb[keep]
        while len(x) < pop:
            x, s = np.concatenate([x, x])[:pop], np.concatenate([s, s])[:pop]
    return x[0]


def swap(job):
    """An engine with one method forced on it (and main power from `source`, or shared by two): how near any record does the best one come?"""
    source, second, gene, value, number, best, crowd = job
    if gene and gene in moves.THRUST + moves.TURN:
        return swap_move(job)
    r, rng = rules(number), np.random.default_rng([SEED, 7, source, 9 if second is None else second, NAMES.index(gene) if gene else 0, value])
    src = [NAMES.index(s) for s in SOURCES]

    def force(x):
        if gene:
            x[:, NAMES.index(gene)] = value
        low = np.array([6, 6, 2, 3, 8])
        for k in range(5):
            if k in (source, second):
                x[:, src[k]] = np.maximum(x[:, src[k]], low[k])
            elif second is None:
                x[:, src[k]] = np.where(x[:, src[k]] < low[k], x[:, src[k]], 0)          # a little of another kind is fine
            else:
                x[:, src[k]] = 0
        return x
    pop = 30
    x = force(crowd[rng.integers(0, len(crowd), pop)].copy())
    for _ in range(7):
        s = (measure(x, r, 4, step=9.0) / best).max(1)
        p = rng.integers(0, pop, (2, pop, 3))
        a, b = (x[q[np.arange(pop), np.argmax(s[q], 1)]] for q in p)
        kid = np.where(rng.random(x.shape) < .5, a, b)
        kid = tidy(kid + (rng.random(x.shape) < .15) * rng.normal(0, .22, x.shape) * (HIGH - LOW))
        kid[:4] = x[np.argsort(-s)[:4]]
        x = force(kid)
    s = measure(x, r, 10) / best
    i = np.unravel_index(np.argmax(s), s.shape)
    return s[i], GOALS[i[1]], x[i[0]]


def swap_move(job):
    """One way to push and one way to turn, everything else free."""
    _, turn, push, kinds, number, best, crowd = job
    r, rng = rules(number), np.random.default_rng([SEED, 8, moves.THRUST.index(push), moves.TURN.index(turn), 0 if kinds is None else kinds[0] * 3 + kinds[1] + 1])

    def force(x):
        for group, keep in ((moves.THRUST, push), (moves.TURN, turn)):
            for k in group:
                i = NAMES.index(k)
                x[:, i] = np.maximum(x[:, i], 2) if k == keep else 0
        if kinds:
            x[:, NAMES.index("thrust kind")], x[:, NAMES.index("turn kind")] = kinds
        return x
    pop = 32
    x = force(crowd[rng.integers(0, len(crowd), pop)].copy())
    for _ in range(9):
        s = (measure(x, r, 4, step=9.0) / best).max(1)
        p = rng.integers(0, pop, (2, pop, 3))
        a, b = (x[q[np.arange(pop), np.argmax(s[q], 1)]] for q in p)
        kid = np.where(rng.random(x.shape) < .5, a, b)
        kid = tidy(kid + (rng.random(x.shape) < .15) * rng.normal(0, .22, x.shape) * (HIGH - LOW))
        kid[:4] = x[np.argsort(-s)[:4]]
        x = force(kid)
    s = measure(x, r, 10) / best
    i = np.unravel_index(np.argmax(s), s.shape)
    return s[i], GOALS[i[1]], x[i[0]]


def mixes(number, part):
    x = np.load(f"/tmp/families_{number + 1}_{SEED}.npy")
    best = measure(x, rules(number), 10).max(0)
    if part == "moves":
        jobs = [(None, t, p, None, number, best, x) for p in moves.THRUST for t in moves.TURN]
        with multiprocessing.Pool(4) as pool:
            out = pool.map(swap, jobs, 1)
        print(f"{'':10}" + "".join(f"{t:>16}" for t in moves.TURN))
        for i, p in enumerate(moves.THRUST):
            print(f"{p:10}" + "".join(f"{o[0]:>8.0%} {o[1]:7}" for o in out[5 * i:5 * i + 5]))
        return
    if part == "movekinds":
        jobs = [(None, t, p, (k, k), number, best, x) for p, t in zip(moves.THRUST, ["side vent", "vane", "gyro", "hook", "swivel"]) for k in range(3)]
        with multiprocessing.Pool(4) as pool:
            out = pool.map(swap, jobs, 1)
        for (_, t, p, k, *_), o in zip(jobs, out):
            print(f"{moves.THRUST_KINDS[p][k[0]]} {p} with {moves.TURN_KINDS[t][k[1]]} {t}: {o[0]:.0%} of the {o[1]} record")
        return
    if part == "pairs":
        jobs = [(a, b, None, 0, number, best, x) for a in range(5) for b in range(a + 1, 5)]
    else:
        jobs = [(s, None, k, v, number, best, x) for k in KINDS if k != "second sense" for v in range(len(KINDS[k])) for s in range(5) if k not in OWNER]
        kinds = [(SOURCES.index(o), None, k, v, number, best, x) for k, o in OWNER.items() for v in range(3)]
        half = len(jobs) // 10 * 5
        jobs = kinds if part == "kinds" else jobs[:half] if part == "first" else jobs[half:]
    with multiprocessing.Pool(4) as pool:
        out = pool.map(swap, jobs, 1)
    if part == "pairs":
        for (a, b, *_), (v, goal, row) in zip(jobs, out):
            print(f"{FAMILY[a]:>6} + {FAMILY[b]:6} {v:>5.0%} of the {goal} record: {describe(row)}")
        return
    if part == "kinds":
        for (_, _, k, v, *_), (score, goal, row) in zip(jobs, out):
            print(f"{KINDS[k][v] + ' ' + k:22}{score:>5.0%} of the {goal} record: {describe(row)}")
        return
    print(f"{'':28}" + "".join(f"{f:>16}" for f in FAMILY))
    for i in range(0, len(jobs), 5):
        k, v = jobs[i][2:4]
        print(f"{KINDS[k][v] + ' ' + k:28}" + "".join(f"{o[0]:>8.0%} {o[1]:7}" for o in out[i:i + 5]))


def matters(number):
    """Take the winners, change one method and nothing else: what does it do to the engine?"""
    x = np.load(f"/tmp/families_{number + 1}_{SEED}.npy")[len(GOALS):]
    r = rules(number)
    base = measure(x, r, 12)
    best = base.max(0)
    keep = [int(np.argmax((base[f * len(GOALS):(f + 1) * len(GOALS)] / best).max(1))) + f * len(GOALS) for f in range(5)]
    x, base = x[keep], base[keep] / best
    tests = [(k, v) for k in KINDS if k != "second sense" for v in range(len(KINDS[k]))]
    with multiprocessing.Pool(4) as pool:
        out = pool.starmap(measure, [(np.where(np.arange(len(NAMES)) == NAMES.index(k), v, x), r, 12) for k, v in tests])
    print("each family's best engine with one method changed: the job it loses most on and the job it gains most on, in points of the record")
    print(f"{'':28}" + "".join(f"{f:>28}" for f in FAMILY))
    for (k, v), s in zip(tests, out):
        d = (s / best - base) * 100
        cells = ["-" if k in OWNER and not x[i, NAMES.index(OWNER[k])] else "as it is" if x[i, NAMES.index(k)] == v else f"{d[i].min():.0f} {GOALS[d[i].argmin()]} {d[i].max():+.0f} {GOALS[d[i].argmax()]}" for i in range(5)]
        print(f"{KINDS[k][v] + ' ' + k:28}" + "".join(f"{c:>28}" for c in cells))


BENCH = {"pot chamber": ("V6", {"cooling": 7}), "sealed chamber": ("V8", {"fuel": 0}), "twin chamber": ("V6", {"chamber kind": 2, "cooling": 5}), "thin plates": ("plates", {}), "thick plates": ("plates", {"plate kind": 1}),
         "ember": ("ember", {"turbine": 6}), "wheel": ("wheel", {"cells": 0}), "even ring": ("ring", {"cells": 0, "fins": 1, "cooling": 16}), "tight ring": ("ring", {"cells": 0, "fins": 1, "cooling": 16, "ring kind": 2})}


def bench(r):
    """The same average use, once steady and once swinging between a quarter and full every ten seconds: how much of what is asked arrives, and what it costs."""
    print(f"{'':16}{'steady: arrives':>16}{'fuel per power':>16}{'swinging: arrives':>20}{'fuel per power':>16}{'wasted':>8}{'with six cells: arrives':>25}")
    for name, (base, change) in BENCH.items():
        x = by_hand()[list(HAND).index(base)][None].copy()
        for k, v in change.items():
            x[0, NAMES.index(k)] = v
        g, row = genes(x), []
        for swing, cells in ((0, 0), (1, 0), (1, 6)):
            load, tune, store, got, want, used, waste = np.full((1, 3), .6), .9, 20.0 * cells, 0, 0, 0, 0
            top = run(g, r, np.ones(1), np.ones((1, 5)), np.array([[1.0, .9]]), np.full(1, 22.0))["power"][0]
            for i in range(1200):
                ask = top * (.6 if not swing else 1.0 if i // 20 % 2 else .2)
                new = load + (np.clip(ask / top, .05, 1) - load) * (1 - np.exp(-.5 / follows(g)))
                tune = np.clip(tune + .5 / 240 * rising(g, r)[1][0] - abs(new[0, 2] - load[0, 2]) * .12, .02, 1)
                load = new
                alive = np.array([[load[0, 0], load[0, 1], 1, 1, load[0, 2]]])
                e = run(g, r, np.ones(1), alive, np.array([[1.0, tune]]), np.full(1, 22.0))
                give = min(max(ask - e["power"][0], 0), cells, store / .5)
                keep = min(max(e["power"][0] - ask, 0), .8 * cells, (40 * cells - store) / .5)
                store += (keep - give) * .5
                got, want = got + min(e["power"][0] + give, ask), want + ask
                waste += max(e["power"][0] - ask - keep, 0)
                used += e["use"][0] + .22 * g["chamber"][0] * g["throttle"][0] * (1 - load[0, 0])
            row += [got / want, used / got, waste / want]
        print(f"{name:16}{row[0]:>16.0%}{row[1]:>16.2f}{row[3]:>20.0%}{row[4]:>16.2f}{row[5]:>8.0%}{row[6]:>25.0%}")


def seeded(job):
    global SEED
    SEED = job[0]
    return breed(job[1:])


def overlap(first, second, numbers):
    """Longer searches for two jobs only: how good is the best engine for one at the other? Low is good."""
    a, b = GOALS.index(first), GOALS.index(second)
    jobs = [(seed, g, n - 1, 16, 48, None, by_hand()) for n in numbers for g in (a, b) for seed in range(4)]
    with multiprocessing.Pool(4) as pool:
        x = np.stack(pool.map(seeded, jobs, 1))
    for i, n in enumerate(numbers):
        s = measure(x[8 * i:8 * i + 8], rules(n - 1), 30)
        s = s / s.max(0)
        kinds = family(x[8 * i:8 * i + 8], rules(n - 1))
        print(f"round {n}: {first} engines at {second}: " + ", ".join(f"{s[k, a]:.0%}/{s[k, b]:.0%} {kinds[k]}" for k in range(4)))
        print(f"         {second} engines at {first}: " + ", ".join(f"{s[k, b]:.0%}/{s[k, a]:.0%} {kinds[k]}" for k in range(4, 8)))


def ways(x, r, job="middle"):
    """What really pushes and turns these engines."""
    f = fly(x, job, 6, r)
    out = []
    for p, t in zip(f["pushed"], f["turned"]):
        name = lambda v, names: "+".join(f"{names[i]} {v[i] / max(v.sum(), .01):.0%}" for i in np.argsort(-v) if v[i] > .15 * v.sum())
        out.append(name(p, moves.THRUST) + " | " + name(t, moves.TURN))
    return out


def describe(row):
    skip = OWNER
    dead = ("drive", "rudder", "rudder kind")
    out = []
    for k, v in zip(NAMES, row):
        if k in dead:
            continue
        if k in KINDS:
            if not (k in skip and row[NAMES.index(skip[k])] == 0):
                out.append(f"{KINDS[k][int(v)]} {k}")
        elif v:
            out.append(f"{k} {v:.0f}" if GENES[k][2] else f"{k} {v:.2f}")
    return ", ".join(out)


def table(x, names, r):
    e = {t: fly(x, t, 6, r) for t in TRIPS}
    g = genes(x)
    now = run(g, r, np.ones(len(x)), np.ones((len(x), 5)), np.ones((len(x), 2)), np.full(len(x), 25.0))
    print(f"{'':26}{'blocks':>7}{'power':>7}{'temp':>6}{'cold':>6}{'shake':>6}{'stray':>6} |" + "".join(f"{t + ': b/s fuel jobs ok':>28}" for t in TRIPS))
    for i, n in enumerate(names):
        print(f"{n:26}{e['middle']['blocks'][i]:>7.0f}{now['power'][i]:>7.1f}{now['temp'][i]:>6.0f}{now['cold'][i]:>6.0f}{now['shake'][i]:>6.1f}{now['stray'][i]:>6.1f} |" + "".join(
            f"{TRIPS[t][0] / f['time'][i]:>10.0f}{f['fuel'][i]:>6.0f}{f['jobs'][i]:>6.1f}{f['arrives'][i]:>6.0%}" for t, f in e.items()))


if __name__ == "__main__":
    if sys.argv[1:2] == ["hand"]:
        table(by_hand(), HAND, rules(int(sys.argv[2]) - 1 if len(sys.argv) > 2 else len(ROUNDS) - 1))
        sys.exit()
    if sys.argv[1:2] == ["swings"]:
        bench(rules(len(ROUNDS) - 1))
        sys.exit()
    if sys.argv[1:2] == ["overlap"]:                                        # overlap fast winding 7 9
        overlap(sys.argv[2], sys.argv[3], [int(v) for v in sys.argv[4:]])
        sys.exit()
    if sys.argv[1:2] == ["matters"]:
        matters(len(ROUNDS) - 1)
        sys.exit()
    if sys.argv[1:2] == ["mix"]:                                            # mix pairs, mix first, mix second: how well odd combinations do
        SEED = int(sys.argv[3]) if len(sys.argv) > 3 else 0
        mixes(len(ROUNDS) - 1, sys.argv[2])
        sys.exit()
    number = int(sys.argv[1]) - 1 if len(sys.argv) > 1 else len(ROUNDS) - 1
    generations = int(sys.argv[2]) if len(sys.argv) > 2 else 11
    SEED = int(sys.argv[3]) if len(sys.argv) > 3 else 0
    r, G = rules(number), len(GOALS)
    jobs = [(g, number, generations, 36, f, None) for f in range(5) for g in range(G)]
    with multiprocessing.Pool(4) as pool:
        alone = np.stack(pool.map(breed, jobs, 1))
        x = np.stack(pool.map(breed, [(g, number, generations, 56, None, alone[g::G]) for g in range(G)], 1))
    x = np.concatenate([x, alone])
    s = measure(x, r, 10)
    best = s.max(0)
    np.save(f"/tmp/families_{number + 1}_{SEED}.npy", x)
    print(f"Round {number + 1}: {ROUNDS[number][0]}\n{'bred for':9}" + "".join(f"{g:>9}" for g in GOALS) + "   where its power comes from")
    kinds = family(x[:G], r)
    pushes = ways(x[:G], r)
    for i, g in enumerate(GOALS):
        print(f"{g:9}" + "".join(f"{v:>9.0%}" for v in s[i] / best) + "   " + kinds[i] + ("" if not r["move"] else "   " + pushes[i]))
    print("\nbest engine of one family only, for each job")
    for f in range(5):
        block = s[G + f * G:G + (f + 1) * G]
        print(f"{FAMILY[f]:9}" + "".join(f"{v:>9.0%}" for v in np.diag(block) / best))
    for i, g in enumerate(GOALS):
        print(f"{g}: {describe(x[i])}")
