"""Does one way of making power turn into very different machines, the way one cannon system does in From the Depths? See ../tardis-engine-layers.md.

A machine is a row of layers. Each layer is a square of blocks, `width` across, of one material. What a layer does depends on its neighbours and on what
reaches it, so order matters. You choose the layers, the width, how many rows share the work, the fuel, how hard it runs and its beat.
Breeds each of the five types for nine jobs, then asks how different the winners are. All numbers are invented: only comparisons mean anything.
Run: python3 layers_test.py [breed | widths | order | use] [seed], or without <seed> <type>        under a minute each on four cores
"""
import multiprocessing
import sys

import numpy as np

SLOTS, ROOM = 10, 200                                                 # layers in a row at most, blocks in a big engine
LAYERS = {
    "chamber": ["-", "inlet", "squeeze", "burn", "stir", "blades", "return", "jacket", "flywheel"],
    "plates": ["-", "thin", "thick", "gap", "fin", "filter", "soak", "warmer"],
    "ember": ["-", "ore", "cover", "mirror", "pipe", "boiler", "wick", "shutter", "hot mass"],
    "wheel": ["-", "steep", "flat", "still vane", "funnel", "rim", "cage", "magnet"],
    "ring": ["-", "coil", "cold", "pusher", "tap", "damper", "knot"],
}
TYPES = list(LAYERS)
TRIES = 2
FUELS = ["plain", "bright", "thick", "cool"]
# most power in a big room, most in a tiny one, least fuel, quietest, follows swings, biggest burst, coolest, rough ride on bad fuel, slow ship in still vortex
JOBS = ["power", "tiny", "thrifty", "quiet", "nimble", "burst", "cool", "rough", "still"]
OTHER = ["width", "rows", "fuel", "push", "beat"]                     # genes after the layers
LOW, HIGH = np.array([1, 1, 0, .3, 0.]), np.array([5, 6, 3, 1.5, 1.])


def pick(i, *v):
    return np.array(v, float)[i.astype(int)]


def chamber(s, w, n, fuel, push, beat, flow, thick):
    """Gas runs front to back. Pressure, warmth and stirring decide how well a burn layer burns; blades take what heat and pressure is there."""
    m = len(w)
    raw, hot, press, spin, stir, burnt, taken, wave = (np.zeros(m) for _ in range(8))
    stir, press, warm = stir + 1, press + 1 + .5 * beat, .05 + .55 * (s == 6).sum(1)       # a return layer brings the hot gas back to warm the front
    for i in range(SLOTS):
        k = s[:, i]
        got = (k == 1) * push * 1.1 / press ** .8                          # squeezed gas leaves no room for more
        raw, taken = raw + got, taken + got
        spin, press = spin - (k == 2) * .05 * press * raw, press * np.where(k == 2, 1.7, 1)
        stir = np.where(k == 4, 1.15, stir)                               # burnt gas smothers the next burn, stirring clears it; a wide chamber mixes badly without
        share = np.clip((.02 + .15 * press + .40 * np.minimum(warm + hot * .25, 1)) * stir / np.where(np.cumsum(s == 4, 1)[:, i] > 0, 1, 1 + .22 * (w - 1)) * pick(fuel, 1, 1.35, .75, .75) * np.where(fuel == 2, np.minimum(.5 + warm, 1.1), 1) * (.36 + .23 * w), 0, .96)   # a narrow chamber is over before the fuel has burnt
        fire = (k == 3) * raw * share
        raw, hot, burnt = raw - fire, hot + fire * pick(fuel, 1, 1.35, 1.25, .75), burnt + fire
        wave = np.maximum(wave, fire * press)
        stir = np.where(k == 3, stir * .45, stir)
        take = (k == 5) * np.clip(.10 + .11 * press, 0, .55) * hot
        spin, hot, press = spin + take, hot - take, np.where(k == 5, 1 + (press - 1) * .55, press)
        hot = hot * np.where(k == 7, .93, 1) * np.where(k == 6, .88, 1)
    area = w ** 2 * n
    left = burnt * pick(fuel, 1, 1.35, 1.25, .75) - spin               # heat nobody took
    skin = .25 + .11 * (s > 0).sum(1) / w + .30 * (s == 7).sum(1) * (1 + .3 * w)      # a wide chamber has little skin for its inside
    temp = left / skin * (1 + .12 * w)
    knock = np.clip(temp - .9, 0, 3) * (fuel == 1) * .5
    fly = (s == 8).sum(1)
    shake = (.12 * burnt + .30 * beat * wave + knock) * w ** 1.2 * n ** .35 * .62 ** fly * .8 ** (s == 7).sum(1)
    out = np.maximum(spin, 0) * area * 1.7
    return dict(power=out, use=taken * area * .8, heat=left * area, temp=temp / 1.5, noise=shake * w + .2 * left * w, slow=(1 + 2.2 * w + 3 * fly * w ** .5) * (1 - .4 * beat),
                burst=out * (1 + 3 * beat) + 5 * fly * area ** 1.0 * np.minimum(spin, 1), frail=.12 * (s == 2).sum(1) + .1 * (s == 4).sum(1) + .25 * beat, clog=np.where(fuel == 2, .15, 0) + thick * .15 * (w < 2))


