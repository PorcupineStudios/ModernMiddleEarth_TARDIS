"""One burning engine whose parts change each other. See ../tardis-engine-chamber.md.

Chambers sit around a turning shaft. Each breathes in vortex gas, burns fuel in it, pushes the shaft and blows hot gas into a pipe. Nothing here is a bonus:
every part only moves pressure, heat, fuel or spin, and the rest follows. The engine is stepped through time, so lag, surging, knocking and runaway heat
come out by themselves. All numbers are invented: only comparisons mean anything.
Run: python3 chamber_test.py breed [seed] | follow | tied [seed]          each under a minute on four cores
"""
import multiprocessing
import sys

import numpy as np

MOST = 8
FUELS = ["plain", "bright", "thick", "cool"]
GENES = {  # what the player builds or sets: (least, most, whole number?)
    "chambers": (1, MOST, 1), "width": (1, 3, 1), "stroke": (1, 3, 1), "squeeze": (0, 1, 0), "gaps": (0, 1, 1),
    "in ports": (1, 3, 1), "out ports": (1, 3, 1), "in pipe": (1, 8, 1), "out pipe": (1, 8, 1), "out bore": (1, 3, 1),
    "blower": (0, 3, 1), "blower drive": (0, 1, 1), "relief": (1.2, 4, 0), "cooler": (0, 5, 1), "return": (0, .3, 0),
    "spark": (0, 1, 0), "mix": (.6, 1.5, 0), "fuel": (0, 3, 1), "gear": (1, 30, 0), "flywheel": (0, 3, 1), "fins": (0, 3, 1), "feet": (0, 4, 1),
    **{f"side {i}": (0, 3, 1) for i in range(MOST)}, **{f"pipe {i}": (0, 2, 1) for i in range(MOST)},
}
NAMES = list(GENES)
LOW, HIGH, WHOLE = (np.array([g[i] for g in GENES.values()], float) for i in range(3))
JOBS = ["power", "tiny", "thrifty", "quiet", "nimble", "lasting", "rough"]
ROOM, SMALL = 260, 45


def tidy(x):
    x = np.clip(x, LOW, HIGH)
    return np.where(WHOLE == 1, np.round(x), x)


def pick(i, *v):
    return np.array(v, float)[i.astype(int)]


