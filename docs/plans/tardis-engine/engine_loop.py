"""The refining loop: breed engines for different jobs, fly them through trouble that hits every system, and look for one that wins everything.

See ../tardis-engine-loop.md. An engine is a list of parts (GENES). `run` turns it into power, fuel use, heat, shaking and stray charge; `fly`
sends it on trips where wear, the engine's own leaks and danger tiles strain eleven systems until something breaks. One person repairs, worst first.
All numbers are invented: only comparisons between engines mean anything.
Run: python3 engine_loop.py [round 1-10, default 9] [grade 0-2, scrap to fine] [generations] [seed]   about two minutes on four cores
     python3 engine_loop.py rounds         one line for every round, about ten minutes
"""
import multiprocessing
import sys

import numpy as np

# part: (least, most, whole number?)
GENES = {
    "chambers": (1, 6, 1), "width": (1, 9, 1), "length": (1, 5, 1),         # each chamber: cells across, cells long
    "stages": (1, 3, 1),                                                   # chambers one after another instead of side by side
    "throttle": (.3, 1, 0), "mix": (.75, 1.3, 0), "squeeze": (1, 3, 0),     # how it is run: mix under 1 is thin, over 1 is rich
    "echo pipe": (0, 1, 1), "flywheel": (0, 6, 1), "feet": (0, 6, 1),
    "warmer": (0, 4, 1), "turbine": (0, 4, 1), "fins": (1, 24, 1), "coolant": (0, 12, 1),
    "lines": (1, 3, 1), "valves": (0, 1, 1), "discs": (0, 3, 1), "jacket": (0, 8, 1),
    "distance": (0, 8, 1), "tank": (2, 30, 1), "shield": (0, .4, 0),
}
NAMES = list(GENES)
LOW, HIGH, WHOLE = (np.array([g[i] for g in GENES.values()], float) for i in range(3))

SYSTEMS = ["chamber", "plumbing", "fins", "tank", "power", "drive", "helm", "detector", "shield", "wiring", "air"]
KINDS = ["wear", "force", "heat", "charge", "life", "echo"]
WEAK = np.array([   # how much each kind of trouble strains each system
    [.6, .5, 1.6, .2, .2, .6], [1, 1.6, .8, .1, .8, .3], [1.6, 1.2, .5, .1, .5, .1], [.4, 1.4, .8, .3, 1, .1],
    [.3, .4, 1, 2, .6, .6], [1, 1, .6, .6, .8, .8], [.5, 1.2, .2, .8, .2, 1.8], [.8, 1.2, .5, 1.4, .3, 1.4],
    [.8, .6, .6, 1.6, .5, .6], [.3, .4, .9, 2, 1.2, 1.2], [.5, 1, .5, .4, 1.6, .2]])
OWN = np.array([1.2, 1.2, .8, .4, .7, 1, .6, .8, .7, .5, .5])              # ordinary wear, nothing to do with the place
DANGERS = {"time wind": [3, 1, 0, 0, 0, 0], "shear": [1, 3, 0, 0, 0, 0], "hot": [0, 1, 3, 0, 0, 0], "cold": [0, 0, 1.5, 0, 0, 0],
           "still": [0, 0, 0, 0, 3, 0], "echo": [0, 0, 0, 0, 0, 3], "storm": [0, 1, 0, 4, 0, 0], "wreckage": [1, 4, 0, 0, 0, 0]}
FAST_HURTS = np.array([1, 0, 0, 0, 0, 0, 0, 1])
TRIPS = {"short": (2400, .30), "middle": (9000, .30), "long": (24000, .30), "rough": (9000, .75)}  # blocks, share of the straight way that is dangerous
DECK = np.array([1, 1, 2, 1, 1, 2, 1, 3, 1, 2])                             # six mild, three bad, one severe