def plates(s, w, n, fuel, push, beat, flow, thick):
    """A sheet works only beside a gap that brings it fuel, and the middle of a wide sheet starves. Many sheets push hard down the wire, wide ones give a lot at once."""
    pad = np.pad(s, ((0, 0), (1, 1)))
    gap = ((pad[:, :-2] == 3) + (pad[:, 2:] == 3)).astype(float)
    cold = ((pad[:, :-2] == 4) + (pad[:, 2:] == 4)).astype(float)
    clean = (np.cumsum(s == 5, 1) > 0)
    dirt = np.maximum(pick(fuel, .25, .45, .95, .1), .75 * thick)[:, None] * np.where(clean, .25, 1)
    gaps, warm = np.maximum((s == 3).sum(1), 1), (s == 7).sum(1)
    reach = np.clip(gap * (1.25 + .5 * beat[:, None]) / (.55 + .22 * w[:, None] * push[:, None] ** .7), 0, 1)
    thin, thk = s == 1, s == 2
    works = thin * reach * np.clip(1 - 1.1 * dirt, .03, 1) * 1.5 + thk * reach * np.clip(1 - .3 * dirt, .1, 1) * .85
    lost = (.12 + .22 * push[:, None]) * np.where(thin, .75, 1.1)                      # pushing them wastes more of the fuel as heat
    hot = works * push[:, None] * lost * 3.4 / (.5 + cold * .9 + .8 / w[:, None])
    works = works * np.clip(1.3 - hot * .55, .1, 1)
    area = w ** 2 * n
    raw = works.sum(1) * push * pick(fuel, 1, 1.35, 1.1, .75) * area * .62
    edge = 1 - .45 / w                                                                 # fuel leaks out round the edges, and a narrow sheet is mostly edge
    sheets = np.maximum((thin | thk).sum(1), .5)
    wire = 1 / (1 + .02 * area * push * 2.2 / sheets * 2)                              # few wide sheets: lots of flow, weak push, hot wires
    power, soak = raw * wire, (s == 6).sum(1)
    use = raw * (1 + lost.mean(1) * 1.2) * .55 / edge * (1 + .5 * beat) + warm * .12 * area
    return dict(power=power, use=use, heat=(works * lost).sum(1) * push * area * .5 + raw * (1 - wire) + warm * .1 * area, temp=hot.max(1) / 1.2, noise=.12 * raw ** .5 + 1.1 * beat * w ** .5 + .1 * (s == 4).sum(1),
                slow=(4 + 5 * w * np.where(thk.sum(1) > thin.sum(1), 1.6, 1)) * .55 ** warm / (1 + 1.5 * soak), burst=power * 1.3 + 7 * soak * area * np.clip(sheets / 5, .2, 1) * wire,
                frail=.055 * thin.sum(1), clog=(works * 0 + dirt * (thin * 1.0)).sum(1) / sheets * .4)


