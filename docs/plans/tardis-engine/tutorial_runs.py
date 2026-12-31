#!/usr/bin/env python3
"""The runs behind the engine tutorial: one engine built step by step, then every value pushed too far, then its weak points.

  tutorial_runs.py [OUT.json]   prints what happened and writes the traces the tutorial page draws (about a minute)
"""
import copy
import json
import sys

import one_system as s
from one_system import DT, LIMITS, Engine, climb, cure, remedy, run

WANT = 1.6      # what the tutorial engine is asked for: well under its most, so it runs steadily
CORE = dict(ember=11, boiler=6, steam=9, cooler=22, pipe=13.5, wire=3.5, filter=0.0, damper=0.0, dryer=0.0)
VENT = dict(dump=9)
CARE = dict(filter=0.3, damper=0.5, dryer=0.3)
RING = dict(ring=70, link=5, chill=1.0)
FULL = {**CORE, **VENT, **CARE, **RING, "wire": 7.0}      # the ring needs a second wire: see steps()
KEYS = list(LIMITS)


def follow(e, want, secs, every=1.0, hit=None, crew=None):
    """want: number or function of time. hit: (second, function). crew: seconds from a red gauge to its cure, or None.
    Gives samples [t, power, spin, pressure, loud, {part value: percent of its limit}] and what happened when"""
    out, notes, given, seen = [], [], set(), {}
    n = max(1, round(every / DT))
    for i in range(int(secs / DT)):
        t = i * DT
        if hit and abs(t - hit[0]) < DT / 2:
            hit[1](e)
        w = want(t) if callable(want) else want
        e.step(w)
        red = [k for k, v in e.stress.items() if v > s.WARN]
        for k in red:
            if k not in seen:
                seen[k] = t
                notes.append([round(t, 1), "red", *k])
            r = remedy(k)
            if crew is not None and r not in given and t - seen[k] >= crew:
                given.add(r)
                cure(e, r)
                notes.append([round(t, 1), "cure", r])
        if i % n == 0 or e.broken:
            out.append([round(t, 1), round(e.made, 2), round(e.spin, 2), round(e.press, 2), {k: round(v, 2) for k, v in e.loud.items()},
                        {" ".join(k): round(100 * v) for k, v in e.stress.items()}])
        if e.broken:
            notes.append([round(t, 1), "broke", *e.cause, LIMITS[e.cause][2]])
            break
    return out, notes


def ready(parts, power=WANT, secs=100):
    e, _ = run(parts, climb(power, secs))
    assert not e.broken, (parts, e.broken)
    return e


# --- one engine, one part at a time ---
def steps():
    got = {}
    sealed = Engine(**{**CORE, "steam": 0.0, "cooler": 0.5})
    sealed.p["steam"], sealed.pipe, sealed.press = 0.0, 13.5, 0.4
    sealed.hands["cover"] = 1.0
    got["sealed: ember and link, nothing takes the vapour"] = follow(sealed, 0, 120)
    for name, change in (("no cooler, only the bare pipe", dict(cooler=0.5)), ("one cooler panel", dict(cooler=5.5)), ("four cooler panels", {})):
        got[name] = follow(Engine(**{**CORE, **change}), lambda t: min(WANT, WANT * t / 120), 240)
    gone = lambda t: WANT if t < 20 else 0.05
    got["nobody wants the power, no vent"] = follow(ready(CORE), gone, 120)
    got["nobody wants the power, with a vent"] = follow(ready({**CORE, **VENT}), gone, 120)
    pull = lambda t: 3.8 if 20 <= t < 32 else WANT
    got["a hard pull, no ring"] = follow(ready({**CORE, **VENT, **CARE}), pull, 90)
    got["a hard pull, with a ring"] = follow(ready({**FULL, "wire": 3.5}), pull, 90)
    got["a hard pull, with a ring and a second wire"] = follow(ready(FULL), pull, 90)
    for name, care in (("without care parts", dict(filter=0.0, damper=0.0, dryer=0.0)), ("with care parts", {})):
        base = {**CORE, **VENT, **CARE, **care}
        got["dirty ember, " + name] = follow(ready(base), WANT, 180, hit=(10, lambda e: setattr(e, "dirt", 0.05)))
        got["bent shaft, " + name] = follow(ready(base), WANT, 180, hit=(10, lambda e: setattr(e, "bent", 0.35)))
    return got


# --- the ten values, each pushed too far on the finished engine ---
TROUBLE = dict(
    heat=("Cooler panels torn off", dict(fins=0.12), 1),
    pressure=("Nobody wants the power, and the vent is jammed shut", dict(), 0.03),
    spin=("Nobody wants the power, and the vapour valve sticks open", dict(stuck=True), 0.03),
    charge=("A short circuit pulls on the wire", dict(short=7.0), 1),
    erosion=("The vapour pipe is squashed", dict(worn_pipe=0.3), 1),
    corrosion=("Dirty mercury in the link", dict(acid=0.025), 1),
    gunk=("Dirty ember", dict(dirt=0.09), 1),
    shaking=("The shaft is bent", dict(bent=0.75), 1),
    damp=("A leak fills the room with mercury mist", dict(wet=0.09), 1),
    shock=("Cold mercury pumped into a hot link", dict(cold_water=1.4), 1),
)


