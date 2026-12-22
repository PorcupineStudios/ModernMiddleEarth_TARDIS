#!/usr/bin/env python3
"""Sculpts and paints the Weeping Angel: model, poses, stone textures, eye HUD and item icons.

    python3 tardis/tools/weeping_angel.py                    writes the assets
    python3 tardis/tools/weeping_angel.py --preview out.png  also draws every pose and texture, without the game

The model is boxes on bones, in units of 1/32 block (the renderer halves it: twice the texels of a vanilla mob), given
here by absolute place: x to its left, u up from the ground, -z in front. Poses are turns of the bones, kept in the
model file, so the game and the preview show the same. Everything is painted from noise in the model's own space, so
the grain, stains and cracks run on from one box to the next; nothing is drawn by hand or taken from anywhere.
"""
import argparse
import json
import math
import os

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '..', 'src', 'main', 'resources', 'assets', 'tardis_rb')
SIZE = (512, 256)


class Bone:
    def __init__(self, name, parent, pivot, rot=(0, 0, 0)):
        self.name, self.parent, self.pivot, self.rot, self.boxes = name, parent, pivot, rot, []

    def box(self, x, u, z, w, h, d, kind='cloth'):
        self.boxes.append({'at': (x, u, z), 'size': (w, h, d), 'kind': kind})
        return self


BONES = []


def bone(name, parent, pivot, rot=(0, 0, 0)):
    b = Bone(name, parent, pivot, rot)
    BONES.append(b)
    return b