def ember(s, w, n, fuel, push, beat, flow, thick):
    """Ore wakes the ore beside it. A cover between them calms both, a mirror sends the rays back, and a wide pile keeps its rays in. `fuel` is which ore."""
    ore = (s == 1).astype(float)
    keep = 1 - np.exp(-(w / 2.4) ** 1.4)
    wake, free = np.zeros_like(ore), np.zeros_like(ore)                                   # rays sent back by a mirror cost no ore
    clear = np.where(s == 2, .3, np.where(s == 7, 1 - .75 * beat[:, None], np.where(s == 3, .1, 1)))
    for d in (1, 2, 3):
        for side in (-1, 1):
            view = np.ones_like(ore)
            for e in range(1, d):
                view = view * np.where((np.arange(SLOTS) + side * e >= 0) & (np.arange(SLOTS) + side * e < SLOTS), np.roll(clear, -side * e, 1), 0)
            ok = (np.arange(SLOTS) + side * d >= 0) & (np.arange(SLOTS) + side * d < SLOTS)
            there = np.where(ok, np.roll(s, -side * d, 1), 0)
            wake, free = wake + view * ((there == 1) * .6 + (there == 3) * .7) / d, free + view * (there == 3) * .7 / d
    live = ore * (1 + wake * keep[:, None] * 1.3) * pick(fuel, 1, 1.9, 1.3, .55)[:, None] * (.4 + .6 * push[:, None])
    area = w ** 2 * n
    heat, eaten = live.sum(1), (live ** 1.7 / (1 + free)).sum(1) * pick(fuel, .5, .75, .45, .3)
    pipes, boil, wick, mass, shut = ((s == k).sum(1) for k in (4, 5, 6, 8, 7))
    # a layer that takes heat works on what its neighbours give it, a pipe carries heat to the ones further away
    pad = np.pad(live, ((0, 0), (1, 1)))
    near = pad[:, :-2] + pad[:, 2:] + .3 * (pipes > 0)[:, None] * heat[:, None]
    temp = heat / (.7 + .5 * pipes + .55 * boil + .3 * wick + .1 * mass + 1.0 / w)
    boiled = ((s == 5) * np.minimum(near, 1.5)).sum(1) * np.clip((temp - .7) / 1.1, 0, 1) * .42
    wicked = ((s == 6) * np.minimum(near, 1.2)).sum(1) * .13 * np.clip(temp + .3, 0, 1.2)
    got = np.minimum(boiled + wicked, .6 * heat)
    out = got * area
    return dict(power=out, use=eaten * area * .55, heat=(heat - got) * area, temp=temp / 1.9, noise=1.6 * boiled * w ** 1.1 + .35 * (heat - got) * w * .6 ** (s == 2).sum(1), slow=(6 + 5 * w + 7 * mass) / (1 + 1.6 * shut + 1.2 * mass * (shut > 0)) / (1 + .5 * (wick > boil)),
                burst=out * (1 + 1.4 * beat * (shut > 0)) + 5 * mass * area * np.clip(temp, 0, 1) * np.clip(boil, 0, 1), frail=.1 * boil + .12 * shut + .06 * pipes, clog=0 * w)


def wheel(s, w, n, fuel, push, beat, flow, thick):
    """The vortex runs front to back. Blades take from it and leave it twisted; the next blades get little until a still vane straightens it."""
    m = len(w)
    v = flow * 1.12 / (1 + n * w ** 2 / 150)                        # a big front steals the wind from itself
    v, twist, spin, drag = v, np.zeros(m), np.zeros(m), .1 * np.ones(m)
    for i in range(SLOTS):
        k = s[:, i]
        v, drag = v * np.where(k == 4, 1 + .28 * np.exp(-.6 * i), 1), drag + (k == 4) * .5 * flow ** 1.5
        steep, flat = k == 1, k == 2
        bite = steep * .50 * np.clip(1.25 - .45 * v, .15, 1) + flat * np.clip(v - .45, 0, 1.2) * .42
        got = bite * np.clip(1 - twist, 0, 1) * v ** 1.6 * push ** .5 * np.clip(1.35 - .35 * push, .3, 1)
        spin, v, drag = spin + got, v * (1 - .30 * bite), drag + (steep * .22 + flat * .09) * v ** 2
        twist = np.clip(twist + bite * 1.6, 0, 1)
        twist, drag = np.where(k == 3, twist * .15, twist), drag + (k == 3) * .05
        v = np.where(k == 6, v * .9, v)
    rim, cage, magnet, vane = ((s == k).sum(1) for k in (5, 6, 7, 3))
    area = (w - .35) ** 2 * n                                          # the hub in the middle does nothing
    turned = spin * (.2 + .8 * np.clip(magnet * .7 / (.4 + spin / w ** .5), 0, 1))      # small wheels turn fast, so one magnet is enough; wide ones turn slowly
    out = turned * area * 2.0 * (1 - .35 * beat)                                       # beat: let it run free, then grab it
    return dict(power=out, use=drag * area * .30, heat=.12 * out + .12 * magnet * area * .2, temp=.2 + .12 * spin, noise=(1.3 * spin * v * w ** .6 * n ** .4 + .5 * twist * w) * .75 ** vane * .8 ** cage + .3 * beat * rim,
                slow=(5 + 2 * w ** 1.3 + 4 * rim * w) * (1 - .55 * beat * np.clip(rim, 0, 1)), burst=out * 1.2 + 9 * rim * area * beat * np.minimum(spin, 1), frail=np.clip(.10 * w + .05 * (s == 1).sum(1) + .08 * (s == 4).sum(1), 0, .8) * .5 ** cage, clog=0 * w)