RULES = dict(strength=(1, 1.8, 3.2), push=(.85, 1, 1.12), loss=(1.15, 1, .88), cost=(1, 3, 9), room=70.0,
             eta=.30, squeeze_eta=.15, squeeze_heat=.0, warm_eta=.03, turbine_eta=.03, stage_eta=.09, echo_gain=.18, echo_width=.14,
             speed_power=.6, shake=1.0, need=6.0, skin=.035, squeeze_wear=1.2, stage_share=0.0, warm_hot=0.0, lines_cool=.125, throttle_wear=1.0, trips_out=0, pump_cost=.06, squeeze_pipes=0.0, squeeze_blocks=0.0, long_shake=0.0, squeeze_shake=.5, fin=.11, # what is in the tank (fuel_test.py): share left unburnt, heat, power, fuel used, slag, pitting
             fuel=(1, 1, 1, 1, 0, 0), rough=1.0, without=(), jacket_heat=.07, jacket_blocks=1.5, chain=0.0, split=0.0, pipes=1.2, ride=0.0, jacket=.08, shield=.16, spare=.03, spin=.06, strain=.0018, big_slow=0.0, small_loss=0.0, idle=0.0)
ROUNDS = [
    ("first rules", {}),
    ("heat bites: bare chambers cool badly, squeezing and warming cost heat, stages share one flow",
     dict(skin=.012, squeeze_wear=2.0, squeeze_heat=.35, stage_share=.6, warm_hot=.10, lines_cool=.22, throttle_wear=2.0)),
    ("a chamber that is far too hot stops; squeezing needs room and power and strains the pipes; long chambers shake, thin ones lose more heat",
     dict(trips_out=1, pump_cost=.12, squeeze_pipes=1.2, squeeze_blocks=4.0, long_shake=.8, squeeze_shake=1.0, small_loss=.05)),
    ("better fins and less strain, so that ordinary engines get through", dict(fin=.22, strain=.0012)),
    ("a simple engine is worth building: more from plain burning, less just to stay lit", dict(need=1.5, eta=.40)),
    ("trouble spreads from system to system, so backups pay; wheels, jackets, shields and spare coolant do more; grades closer together",
     dict(chain=25.0, ride=.12, jacket=.14, shield=.30, spare=.06, spin=.12, warm_hot=.15, warm_eta=.025, turbine_eta=.05, strength=(1, 1.6, 2.4),
          push=(.88, 1, 1.12))),
    ("pipes are the weak spot, two share the load; stored coolant and spin give a real burst; shields worth their power",
     dict(split=.7, pipes=2.2, spare=.10, spin=.15, shield=.45)),
    ("dangers hit twice as hard and a jacket is thinner, so armour, shields and quiet running have a job",
     dict(rough=2.0, jacket_heat=.05, jacket_blocks=1.0, strain=.0011)),
    ("the jacket never earned its place in any winner, so it is gone", dict(without=("jacket",))),
    ("the same rules in a room twice as big", dict(room=140.0)),
]


EXTRA = {}


def rules(number):
    out = dict(RULES)
    for _, change in ROUNDS[:number + 1]:
        out.update(change)
    out.update(EXTRA)
    return out


def tidy(x):
    x = np.clip(x, LOW, HIGH)
    x = np.where(WHOLE == 1, np.round(x), x)
    x[:, NAMES.index("stages")] = np.minimum(x[:, NAMES.index("stages")], x[:, NAMES.index("chambers")])
    return x