def sculpt():
    # ---- the robe: a stack that flares to the ground, with folds standing off it
    robe = bone('robe', None, (0, 34, 0))
    robe.box(-6, 28, -4, 12, 7, 8).box(-7, 20, -5, 14, 8, 10).box(-8, 11, -6, 16, 9, 12)
    robe.box(-9, 3, -7, 18, 8, 14).box(-10, 0, -8, 20, 3, 16)
    folds = [(-7, 26, -4), (-3.5, 31, 3), (0.5, 24, -2), (4, 29, 5), (7.5, 22, 2)]
    for i, (x, high, lean) in enumerate(folds):
        for side, z in (('f', -1), ('b', 1)):
            # tipped out at the foot, as cloth hangs from a belt over a widening skirt
            f = bone(f'fold_{side}{i}', 'robe', (x * 0.62, high, z * (4.2 if high > 28 else 5)),
                     (z * 9.5, 0, -x * 1.2 + lean * 0.3))
            f.box(x * 0.62 - 1, 0.6, z * (4.2 if high > 28 else 5) - 1, 2, high - 0.6, 2)
    for i, (z, high) in enumerate(((-4, 24), (0, 28), (4, 22))):
        for side, s in (('l', 1), ('r', -1)):
            f = bone(f'fold_{side}{i}', 'robe', (s * 6, high, z), (-z * 1.2, 0, -s * 9))
            f.box(s * 6 - 1, 0.5, z - 1, 2, high - 0.5, 2)
    # ---- the body
    body = bone('body', None, (0, 34, 0))
    body.box(-5.5, 34, -3.5, 11, 7, 7).box(-7, 41, -4, 14, 9, 8).box(-5, 50, -3, 10, 2, 6)
    body.box(-6, 42.5, -5, 5, 4, 2).box(1, 42.5, -5, 5, 4, 2)
    body.box(-6.5, 33, -4.5, 13, 2, 9, 'belt')
    for i in range(5):  # the drape crossing from one shoulder to the other hip
        body.box(-6.6 + i * 2.3, 48 - i * 3, -4.8 + (i % 2) * 0.3, 3.4, 4, 1)
    body.box(-1.8, 24, -5.6, 1.6, 9, 1, 'belt').box(0.6, 21, -5.6, 1.6, 12, 1, 'belt')
    body.box(-2, 51, -2, 4, 4, 4, 'skin')
    # ---- the head: a calm face with a jaw that comes down
    head = bone('head', None, (0, 54, 0))
    head.box(-4.5, 57, -5, 9, 8, 9, 'face').box(-4, 55, -4, 8, 2, 8, 'skin')
    head.box(-0.6, 58.6, -5.9, 1.2, 1.2, 1.2, 'face').box(-0.45, 59.6, -5.6, 0.9, 2.2, 0.8, 'face')
    head.box(-4.9, 63.3, -5.2, 9.8, 2.9, 10, 'hair').box(-4, 66.2, -4.2, 8, 0.9, 8, 'hair')
    head.box(-5.05, 63, -5.4, 10.1, 0.8, 10.4, 'belt')
    for s in (1, -1):  # waves parted from the middle, framing the face and falling to the neck
        def at(x, w):
            return x if s > 0 else -x - w
        head.box(at(0.4, 2.4), 62.5, -5.5, 2.4, 1, 1, 'hair').box(at(2.6, 2.2), 61.5, -5.5, 2.2, 1.8, 1, 'hair')
        head.box(at(4, 1.3), 57.4, -5.1, 1.3, 5.8, 2.6, 'hair').box(at(4.3, 1.2), 55, -2.8, 1.2, 8.4, 7.4, 'hair')
        head.box(at(4, 1.7), 52.2, -1.4, 1.7, 4, 2.2, 'hair').box(at(3.4, 1.8), 51, 1.2, 1.8, 5, 2.2, 'hair')
        brow = bone('brow_' + ('l' if s > 0 else 'r'), 'head', (s * 0.9, 61.6, -5))
        brow.box(at(0.7, 2.9), 61.5, -5.35, 2.9, 0.5, 0.6, 'jaw')
        glare = bone('glare_' + ('l' if s > 0 else 'r'), 'head', (s * 2.2, 60.6, -5), (0, 0, s * -16))
        glare.box(at(1, 2.5), 60, -5.06, 2.5, 1.1, 0.2, 'mouth')
    head.box(-4.4, 54.4, 3.6, 8.8, 9.4, 1.8, 'hair').box(-2.5, 58.5, 5, 5, 5, 3, 'hair')
    head.box(-1.7, 59.2, 7.4, 3.4, 3.4, 1, 'hair')
    jaw = bone('jaw', 'head', (0, 57, 1))
    jaw.box(-3.2, 54.9, -4.8, 6.4, 2.2, 5.4, 'jaw').box(-2, 54.1, -4.9, 4, 1, 4, 'jaw')
    fangs = bone('fangs', 'head', (0, 57, 0))
    fangs.box(-2.9, 54, -4.1, 5.8, 3.2, 4, 'mouth')
    for i in range(7):
        long = (1.5, 2.7, 1.3, 1.0, 1.3, 2.7, 1.5)[i]
        fangs.box(-2.75 + i * 0.8, 57.1 - long, -4.75, 0.6, long, 0.6, 'tooth')
    low = bone('fangs_low', 'jaw', (0, 57, 1))
    for i in range(6):
        low.box(-2.35 + i * 0.8, 57, -4.6, 0.55, (1.8, 1, 0.8, 0.8, 1, 1.8)[i], 0.55, 'tooth')
    # ---- arms and wings, both sides from one description
    for side, s in (('l', 1), ('r', -1)):
        def at(x, w):  # a box's left edge, mirrored
            return x if s > 0 else -x - w

        up = bone(f'arm_{side}', None, (s * 8, 48, 0))
        up.box(at(6.2, 4.4), 46.5, -2.6, 4.4, 5, 5.2).box(at(6.4, 4), 38, -2.2, 4, 9, 4.4)
        up.box(at(6, 4.8), 40.5, -2.9, 4.8, 2.2, 5.8).box(at(6.6, 3.6), 37, -2, 3.6, 1.4, 4)
        fore = bone(f'fore_{side}', f'arm_{side}', (s * 8.4, 38, 0))
        fore.box(at(6.8, 3.2), 28.5, -1.7, 3.2, 10, 3.4, 'skin').box(at(6.6, 3.6), 31, -1.9, 3.6, 1.2, 3.8, 'belt')
        hand = bone(f'hand_{side}', f'fore_{side}', (s * 8.4, 28.5, 0))
        hand.box(at(6.9, 3), 25.4, -1.5, 3, 3.4, 3, 'skin')
        thumb = bone(f'thumb_{side}', f'hand_{side}', (s * 8.4, 27.4, -1.3), (-28, 0, 0))
        thumb.box(at(7.9, 1), 24.6, -1.9, 1, 2.8, 1, 'skin')
        for i, long in enumerate((3.2, 3.6, 3.4, 2.6)):
            z = -1.5 + i * 0.78
            f = bone(f'finger_{side}{i}', f'hand_{side}', (s * 8.2, 25.6, z + 0.35), ((i - 1.5) * 5, 0, 0))
            f.box(at(7.7, 1), 25.6 - long, z, 1, long, 0.7, 'skin')
            c = bone(f'claw_{side}{i}', f'finger_{side}{i}', (s * 8.2, 25.6 - long, z + 0.35), (0, 0, s * -14))
            c.box(at(7.9, 0.6), 23.2 - long, z + 0.05, 0.6, 2.4, 0.6, 'tooth')

        wing = bone(f'wing_{side}', None, (s * 2.5, 45, 4), (6, s * -24, 0))
        wing.box(at(2, 3), 42, 3.6, 3, 9, 2.6, 'feather')
        arch = bone(f'arch_{side}', f'wing_{side}', (s * 3.4, 50, 5), (0, 0, s * 38))
        arch.box(at(2.2, 2.8), 49, 3.8, 2.8, 12, 2.4, 'feather')
        tip = bone(f'tip_{side}', f'arch_{side}', (s * 3.6, 60, 5), (0, 0, s * 84))
        tip.box(at(2.4, 2.4), 59, 3.9, 2.4, 10, 2.2, 'feather').box(at(2.6, 1.8), 69, 4.1, 1.8, 2.2, 1.8, 'feather')
        # three rows, the long ones furthest back; each feather its own bone, fanned from the bend of the wing
        rows = ((9, 30, 41, 6.4, 2.6), (8, 17, 24, 5.4, 2.4), (7, 7, 11, 4.4, 2.2))
        for r, (n, inner, outer, z, w) in enumerate(rows):
            for i in range(n):
                t = i / (n - 1)
                x = 3.2 + t * 13.4
                top = 51 + math.sin(min(1, t * 1.25) * math.pi * 0.62) * 9.5 - r * 0.4
                long = inner + (outer - inner) * math.sin(t * math.pi * 0.62) - (6 if r == 0 and i == n - 1 else 0)
                lift = 0.32 * (i % 2)  # each lies over the next
                f = bone(f'feather_{side}{r}{i}', f'wing_{side}', (s * x, top, z + lift), (1.5 - r, 0, s * (1 - 9 * t)))
                f.box(at(x - w / 2, w), top - long + 1.2, z - 0.4 + lift, w, long - 1.2, 0.8, 'feather')
                f.box(at(x - w / 2 + 0.5, w - 1), top - long, z - 0.35 + lift, w - 1, 1.2, 0.7, 'feather')


