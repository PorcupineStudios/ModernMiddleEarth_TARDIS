"""One bigger engine or two half-size ones? See ../tardis-engine-parts.md.

Both ships make the same power when all is well. The pair weighs more, because two small engines need more casing, pipes and
valves than one of the same power. An event hits one engine. One person, reacting in 8 seconds, looks after both and deals with
one engine at a time. When an engine is lost the ship goes on at half speed.
Run: python3 engines_test.py [flights]
"""
import multiprocessing
import random
import sys

import designs_test as designs
import events_test as events

SMALL = 0.6                        # weight of a half-size engine's parts, next to the full-size one
TRIPS = {"medium": 12.0, "long": 30.0, "very long": 60.0}
BUILDS = {"high output": ("AB", True, 1.0, 0.0), "balanced": ("AB", True, 0.6, 200.0)}


def fly(job):
    build, count, trip, flights = job
    design = BUILDS[build]
    parts = designs.weight(design) - designs.HULL
    speed = design[2] / (designs.HULL + (parts if count == 1 else 2 * SMALL * parts))

    class Built(events.Ship):
        length = 1e9               # running short of power is judged by the distance here
    Built.pipes, Built.valves, Built.usual, Built.tank = design
    arrived, limped, seconds = 0, 0, 0.0
    for seed in range(flights):
        pick = random.Random(seed)
        ships = [Built(seed * 2 + i, ["crack"]) for i in range(count)]
        for s in ships:
            s.starts = []
        at = pick.uniform(5, 60)
        while at < 6000:
            pick.choice(ships).starts.append((at, pick.choice(events.KINDS)))
            at += pick.uniform(0.5, 1.5) * designs.EVERY
        for s in ships:
            s.starts = s.starts or [(1e9, "crack")]
        acts = [designs.crew(s)[1] for s in ships]
        went, time, busy = 0.0, 0.0, None
        while went < TRIPS[trip] and any(not s.end for s in ships):
            if busy is None or ships[busy].end or not any(ships[busy].level.values()):
                hurt = [i for i, s in enumerate(ships) if not s.end and any(s.level[k] > events.SEEN[k] for k in events.KINDS)]
                busy = hurt[0] if hurt else busy
            for i, s in enumerate(ships):
                if not s.end:
                    if busy is None or i == busy or ships[busy].end:
                        acts[i]()
                    s.step()
            time += events.STEP
            went += speed * events.STEP * sum(not s.end for s in ships) / count
        done = went >= TRIPS[trip]
        arrived += done
        limped += done and any(s.end for s in ships)
        seconds += time if done else 0.0
    return arrived / flights, limped / flights, seconds / max(arrived, 1)


if __name__ == "__main__":
    flights = int(sys.argv[1]) if len(sys.argv) > 1 else 40
    jobs = [(b, n, t, flights) for b in BUILDS for n in (1, 2) for t in TRIPS]
    with multiprocessing.Pool() as pool:
        results = pool.map(fly, jobs, 1)
    for (b, n, t, _), (arrived, limped, seconds) in zip(jobs, results):
        print(f"{b:9} {'one engine ' if n == 1 else 'two of half'} {t:10} {arrived:4.0%} arrive, {limped:4.0%} on one engine, {seconds:5.0f} s")