def run(x, bad=0.0, steps=(90, 200)):
    g = {k: x[:, i] for i, k in enumerate(NAMES)}
    n, w, stroke, m = g["chambers"], g["width"], g["stroke"], len(x)
    here = (np.arange(MOST) < n[:, None]).astype(float)
    side, pipe = (np.stack([g[f"{k} {i}"] for i in range(MOST)], 1) for k in ("side", "pipe"))
    # chambers fill the shaft in order; one on a side already taken moves along it. The more sides you use, the shorter the shaft
    taken = np.stack([((side == s) * here).cumsum(1) for s in range(4)], 2)
    place = (np.take_along_axis(taken, side[:, :, None].astype(int), 2)[:, :, 0] - 1) * (w + g["gaps"])[:, None]
    shaft = (place * here).max(1) + w + 1
    turn = np.exp(1j * np.pi / 2 * side)                                      # a chamber pushes when the crank points at it, so its side is also its moment
    lump = np.abs((turn * here).sum(1)) / n                                   # 1: all push at once, 0: evenly spread
    rock = np.abs((turn * here * (place - (place * here).sum(1, keepdims=True) / n[:, None])).sum(1)) / n
    # chambers sharing a pipe: evenly spaced puffs pull each other along, puffs at the same moment choke
    crowd, pull = np.zeros((m, MOST)), np.zeros((m, MOST))
    for p in range(3):
        mine = (pipe == p) * here
        many = np.maximum(mine.sum(1), 1)
        same = np.abs((turn * mine).sum(1)) / many
        crowd += mine * (many * (.35 + .65 * same))[:, None]
        pull += mine * ((many > 1) * (1 - same))[:, None]
    pipes = np.stack([((pipe == p) * here).any(1) for p in range(3)], 1).sum(1)
    # every chamber has five free faces. Ports, fins and neighbours all want them
    faces = 5 * w ** 2 * .5 + 4 * w * stroke * .5
    touching = (1 - g["gaps"]) * np.clip(shaft / w - 1, 0, 1) * 2 * w * stroke * .5
    crammed = (n / np.maximum(shaft / (w + g["gaps"]), 1) > 2.5) * w * stroke * .8         # all four sides used: the corners get no air
    bare = np.maximum(faces - touching - crammed - g["in ports"] - g["out ports"] - 1, .3)
    skin = .12 * bare * (1 + .9 * g["fins"])
    volume = w ** 2 * stroke
    ratio = 3 + 9 * g["squeeze"]
    fuel = g["fuel"]
    energy, quick, calm, chill = pick(fuel, 1, 1.3, 1.15, .75), pick(fuel, 1, 1.35, .55, 1.0), pick(fuel, 1, .72, 1.5, 1.25), pick(fuel, .05, .05, .0, .22)
    if bad:
        energy, quick, calm = energy * .85, quick * .7, calm * .85
    speed, wheel, boost, wall, soak = np.full(m, .5), np.zeros(m), np.ones(m), np.full(m, .6), np.full(m, .5)
    size, by_shaft = g["blower"], g["blower drive"] == 1
    area_in, area_out = g["in ports"] / w ** 2 / stroke, g["out ports"] / w ** 2 / stroke
    loose = np.zeros(m)
    log, ready, worst, total = [], np.full(m, 1.0 * sum(steps)), np.zeros(m), np.zeros(m)
    back, rattle = np.ones(m), np.zeros(m)
    for t in range(sum(steps)):
        gas = .16 if t < steps[0] else 1.0
        # a long inlet pipe keeps pushing gas in at low speed, a short one at high speed; the same with puffs in the outlet
        ram = .22 * np.exp(-((speed * g["in pipe"] - 5) / 2.5) ** 2)
        draw = .30 * pull.sum(1) / n * np.exp(-((speed * g["out pipe"] - 7) / 3) ** 2)
        breath = 1 / (1 + (speed * .22 / area_in) ** 2)                       # too small a port can't fill a big fast chamber
        flow_out = (crowd.sum(1) / n) * speed * volume * boost
        back = 1 + .035 * flow_out / g["out bore"] ** 1.6 * (1 + .06 * g["out pipe"]) + (speed * .16 / area_out) ** 2 * .3 + ((size > 0) & ~by_shaft) * .22 * (boost - 1) + .02 * g["cooler"] * speed
        warm = .9 + 1.0 * (boost ** .45 - 1) * .74 ** g["cooler"] + .30 * g["return"] + .22 * wall - chill * g["mix"]
        warm = np.maximum(warm, .75)
        full = np.clip((1 + ram + draw) * breath * (1.12 - .14 * (back - draw) - .25 * loose), .05, 1.6) * gas * boost / warm
        fresh = full * (1 - g["return"])
        burnable = np.minimum(1, g["mix"])
        needs = fresh * g["mix"]
        # burning takes time. The spark has to come early enough for the speed, the width and the fuel; returned gas and thin mixtures burn slower
        pace = quick * (.55 + .5 * g["squeeze"]) * (1 - 1.0 * g["return"]) * np.clip(1.25 - 1.6 * np.abs(g["mix"] - 1.05), .25, 1.2) * np.where(fuel == 2, np.clip(.4 + .6 * wall + .2 * boost, .3, 1.5), 1)
        ideal = np.clip(.16 * speed * w / np.maximum(pace, .05), 0, 1.6)
        jerk = .55 * lump * (full * volume * n / (2 + n * volume * .3 + 7 * g["flywheel"])).clip(0, 1)     # a lumpy push makes the shaft jerk, so the spark is never quite on time
        off = g["spark"] - ideal                                              # above zero: too early
        lit = np.clip(1.25 - ideal, .1, 1) * np.where(ideal > 1.25, .3, 1)
        good = (1 - 1.0 * jerk ** 2).clip(.3) * (1 - ratio ** -.38) * np.where(off > 0, 1 - 4 * off ** 2, 1 - 2.4 * off ** 2).clip(.1) * lit
        press = 1.05 * full ** .42 * ratio / 8 * warm ** 2.2 * (1 + 1.1 * np.clip(off, -.4, .8)) * (.7 + .35 * wall) * (.8 + .2 * w) * np.clip(1.5 - .5 * g["mix"], .7, 1.2) * (1 - .9 * g["return"])
        knock = np.clip(press / calm - 1.0, 0, 3)                             # it goes off by itself before the flame gets there
        good = good * (1 - .30 * np.minimum(knock, 2))
        heat = fresh * burnable * energy
        lost = heat * np.clip((.24 / w ** .7 / (.35 + speed ** .5)) * (1 + 1.2 * knock) * (1.45 - .45 * wall) * (1 - 1.4 * g["return"]), 0, .6)
        work = np.maximum(heat - lost, 0) * good
        out = np.maximum(heat - lost - work, 0) + .35 * heat * np.clip(-off, 0, .6)          # a late spark still burns in the pipe
        rate = speed * volume * n
        drag = (.030 + .012 * speed * stroke + .010 * ratio / 8 + .05 * g["squeeze"] * full) + .10 * (back - 1) - .04 * (boost - 1) * (~by_shaft)
        # the blower: driven by the hot gas (free, but it waits for heat) or by the shaft (at once, but it costs spin)
        through = np.maximum(fresh * rate, 1e-3)
        blast = out * rate * (1 - .02 * g["out pipe"]) * (.7 + .3 * lump * (crowd.sum(1) / n > 0)) * (1 - g["return"])
        give = np.where(by_shaft, .55 * speed * size ** .5, 0)
        push = .34 * blast / (1 + .25 * size)
        eats = .11 * through * np.maximum(boost - 1, 0) ** 1.1 + .02 * size * wheel ** 2
        wheel = np.where(size == 0, 0, np.where(by_shaft, wheel + (give * 1.8 - wheel) * .5, np.maximum(wheel + (push - eats) / (12 * size ** 2.2 + 1), 0)))
        wheel = np.minimum(wheel, 3.2)
        aim = 1 + .42 * wheel ** 2 * np.minimum(1, 5.5 * np.maximum(size, .1) ** 1.6 / through)
        stall = (size > 0) & (aim > 1.35) & (through < .75 * size ** 1.7 * (aim - 1))          # too little gas for so big a blower: it hiccups
        aim = np.where(stall, 1 + (aim - 1) * (.35 + .5 * (t % 6 < 3)), np.minimum(aim, g["relief"]))
        boost = boost + (aim - boost) * .5
        loose = .10 * np.minimum(rattle * .75 ** g["feet"], 3) + .012 * g["feet"] * boost       # shaking works the joints loose, but soft feet let the pipes flex and leak too
        boost = 1 + (boost - 1) * (1 - loose).clip(.3)
        taken_spin = np.where(by_shaft, .16 * through * np.maximum(boost - 1, 0) ** 1.1, 0)
        torque = (work - drag) * volume * n - taken_spin / np.maximum(speed, .2)
        load = .34 * g["gear"] * speed ** 2 * volume.clip(1) ** 0 * 1.6       # the dynamo: a higher gear holds the shaft back
        spin_mass = .8 + .25 * n * volume + 5 * g["flywheel"]
        starter = .25 * np.clip(.6 - speed, 0, 1) * n * volume                # the hand crank
        speed = np.clip(speed + (torque + starter - load) / spin_mass * .09, .12, 6)
        # heat: into the walls, out through bare skin and fins; neighbours keep each other warm
        inn = lost * speed * volume + .02 * knock * volume
        wall = np.clip(wall + (inn * 1.35 - skin * wall * (.7 + .08 * w)) / (volume * 1.2 + 1) * .6, .05, 4)
        whip = np.exp(-((speed * shaft ** 1.5 * (1 + .06 * g["flywheel"] + .05 * g["feet"]) / 42 - 1) / .22) ** 2)                           # every shaft has a speed at which it whips; longer ones reach it sooner
        shake = (lump * work * volume * n ** .8 * .5 / (1 + .35 * g["flywheel"]) + .10 * rock * speed * volume ** .5 + .10 * lump * n * volume * .4 * speed + 1.8 * whip * (.3 + lump + .3 * rock)
                 + .5 * knock * volume ** .5 + .8 * stall)
        rattle = shake
        made = np.maximum(load * speed, 0) * 1.0
        if t == steps[0] - 1:
            idle = made
        log.append(made)
        hurt = 2.0 * np.clip(wall - .8, 0, 3) + .6 * knock + .11 * speed ** 2 * stroke ** .7 + .10 * shake + .25 * stall + .015 * g["gear"] + .25 * (fuel == 1) * heat
        if t >= sum(steps) - 40:
            worst, total = worst + hurt / 40, total + shake / 40
    log = np.array(log)
    end = log[-40:].mean(0)
    swing = log[-40:].std(0) / (end + .05)
    reached = (log[steps[0]:] >= .85 * end).argmax(0) + 1.0
    noise = total * .72 ** g["feet"] + .5 * blast / (1 + .16 * g["out pipe"] + .5 * size * ~by_shaft) * (.5 + .5 * lump) / pipes ** .3 + .02 * wall * skin * n
    used = needs * rate * pick(fuel, 1, 1.7, .85, .8)
    over = np.clip(worst - 1.6, 0, 9)                                         # beyond this it breaks faster than anyone mends it
    blocks = (n * w ** 2 * (stroke + 1) + shaft + n * (1 + .5 * g["in pipe"] * .4) + pipes * g["out pipe"] * g["out bore"] ** 1.2 * .8 + 3 * size ** 2 + 3 * g["cooler"] + n * g["fins"] * w * 1.3
              + 5 * g["flywheel"] + g["feet"] + 4)
    return dict(power=end / (1 + over), blocks=blocks, use=used, noise=noise, lag=reached, wear=worst, swing=swing, speed=speed, boost=boost, warm=warm, knock=knock, wall=wall,
                back=back, off=off, wheel=wheel, shake=total, out=blast, idle=idle, stall=stall * 1.0, full=full, good=good, ratio=ratio, lump=lump, whip=whip, share=end / (used * energy + 1e-3))