# Turns in degrees for each bone; "hide" lists bones not seen in the pose.
def both(name, x, y, z):
    return {f'{name}_l': (x, y, z), f'{name}_r': (x, -y, -z)}


POSES = {
    'weeping': {'hide': ['fangs', 'fangs_low', 'glare_l', 'glare_r'] + [f'claw_{s}{i}' for s in 'lr' for i in range(4)],
                'turn': {'head': (16, 0, 0), 'body': (2, 0, 0), **both('arm', -78, 22, -8), **both('fore', -98, 0, 22),
                         **both('hand', 14, 0, 0)}},
    'watching': {'hide': ['fangs', 'fangs_low', 'glare_l', 'glare_r'] + [f'claw_{s}{i}' for s in 'lr' for i in range(4)],
                 'turn': {'head': (-2, 0, 3), **both('arm', -6, 0, -7), **both('fore', -16, 0, 4),
                          **both('wing', 0, 8, 0)}},
    'reaching': {'hide': ['fangs', 'fangs_low', 'glare_l', 'glare_r'],
                 'turn': {'head': (-6, 0, 0), 'body': (4, 0, 0), 'arm_r': (-88, 10, 0), 'fore_r': (-8, 0, 0),
                          'hand_r': (-12, 0, 0), 'arm_l': (-34, 0, -10), 'fore_l': (-62, 0, 0), 'hand_l': (20, 0, 0),
                          **both('wing', 0, 20, 0)}},
    'screaming': {'hide': [],
                  'turn': {'head': (-10, 0, 0), 'jaw': (34, 0, 0), 'brow_l': (0, 0, -20), 'brow_r': (0, 0, 20), 'body': (8, 0, 0), **both('arm', -104, -14, 8),
                           **both('fore', -34, 0, 0), **both('hand', 34, 0, 0), **both('wing', -4, 36, -8)}},
}


# ------------------------------------------------------------------------------------------------ where things go

def rot(r):
    x, y, z = (math.radians(v) for v in r)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return rz @ ry @ rx


def game(p):
    """The model file's space: y down, the ground at 24."""
    return np.array([p[0], 24 - p[1], p[2]], float)


def pack():
    """A place on the texture for every box, tallest first in shelves."""
    boxes = [b for bn in BONES for b in bn.boxes]
    for b in boxes:
        b['px'] = tuple(max(1, math.ceil(v * (2 if b['kind'] in FINE else 1) - 0.01)) for v in b['size'])
    x = y = shelf = 0
    for b in sorted(boxes, key=lambda b: -(b['px'][1] + b['px'][2])):
        w, h, d = b['px']
        fw, fh = 2 * (w + d), h + d
        if x + fw > SIZE[0]:
            x, y, shelf = 0, y + shelf, 0
        b['uv'] = (x, y)
        x += fw
        shelf = max(shelf, fh)
    if y + shelf > SIZE[1]:
        raise SystemExit(f'the texture is too small: needs {y + shelf} rows')


def faces(b):
    """(name, uv corner, columns, rows, function from texel centres (0-1, 0-1) to the box's own (x, down, z))."""
    w, h, d = b['px']
    u, v = b['uv']
    return [
        ('right', (u, v + d), d, h, lambda s, t: (0 * s, t, 1 - s)),
        ('front', (u + d, v + d), w, h, lambda s, t: (s, t, 0 * s)),
        ('left', (u + d + w, v + d), d, h, lambda s, t: (0 * s + 1, t, s)),
        ('back', (u + 2 * d + w, v + d), w, h, lambda s, t: (1 - s, t, 0 * s + 1)),
        ('top', (u + d, v), w, d, lambda s, t: (s, 0 * s, 1 - t)),
        ('bottom', (u + d + w, v), w, d, lambda s, t: (s, 0 * s + 1, 1 - t)),
    ]


# ------------------------------------------------------------------------------------------------ stone

def lattice(ix, iy, iz, seed):
    n = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263 + iz.astype(np.int64) * 2147483647
         + seed * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def noise(p, scale, seed):
    q = p / scale
    i = np.floor(q)
    f = q - i
    f = f * f * (3 - 2 * f)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = np.abs(1 - dx - f[..., 0]) * np.abs(1 - dy - f[..., 1]) * np.abs(1 - dz - f[..., 2])
                out = out + w * lattice(i[..., 0] + dx, i[..., 1] + dy, i[..., 2] + dz, seed)
    return out


