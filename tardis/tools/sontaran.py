"""The Sontarans' art, made here so its pieces stay in step: model, skins, item models, sounds.

Writes, under tardis/src/main/resources/assets:
- tardis_rb/sontaran/model.json: bones and boxes (model pixels, y down, -z forward), read by
  creature/sontaran/client/SontaranModel; boxes with their texture offsets, packed here
- tardis_rb/textures/entity/sontaran/<look>.png: a skin per look (LOOKS), painted per box face by what the box is, at
  twice the usual resolution; and vent.png, the part that glows
- tardis_rb/{textures,models}/item/sontaran_*: the gear
- tardis_rb_sontaran/sounds.json and sounds/*.ogg, all synthesised (needs ffmpeg)

Run from the repo root: python3 tardis/tools/sontaran.py [--no-sounds]
"""
import json
import math
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np
from PIL import Image

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets")
NS = "tardis_rb"
SOUND_NS = "tardis_rb_sontaran"
TEX_W, TEX_H, DETAIL = 128, 96, 2

# ---------------------------------------------------------------- the model
BONES = []
SUIT = []      # their armour on a person: bones named <vanilla bone>_<slot>


def bone(name, parent, pivot, boxes=(), rot=(0, 0, 0), into=BONES):
    into.append({"name": name, "parent": parent, "pivot": list(pivot), "rotation": list(rot),
                  "boxes": [{"origin": list(o), "size": list(s), "role": r} for o, s, r in boxes]})


bone("body", None, (0, 16, 0), [
    ((-6, -10, -3.5), (12, 10, 7), "suit"),
    ((-5, -9, -4.5), (10, 5, 1), "chest"),
    ((-5, -8, 3.5), (10, 6, 1), "back"),
    ((-6.5, -2, -4), (13, 2, 8), "belt"),
    ((-1.5, -2.5, -5), (3, 3, 1), "buckle"),
    ((3.5, -2.5, -5), (2, 3, 1), "pouch"),
    ((-5.5, -2.5, -5), (2, 3, 1), "pouch"),
    # the collar the head and helmet sit in: a ring of four walls, not a block
    ((-6, -12, -5), (12, 3, 2), "collar"),
    ((-6, -12, 3), (12, 3, 2), "collar"),
    ((-6, -12, -3), (2, 3, 6), "collar"),
    ((4, -12, -3), (2, 3, 6), "collar"),
])
bone("vent", "body", (0, -10.5, 5), [
    ((-2, -2, 0), (4, 4, 1), "vent_ring"),
    ((-1, -1, 0.5), (2, 2, 1), "vent"),
])
bone("insignia", "body", (0, 0, 0), [        # officers only
    ((-7, -11, -4), (3, 1, 8), "gold"),
    ((4, -11, -4), (3, 1, 8), "gold"),
    ((2, -8, -5), (2, 2, 1), "gold"),
])
bone("satchel", "body", (0, 0, 0), [         # medics only
    ((6, -4, -3), (2, 5, 6), "satchel"),
    ((-3, -7, 4.5), (6, 4, 2), "satchel"),
])
bone("bandolier", "body", (0, 0, 0), [       # grenadiers only
    ((-4.5, -4, -5.5), (2, 2, 2), "grenade"),
    ((-2, -4, -5.5), (2, 2, 2), "grenade"),
    ((0.5, -4, -5.5), (2, 2, 2), "grenade"),
    ((3, -4, -5.5), (2, 2, 2), "grenade"),
])
bone("head", None, (0, 5, 0))
bone("face", "head", (0, 0, 0), [
    ((-4.5, -5, -4), (9, 5, 8), "head"),
    ((-4, -7, -3.5), (8, 2, 7), "scalp"),
    ((-3, -8, -2.5), (6, 1, 5), "scalp"),
    ((-5, -2.5, -3.5), (10, 3, 6), "jowl"),
    ((-4, -4.6, -4.6), (8, 1, 1), "brow"),
    ((-1, -3.4, -5), (2, 2, 1), "nose"),
    ((-5, -4.5, -0.5), (1, 2, 2), "ear"),
    ((4, -4.5, -0.5), (1, 2, 2), "ear"),
])
bone("helmet", "head", (0, 0, 0), [
    ((-5.5, -6, -5), (11, 7, 10), "helmet"),
    ((-5, -8, -4.5), (10, 2, 9), "helmet_top"),
    ((-3.5, -9, -3), (7, 1, 6), "helmet_top"),
    ((-1, -7.5, -5.6), (2, 4, 1), "helmet_ridge"),
    ((-2.5, -2, -5.8), (5, 3, 1), "grille"),
])
for side, s in (("right", -1), ("left", 1)):
    x = -3 if s < 0 else -1
    bone(f"{side}_arm", None, (7 * s, 7.5, 0), [
        ((x, 0, -2), (4, 5, 4), "sleeve"),
        ((x - (1 if s < 0 else 0), -2, -3), (5, 4, 6), "pad"),
    ])
    bone(f"{side}_forearm", f"{side}_arm", (1 * s, 4.5, 0), [
        ((-2, 0, -2), (4, 4, 4), "sleeve"),
        ((-2.5, 2.5, -2.5), (5, 2, 5), "cuff"),
        # two broad fingers and a thumb
        ((-1.5, 4.5, -2.2), (3, 2, 2), "glove"),
        ((-1.5, 4.5, 0.2), (3, 2, 2), "glove"),
        ((-2 if s > 0 else 1, 4.3, -1), (1, 2, 2), "glove"),
    ])
    bone(f"{side}_leg", None, (3 * s, 16, 0), [
        ((-2.5, 0, -2.5), (5, 5, 5), "trouser"),
        ((-3, 4, -3.5), (6, 4, 7), "boot"),
        ((-2, 1, -3.2), (4, 3, 1), "knee"),
    ])


def suit(part, slot, boxes):
    bone(f"{part}_{slot}", part, (0, 0, 0), boxes, into=SUIT)


suit("head", "head", [
    ((-5, -8.5, -5), (10, 9, 10), "helmet"),
    ((-4.5, -10, -4.5), (9, 2, 9), "helmet_top"),
    ((-3, -11, -3), (6, 1, 6), "helmet_top"),
    ((-1, -10, -5.6), (2, 4, 1), "helmet_ridge"),
    ((-2.5, -2.5, -5.7), (5, 3, 1), "grille"),
])
suit("body", "chest", [
    ((-4.5, -0.3, -2.5), (9, 11, 5), "suit"),
    ((-4, 1.6, -3.4), (8, 5, 1), "chest"),
    ((-4, 2.6, 2.4), (8, 6, 1), "back"),
    ((-6, -1.6, -5.4), (12, 3, 2), "collar"),
    ((-6, -1.6, 3.4), (12, 3, 2), "collar"),
    ((-6, -1.6, -3.4), (2, 3, 7), "collar"),
    ((4, -1.6, -3.4), (2, 3, 7), "collar"),
    ((-2, -1.4, 5.2), (4, 4, 1), "vent_ring"),
    ((-1, -0.4, 5.7), (2, 2, 1), "vent"),
])
suit("body", "legs", [((-5, 10, -3), (10, 2, 6), "belt"), ((-1.5, 9.5, -3.9), (3, 3, 1), "buckle"),
                      ((2.5, 9.7, -3.8), (2, 3, 1), "pouch")])