def run(x, grade, r):
    """What an engine does when it just runs. Everything an engine leaks lands on the systems around it."""
    g = {k: x[:, i] for i, k in enumerate(NAMES)}
    strong, push, loss = r["strength"][grade], r["push"][grade], r["loss"][grade]
    n, a, l, t, m, p = (g[k] for k in ("chambers", "width", "length", "throttle", "mix", "squeeze"))
    volume = n * a * l
    surface = n * (4 * np.sqrt(a) * l + 2 * a)
    left, hot, force, use, _, _ = r["fuel"]
    whole = 1 - .45 * left * np.exp(-(l - 1) / 1.6)                                # a longer chamber burns more of what goes in
    flame = 1 - 1.6 * (m - 1.08) ** 2                                       # a little rich is strongest
    feed = volume / (1 + r["stage_share"] * (g["stages"] - 1))                  # later chambers only use what the first let through
    fuel = .10 * feed * p ** .7 * m * loss * use
    apart = np.exp(-((np.array([-.15, 0, .15])[:, None]) / r["echo_width"]) ** 2).mean(0)
    echo = 1 + g["echo pipe"] * (r["echo_gain"] * apart - .04)
    eta = (r["eta"] + r["squeeze_eta"] * np.log2(p) + r["warm_eta"] * g["warmer"] + r["stage_eta"] * (g["stages"] - 1) * np.clip(t * 1.6 - .3, 0, 1)
           - r["small_loss"] / np.sqrt(a)) * push
    burn = 10 * .10 * feed * p ** .7 * t * whole * flame * force
    fuel = fuel * t + r["idle"] * volume
    out = burn * eta * echo
    heat = hot * np.maximum(burn - out, 0) * (1 + r["squeeze_heat"] * (p - 1)) * (1 + .5 * np.clip(1 - m, 0, 1) - .6 * np.clip(m - 1, 0, 1))
    shake = r["shake"] * burn * p ** r["squeeze_shake"] * (l / 3) ** r["long_shake"] * (1 + .3 * g["echo pipe"]) / n ** .8 / (1 + .5 * g["flywheel"]) * .85 ** g["feet"] / 10
    heat = heat + .03 * burn * g["feet"] / 6
    lines = g["lines"]
    cooling = (r["skin"] * surface * (1 - r["jacket_heat"] * g["jacket"]) + r["fin"] * g["fins"] * push * (1 - 2 * r["lines_cool"] + r["lines_cool"] * lines)) * (1 + .02 * g["coolant"])
    temp = heat / cooling * (1 + r["warm_hot"] * g["warmer"])
    limit = 5.5 * (1, 1.15, 1.35)[grade]
    if r["trips_out"]:                                                      # a chamber that is far too hot stops until it has cooled
        off = np.minimum(1, 1.25 * limit / np.maximum(temp, .01))
        burn, out, heat, fuel, temp = burn * off, out * off, heat * off, fuel * off, temp * off
    turbine = r["turbine_eta"] * g["turbine"] * heat * np.clip((temp - 3) / 4, 0, 1)
    pumps = .02 * heat + r["pump_cost"] * out * (p - 1) * loss
    power = np.maximum(out + turbine - pumps - r["need"], .01)
    stray = (.25 * g["turbine"] + .6 * (p - 1) + .02 * out) * loss
    blocks = (volume + (g["echo pipe"] * 4) + g["flywheel"] * 2 + g["feet"] + g["warmer"] * 2 + g["turbine"] * 3 + g["fins"] * .7 + g["coolant"]
              + lines * 2 + g["valves"] * lines + g["discs"] + g["jacket"] * r["jacket_blocks"] + g["distance"] * lines * .5 + g["tank"] + (g["stages"] - 1) * 2 + r["squeeze_blocks"] * (p - 1))
    mass = 60 + volume + g["flywheel"] * 5 + g["feet"] + g["warmer"] * 2 + g["turbine"] * 3 + g["fins"] * .4 + g["coolant"] * 1.2 + lines * 1.5 \
        + g["jacket"] * 2 + g["distance"] * lines * .5 + g["tank"] * 1.5 + g["echo pipe"] * 2
    drive = power * (1 - g["shield"])
    speed = 30 * (drive / mass * 6) ** r["speed_power"]
    return dict(g=g, power=power, fuel=fuel, temp=temp, shake=shake, stray=stray, blocks=blocks, mass=mass, speed=speed, heat=heat, volume=volume,
                shield=np.sqrt(power * g["shield"]) * r["shield"], strong=strong, limit=limit, rich=np.clip(m - 1, 0, 1), thin=np.clip(1 - m, 0, 1))