def cracks(p, scale, seed):
    """Distance between the two nearest of scattered points: near 0 along the lines where stone splits."""
    q = p / scale + (noise(p, 5, seed + 9)[..., None] - 0.5) * 0.5
    i = np.floor(q)
    best = np.full(q.shape[:-1] + (2,), 9.0)
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            for dz in (-1, 0, 1):
                c = i + (dx, dy, dz)
                at = c + np.stack([lattice(c[..., 0], c[..., 1], c[..., 2], seed + k) for k in range(3)], -1)
                d = np.sqrt(((q - at) ** 2).sum(-1))
                far = np.minimum(best[..., 1], np.maximum(d, best[..., 0]))
                best = np.stack([np.minimum(best[..., 0], d), far], -1)
    return best[..., 1] - best[..., 0]


# how each kind of surface sits against the bare stone
TONE = {'cloth': 0, 'skin': 0.05, 'face': 0.05, 'jaw': 0.04, 'hair': -0.06, 'belt': -0.08, 'feather': 0.01,
        'mouth': -0.62, 'tooth': 0.2}


# Kinds painted at twice the texels: a face is read from close by
FINE = ('face', 'jaw', 'hair', 'skin', 'mouth')


def blob(tone, x, y, rx, ry, v):
    """A soft dab, in shares of the face's width and height."""
    rows, cols = tone.shape
    c, r = np.meshgrid((np.arange(cols) + 0.5) / cols, (np.arange(rows) + 0.5) / rows)
    d = ((c - x) / rx) ** 2 + ((r - y) / ry) ** 2
    tone += np.clip(1.25 - d, 0, 1) * v


def face_marks(tone, worn):
    """The face above the mouth: a brow, long hollow eyes without pupils, cheeks, the upper lip. Worn, it fades."""
    k = 1 - 0.5 * worn
    for m in (-1, 1):
        blob(tone, 0.5 + m * 0.25, 0.44, 0.17, 0.13, -0.20 * k)   # the socket
        blob(tone, 0.5 + m * 0.25, 0.47, 0.13, 0.055, 0.17 * k)   # the blank eye in it
        blob(tone, 0.5 + m * 0.25, 0.385, 0.15, 0.03, -0.20 * k)  # the crease of the lid
        blob(tone, 0.5 + m * 0.25, 0.545, 0.12, 0.022, -0.16 * k)
        blob(tone, 0.5 + m * 0.31, 0.68, 0.12, 0.10, 0.07 * k)    # the cheek, and the hollow under it
        blob(tone, 0.5 + m * 0.40, 0.88, 0.10, 0.16, -0.12 * k)
        blob(tone, 0.5 + m * 0.10, 0.76, 0.035, 0.03, -0.18 * k)  # a nostril
    blob(tone, 0.5, 0.16, 0.34, 0.10, 0.06 * k)
    blob(tone, 0.5, 0.955, 0.17, 0.035, -0.20 * k)                # the upper lip
    blob(tone, 0.5, 0.87, 0.04, 0.04, -0.06 * k)


def jaw_marks(tone, worn):
    k = 1 - 0.5 * worn
    blob(tone, 0.5, 0.06, 0.22, 0.06, -0.22 * k)                  # where the lips meet
    blob(tone, 0.5, 0.24, 0.16, 0.10, 0.09 * k)
    blob(tone, 0.5, 0.42, 0.15, 0.06, -0.14 * k)
    blob(tone, 0.5, 0.72, 0.16, 0.16, 0.06 * k)


