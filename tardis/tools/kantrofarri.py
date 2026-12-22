#!/usr/bin/env python3
"""Models and textures of the dream crabs and Father Christmas (our own art, painted here).

Writes assets/tardis_rb/creature/<name>.json (bones and boxes, read by client/JsonModel.java) and
textures/entity/kantrofarri/<name>.png with matching box UVs, plus the item, block and overlay textures.
Models are 32 pixels to a block. Run from the repo root: python3 tardis/tools/kantrofarri.py
"""
import json
import math
import os

import numpy as np
from PIL import Image

ASSETS = 'tardis/src/main/resources/assets/tardis_rb/'
rng = np.random.default_rng(2014)

# material: ramp dark to light, and how it is worked
RAMPS = {
    'flesh': [(48, 27, 28), (92, 57, 52), (139, 97, 84), (176, 134, 115), (209, 172, 148)],
    'shell': [(37, 23, 25), (74, 46, 44), (112, 75, 67), (150, 109, 94), (190, 151, 129)],
    'claw': [(26, 20, 21), (54, 42, 40), (92, 76, 68), (142, 125, 108), (196, 182, 158)],
    'maw': [(40, 8, 14), (88, 20, 28), (134, 42, 46), (176, 78, 74), (214, 126, 112)],
    'coat': [(58, 8, 12), (98, 14, 18), (139, 24, 26), (168, 40, 36), (192, 66, 54)],
    'fur': [(150, 142, 136), (184, 177, 170), (212, 206, 199), (232, 228, 222), (248, 246, 242)],
    'skin': [(120, 74, 60), (164, 108, 88), (201, 144, 118), (223, 171, 145), (238, 195, 171)],
    'leather': [(20, 15, 14), (38, 28, 25), (58, 43, 37), (80, 61, 51), (106, 84, 70)],
    'brass': [(88, 58, 20), (138, 98, 36), (184, 140, 58), (218, 180, 92), (246, 220, 144)],
    'trouser': [(50, 10, 14), (84, 14, 20), (118, 22, 26), (142, 34, 34), (164, 52, 46)],
}


def ramp(mat, v):
    """Values 0..1 to colours on a material's ramp."""
    r = np.array(RAMPS[mat], float)
    x = np.clip(v, 0, 1) * (len(r) - 1)
    i = np.minimum(x.astype(int), len(r) - 2)
    f = (x - i)[..., None]
    return r[i] * (1 - f) + r[i + 1] * f