def fly(x, grade, trip, seeds, r, step=4.0, better=None, only=None):
    """Many engines at once, each on several flights. Returns time, fuel, jobs, urgent jobs and the share that arrived."""
    e = run(x, grade, r)
    length, danger = TRIPS[trip]
    count, many = len(x), len(x) * seeds
    rep = lambda v: np.repeat(v, seeds)
    g = {k: rep(v) for k, v in e["g"].items()}
    rng = np.random.default_rng(5)                                          # the same places and decks for every engine
    decks = np.tile(np.stack([np.stack([rng.permutation(DECK) for _ in SYSTEMS]) for _ in range(seeds)]), (count, 1, 1))
    places = np.tile(np.stack([rng.random(400) for _ in range(seeds)]), (count, 1))
    which = np.tile(np.stack([rng.integers(0, len(DANGERS), 400) for _ in range(seeds)]), (count, 1))
    table = np.array(list(DANGERS.values()), float)
    if only is not None:
        which[:] = only
    strong = np.full(len(SYSTEMS), float(e["strong"]))
    if better is not None:
        strong[better] = r["strength"][grade + 1]                           # one system in parts of the next grade
    broke, how_bad = np.zeros(len(SYSTEMS)), np.zeros(4)
    row = np.arange(many)
    near = np.exp(-g["distance"] / 4)[:, None]
    leak = near * (np.outer(rep(e["shake"]), WEAK[:, 1]) * .35 + np.outer(rep(np.clip(e["temp"] - 3, 0, 9)), WEAK[:, 2]) * .10
                   + np.outer(rep(e["stray"]), WEAK[:, 3]) * .22)
    leak[:, 0] = rep(e["shake"]) * .15 + (rep(e["temp"]) / e["limit"]) ** 6 + 2.5 * g["warmer"] / 4 * rep(e["temp"]) / e["limit"] + 3 * rep(e["thin"]) + r["fuel"][5]
    leak[:, 1] = leak[:, 1] / near[:, 0] + .08 * g["distance"] + 4 * rep(e["rich"]) + r["fuel"][4]                    # pipes can't get away; rich leaves slag
    leak[:, 2] += 3 * rep(e["rich"])
    own = OWN * (.5 + .5 * g["throttle"][:, None]) * g["throttle"][:, None] ** (r["throttle_wear"] - 1) * np.ones((many, 1))
    own[:, 0] *= g["squeeze"] ** r["squeeze_wear"]
    own[:, 1] *= g["squeeze"] ** r["squeeze_pipes"]
    own[:, 1] *= r["pipes"] / 1.2 / g["lines"] ** r["split"]                                           # two pipes each carry half
    own[:, 4] += .25 * g["turbine"] + .12 * g["flywheel"]
    copies = np.ones((many, len(SYSTEMS)))
    copies[:, 0] = np.where(g["stages"] > 1, 1, g["chambers"])
    copies[:, 1] = np.where(g["valves"] > 0, g["lines"], 1)
    guard = np.ones((many, len(SYSTEMS)))
    guard[:, :5] = ((1 - r["jacket"]) ** g["jacket"])[:, None]
    strain, cards = rng.random((1, len(SYSTEMS))) * .5 * np.ones((many, 1)), np.zeros((many, len(SYSTEMS)), int)
    fault, age, work = np.zeros((many, len(SYSTEMS))), np.zeros((many, len(SYSTEMS))), np.zeros((many, len(SYSTEMS)))
    discs = g["discs"].copy()
    gone, clock, burnt, jobs, urgent = np.zeros(many), np.zeros(many), np.zeros(many), np.zeros(many), np.zeros(many)
    air, dead, alive = np.zeros(many), np.zeros(many, bool), np.ones(many, bool)
    hold = g["tank"] * 500.0
    while alive.any() and clock.max() < 4000:
        hurt = np.array([0, .10, .40, 1.0])[fault.astype(int)] / copies
        for s in (0, 4):                                                    # a heavy wheel keeps things turning through a short stop
            hurt[:, s] *= 1 - r["ride"] * g["flywheel"]
        ok = 1 - hurt
        flow = ok[:, 0] * ok[:, 1] * (.7 + .3 * ok[:, 2]) * (.6 + .4 * ok[:, 4]) * (.8 + .2 * ok[:, 9])
        speed = np.maximum(rep(e["speed"]) * (flow * ok[:, 5]) ** r["speed_power"], 1.5)
        spot = np.minimum((gone / 300).astype(int), 399)
        sees = (.35, .55, .75)[grade] * ok[:, 7] / (1 + .25 * rep(e["shake"]) * near[:, 0])
        inside = places[row, spot] < danger * (1 - sees)
        kind = which[row, spot]
        hit = r["rough"] * (table[kind] @ WEAK.T) * inside[:, None] * np.where(FAST_HURTS[kind] > 0, (speed / 30) ** .8, 1)[:, None]
        hit = hit / (1 + rep(e["shield"]) * ok[:, 8])[:, None] * guard
        chain = np.zeros_like(own)                                          # trouble spreads: this is what backups are for
        chain[:, 0] = r["chain"] * (hurt[:, 1] + hurt[:, 2] * .6 + hurt[:, 3] * .4) / (1 + .15 * g["coolant"])
        chain[:, 1] = r["chain"] * (hurt[:, 0] * .5 + hurt[:, 4] * .5)
        chain[:, 4] = r["chain"] * (hurt[:, 0] * .3 + hurt[:, 9] * .6)
        chain[:, 7] = chain[:, 6] = r["chain"] * (hurt[:, 9] * .4 + hurt[:, 4] * .3)
        chain[:, 10] = r["chain"] * hurt[:, 4] * .5
        strain += (own + leak + hit + chain) * r["strain"] / strong * step * alive[:, None]
        new = (strain >= 1) & (fault == 0)
        strain = np.where(strain >= 1, np.where(new, strain - 1, 1), strain)
        sys_row = np.arange(len(SYSTEMS))
        card = decks[row[:, None], sys_row, cards % len(DECK)]
        saved = (card == 3) & new & (sys_row < 5) & (discs[:, None] > 0)
        card = np.where(saved, 1, card)
        discs = np.maximum(discs - saved.sum(1), 0)
        cards += new
        fault = np.where(new, card, fault)
        age = np.where(new, 0, age + step)
        work = np.where(new, 0, work)
        jobs += new.sum(1)
        broke += new.sum(0)
        how_bad += np.bincount(card[new], minlength=4)
        urgent += (new & (card > 1)).sum(1)
        worse = (fault > 0) & (fault < 3) & (age > np.where(fault == 1, 240, 100))
        urgent += (worse & (fault == 1)).sum(1)
        fault, age = np.where(worse, fault + 1, fault), np.where(worse, 0, age)
        first = np.argmax(fault * 1000 + age * (fault > 0), 1)
        busy = fault[row, first] > 0
        work[row, first] += step * busy
        need = 8 + 14 * fault[row, first]
        done = busy & (work[row, first] >= need)
        fault[row[done], first[done]] = 0
        air = np.where(fault[:, 10] == 3, air + step, 0)
        burnt += rep(e["fuel"]) * step * alive * (1 + (fault[:, 3] == 2) * .5 + (fault[:, 3] == 3) * 2)
        gone += speed * (1 - .5 * hurt[:, 6]) * step * alive
        clock += step * alive
        dead |= alive & ((burnt > hold) | (air > 90) | ((fault > 1).sum(1) >= 5))
        alive &= ~dead & (gone < length)
    dead |= alive
    fold = lambda v: v.reshape(count, seeds).mean(1)
    return dict(time=fold(clock), fuel=fold(burnt / np.maximum(gone, 1)) * 1000, jobs=fold(jobs / np.maximum(gone, 1)) * length, urgent=fold(urgent / np.maximum(gone, 1)) * length,
                arrives=fold(~dead), e=e, broke=broke / many, how_bad=how_bad / many)