def paint(worn):
    """One texture. worn: 0 whole, 1 an eroded lump."""
    img = np.zeros((SIZE[1], SIZE[0], 4), np.uint8)
    for bn in BONES:
        for bi, b in enumerate(bn.boxes):
            size = np.array(b['size'], float)
            corner = game((b['at'][0], b['at'][1] + size[1], b['at'][2]))
            for name, (u, v), cols, rows, where in faces(b):
                s, t = np.meshgrid((np.arange(cols) + 0.5) / cols, (np.arange(rows) + 0.5) / rows)
                p = corner + np.stack(where(s, t), -1) * size
                up = 24 - p[..., 1]
                tone = np.full((rows, cols), 0.60 - 0.06 * worn)
                tone += TONE[b['kind']]
                # the grain, and big soft patches where it weathered differently
                tone += (noise(p, 1.1, 1) - 0.5) * (0.07 + 0.12 * worn) + (noise(p, 4, 2) - 0.5) * (0.08 + 0.1 * worn)
                tone += (noise(p, 14, 3) - 0.5) * 0.14
                # rain has run down it: streaks, long in height
                streak = noise(p * (1, 0.12, 1), 1.6, 4)
                tone -= np.clip(streak - 0.55, 0, 1) * (0.34 + 0.4 * worn) * (name not in ('top', 'bottom'))
                # light from above, dirt from below
                tone += {'top': 0.12, 'bottom': -0.2, 'front': 0.03, 'back': -0.02}.get(name, -0.03)
                tone += np.clip(up / 67, 0, 1) * 0.08 - 0.05
                if cols > 2 and rows > 2:
                    tone[0, :] += 0.07
                    tone[-1, :] -= 0.08
                    tone[:, 0] -= 0.03
                    tone[:, -1] -= 0.03
                if b['kind'] == 'hair' and name != 'top':
                    tone += np.sin(p[..., 0] * 2.6 + p[..., 2] * 2.6 + np.sin(up * 0.9) * 1.1) * 0.08
                if b['kind'] == 'hair' and name == 'top':
                    tone += np.sin(np.abs(p[..., 0]) * 3) * 0.06
                if b['kind'] == 'cloth' and name not in ('top', 'bottom'):
                    tone += np.sin(p[..., 0] * 1.7 + p[..., 2] * 1.3 + noise(p, 6, 5) * 5) * 0.05
                if b['kind'] == 'feather' and name in ('front', 'back') and rows > 6:
                    mid = (cols - 1) / 2
                    c, r = np.meshgrid(np.arange(cols), np.arange(rows))
                    tone += np.where(np.abs(c - mid) < 0.6, 0.07, 0) - ((r + (np.abs(c - mid) * 2)) % 4 < 1) * 0.07
                if b['kind'] == 'face' and name == 'front' and b['size'][0] > 5:
                    face_marks(tone, worn)
                if b['kind'] == 'jaw' and name == 'front' and b['size'][1] > 1.5:
                    jaw_marks(tone, worn)
                rgb = np.stack([tone * 1.0, tone * 1.0, tone * 0.955], -1)
                # splits, few and fine on a whole one
                split = cracks(p, 13 - 4 * worn, 20)
                line = (split < 0.035 + 0.05 * worn) & (noise(p, 9, 8) > 0.62 - 0.34 * worn)
                rgb[line] *= 0.6
                # pits eaten into a starved one
                if worn > 0:
                    pit = noise(p, 1.9, 11) * 0.6 + noise(p, 5, 12) * 0.4
                    rgb *= 1 - np.clip(pit - (0.72 - 0.14 * worn), 0, 0.2)[..., None] * 2.2 * worn
                # lichen in patches, moss climbing from the ground
                if b['kind'] not in ('mouth', 'tooth'):
                    lichen = np.clip((noise(p, 5.5, 14) + noise(p, 1.4, 15) * 0.4 - (1.03 - 0.17 * worn)) * 6, 0, 0.6)
                    rgb = rgb * (1 - lichen[..., None]) + np.array([0.60, 0.61, 0.44]) * lichen[..., None]
                    moss = np.clip((noise(p, 4, 16) + noise(p, 1.2, 17) * 0.4 - 0.66 - up / (26 + 22 * worn)) * 5, 0,
                                   0.75)
                    green = np.array([0.30, 0.36, 0.20]) * (0.8 + noise(p, 0.9, 18)[..., None] * 0.5)
                    rgb = rgb * (1 - moss[..., None]) + green * moss[..., None]
                img[v:v + rows, u:u + cols, :3] = np.clip(rgb * 255, 8, 250)
                img[v:v + rows, u:u + cols, 3] = 255
    return img


# ------------------------------------------------------------------------------------------------ out

def model():
    pivots = {b.name: game(b.pivot) for b in BONES}
    pivots[None] = np.zeros(3)
    out = []
    for b in BONES:
        boxes = []
        for x in b.boxes:
            corner = game((x['at'][0], x['at'][1] + x['size'][1], x['at'][2])) - pivots[b.name]
            boxes.append({'origin': [round(float(v), 3) for v in corner], 'size': list(x['px']), 'uv': list(x['uv']),
                          'real': [round(float(v), 3) for v in x['size']]})
        out.append({'name': b.name, 'parent': b.parent,
                    'pivot': [round(float(v), 3) for v in pivots[b.name] - pivots[b.parent]],
                    'rotation': [round(float(v), 3) for v in b.rot], 'boxes': boxes})
    return {'_comment': 'Written by tools/weeping_angel.py: change that, not this.', 'texture': list(SIZE),
            'bones': out, 'poses': POSES}


def eye_frames():
    """The eye on the HUD: 8 frames across, wide open and wet to nearly shut and bloodshot; under them, shut."""
    w, h = 24, 14
    sheet = np.zeros((h * 2, w * 8, 4), np.uint8)
    for f in range(9):
        shut = f == 8
        dry = 1 if shut else f / 7
        gap = 0.0 if shut else 5.2 * (1 - 0.72 * dry)
        ox, oy = (0, h) if shut else (f * w, 0)
        for y in range(h):
            for x in range(w):
                nx = (x - 11.5) / 11
                lid = gap * max(0, 1 - nx * nx) ** 0.75
                dy = y - 6.5
                low = 5.2 * 0.45 * max(0, 1 - nx * nx)
                if shut:
                    edge = abs(dy - low) < 0.7 and abs(nx) < 0.96
                    lash = 0 < dy - low < 3 and x % 4 == 0 and abs(nx) < 0.85
                    if edge or lash:
                        sheet[oy + y, ox + x] = (225, 222, 210, 255 if edge else 170)
                    continue
                if abs(nx) > 1:
                    continue
                if -lid <= dy <= max(low, lid * 0.8):
                    r = math.hypot((x - 11.5), dy)
                    if r < 1.7:
                        c = (18, 20, 24)
                    elif r < 3.9:
                        c = (96, 128, 138) if r < 3.1 else (52, 74, 84)
                    else:
                        vein = dry > 0.25 and (x * 7 + y * 13 + (x * y) % 5) % 7 < dry * 4
                        c = (236, 232, 222) if not vein else (206, int(190 - 90 * dry), int(180 - 90 * dry))
                    if math.hypot(x - 13, dy + 1.6) < 0.9 and dry < 0.7:
                        c = (255, 255, 255)
                    sheet[oy + y, ox + x] = (*c, 255)
                if abs(dy + lid) < 0.75 or abs(dy - max(low, lid * 0.8)) < 0.6:
                    sheet[oy + y, ox + x] = (48, 38, 34, 255)
    return sheet


