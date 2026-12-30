#!/usr/bin/env python3
"""Calm stretches of vortex: what they do to every ship. A suggestion, to give the wheel with plates a price.

A calm is a place, so it reaches everything that touches the vortex: the wheel gets less spin, and every pusher has less to push against
(moves_deep.py had that already, as "weak flow"). The wheel also holds the ship back less.

First save two pools of ships: whole_ship.py search 0 keep /tmp/k0.json, and the same with 1 and k1.json. Every start is a cold one here.

  calm_test.py who /tmp/k0.json /tmp/k1.json   the best ships of each pool, flown again through each kind of trip (about 2 minutes a kind)
  calm_test.py width                           how wide a calm each wheel ship can cross
  calm_test.py split                           the best wheel ships with and without their wheel
  calm_test.py one                             one wheel ship in a wide calm, changed one thing at a time
"""
import json
import pathlib
import sys
from collections import Counter
from multiprocessing import Pool

import whole_ship as w


def flown(a):
    ship, vortex, longer = a
    o = w.flight(*ship, vortex=vortex, longer=longer)
    if o["done"]:
        secs, fuel = w.COLD[ship[0]]
        o.update(time=o["time"] + secs, fuel=o["fuel"] + fuel)
    return ship, o


def pool_of(path, each=8):
    """the ships of a saved search that are near the top at something, for every engine, so no kind is left out"""
    known = {tuple(x): o for x, o in json.loads(pathlib.Path(path).read_text())}
    ok = {x: o for x, o in known.items() if o["done"] and o["blocks"] <= w.ROOM}
    keep = set()
    for r in w.ROUTES:
        for e in w.ENGINES:
            here = [x for x in ok if x[3] == r and x[0] == e]
            for g in w.GOALS.values():
                keep.update(sorted(here, key=lambda x: g(ok[x]))[:each // 2])
        keep.update(x for x, _ in w.allround(ok, r, w.ROOM)[:each])
    return sorted(keep)


def who(*paths):
    for kind in w.CALM:
        crowns = {g: Counter() for g in [*w.GOALS, "all-round"]}
        lines = []
        for path in paths:
            with Pool(4) as pool:
                known = dict(pool.map(flown, [(x, kind, 1.0) for x in pool_of(path)], chunksize=2))
            for r in w.ROUTES:
                ok = [x for x, o in known.items() if x[3] == r and o["done"] and o["blocks"] <= w.ROOM]
                for g, f in w.GOALS.items():
                    crowns[g][min(ok, key=lambda x: f(known[x]))[0]] += 1
                every = w.allround(known, r, w.ROOM)
                crowns["all-round"][every[0][0][0]] += 1
                best = {}
                for x, p in every:
                    best.setdefault(x[0], min(p.values()))
                lines.append(f"    {r:13s}" + ", ".join(f"{e} {v:.0%}" for e, v in sorted(best.items(), key=lambda z: -z[1])))
        print(f"\n{kind}: " + "; ".join(f"{g}: " + ", ".join(f"{e} {n}" for e, n in c.most_common()) for g, c in crowns.items()))
        print("  how close each engine's best all-round ship gets to every record\n" + "\n".join(lines), flush=True)


BASE = dict(wheel=1.2, plates=0.0)
CHANGES = [("no calm on the way", {}, "even", 1), ("wide calm", {}, 0, 1), ("shorter calm (3 tenths of the way)", {}, "one calm", 1), ("three narrow calms", {}, "three calms", 1), ("go round, a third longer", {}, "even", 1.33),
           ("bigger wheel", dict(wheel=2), 0, 1), ("steeper blades", dict(angle=.8), 0, 1), ("slower gear", dict(gear=.6), 0, 1), ("steeper blades and slower gear", dict(angle=.8, gear=.6), 0, 1), ("flywheel four times as heavy", dict(flywheel=20), 0, 1),
           ("ring to store power in", dict(ring=70, link=4), 0, 1), ("ring twice as big", dict(ring=140, link=4), 0, 1), ("a few plates", dict(plates=.4), 0, 1), ("more plates", dict(plates=1.5), 0, 1),
           ("small burner beside it", dict(burner=5, gas=5), 0, 1), ("small ember with a boiler beside it", dict(ember=6, boiler=4, steam=5, cooler=14, dump=8), 0, 1)]


def stuck(a):
    name, change, kind, longer, pusher = a
    log = []
    o = w.flight("wheel + plates", pusher, "vane/thrifty", "straight", 1.0, change={**BASE, **change}, vortex=kind or "wide calm", longer=longer, log=log, most=900)
    gone = sum(x[6] for x in log) / (4500 * longer)
    return name, pusher, f"arrives in {o['time']} s, fuel {o['fuel']:.0f}, sound {o['sound']:.1f}, blocks {o['blocks']:.0f}" if o["done"] else f"{'STRANDED' if o['why'] == 'too slow' else o['why']} {gone:.0%} of the way, speed {log[-1][6]:.1f}, spin {log[-1][4]:.2f}"


def one():
    jobs = [(*c, "screw/heavy") for c in CHANGES] + [("another pusher", {}, 0, 1, p) for p in ("vent/fast", "coil/thrifty", "sail/heavy", "kicker/lasting", "screw/thrifty")]
    with Pool(4) as pool:
        for name, pusher, text in pool.imap(stuck, jobs):
            print(f"{name:38s}{pusher:16s}{text}", flush=True)


def widest(a):
    """the widest calm this ship gets out of, as a share of the trip. It starts after a fifth of the way"""
    name, change = a
    out = 0.0
    for wide in range(1, 16):
        w.CALM["probe"] = [(.2, 1.0), (.05 * wide, .35), (max(.8 - .05 * wide, 1e-6), 1.0)]
        o = w.flight("wheel + plates", "screw/heavy", "vane/thrifty", "straight", 1.0, change={**BASE, **change}, vortex="probe", most=900)
        if not o["done"]:
            return name, out
        out = .05 * wide
    return name, out


def width():
    ways = [("only a wheel", {}), ("bigger wheel", dict(wheel=2)), ("smaller wheel", dict(wheel=.8)), ("flywheel four times as heavy", dict(flywheel=20)), ("ring to store power in", dict(ring=70, link=4)), ("ring twice as big", dict(ring=140, link=4)),
            ("a tenth of the plates", dict(plates=.12)), ("a few plates", dict(plates=.4))]
    with Pool(4) as pool:
        for name, wide in pool.imap(widest, ways):
            print(f"{name:34s}gets out of a calm of {wide:.0%} of the trip, not one step wider" if wide < .75 else f"{name:34s}gets out of any calm tried", flush=True)


def split():
    """is it the wheel or the plates? The five best ships, with and without the wheel, warm"""
    ships = [("straight", "screw/fast", "hook/thrifty"), ("winding", "screw/heavy", "vane/steady"), ("zigzag", "screw/fast", "vane/thrifty"), ("stop and go", "screw/heavy", "sidevent/thrifty"), ("hide and run", "screw/heavy", "hook/thrifty")]
    for r, p, t in ships:
        for kind in ("even", "one calm"):
            for name, change in (("wheel and plates", {}), ("plates alone", dict(wheel=0))):
                o = w.flight("wheel + plates", p, t, r, .7, vortex=kind, change=change)
                print(f"{r:13s}{kind:10s}{name:18s}{o['time']} s, fuel {o['fuel']:.0f}, sound {o['sound']:.1f}, wear {o['wear']:.2f}")


if __name__ == "__main__":
    if sys.argv[1:2] == ["who"]:
        who(*sys.argv[2:])
    elif sys.argv[1:2] == ["width"]:
        width()
    elif sys.argv[1:2] == ["split"]:
        split()
    else:
        one()