for side, s in (("right", -1), ("left", 1)):
    lift = 0.02 * s                                                     # the legs overlap: no two faces in one plane
    suit(f"{side}_arm", "chest", [
        ((-3.5 if s < 0 else -1.5, -2.4, -2.5), (5, 9, 5), "sleeve"),
        ((-4.6 if s < 0 else -0.4, -3.4, -3), (5, 4, 6), "pad"),
        ((-3.7 if s < 0 else -1.3, 6.4, -2.6), (5, 3, 5), "cuff"),
    ])
    suit(f"{side}_leg", "legs", [((-2.5, -0.3 + lift, -2.5 + lift), (5, 8, 5), "trouser"),
                                 ((-2, 3, -3.2 + lift), (4, 3, 1), "knee")])
    suit(f"{side}_leg", "feet", [((-2.6, 7.4 + lift, -3.2 + lift), (5, 5, 6), "boot")])

FACES = ("top", "bottom", "west", "north", "east", "south")


def pack(bones):
    boxes = [b for bn in bones for b in bn["boxes"]]
    for b in boxes:
        w, h, d = b["size"]
        b["_wh"] = (2 * d + 2 * w, d + h)
    x = y = shelf = 0
    for b in sorted(boxes, key=lambda b: -b["_wh"][1]):
        bw, bh = b["_wh"]
        if x + bw > TEX_W:
            x, y, shelf = 0, y + shelf, 0
        if y + bh > TEX_H:
            raise SystemExit("texture too small for the boxes")
        b["uv"] = [x, y]
        x += bw
        shelf = max(shelf, bh)


def face_rects(b):
    """name -> (x, y, w, h) on the texture in model pixels. 'north' is the front."""
    w, h, d = b["size"]
    u, v = b["uv"]
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "west": (u, v + d, d, h),
            "north": (u + d, v + d, w, h), "east": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h)}


# ---------------------------------------------------------------- paint
LOOKS = {  # suit, plate, trim, skin, marks
    "trooper": {"suit": (40, 45, 56), "plate": (92, 98, 108), "trim": (120, 126, 134), "skin": (172, 128, 98)},
    "grenadier": {"suit": (46, 47, 44), "plate": (96, 94, 84), "trim": (142, 108, 62), "skin": (160, 116, 90)},
    "medic": {"suit": (44, 52, 58), "plate": (118, 124, 126), "trim": (176, 180, 178), "skin": (184, 142, 114)},
    "commander": {"suit": (32, 34, 46), "plate": (84, 88, 102), "trim": (178, 140, 66), "skin": (164, 116, 88)},
    "general": {"suit": (30, 28, 32), "plate": (70, 68, 76), "trim": (206, 164, 78), "skin": (150, 106, 84)},
}