def dust_overlay():
    """Stone creeping in from the edges of the sight of someone with an angel in their eye."""
    n = 256
    y, x = np.mgrid[0:n, 0:n]
    p = np.stack([x / 6.0, y / 6.0, 0 * x], -1).astype(float)
    r = np.hypot((x - 127.5) / 128, (y - 127.5) / 128)
    grain = 0.42 + (noise(p, 1.1, 1) - 0.5) * 0.18 + (noise(p, 5, 2) - 0.5) * 0.2
    split = cracks(p, 7, 20)
    grain = np.where(split < 0.05, grain * 0.45, grain)
    a = np.clip((r + (noise(p, 6, 3) - 0.5) * 0.5 - 0.62) * 2.6, 0, 1)
    out = np.zeros((n, n, 4), np.uint8)
    out[..., :3] = np.clip(grain[..., None] * np.array([1, 1, 0.95]) * 255, 0, 255)
    out[..., 3] = a * 235
    return out


def icons(stone):
    """16 by 16 item icons."""
    out = {}

    def blank():
        return np.zeros((16, 16, 4), np.uint8)

    def rows(art, key):
        i = blank()
        for y, line in enumerate(art):
            for x, ch in enumerate(line[:16]):
                if ch in key:
                    i[y, x] = (*key[ch], 255)
        return i

    s = {'1': (52, 53, 50), '2': (92, 94, 89), '3': (126, 128, 121), '4': (158, 160, 151), '5': (190, 191, 181),
         'm': (84, 96, 58)}
    out['angel_statue'] = rows([
        "......2222......", ".....245542.....", ".22..344443..22.", "2432.244442.2342", "2543.1433411.3452",
        "2453234554323542", "2443245555423442", "1443.355553.3441", "1342.234432.2431", "1332.244442.2331",
        ".231.244542.132.", ".121.344543.121.", "..1.23445432.1..", "....23443432....", "...m2344343m2...",
        "...1m22m222m1..."], s)
    q = {'1': (58, 52, 74), '2': (104, 98, 122), '3': (150, 148, 160), '4': (196, 196, 200), '5': (238, 236, 255),
         'v': (150, 112, 214)}
    out['quantum_dust'] = rows([
        "................", "................", "...........5....", "....v...........", ".......4....v...",
        "................", ".....5..3.......", "......v343......", "....4.34543..5..", ".....3444v32....",
        "....34454432....", "...2v344344321..", "..234443v443221.", ".12333443332v21.", "..1122332222211.",
        "....11111111...."], q)
    c = {'k': (52, 34, 24), 'b': (112, 66, 40), 'c': (184, 108, 70), 'C': (226, 154, 108), 'g': (44, 58, 60),
         'G': (112, 196, 176), 'r': (196, 52, 44), 'y': (236, 200, 96), 'w': (222, 218, 200), 's': (120, 124, 128)}
    out['timey_wimey_detector'] = rows([
        "..........s.....", ".r.......sws....", ".s......s.w.s...", ".s........s.....", ".s..kkkkkkskk...",
        ".kkkbCCCCCCCbk..", ".kbCcccccccccbk.", ".kCcwwwwckkkkck.", ".kCwkwwwwkGgGkk.", ".kCwwkwwwkgGgkk.",
        ".kCwwwkwwkGGgkk.", ".kbcwwwwckkkkck.", ".kbccccccryrcbk.", ".kkbbbbbbbbbbkk.", "..kykkkkkkkkyk..",
        "...k........k..."], c)
    m = {'k': (52, 34, 24), 'c': (184, 108, 70), 'C': (226, 154, 108), 'a': (150, 164, 176), 'A': (196, 210, 220),
         'W': (244, 250, 255), 'v': (150, 130, 196), 'd': (108, 118, 134), 'b': (112, 66, 40)}
    out['angel_mirror'] = rows([
        "......kkkk......", "....kkCCCCkk....", "...kCAAAAAACk...", "..kCAWWAAAAack..", "..kCWWAAAAaack..",
        ".kCAWAAAvAaaack.", ".kCAAAAAAAaadck.", ".kCAAAvAAaaadck.", "..kcAAAAaaadck..", "..kcaaaaaaddck..",
        "...kcaavaddck...", "....kkccccbk....", "......kccbk.....", ".......kCbk.....", ".......kCbk.....",
        "........kk......"], m)
    b = {'k': (44, 30, 22), 'b': (108, 70, 44), 'B': (140, 96, 60), 'w': (228, 220, 196), 'W': (246, 240, 222),
         'g': (178, 170, 150), 'c': (40, 40, 42), 'd': (92, 90, 88), 'o': (196, 142, 72)}
    out['sketchbook'] = rows([
        ".............oo.", "..kkkkkkkkk.ocko", ".kbBBBBBBBBkcok.", ".kbwWWWWWWWcok..", ".kbwWWdWWWcoWk..",
        ".kbwWdddWcoWwk..", ".kbwWWdWWcWWwk..", ".kbwWdddWWWWwk..", ".kbwddddddWWwk..", ".kbwdWddWdWWwk..",
        ".kbwWWddWWWWwk..", ".kbwWdddWWWWwk..", ".kbwWddddWWWgk..", ".kbbgggggggggk..", "..kkkkkkkkkkkk..",
        "................"], b)
    return out


