"""Heat spreads to what is near, and hot liquid wears the pipes it runs through. See ../tardis-engine-loop.md.

A small floor plan of blocks. The chamber makes heat; blocks that touch share it; air takes a little. A coolant loop leaves the chamber hot, runs
through its pipes in order and comes back. Each pipe warms or cools towards the liquid in it and wears faster the hotter it is.
All numbers are invented. Run: python3 heat_test.py
"""
STEP, SECONDS = 0.05, 1500.0
# C chamber, p coolant pipe, F fins (they cool whatever touches them), T fuel tank, D detector, . air
PLANS = {                                                               # four blocks of fins each, so only the place differs
    "fins at the far end": ["............", ".C.........F", ".ppppppppppF", ".p........pF", ".ppppppppppF", "....TD......"],
    "fins right at the chamber": ["..F.........", ".CpF........", ".Fpppppppppp", ".pF........p", ".ppppppppppp", "....TD......"],
    "fins spread along the pipes": ["............", ".C.F....F...", ".pppppppppp.", ".p........p.", ".pppppppppp.", ".F....F.TD.."],
    "short loop": ["..F.........", ".CpF........", ".ppF........", ".F..........", "............", "....TD......"],
    "tank and detector against the chamber": [".D..........", "TC.........F", ".ppppppppppF", ".p........pF", ".ppppppppppF", "............"],
}
POWER, WALL, TOUCH, AIR, FIN = 60.0, 12.0, .25, .012, .9


def path(plan):
    """The coolant pipes in order, starting beside the chamber."""
    cells = {(x, y): c for y, row in enumerate(plan) for x, c in enumerate(row) if c != "."}
    chamber = next(p for p, c in cells.items() if c == "C")
    pipes = {p for p, c in cells.items() if c == "p"}
    near = lambda p: [(p[0] + 1, p[1]), (p[0], p[1] - 1), (p[0], p[1] + 1), (p[0] - 1, p[1])]
    best = []

    def walk(at, seen):
        nonlocal best
        if len(seen) > len(best):
            best = list(seen)
        for q in near(at):
            if q in pipes and q not in seen:
                walk(q, seen + [q])
    for p in near(chamber):
        if p in pipes:
            walk(p, [p])
    return cells, chamber, best, near


def run(plan, hold=None, pump=1.0, bursts=False, round_again=False):
    """`hold`: a gauge on the last pipe of the hot side and a valve that lets liquid go on only when it is cooler than this.
    `round_again`: instead of stopping, the hot liquid goes back to the chamber past the nearest fins."""
    cells, chamber, pipes, near = path(plan)
    temp = {p: 20.0 for p in cells}
    water = [20.0] * len(pipes)
    gate = min(4, len(pipes) - 1)
    wear, hottest, peak, time = {p: 0.0 for p in pipes}, 0.0, 0.0, 0.0
    while time < SECONDS:
        change = {p: 0.0 for p in cells}
        for p, c in cells.items():
            for q in near(p):
                if q in cells and p < q:
                    flow = TOUCH * (temp[p] - temp[q]) * (FIN * 4 if "F" in (c, cells[q]) else 1)
                    change[p] -= flow
                    change[q] += flow
            change[p] -= (1.6 if c == "F" else AIR) * (temp[p] - 20)
        change[chamber] += POWER * (2.5 if bursts and time % 300 > 240 else 1)
        go = pump if hold is None or water[gate] < hold else .15 * pump
        rate = min(go * STEP * 3, .9)                                        # share of each pipe's liquid that moves on to the next
        turn = round_again and hold is not None and water[gate] >= hold
        rates = [min(pump * STEP * 3, .9) if turn and i <= gate else rate for i in range(len(pipes))]
        back = (water[gate] * rates[0] + water[-1] * rate) / (rates[0] + rate) if turn else water[-1]
        first = back + (temp[chamber] - back) * .6                 # what comes back picks up heat in the chamber
        change[chamber] -= (first - back) * rates[0] / STEP
        moved_on = [first] + water[:-1]
        water = [w + (m - w) * k for w, m, k in zip(water, moved_on, rates)]
        for i, p in enumerate(pipes):
            swap = 1.2 * (water[i] - temp[p])
            change[p] += swap
            water[i] -= swap * STEP
            wear[p] += max(water[i] - 40, 0) ** 2 / 1e5 * STEP + .0002 * STEP
        for p, c in cells.items():
            temp[p] += change[p] * STEP / (WALL if c == "C" else 4 if c == "T" else 1.5)
        hottest, peak, time = max(hottest, max(water)), max(peak, temp[chamber]), time + STEP
    others = {c: max((temp[p] for p, k in cells.items() if k == c), default=0) for c in "TD"}
    return peak, hottest, sum(wear.values()), max(wear.values()), others["T"], others["D"], len(pipes)


if __name__ == "__main__":
    print(f"{'':52}{'chamber':>9}{'hottest liquid':>16}{'wear, all pipes':>17}{'worst pipe':>12}{'tank':>7}{'detector':>10}{'pipes':>7}")
    show = lambda name, r: print(f"{name:52}{r[0]:>9.0f}{r[1]:>16.0f}{r[2]:>17.1f}{r[3]:>12.2f}{r[4]:>7.0f}{r[5]:>10.0f}{r[6]:>7}")
    for name, plan in PLANS.items():
        show(name, run(plan))
    print("\nwith a minute of 2.5 times the power every five minutes")
    for name in ("fins right at the chamber", "fins spread along the pipes"):
        show(name, run(PLANS[name], bursts=True))
        show("  a valve stops it while over 60", run(PLANS[name], 60, bursts=True))
        show("  a valve sends it round again while over 60", run(PLANS[name], 60, bursts=True, round_again=True))