def ring(s, w, n, fuel, push, beat, flow, thick):
    """A closed loop: the last layer touches the first. Pushers spread evenly push in step. Taps spread evenly give a smooth flow, bunched ones a slam."""
    turn = np.exp(2j * np.pi * np.arange(SLOTS)[None] / SLOTS)
    # the loop is as long as the layers used, so empty slots close up
    used = (s > 0).sum(1)
    place = np.where(s > 0, np.cumsum(s > 0, 1) - 1, 0) / np.maximum(used, 1)[:, None]
    turn = np.exp(2j * np.pi * place)
    count = lambda k: (s == k).sum(1).astype(float)
    even = lambda k: 1 - np.abs(((s == k) * turn).sum(1)) / np.maximum(count(k), 1)
    coil, cold, puts, taps, damp, knot = (count(k) for k in range(1, 7))
    loop = [np.roll(s, d, 1) for d in (1, -1)]
    chilled = ((s == 1) * np.clip(.35 + .5 * (loop[0] == 2) + .5 * (loop[1] == 2), 0, 1)).sum(1)      # a coil hums well only beside a cold layer
    clean = np.where(puts == 1, .55, .25 + .75 * even(3))
    bunch = np.where(taps <= 1, .8, 1 - even(4))
    area = w ** 2 * n
    fill = puts * clean * push * pick(fuel, 1, 1.5, .6, .9) * .8
    leak = .08 + .05 * damp + .5 / w + .12 * push
    hum = np.minimum(fill / leak * .35, 1.15 * chilled * (1 + .5 * knot)) * (used > 4)
    draw = np.clip(.16 * taps, 0, .6)
    out = hum * draw * (1 - .3 * beat) * area * 2.4 * (coil > 0)
    stray = hum * w ** .8 * np.where(n % 2 == 0, .35, 1) * n ** .3 * (.35 + .5 * push) * .7 ** damp * (1 + .5 * bunch)
    return dict(power=out, use=(puts * push * .30 + .04 * hum) * area * pick(fuel, 1, 1.4, .8, .8) + .05 * cold * area, heat=(hum * leak + (coil - chilled) * .5 + .12 * cold) * area * .7, temp=.25 + .5 * (coil - chilled) / np.maximum(coil, 1) * hum * .4 + .3 * push, noise=1.5 * stray,
                slow=(2 + 3.5 * w * (1 + knot)) / (.5 + taps * even(4)) * 1.4, burst=out + hum * coil * area * 1.1 * (.25 + .75 * bunch) * (.3 + .7 * beat) * (taps > 0) * (1 + .6 * knot), frail=np.clip(.55 - .17 * damp + .05 * hum + .1 * knot, .05, .9), clog=np.where(fuel == 2, .1, 0) + .1 * thick)


MODEL = dict(chamber=chamber, plates=plates, ember=ember, wheel=wheel, ring=ring)


def tidy(x, kind):
    x = x.copy()
    x[:, :SLOTS] = np.clip(np.round(x[:, :SLOTS]), 0, len(LAYERS[kind]) - 1)
    x[:, SLOTS:] = np.clip(x[:, SLOTS:], LOW, HIGH)
    x[:, SLOTS:SLOTS + 3] = np.round(x[:, SLOTS:SLOTS + 3])
    order = np.argsort(x[:, :SLOTS] == 0, 1, kind="stable")           # empty places close up
    x[:, :SLOTS] = np.take_along_axis(x[:, :SLOTS], order, 1)
    return x


