"""Do invented shields beat the obvious ones? See ../tardis-dangers.md.

A beat throws a few kinds of damage at the ship (dangers.VALUES). An emitter's field takes its share and costs power while it is on,
and more each time it starts. A material in front of the emitter is a filter: the field then stops what that material stops. A
field stops only so much, so something nearly always gets past, which is the hull's problem (hull_test.py).
All numbers are test numbers. Needs numpy. Run: python3 shield_test.py
"""
import collections
import itertools

from dangers import DANGERS, VALUES
from variety_test import CELL, SPEED, trips

# filter: how much of each kind of damage the field stops a beat
FILTERS = {
    "iron": dict(force=3, wear=2, life=1),
    "copper": dict(force=1, wear=1, echo=3),
    "glass": dict(charge=4, life=3, wear=1),
    "cork": dict(heat=3, force=2),
}
PULSE, SURGE = 2.0, 8              # seconds of field a beat needs; power to start the field each time


def beats(paths, speed=SPEED):
    """Per trip: the seconds it takes and the dangers that hit, in order."""
    out = []
    for masks, path, _ in paths:
        clock, hits, time = collections.Counter(), [], 0.0
        for a, b in zip(path, path[1:]):
            step = CELL * ((a[0] - b[0]) ** 2 + (a[1] - b[1]) ** 2) ** .5 / speed
            time += step
            for name, d in DANGERS.items():
                clock[name] = clock[name] + step if masks[name][b] else max(clock[name] - step, 0)
                if clock[name] >= d["beat"]:
                    clock[name] -= d["beat"]
                    hits.append(name)
        out.append((time, hits))
    return out


def field(filters):
    """A bare emitter stops a little of everything. Two filters share the field."""
    if not filters:
        return collections.defaultdict(lambda: 1)
    out = collections.Counter()
    for m in filters:
        for kind, n in FILTERS[m].items():
            out[kind] += n / len(filters)
    return out


def past(danger, stops):
    return sum(max(abs(n) - stops[kind], 0) for kind, n in VALUES[danger].items())


def fly(flights, setting, when):
    """Damage that gets past and power used, a trip. setting(danger) gives the filters in front of the emitter for that danger."""
    through = power = 0.0
    for time, hits in flights:
        power += time if when == "always" else (PULSE + SURGE) * len(hits) if when == "timed" else 0
        through += sum(past(d, field(setting(d)) if when else collections.Counter()) for d in hits)
    return through / len(flights), power / len(flights)


if __name__ == "__main__":
    flights = beats(trips(30)[0])
    sets = [()] + [(m,) for m in FILTERS] + list(itertools.combinations(FILTERS, 2))
    best = {d: min(sets, key=lambda f: past(d, field(f))) for d in DANGERS}
    print("best filter for each danger: " + "; ".join(f"{d}: {' + '.join(f) or 'none'}, {past(d, field(f)):.1f} of {past(d, collections.Counter()):.0f} gets past" for d, f in best.items()))
    rows = [("no shield", lambda d: (), None), ("bare emitter, always on", lambda d: (), "always"), ("bare emitter, timed", lambda d: (), "timed")]
    rows += [(f"{' + '.join(f)}, timed", lambda d, f=f: f, "timed") for f in sets[1:]]
    rows += [("filters swapped to suit each danger, always on", lambda d: best[d], "always"), ("filters swapped to suit each danger, timed", lambda d: best[d], "timed")]
    for name, setting, when in rows:
        t, p = fly(flights, setting, when)
        print(f"  {name:48}{t:5.1f} gets past, power {p:4.0f}")
