"""Measures console rooms for docs/plans/console-room-research.md: the 1.7.10 TARDIS Mod console rooms (its jar's
assets/tardismod/schema/*.schema unzipped to /tmp/schema; the jar is in TardisTimeTravelAddon/libs), the Capaldi room
and the Create room (run tools/create_room.py first). Prints a markdown table."""
import json, math, collections, sys
sys.path.insert(0, __import__('os').path.dirname(__file__)); import nbt_read as nbtr
INVIS = ('collision', 'console_hull', 'core_casing', 'SchemaComponent', 'Schema:', 'ForceField', 'SchemaCore', 'console', 'repair_core')
def load_tm(name):
    d = nbtr.read(f'/tmp/schema/assets/tardismod/schema/{name}.schema')
    cells = {}
    core = None
    for k, v in d['storage'].items():
        x, y, z = map(int, k.split(','))
        nm = v['tdSchemaBName'].split('.')[-1] + ':' + str(v['tdSchemaBMD'])
        if nm.startswith('SchemaCore'): core = (x, y, z)
        cells[(x, y, z)] = nm
    return cells, core
def load_capaldi():
    d = json.load(open('/home/user/ModernMiddleEarth_TARDIS/tardis/tools/capaldi/room_design.json'))
    cells = {(x, y, z): k for x, y, z, s, k in d['blocks']}
    return cells, (0, 0, 0)
def load_create():
    c = json.load(open('/home/user/ModernMiddleEarth_TARDIS/tardis/tools/create_room/cells.json'))
    return {tuple(map(int, k.split(','))): v.split('[')[0] for k, v in c.items() if v != 'minecraft:air'}, (0, 0, 0)
def solid(n):
    return n is not None and not any(s in n for s in ('console', 'core_casing', 'repair_core', 'lantern', 'chain', 'bars', 'Slab', 'slab', 'grille', 'stairs', 'ladder', 'ForceField', 'collision', 'Schema:', 'SchemaComponent'))
def walk(n):
    # what a player stands on: solid blocks, gratings and stairs (2026-12-09: gratings had been left out)
    return solid(n) or (n is not None and any(s in n.lower() for s in ('grille', 'stairs', 'slab')))
def is_light(n):
    return any(s in n.lower() for s in ('roundel', 'light', 'lantern', 'glow', 'lamp', 'porthole', 'medallion', 'firebox', 'exterior_window'))
def is_feature(n):
    return any(s in n.lower() for s in ('roundel', 'light', 'lantern', 'glass', 'window', 'deco', 'bookshelf', 'pillar', 'copper_casing', 'brass', 'porthole', 'medallion', 'firebox'))
def measure(cells, core, console_d, floor_y):
    xs = [p[0] for p in cells]; ys = [p[1] for p in cells]; zs = [p[2] for p in cells]
    bb = (min(xs), max(xs), min(ys), max(ys), min(zs), max(zs))
    start = (core[0] + 2 if (core[0]+2, floor_y+1, core[2]) not in cells else core[0]+3, floor_y + 1, core[2])
    seen = {start}; q = collections.deque([start])
    while q:
        x, y, z = q.popleft()
        for dx, dy, dz in ((1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,1),(0,0,-1)):
            p = (x+dx, y+dy, z+dz)
            if p in seen or not (bb[0] <= p[0] <= bb[1] and bb[2] <= p[1] <= bb[3] and bb[4] <= p[2] <= bb[5]): continue
            if solid(cells.get(p)): continue
            seen.add(p); q.append(p)
    air = seen
    floors = [p for p in air if walk(cells.get((p[0], p[1]-1, p[2]))) and (p[0], p[1]+1, p[2]) in air]
    fy = collections.Counter(p[1] - 1 for p in floors)
    levels = [y for y, c in fy.items() if c >= 0.05 * len(floors)]
    walls = set()
    for (x, y, z) in air:
        for dx, dz in ((1,0),(-1,0),(0,1),(0,-1)):
            n = cells.get((x+dx, y, z+dz))
            if solid(n): walls.add((x+dx, y, z+dz))
    wallnames = [cells[p] for p in walls]
    feat = sum(is_feature(n) for n in wallnames) / max(1, len(wallnames))
    lights = sum(1 for p, n in cells.items() if is_light(n) and any((p[0]+a, p[1]+b, p[2]+c) in air for a, b, c in ((1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,1),(0,0,-1))))
    pal = collections.Counter(n for p, n in cells.items() if not any(s in n for s in INVIS) and (p in walls or any((p[0]+a, p[1]+b, p[2]+c) in air for a, b, c in ((0,1,0),(0,-1,0),(1,0,0),(-1,0,0),(0,0,1),(0,0,-1)))))
    tot = sum(pal.values())
    top1 = pal.most_common(1)[0][1] / tot; top3 = sum(c for _, c in pal.most_common(3)) / tot
    # radius to the wall at console eye level, every 10 degrees
    radii = []
    for a in range(0, 360, 10):
        r = 1.0
        while r < 40:
            p = (round(core[0] + 0.5 + r * math.cos(math.radians(a)) - 0.5), floor_y + 2, round(core[2] + 0.5 + r * math.sin(math.radians(a)) - 0.5))
            if solid(cells.get(p)) and p not in [(core[0]+i, floor_y+2, core[2]+j) for i in (-1,0,1) for j in (-1,0,1)]: break
            r += 0.25
        radii.append(r)
    rmean = sum(radii) / len(radii); rcv = (sum((r - rmean)**2 for r in radii) / len(radii))**0.5 / rmean
    up = 1
    while not solid(cells.get((core[0] + 2, floor_y + up, core[2] + 2))) and up < 40: up += 1
    mirror = sum(1 for (x, y, z), n in cells.items() if cells.get((2*core[0] - x, y, z)) == n) / len(cells)
    return dict(blocks=len(cells), air=len(air), floor=len(floors), levels=len(levels), level_span=(max(levels)-min(levels)) if levels else 0,
                diameter=round(2*rmean, 1), console_ratio=round(console_d / (2*rmean), 2), wall_cv=round(rcv, 2),
                ceiling=up - 1, height_ratio=round((up - 1) / (2*rmean), 2), palette=len(pal), top1=round(top1, 2), top3=round(top3, 2),
                feature=round(feat, 2), lights=lights, lights_per_100=round(100*lights/max(1, len(floors)), 1), mirror=round(mirror, 2))
res = {}
for n in ('tardisConsoleMain', 'tardisConsoleTenthish'):
    cells, core = load_tm(n)
    # console floor: the floor under the core
    res['1.7.10 ' + n] = measure(cells, (0, 8, 0), 3.0, 7)
cells, core = load_capaldi(); res['Capaldi room (ours)'] = measure(cells, core, 2.6, -1)
cells, core = load_create(); res['Create room (ours)'] = measure(cells, core, 3.6, -1)
keys = list(next(iter(res.values())).keys())
print('| measure | ' + ' | '.join(res) + ' |')
for k in keys:
    print(f'| {k} | ' + ' | '.join(str(v[k]) for v in res.values()) + ' |')