GOALS = ["fast", "thrifty", "calm", "tough", "small", "dash"]


def measure(x, grade, r, seeds=5):
    """Six things a player could want, each as a number where more is better."""
    mid, far, rough = (fly(x, grade, trip, seeds, r) for trip in ("middle", "long", "rough"))
    e = mid["e"]
    fits = np.where(e["blocks"] <= r["room"], 1.0, np.maximum(0, .9 - (e["blocks"] - r["room"]) / 15))
    works = fits * (.01 + .99 * mid["arrives"] ** 2)
    g = e["g"]
    top = np.minimum(1.6, 1 / g["throttle"]) * (1 + r["spare"] * np.minimum(g["coolant"], 8)) * (1 + r["spin"] * g["flywheel"])
    dash = 30 * (np.maximum(e["power"] * top, .01) / e["mass"] * 6) ** r["speed_power"] / (1 + r["big_slow"] * g["width"] * g["length"] / 10)
    return np.stack([works * 9000 / mid["time"], works * 10 / mid["fuel"], works * (.02 + .98 * far["arrives"]) * 100 / (far["jobs"] + 2 * far["urgent"] + 1),
                     works * (rough["arrives"] * 10 + 20 / (rough["urgent"] + 2)), works * 1000 / e["blocks"] * np.minimum(e["speed"] / 20, 1) ** 2, works * dash], 1)