def noise(rng, h, w, cell):
    """Smooth value noise, -1..1."""
    gh, gw = h // cell + 2, w // cell + 2
    g = rng.uniform(-1, 1, (gh, gw))
    y, x = np.arange(h) / cell, np.arange(w) / cell
    yi, xi = y.astype(int), x.astype(int)
    fy, fx = (y - yi)[:, None], (x - xi)[None, :]
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    a, b = g[yi][:, xi], g[yi][:, xi + 1]
    c, d = g[yi + 1][:, xi], g[yi + 1][:, xi + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


class Face:
    """One box face: colour (h, w, 3) with helpers that paint light, seams and wear on it."""

    def __init__(self, rng, h, w, base, name):
        self.rng, self.h, self.w, self.name = rng, h, w, name
        self.c = np.ones((h, w, 3)) * np.array(base, float)

    def mul(self, m):
        self.c *= m[..., None] if m.ndim == 2 else m

    def grain(self, amount, cell=1):
        self.mul(1 + amount * noise(self.rng, self.h, self.w, cell) if cell > 1
                 else 1 + amount * self.rng.uniform(-1, 1, (self.h, self.w)))

    def light(self, top=1.14, bottom=0.74):
        """Lit from above, dark where the box meets what is under it."""
        if self.name in ("top", "bottom"):
            self.c *= 1.12 if self.name == "top" else 0.6
        else:
            self.mul(np.repeat(np.linspace(top, bottom, self.h)[:, None], self.w, 1))

    def rim(self, hi=1.28, lo=0.62):
        """A worn bevel: light upper and left edges, dark lower and right."""
        if min(self.h, self.w) < 4:
            return
        self.c[-1] *= lo
        self.c[:, -1] *= (1 + lo) / 2
        self.c[0] *= hi
        self.c[:, 0] *= (1 + hi) / 2

    def seam(self, y=None, x=None, depth=0.5, lip=1.25):
        if y is not None and 0 <= y < self.h:
            self.c[y] *= depth
            if y + 1 < self.h:
                self.c[y + 1] *= lip
        if x is not None and 0 <= x < self.w:
            self.c[:, x] *= depth
            if x + 1 < self.w:
                self.c[:, x + 1] *= lip

    def dot(self, y, x, colour):
        if 0 <= y < self.h and 0 <= x < self.w:
            self.c[y, x] = colour

    def rivets(self, colour, inset=1):
        if self.h >= 6 and self.w >= 6:
            for y in (inset, self.h - 1 - inset):
                for x in (inset, self.w - 1 - inset):
                    self.dot(y, x, np.array(colour) * 1.3)
                    if y + 1 < self.h:
                        self.c[y + 1, x] *= 0.6

    def scratches(self, n):
        for _ in range(n):
            y, x = self.rng.integers(0, self.h), self.rng.integers(0, self.w)
            for k in range(self.rng.integers(2, 5)):
                yy, xx = y + k // 2, x + k
                if yy < self.h and xx < self.w:
                    self.c[yy, xx] = self.c[yy, xx] * 0.5 + 95


def skin(f, look):
    """Leathery, mottled, pitted hide. Folds are drawn by the parts that have them, not all over (planks)."""
    f.c[:] = look["skin"]
    f.grain(0.13, 6)
    f.grain(0.08, 3)
    f.grain(0.035)
    f.c[..., 0] *= 1 + 0.07 * noise(f.rng, f.h, f.w, 5)                   # blood under it
    f.c[..., 2] *= 1 + 0.07 * noise(f.rng, f.h, f.w, 4)
    for _ in range(f.h * f.w // 22):                                     # pits, each with a lit lower lip
        y, x = f.rng.integers(0, f.h), f.rng.integers(0, f.w)
        f.c[y, x] *= 0.8
        if y + 1 < f.h:
            f.c[y + 1, x] *= 1.08


def fold(f, y, x0, x1, bend=0):
    """A soft crease across a face, sagging by bend in the middle."""
    n = max(1, x1 - x0 - 1)
    for x in range(max(0, x0), min(f.w, x1)):
        yy = y + int(round(bend * 4 * (x - x0) / n * (1 - (x - x0) / n)))
        if 0 <= yy < f.h:
            f.c[yy, x] *= 0.76
            if yy + 1 < f.h:
                f.c[yy + 1, x] *= 1.1


def paint_face(role, f, look):
    suit, plate, trim = (np.array(look[k], float) for k in ("suit", "plate", "trim"))
    front, back = f.name == "north", f.name == "south"
    side = f.name not in ("top", "bottom")
    if role in ("suit", "sleeve", "trouser"):
        f.c[:] = suit
        f.grain(0.08, 4)
        f.grain(0.05)
        if side:                                                        # quilted rubber: ribs with a sheen
            for y in range(f.h):
                f.c[y] *= (1.22, 1.05, 0.9, 0.66)[y % 4]
            if role == "suit" and (front or back):
                f.seam(x=f.w // 2, depth=0.55)
        f.light(1.1, 0.78)
    elif role in ("chest", "back", "pad", "knee", "cuff"):
        f.c[:] = plate
        f.grain(0.07, 5)
        f.grain(0.04)
        f.light(1.18, 0.72)
        f.rim()
        if role == "chest" and front:
            f.seam(x=f.w // 2 - 1)
            for x in range(3, f.w - 3, 5):
                f.c[f.h - 4:f.h - 2, x:x + 3] = suit * 0.7
            f.c[2:4, 2:6] = (150, 52, 34)                               # power light bar
            f.c[2, 2:6] = (232, 110, 66)
        if role == "back" and back:
            f.seam(x=f.w // 2 - 1)
            for y in range(4, f.h - 2, 2):
                f.c[y, 4:f.w - 4] *= 0.6
        if role == "pad" and side:
            f.seam(y=f.h - 3)
        if role == "cuff" and side:
            f.c[1] = trim
        f.rivets(trim)
        f.scratches(1 + f.h * f.w // 90)
    elif role in ("collar", "helmet", "helmet_top", "helmet_ridge"):
        f.c[:] = plate * (1.12 if role == "collar" else 1.0)
        f.grain(0.06, 6)
        if side:                                                        # polished metal: a sheen band
            y = np.arange(f.h) / max(1, f.h - 1)
            f.mul(np.repeat((0.86 + 0.42 * np.exp(-((y - 0.28) / 0.16) ** 2) - 0.2 * y)[:, None], f.w, 1))
        else:
            f.light()
        f.grain(0.035)
        f.rim(1.2, 0.68)
        if role == "collar" and side:
            f.c[-2] = trim * 0.85
            f.rivets(trim)
        if role == "helmet" and front:
            for x0, x1 in ((3, 9), (f.w - 9, f.w - 3)):                 # the eye slots: deep, a dull glint inside
                f.c[4:9, x0:x1] = (12, 10, 12)
                f.c[3, x0:x1] *= 0.55
                f.c[9, x0:x1] *= 1.35
                f.c[6, x0 + 2:x1 - 2] = (92, 34, 22)
            f.seam(y=f.h - 3)
        if role == "helmet" and not front and side:
            f.seam(y=f.h - 3)
            f.seam(x=f.w // 2)
        if role != "helmet_ridge":
            f.scratches(1 + f.h * f.w // 120)
    elif role == "grille":
        f.c[:] = plate * 0.8
        if front:
            f.c[:, ::2] *= 0.35
        f.rim()
    elif role == "belt":
        f.c[:] = np.array((52, 46, 42))
        f.grain(0.08, 3)
        f.light(1.1, 0.8)
        if side:
            f.c[0] *= 1.35
            f.c[-1] *= 0.6
            f.c[1, ::6] = trim
    elif role in ("buckle", "gold"):
        f.c[:] = trim
        f.grain(0.06, 3)
        f.light(1.25, 0.7)
        f.rim(1.35, 0.55)
        if role == "buckle" and front:
            f.c[2:4, 2:4] = (236, 96, 48)
    elif role in ("pouch", "satchel"):
        base = (150, 152, 146) if role == "satchel" else (64, 56, 50)
        f.c[:] = base
        f.grain(0.1, 3)
        f.light(1.12, 0.72)
        f.rim(1.15, 0.6)
        if side and f.h >= 6:
            f.seam(y=f.h // 3, depth=0.55, lip=1.15)
        if role == "satchel" and side and f.w >= 8 and f.h >= 8:         # a triage mark: two bars and a ring
            m, n = f.h // 2 + 1, f.w // 2
            f.c[m - 1:m + 2, n - 2:n + 2] = (58, 120, 126)
            f.c[m, n - 1:n + 1] = (150, 214, 214)
    elif role == "grenade":
        f.c[:] = (74, 78, 66)
        f.grain(0.08, 2)
        f.light(1.2, 0.65)
        if side:
            f.c[f.h // 2] = (206, 84, 40)
    elif role == "glove":
        f.c[:] = suit * 0.72
        f.grain(0.08)
        f.light(1.2, 0.7)
    elif role == "boot":
        f.c[:] = suit * 0.8
        f.grain(0.07, 3)
        f.light(1.15, 0.75)
        if side:
            f.c[-2:] = (20, 19, 21)                                     # the sole
            f.c[-3] *= 1.5
            f.seam(y=2, depth=0.6)
        if front:
            f.c[1:3, 2:-2] = plate
    elif role == "vent_ring":
        f.c[:] = plate * 0.75
        f.light()
        f.rim(1.4, 0.5)
        f.rivets(trim, 0)
    elif role == "vent":
        f.c[:] = (18, 14, 14)
        if back:
            f.c[1:-1, 1:-1] = (255, 146, 64)
    else:                                                               # skin
        skin(f, look)
        f.light(1.1, 0.8)
        dark = np.array(look["skin"], float) * 0.36
        if role == "head" and f.name in ("west", "east"):
            fold(f, 3, 3, f.w - 3, 1)
        if role == "head" and back:
            for y in (3, 6):
                fold(f, y, 2, f.w - 2, 1)
        if role == "scalp" and front:
            fold(f, f.h - 2, 2, f.w - 2, -1)
        if role == "head" and front:
            fold(f, 7, 1, 7, 1)
            fold(f, 7, f.w - 7, f.w - 1, 1)
            for x0 in (3, f.w - 7):                                     # small, deep, close eyes
                f.c[3:6, x0 - 1:x0 + 5] *= 0.62
                f.c[4, x0:x0 + 4] = (206, 196, 170)
                f.c[4, x0 + 1:x0 + 3] = (52, 34, 20)
                f.dot(4, x0 + 1, (18, 12, 10))
                f.c[6, x0:x0 + 4] *= 1.12
        if role == "jowl" and front:                                    # a wide lipless mouth, turned down
            m = 2
            f.c[m, 4:f.w - 4] = dark
            for x in (3, f.w - 4):
                f.dot(m + 1, x, dark)
            f.c[m + 1, 5:f.w - 5] *= 1.15
            fold(f, m + 2, 7, f.w - 7, 1)
        if role == "nose":
            f.c *= 1.06
            if front:
                f.dot(f.h - 1, 0, dark)
                f.dot(f.h - 1, f.w - 1, dark)
        if role == "brow":
            f.c *= 1.05
            if front:
                f.c[-1] *= 0.6
        if role == "scalp" and f.name == "top":
            for _ in range(5):                                          # age spots
                y, x = f.rng.integers(1, f.h - 1), f.rng.integers(1, f.w - 1)
                f.c[y - 1:y + 1, x - 1:x + 1] *= 0.84


def paint_skin(look_name, bones=BONES):
    look = LOOKS[look_name]
    img = np.zeros((TEX_H * DETAIL, TEX_W * DETAIL, 4), np.uint8)
    rng = np.random.default_rng(sum(map(ord, look_name)) + 1973)
    for bn in bones:
        for b in bn["boxes"]:
            for name, (x, y, w, h) in face_rects(b).items():
                f = Face(rng, h * DETAIL, w * DETAIL, (0, 0, 0), name)
                paint_face(b["role"], f, look)
                x0, y0 = x * DETAIL, y * DETAIL
                img[y0:y0 + f.h, x0:x0 + f.w, :3] = np.clip(f.c, 0, 255).astype(np.uint8)
                img[y0:y0 + f.h, x0:x0 + f.w, 3] = 255
    return Image.fromarray(img)


def paint_glow():
    """Only what shines, on black: the vent, the chest's light bar."""
    img = np.zeros((TEX_H * DETAIL, TEX_W * DETAIL, 4), np.uint8)
    for bn in BONES:
        for b in bn["boxes"]:
            for name, (x, y, w, h) in face_rects(b).items():
                x0, y0 = x * DETAIL, y * DETAIL
                if b["role"] == "vent" and name == "south":
                    img[y0 + 1:y0 + h * DETAIL - 1, x0 + 1:x0 + w * DETAIL - 1] = (255, 150, 70, 255)
                if b["role"] == "chest" and name == "north":
                    img[y0 + 2, x0 + 2:x0 + 6] = (200, 90, 50, 255)
    return Image.fromarray(img)


# ---------------------------------------------------------------- gear: element models over a sheet of materials
MATERIALS = {  # name: base colour, painted as 8x8 tiles on a 32x32 sheet
    "steel": (112, 118, 128), "dark": (44, 46, 54), "grip": (58, 48, 42), "gold": (190, 148, 70),
    "glow": (255, 128, 56), "ribs": (72, 76, 86), "olive": (84, 88, 72), "black": (22, 22, 26),
}


def colonist_skin(look_name, seed):
    """A Sontaran on the player's body (Ring Realms draws colonists so): bare head, no neck to speak of, the suit."""
    look = LOOKS[look_name]
    suit, plate, trim = (np.array(look[k], float) for k in ("suit", "plate", "trim"))
    dark = np.array(look["skin"], float) * 0.36
    rng = np.random.default_rng(seed)
    img = np.zeros((128, 128, 4), np.uint8)
    parts = {"head": ((0, 0), (8, 8, 8)), "body": ((16, 16), (8, 12, 4)), "right_arm": ((40, 16), (4, 12, 4)),
             "left_arm": ((32, 48), (4, 12, 4)), "right_leg": ((0, 16), (4, 12, 4)), "left_leg": ((16, 48), (4, 12, 4))}
    for part, (uv, size) in parts.items():
        for name, (x, y, w, h) in face_rects({"uv": uv, "size": size}).items():
            f = Face(rng, h * 2, w * 2, (0, 0, 0), name)
            side = name not in ("top", "bottom")
            if part == "head":
                skin(f, look)
                f.light(1.12, 0.8)
                if name == "north":
                    fold(f, 3, 3, 13, -1)
                    f.c[5, 2:14] *= 0.74                                # the heavy brow
                    for x0 in (3, 9):                                   # small, deep, close eyes
                        f.c[6:9, x0 - 1:x0 + 5] *= 0.66
                        f.c[7, x0:x0 + 4] = (206, 196, 170)
                        f.c[7, x0 + 1:x0 + 3] = (40, 26, 16)
                    f.c[8:11, 7:9] *= 1.12
                    f.dot(11, 6, dark)
                    f.dot(11, 9, dark)
                    f.c[13, 3:13] = dark                                # the wide lipless mouth
                    f.dot(14, 2, dark)
                    f.dot(14, 13, dark)
                elif name in ("west", "east"):
                    fold(f, 9, 3, 13, 1)
                    f.c[6:10, 7:10] *= 0.8
                elif name == "south":
                    for k in (5, 9, 12):
                        fold(f, k, 2, 14, 1)
            else:
                paint_face({"body": "suit"}.get(part, "trouser" if "leg" in part else "sleeve"), f, look)
                if side:
                    if part == "body":
                        f.c[:4] = plate * np.linspace(1.35, 0.95, 4)[:, None, None]
                        f.c[4] *= 0.5
                        if name in ("north", "south"):
                            f.c[6:15, 2:14] = plate
                            f.c[6:15, 2:14] *= rng.uniform(0.93, 1.07, (9, 12, 1))
                            f.c[6, 2:14] *= 1.25
                            f.c[14, 2:14] *= 0.6
                            f.c[7:14, 7] *= 0.55
                        if name == "north":
                            f.c[8, 3:6] = (232, 110, 66)
                        if name == "south":
                            f.c[1:4, 7:9] = (255, 146, 64)              # the vent
                        f.c[19:22] = (52, 46, 42)
                        f.c[19, ::3] = trim
                    elif "arm" in part:
                        f.c[:6] = plate * np.linspace(1.3, 0.75, 6)[:, None, None]
                        f.c[16:20] = plate * np.linspace(1.15, 0.8, 4)[:, None, None]
                        f.c[17] = trim
                        f.c[20:] = suit * 0.72
                    else:
                        f.c[14:] = suit * 0.75
                        f.c[14] *= 1.6
                        f.c[-2:] = (20, 19, 21)
                        if name == "north":
                            f.c[5:9, 1:7] = plate
                            f.c[8, 1:7] *= 0.65
            x0, y0 = x * 2, y * 2
            img[y0:y0 + f.h, x0:x0 + f.w, :3] = np.clip(f.c, 0, 255).astype(np.uint8)
            img[y0:y0 + f.h, x0:x0 + f.w, 3] = 255
    return Image.fromarray(img)


def suit_items():
    """The four pieces as items: the worn boxes themselves, stood upright, on the worn texture."""
    names = {"head": "helmet", "chest": "cuirass", "legs": "greaves", "feet": "boots"}
    at = {"right_arm": (-5, 2, 0), "left_arm": (5, 2, 0), "right_leg": (-1.9, 12, 0), "left_leg": (1.9, 12, 0)}
    out = {}
    for slot, name in names.items():
        boxes = []
        for bn in SUIT:
            if bn["name"].endswith("_" + slot):
                p = at.get(bn["parent"], (0, 0, 0))
                boxes += [([o + q for o, q in zip(b["origin"], p)], b) for b in bn["boxes"]]
        lo, hi = (f(o[1] + (b["size"][1] if f is max else 0) for o, b in boxes) for f in (min, max))
        elements = []
        for o, b in boxes:                                              # entity x and y point the other way
            a = [8 - o[0] - b["size"][0], 8 + (lo + hi) / 2 - o[1] - b["size"][1], 8 + o[2]]
            uv = {k: [x / TEX_W * 16, y / TEX_H * 16, (x + w) / TEX_W * 16, (y + h) / TEX_H * 16]
                  for k, (x, y, w, h) in face_rects(b).items()}
            faces = {"north": uv["north"], "south": uv["south"], "east": uv["west"], "west": uv["east"],
                     "up": uv["top"][2:] + uv["top"][:2], "down": uv["bottom"][2:] + uv["bottom"][:2]}
            elements.append({"from": [round(v, 3) for v in a],
                             "to": [round(v + n, 3) for v, n in zip(a, b["size"])],
                             "faces": {k: {"uv": [round(v, 4) for v in t], "texture": "#0"} for k, t in faces.items()}})
        size = {"head": 0.95, "chest": 0.78, "legs": 0.95, "feet": 1.15}[slot]
        out[name] = {"textures": {"0": NS + ":item/sontaran_suit", "particle": NS + ":item/sontaran_suit"},
                     "elements": elements, "display": display(
                         {"translation": [0, 2.5, 1], "scale": [0.5, 0.5, 0.5]},
                         {"rotation": [20, 205, 0], "scale": [size, size, size]})}
    return out


def gear_sheet():
    rng = np.random.default_rng(42)
    img = np.zeros((32, 32, 4), np.uint8)
    img[..., 3] = 255
    for i, (name, base) in enumerate(MATERIALS.items()):
        f = Face(rng, 8, 8, base, "north")
        if name != "glow":
            f.grain(0.1, 3)
            f.grain(0.06)
            f.rim(1.3, 0.6)
        else:
            f.c[2:6, 2:6] = (255, 214, 150)
        if name in ("ribs", "grip"):
            f.c[::2] *= 0.6
        if name == "steel":
            f.scratches(2)
        y, x = i // 4 * 8, i % 4 * 8
        img[y:y + 8, x:x + 8, :3] = np.clip(f.c, 0, 255)
    return Image.fromarray(img)


def sphere_sheet():
    """The scout sphere's plates, 32 pixels each: plate, worn plate, hatch, cabin (SphereRenderer.Tile)."""
    img = np.zeros((64, 64, 4), np.uint8)
    img[..., 3] = 255
    rng = np.random.default_rng(1974)
    for i, base in enumerate(((128, 134, 142), (108, 108, 110), (92, 98, 110), (54, 44, 44))):
        f = Face(rng, 32, 32, base, "north")
        f.grain(0.07, 8)
        f.grain(0.04, 3)
        f.grain(0.03)
        if i < 3:
            d = np.minimum.reduce([np.arange(32)[:, None] + np.zeros((1, 32)), 31 - np.arange(32)[:, None] + np.zeros((1, 32)),
                                   np.arange(32)[None, :] + np.zeros((32, 1)), 31 - np.arange(32)[None, :] + np.zeros((32, 1))])
            f.mul(np.where(d < 1, 0.45, np.where(d < 5, 1.12, 0.84 + 0.02 * np.minimum(d, 14))))
            f.mul(np.repeat(np.linspace(1.12, 0.86, 32)[:, None], 32, 1))
            for y, x in ((3, 3), (3, 28), (28, 3), (28, 28)):
                f.dot(y, x, np.array(base) * 1.5)
                f.dot(y + 1, x, np.array(base) * 0.4)
            for x in range(6, 26):                                      # soot run down from the lower lip
                if rng.random() < 0.35:
                    n = rng.integers(2, 9)
                    f.c[26 - n:26, x] *= np.linspace(1, 0.72, n)[:, None]
            f.scratches(5 if i else 3)
        if i == 1:                                                      # re-entry scorch
            f.mul(1 - 0.45 * np.clip(noise(rng, 32, 32, 9) + 0.25, 0, 1))
        if i == 2:
            for y in range(10, 23, 3):                                  # treads: the hatch is the ramp
                f.seam(y=y, depth=0.55, lip=1.3)
        if i == 3:
            f.seam(x=15)
            for y in range(4, 30, 5):
                f.c[y, 3:29] *= 0.6
            for y in range(6, 28, 5):
                for x in range(5, 28, 4):
                    f.c[y:y + 2, x:x + 2] = ((236, 96, 44), (240, 170, 70), (90, 60, 56), (170, 54, 34))[rng.integers(0, 4)]
        y, x = i // 2 * 32, i % 2 * 32
        img[y:y + 32, x:x + 32, :3] = np.clip(f.c, 0, 255)
    return Image.fromarray(img)


def emitter_model(on):
    """The cordolaine emitter: three feet, a drum of coils, a fork with the crystal between its tines."""
    glow = "glow" if on else "black"
    e = element
    return [
        e((5, 1, 5), (11, 3, 11), "dark"), e((3, 0, 3), (6, 2, 6), "steel"), e((10, 0, 3), (13, 2, 6), "steel"),
        e((6.5, 0, 10), (9.5, 2, 13), "steel"), e((5.5, 3, 5.5), (10.5, 8, 10.5), "ribs"),
        e((5, 4, 5), (11, 4.75, 11), "gold"), e((5, 6.25, 5), (11, 7, 11), "gold"),
        e((5, 8, 5), (11, 9, 11), "steel"), e((5, 9, 7), (6.25, 15, 9), "steel"), e((9.75, 9, 7), (11, 15, 9), "steel"),
        e((7, 9.5, 7), (9, 13.5, 9), glow), e((7.4, 13.5, 7.4), (8.6, 14.5, 8.6), "gold"),
        e((6.25, 10.5, 7.6), (7, 11.25, 8.4), "gold"), e((9, 10.5, 7.6), (9.75, 11.25, 8.4), "gold"),
        e((6.5, 3.5, 5.2), (9.5, 7.5, 5.5), glow if on else "dark"),
    ]


def vat_models():
    """Lower and upper half: a coiled base, four posts round the glass, a cap with feed pipes and a gauge."""
    e = element
    posts = lambda y0, y1: [e((x, y0, z), (x + 1.5, y1, z + 1.5), "steel") for x in (1.25, 13.25) for z in (1.25, 13.25)]
    glass = lambda y0, y1: [{"from": list(a), "to": list(b), "faces": {f: {"uv": [0, 0, 11, y1 - y0], "texture": "#glass"}}}
                            for a, b, f in (((2.5, y0, 2.25), (13.5, y1, 2.25), "north"), ((2.5, y0, 13.75), (13.5, y1, 13.75), "south"),
                                            ((2.25, y0, 2.5), (2.25, y1, 13.5), "west"), ((13.75, y0, 2.5), (13.75, y1, 13.5), "east"))]
    lower = [e((1, 0, 1), (15, 2, 15), "dark"), e((1.75, 2, 1.75), (14.25, 4, 14.25), "ribs"), e((1, 4, 1), (15, 5, 15), "steel"),
             e((5, 1, 14.5), (11, 4.5, 15.5), "steel"), e((6, 2, 15.5), (7, 3.5, 15.75), "glow"),
             e((7.5, 2, 15.5), (8.5, 3.5, 15.75), "gold"), e((9, 2, 15.5), (10, 3.5, 15.75), "glow"),
             e((0.25, 0, 6), (1.75, 16, 8), "ribs"), e((14.25, 0, 6), (15.75, 16, 8), "ribs"),
             *posts(5, 16), *glass(5, 16)]
    upper = [e((1, 11, 1), (15, 12.5, 15), "steel"), e((1.75, 12.5, 1.75), (14.25, 14, 14.25), "ribs"),
             e((3, 14, 3), (13, 15.5, 13), "dark"), e((5.5, 15.5, 5.5), (10.5, 16, 10.5), "gold"),
             e((0.25, 0, 6), (1.75, 13.5, 8), "ribs"), e((14.25, 0, 6), (15.75, 13.5, 8), "ribs"),
             e((6, 11.25, 14.75), (10, 13.5, 15.5), "dark"), e((6.5, 11.75, 15.5), (9.5, 13, 15.6), "glow"),
             *posts(0, 11), *glass(0, 11)]
    return {"lower": lower, "upper": upper}


def vat_glass():
    img = np.zeros((16, 16, 4), np.uint8)
    img[:] = (196, 226, 214, 26)
    for k in range(16):
        for d, a in ((0, 90), (1, 60), (5, 34)):                        # two glints across the pane
            if 0 <= k - d + 3 < 11:
                img[15 - k, k - d + 3] = (236, 250, 244, a)
    img[:, 0] = img[:, 10] = (150, 190, 176, 80)
    return Image.fromarray(img)


def vat_fluid():
    """Four 32x128 strips side by side, tiling up and down: murky green with strings of bubbles."""
    rng = np.random.default_rng(7)
    img = np.zeros((128, 128, 4), np.uint8)
    y = np.arange(128)[:, None] / 128 * 2 * np.pi
    x = np.arange(128)[None, :] / 128 * 2 * np.pi
    swirl = np.sin(y + 2 * np.sin(x * 2)) + np.sin(2 * y - x * 3 + 1) * 0.6 + np.sin(3 * y + x * 5) * 0.35
    img[..., 0], img[..., 1], img[..., 2] = 52 + 14 * swirl, 150 + 26 * swirl, 78 + 14 * swirl
    img[..., 3] = 92 + 16 * swirl
    for _ in range(46):
        cy, cx, r = rng.integers(0, 128), rng.integers(2, 126), rng.integers(1, 3)
        for dy in range(-r, r + 1):
            for dx in range(-r, r + 1):
                d = math.hypot(dy, dx)
                if r - 0.8 <= d <= r + 0.4:
                    img[(cy + dy) % 128, (cx + dx) % 128] = (178, 240, 186, 170)
        img[(cy - r // 2) % 128, cx - r // 2] = (240, 255, 240, 230)
    return Image.fromarray(img)


def rutan_jelly():
    """The Rutan's skin, 64x64 and tiling: pale green jelly, brighter in a net of veins (RutanRenderer tints it)."""
    rng = np.random.default_rng(11)
    yy, xx = np.mgrid[0:64, 0:64]
    seeds = rng.uniform(0, 64, (26, 2))
    d = np.stack([np.hypot((yy - a + 32) % 64 - 32, (xx - b + 32) % 64 - 32) for a, b in seeds])
    d.sort(axis=0)
    vein = np.clip(1 - (d[1] - d[0]) / 2.6, 0, 1)                       # where two cells meet
    body = 0.5 + 0.22 * np.cos(d[0] / 5) + rng.uniform(-0.04, 0.04, (64, 64))
    v = np.clip(body + 0.6 * vein, 0, 1)
    img = np.zeros((64, 64, 4), np.uint8)
    img[..., 0], img[..., 1], img[..., 2] = 40 + 190 * v ** 2, 95 + 160 * v, 40 + 130 * v ** 2
    img[..., 3] = 150 + 105 * vein
    return Image.fromarray(img)


def paste_icon():
    """A squat jar of green paste, 16x16."""
    rng = np.random.default_rng(3)
    img = np.zeros((16, 16, 4), np.uint8)
    for y in range(5, 15):
        for x in range(3, 13):
            if (y in (14,) and x in (3, 12)):
                continue
            edge = x in (3, 12) or y == 14
            shade = 1.15 - 0.05 * (x - 3) + rng.uniform(-0.09, 0.09)
            c = np.array((66, 74, 74) if edge else (96, 170, 88)) * shade
            img[y, x] = (*np.clip(c, 0, 255), 255)
    img[6:9, 5] = (206, 240, 196, 255)
    for y, x0, x1, c in ((2, 5, 11, (150, 156, 164)), (3, 4, 12, (120, 126, 136)), (4, 4, 12, (74, 78, 88))):
        img[y, x0:x1] = (*c, 255)
    for y, x in ((9, 8), (11, 10), (12, 6), (10, 7)):
        img[y, x] = (62, 122, 64, 255)
    img[10:12, 8:12] = (206, 180, 130, 255)
    img[10, 9:11] = (190, 84, 44, 255)
    return Image.fromarray(img)


def element(a, b, material, rot=None):
    i = list(MATERIALS).index(material)
    u, v = i % 4 * 4, i // 4 * 4                                        # model UVs run 0..16 over the sheet
    size = [b[k] - a[k] for k in range(3)]
    out = {"from": list(a), "to": list(b), "faces": {}}
    for face, (p, q) in {"north": (0, 1), "south": (0, 1), "east": (2, 1), "west": (2, 1), "up": (0, 2),
                         "down": (0, 2)}.items():
        w, h = min(4, max(1, size[p])), min(4, max(1, size[q]))
        out["faces"][face] = {"uv": [u, v, u + w, v + h], "texture": "#0"}
    if rot:
        out["rotation"] = rot
    return out


def display(hand, gui, first=None):
    first = first or hand
    return {"thirdperson_righthand": hand, "thirdperson_lefthand": hand, "firstperson_righthand": first,
            "firstperson_lefthand": first, "gui": gui,
            "ground": {"translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
            "fixed": {"rotation": [0, 90, 0], "scale": [0.9, 0.9, 0.9]}}


def gear_models():
    e = element
    blaster = [  # points north (-z), stubby: a fat body, a finned barrel, a forked muzzle
        e((6.5, 6, 2), (9.5, 9.5, 12), "steel"), e((7, 9.5, 4), (9, 10.5, 11), "dark"),
        e((7.25, 6.75, -4), (8.75, 8.25, 2), "ribs"), e((6.75, 6.25, -1.5), (9.25, 8.75, -0.5), "dark"),
        e((6.75, 6.25, -3.5), (9.25, 8.75, -2.5), "dark"), e((6.5, 6.75, -6), (7.25, 8.25, -4), "gold"),
        e((8.75, 6.75, -6), (9.5, 8.25, -4), "gold"), e((7.4, 7, -4.8), (8.6, 8, -4), "glow"),
        e((7, 1.5, 8), (9, 6, 10.5), "grip"), e((7.25, 3.5, 3), (8.75, 6, 5), "grip"),
        e((6.2, 7, 5), (6.5, 8.5, 9), "glow"), e((9.5, 7, 5), (9.8, 8.5, 9), "glow"),
        e((6.75, 6.5, 12), (9.25, 9, 13.5), "dark"),
    ]
    baton = [
        e((7.25, 0, 7.25), (8.75, 6, 8.75), "grip"), e((7, 6, 7), (9, 7, 9), "gold"),
        e((7.5, 7, 7.5), (8.5, 17, 8.5), "dark"), e((7.25, 10, 7.25), (8.75, 10.75, 8.75), "gold"),
        e((7, 17, 7), (9, 19.5, 9), "steel"), e((7.4, 19.5, 7.4), (8.6, 20.5, 8.6), "glow"),
        e((7, -1, 7), (9, 0, 9), "gold"),
    ]
    grenade = [
        e((5.5, 4, 5.5), (10.5, 11, 10.5), "olive"), e((6, 11, 6), (10, 12, 10), "dark"),
        e((7, 12, 7), (9, 13.5, 9), "steel"), e((5.3, 7, 5.3), (10.7, 8, 10.7), "glow"),
        e((6, 3, 6), (10, 4, 10), "dark"), e((9, 12.5, 7.5), (11, 13, 8.5), "gold"),
    ]
    cell = [
        e((6, 3, 6), (10, 13, 10), "black"), e((6.4, 4.5, 5.8), (9.6, 11.5, 10.2), "glow"),
        e((5.8, 4.5, 6.4), (10.2, 11.5, 9.6), "glow"), e((5.6, 2, 5.6), (10.4, 4, 10.4), "steel"),
        e((5.6, 12, 5.6), (10.4, 14, 10.4), "steel"), e((7, 14, 7), (9, 15, 9), "gold"),
    ]
    small = {"rotation": [30, 225, 0], "scale": [0.95, 0.95, 0.95]}
    held = {"translation": [0, 2.5, 1], "scale": [0.55, 0.55, 0.55]}
    return {
        "sontaran_blaster": (blaster, display(
            {"rotation": [0, 0, 0], "translation": [0, 3.2, 0.5], "scale": [0.8, 0.8, 0.8]},
            {"rotation": [25, 235, 0], "translation": [-1, 1, 0], "scale": [0.85, 0.85, 0.85]},
            {"rotation": [0, 0, 0], "translation": [1, 3, 1], "scale": [0.75, 0.75, 0.75]})),
        "sontaran_baton": (baton, display(
            {"rotation": [0, 0, 0], "translation": [0, 5, 1], "scale": [0.85, 0.85, 0.85]},
            {"rotation": [30, 225, 45], "translation": [2, -1.5, 0], "scale": [0.72, 0.72, 0.72]},
            {"rotation": [0, 0, 0], "translation": [1, 3.5, 0], "scale": [0.7, 0.7, 0.7]})),
        "sontaran_grenade": (grenade, display(held, small)),
        "sontaran_cell": (cell, display(held, small)),
    }


# ---------------------------------------------------------------- sounds
RATE = 32000


def t_of(dur):
    return np.arange(int(dur * RATE)) / RATE


def smooth(x, n):
    return np.convolve(x, np.ones(n) / n, "same")


def band(sig, f0, width):
    """A resonance at f0 (Hz)."""
    spec = np.fft.rfft(sig)
    f = np.fft.rfftfreq(sig.size, 1 / RATE)
    return np.fft.irfft(spec * np.exp(-((f - f0) / width) ** 2), sig.size)


def voice(rng, pitch, vowels, dur, rough=0.35):
    """A gruff voice: a buzzing throat through moving formants. vowels: [(share, (F1, F2, F3))...]"""
    t = t_of(dur)
    f = pitch * (1 + 0.05 * smooth(rng.normal(0, 1, t.size), 900) * 20) * np.linspace(1.08, 0.82, t.size)
    ph = np.cumsum(f) / RATE
    saw = 2 * (ph % 1) - 1
    buzz = saw * (1 + rough * np.sign(np.sin(2 * np.pi * ph / 2))) + rng.normal(0, 0.25, t.size)
    out = np.zeros(t.size)
    at = 0
    for share, formants in vowels:
        n = int(share * t.size)
        win = np.zeros(t.size)
        a, b = max(0, at - 700), min(t.size, at + n + 700)
        win[a:b] = np.hanning(b - a) ** 0.35
        for k, form in enumerate(formants):
            out += band(buzz, form, 90 + 60 * k) * win * (1, 0.75, 0.4)[k]
        at += n
    env = np.minimum(1, t / 0.02) * np.minimum(1, (dur - t) / 0.08)
    return np.tanh(out / (np.abs(out).max() + 1e-9) * 2.4) * env


AH, OH, UH, EH = (740, 1150, 2500), (480, 860, 2400), (560, 1080, 2350), (560, 1750, 2500)


def at(sig, start, total):
    out = np.zeros(int(total * RATE))
    a = int(start * RATE)
    n = min(sig.size, out.size - a)
    out[a:a + n] = sig[:n]
    return out


def consonant(rng, dur, f0, width):
    t = t_of(dur)
    return band(rng.normal(0, 1, t.size), f0, width) * np.sin(np.pi * t / dur)


def war_cry(rng):
    """Son-tar-HA, several throats a little apart."""
    total = 1.55
    out = np.zeros(int(total * RATE))
    for k in range(5):
        p, d = rng.uniform(82, 118), rng.uniform(0, 0.05)
        for start, dur, vowel, vol in ((0.08, 0.2, OH, 0.7), (0.33, 0.22, AH, 0.75), (0.66, 0.62, AH, 1.15)):
            out += at(voice(rng, p * (1.18 if start > 0.6 else 1), [(1, vowel)], dur), start + d, total) * vol
        for start, dur, f0, w, vol in ((0.0, 0.1, 5500, 1500, 5), (0.29, 0.05, 3500, 1800, 5), (0.58, 0.1, 1500, 900, 3)):
            out += at(consonant(rng, dur, f0, w), start + d, total) * vol
    stamp = np.exp(-t_of(0.3) * 16) * np.sin(2 * np.pi * np.cumsum(95 - 160 * t_of(0.3)) / RATE)
    return out + at(stamp, 0.66, total) * 5


def zap(rng, dur=0.32):
    t = t_of(dur)
    f = 240 + 2100 * np.exp(-t * 22)
    body = np.sign(np.sin(2 * np.pi * np.cumsum(f) / RATE)) * 0.5 + np.sin(2 * np.pi * np.cumsum(f * 0.5) / RATE)
    crack = rng.normal(0, 1, t.size) * np.exp(-t * 60)
    return (smooth(body, 3) * np.exp(-t * 11) + crack * 0.9) * np.minimum(1, (dur - t) / 0.03)


def vent_hit(rng):
    t = t_of(0.9)
    hiss = band(rng.normal(0, 1, t.size), 4200, 2200) * np.exp(-t * 4) * 6
    arcs = rng.normal(0, 1, t.size) * (smooth((rng.random(t.size) > 0.9985).astype(float), 220) > 0) * np.exp(-t * 3)
    clang = sum(np.sin(2 * np.pi * f * t) * np.exp(-t * d) for f, d in ((523, 12), (1307, 18), (2210, 26)))
    return hiss + arcs * 0.8 + clang


def beam(rng):
    t = t_of(1.4)
    shimmer = sum(np.sin(2 * np.pi * np.cumsum(f * (1 + 0.5 * t)) / RATE + rng.uniform(0, 6))
                  * (0.6 + 0.4 * np.sin(2 * np.pi * r * t)) for f, r in ((330, 9), (497, 13), (660, 7), (1320, 17)))
    return shimmer * np.sin(np.pi * t / 1.4) ** 0.7


def crackle(rng):
    t = t_of(0.4)
    hum = np.sign(np.sin(2 * np.pi * 110 * t)) * 0.5
    arcs = rng.normal(0, 1, t.size) * (smooth((rng.random(t.size) > 0.996).astype(float), 90) > 0)
    return (hum + arcs) * np.exp(-t * 7)


def reload(rng):
    t = t_of(0.55)
    click = lambda: rng.normal(0, 1, int(0.02 * RATE)) * np.exp(-np.arange(int(0.02 * RATE)) / 90)
    whine = np.sin(2 * np.pi * np.cumsum(300 + 1500 * t) / RATE) * np.minimum(1, t / 0.3) * np.minimum(1, (0.55 - t) / 0.1)
    return at(click(), 0, 0.55) + at(click() * 1.2, 0.14, 0.55) + whine * 0.35


def sounds(rng):
    v = lambda p, vs, d, r=0.35: voice(rng, p, vs, d, r)
    return {
        "blaster": ([zap(rng) for _ in range(2)], "Blaster fires"),
        "reload": ([reload(rng)], "Blaster charges"),
        "vent": ([vent_hit(rng)], "Probic vent sparks"),
        "war_cry": ([war_cry(rng) for _ in range(2)], "Sontaran war cry"),
        "grunt": ([v(92, [(0.5, UH), (0.5, OH)], 0.35), v(84, [(1, UH)], 0.28), v(98, [(0.4, OH), (0.6, UH)], 0.45)],
                  "Sontaran grunts"),
        "hurt": ([v(118, [(1, AH)], 0.26, 0.6), v(108, [(0.6, EH), (0.4, UH)], 0.3, 0.6)], "Sontaran hurts"),
        "death": ([v(112, [(0.5, AH), (0.5, UH)], 1.0, 0.7) * np.linspace(1, 0.25, int(1.0 * RATE))],
                  "Sontaran falls"),
        "baton": ([crackle(rng)], "Swagger stick discharges"),
        "beam": ([beam(rng)], "Teleport hums"),
        "sphere_fall": ([sphere_fall(rng)], "Something falls"),
        "sphere_land": ([sphere_land(rng)], "Sphere lands"),
        "signal": ([signal(rng)], "Sphere signals"),
    }


def sphere_fall(rng):
    t = t_of(1.0)
    roar = band(rng.normal(0, 1, t.size), 260, 220) * 7 + band(rng.normal(0, 1, t.size), 1400, 500) * 2
    return (roar + np.sin(2 * np.pi * np.cumsum(900 - 380 * t) / RATE) * 0.6) * np.minimum(1, t / 0.1) * np.minimum(
        1, (1 - t) / 0.15)


def sphere_land(rng):
    t = t_of(1.6)
    boom = np.sin(2 * np.pi * np.cumsum(28 + 90 * np.exp(-t * 9)) / RATE) * np.exp(-t * 3.2) * 2
    dirt = band(rng.normal(0, 1, t.size), 500, 600) * np.exp(-t * 6) * 6
    ring = sum(np.sin(2 * np.pi * f * t) * np.exp(-t * d) for f, d in ((173, 3), (281, 4), (467, 6))) * 0.35
    return np.tanh(boom + dirt + ring)


def signal(rng):
    t = t_of(1.1)
    gate = (np.floor(t * 14) % 3 != 2) * np.minimum(1, (1.1 - t) / 0.2)
    return np.sin(2 * np.pi * np.where(np.floor(t * 7) % 2 == 0, 740, 988) * t) * smooth(gate, 200) * np.exp(-t * 1.5)


def write_ogg(sig, path):
    sig = sig / max(np.abs(sig).max(), 1e-6) * 0.85
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav = tmp.name
    with wave.open(wav, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes((sig * 32767).astype(np.int16).tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-map_metadata", "-1", "-c:a", "libvorbis",
                    "-q:a", "4", path], check=True)
    os.unlink(wav)


def save_json(obj, *path):
    p = os.path.join(RES, *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w") as f:
        json.dump(obj, f, indent=1)
        f.write("\n")


def save_png(img, *path):
    p = os.path.join(RES, *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def main():
    for file, bones in (("model", BONES), ("suit", SUIT)):
        pack(bones)
        save_json({"_comment": "Written by tardis/tools/sontaran.py. Model pixels, y down, -z forward.",
                   "texture": [TEX_W, TEX_H],
                   "bones": [{**{k: b[k] for k in ("name", "parent", "pivot", "rotation")},
                              "boxes": [{k: x[k] for k in ("origin", "size", "uv")} for x in b["boxes"]]}
                             for b in bones]}, NS, "sontaran", file + ".json")
    save_png(paint_skin("trooper", SUIT), NS, "textures", "item", "sontaran_suit.png")
    for name, model in suit_items().items():
        save_json(model, NS, "models", "item", f"sontaran_{name}.json")
    for look in LOOKS:
        save_png(paint_skin(look), NS, "textures", "entity", "sontaran", look + ".png")
    for name, look, seed in (("trooper", "trooper", 5), ("medic", "medic", 6), ("engineer", "grenadier", 7)):
        save_png(colonist_skin(look, seed), NS, "textures", "entity", "sontaran", "colonist", name + ".png")
    save_png(paint_glow(), NS, "textures", "entity", "sontaran", "glow.png")
    save_png(gear_sheet(), NS, "textures", "item", "sontaran_gear.png")
    for name, (elements, disp) in gear_models().items():
        save_json({"textures": {"0": NS + ":item/sontaran_gear", "particle": NS + ":item/sontaran_gear"},
                   "elements": elements, "display": disp}, NS, "models", "item", name + ".json")
    save_png(sphere_sheet(), NS, "textures", "entity", "sontaran", "sphere.png")
    for name, on in (("cordolaine_emitter", True), ("cordolaine_emitter_off", False)):
        save_json({"parent": "minecraft:block/block", "textures": {"0": NS + ":item/sontaran_gear",
                   "particle": NS + ":item/sontaran_gear"}, "elements": emitter_model(on)}, NS, "models", "block",
                  name + ".json")
    vat_tex = {"0": NS + ":item/sontaran_gear", "glass": NS + ":block/sontaran_vat_glass",
               "particle": NS + ":item/sontaran_gear"}
    halves = vat_models()
    for half, elements in halves.items():
        save_json({"parent": "minecraft:block/block", "render_type": "minecraft:translucent", "textures": vat_tex,
                   "elements": elements}, NS, "models", "block", f"sontaran_clone_vat_{half}.json")
    raised = [{**el, "from": [el["from"][0], el["from"][1] + 16, el["from"][2]],
               "to": [el["to"][0], el["to"][1] + 16, el["to"][2]]} for el in halves["upper"]]
    save_json({"parent": "minecraft:block/block", "render_type": "minecraft:translucent", "textures": vat_tex,
               "elements": halves["lower"] + raised,
               "display": {"gui": {"rotation": [25, 45, 0], "translation": [0, -3.2, 0], "scale": [0.42, 0.42, 0.42]}}},
              NS, "models", "item", "sontaran_clone_vat.json")
    save_png(vat_glass(), NS, "textures", "block", "sontaran_vat_glass.png")
    save_png(vat_fluid(), NS, "textures", "entity", "sontaran", "vat_fluid.png")
    save_png(rutan_jelly(), NS, "textures", "entity", "rutan", "jelly.png")
    save_png(paste_icon(), NS, "textures", "item", "sontaran_clone_paste.png")
    save_json({"parent": "minecraft:item/generated", "textures": {"layer0": NS + ":item/sontaran_clone_paste"}},
              NS, "models", "item", "sontaran_clone_paste.json")
    save_json({"parent": NS + ":block/cordolaine_emitter"}, NS, "models", "item", "cordolaine_emitter.json")
    save_json({"parent": "minecraft:item/template_spawn_egg"}, NS, "models", "item", "sontaran_spawn_egg.json")
    if "--no-sounds" in sys.argv:
        return
    entries, rng = {}, np.random.default_rng(1973)
    os.makedirs(os.path.join(RES, SOUND_NS, "sounds"), exist_ok=True)
    for kind, (sigs, subtitle) in sounds(rng).items():
        names = []
        for i, sig in enumerate(sigs):
            write_ogg(sig, os.path.join(RES, SOUND_NS, "sounds", f"{kind}{i + 1}.ogg"))
            names.append(f"{SOUND_NS}:{kind}{i + 1}")
        entries[kind] = {"subtitle": f"subtitles.{SOUND_NS}.{kind}", "sounds": names}
    save_json(entries, SOUND_NS, "sounds.json")


if __name__ == "__main__":
    main()