def others():
    """parts the finished engine doesn't have, or that fail in a second way"""
    got = {}
    dry = dict(wheel=1.5, plates=2.5, flywheel=5, brake=3, wire=7)
    e, _ = run(dry, climb(WANT, 60))
    got["plates drown"] = follow(e, WANT, 180, hit=(10, lambda e: setattr(e, "wet", 0.12)))
    got["ring goes warm"] = follow(ready(FULL), WANT, 180, hit=(10, lambda e: setattr(e, "chiller", 0.0)))
    e = ready({**FULL, "ring": 14})
    got["small ring lets go"] = follow(e, lambda t: 3.2 if 10 <= t < 22 else WANT, 120)
    gas = dict(burner=16, gas=16, wire=7, squeeze=1.2)
    e = ready(gas)
    got["burner knocks"] = follow(e, WANT, 120, hit=(10, lambda e: e.p.update(fuel="bright", squeeze=2.0)))
    return got


def troubles():
    got, base = {}, ready(FULL)
    norings = {k: v for k, v in FULL.items() if k not in RING}
    for value, (what, change, want) in TROUBLE.items():
        for crew in (None, 3) + ((0,) if value in ("pressure", "spin", "shock") else ()):
            e = copy.deepcopy(base if value not in ("pressure", "spin") else ready(norings))
            if value == "pressure":
                e.p["dump"] = 0.0
            hit = (10, lambda e, c=change: [setattr(e, k, v) for k, v in c.items()])
            got[value, crew] = follow(e, lambda t, w=want: WANT if t < 10 else WANT * w, 180, hit=hit, crew=crew)
    return got


# --- weak points: the same engine with one part a different size ---
def weak():
    rows = {}
    for part, sizes in dict(ember=(5.5, 8.25, 11, 16.5, 22), boiler=(2, 4, 6, 8, 12), steam=(3, 6, 9, 12, 18), cooler=(5.5, 11, 16.5, 22, 33), pipe=(3.4, 4.5, 6.75, 13.5, 20),
                            wire=(1.4, 1.75, 2.6, 3.5, 7), dump=(0, 2.25, 4.5, 9, 18), ring=(0, 14, 35, 70, 140)).items():
        rows[part] = []
        for size in sizes:
            p = {**FULL, part: size}
            if part == "ring" and not size:
                p["link"] = 0
            e, out = Engine(**p), []
            peak = {}
            for secs, want in climb(WANT, 100) + [(12, 3.2), (60, WANT), (90, 0.05)]:
                for _ in range(int(secs / DT)):
                    e.step(want)
                    out.append(e.made / want)
                    if not e.broken:
                        for k, v in e.stress.items():
                            peak[k] = max(peak.get(k, 0), v)
                if e.broken:
                    break
            held = sum(out[int(300 / DT):int(320 / DT)]) / (20 / DT)
            pull = sum(out[int(325 / DT):int(337 / DT)]) / (12 / DT) if len(out) > int(337 / DT) else 0
            top = sorted(peak.items(), key=lambda x: -x[1])[:3]
            t = len(out) * DT if e.broken else 0
            when = "" if not e.broken else "warming up" if t <= 325 else "hard pull" if t <= 337 else "after the pull" if t <= 397 else "load gone"
            rows[part].append(dict(size=size, broke=e.broken or "", when=when, held=round(held, 2), pull=round(pull, 2), top=[[*k, round(100 * v)] for k, v in top]))
    return rows


if __name__ == "__main__":
    a, b, c, d = {k: v for k, v in steps().items()}, troubles(), weak(), others()
    healthy = {" ".join(k): round(100 * v) for k, v in ready(FULL).stress.items()}
    for k, (o, n) in a.items():
        print(k, "|", len(o), "samples, end power", o[-1][1], "|", n)
    print("healthy", healthy)
    for k, (o, n) in b.items():
        print(k, "|", n)
    for k, (o, n) in d.items():
        print(k, "| end power", o[-1][1], n)
    for k, r in c.items():
        for x in r:
            print(k, x)
    if len(sys.argv) > 1:
        names = [" ".join(k) for k in KEYS]

        def pack(x):
            out, notes = x
            return dict(t=[o[0] for o in out], power=[o[1] for o in out], sound=[o[4]["sound"] for o in out],
                        v={n: [o[5][n] for o in out] for n in names if n in out[-1][5]}, notes=notes)
        json.dump(dict(steps={k: pack(v) for k, v in a.items()}, others={k: pack(v) for k, v in d.items()},
                       troubles={v: dict(what=w[0], runs={{None: "alone", 3: "hand", 0: "wired"}[k[1]]: pack(x) for k, x in b.items() if k[0] == v}) for v, w in TROUBLE.items()},
                       weak=c, healthy=healthy), open(sys.argv[1], "w"), separators=(",", ":"))
