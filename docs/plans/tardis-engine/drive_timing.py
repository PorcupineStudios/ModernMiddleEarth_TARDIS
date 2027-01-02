"""Tries every coil layout for a drive whose coils all fire on one beat.

A pulse gains speed when it reaches a coil in step with the beat and loses speed when it is out of step.
Run: python3 drive_timing.py (needs numpy). C is a coil, . is a gap. Results: ../tardis-engine-review.md
"""
import numpy as np

THROTTLES = {"full": 1.0, "half": 0.5, "quarter": 0.25}  # speed squared gained at a coil that is exactly in step
START_SPEED = 1.0  # blocks per beat
SLOWEST = 0.5


def exit_speed(layouts, length, kick):
    """Exit speed of each layout. A layout is a number whose bit x says whether block x is a coil."""
    squared = np.full(len(layouts), START_SPEED ** 2)
    beats = np.zeros(len(layouts))
    started = np.zeros(len(layouts), bool)
    for x in range(length):
        coil = (layouts >> x) & 1 == 1
        beats = np.where(started, beats, 0.0)  # the first coil sets the beat
        gain = kick * np.cos(2 * np.pi * beats)
        squared = np.where(coil, np.maximum(squared + gain, SLOWEST ** 2), squared)
        started |= coil
        beats += 1 / np.sqrt(squared)
    return np.sqrt(squared)


def draw(layout, length):
    return "".join("C" if layout >> x & 1 else "." for x in range(length))


def report(name, layouts, length, scores):
    best = np.array([layouts[scores.argmax()]])
    speeds = "  ".join(f"{t} {exit_speed(best, length, kick)[0]:.2f}" for t, kick in THROTTLES.items())
    print(f"  {name:24} {draw(int(best[0]), length)}  {speeds}")


for length in (8, 12, 16, 20):
    print(f"{length} blocks long")
    layouts = np.arange(1, 1 << length, dtype=np.int64)
    speeds = {t: exit_speed(layouts, length, kick) for t, kick in THROTTLES.items()}
    for t in THROTTLES:
        report(f"best at {t} throttle", layouts, length, speeds[t])
    report("best at all three", layouts, length, np.min([v / v.max() for v in speeds.values()], axis=0))
    even = np.array([sum(1 << x for x in range(first, length, gap)) for gap in range(1, length) for first in range(gap)])
    report("best even gaps, full", even, length, exit_speed(even, length, THROTTLES["full"]))
    every = np.array([(1 << length) - 1])
    report("a coil in every block", every, length, np.ones(1))