def score(x, job, roomy=False):
    """Half the average, half the worst, over the settings as they are and twice slightly off: nobody sets a dial perfectly."""
    off = np.random.default_rng(5).choice([-.03, .03], (2, len(NAMES))) * (1 - WHOLE) * (HIGH - LOW)
    s = exact(np.concatenate([x] + [tidy(x + d) for d in off]), job, roomy).reshape(3, -1)
    return .5 * s.mean(0) + .5 * s.min(0)


def exact(x, job, roomy=False):
    o = run(x)
    p = o["power"] * (1 - np.clip(o["swing"], 0, .8))
    fits = 1.0 * (o["blocks"] <= (SMALL if job == "tiny" else ROOM) * (1.5 if roomy else 1))
    enough = np.clip(p / 3.0, 0, 1) ** 1.5
    easy = 1 / (1 + .35 * o["wear"])
    if job in ("power", "tiny"):
        return p * fits * easy
    if job == "thrifty":
        return p / (o["use"] + .4) * enough * fits * easy
    if job == "quiet":
        return enough * fits * easy / (.3 + o["noise"])
    if job == "nimble":
        return enough * fits * easy * p ** .4 / (4 + o["lag"])
    if job == "lasting":
        return enough * fits * p ** .2 / (.15 + o["wear"])
    return np.minimum(np.minimum(run(x, 1.0)["power"], o["power"]), 12) ** .7 * fits * easy / (.6 + o["wear"])


