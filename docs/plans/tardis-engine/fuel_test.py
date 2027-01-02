"""Does every fuel have engines it suits? Breeds the six engines of engine_loop.py once on each fuel. See ../tardis-engine-loop.md.

Run: python3 fuel_test.py [generations]      about four minutes on four cores
"""
import multiprocessing
import sys

import engine_loop as loop

# share left unburnt, heat, power, fuel used for the same power, slag in the pipes, pits in the chamber
FUELS = {
    "plain": (1, 1, 1, 1, 0, 0),
    "bright": (.4, 1.15, 1.15, 1.45, 0, .6),                                # catches at once and burns fast, but a tank of it holds little
    "thick": (1.5, 1, .85, .62, 1.0, 0),                                    # a tank of it lasts, but it burns slowly and leaves slag
    "cool": (1, .55, .80, 1.05, 0, -.3),                                    # weak and gentle
}


def one(job):
    fuel, goal, generations = job
    loop.EXTRA["fuel"] = FUELS[fuel]
    x = loop.breed((goal, 1, 8, generations, 120))[None]
    return loop.measure(x, 1, loop.rules(8), 12)[0, loop.GOALS.index(goal)]


if __name__ == "__main__":
    generations = int(sys.argv[1]) if len(sys.argv) > 1 else 20
    jobs = [(f, g, generations) for f in FUELS for g in loop.GOALS]
    with multiprocessing.Pool(4) as pool:
        score = dict(zip(jobs, pool.map(one, jobs, 1)))
    print(f"{'best engine for':16}" + "".join(f"{f:>9}" for f in FUELS))
    for g in loop.GOALS:
        row = [score[f, g, generations] for f in FUELS]
        print(f"{g:16}" + "".join(f"{v / max(row):>9.0%}" for v in row))
