"""Landing with too little power, and what a shortage does to parts that cope, shut off or get hurt. See ../tardis-dematerializing.md.
All numbers are invented: only comparisons mean anything. Run: python3 lowpower_test.py      (a few seconds)
"""
import random

STEP = .25
# engines of the same size: how fast they follow what is asked (seconds), and what is left of them when the ship has slowed down to land
ENGINES = {"pot chamber": (12, 1), "sealed chamber": (25, 1), "twin chamber": (5, 1), "plates": (45, 1), "ember": (0, 1), "vortex wheel": (0, .25), "ring": (1, 1)}
POWER, IDLE = 12.0, .35                                                     # full power, and how hard an engine runs while the ship slows down


class Supply:
    def __init__(self, engine, health, cells, dump=True):
        self.follow, slow = ENGINES[engine]
        self.top, self.cells, self.store = POWER * health * slow, cells, 40.0 * cells
        self.load = 1.0 if self.follow == 0 else IDLE
        self.ring = 90.0 * health if engine == "ring" and dump else 0.0     # a ring can let everything go at once

    def give(self, ask):
        want = min(ask / max(self.top, .01), 1)
        self.load = 1.0 if self.follow == 0 else self.load + (want - self.load) * min(STEP / self.follow, 1)
        got = min(self.top * self.load, ask)
        for pot, rate in (("store", self.cells * 1.5), ("ring", 60)):
            more = min(ask - got, rate, getattr(self, pot) / STEP)
            setattr(self, pot, getattr(self, pot) - more * STEP)
            got += more
        return got


def slam(s):
    """Everything at once. A breaker lets go when there isn't enough: nothing happens, nothing breaks."""
    time = 0.0
    for attempt in range(3):
        put = 0.0
        for _ in range(int(3 / STEP)):
            put += s.give(24) * STEP
            time += STEP
        if put >= 54:
            return "lands", time, 3
        time += 15
        for _ in range(int(15 / STEP)):
            s.give(6)                                                       # keep the engine warm while the breaker resets
    return "stays out", time, 0


def fade(s):
    """Slides across bit by bit. Less power only makes it slower, until it is too little to hold: then the ship is half here and half there."""
    time = done = weak = 0.0
    while done < 1 and time < 200:
        got = s.give(6)
        done += min(got / 6, 1) / 22 * STEP
        weak = weak + STEP if got < 2 and done > .1 else 0.0
        if weak > 5:
            return "damaged", time, 0
        time += STEP
    return ("lands", time, 8) if done >= 1 else ("stays out", time, 0)


def line(s):
    """Throws a line to the ground and reels itself in. Little power, always gets there, but it drifts while it waits."""
    time = done = 0.0
    while done < 1 and time < 240:
        done += s.give(4) / 4 / 40 * STEP
        time += STEP
    return ("lands", time, 1 + max(time - 40, 0) * .3) if done >= 1 else ("stays out", time, 0)


def cut(s):
    """Burns a hole and goes through. The hole must be held open."""
    time = opened = 0.0
    while opened < 1 and time < 60:
        got = s.give(16)
        opened += max(got - 5, 0) / 60 * STEP
        time += STEP
    if opened < 1:
        return "stays out", time, 0
    for _ in range(int(4 / STEP)):
        time += STEP
        if s.give(8) < 6:
            return "damaged", time, 0
    return "lands", time, 5


def drop(s):
    """No power at all: slow down until the vortex lets go of you. Always works, never gently."""
    return "hard landing", 12.0, 45


WAYS = {"slam": slam, "fade": fade, "line": line, "cut": cut, "drop": drop}

# ---- a shortage. Each system: what it uses, how much it matters for speed, and the least it needs
SYSTEMS = {"thrust": (6.0, 1), "turning": (2.0, 0), "shield": (2.5, 0), "detector": (1.0, 0), "engine pump": (1.0, 0), "cooling pump": (1.0, 0)}
REACT = {"copes": (.85, 0, 0), "shuts off": (1.0, .6, 0), "gets hurt": (1.2, 0, .6)}   # how well it works at full power, below what it stops, below what it is harmed


def shortage(kind, who, left, seed, seconds=40):
    """Power drops to `left` of what is needed. Who: nobody, someone at the switches, or wiring that sheds loads in the order you chose."""
    pick = random.Random(seed)
    kinds = {n: kind if kind != "mixed" else {"thrust": "copes", "turning": "copes", "engine pump": "copes", "cooling pump": "copes"}.get(n, pick.choice(["shuts off", "gets hurt"])) for n in SYSTEMS}
    order = ["detector", "shield", "turning"]                              # what you can do without for a while
    on, harm, low, broken, work, stopped = {n: True for n in SYSTEMS}, {n: 0.0 for n in SYSTEMS}, {n: 0.0 for n in SYSTEMS}, set(), {n: 0.0 for n in SYSTEMS}, set()
    supply, clock = sum(v[0] for v in SYSTEMS.values()) * left, 0.0
    next_look = {"nobody": 1e9, "new": 7.0, "practised": 2.5, "wired": .5}[who]
    while clock < seconds:
        need = sum(SYSTEMS[n][0] for n in SYSTEMS if on[n] and n not in broken and n not in stopped)
        share = min(supply / max(need, .01), 1)
        if clock >= next_look and share < .9:
            for n in order:
                if on[n]:
                    on[n] = False
                    break
            next_look = clock + {"new": 4.0, "practised": 1.5, "wired": .5}[who]
        for n in SYSTEMS:
            if not on[n] or n in broken or n in stopped:
                continue
            good, stops, hurts = REACT[kinds[n]]
            work[n] += good * share * STEP
            low[n] = low[n] + STEP if share < stops else 0.0
            if low[n] > 5:
                stopped.add(n)                                              # it has to be started again by hand afterwards
            if share < hurts:
                harm[n] += (hurts - share) * STEP
                if harm[n] > 2.5:
                    broken.add(n)
        clock += STEP
    return work["thrust"] / seconds, len(broken), len(stopped)


if __name__ == "__main__":
    for cells in (0, 2, 6, 12):
        print(f"\nlanding, {cells} power cells" + "".join(f"\n{'':16}" if i == 0 else "" for i in range(1)) + "".join(f"{w + ', ' + h:>24}" for w in list(WAYS)[:4] for h in ("full", "worn", "nearly dead")))
        for e in ENGINES:
            row = ""
            for w in list(WAYS)[:4]:
                for health in (1, .6, .2):
                    end, time, miss = WAYS[w](Supply(e, health, cells))
                    row += f"{end + (f' {time:.0f}s ~{miss:.0f}' if end == 'lands' else ''):>24}"
            print(f"{e:16}{row}")
    print("\nshortage of 40 s: thrust kept, broken, stopped" + "\n" + f"{'':12}" + "".join(f"{f'{l:.0%} left, ' + w:>24}" for l in (.75, .5, .25) for w in ("nobody", "new", "practised", "wired")))
    for kind in ("copes", "shuts off", "gets hurt", "mixed"):
        row = ""
        for left in (.75, .5, .25):
            for who in ("nobody", "new", "practised", "wired"):
                runs = [shortage(kind, who, left, s) for s in range(20)]
                a, b, c = (sum(r[i] for r in runs) / len(runs) for i in range(3))
                row += f"{f'{a:.0%} {b:.1f} {c:.1f}':>24}"
        print(f"{kind:12}{row}")