def noise(h, w, scale):
    """Smooth noise 0..1."""
    gh, gw = max(2, int(h / scale) + 2), max(2, int(w / scale) + 2)
    g = rng.random((gh, gw))
    ys, xs = np.linspace(0, gh - 1.001, h), np.linspace(0, gw - 1.001, w)
    y0, x0 = ys.astype(int), xs.astype(int)
    fy, fx = (ys - y0)[:, None], (xs - x0)[None]
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    a, b = g[y0][:, x0], g[y0][:, x0 + 1]
    c, d = g[y0 + 1][:, x0], g[y0 + 1][:, x0 + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


LIGHT = {'top': 0.12, 'bottom': -0.2, 'front': 0.02, 'back': -0.04, 'left': -0.02, 'right': -0.02}


def paint(mat, w, h, face, grain):
    """One face of a box. grain: which way fibres run ('u' or 'v')."""
    v = 0.5 + LIGHT[face] + (noise(h, w, 5) - 0.5) * 0.4 + (rng.random((h, w)) - 0.5) * 0.1
    yy, xx = np.mgrid[0:h, 0:w]
    if mat in ('flesh', 'shell', 'maw'):
        # tendons along the grain, wrinkles across it
        across = xx if grain == 'v' else yy
        along = yy if grain == 'v' else xx
        v += 0.1 * np.sin(across * 1.9 + noise(h, w, 6) * 4)
        v -= 0.16 * (np.sin(along * 1.25 + noise(h, w, 4) * 5) > 0.86)
        for _ in range(max(1, w * h // 90)):  # a vein, wandering
            y, x = rng.integers(h), rng.integers(w)
            for _ in range(int(3 + rng.integers(8))):
                v[y % h, x % w] -= 0.2
                if grain == 'v':
                    y, x = y + 1, x + rng.integers(-1, 2)
                else:
                    y, x = y + rng.integers(-1, 2), x + 1
        if mat == 'shell':  # pits
            v -= 0.22 * (rng.random((h, w)) > 0.95)
    elif mat == 'claw':
        along = (yy / max(1, h - 1)) if grain == 'v' else (xx / max(1, w - 1))
        v += 0.1 * np.sin((xx if grain == 'v' else yy) * 2.6) + (along - 0.5) * 0.3
    elif mat in ('coat', 'trouser'):
        v += 0.05 * ((xx + yy) % 2) + 0.16 * np.sin(xx * 0.8 + noise(h, w, 8) * 5) * (0.4 + yy / max(1, h))
    elif mat == 'fur':
        v += (rng.random((h, w)) - 0.5) * 0.3 + 0.12 * np.sin(xx * 1.4 + noise(h, w, 3) * 6)
    elif mat == 'leather':
        v += 0.25 * (noise(h, w, 2.5) > 0.7) - 0.1
    if h > 2 and w > 2:  # rounded edges: lit above, dark below
        v[0] += 0.13
        v[-1] -= 0.17
        v[:, 0] -= 0.07
        v[:, -1] -= 0.09
    return ramp(mat, v)


class Model:
    def __init__(self, name, size):
        self.name, self.size = name, size
        self.img = np.zeros((size, size, 4), np.uint8)
        self.bones = []
        self.x = self.y = self.row = 0
        self.marks = []

    def bone(self, name, pivot, parent=None, rot=(0, 0, 0)):
        b = {'name': name, 'pivot': list(pivot), 'rotation': [round(math.radians(r), 4) for r in rot], 'cubes': []}
        if parent:
            b['parent'] = parent
        self.bones.append(b)
        return b

    def box(self, bone, mat, at, dim, grain='v', grow=0, after=None):
        w, h, d = dim
        fw, fh = 2 * (w + d), h + d
        if self.x + fw > self.size:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        u, v = self.x, self.y
        self.x += fw
        self.row = max(self.row, fh)
        assert self.y + self.row <= self.size, f'{self.name}: texture full'
        top = 'v' if grain == 'z' else 'u'
        side = 'u' if grain == 'z' else grain
        faces = {'top': (u + d, v, w, d, top), 'bottom': (u + d + w, v, w, d, top),
                 'right': (u, v + d, d, h, side), 'front': (u + d, v + d, w, h, 'v' if grain == 'z' else grain),
                 'left': (u + d + w, v + d, d, h, side), 'back': (u + 2 * d + w, v + d, w, h, grain if grain != 'z' else 'v')}
        for f, (x, y, fw_, fh_, g) in faces.items():
            m = mat(f) if callable(mat) else mat
            self.img[y:y + fh_, x:x + fw_, :3] = np.clip(paint(m, fw_, fh_, f, g), 0, 255)
            self.img[y:y + fh_, x:x + fw_, 3] = 255
        if after:
            after(self.img, faces)
        bone['cubes'].append({'uv': [u, v], 'from': list(at), 'size': list(dim), 'grow': grow})

    def write(self):
        os.makedirs(ASSETS + 'creature', exist_ok=True)
        os.makedirs(ASSETS + 'textures/entity/kantrofarri', exist_ok=True)
        with open(f'{ASSETS}creature/{self.name}.json', 'w') as f:
            json.dump({'texture': self.size, 'bones': self.bones}, f, indent=1)
            f.write('\n')
        Image.fromarray(self.img).save(f'{ASSETS}textures/entity/kantrofarri/{self.name}.png')


FINGERS = [('f1', -4.6, -6, -14, 1.0), ('f2', 4.6, -6, 14, 0.95), ('f3', -6.5, -2, -46, 0.9), ('f4', 6.5, -2, 46, 1.0),
           ('f5', -5.5, 5, -118, 0.85), ('f6', 5.5, 5, 118, 0.8)]


def crab():
    """A flayed hand that walks: a knuckled palm, six long jointed fingers with claws, a torn wrist, a mouth beneath."""
    m = Model('kantrofarri', 128)
    b = m.bone('palm', (0, 0, 0))
    m.box(b, 'shell', (-6, -3, -7), (12, 5, 14), 'z')
    m.box(b, 'shell', (-7, -2, -5), (14, 4, 9), 'z')
    m.box(b, 'shell', (-5, -4, -4), (10, 2, 9), 'z')        # the back of the hand
    m.box(b, 'flesh', (-4, -2, 7), (8, 4, 4), 'z')          # the wrist, torn off
    for i, x in enumerate((-4, -1.5, 1)):                   # tendons standing up along it
        m.box(b, 'flesh', (x, -5 + (i == 1) * -0.6, -6 + i), (2, 2, 11 - i), 'z')
    for x, y, s in ((-5.6, -4.4, 3), (-2.4, -5, 3), (0.8, -4.8, 3), (3.6, -4.2, 3)):  # knuckles
        m.box(b, 'claw', (x, y, -8), (s - 1, 3, 3), 'v')
    for i, x in enumerate((-3.5, -0.5, 2)):                 # what trails from the wrist
        t = m.bone(f'trail{i}', (x, 0, 10.5), 'palm', (-8 - 6 * i, (i - 1) * 16, 0))
        m.box(t, 'maw', (0, 0, 0), (1, 1, 6 - i), 'z')
    m.box(b, 'maw', (-4, 1.6, -5), (8, 1, 9), 'z')          # the mouth it feeds with
    p = m.bone('proboscis', (0, 2, -1), 'palm')
    m.box(p, 'maw', (-1, 0, -1), (2, 3, 2), 'v')
    m.box(p, 'claw', (-0.5, 3, -0.5), (1, 3, 1), 'v')
    for n, x, z, yaw, s in FINGERS:
        la, lb, lc = round(8 * s), round(9 * s), round(8 * s)
        a = m.bone(n + 'a', (x, 0, z), 'palm', (0, -yaw, 0))
        m.box(a, 'flesh', (-2, -2, -la), (4, 4, la + 1), 'z')
        m.box(a, 'shell', (-1.5, -2.6, -la + 1), (3, 1, la - 2), 'z')
        c = m.bone(n + 'b', (0, 0, -la), n + 'a')
        m.box(c, 'shell', (-2, -2, -2), (4, 4, 4), 'v', 0.15)   # the joint
        m.box(c, 'flesh', (-1.5, -1.5, -lb), (3, 3, lb), 'z')
        d = m.bone(n + 'c', (0, 0, -lb), n + 'b')
        m.box(d, 'shell', (-1.5, -1.5, -1.5), (3, 3, 3), 'v', 0.1)
        m.box(d, 'flesh', (-1, -1, -lc + 4), (2, 2, lc - 4), 'z')
        m.box(d, 'claw', (-1, -1, -lc + 1), (2, 2, 3), 'z')
        m.box(d, 'claw', (-0.5, -0.2, -lc - 2), (1, 1, 3), 'z')
    m.write()


def father():
    """Twice the detail of a player model: a long fur-edged coat, a full beard, a hood of a hat falling to one side."""
    m = Model('father_christmas', 256)

    def face(img, f):
        x, y, w, h, _ = f['front']
        def px(a, b, c):
            img[y + b, x + a, :3] = c
        for s, e in ((3, 1), (10, -1)):
            for i in range(3):
                px(s + i, 6, (236, 232, 226))
                px(s + i, 5, (120, 74, 60))
                px(s + i, 4, (236, 233, 228))
                px(s + i, 3, (214, 209, 202))
            px(s + 1, 6, (52, 84, 112))
            px(s + (2 if e > 0 else 0), 6, (34, 48, 62))
            px(s + 1, 7, (176, 112, 92))
        for a in range(2, 6):
            for b in (9, 10):
                px(a, b, (214, 138, 118))
                px(15 - a, b, (214, 138, 118))

    h = m.bone('head', (0, 0, 0))
    m.box(h, lambda f: 'skin' if f in ('front', 'bottom') else 'fur', (-8, -16, -8), (16, 16, 16), 'v', 0, face)
    m.box(h, 'skin', (-2, -8.5, -11), (4, 4, 3))
    m.box(h, 'fur', (-7, -4.4, -10), (14, 3, 3))                 # moustache
    m.box(h, 'fur', (-8, -3, -9.4), (16, 8, 4))
    m.box(h, 'fur', (-6, 3, -9), (12, 6, 3))
    m.box(h, 'fur', (-3.5, 8, -8.6), (7, 5, 2))
    m.box(h, 'fur', (-9, -19, -9), (18, 5, 18), 'v', 0.2)        # the hat's brim
    m.box(h, 'coat', (-8, -23, -8), (16, 5, 16), 'v', 0.1)
    t = m.bone('hat1', (1, -22, 0), 'head', (0, 0, 24))
    m.box(t, 'coat', (-6, -6, -6), (12, 7, 12))
    t2 = m.bone('hat2', (1, -5, 0), 'hat1', (0, 0, 52))
    m.box(t2, 'coat', (-4, -8, -4), (8, 9, 8))
    t3 = m.bone('hat3', (0, -7, 0), 'hat2', (0, 0, 60))
    m.box(t3, 'coat', (-2.5, -7, -2.5), (5, 8, 5))
    m.box(t3, 'fur', (-3, -12, -3), (6, 6, 6))
    b = m.bone('body', (0, 0, 0))
    m.box(b, 'coat', (-9, 0, -5.5), (18, 24, 11))
    m.box(b, 'coat', (-9.5, 10, -8.5), (19, 11, 5))              # the belly
    m.box(b, 'fur', (-1.5, 0.5, -6.3), (3, 10, 2))
    m.box(b, 'fur', (-1.5, 10, -9.3), (3, 11, 2))
    m.box(b, 'leather', (-10, 16, -9), (20, 4, 15), 'u')
    m.box(b, 'brass', (-3, 15.5, -9.8), (6, 5, 1))
    m.box(b, 'fur', (-10, -1, -6.5), (20, 4, 13))                # the cape's collar
    m.box(b, 'coat', (-9.5, 20, -6), (19, 14, 12), 'v', 0.1)     # the skirts
    m.box(b, 'fur', (-10, 33, -6.5), (20, 4, 13), 'v', 0.2)
    for n, s in (('right_arm', -1), ('left_arm', 1)):
        a = m.bone(n, (10 * s, 4, 0))
        x = -6 if s < 0 else -2
        m.box(a, 'coat', (x, -4, -4), (8, 19, 8))
        m.box(a, 'fur', (x, 13, -4), (8, 4, 8), 'v', 0.7)
        m.box(a, 'leather', (x, 16, -4), (8, 5, 8), 'v', -0.4)
    for n, s in (('right_leg', -1), ('left_leg', 1)):
        l = m.bone(n, (4 * s, 24, 0))
        m.box(l, 'trouser', (-4, 0, -4), (8, 14, 8), 'v', -0.1)
        m.box(l, 'leather', (-4, 13, -4), (8, 11, 8), 'v', 0.3)
        m.box(l, 'leather', (-4, 20, -7), (8, 4, 4), 'v', 0.3)
        m.box(l, 'fur', (-4, 12, -4), (8, 2, 8), 'v', 0.7)
    m.write()


# ---------------------------------------------------------------- items, block, overlay


def shade(shape, mat, bump=0.35):
    """A 16x16 item from a mask: lit from the upper left, dark outline."""
    m = np.array([[c != '.' for c in row] for row in shape])
    h, w = m.shape
    yy, xx = np.mgrid[0:h, 0:w]
    ys, xs = np.nonzero(m)
    cy, cx = ys.mean(), xs.mean()
    r = max(np.ptp(ys), np.ptp(xs)) / 2 + 0.5
    v = 0.58 - bump * ((yy - cy) + (xx - cx)) / r * 0.7 + (rng.random((h, w)) - 0.5) * 0.14
    p = np.pad(m, 1)
    edge = m & ~(p[:-2, 1:-1] & p[2:, 1:-1] & p[1:-1, :-2] & p[1:-1, 2:])
    v[edge] -= 0.24
    out = np.zeros((h, w, 4), np.uint8)
    out[..., :3] = np.clip(ramp(mat, v), 0, 255)
    out[..., 3] = m * 255
    return out


def disc(cy, cx, ry, rx):
    yy, xx = np.mgrid[0:16, 0:16]
    m = ((yy - cy) / ry) ** 2 + ((xx - cx) / rx) ** 2 <= 1
    return [''.join('#' if c else '.' for c in row) for row in m]


def over(a, b):
    k = b[..., 3:] > 0
    return np.where(k, b, a)


def items():
    out = ASSETS + 'textures/item/kantrofarri/'
    os.makedirs(out, exist_ok=True)
    RAMPS['orange'] = [(112, 44, 8), (176, 78, 12), (226, 118, 22), (246, 156, 44), (255, 202, 104)]
    RAMPS['leaf'] = [(18, 44, 20), (34, 74, 28), (58, 108, 40), (92, 146, 58), (140, 188, 92)]
    RAMPS['ash'] = [(46, 42, 44), (78, 72, 74), (112, 106, 106), (150, 144, 142), (194, 190, 186)]
    RAMPS['gland'] = [(56, 26, 62), (98, 48, 98), (146, 82, 136), (192, 128, 172), (232, 186, 214)]
    RAMPS['blue'] = [(18, 26, 48), (28, 44, 78), (42, 66, 110), (66, 96, 146), (112, 146, 190)]
    RAMPS['glass'] = [(120, 150, 160), (150, 180, 188), (184, 208, 214), (214, 232, 236), (246, 252, 252)]

    def save(n, a):
        Image.fromarray(a.astype(np.uint8)).save(out + n + '.png')

    t = shade(disc(9, 7.5, 5.6, 6.2), 'orange')
    for y, x in ((6, 5), (8, 10), (10, 6), (11, 9), (7, 8), (12, 6), (9, 3)):
        t[y, x, :3] = t[y, x, :3] * 0.86
    t = over(t, shade(['.' * 16] * 2 + ['........###.....', '.......####.....', '.......##.......'] + ['.' * 16] * 11, 'leaf'))
    save('tangerine', t)
    g = over(shade(disc(9, 6, 4.6, 4.4), 'gland'), shade(disc(6, 10.5, 3.4, 3.6), 'gland'))
    g = over(g, shade(['.' * 16] * 9 + ['..........##....', '...........##...', '...........##...', '............#...',
                                      '............##..', '.............#..', '.' * 16], 'maw'))
    save('telepathic_gland', g)
    a = shade(['.' * 16] * 8 + ['.......##.......', '.....#####......', '....########....', '...##########...',
                                '..############..', '.##############.', '.' * 16, '.' * 16], 'ash')
    a = over(a, shade(['.' * 16] * 5 + ['..........#.....', '.........##.....', '.........#......', '....#...##......',
                                        '....##..#.......', '.....#.##.......'] + ['.' * 16] * 5, 'claw'))
    save('kantrofarri_ash', a)

    def bottle(fill):
        glass = shade(['.' * 16, '......####......', '......####......', '.......##.......', '......####......',
                       '.....######.....', '....########....', '...##########...', '...##########...', '...##########...',
                       '...##########...', '...##########...', '...##########...', '....########....', '.' * 16, '.' * 16],
                      'glass')
        inner = np.zeros((16, 16), bool)
        inner[6:13, 4:12] = True
        glass[1:3, 6:10] = shade(['####'] * 2, 'leather')[:, :, :]
        glass[inner, 3] = 90
        k = inner[..., None] & (fill[..., 3:] > 0)
        glass = np.where(k, fill, glass)
        glass[7:11, 5, :] = (240, 250, 252, 220)
        return glass

    c = over(shade(disc(9, 8, 2.2, 3), 'shell'), shade(['.' * 16] * 7 + ['....#......#....', '....##....##....',
             '....#......#....', '.....##..##.....', '....##.##.##....', '....#..##..#....'] + ['.' * 16] * 3, 'flesh'))
    save('crab_jar', bottle(c))
    s = shade(['.' * 16] * 9 + ['....########....'] * 4 + ['.' * 16] * 3, 'fur')
    for y, x in ((9, 6), (10, 9), (11, 5), (11, 10), (12, 7)):
        s[y, x, :3] = (120, 112, 116)
    save('waking_salts', bottle(s))
    b = shade(['.' * 16, '...##########...', '..############..'] + ['..############..'] * 10 + ['...###########..',
              '.' * 16, '.' * 16], 'blue', 0.25)
    b[12, 4:14, :3] = (222, 212, 188)
    b[13, 4:14, :3] = (176, 164, 140)
    b[2:12, 3, :3] = b[2:12, 3, :3] * 0.6
    eye = ((5, 7), (5, 8), (5, 9), (6, 6), (6, 10), (7, 7), (7, 8), (7, 9), (8, 6), (9, 8), (8, 10))
    for y, x in eye:
        b[y, x, :3] = (218, 180, 92)
    b[6, 8, :3] = (246, 232, 180)
    save('dreamers_manual', b)
    k = shade(['.' * 16] * 5 + ['..############..', '.##############.', '.##############.', '.##..........##.',
                                '.#............#.'] + ['.' * 16] * 6, 'leather')
    k = over(k, shade(disc(6.6, 7.5, 2.4, 2.6), 'gland'))
    for x in (4, 11):
        k[6, x, :3] = (196, 200, 204)
    save('blank_band', k)

    # worn: a 64x32 armour layer, the band round the brow
    w = np.zeros((32, 64, 4), np.uint8)
    w[10:13, 0:32, :3] = np.clip(paint('leather', 32, 3, 'front', 'u'), 0, 255)
    w[10:13, 0:32, 3] = 255
    w[9:13, 10:14, :3] = np.clip(ramp('gland', np.array([[.5, .8, .7, .4], [.7, .95, .7, .4], [.6, .7, .5, .3],
                                                          [.4, .5, .3, .2]])), 0, 255)
    w[9:13, 10:14, 3] = 255
    os.makedirs(ASSETS + 'textures/models/armor', exist_ok=True)
    for i in (1, 2):
        Image.fromarray(w).save(f'{ASSETS}textures/models/armor/blank_band_layer_{i}.png')

    # haze: mist that tiles
    n = sum(noise(32, 32, s) * a for s, a in ((14, .5), (7, .3), (3, .2)))
    q = np.concatenate([np.concatenate([n[:16, :16], n[:16, 15::-1]], 1), np.concatenate([n[15::-1, :16], n[15::-1, 15::-1]], 1)])[8:24, 8:24]
    img = np.zeros((16, 16, 4), np.uint8)
    lo, hi = np.array((120, 124, 134)), np.array((196, 200, 206))
    img[..., :3] = lo + (hi - lo) * np.clip((q - 0.25) * 2, 0, 1)[..., None]
    img[..., 3] = 255
    Image.fromarray(img).save(ASSETS + 'textures/block/dream_haze.png')


def grip():
    """What a gripped player sees: the crab's fingers over their eyes, three jointed bones and a claw each, unlit."""
    W, H = 512, 288
    yy, xx = np.mgrid[0:H, 0:W].astype(float)
    top = np.full((H, W), -1.0)     # how near the eye: what is in front wins
    light = np.zeros((H, W))
    horn = np.zeros((H, W), bool)

    def bone(ax, ay, bx, by, ra, rb, near, claw=False):
        """A tapering round limb between two points."""
        dx, dy = bx - ax, by - ay
        n2 = dx * dx + dy * dy
        t = np.clip(((xx - ax) * dx + (yy - ay) * dy) / n2, 0, 1)
        r = ra + (rb - ra) * t
        q = 1 - ((xx - ax - t * dx) ** 2 + (yy - ay - t * dy) ** 2) / np.maximum(r * r, 0.25)
        side = ((xx - ax) * dy - (yy - ay) * dx) / math.sqrt(n2)
        k = (q > 0) & (near + q * 0.2 > top)
        top[k] = near + q[k] * 0.2
        along = t * math.sqrt(n2)
        v = 0.06 + 0.34 * np.sqrt(np.maximum(q, 0)) + 0.05 * np.sin(side * 0.8)   # tendons down its length
        v -= 0.07 * (np.sin(along * 0.42 + side * 0.05) > 0.93)                     # creases across it
        light[k] = v[k] + (0.12 if claw else 0)
        horn[k] = claw

    for i in range(6):
        a = math.pi * (0.10 + 0.348 * i) + 0.12 * math.sin(i * 9)
        c, s = math.cos(a), math.sin(a)
        turn = 0.34 * (1 if i % 2 else -1)
        x, y = W / 2 + c * W * 0.6, H / 2 + s * H * 0.86
        size = 1 + 0.12 * math.sin(i * 5)
        near, head = 0.0, a + math.pi - turn * 0.8
        for length, r0, r1 in ((112, 40, 27), (86, 27, 19), (52, 19, 12)):
            nx, ny = x + math.cos(head) * length * size, y + math.sin(head) * length * size
            bone(x, y, nx, ny, r0 * size, r1 * size, near)
            bone(nx - 1, ny, nx + 1, ny, r1 * size * 1.28, r1 * size * 1.28, near + 0.12)   # the knuckle
            x, y, near, head = nx, ny, near + 0.2, head + turn
        bone(x, y, x + math.cos(head) * 42, y + math.sin(head) * 42, 10 * size, 1, near, True)
    grain = (noise(H, W, 9) - 0.5) * 0.16 + (noise(H, W, 3) - 0.5) * 0.12
    hide = np.repeat(np.repeat((light + grain)[::2, ::2], 2, 0), 2, 1)   # pixels as big as the crab's own
    on = np.repeat(np.repeat((top >= 0)[::2, ::2], 2, 0), 2, 1)
    nail = np.repeat(np.repeat(horn[::2, ::2], 2, 0), 2, 1)
    dark = np.clip(((xx / W - .5) ** 2 + (yy / H - .5) ** 2) * 3.4, 0, 1)
    img = np.zeros((H, W, 4), np.uint8)
    img[..., :3] = np.clip(np.where(nail[..., None], ramp('claw', hide), ramp('flesh', hide))
                           * (1 - 0.6 * dark[..., None]), 0, 255)
    img[..., 3] = 255
    img[~on] = 0
    img[..., 3][~on] = (90 + 165 * dark[~on]).astype(np.uint8)
    os.makedirs(ASSETS + 'textures/gui/kantrofarri', exist_ok=True)
    Image.fromarray(img).save(ASSETS + 'textures/gui/kantrofarri/grip.png')


if __name__ == '__main__':
    crab()
    father()
    items()
    grip()