def breed(job):
    goal, grade, number, generations, pop = job
    r, rng = rules(number), np.random.default_rng([SEED, GOALS.index(goal) if goal in GOALS else 99])
    best = BEST.get(grade)
    x = tidy(LOW + rng.random((pop, len(NAMES))) * (HIGH - LOW))

    x[:len(HAND)] = by_hand()

    def score(x):
        s = measure(x, grade, r)
        if goal in GOALS:
            return s[:, GOALS.index(goal)]
        if isinstance(goal, tuple):
            return (s / best)[:, list(goal)].min(1)
        return np.minimum(s / best, 1).min(1) + .3 * np.minimum(s / best, 1).mean(1)      # "all": as close to every record as it can get
    bare = [NAMES.index(p) for p in r["without"]]
    x[:, bare] = 0
    s = score(x)
    for _ in range(generations):
        pick = rng.integers(0, pop, (pop, 3))
        mum = x[pick[np.arange(pop), np.argmax(s[pick], 1)]]
        pick = rng.integers(0, pop, (pop, 3))
        dad = x[pick[np.arange(pop), np.argmax(s[pick], 1)]]
        kid = np.where(rng.random(x.shape) < .5, mum, dad)
        kid = tidy(kid + (rng.random(x.shape) < .15) * rng.normal(0, .25, x.shape) * (HIGH - LOW))
        kid[:, bare] = 0
        t = score(kid)
        both, sb = np.concatenate([x, kid]), np.concatenate([s, t])
        _, once = np.unique(both, axis=0, return_index=True)
        keep = once[np.argsort(-sb[once])][:pop]
        x, s = both[keep], sb[keep]
        if len(x) < pop:
            more = tidy(LOW + rng.random((pop - len(x), len(NAMES))) * (HIGH - LOW))
            more[:, bare] = 0
            x, s = np.concatenate([x, more]), np.concatenate([s, score(more)])
    return x[0]


