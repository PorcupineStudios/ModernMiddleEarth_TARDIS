"""Makes the engine's textures, models, block states, loot, recipes and words. Run: python3 engine/tools/engine_assets.py"""
import json, os, random
from PIL import Image
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources')
ID = 'tardis_engine'
A, D = f'{ROOT}/assets/{ID}', f'{ROOT}/data/{ID}'
DIRS = ['down', 'up', 'north', 'south', 'west', 'east']

def put(path, o):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(o, f, indent=2); f.write('\n')

def save(name, img, kind='block'):
    p = f'{A}/textures/{kind}/{name}.png'; os.makedirs(os.path.dirname(p), exist_ok=True); img.save(p)

def sheet(base, seed, spread=5, streak=3):
    """Brushed metal that tiles on all sides, so a wall of it has no seams."""
    r = random.Random(seed); im = Image.new('RGBA', (16, 16)); rows = [r.randint(-streak, streak) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            d = rows[y] + r.randint(-spread, spread)
            im.putpixel((x, y), tuple(max(0, min(255, c + d)) for c in base[:3]) + (255,))
    return im

def mul(c, f): return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (255,)
def rect(im, x0, y0, x1, y1, c):
    for y in range(y0, y1):
        for x in range(x0, x1): im.putpixel((x, y), tuple(c[:3]) + (255,))

STEEL, DARK, BRASS = (74, 86, 98), (52, 60, 72), (176, 136, 70)
COPPER, WOOL, TEAL = (188, 104, 66), (206, 198, 176), (64, 196, 190)
wall = sheet(STEEL, 1); save('tank_wall', wall)
thick = sheet(DARK, 2); save('thick_tank_wall', thick)
trim = sheet(BRASS, 3, 7, 0)
for i in range(16):
    for y, f in ((0, 1.25), (3, .6), (4, .6)):
        trim.putpixel((i, y), mul(trim.getpixel((i, y)), f))
for x in (3, 11):
    for (dx, dy, f) in ((0, 1, 1.45), (1, 1, 1.2), (0, 2, 1.1), (1, 2, .6)): trim.putpixel((x + dx, dy), mul(BRASS, f))
save('trim', trim)
crack = Image.new('RGBA', (16, 16)); r = random.Random(5)
for sx, sy, n in ((8, 8, 9), (7, 7, 9), (9, 7, 8), (8, 9, 7)):
    x, y = sx, sy; dx, dy = (1 if sx > 7 else -1), (1 if sy > 7 else -1)
    for _ in range(n):
        if 0 <= x < 16 and 0 <= y < 16: crack.putpixel((x, y), (16, 14, 18, 255))
        x += dx if r.random() < .6 else 0; y += dy if r.random() < .6 else 0
rect(crack, 6, 6, 10, 10, (16, 14, 18)); save('crack', crack)

def pipe(name, base, band, seed, deco=None):
    im = sheet(base, seed)
    for i in range(16):
        im.putpixel((i, 4), mul(im.getpixel((i, 4)), .65)); im.putpixel((i, 11), mul(im.getpixel((i, 11)), .55))
        im.putpixel((i, 6), mul(im.getpixel((i, 6)), 1.25))
    if deco: deco(im)
    save(name, im)
    e = sheet(band, seed + 50)
    for i in range(16):
        for k in (0, 15): e.putpixel((i, k), mul(band, .7)); e.putpixel((k, i), mul(band, .7))
    save(name + '_band', e)
pipe('pipe', (122, 130, 136), BRASS, 11)
def fins(im):
    for x in range(1, 16, 3):
        for y in range(16): im.putpixel((x, y), mul(COPPER, 1.35)); im.putpixel((x + 1 if x < 15 else 0, y), mul(COPPER, .6))
pipe('thermal_reactive_pipe', COPPER, mul(COPPER, .8), 12, fins)
def wrap(im):
    for y in range(16):
        for x in range(16):
            if (x + y) % 5 == 0: im.putpixel((x, y), mul(WOOL, .78))
pipe('insulated_pipe', WOOL, (120, 110, 96), 13, wrap)
side = sheet(DARK, 21); rect(side, 2, 2, 14, 14, mul(STEEL, 1.1)); rect(side, 3, 3, 13, 13, mul(DARK, .8))
def face(name, f):
    im = side.copy(); f(im); save(name, im)
face('valve_open', lambda i: (rect(i, 4, 7, 12, 9, (90, 210, 110)),))
face('valve_shut', lambda i: (rect(i, 7, 4, 9, 12, (214, 70, 56)),))
def arrow(c):
    def f(i):
        for k in range(4): rect(i, 7 - k, 5 + k, 9 + k, 6 + k, c)
        rect(i, 7, 9, 9, 12, c)
    return f
face('pump_on', arrow(TEAL)); face('pump_off', arrow((110, 118, 126)))
def mesh(i):
    for y in range(4, 12):
        for x in range(4, 12): i.putpixel((x, y), mul(WOOL, 1 if (x + y) % 2 else .55))
face('filter_side', mesh)
def slots(i):
    for y in (4, 7, 10): rect(i, 4, y, 12, y + 2, (14, 14, 18))
face('release_side', slots)
ins = sheet(WOOL, 31, 7)
for y in range(16):
    for x in range(16):
        if x % 8 == 0 or y % 8 == 0: ins.putpixel((x, y), mul(WOOL, .72))
save('insulation', ins)
scr = Image.new('RGBA', (16, 16), (14, 26, 30, 255))
for i in range(16):
    for k in (0, 1, 14, 15): scr.putpixel((i, k), mul(BRASS, .9)); scr.putpixel((k, i), mul(BRASS, .9))
save('sensor_screen', scr); save('sensor_side', sheet(BRASS, 41))
for lit in (0, 1):
    c = TEAL if lit else (44, 78, 84)
    t = side.copy()
    for y in range(16):
        for x in range(16):
            if 9 <= (x - 7.5) ** 2 + (y - 7.5) ** 2 < 22: t.putpixel((x, y), mul(c, 1.0))
            elif (x - 7.5) ** 2 + (y - 7.5) ** 2 < 9: t.putpixel((x, y), mul(c, 1.25 if lit else .8))
    save('artron_tap' + '_lit' * lit, t)
    con = sheet((96, 84, 60), 51)
    for i in range(16):
        for k in (7, 8): con.putpixel((i, k), mul(c, 1.2)); 
    save('conduit' + '_lit' * lit, con)
    lamp = sheet((226, 214, 160) if lit else (92, 88, 72), 61, 6)
    for i in range(16):
        for k in (0, 15): lamp.putpixel((i, k), mul(BRASS, .9)); lamp.putpixel((k, i), mul(BRASS, .9))
    save('artron_lamp' + '_lit' * lit, lamp)
gunk = Image.new('RGBA', (16, 16)); r = random.Random(71)
for y in range(16):
    for x in range(16):
        v = r.randint(-12, 12); gunk.putpixel((x, y), (48 + v, 40 + v, 22 + v // 2, 255 if r.random() < .8 else 190))
save('gunk', gunk)
hatch = wall.copy()
for y in range(16):
    for x in range(16):
        q = (x - 7.5) ** 2 + (y - 7.5) ** 2
        if q < 42: hatch.putpixel((x, y), mul(BRASS, .95 + .25 * (x < 7)) if q > 27 else mul(STEEL, 1.12))
rect(hatch, 7, 3, 9, 13, mul(BRASS, 1.15)); rect(hatch, 3, 7, 13, 9, mul(BRASS, 1.0)); save('cleaning_hatch', hatch)

def hot(name, im):
    """The same metal turning red: 1 dull, 2 red, 3 orange. Painted, because a red tint on blue steel only goes dark."""
    for g, (c, k) in {1: ((132, 44, 34), .55), 2: ((206, 62, 34), .8), 3: ((250, 132, 48), .9)}.items():
        o = im.copy()
        for y in range(16):
            for x in range(16):
                p = im.getpixel((x, y)); l = sum(p[:3]) / 3 / 84
                o.putpixel((x, y), tuple(max(0, min(255, int(p[i] * (1 - k) + c[i] * l * k))) for i in range(3)) + (255,))
        save(f'{name}_hot{g}', o)
hot('tank_wall', wall); hot('thick_tank_wall', thick); hot('cleaning_hatch', hatch)

# ---------------------------------------------------------------- items
def cell(name, fill):
    im = Image.new('RGBA', (16, 16)); rect(im, 5, 1, 11, 15, mul(STEEL, .8)); rect(im, 6, 3, 10, 13, fill); rect(im, 5, 1, 11, 3, BRASS); rect(im, 5, 13, 11, 15, BRASS)
    for y in range(3, 13): im.putpixel((6, y), mul(fill, 1.4))
    save(name, im, 'item'); put(f'{A}/models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{ID}:item/{name}'}})
cell('empty_cell', (34, 42, 50)); cell('raw_artron_cell', (226, 160, 58))
HEADS = {'temperature': (224, 84, 60), 'pressure': (232, 186, 70), 'level': (74, 140, 226), 'gunk': (120, 98, 52), 'grade': TEAL}
for h, c in HEADS.items():
    im = Image.new('RGBA', (16, 16)); rect(im, 6, 2, 10, 8, mul(c, 1)); rect(im, 6, 2, 7, 8, mul(c, 1.3)); rect(im, 4, 8, 12, 12, BRASS); rect(im, 4, 11, 12, 12, mul(BRASS, .7)); rect(im, 7, 12, 9, 15, mul(STEEL, 1.2))
    save(h + '_head', im, 'item'); put(f'{A}/models/item/{h}_head.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{ID}:item/{h}_head'}})