def drawing(skin, pose, view, scale, top, worn):
    """A page, 64 by 64, with the angel on it in charcoal: the figure's light and dark, hatched, rubbed at the edges."""
    n = 64
    big = splat(skin, POSES[pose], view, scale * 4, (n * 4, n * 4), top).astype(float)
    figure = (np.abs(big - np.array((74, 88, 104))).sum(2) > 2).astype(float)
    tone = big.mean(2)
    cell = lambda a: a.reshape(n, 4, n, 4).mean((1, 3))
    cover, tone = cell(figure), cell(tone * figure) / np.maximum(cell(figure), 1e-3)
    inside = cover > 0.4
    lo, hi = np.percentile(tone[inside], (4, 96))
    tone = np.clip((tone - lo) / (hi - lo), 0, 1)
    y, x = np.mgrid[0:n, 0:n]
    grain = np.random.default_rng(7).random((n, n))
    paper = np.array((226, 212, 180)) - (grain[..., None] * 12) - worn * 26 * (
        np.hypot(x - 31.5, y - 31.5) / 45)[..., None] ** 2
    edge = inside & ~(np.roll(inside, 1, 0) & np.roll(inside, -1, 0) & np.roll(inside, 1, 1) & np.roll(inside, -1, 1))
    dark = np.where(inside, 0.12 + 0.72 * (1 - tone) ** 1.2, 0)
    dark += np.where(inside & (tone < 0.6) & ((x + y) % 3 == 0), 0.18, 0)          # hatching in the shade
    dark = np.where(edge, np.maximum(dark, 0.72), dark)
    # loose strokes round it, more the further it has come
    near = np.zeros((n, n), bool)
    for d in range(1, 4 + int(worn * 5)):
        near |= np.roll(inside, d, 1) | np.roll(inside, -d, 1)
    dark += np.where(near & ~inside & ((x * 2 + y) % 5 == 0) & (grain > 0.35), 0.16 + 0.3 * worn, 0)
    dark = np.clip(dark * (0.86 + 0.28 * grain), 0, 0.94)[..., None]
    page = paper * (1 - dark) + np.array((34, 32, 34)) * dark
    out = np.zeros((n, n, 4), np.uint8)
    out[..., :3], out[..., 3] = np.clip(page, 0, 255), 255
    rim = np.minimum.reduce([x - 5, 58 - x, y - 1, 62 - y])
    ragged = (grain > 0.8) & (rim == 0)
    out[(rim < 0) | ragged] = 0
    out[rim == 0, :3] = out[rim == 0, :3] * 0.82
    return out


DRAWINGS = (('weeping', 22, 0.88, 47, 0.0), ('watching', -16, 0.94, 47, 0.3), ('reaching', 24, 1.5, 48, 0.65),
            ('screaming', 0, 3.1, 46.5, 1.0))


