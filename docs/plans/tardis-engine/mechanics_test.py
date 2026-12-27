"""Tests three machine rules borrowed from real machines, to see whether copying one pattern still wins.

Run: python3 mechanics_test.py (needs numpy). Results: ../tardis-engine-mechanics.md
"""
import itertools

import numpy as np

THROTTLES = (1.0, 0.5, 0.25)

# 1. Staged engine, after compound steam engines. Pressure falls stage by stage. A stage of n cells swallows n times its
# inlet pressure, and the same flow passes every stage, so the sizes set the pressures.
CORE_PRESSURE = 16.0
OUTSIDE_PRESSURE = 1.0
CORE_FLOW = 64.0  # most the core can supply; without this limit one huge first stage always gives the most power
RATIO_LOSS = 0.12  # share of work lost per extra unit of pressure ratio taken in one stage
DRAG = 0.6         # power lost to friction per cell


def staged(sizes, throttle=1.0):
    """Power and fuel flow. The first stage sets the flow; later stages only decide what is done with it."""
    flow = sizes[0] * CORE_PRESSURE * throttle
    inlet = [flow / n for n in sizes] + [OUTSIDE_PRESSURE]
    power = -DRAG * sum(sizes)
    for before, after in zip(inlet, inlet[1:]):
        ratio = before / after
        work = flow * np.log(ratio)
        power += work / (1 + RATIO_LOSS * (ratio - 1)) if ratio > 1 else work
    return power, flow


def layouts(cells):
    """Stage sizes that never shrink. Shrinking is not worth searching: the smaller stage would push back on the one before."""
    for stages in range(1, 6):
        for sizes in itertools.product(range(1, 21), repeat=stages):
            if sum(sizes) <= cells and sizes[0] * CORE_PRESSURE <= CORE_FLOW and all(a <= b for a, b in zip(sizes, sizes[1:])):
                yield sizes


def staged_report():
    print("staged engine: stage sizes, power at full / half / quarter throttle, power per fuel at full")

    def show(name, sizes):
        power = [staged(sizes, t)[0] for t in THROTTLES]
        print(f"  {name:28} {str(sizes):22} {power[0]:6.0f} {power[1]:6.0f} {power[2]:6.0f}  {power[0] / staged(sizes)[1]:.2f}")

    for cells in (12, 24, 36):
        print(f" {cells} cells")
        options = list(layouts(cells))
        show("most power", max(options, key=lambda s: staged(s)[0]))
        show("most power at quarter", max(options, key=lambda s: staged(s, 0.25)[0]))
        show("most power per fuel", max(options, key=lambda s: staged(s)[0] / staged(s)[1]))
        even = [s for s in options if len(s) > 1 and len(set(s)) == 1]
        show("one stage only", max((s for s in options if len(s) == 1), key=lambda s: staged(s)[0]))
        show("best with equal stages", max(even, key=lambda s: staged(s)[0]))


# 2. Shaft that shakes, after ship engine crankshafts. Weights on a springy shaft have natural speeds, and running near one shakes.
WEIGHTS = {"c": 1.0, "F": 6.0, "g": 0.3}  # cell, flywheel, light gear
STIFFNESS = 400.0
ORDERS = (1, 2, 3)  # pushes per turn
SPEEDS = np.arange(2.0, 20.01, 0.25)
MARGIN = 0.1  # a speed this close to a natural speed is unusable


def clear_speeds(shaft):
    inertia = np.array([WEIGHTS[b] for b in shaft])
    n = len(shaft)
    spring = np.zeros((n, n))
    for i in range(n - 1):
        spring[i:i + 2, i:i + 2] += STIFFNESS * np.array([[1, -1], [-1, 1]])
    scale = 1 / np.sqrt(inertia)
    natural = np.sqrt(np.clip(np.linalg.eigvalsh(spring * scale[:, None] * scale[None, :]), 0, None))[1:]
    critical = np.array([w / order for w in natural for order in ORDERS])
    return ~(np.abs(SPEEDS[:, None] / critical[None, :] - 1) < MARGIN).any(axis=1)


def widest(clear):
    best = run = end = 0
    for i, ok in enumerate(clear):
        run = run + 1 if ok else 0
        if run > best:
            best, end = run, i
    return (best, SPEEDS[end - best + 1], SPEEDS[end]) if best else (0, 0, 0)


def shaft_report():
    print("shaft: widest band of smooth speeds, out of 2 to 20 turns a second")
    for cells in (3, 4, 6, 8):
        print(f" {cells} cells")
        width, low, high = widest(clear_speeds("c" * cells))
        print(f"  cells only                 {'c' * cells:12} {low:5.2f} to {high:5.2f}")
        found = {}
        for flywheels in (0, 1, 2):
            for spots in itertools.combinations(range(cells + flywheels), flywheels):
                shaft = "".join("F" if i in spots else "c" for i in range(cells + flywheels))
                found[shaft] = widest(clear_speeds(shaft))
        for name, pick in (("widest", max), ("worst place, 2 flywheels", min)):
            pool = {s: v for s, v in found.items() if pick is max or s.count("F") == 2}
            shaft = pick(pool, key=lambda s: pool[s][0])
            print(f"  {name:26} {shaft:12} {pool[shaft][1]:5.2f} to {pool[shaft][2]:5.2f}")


# 3. Timed drive with focusing, after particle accelerators. Coils spread the pulse, most when it is slow. Lenses squeeze it back.
SPREAD_LIMIT = 1.0


def drive(length, kick):
    """Every layout of gap (0), coil (1), lens (2). A pulse that spreads past the limit hits the wall."""
    count = 3 ** length
    digits = np.arange(count)
    squared, beats, spread = np.ones(count), np.zeros(count), np.zeros(count)
    started, alive = np.zeros(count, bool), np.ones(count, bool)
    for x in range(length):
        block = digits // 3 ** x % 3
        beats = np.where(started, beats, 0.0)
        gain = kick * np.cos(2 * np.pi * beats)
        coil = block == 1
        spread = np.where(coil, spread + 0.45 / squared ** 0.5, spread)
        spread = np.where(block == 2, np.maximum(spread - 0.8, 0), spread)
        alive &= spread <= SPREAD_LIMIT
        squared = np.where(coil, np.maximum(squared + gain, 0.25), squared)
        started |= coil
        beats += 1 / np.sqrt(squared)
    return np.where(alive & started, np.sqrt(squared), 0)


def drive_report():
    print("timed drive with lenses: C coil, L lens, . gap")
    for length in (6, 9, 12, 14):
        full, gentle = drive(length, 1.0), drive(length, 0.25)

        def text(i):
            return "".join(".CL"[i // 3 ** x % 3] for x in range(length))

        repeats = [i for i in np.argsort(-full)[:200000] if any(
            text(i) == (text(i)[:p] * length)[:length] for p in range(1, length // 2 + 1))] if length <= 12 else []
        a, b = full.argmax(), gentle.argmax()
        both = np.minimum(full / full.max(), gentle / gentle.max()).argmax()
        print(f"  {length:2} all-round {text(both)} full {full[both]:.2f} gentle {gentle[both]:.2f}")
        print(f"     full {text(a)} {full[a]:.2f} (gentle {gentle[a]:.2f})   gentle {text(b)} {gentle[b]:.2f} (full {full[b]:.2f})"
              + (f"   best repeat {text(repeats[0])} {full[repeats[0]]:.2f}" if repeats else ""))


if __name__ == "__main__":
    staged_report()
    shaft_report()
    drive_report()