# ---------------------------------------------------------------- models
def model(name, tex, els, parent='minecraft:block/block', **more):
    put(f'{A}/models/block/{name}.json', {'parent': parent, 'textures': {k: f'{ID}:block/{v}' for k, v in tex.items()}, 'elements': els, **more})
def el(a, b, faces): return {'from': a, 'to': b, 'faces': faces}
def cube(name, tex, particle=None):
    model(name, {'all': tex, 'particle': particle or tex}, [el([0, 0, 0], [16, 16, 16], {d: {'texture': '#all', 'cullface': d, 'tintindex': 0} for d in DIRS})])
OPP = {'down': 'up', 'up': 'down', 'north': 'south', 'south': 'north', 'west': 'east', 'east': 'west'}
E_ = 0.02
def strips():
    """One brass strip model for each outer edge direction: drawn on the four faces beside it, lying just on the surface."""
    w = 3
    for d in DIRS:
        els = []
        ax = {'down': 1, 'up': 1, 'north': 2, 'south': 2, 'west': 0, 'east': 0}[d]; hi = d in ('up', 'south', 'east')
        for f in DIRS:
            fa = {'down': 1, 'up': 1, 'north': 2, 'south': 2, 'west': 0, 'east': 0}[f]
            if fa == ax: continue
            a, b = [0, 0, 0], [16, 16, 16]
            a[ax], b[ax] = (16 - w, 16) if hi else (0, w)
            a[fa], b[fa] = (16, 16 + E_) if f in ('up', 'south', 'east') else (-E_, 0)
            # which way the strip runs on this face decides the turn of its texture
            vertical = {'north': ax == 0, 'south': ax == 0, 'west': ax == 2, 'east': ax == 2, 'up': ax == 0, 'down': ax == 0}[f]
            face_ = {'texture': '#trim', 'uv': [0, 0, 16, 3], 'cullface': f}
            if vertical: face_['rotation'] = 90
            els.append(el(a, b, {f: face_}))
        model('trim_' + d, {'trim': 'trim', 'particle': 'trim'}, els)