def look(x, kind, flow=1.0, thick=0.0):
    s = x[:, :SLOTS].astype(int)
    out = MODEL[kind](s, *(x[:, SLOTS + i] for i in range(5)), flow, thick)
    used, w, n = (s > 0).sum(1), x[:, SLOTS], x[:, SLOTS + 1]
    out["use"] = out["use"] * (pick(x[:, SLOTS + 2], 1, 1.6, .7, .8) if kind in ("chamber", "plates", "ring") else 1)   # bright fuel takes more raw to make
    out["blocks"] = n * (w ** 2 * used + 4) + 2                       # every row needs its own feed and take-off
    over = np.clip(out["temp"] - 1, 0, 5)                             # past its limit it cooks itself
    out["power"], out["burst"] = (np.maximum(out[k], 1e-6) / (1 + 2 * over ** 2 + over) for k in ("power", "burst"))
    out["wear"] = .2 + over * 2 + .4 * np.clip(x[:, SLOTS + 3] - 1, 0, 1)
    return out


def score(x, kind, job):
    calm = look(x, kind)
    p, room = calm["power"], np.clip(1.5 - calm["blocks"] / (22 if job == "tiny" else ROOM) * .5, 0, 1) ** (3 if job == "tiny" else 2) * (calm["blocks"] < (22 if job == "tiny" else ROOM) * 1.001)
    enough = np.clip(p / 5.0, 0, 1) ** 1.5                            # the ship has to fly
    keep = 1 / (1 + .5 * calm["wear"])
    if job in ("power", "tiny"):
        return p * room * keep
    if job == "thrifty":
        return p / (calm["use"] + .25) * enough * room * keep
    if job == "quiet":
        return enough * room * keep / (.4 + calm["noise"])
    if job == "nimble":
        return enough * room * keep * p ** .3 / (2 + calm["slow"])
    if job == "burst":
        return calm["burst"] * room * keep * enough
    if job == "cool":
        return enough * room * keep * p / (calm["heat"] + .3 * p + .5)
    if job == "rough":
        bad = look(x, kind, .8, 1.0)
        return np.minimum(bad["power"], 14) * np.clip(1 - 1.1 * bad["frail"] - bad["clog"], .02, 1) * room * keep
    slow = look(x, kind, .55, 0)
    return np.minimum(slow["power"], 8) / (slow["use"] + 1.0) ** .5 * room * keep


def breed(args):
    kind, job, seed, banned = args
    return max((once(kind, job, seed + 1000 * i, banned) for i in range(TRIES)), key=lambda got: got[1])


def once(kind, job, seed, banned):
    rng, top = np.random.default_rng(seed * 101 + 7 * TYPES.index(kind) + JOBS.index(job)), len(LAYERS[kind])
    def fix(x):
        x = tidy(x, kind)
        for b in banned:
            x[:, :SLOTS] = np.where(x[:, :SLOTS] == b, 0, x[:, :SLOTS])
        return tidy(x, kind)
    x = fix(np.concatenate([rng.integers(0, top, (3000, SLOTS)) * (np.arange(SLOTS) < rng.integers(2, SLOTS + 1, (3000, 1))), rng.uniform(LOW, HIGH, (3000, 5))], 1))
    for g in range(70):
        v = score(x, kind, job)
        best = x[np.argsort(-v)[:250]]
        a, b = best[rng.integers(0, 250, 2750)], best[rng.integers(0, 250, 2750)]
        kid = np.where(rng.random(a.shape) < .75, a, b)
        change = rng.random((2750, SLOTS)) < .12
        kid[:, :SLOTS] = np.where(change, rng.integers(0, top, change.shape), kid[:, :SLOTS])
        i, j, row = rng.integers(0, SLOTS, 2750), rng.integers(0, SLOTS, 2750), np.arange(2750)     # swap two layers
        some = rng.random(2750) < .4
        kid[row[some], i[some]], kid[row[some], j[some]] = kid[row[some], j[some]].copy(), kid[row[some], i[some]].copy()
        kid[:, SLOTS:] += rng.normal(0, 1, (2750, 5)) * (HIGH - LOW) * .15 * (rng.random((2750, 5)) < .35)
        x = np.concatenate([best, fix(kid)])
    v = score(x, kind, job)
    return x[v.argmax()], v.max()


def show(x, kind):
    s = x[:SLOTS].astype(int)
    w, n, f, t, b = x[SLOTS:]
    return f"{int(n)} x {int(w)} wide, {FUELS[int(f)]:6} push {t:.1f} beat {b:.1f}  " + " > ".join(LAYERS[kind][k] for k in s if k)


def winners(pool, seed, banned=(), only=TYPES):
    tasks = [(k, j, seed, banned) for k in only for j in JOBS]
    got = pool.map(breed, tasks, 1)
    return {(k, j): g for (k, j, _, _), g in zip(tasks, got)}