HAND = {      # engines thought up by hand, which every search may start from
    "high output": dict(chambers=2, width=4, length=3, throttle=1, mix=1.1, squeeze=2, fins=18, lines=2, valves=1, coolant=3, distance=2, tank=6),
    "miser": dict(chambers=3, width=2, length=4, stages=3, throttle=.7, mix=.85, squeeze=1.6, warmer=2, turbine=1, fins=10, distance=3, tank=8),
    "mule": dict(chambers=6, width=1, length=3, throttle=.7, mix=1, squeeze=1.2, fins=14, lines=3, valves=1, discs=2, feet=2, distance=5, tank=12),
    "fort": dict(chambers=4, width=2, length=3, throttle=.8, mix=1.05, squeeze=1.4, fins=12, lines=2, valves=1, discs=2, jacket=4, tank=8, shield=.2),
    "pocket": dict(chambers=2, width=2, length=3, throttle=.9, mix=1, squeeze=1.5, fins=7, lines=1, tank=5),
    "burst": dict(chambers=2, width=4, length=3, throttle=.7, mix=1.1, squeeze=2, flywheel=4, coolant=8, fins=12, lines=1, tank=5),
}


def by_hand():
    x = np.zeros((len(HAND), len(NAMES)))
    for i, parts in enumerate(HAND.values()):
        for k, v in parts.items():
            x[i, NAMES.index(k)] = v
    return tidy(x)


BEST, SEED = {}, 0


def describe(row):
    return ", ".join(f"{k} {v:.2f}" if not GENES[k][2] else f"{k} {v:.0f}" for k, v in zip(NAMES, row) if v)


def loop(number, grade, generations, pop=160, show=True):
    with multiprocessing.Pool(4) as pool:
        x = np.stack(pool.map(breed, [(g, grade, number, generations, pop) for g in GOALS], 1))
    s = measure(x, grade, rules(number), 12)
    BEST[grade] = s.max(0)
    middle = breed(("all", grade, number, generations, pop))
    x = np.concatenate([x, middle[None]])
    s = measure(x, grade, rules(number), 12)
    share = s / s[:-1].max(0)
    if show:
        print(f"Round {number + 1}: {ROUNDS[number][0]}, grade {grade}\n{'bred for':10}" + "".join(f"{g:>9}" for g in GOALS))
        for name, line in zip(GOALS + ["all"], share):
            print(f"{name:10}" + "".join(f"{v:>9.0%}" for v in line))
        for name, row in zip(GOALS + ["all"], x):
            print(f"{name}: {describe(row)}")
        e = run(x, grade, rules(number))
        far = fly(x, grade, "long", 12, rules(number))
        rough = fly(x, grade, "rough", 12, rules(number))
        for k in ("power", "speed", "temp", "shake", "stray", "blocks", "mass"):
            print(f"{k:10}" + "".join(f"{v:>9.1f}" for v in e[k]))
        for title, f in (("long", far), ("rough", rough)):
            for k in ("time", "fuel", "jobs", "urgent", "arrives"):
                print(f"{title + ' ' + k:14}" + "".join(f"{v:>9.2f}" for v in f[k]))
    return x, share


def parts(x, grade, number):
    """What each part is worth: take it away from every winner (or give it one more) and see how much of its own job is lost."""
    r = rules(number)
    base = np.diag(measure(x[:len(GOALS)], grade, r, 12))
    print(f"{'without it':12}" + "".join(f"{g:>9}" for g in GOALS) + "   (and with two more)")
    for i, name in enumerate(NAMES):
        if name in ("chambers", "width", "length", "throttle", "mix", "squeeze", "tank"):
            continue
        less, more = x[:len(GOALS)].copy(), x[:len(GOALS)].copy()
        less[:, i], more[:, i] = LOW[i], x[:len(GOALS), i] + (2 if WHOLE[i] else .1)
        a, b = (np.diag(measure(tidy(v), grade, r, 12)) / base - 1 for v in (less, more))
        print(f"{name:12}" + "".join(f"{v:>+9.0%}" if x[j, i] > LOW[i] else f"{'-':>9}" for j, v in enumerate(a)) + "  " + "".join(f"{v:>+7.0%}" for v in b))