strips()
cube('tank_wall', 'tank_wall'); cube('thick_tank_wall', 'thick_tank_wall'); cube('cleaning_hatch', 'cleaning_hatch')
for n in ('tank_wall', 'thick_tank_wall', 'cleaning_hatch'):
    for g in (1, 2, 3): model(f'{n}_hot{g}', {'all': f'{n}_hot{g}', 'particle': n}, [el([0, 0, 0], [16, 16, 16], {d: {'texture': '#all', 'cullface': d} for d in DIRS})])
model('crack', {'c': 'crack', 'particle': 'crack'}, [el([-.03] * 3, [16.03] * 3, {d: {'texture': '#c', 'uv': [0, 0, 16, 16], 'cullface': d} for d in DIRS})], render_type='minecraft:cutout')
# an open hatch: the frame is left, and the lid hangs beside nothing: you look straight in
fr = []
for a, b in (([0, 0, 0], [16, 2, 2]), ([0, 14, 0], [16, 16, 2]), ([0, 0, 14], [16, 2, 16]), ([0, 14, 14], [16, 16, 16]), ([0, 2, 0], [2, 14, 2]), ([14, 2, 0], [16, 14, 2]),
             ([0, 2, 14], [2, 14, 16]), ([14, 2, 14], [16, 14, 16]), ([0, 0, 2], [2, 2, 14]), ([14, 0, 2], [16, 2, 14]), ([0, 14, 2], [2, 16, 14]), ([14, 14, 2], [16, 16, 14])):
    fr.append(el(a, b, {d: {'texture': '#all'} for d in DIRS}))
