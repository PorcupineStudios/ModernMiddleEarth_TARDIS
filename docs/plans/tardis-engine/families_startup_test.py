"""Starting the engines that don't burn fuel in a chamber. Each asks for another skill. See ../tardis-engine-families.md.

Plates: patience. Fill them until the air is out, then take a little charge so they warm themselves, never more than the fuel in them can give.
Ember:  thinking ahead. It is always hot. Lifting the covers shows up seconds later, the pump runs on a battery until the turbine turns, and a cold turbine cracks.
Wheel:  timing. A short push gets the ship moving; the blades must bite hard at first, then flatten as the wheel speeds up, and let go in a gust.
Ring:   listening. Push it in time with its own tone. The tone drops as it fills. You hear how far off you are, but not on which side.
Everybody, person or circuit, sees the same needles. A person looks once in a while and reads roughly. All numbers are invented.
Run: python3 families_startup_test.py      (under a minute on four cores)
"""
import math
import multiprocessing
import random

STEP, LIMIT = .1, 400.0
clip = lambda v, a=0.0, b=1.0: min(max(v, a), b)


class Machine:
    """`one` and `two` are the two things you move; `see` holds the needles."""
    def __init__(self, kind, case):
        self.k, self.time, self.good, self.end, self.one, self.two = self.KINDS[kind], 0.0, 0.0, None, 0.0, 0.0
        self.pick = random.Random(case * 7 + 1)
        self.begin(case % 2)

    def step(self):
        self.move()
        self.time += STEP
        self.good = self.good + STEP if self.ready() else 0.0
        if not self.end:
            self.end = "running" if self.good > 6 else "never got going" if self.time > LIMIT else None


class Plates(Machine):                                                      # one: fuel in, two: charge taken
    KINDS = {"thin": dict(size=1.0, warm=1.6, flood=1.0, warmth=30), "thick": dict(size=1.8, warm=1.0, flood=1.7, warmth=34), "hot": dict(size=1.3, warm=2.2, flood=1.2, warmth=65)}

    def begin(self, half):
        self.temp, self.air, self.pool = (.5 * self.k["warmth"], .5, .1) if half else (8, 1.0, 0.0)

    def move(self):
        k = self.k
        ability = clip(self.temp / k["warmth"], .12, 1)                     # cold plates turn little fuel into charge
        self.air -= self.air * self.one * .12 / k["size"] * STEP
        used = min(self.two, ability * 1.05) * .10
        self.pool += (self.one * .13 - used - .01 * self.pool) / k["size"] * STEP
        self.temp += (k["warm"] * min(self.two, ability) * 1.3 - .012 * self.temp) / k["size"] * STEP
        self.short = self.two - ability * clip(self.pool / .15)             # asked for more than they can give
        if self.pool > k["flood"]:
            self.end = "flooded"
        elif self.pool < 0 or self.short > .15:
            self.end = "starved"
        elif self.two > .05 and self.air > .25:
            self.end = "scorched by air"
        self.pool = max(self.pool, 0)
        self.see = dict(air=self.air, pool=self.pool, temp=self.temp / 40, mine=k)

    def ready(self):
        return self.two > .85 and self.temp > .85 * self.k["warmth"]


class Ember(Machine):                                                       # one: covers lifted, two: steam let into the turbine
    KINDS = {"steady": dict(heat=1.0, late=7.0, wall=1.0, battery=90), "quick": dict(heat=1.6, late=4.0, wall=.9, battery=70), "slow": dict(heat=.88, late=12.0, wall=1.3, battery=150)}

    def begin(self, half):
        self.temp, self.glow, self.cover, self.blades, self.spin, self.battery = 25, .12, .12, 40 if half else 10, 0.0, self.k["battery"]

    def move(self):
        k = self.k
        self.cover += clip(self.one - self.cover, -.08 * STEP, .08 * STEP)     # heavy covers
        self.glow += (max(self.cover, .12) - self.glow) / k["late"] * STEP
        own = self.spin > .4
        self.battery -= 0 if own else (.4 + self.cover) * STEP
        pump = 1.0 if own or self.battery > 0 else .1
        carry = pump * (.012 + .04 * self.two) * self.temp
        self.temp += (5.2 * k["heat"] * self.glow - carry * 1.2) / k["wall"] * STEP
        steam = self.two * clip((self.temp - 35) / 60, 0, 1.3)
        self.gap = steam * (self.temp - self.blades)
        self.blades += (self.temp - self.blades) * (.01 + .06 * self.two) * STEP
        self.spin += (steam * 1.25 - self.spin) * .12 * STEP
        if self.temp > 125:
            self.end = "too hot"
        elif self.gap > 30:
            self.end = "cracked turbine"
        self.see = dict(temp=self.temp / 100, spin=self.spin, gap=self.gap / 30, battery=self.battery / k["battery"])

    def ready(self):
        return self.spin > .75