def pairs(number, grade, generations):
    """Try to break it: breed for two jobs at once. Shown is the weaker of the two, as a share of the engine bred for that job alone."""
    both = [(a, b) for a in range(len(GOALS)) for b in range(a)]
    with multiprocessing.Pool(4) as pool:
        x = np.stack(pool.map(breed, [(p, grade, number, generations, 120) for p in both], 1))
    s = measure(x, grade, rules(number), 24) / BEST[grade]
    print("\nbest engine for two jobs at once\n" + " " * 10 + "".join(f"{g:>9}" for g in GOALS))
    for a in range(1, len(GOALS)):
        print(f"{GOALS[a]:10}" + "".join(f"{s[both.index((a, b))][[a, b]].min():>9.0%}" for b in range(a)))


def extras(x, number):
    """The same engines in every grade, what breaks where, and which part is worth making better first."""
    r = rules(number)
    print("\nsame engine in each grade, middle trip: blocks/s, fuel per 1,000 blocks, repairs, urgent repairs, arrives")
    for i, name in enumerate(GOALS + ["all"]):
        out = []
        for grade in range(3):
            f = fly(x[i:i + 1], grade, "middle", 24, r)
            out.append(f"{f['e']['speed'][0]:.0f} {f['fuel'][0]:.0f} {f['jobs'][0]:.1f} {f['urgent'][0]:.1f} {f['arrives'][0]:.0%}")
        print(f"{name:10}" + "".join(f"{v:>28}" for v in out))
    print("scrap, short trip, arrives:", *[f"{name} {v:.0%}" for name, v in zip(GOALS + ["all"], fly(x, 0, "short", 24, r)["arrives"])])
    print("\nrepairs of each system on 9,000 blocks when every danger is of one kind (all engines, middle grade)\n" + " " * 11 + "".join(f"{s:>9}" for s in SYSTEMS))
    for k, name in enumerate(DANGERS):
        f = fly(x, 1, "rough", 12, r, only=k)
        print(f"{name:11}" + "".join(f"{v:>9.1f}" for v in f["broke"]))
    print("how bad (mild, bad, severe), rough trip:", np.round(fly(x, 1, "rough", 24, r)["how_bad"][1:], 2))
    print("\nurgent repairs on the middle trip in scrap, and with one system in better parts\n" + f"{'':10}{'scrap':>9}" + "".join(f"{s:>9}" for s in SYSTEMS))
    for i, name in enumerate(GOALS + ["all"]):
        base = fly(x[i:i + 1], 0, "middle", 48, r)["urgent"][0]
        print(f"{name:10}{base:>9.1f}" + "".join(f"{fly(x[i:i + 1], 0, 'middle', 48, r, better=s)['urgent'][0]:>9.1f}" for s in range(len(SYSTEMS))))


if __name__ == "__main__":
    if sys.argv[1:] == ["rounds"]:
        for number, (title, _) in enumerate(ROUNDS):
            _, share = loop(number, 1, 24, show=False)
            print(f"{number + 1:3}  close to best (90%) at most {max((share >= .9).sum(1))} of {len(GOALS)} jobs, one engine for everything: worst job "
                  f"{share[-1].min():.0%}, average {share[-1].mean():.0%}   {title}", flush=True)
        sys.exit()
    number = int(sys.argv[1]) - 1 if len(sys.argv) > 1 else 8
    level = int(sys.argv[2]) if len(sys.argv) > 2 else 1
    if len(sys.argv) > 4:
        SEED = int(sys.argv[4])
    winners, _ = loop(number, level, int(sys.argv[3]) if len(sys.argv) > 3 else 25)
    parts(winners, level, number)
    extras(winners, number)
    pairs(number, level, 20)