model('cleaning_hatch_open', {'all': 'sensor_side', 'particle': 'sensor_side'}, fr)
ROT = {'down': {'x': 90}, 'up': {'x': 270}, 'north': {}, 'south': {'y': 180}, 'west': {'y': 270}, 'east': {'y': 90}}
for p in ('pipe', 'thermal_reactive_pipe', 'insulated_pipe'):
    q = {d: {'texture': '#p', 'uv': [4, 4, 12, 12], 'tintindex': 0} for d in DIRS}
    model(p + '_core', {'p': p, 'particle': p}, [el([4, 4, 4], [12, 12, 12], q)])
    s = {d: {'texture': '#p', 'uv': [0, 4, 4, 12], 'tintindex': 0, **({'rotation': 90} if d in ('up', 'down') else {})} for d in ('up', 'down', 'east', 'west')}
    model(p + '_arm', {'p': p, 'particle': p}, [el([4, 4, 0], [12, 12, 4], s)])
    model(p + '_flange', {'p': p + '_band', 'particle': p}, [el([2.5, 2.5, 0], [13.5, 13.5, 2], {d: {'texture': '#p', 'uv': [2, 2, 13, 13] if d in ('north', 'south') else [2, 0, 13, 2]} for d in DIRS})])
    model(p + '_ring', {'p': p + '_band', 'particle': p}, [el([2.5, 2.5, -.4], [13.5, 13.5, 0], {d: {'texture': '#p', 'uv': [2, 2, 13, 13] if d == 'north' else [2, 0, 13, 1]} for d in DIRS})])
def body(name, tex, sides=DIRS, ends=None):
    model(name, {'s': tex, 'e': ends or tex, 'particle': tex}, [el([2, 2, 2], [14, 14, 14], {d: {'texture': '#s' if d in sides else '#e', 'uv': [0, 0, 16, 16], 'tintindex': 0} for d in DIRS})])
body('valve_open', 'valve_open'); body('valve_shut', 'valve_shut'); body('filter_body', 'filter_side'); body('release_body', 'release_side')
for o in ('on', 'off'):
    # the arrow runs towards the outlet, which is north before it is turned
    t = f'pump_{o}'; f = lambda r: {'texture': '#s', 'uv': [0, 0, 16, 16], 'rotation': r, 'tintindex': 0}
    model(t, {'s': t, 'e': 'release_side', 'particle': t}, [el([2, 2, 2], [14, 14, 14], {'up': f(0), 'down': f(180), 'west': f(90), 'east': f(270),
          'north': {'texture': '#e', 'uv': [0, 0, 16, 16]}, 'south': {'texture': '#e', 'uv': [0, 0, 16, 16]}})])