class Wheel(Machine):                                                       # one: how steep the blades stand, two: push from the starter
    KINDS = {"narrow": dict(bite=.8, weight=3.0, tears=1.3, push=24, steep=.82, flat=.66), "broad": dict(bite=1.2, weight=6.0, tears=1.15, push=26, steep=.98, flat=.52), "caged": dict(bite=.72, weight=3.6, tears=1.5, push=32, steep=.74, flat=.45)}

    def begin(self, half):
        self.speed, self.spin, self.push, self.wind, self.next = .35 if half else .1, 0.0, self.k["push"], 1.0, 0.0

    def move(self):
        k = self.k
        if self.time >= self.next:
            self.next, self.goal = self.time + self.pick.uniform(3, 9), self.pick.uniform(.65, 1.45)
        self.wind += (self.goal - self.wind) * .5 * STEP
        shove = self.two if self.push > 0 else 0.0
        self.push -= shove * STEP
        past = self.speed * .6 + self.wind * .4                             # what runs past the blades
        ideal = k["steep"] - k["flat"] * self.spin / max(past, .2)
        grip = math.exp(-((self.one - ideal) / .17) ** 2)
        self.spin += (k["bite"] * past ** 1.5 * grip * .35 - .11 * self.spin - .02) / k["weight"] * STEP
        self.spin = max(self.spin, 0)
        self.speed += (.12 * shove + .13 * self.spin - .10 * self.speed - .05 * self.one * self.speed) * STEP
        if self.spin > k["tears"]:
            self.end = "torn off"
        elif self.push <= 0 and self.spin < .12 and self.time > 60:
            self.end = "out of push"
        self.see = dict(spin=self.spin, past=past, grip=grip, mine=k, push=self.push / k["push"])

    def ready(self):
        return self.spin > .75


class Ring(Machine):                                                        # one: the beat you push at, two: how hard
    KINDS = {"even": dict(tone=.80, drop=.35, big=1.0, heat=1.0), "wide": dict(tone=.70, drop=.50, big=2.0, heat=1.1), "tight": dict(tone=.92, drop=.25, big=.5, heat=1.5)}

    def begin(self, half):
        self.hum, self.temp = .15 if half else 0.0, .1

    def move(self):
        k = self.k
        off = self.one - (k["tone"] - k["drop"] * self.hum)
        width = .16 - .11 * self.hum                                       # the fuller, the pickier
        fit = 1 / (1 + (off / width) ** 2)
        self.hum += (.055 * self.two * (fit - .25) - .004 * self.hum) / k["big"] * STEP
        self.hum = clip(self.hum, 0, 1.2)
        self.temp += (.05 * k["heat"] * self.two ** 2 * (1.3 - fit) + .012 * self.two * k["heat"] - .03 * self.temp) * STEP
        if self.temp > .8:
            self.end = "lost its cold"
        self.see = dict(hum=self.hum, wobble=abs(off), temp=self.temp)

    def ready(self):
        return self.hum > .9


# ---- circuits. Numbers in, act out. The simple one has about six nodes, the full one about twenty.
def plates_simple(n):
    def act(m, s, mem):
        m.one, m.two = n[0], 0.0 if s["air"] > .2 else n[1] if s["temp"] < n[2] else 1.0
    return act


def plates_full(n):
    def act(m, s, mem):
        m.one = clip(n[0] - n[1] * (s["pool"] - .5))
        m.two = 0.0 if s["air"] > .2 or s["pool"] < .2 else clip(n[2] + n[3] * s["temp"])
    return act


def ember_simple(n):
    def act(m, s, mem):
        m.one, m.two = n[0], n[1] if s["spin"] < .3 else n[2]
    return act


