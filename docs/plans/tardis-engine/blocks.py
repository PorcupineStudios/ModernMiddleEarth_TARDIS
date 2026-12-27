"""Test model of the TARDIS engine's block rules. `python3 blocks.py` prints the example engines. Example numbers only."""
CORE, SPINE, CELL, SURGE, STEADY, RECYCLER, FIN = "O=CSTRF"
NUM = dict(cell=(2, 2, 1), surge=(8, 12, 6), steady=(4, 3, 2), feeds=2, recycled=.25, fin=4, store=50)  # power, Artron/s, heat/s

ENGINES = {  # seen from above: O core, = spine, C cell, S surge feed, T steady feed, R recycler, F fins
    "Starter": ["..TCF", ".O==.", "..FCT"],
    "Sprinter": [".SCSCS", "O=====", ".SCSCS"],
    "Long-hauler": [".FRFRF", ".TCTCT", "O=====", ".TCTCT", ".FRFRF"],
}

def parts(rows):
    return {(x, y): c for y, r in enumerate(rows) for x, c in enumerate(r) if c != "."}

def near(p):
    x, y = p
    return [(x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)]

def measure(g):
    live, todo = set(), [p for p, c in g.items() if c == CORE][:1]
    while todo:                                   # the spine runs out from the core
        p = todo.pop()
        if p not in live:
            live.add(p); todo += [q for q in near(p) if g.get(q) == SPINE]
    on = {p for p, c in g.items() if c == CELL and any(q in live for q in near(p))}
    work, power, artron, heat = live | on, 0, 0, 0
    for p in on:
        feeds = [q for q in near(p) if g.get(q) in (SURGE, STEADY)]
        feeds = sorted(feeds, key=lambda q: g[q] != SURGE)[:NUM["feeds"]]
        w, a, h = NUM["cell"]
        for q in feeds:
            k = NUM["surge" if g[q] == SURGE else "steady"]
            w, a, h = w + k[0], a + k[1], h + k[2]; work.add(q)
        rec = [q for q in near(p) if g.get(q) == RECYCLER]
        if rec: a *= 1 - NUM["recycled"]; work.add(rec[0])
        power, artron, heat = power + w, artron + a, heat + h
    fins, grew = set(), True
    while grew:                                   # fins cool what they touch, and pass heat along to other fins
        new = {p for p, c in g.items() if c == FIN and p not in fins and any(q in work or q in fins for q in near(p))}
        fins |= new; grew = bool(new)
    cool = NUM["fin"] * sum(any(q not in g for q in near(p)) for p in fins)
    net = heat - cool
    return dict(blocks=len(g), power=power, artron=artron, per=round(power / artron, 2) if artron else 0, heat=heat,
                cool=cool, lasts=None if net <= 0 else round(NUM["store"] * len(g) / net))

if __name__ == "__main__":
    for n, r in ENGINES.items(): print(n, measure(parts(r)))
    g = parts(ENGINES["Sprinter"]); del g[(3, 1)]; print("Sprinter, middle spine block destroyed", measure(g))