model('sensor', {'s': 'sensor_screen', 'b': 'sensor_side', 'particle': 'sensor_side'}, [
    el([2, 2, 12], [14, 14, 16], {**{d: {'texture': '#b', 'uv': [2, 0, 14, 4] } for d in ('up', 'down', 'east', 'west', 'south')}, 'north': {'texture': '#s', 'uv': [0, 0, 16, 16]}}),
    el([6, 6, 10.5], [10, 7, 12], {d: {'texture': '#b', 'uv': [0, 0, 4, 1]} for d in DIRS}) if False else el([2, 2, 11.5], [14, 3, 12], {d: {'texture': '#b', 'uv': [0, 0, 12, 1]} for d in DIRS})])
for l in ('', '_lit'):
    model('artron_tap' + l, {'s': 'artron_tap' + l, 'p': 'pipe_band', 'particle': 'artron_tap'}, [
        el([2, 2, 2], [14, 14, 12], {d: {'texture': '#s', 'uv': [0, 0, 16, 16]} for d in DIRS}), el([4, 4, 12], [12, 12, 16], {d: {'texture': '#p', 'uv': [2, 2, 10, 6]} for d in DIRS})])
    c = {d: {'texture': '#p', 'uv': [6, 6, 10, 10]} for d in DIRS}
    model('conduit_core' + l, {'p': 'conduit' + l, 'particle': 'conduit'}, [el([6, 6, 6], [10, 10, 10], c)])
    model('conduit_arm' + l, {'p': 'conduit' + l, 'particle': 'conduit'}, [el([6, 6, 0], [10, 10, 6], {d: {'texture': '#p', 'uv': [0, 6, 6, 10], **({'rotation': 90} if d in ('up', 'down') else {})} for d in ('up', 'down', 'east', 'west')})])
    put(f'{A}/models/block/artron_lamp{l}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'{ID}:block/artron_lamp{l}'}})
put(f'{A}/models/block/insulation.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'{ID}:block/insulation'}})
model('broken_small', {'c': 'crack', 'particle': 'crack'}, [el([1.9] * 3, [14.1] * 3, {d: {'texture': '#c', 'uv': [0, 0, 16, 16]} for d in DIRS})], render_type='minecraft:cutout')

# ---------------------------------------------------------------- block states
m = lambda n, **r: {'model': f'{ID}:block/{n}', **r}
def state(n, o): put(f'{A}/blockstates/{n}.json', o)
def shell(n):
    hatch_ = n == 'cleaning_hatch'
    parts = [{'when': {'glow': str(g), **({'open': 'false'} if hatch_ else {})}, 'apply': m(n + (f'_hot{g}' if g else ''))} for g in range(4)]
    if hatch_: parts.append({'when': {'open': 'true'}, 'apply': m(n + '_open')})
    for d in DIRS: parts.append({'when': {d: 'false', **({'open': 'false'} if hatch_ else {})}, 'apply': m('trim_' + d)})
    parts.append({'when': {'broken': 'true'}, 'apply': m('crack')})
    state(n, {'multipart': parts})
for n in ('tank_wall', 'thick_tank_wall', 'cleaning_hatch'): shell(n)
def pipes(n, skin, bodies):
    parts = [{'when': {'collar': 'false', **w}, 'apply': m(b, **r)} for w, b, r in bodies]
    parts += [{'when': {'collar': 'true', 'glow': str(g)}, 'apply': m('tank_wall' + (f'_hot{g}' if g else ''))} for g in range(4)]
    for d in DIRS:
        parts.append({'when': {d: 'true', 'collar': 'false'}, 'apply': m(skin + '_arm', **ROT[d])})
        parts.append({'when': {d: 'true', 'collar': 'false'}, 'apply': m(skin + '_flange', **ROT[d])})
        parts.append({'when': {d: 'true', 'collar': 'true'}, 'apply': m(skin + '_ring', **ROT[d])})
    parts.append({'when': {'broken': 'true', 'collar': 'false'}, 'apply': m('broken_small')})
    parts.append({'when': {'broken': 'true', 'collar': 'true'}, 'apply': m('crack')})
    state(n, {'multipart': parts})
for p in ('pipe', 'thermal_reactive_pipe', 'insulated_pipe'): pipes(p, p, [({}, p + '_core', {})])
pipes('valve', 'pipe', [({'OR': 0}, '', {})][:0] + [({'open': 'true'}, 'valve_open', {}), ({'open': 'false', 'powered': 'true'}, 'valve_open', {}), ({'open': 'false', 'powered': 'false'}, 'valve_shut', {})])
pipes('filter', 'pipe', [({}, 'filter_body', {})]); pipes('release', 'pipe', [({}, 'release_body', {})])
pipes('pump', 'pipe', [({'facing': d, 'powered': p}, 'pump_' + o, ROT[d]) for d in DIRS for p, o in (('true', 'on'), ('false', 'off'))])
state('sensor', {'variants': {f'facing={d}': m('sensor', **ROT[d]) for d in DIRS}})
state('artron_tap', {'multipart': [{'when': {'facing': d, 'lit': l}, 'apply': m('artron_tap' + ('_lit' if l == 'true' else ''), **ROT[d])} for d in DIRS for l in ('true', 'false')]})
con = []
for l, x in (('true', '_lit'), ('false', '')):
    con.append({'when': {'lit': l}, 'apply': m('conduit_core' + x)})
    con += [{'when': {'lit': l, d: 'true'}, 'apply': m('conduit_arm' + x, **ROT[d])} for d in DIRS]
con.append({'when': {'broken': 'true'}, 'apply': m('conduit_burnt')})
model('conduit_burnt', {'c': 'crack', 'particle': 'crack'}, [el([5] * 3, [11] * 3, {d: {'texture': '#c', 'uv': [6, 6, 10, 10]} for d in DIRS})], render_type='minecraft:cutout')
state('conduit', {'multipart': con})
state('artron_lamp', {'variants': {f'level={i}': m('artron_lamp' + ('_lit' if i else '')) for i in range(16)}})
state('insulation', {'variants': {'': m('insulation')}})

# ---------------------------------------------------------------- block items
def item(n, els_from): put(f'{A}/models/item/{n}.json', {'parent': f'{ID}:block/{els_from}'})
for n in ('tank_wall', 'thick_tank_wall', 'cleaning_hatch', 'insulation', 'artron_lamp', 'sensor', 'artron_tap'): item(n, n)
def line(n, tex, body_=None):
    q = {d: {'texture': '#p', 'uv': [0, 4, 16, 12]} for d in DIRS}; q['west'] = q['east'] = {'texture': '#b', 'uv': [4, 4, 12, 12]}
    els = [el([0, 4, 4], [16, 12, 12], q)]
    b = {d: {'texture': '#b', 'uv': [0, 0, 11, 2]} for d in DIRS}
    if body_: els.append(el([2, 2, 2], [14, 14, 14], {d: {'texture': '#s', 'uv': [0, 0, 16, 16]} for d in DIRS}))
    else: els += [el([0, 2.5, 2.5], [2, 13.5, 13.5], b), el([14, 2.5, 2.5], [16, 13.5, 13.5], b)]
    put(f'{A}/models/item/{n}.json', {'parent': 'minecraft:block/block', 'textures': {'p': f'{ID}:block/{tex}', 'b': f'{ID}:block/{tex}_band', 's': f'{ID}:block/{body_ or tex}', 'particle': f'{ID}:block/{tex}'}, 'elements': els})
for p in ('pipe', 'thermal_reactive_pipe', 'insulated_pipe'): line(p, p)
line('valve', 'pipe', 'valve_shut'); line('pump', 'pipe', 'pump_on'); line('filter', 'pipe', 'filter_side'); line('release', 'pipe', 'release_side')
put(f'{A}/models/item/conduit.json', {'parent': 'minecraft:block/block', 'textures': {'p': f'{ID}:block/conduit', 'particle': f'{ID}:block/conduit'}, 'elements': [el([0, 6, 6], [16, 10, 10], {d: {'texture': '#p', 'uv': [0, 6, 16, 10]} for d in DIRS})]})

# ---------------------------------------------------------------- loot, tags, recipes
BLOCKS = ['tank_wall', 'thick_tank_wall', 'cleaning_hatch', 'pipe', 'thermal_reactive_pipe', 'insulated_pipe', 'valve', 'pump', 'filter', 'release', 'insulation', 'sensor', 'artron_tap', 'conduit', 'artron_lamp']
for b in BLOCKS:
    put(f'{D}/loot_table/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'{ID}:{b}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
put(f'{ROOT}/data/minecraft/tags/block/mineable/pickaxe.json', {'values': [f'{ID}:{b}' for b in BLOCKS]})
put(f'{D}/tags/item/repairs.json', {'values': ['minecraft:iron_ingot']})
put(f'{D}/tags/item/filter_media.json', {'values': ['#minecraft:wool']})
put(f'{D}/tags/item/loads.json', {'values': [f'{ID}:raw_artron_cell', 'minecraft:water_bucket', 'minecraft:ice', 'minecraft:packed_ice', 'minecraft:blue_ice']})
def recipe(out, n, rows, **key):
    put(f'{D}/recipe/{out}.json', {'type': 'minecraft:crafting_shaped', 'category': 'redstone', 'pattern': rows,
        'key': {k: ({'tag': v[1:]} if v.startswith('#') else {'item': v if ':' in v else 'minecraft:' + v}) for k, v in key.items()}, 'result': {'id': f'{ID}:{out}', 'count': n}})
T = ID + ':'
recipe('tank_wall', 8, ['ICI', 'C C', 'ICI'], I='iron_ingot', C='copper_ingot')
recipe('thick_tank_wall', 4, ['IWI', 'W W', 'IWI'], I='iron_ingot', W=T + 'tank_wall')
recipe('cleaning_hatch', 1, [' I ', 'IWI', ' I '], I='iron_ingot', W=T + 'tank_wall')
recipe('pipe', 8, ['III', '   ', 'III'], I='iron_ingot')
recipe('thermal_reactive_pipe', 8, ['CCC', '   ', 'CCC'], C='copper_ingot')
recipe('insulated_pipe', 4, [' W ', 'PPP', ' W '], W='#minecraft:wool', P=T + 'pipe') if False else recipe('insulated_pipe', 4, ['PWP', 'WWW', 'PWP'], W='#minecraft:wool', P=T + 'pipe')
recipe('valve', 1, ['L', 'P'], L='lever', P=T + 'pipe'); recipe('pump', 1, [' R ', 'PBP'], R='redstone', B='piston', P=T + 'pipe')
recipe('filter', 1, [' W ', 'PWP'], W='#minecraft:wool', P=T + 'pipe'); recipe('release', 1, ['B', 'P'], B='iron_bars', P=T + 'pipe')
recipe('insulation', 4, ['WWW', 'WCW', 'WWW'], W='#minecraft:wool', C='clay_ball')
recipe('sensor', 1, ['CRC', ' G '], C='copper_ingot', R='comparator', G='glass_pane')
recipe('artron_tap', 1, ['CGC', 'GPG', 'CGC'], C='copper_ingot', G='gold_ingot', P=T + 'pipe')
recipe('conduit', 6, ['CCC', 'GRG', 'CCC'], C='copper_ingot', G='gold_nugget', R='redstone')
recipe('artron_lamp', 1, [' C ', 'CGC', ' C '], C=T + 'conduit', G='glowstone')
recipe('empty_cell', 2, ['C', 'G', 'C'], C='copper_ingot', G='glass')
for h, i in (('temperature', 'blaze_powder'), ('pressure', 'slime_ball'), ('level', 'kelp'), ('gunk', 'clay_ball'), ('grade', 'amethyst_shard')):
    recipe(h + '_head', 1, ['X', 'C'], X=i, C='copper_ingot')

# ---------------------------------------------------------------- words
L = {'itemGroup.tardis_engine': 'TARDIS Engine'}
def b(n, name, joins): L[f'block.{ID}.{n}'] = name; L[f'block.{ID}.{n}.joins'] = joins
b('tank_wall', 'Tank Wall', 'Close a space completely with walls to make a tank. Any shape.\nPipes join any outside face.\nA pipe can sit in the wall instead of a block.')
b('thick_tank_wall', 'Thick Tank Wall', 'Works like a Tank Wall, and mixes with it.\nHolds twice the pressure; heats slowly; cracks more easily from cold.\nThe weakest wall decides what the tank holds.')
b('cleaning_hatch', 'Cleaning Hatch', 'Goes in a tank wall. Pipes do not join it.\nClosed: put in cells, water or ice. Empty hand: open or close.\nOpening a tank in use ruptures it.')
b('pipe', 'Standard Pipe', 'Joins the pipe or tank wall you place it against, and nothing else.\nSneak and click a side with an empty hand to join or part it.')
b('thermal_reactive_pipe', 'Thermal Reactive Pipe', 'Joins like a standard pipe. Passes heat fast through every face.\nRun it through a tank to heat or cool what is in there.')
b('insulated_pipe', 'Insulated Pipe', 'Joins like a standard pipe. Hardly passes any heat.')
b('valve', 'Valve', 'Sits in a pipe line, joins on all sides like a pipe.\nClick to open or shut. A redstone signal also opens it.')
b('pump', 'Pump', 'Joins only at its front and back. Pushes away from the block you place it on.\nRuns on a redstone signal.')
b('filter', 'Filter', 'Sits in a pipe line, joins like a pipe. Catches gunk until it clogs.\nClick with wool to change it.')
b('release', 'Release', 'Joins like a pipe. Lets out everything that reaches it.\nPut a valve before it.')
b('insulation', 'Insulation', 'Joins nothing. Lay it against a tank or a pipe to keep heat where it is.')
b('sensor', 'Sensor', 'Goes on one face of a tank wall or a pipe, and reads what is behind it.\nClick with a head to fit it. Empty hand: change the range of its signal.')
b('artron_tap', 'Artron Tap', 'Goes on one face of a tank wall or a pipe with cold Artron behind it.\nConduits join its other five sides. Click or redstone: on.')
b('conduit', 'Conduit', 'Joins other conduits, taps, lamps and machines that take power by itself.\nNever joins pipes or tanks. Too much in one line burns it out.')
b('artron_lamp', 'Artron Lamp', 'Conduits join any side. Glows with the power it gets.')
for n, t in (('empty_cell', 'Empty Artron Cell'), ('raw_artron_cell', 'Raw Artron Cell'), ('temperature_head', 'Temperature Head'), ('pressure_head', 'Pressure Head'), ('level_head', 'Level Head'), ('gunk_head', 'Gunk Head'), ('grade_head', 'Grade Head')): L[f'item.{ID}.{n}'] = t
L |= {f'{ID}.load.no_tank': 'This hatch is not part of a closed tank', f'{ID}.load.open': 'Close the hatch first', f'{ID}.load.pressure': 'There is too much pressure behind the hatch', f'{ID}.load.full': 'The tank is full',
      f'{ID}.valve.open': 'Valve open', f'{ID}.valve.shut': 'Valve shut', f'{ID}.tap.on': 'Tap on', f'{ID}.tap.off': 'Tap off', f'{ID}.sensor.range': 'Signal runs from %s to %s', f'{ID}.look.nothing': 'Look at a tank wall or a pipe',
      f'{ID}.unit.temperature': '°C', f'{ID}.unit.pressure': 'bar', f'{ID}.unit.level': '% full', f'{ID}.unit.gunk': 'gunk', f'{ID}.unit.grade': '% grade'}
put(f'{A}/lang/en_us.json', L)
