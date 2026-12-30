#!/usr/bin/env python3
"""The price of plates (one_system.py): fuel seeps in slowly, so a sudden pull starves them and kills patches; pushed hard they get thirsty;
they need refined fuel.

  plates_test.py story          one plate engine with a hungry pusher that stops and starts, changed one thing at a time
  plates_test.py before a.json …  the same count, if the plates had no price
  plates_test.py good a.json …  how many really good engines are there? From pools saved by: whole_ship.py search 0 cold keep a.json
"""
import json
import pathlib
import sys
from collections import Counter
from multiprocessing import Pool

import whole_ship as w

NAME = "plates alone"
WAYS = [("as it is", {}, "coil/heavy", {}), ("fly straight instead", {}, "coil/heavy", dict(route="straight")), ("half as many plates again", dict(plates=4.5), "coil/heavy", {}), ("twice the plates", dict(plates=6), "coil/heavy", {}),
        ("flywheel four times as heavy", dict(flywheel=20), "coil/heavy", {}), ("small ring", dict(ring=40, link=3), "coil/heavy", {}), ("big ring", dict(ring=100, link=5), "coil/heavy", {}),
        ("small burner beside it", dict(burner=5, gas=5), "coil/heavy", {}), ("small wheel beside it", dict(wheel=.6), "coil/heavy", {}), ("stronger dryer", dict(dryer=.8), "coil/heavy", {}),
        ("the pilot opens up over 40 s", {}, "coil/heavy", dict(ramp=.025)), ("a screw instead", {}, "screw/heavy", {}), ("a thrifty coil", {}, "coil/thrifty", {}), ("a kicker", {}, "kicker/heavy", {})]


def one(a):
    name, change, pusher, how = a
    how = {"route": "stop and go", **how}
    o = w.flight(NAME, pusher, "hook/thrifty", how.pop("route"), 1.0, change=change, **how)
    return name, f"{o['time']} s, fuel {o['fuel']:.0f}, dead plates {o['scar']:.0%}, sound {o['sound']:.1f}, blocks {o['blocks']:.0f}" if o["done"] else f"{o['why']} after {o['time']} s"


def good(*paths):
    crowns, near = {g: Counter() for g in [*w.GOALS, "all-round"]}, {}
    for path in paths:
        known = {tuple(x): o for x, o in json.loads(pathlib.Path(path).read_text())}
        for r in w.ROUTES:
            ok = [x for x, o in known.items() if x[3] == r and o["done"] and o["blocks"] <= w.ROOM]
            for g, f in w.GOALS.items():
                crowns[g][min(ok, key=lambda x: f(known[x]))[0]] += 1
            every, best = w.allround(known, r, w.ROOM), {}
            for x, p in every:
                best.setdefault(x[0], min(p.values()))
            crowns["all-round"][every[0][0][0]] += 1
            for e in w.ENGINES:
                near.setdefault(e, []).append(best.get(e, 0) / max(best.values()))
    for g, c in crowns.items():
        print(f"{g:10s}" + ", ".join(f"{e} {n}" for e, n in c.most_common()))
    print("best all-round ship of each engine, compared with the best of all (each route, each pool)")
    for e, v in near.items():
        print(f"  {e:22s}" + "".join(f"{x:6.0%}" for x in v) + f"   average {sum(v) / len(v):.0%}")


def free(ship):
    """the same ship with plates as they were before"""
    w.one.SEEP, w.one.SCAR, w.one.THIRST, w.one.REFINED, w.one.SOOTY = .05, 1e9, .1, 1.0, 0.0
    o = w.flight(*ship)
    if o["done"]:
        secs, fuel = w.COLD[ship[0]]
        o.update(time=o["time"] + secs, fuel=o["fuel"] + fuel / 2.2)
    return ship, o


def before(*paths):
    """the same pools, with only the plate ships flown again without the price"""
    out = []
    for path in paths:
        rows = {tuple(x): o for x, o in json.loads(pathlib.Path(path).read_text())}
        with Pool(4) as pool:
            rows.update(pool.map(free, [x for x, o in rows.items() if "plates" in x[0] and o["done"]], chunksize=4))
        out.append(path + ".before")
        pathlib.Path(out[-1]).write_text(json.dumps([[x, o] for x, o in rows.items()], default=float))
    good(*out)


if __name__ == "__main__":
    if sys.argv[1:2] == ["good"]:
        good(*sys.argv[2:])
    elif sys.argv[1:2] == ["before"]:
        before(*sys.argv[2:])
    else:
        with Pool(4) as pool:
            for name, text in pool.imap(one, WAYS):
                print(f"{name:34s}{text}", flush=True)