def ember_full(n):
    def act(m, s, mem):
        m.one = clip(n[0] + n[1] * (n[2] - s["temp"]), .12, 1)
        m.two = clip(m.two + (n[3] - s["gap"]) * .1 * n[4], .03, 1)
    return act


def wheel_simple(n):
    def act(m, s, mem):
        m.two, m.one = 1.0, n[0] if s["spin"] < n[1] else n[2]
    return act


def wheel_full(n):
    def act(m, s, mem):
        m.two = 1.0 if s["spin"] < n[2] else 0.0
        m.one = clip(n[0] - n[1] * s["spin"] / max(s["past"], .2)) if s["spin"] < n[3] else 0.0
    return act


def ring_simple(n):
    def act(m, s, mem):
        m.one, m.two = n[0] - n[1] * s["hum"], n[2]
    return act


def ring_full(n):
    """Follows the tone by its own numbers, and pushes harder when it is cold and in step."""
    def act(m, s, mem):
        m.one, m.two = n[0] - n[1] * s["hum"], clip(n[2] + n[3] * (.5 - s["temp"]) - 4 * s["wobble"], .05, 1)
    return act


def ring_ear(n):
    """Knows no tone: turns the dial, and turns back when the wobble gets worse. Works on every ring."""
    def act(m, s, mem):
        if "way" not in mem:
            mem.update(way=-1, last=9, next=0)
            m.one = 1.0
        if m.time >= mem["next"]:
            mem["next"] = m.time + .5
            if s["wobble"] > mem["last"] + 1e-6:
                mem["way"] *= -1
            mem["last"] = s["wobble"]
            m.one += mem["way"] * n[0] * clip(s["wobble"] / .1, .15, 1)
        m.two = clip(n[1] + n[2] * (.5 - s["temp"]) - 4 * s["wobble"], .05, 1)
    return act


# ---- people: same needles, read now and then and roughly
SKILL = {"new": (2.0, .25, .35), "practised": (.8, .08, .8)}


def plates_hand(m, s, mem, dare, rough):
    full, warm = s["pool"] / s["mine"]["flood"], s["temp"] * 40 / s["mine"]["warmth"]      # marks they made on their own needles
    m.one = .8 if full < .35 + .2 * dare else .3 if full < .8 else 0.0
    if s["air"] * rough() < .22 and s["pool"] > .2:
        m.two = clip(min(m.two + .05 + .12 * dare, warm * rough() * (.7 + .25 * dare) + .04))


def ember_hand(m, s, mem, dare, rough):
    rise = s["temp"] - mem.get("last", s["temp"])
    mem["last"] = s["temp"]
    ahead = s["temp"] * rough() + rise * (6 * dare)                       # a practised hand knows more heat is on its way
    m.one = clip(m.one + (.12 if ahead < .8 else -.12 if ahead > .95 else 0), .12, 1)
    m.two = clip(m.two + (.05 + .08 * dare if s["gap"] * rough() < .3 + .4 * dare else -.12), .03, 1)


def wheel_hand(m, s, mem, dare, rough):
    m.two = 1.0 if s["spin"] < .5 else 0.0
    guess = s["mine"]["steep"] - s["mine"]["flat"] * s["spin"] / max(s["past"] * rough(), .2)
    m.one = guess if s["spin"] * rough() < 1.0 else 0.0
    m.one += (rough() - 1) * .5


def ring_hand(m, s, mem, dare, rough):
    if "way" not in mem:
        mem.update(way=-1, last=9)
        m.one = 1.0
    heard = s["wobble"] * rough()
    if heard > mem["last"] * 1.05:
        mem["way"] *= -1
    mem["last"] = heard
    m.one += mem["way"] * clip(heard * (.3 + .5 * dare), .005, .08)
    m.two = clip((.35 + .6 * dare) * (1.2 - s["temp"] * 1.4) - 3 * heard, .05, 1)