def breed(args, people=1000, rounds=36):
    job, seed = args
    rng = np.random.default_rng(1000 * seed + JOBS.index(job))
    x = tidy(rng.uniform(LOW - .49 * WHOLE, HIGH + .49 * WHOLE, (people * 3, len(NAMES))))
    v = score(x, job)
    for g in range(rounds):
        top = np.argsort(-v)[:120]
        best, bv = x[top], v[top]
        a, b = (best[(rng.random(people) ** 1.5 * 120).astype(int)] for _ in range(2))
        kid = np.where(rng.random(a.shape) < .8, a, b)
        hit = rng.random(a.shape) < .09
        kid = kid + hit * rng.normal(0, 1, a.shape) * (HIGH - LOW) * (.35 if g < 20 else .15)
        kid = np.where((rng.random(a.shape) < .02), rng.uniform(LOW, HIGH, a.shape), kid)
        kid = tidy(kid)
        x, v = np.concatenate([best, kid]), np.concatenate([bv, score(kid, job)])
    return x[v.argmax()], v.max()


def show(x):
    g = dict(zip(NAMES, x))
    n = int(g["chambers"])
    sides = "".join("URDL"[int(g[f"side {i}"])] for i in range(n))
    pipes = "".join("abc"[int(g[f"pipe {i}"])] for i in range(n))
    return (f"{n} ch {int(g['width'])}w x {int(g['stroke'])}, sides {sides} pipes {pipes}{' gaps' if g['gaps'] else ''}, squeeze {g['squeeze']:.2f}, ports {int(g['in ports'])}/{int(g['out ports'])}, pipe in {int(g['in pipe'])} "
            f"out {int(g['out pipe'])}x{int(g['out bore'])}, blower {int(g['blower'])}{'s' if g['blower drive'] else 'g'} to {g['relief']:.1f}, cooler {int(g['cooler'])}, return {g['return']:.2f}, spark {g['spark']:.2f}, "
            f"mix {g['mix']:.2f} {FUELS[int(g['fuel'])]}, gear {g['gear']:.1f}, fly {int(g['flywheel'])}, fins {int(g['fins'])}, feet {int(g['feet'])}")