def main():
    mode, seed = (sys.argv[1:] + ["breed"])[0], int((sys.argv[2:] + ["0"])[0])
    with multiprocessing.Pool(4) as pool:
        won = winners(pool, seed, only=sys.argv[3:] or TYPES)
        if mode == "without":                                         # is any layer useless, or needed by everything?
            for kind in sys.argv[3:] or TYPES:
                tasks = [(kind, j, seed, (b,)) for b in range(1, len(LAYERS[kind])) for j in JOBS]
                got = pool.map(breed, tasks, 2)
                print(f"\n{kind}: % of the record left without this layer\n{'':12}" + "".join(f"{j:>9}" for j in JOBS))
                for b in range(1, len(LAYERS[kind])):
                    print(f"{LAYERS[kind][b]:12}" + "".join(f"{100 * got[(b - 1) * len(JOBS) + i][1] / won[kind, j][1]:9.0f}" for i, j in enumerate(JOBS)))
            return
    rng = np.random.default_rng(1)
    if mode == "breed":
        best = {j: max(won[k, j][1] for k in TYPES) for j in JOBS}
        print("each type at each job, % of the best of all types\n" + " " * 10 + "".join(f"{j:>9}" for j in JOBS))
        for k in TYPES:
            print(f"{k:10}" + "".join(f"{100 * won[k, j][1] / best[j]:9.0f}" for j in JOBS))
    for kind in TYPES:
        x = np.stack([won[kind, j][0] for j in JOBS])
        top = np.array([won[kind, j][1] for j in JOBS])
        table = np.stack([score(x, kind, j) for j in JOBS], 1) / top * 100
        print(f"\n== {kind}")
        if mode == "breed":
            print("   winner of a row's job, at every job, % of this type's record\n" + " " * 10 + "".join(f"{j:>9}" for j in JOBS))
            for i, j in enumerate(JOBS):
                print(f"{j:10}" + "".join(f"{v:9.0f}" for v in table[i]) + "   " + show(x[i], kind))
            off = table[~np.eye(len(JOBS), dtype=bool)]
            print(f"   median {np.median(off):.0f}% away from its own job; best all-rounder's average {table.mean(1).max():.0f}%")
        if mode == "widths":                                          # the same layers in the same order, only wider; rows and settings free
            for i, j in enumerate(JOBS):
                if j not in ("power", "nimble", "quiet"):
                    continue
                print(f"   {show(x[i], kind)}")
                for wide in range(1, 6):
                    y = np.repeat(x[i:i + 1], 4000, 0)
                    y[:, SLOTS:] = rng.uniform(LOW, HIGH, (4000, 5))
                    y[:, SLOTS] = wide
                    y = tidy(y, kind)
                    print(f"      {wide} wide: " + " ".join(f"{q} {score(y, kind, q).max() / v * 100:3.0f} " for q, v in zip(JOBS, top)))
        if mode == "order":                                           # the same layers, shuffled
            for i, j in enumerate(JOBS):
                y = np.repeat(x[i:i + 1], 2000, 0)
                n = int((y[0, :SLOTS] > 0).sum())
                y[:, :n] = rng.permuted(y[:, :n], axis=1)
                v = np.stack([score(y, kind, q) for q in JOBS], 1) / top * 100
                print(f"{j:9} at its job after a shuffle: median {np.median(v[:, i]):3.0f}%, a tenth reach {np.percentile(v[:, i], 90):3.0f}%;  best any order gets at each job " + " ".join(f"{q[:5]} {m:.0f}" for q, m in zip(JOBS, v.max(0))))
        if mode == "use":                                             # the same blocks, run differently: fuel, push, beat
            for i, j in enumerate(JOBS):
                y = np.repeat(x[i:i + 1], 4000, 0)
                y[:, SLOTS + 2:] = rng.uniform(LOW[2:], HIGH[2:] + [.0, 0, 0], (4000, 3))
                y = tidy(y, kind)
                v = np.stack([score(y, kind, q) for q in JOBS], 1) / top * 100
                print(f"{j:9} left alone " + " ".join(f"{q[:5]} {m:3.0f}" for q, m in zip(JOBS, table[i])) + "   run differently " + " ".join(f"{q[:5]} {m:3.0f}" for q, m in zip(JOBS, v.max(0))))


if __name__ == "__main__":
    main()