FAMILIES = {
    "plates": (Plates, plates_hand, {plates_simple: ((.2, 1), (.05, .5), (.3, 1.2)), plates_full: ((.2, 1), (0, 2), (-.2, .3), (.4, 1.2))}),
    "ember": (Ember, ember_hand, {ember_simple: ((.2, 1), (.03, .5), (.3, 1)), ember_full: ((.2, 1), (0, 4), (.5, 1.1), (.2, .95), (.1, 4))}),
    "wheel": (Wheel, wheel_hand, {wheel_simple: ((.3, 1), (.1, .9), (0, .6)), wheel_full: ((.5, 1), (.2, .9), (.2, 1), (.7, 1.4))}),
    "ring": (Ring, ring_hand, {ring_simple: ((.5, 1), (.1, .6), (.1, 1)), ring_full: ((.5, 1), (.1, .6), (.1, 1), (0, 2)), ring_ear: ((.005, .1), (.1, 1), (0, 2))}),
}
CASES = range(6)                                                            # even: cold, odd: half ready; and six different winds


def start(family, kind, act, case):
    m, mem = FAMILIES[family][0](kind, case), {}
    m.move()
    m.end = None
    while not m.end:
        act(m, m.see, mem)
        m.step()
    return m.end, m.time


def every(family, kinds, act):
    total = 0.0
    for kind in kinds:
        for case in CASES:
            end, time = start(family, kind, act, case)
            if end != "running":
                return end, 1e9
            total += time
    return "running", total / len(CASES) / len(kinds)


def tune(job):
    """Try numbers, keep the quickest that always works, with a little room for error."""
    family, kinds, circuit, tries = job
    spans, pick = FAMILIES[family][2][circuit], random.Random(3)
    best, score = None, 1e9
    for i in range(tries):
        n = [clip(v + pick.gauss(0, .07) * (b - a), a, b) for v, (a, b) in zip(best, spans)] if best and i > tries / 2 else [pick.uniform(a, b) for a, b in spans]
        end, time = every(family, kinds, circuit(n))
        if time < score and all(every(family, kinds, circuit([v * k for v in n]))[0] == "running" for k in (.98, 1.02)):
            best, score = n, time
    return best, score


def person(job):
    family, kind, skill, flights = job
    look, wrong, dare = SKILL[skill]
    out, ends = [], {}
    for seed in range(flights):
        pick, state = random.Random(seed), dict(next=0.0)

        def act(m, s, mem):
            if m.time >= state["next"]:
                state["next"] = m.time + look * pick.uniform(.7, 1.3)
                FAMILIES[family][1](m, s, mem, dare, lambda: pick.uniform(1 - wrong, 1 + wrong))
        end, time = start(family, kind, act, seed)
        ends[end] = ends.get(end, 0) + 1
        if end == "running":
            out.append(time)
    worst = max((e for e in ends if e != "running"), key=ends.get, default="")
    return f"{sum(out) / max(len(out), 1):.0f} s {len(out) / flights:.0%} {worst}"


if __name__ == "__main__":
    tunes = [(f, (k,), c, 500) for f, v in FAMILIES.items() for k in v[0].KINDS for c in v[2]] + [(f, tuple(v[0].KINDS), c, 500) for f, v in FAMILIES.items() for c in v[2]]
    hands = [(f, k, s, 60) for f, v in FAMILIES.items() for k in v[0].KINDS for s in SKILL]
    with multiprocessing.Pool(4) as pool:
        later = pool.map_async(tune, tunes, 1)
        people = dict(zip(hands, pool.map(person, hands, 1)))
        tuned = {t[:3]: r for t, r in zip(tunes, later.get())}
    for f, v in FAMILIES.items():
        kinds = tuple(v[0].KINDS)
        names = [c.__name__.split("_")[1] for c in v[2]]
        print(f"\n{f:8}{'new':>30}{'practised':>30}" + "".join(f"{n + ', own':>13}{n + ', any':>13}" for n in names) + "   with another kind's numbers (full)")
        for k in kinds:
            row = f"{k:8}{people[f, k, 'new', 60]:>30}{people[f, k, 'practised', 60]:>30}"
            for c in v[2]:
                own, shared = tuned[f, (k,), c], tuned[f, kinds, c]
                row += f"{own[1]:>11.0f} s" if own[0] else f"{'never':>13}"
                row += f"{every(f, (k,), c(shared[0]))[1]:>11.0f} s" if shared[0] else f"{'none':>13}"
            c = list(v[2])[1]
            for other in kinds:
                n = tuned[f, (other,), c][0]
                if other != k and n:
                    end, time = every(f, (k,), c(n))
                    row += f"   {other}: " + (f"{time:.0f} s" if end == "running" else end)
            print(row)