SEEN = ["power", "blocks", "use", "noise", "lag", "wear", "speed", "boost", "warm", "knock", "wall", "back", "off", "shake", "whip", "stall", "share"]


# the parts and settings a player thinks about, as things to swap one at a time
def swaps():
    out = {k: [(k, v) for v in (np.arange(lo, hi + 1) if whole else np.linspace(lo, hi, 7))] for k, (lo, hi, whole) in GENES.items() if k[:5] not in ("side ", "pipe ")}
    out["which sides"] = [("sides", p) for p in ([0] * 8, [0, 2] * 4, [0, 0, 2, 2] * 2, [0, 1, 2, 3] * 2, [0, 1] * 4)]
    out["who shares a pipe"] = [("pipes", p) for p in ([0] * 8, [0, 1] * 4, [0, 0, 1, 1] * 2, [0, 1, 2] * 3)]
    return out


def put(x, what):
    x, (k, v) = x.copy(), what
    if k in ("sides", "pipes"):
        i = NAMES.index("side 0" if k == "sides" else "pipe 0")
        x[i:i + MOST] = v[:MOST]
    else:
        x[NAMES.index(k)] = v
    return x


def ties(args):
    """Change A. How much of this engine's score comes back by then changing B as well, beyond what B could have won anyway? Changes that break the engine count too."""
    x, job = args
    table = swaps()
    names = list(table)
    home = score(x[None], job, True)[0]
    alone = {a: score(np.stack([put(x, v) for v in table[a]]), job, True) / home for a in names}
    lost = np.zeros((len(names), len(names)))
    for i, a in enumerate(names):
        far = [abs(v[1] - x[NAMES.index(v[0])]) if v[0] in NAMES else 0 for v in table[a]]
        ok = [j for j in np.argsort(far, kind="stable") if abs(alone[a][j] - 1) > .01][:3]
        for b, name in enumerate(names):
            if b != i and ok:
                v = score(np.concatenate([[put(put(x, table[a][j]), q) for q in table[name]] for j in ok]), job, True).reshape(len(ok), -1).max(1) / home
                lost[i, b] = max((v - alone[a][ok]).max() - max(alone[name].max() - 1, 0), 0)
    return lost