def splat(img, bones_pose, view, scale, size, top=48):
    """Draws the model by its texels, nearest on top (no game, no GPU)."""
    byname = {b.name: b for b in BONES}
    turn, hide = bones_pose['turn'], set(bones_pose['hide'])
    mats = {}

    def mat(name):
        if name is None:
            return np.eye(3), np.zeros(3)
        if name not in mats:
            b = byname[name]
            pr, pt = mat(b.parent)
            own = np.array(b.rot, float) + np.array(turn.get(name, (0, 0, 0)), float)
            rel = game(b.pivot) - (game(byname[b.parent].pivot) if b.parent else 0)
            mats[name] = (pr @ rot(own), pr @ rel + pt)
        return mats[name]

    pts, cols = [], []
    k = max(2, math.ceil(scale * 1.6))
    sub = (np.arange(k) + 0.5) / k
    for b in BONES:
        gone, up = False, b
        while up is not None:
            gone |= up.name in hide
            up = byname.get(up.parent)
        if gone:
            continue
        r, t = mat(b.name)
        for x in b.boxes:
            corner = game((x['at'][0], x['at'][1] + x['size'][1], x['at'][2])) - game(b.pivot)
            for name, (u, v), nc, nr, where in faces(x):
                s, q = np.meshgrid((np.arange(nc)[:, None] + sub).ravel() / nc, (np.arange(nr)[:, None] + sub).ravel()
                                   / nr)
                p = corner + np.stack(where(s, q), -1) * np.array(x['size'])
                normal = r @ {'right': (-1, 0, 0), 'left': (1, 0, 0), 'front': (0, 0, -1), 'back': (0, 0, 1),
                              'top': (0, -1, 0), 'bottom': (0, 1, 0)}[name]
                light = 0.62 + 0.38 * max(0, float(np.dot(normal, np.array([0.35, -0.75, -0.56]))))
                ci = np.minimum((s * nc).astype(int), nc - 1) + u
                ri = np.minimum((q * nr).astype(int), nr - 1) + v
                pts.append((p.reshape(-1, 3) @ r.T) + t)
                cols.append(img[ri.ravel(), ci.ravel(), :3] * light)
    pts, cols = np.concatenate(pts) @ rot((0, view, 0)).T, np.concatenate(cols)
    sx = (size[0] / 2 - pts[:, 0] * scale).astype(int)
    sy = ((pts[:, 1] + top) * scale).astype(int)
    ok = (sx >= 0) & (sx < size[0]) & (sy >= 0) & (sy < size[1])
    order = np.argsort(-pts[ok, 2])
    out = np.full((size[1], size[0], 3), (74, 88, 104), np.uint8)
    out[sy[ok][order], sx[ok][order]] = np.clip(cols[ok][order], 0, 255)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--preview')
    args = ap.parse_args()
    sculpt()
    pack()
    os.makedirs(os.path.join(ASSETS, 'textures/entity/weeping_angel'), exist_ok=True)
    os.makedirs(os.path.join(ASSETS, 'textures/gui/angel'), exist_ok=True)
    os.makedirs(os.path.join(ASSETS, 'textures/item'), exist_ok=True)
    os.makedirs(os.path.join(ASSETS, 'models/item'), exist_ok=True)
    os.makedirs(os.path.join(ASSETS, 'creature_models'), exist_ok=True)
    with open(os.path.join(ASSETS, 'creature_models/weeping_angel.json'), 'w') as f:
        json.dump(model(), f, separators=(',', ':'))
        f.write('\n')
    skins = {}
    for name, worn in (('whole', 0.0), ('weathered', 0.5), ('eroded', 1.0)):
        skins[name] = paint(worn)
        Image.fromarray(skins[name]).save(os.path.join(ASSETS, f'textures/entity/weeping_angel/{name}.png'))
    Image.fromarray(eye_frames()).save(os.path.join(ASSETS, 'textures/gui/angel/eye.png'))
    Image.fromarray(dust_overlay()).save(os.path.join(ASSETS, 'textures/gui/angel/stone.png'))
    for name, i in icons(skins['whole']).items():
        Image.fromarray(i).save(os.path.join(ASSETS, f'textures/item/{name}.png'))
        with open(os.path.join(ASSETS, f'models/item/{name}.json'), 'w') as f:
            json.dump({'parent': 'minecraft:item/handheld' if name == 'angel_mirror' else 'minecraft:item/generated',
                       'textures': {'layer0': f'tardis_rb:item/{name}'}}, f, indent=2)
            f.write('\n')
    pages = [drawing(skins['whole'], *d) for d in DRAWINGS]
    for i, page in enumerate(pages):
        name = 'angel_drawing' + (f'_{i}' if i else '')
        Image.fromarray(page).save(os.path.join(ASSETS, f'textures/item/{name}.png'))
        # in an item frame it fills the frame
        body = {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'tardis_rb:item/{name}'},
                'display': {'fixed': {'rotation': [0, 180, 0], 'scale': [1.4, 1.4, 1]}}}
        if not i:
            body['overrides'] = [{'predicate': {'tardis_rb:grown': at}, 'model': f'tardis_rb:item/{name}_{k}'}
                                 for k, at in ((1, 0.25), (2, 0.5), (3, 0.75))]
        with open(os.path.join(ASSETS, f'models/item/{name}.json'), 'w') as f:
            json.dump(body, f, indent=2)
            f.write('\n')
    with open(os.path.join(ASSETS, 'models/item/weeping_angel_spawn_egg.json'), 'w') as f:
        json.dump({'parent': 'minecraft:item/template_spawn_egg'}, f, indent=2)
        f.write('\n')
    if args.preview:
        Image.fromarray(np.concatenate(pages, 1)).resize((1536, 384), 0).save(args.preview.replace('.png', '_pages.png'))
        w, h = 300, 470
        close = [splat(skins[k], POSES[p], v, 26, (450, 470), 45) for k, p, v in (
            ('whole', 'watching', 12), ('whole', 'screaming', -14), ('weathered', 'watching', -20),
            ('eroded', 'screaming', 10))]
        Image.fromarray(np.concatenate(close, 1)).save(args.preview.replace('.png', '_faces.png'))
        shots = [('whole', p, v) for p, v in (('weeping', 25), ('watching', -25), ('reaching', 35), ('screaming', 20))]
        shots += [('weathered', 'weeping', 160), ('eroded', 'watching', 20), ('whole', 'weeping', 0),
                  ('weathered', 'screaming', 0)]
        sheet = np.zeros((h * 2, w * 4, 3), np.uint8)
        for i, (skin, pose, view) in enumerate(shots):
            y, x = divmod(i, 4)
            sheet[y * h:(y + 1) * h, x * w:(x + 1) * w] = splat(skins[skin], POSES[pose], view, 6, (w, h))
        Image.fromarray(sheet).save(args.preview)


if __name__ == '__main__':
    main()