def follow():
    """One engine, changed one part at a time."""
    base = dict(zip(NAMES, LOW))
    base.update({"chambers": 4, "width": 2, "stroke": 2, "squeeze": .77, "gaps": 1, "in ports": 2, "out ports": 2, "in pipe": 4, "out pipe": 4, "out bore": 2, "relief": 4,
                 "spark": .2, "mix": 1, "gear": 20, "fins": 1, "feet": 1, "side 1": 2, "side 3": 2})

    def line(name, d):
        o = run(np.array([[d[k] for k in NAMES]], float))
        print(f"{name:58}" + "".join(f"{k} {o[k][0]:6.2f}  " for k in ("power", "use", "noise", "lag", "wear", "speed", "boost", "warm", "knock", "wall", "off", "shake", "whip", "blocks")))

    def tune(d, keys):
        rng = np.random.default_rng(0)
        y = np.repeat(np.array([[d[k] for k in NAMES]], float), 2500, 0)
        for k in keys:
            i = NAMES.index(k)
            y[1:, i] = rng.uniform(LOW[i], HIGH[i], 2499)
        y = tidy(y)
        got = y[run(y)["power"].argmax()]
        return {**d, **{k: round(float(got[NAMES.index(k)]), 2) for k in keys}}

    line("four chambers, two each side, well set up", base)
    broken = {**base, "blower": 2}
    line("a gas-driven blower bolted on, nothing else touched", broken)
    for name, first, keys in (("less squeeze", {"squeeze": .3}, ["squeeze", "spark", "gear"]), ("less squeeze and a cooler", {"cooler": 4}, ["squeeze", "spark", "gear"]),
                              ("thick fuel", {"fuel": 2}, ["spark", "gear", "mix"]), ("burnt gas sent back in", {"return": .2}, ["return", "spark", "gear"]),
                              ("driven by the shaft instead", {"blower drive": 1}, ["squeeze", "spark", "gear"])):
        line(f"  {name}, only that", {**broken, **first})
        done = tune({**broken, **first}, keys)
        line(f"  {name}, then set up again", done)
        print("      " + ", ".join(f"{k} {done[k]}" for k in keys))
    line("the first engine, all chambers on one side", {**base, "side 1": 0, "side 3": 0})
    line("the first engine, one chamber on each side", {**base, "side 1": 1, "side 2": 2, "side 3": 3})
    line("the first engine, all four into one outlet pipe", base)
    line("the first engine, a pipe for each side", {**base, "pipe 1": 1, "pipe 3": 1})


def breedings(pool, seed, tries=2):
    got = pool.map(breed, [(j, seed + 10 * t) for t in range(tries) for j in JOBS], 1)
    return [max(got[i::len(JOBS)], key=lambda q: q[1]) for i in range(len(JOBS))]


def main():
    mode, seed = (sys.argv[1:] + ["breed"])[0], int((sys.argv[2:] + ["0"])[0])
    if mode == "breed":
        with multiprocessing.Pool(4) as pool:
            won = breedings(pool, seed)
        x, top = np.stack([w[0] for w in won]), np.array([w[1] for w in won])
        np.save(f"/tmp/chamber_{seed}.npy", x)
        table = np.stack([score(x, j) for j in JOBS], 1) / top * 100
        print(" " * 9 + "".join(f"{j:>8}" for j in JOBS))
        for i, j in enumerate(JOBS):
            print(f"{j:9}" + "".join(f"{v:8.0f}" for v in table[i]) + "  " + show(x[i]))
        o = run(x)
        print("\n" + " " * 9 + "".join(f"{k:>7}" for k in SEEN))
        for i, j in enumerate(JOBS):
            print(f"{j:9}" + "".join(f"{o[k][i]:7.2f}" for k in SEEN))
    if mode == "follow":
        follow()
    if mode == "tied":
        x = np.load(f"/tmp/chamber_{seed}.npy")
        with multiprocessing.Pool(4) as pool:
            lost = np.stack(pool.map(ties, list(zip(x, JOBS)), 1))
        names = list(swaps())
        most = lost.max(0)
        print("best re-tune after changing the row, % gained by then changing the column (largest over seven engines)")
        print(" " * 18 + "".join(f"{b[:6]:>7}" for b in names))
        for i, a in enumerate(names):
            print(f"{a:18}" + "".join(f"{100 * v:7.0f}" for v in most[i]))
        off = ~np.eye(len(names), dtype=bool)
        print(f"{100 * (most[off] > .05).mean():.0f}% of pairs matter by 5% or more somewhere; on one engine {100 * (lost[:, off] > .05).mean():.0f}%")
        print("others that want changing when you change this: " + ", ".join(f"{a} {(most[i] > .05).sum()}" for i, a in enumerate(names)))


if __name__ == "__main__":
    main()
