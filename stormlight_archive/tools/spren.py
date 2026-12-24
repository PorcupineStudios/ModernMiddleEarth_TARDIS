"""The intelligent spren: rigs and skins of their Shadesmar bodies, the tiles their Roshar forms are drawn with, and
their data (docs/plans/roshar-spren.md says what is canon and what is our guess).

Writes, under the mod's generated resources:
- assets/stormlight_archive/models/entity/spren/<rig>.json: rigs read by client/JsonEntityModel, all about 32 pixels tall
- assets/stormlight_archive/textures/entity/spren/*.png: skins (<rig>.png, <rig>_dead.png for a deadeye, <rig>_glow.png
  where cracks shine) and tiles (stars, fog, sheen, light, white)
- data/stormlight_archive/rig/cultivationspren.json: its form in Roshar, a plant that walks on its roots (api/docs/rigs.md)
- data/stormlight_archive/creature/spren.json (sizes and attributes, read at startup), spren/<kind>.json and
  spren/common.json (behaviour, reloadable), the entity tags, spawn egg models and the words

Everything is drawn here, nothing is copied. Run by export_mod_data.py; or alone, which also adds the words to the lang
file and the spawns to Shadesmar's biomes: python3 spren.py <generated resources folder>.
"""
import json
import math
import os
import sys
import zlib

import numpy as np
from PIL import Image

import fauna  # the big creatures' rig writer: the cultivationspren's Roshar form walks on one

NS = "stormlight_archive"

# ---------------------------------------------------------------- painting
# A paint is a function (face, w, h, rng) -> h x w x 4 array of 0-255. Faces: top, bottom, north (front), south, west, east.


def rgba(col, a=255):
    return np.array([*col, a], float)


def base(col, noise=0.10, shade=0.22, a=255):
    """A flat colour, mottled and darker toward the ground."""
    def paint(face, w, h, rng):
        out = np.tile(rgba(col, a), (h, w, 1))
        k = 1 + noise * (rng.random((h, w)) * 2 - 1)
        if face not in ("top", "bottom"):
            k = k * np.linspace(1 + shade / 2, 1 - shade / 2, h)[:, None]
        elif face == "bottom":
            k = k * 0.7
        out[..., :3] *= k[..., None]
        return out
    return paint


def over(paint, *details):
    """Details drawn over a paint: functions (array, face, w, h, rng) that change the array."""
    def out(face, w, h, rng):
        a = paint(face, w, h, rng)
        for d in details:
            d(a, face, w, h, rng)
        return a
    return out


def on(faces, rows, cols, col, mix=1.0):
    """Paints a block of pixels (slices; negative counts from the end) on some faces."""
    def d(a, face, w, h, rng):
        if face in faces:
            part = a[rows, cols]
            part[..., :3] = part[..., :3] * (1 - mix) + np.array(col, float) * mix
            part[..., 3] = 255
    return d


SIDES = ("north", "south", "west", "east")
S = slice


def folds(strength=0.18, every=3):
    """Cloth hanging in folds: darker columns."""
    def d(a, face, w, h, rng):
        if face in SIDES:
            for i in range(0, w, every):
                a[:, (i + (0 if face in ("north", "south") else 1)) % w, :3] *= 1 - strength
    return d


def hair(col, fringe=2, side=5, back=8, bald=False):
    """Hair on a head: the top, down the back, the sides to a line, a fringe over the brow."""
    def d(a, face, w, h, rng):
        n = {"top": h, "south": back, "west": side, "east": side, "north": fringe}.get(face, 0)
        for j in range(min(n, h)):
            for i in range(w):
                if face == "north" and j == fringe - 1 and i in (2, 3, 4):
                    continue
                a[j, i, :3] = np.array(col, float) * (0.86 + 0.28 * rng.random())
                a[j, i, 3] = 255
    return d


def face_of(eye, brow=None, mouth=None, white=None, row=4):
    """Eyes, brows and a mouth on a 7 or 8 pixel wide head's front."""
    def d(a, face, w, h, rng):
        if face != "north":
            return
        left, right = 1, w - 2
        for x, inner in ((left, 1), (right, -1)):
            a[row, x, :3] = white or eye
            a[row, x + inner, :3] = eye
            if brow is not None:
                a[row - 1, x, :3] = brow
                a[row - 1, x + inner, :3] = brow
        if mouth is not None:
            a[row + 2, 2:w - 2, :3] = mouth
    return d


def scratched(ink=(16, 14, 18), row=4):
    """A deadeye's eyes: scratched out, like a defaced painting."""
    def d(a, face, w, h, rng):
        if face != "north":
            return
        for x0 in (0, w - 3):
            for k in range(3):
                for j in range(-2, 2):
                    x = x0 + (k + j + 2) % 3 if (k + j) % 2 else x0 + 2 - (k + j + 2) % 3
                    if 0 <= row + j < h and 0 <= x < w and rng.random() < 0.62:
                        a[row + j, x, :3] = np.array(ink, float) * (0.7 + 0.9 * rng.random())
            a[row, x0:x0 + 3, :3] = ink
    return d


def cracks(col, n=2, wide=0.0):
    """Wandering cracks (molten in peakspren)."""
    def d(a, face, w, h, rng):
        for _ in range(max(1, int(n * w * h / 40))):
            x, y = rng.integers(0, w), rng.integers(0, h)
            for _ in range(int(3 + rng.random() * (w + h) / 3)):
                a[y % h, x % w, :3] = np.array(col, float) * (0.8 + 0.4 * rng.random())
                a[y % h, x % w, 3] = 255
                step = rng.integers(0, 4)
                x, y = x + (step == 0) - (step == 1), y + (step >= 2)
    return d


def buttons(col, cols, start=1, every=2):
    def d(a, face, w, h, rng):
        if face == "north":
            for c in cols:
                a[start::every, c, :3] = col
    return d


# ---------------------------------------------------------------- bodies
class Rig:
    def __init__(self, name, tex=(128, 96)):
        self.name, self.tex, self.bones, self.boxes = name, tex, [], []

    def bone(self, name, parent, pivot, rot=(0, 0, 0)):
        self.bones.append({"name": name, "parent": parent, "pivot": list(pivot), "rotation": list(rot), "boxes": []})
        return self

    def box(self, bone, origin, size, paint, grow=0.0):
        b = {"origin": list(origin), "size": list(size), "paint": paint, "grow": grow}
        next(x for x in self.bones if x["name"] == bone)["boxes"].append(b)
        self.boxes.append(b)
        return self

    def pack(self):
        """Texture offsets: the boxes' unfolded nets on shelves, tallest first."""
        W, H = self.tex
        x = y = shelf = 0
        for b in sorted(self.boxes, key=lambda b: -(b["size"][1] + b["size"][2])):
            w, h, d = b["size"]
            nw, nh = 2 * (w + d), h + d
            if x + nw > W:
                x, y, shelf = 0, y + shelf, 0
            assert y + nh <= H, f"{self.name}: texture too small"
            b["uv"] = [x, y]
            x, shelf = x + nw, max(shelf, nh)

    def json(self):
        return {"_comment": "Written by stormlight_archive/tools/spren.py. Model pixels, y down, -z forward.",
                "texture": list(self.tex),
                "bones": [{**{k: b[k] for k in ("name", "parent", "pivot", "rotation")},
                           "boxes": [{"origin": x["origin"], "size": x["size"], "uv": x["uv"],
                                      **({"grow": x["grow"]} if x["grow"] else {})} for x in b["boxes"]]}
                          for b in self.bones]}

    def faces(self):
        """(box, face, x, y, w, h) of every box face on the texture, as Minecraft unfolds it."""
        for b in self.boxes:
            (u, v), (w, h, d) = b["uv"], b["size"]
            yield b, "top", u + d, v, w, d
            yield b, "bottom", u + d + w, v, w, d
            yield b, "west", u, v + d, d, h
            yield b, "north", u + d, v + d, w, h
            yield b, "east", u + d + w, v + d, d, h
            yield b, "south", u + 2 * d + w, v + d, w, h

    def paint(self, change=None):
        """The skin; change(array, box, face, rng) may alter each face (a deadeye's skin)."""
        img = np.zeros((self.tex[1], self.tex[0], 4))
        rng = np.random.default_rng(zlib.crc32(self.name.encode()))
        for b, face, x, y, w, h in self.faces():
            a = b["paint"](face, w, h, rng)
            if change is not None:
                a = change(a, b, face, rng)
            img[y:y + h, x:x + w] = a
        return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA")


def person(name, head, torso, sleeve, hand, leg, foot, slim=True, broad=0):
    """The common body, 32 pixels tall: head, body, arms with hands, legs with feet; pivots as a player's."""
    r = Rig(name)
    hw = 7 if slim else 8
    bw = 7 + broad
    aw = 3 + (1 if broad else 0)
    r.bone("body", None, (0, 0, 0)).bone("head", None, (0, 0, 0))
    r.bone("arm_right", None, (-(bw / 2 + aw / 2), 1.5, 0)).bone("arm_left", None, (bw / 2 + aw / 2, 1.5, 0))
    r.bone("leg_right", None, (-1.9, 12, 0)).bone("leg_left", None, (1.9, 12, 0))
    r.box("head", (-hw / 2, -8, -hw / 2), (hw, 8, hw), head)
    r.box("body", (-bw / 2, 0, -2), (bw, 12, 4 if not broad else 5), torso)
    for side in ("right", "left"):
        r.box(f"arm_{side}", (-aw / 2, -1.5, -1.5), (aw, 9, 3), sleeve)
        r.box(f"arm_{side}", (-aw / 2, 7.5, -1.5), (aw, 3, 3), hand)
        r.box(f"leg_{side}", (-1.6, 0, -1.5), (3, 10, 3), leg)
        r.box(f"leg_{side}", (-1.6, 10, -2.0), (3, 2, 4), foot)
    return r


def skirt(r, paint, width=9, length=12, depth=6, top=11.5, hem=None):
    """A long robe or dress from the waist, over the legs, flaring in three tiers; the hem's colour on the lowest."""
    r.bone("skirt", None, (0, top, 0))
    a, b = length // 3, 2 * length // 3
    for k, (y0, y1) in enumerate(((0, a), (a, b), (b, length))):
        p = over(paint, on(SIDES, S(-1, None), S(None), hem, 0.7)) if hem and k == 2 else paint
        w, d = width - 2 + k, depth - 2 + k
        r.box("skirt", (-w / 2, y0, -d / 2), (w, y1 - y0, d), p, 0.05)
    return r


def coat_tails(r, paint, length=7):
    """A knee-length coat's skirts, one on each leg so they part as it walks."""
    for side in ("right", "left"):
        r.box(f"leg_{side}", (-2.1 if side == "right" else -1.9, -0.5, -2), (4, length, 4), paint)
    return r


# ---------------------------------------------------------------- the nine kinds (looks: more than one of each)
def honorspren(look):
    skin, hairc = (196, 226, 250), (232, 246, 255)
    cloth = [(120, 170, 226), (156, 200, 240), (138, 186, 236)][look]
    dark, trim = tuple(int(c * 0.72) for c in cloth), (236, 248, 255)
    head = over(base(skin, 0.04, 0.12), hair(hairc, 2, 4 if look == 0 else 7, 5 if look == 0 else 8),
                face_of((58, 120, 204), (170, 208, 244), (150, 190, 232), (244, 252, 255)))
    torso = over(base(cloth), folds(0.08))
    if look == 0:   # a uniform: double-breasted, high collar, belt
        torso = over(torso, on(SIDES, S(0, 1), S(None), trim), buttons(trim, (1, -2), 2, 2),
                     on(SIDES, S(9, 10), S(None), dark), on(("north",), S(9, 10), S(3, 4), trim))
    else:
        torso = over(torso, on(SIDES, S(8, 9), S(None), trim, 0.8), on(("north",), S(0, 2), S(2, 5), skin))
    sleeve = over(base(cloth), on(SIDES, S(-1, None), S(None), trim, 0.8))
    r = person(f"honorspren_{look}", head, torso, sleeve, base(skin, 0.04), base(dark), base((92, 132, 196)))
    if look == 0:
        coat_tails(r, over(base(cloth), on(SIDES, S(-1, None), S(None), trim, 0.8)))
    else:
        skirt(r, over(base(cloth, 0.06, 0.1), folds(0.12)), 9 if look == 1 else 8, 12 if look == 1 else 8, hem=trim)
        r.bone("hair", "head", (0, -7, 3.5))
        r.box("hair", (-3, 0, 0), (6, 11 if look == 1 else 8, 1), over(base(hairc, 0.12), folds(0.12, 2)))
    return r


def highspren(look):
    """Only the outline shows (its skin is the stars, drawn by the renderer)."""
    void = base((8, 8, 14), 0.2)
    r = person(f"highspren_{look}", void, void, void, void, void, void)
    if look == 0:
        coat_tails(r, void, 9)
    else:
        skirt(r, void, 9, 12)
        r.box("head", (-4, -8.5, -4), (8, 9, 8), void)
    return r


def ashspren_skin(look):
    skin = (222, 218, 212)
    cloth = [(92, 74, 68), (112, 52, 40)][look]
    head = over(base(skin, 0.07, 0.15), hair([(164, 158, 152), (92, 88, 86)][look], 2, 5, 8),
                face_of((70, 44, 38), (150, 144, 138), (176, 166, 160), (250, 248, 244)))
    torso = over(base(cloth, 0.14), on(SIDES, S(8, 9), S(None), (52, 40, 38)), on(("north",), S(0, 3), S(2, 5), skin),
                 folds(0.1))
    r = person(f"ashspren_{look}", head, torso, over(base(skin, 0.08), on(SIDES, S(0, 4), S(None), cloth)),
               base(skin, 0.08), over(base(cloth, 0.14), on(SIDES, S(-2, None), S(None), skin)), base(skin, 0.08))
    if look == 1:
        skirt(r, over(base(cloth, 0.14), folds(0.15)), 8, 9)
    return r


def ashspren_bones():
    """The bones under the skin: skull, spine and ribs, thin limbs. Same pivots as the skin's."""
    bone = base((244, 240, 230), 0.05, 0.18)
    dark = (44, 34, 34)
    r = Rig("ashspren_bones", (64, 64))
    r.bone("body", None, (0, 0, 0)).bone("head", None, (0, 0, 0))
    r.bone("arm_right", None, (-5, 1.5, 0)).bone("arm_left", None, (5, 1.5, 0))
    r.bone("leg_right", None, (-1.9, 12, 0)).bone("leg_left", None, (1.9, 12, 0))
    r.box("head", (-3, -7.5, -3), (6, 5, 6), over(bone, on(("north",), S(2, 4), S(1, 2), dark), on(("north",), S(2, 4), S(4, 5), dark),
                                                  on(("north",), S(4, 5), S(2, 4), dark, 0.7)))
    r.box("head", (-2, -2.5, -2.8), (4, 2, 4), over(bone, on(("north",), S(0, 1), S(0, None, 2), dark)))
    r.box("body", (-0.5, 0, 0), (1, 12, 1), bone)
    for k in range(4):
        r.box("body", (-3, 1 + 2 * k, -1.5), (6, 1, 3), bone)
    r.box("body", (-2.5, 10.5, -1.5), (5, 1, 3), bone)
    for side in ("right", "left"):
        r.box(f"arm_{side}", (-0.5, -1, -0.5), (1, 9, 1), bone)
        r.box(f"arm_{side}", (-1, 8, -1), (2, 2, 2), bone)
        r.box(f"leg_{side}", (-0.5, 0, -0.5), (1, 11, 1), bone)
        r.box(f"leg_{side}", (-1, 11, -1.8), (2, 1, 3), bone)
    return r


def vines(col, dead=False):
    """Thin cords bound side by side: columns of slightly different greens, slipping sideways as they climb."""
    def paint(face, w, h, rng):
        tones = 0.62 + 0.62 * rng.random(w + h)
        out = np.zeros((h, w, 4))
        for j in range(h):
            for i in range(w):
                t = tones[i + (j // 3)] * (0.78 if (i + j // 3) % 2 else 1.06)
                out[j, i, :3] = np.array(col, float) * t * (0.94 + 0.12 * rng.random())
        out[..., 3] = 255
        return out
    return paint


def bark(col, streak, n=0.4):
    """Pale living wood: grain running down it, some of the grain green."""
    def paint(face, w, h, rng):
        out = base(col, 0.06, 0.16)(face, w, h, rng)
        for i in range(w):
            if rng.random() < n:
                a, b = sorted(rng.integers(0, h + 1, 2))
                out[a:b, i, :3] = out[a:b, i, :3] * 0.35 + np.array(streak, float) * 0.65
            if rng.random() < 0.3:
                out[:, i, :3] *= 0.88
        return out
    return paint


def blank_face(a, face, w, h, rng):
    """No face at all: smooth and pale, going to sea green toward the chin and the edges."""
    deep = np.array((104, 186, 188), float)
    for j in range(h):
        for i in range(w):
            k = 0.62 * (j / max(h - 1, 1)) ** 2 if face != "bottom" else 0.6
            if face == "north" and i in (0, w - 1):
                k += 0.16
            k += 0.08 * (rng.random() - 0.5)
            a[j, i, :3] = a[j, i, :3] * (1 - k) + deep * k


def tendril(r, name, parent, at, rot, lengths, bend, wood, leaf=None):
    """A vine that grows out of {parent} and rolls up: each piece turned {bend} degrees from the last; a leaf at its end."""
    for k, n in enumerate(lengths):
        bone = name if k == 0 else f"{name}_{k}"
        r.bone(bone, parent, at if k == 0 else (0, -lengths[k - 1] + 0.3, 0), rot if k == 0 else bend)
        r.box(bone, (-0.5, -n, -0.5), (1, n, 1), wood, 0.02 * (k % 3))
        parent = bone
    if leaf:
        r.bone(name + "_leaf", parent, (0, -lengths[-1], 0), (20, 0, 35))
        r.box(name + "_leaf", (-1.5, -1, 0), (3, 1, 1), leaf)
        r.box(name + "_leaf", (-0.5, -2, 0), (1, 1, 1), leaf)


def cultivationspren(look):
    """After nor's picture: a stooped, long-limbed body of pale living wood, a smooth blank face, and a cowl of dark vines
    over its head and back that curl up and hang down to the ground."""
    green, wood = [((44, 104, 44), (206, 222, 200)), ((62, 112, 40), (196, 190, 164))][look]
    cord, limb = vines(green), bark(wood, (92, 150, 84))
    leaf = base((98, 176, 66), 0.14, 0.1)
    face = over(base((236, 248, 246), 0.02, 0), blank_face)
    r = Rig(f"cultivationspren_{look}")
    r.bone("body", None, (0, 12.5, 1), (13, 0, 0)).bone("head", None, (0, 2.2, -2.2), (0, 0, 0))
    r.box("body", (-2.5, -4.5, -1.5), (5, 5, 3), over(limb, on(SIDES, S(-1, None), S(None), green, 0.8)))
    r.box("body", (-3.5, -9.5, -2), (7, 5, 4), limb)
    r.box("body", (-4.5, -11.5, -1.2), (9, 4, 4), cord)             # the cowl, over the shoulders
    r.box("body", (-3.5, -7.5, 0.6), (7, 8, 3), cord, 0.04)
    r.box("body", (-3.8, -5.5, -2.3), (1, 6, 2), cord).box("body", (0.5, -8, -2.5), (1, 5, 1), cord)
    r.box("head", (-3, -6.5, -4.5), (6, 7, 6), face)
    r.box("head", (-2, -5.5, -5.5), (4, 5, 1), face)
    r.box("head", (-3.5, -7.5, -3), (7, 2, 6), cord)
    r.box("head", (-3.5, -6, 0), (7, 8, 3), cord, 0.03)
    r.box("head", (-3.5, -6, -1.5), (1, 6, 2), cord, 0.06).box("head", (2.5, -6, -2.5), (1, 4, 3), cord, 0.06)
    for side, x in (("right", -1), ("left", 1)):
        r.bone(f"arm_{side}", None, (x * 4.8, 3.2, -1.4), (0, 0, 0))
        r.box(f"arm_{side}", (-1, -1, -1), (2, 8, 2), limb)
        r.box(f"arm_{side}", (-1.5, -1.5, -1.5), (3, 3, 3), cord)
        r.bone(f"fore_{side}", f"arm_{side}", (0, 6.6, 0), (-12, 0, 0))
        r.box(f"fore_{side}", (-1, 0, -1), (2, 7, 2), limb, 0.01)
        r.box(f"fore_{side}", (-1.5, 6.5, -1), (3, 2, 2), limb)
        for k in range(3):
            r.box(f"fore_{side}", (-1.5 + k, 8.5, -1 + k % 2), (1, 3 + (k == 1), 1), limb)
        r.bone(f"leg_{side}", None, (x * 1.9, 12.2, 0.8))
        r.box(f"leg_{side}", (-1.5, 0, -1.5), (3, 6, 3), limb)
        r.box(f"leg_{side}", (-1, 5.5, -1), (2, 6, 2), limb)
        r.box(f"leg_{side}", (-1.5, 10.8, -3), (3, 1, 5), limb)
        for k in (-1, 1):                                            # toes like roots
            r.box(f"leg_{side}", (k - 0.5, 10.8, -4), (1, 1, 1), limb)
        r.box(f"leg_{side}", (-1.5, 2 if look else 3, -1.5), (3, 2, 3), cord, 0.15)
    curls = [((-2, -7, -1), (-10, 0, -20), (3, 2, 2, 2, 1), (0, 0, -58)), ((1, -7.2, 0), (15, 0, 12), (4, 3, 2, 2, 1, 1), (0, 0, 55)),
             ((2.8, -6, 1), (0, 0, 55), (3, 2, 2, 1), (0, 0, -62)), ((-3, -5, 1.5), (0, 0, -70), (3, 2, 2, 1), (0, 0, 60)),
             ((0, -6.5, 2.5), (-50, 0, 0), (3, 3, 2, 1, 1), (58, 0, 0)), ((2, -2, 2.8), (-85, 25, 0), (3, 2, 2, 1), (60, 0, 0))]
    for k, (at, rot, lengths, bend) in enumerate(curls):
        if look and k in (1, 3):
            rot = (rot[0], rot[1], rot[2] - 14)
        tendril(r, f"strand_{k}", "head", at, rot, lengths, bend, cord, leaf if k % 2 == look else None)
    back = [((-3, -7, 3.2), (-70, -20, 0), (3, 2, 2, 1), (62, 0, 0)), ((2.6, -4, 3.2), (-80, 20, 0), (3, 2, 2, 1), (-60, 0, 0))]
    for k, (at, rot, lengths, bend) in enumerate(back):
        tendril(r, f"strand_{len(curls) + k}", "body", at, rot, lengths, bend, cord, leaf)
    hang = [(-2.8, 13), (-0.9, 15), (1.0, 14), (2.9, 12)] + ([(-3.9, 10), (3.9, 9)] if look else [])
    for k, (x, n) in enumerate(hang):                                # vines hanging from its back, to the ground
        vine = f"strand_{len(curls) + len(back) + k}"
        r.bone(vine, "body", (x, -3, 3), (-15, 0, (-1) ** k * 3))
        r.box(vine, (-0.5, 0, -0.5), (1, n - 3, 1), cord)
        r.bone(f"trail_{k}", vine, (0, n - 3, 0), (14, 0, (-1) ** k * 10))
        r.box(f"trail_{k}", (-0.5, 0, -0.5), (1, 5, 1), cord)
        if k % 2 == 0:
            r.box(f"trail_{k}", (-1.5, 1, 0), (2, 2, 1), leaf)
    return r


def cryptic(look):
    """A stiff robe of dark glass with bright seams, tall collar points, wide cuffs, long bony hands. Its head, a wheel of
    lines, is drawn over it (client/spren/SprenFigures.symbol)."""
    glass, edge = [((52, 47, 74), (158, 150, 214)), ((74, 64, 86), (206, 188, 214))][look]
    bone = base([(24, 22, 32), (228, 224, 232)][look], 0.08, 0.1)

    def panes(a, f, w, h, rng):
        """Facets: each pane split corner to corner, one half lighter; seams between them."""
        step = 4
        for j in range(h):
            for i in range(w):
                pane = (j // step) * 7 + i // step
                k = 0.72 + 0.10 * ((pane * 13 + look) % 5)
                if (i % step) + (j % step) * (1 if pane % 2 else -1) > (step - 1 if pane % 2 else 0):
                    k += 0.30
                a[j, i, :3] *= k

    def seams(top=False, bottom=False, sides=True):
        def d(a, f, w, h, rng):
            if f not in SIDES:
                return
            e = np.array(edge, float)
            if sides:
                a[:, 0, :3] = a[:, 0, :3] * 0.35 + e * 0.65
            if top:
                a[0, :, :3] = e
            if bottom:
                a[-1, :, :3] = e * 0.95
        return d
    cloth = lambda **kw: over(base(glass, 0.06, 0.12), panes, seams(**kw))

    def breast(a, f, w, h, rng):                 # a deep V, dark inside, bright along it
        if f == "north":
            for j in range(min(6, h)):
                half = (6 - j) // 2
                for i in range(w):
                    off = abs(i - (w - 1) / 2)
                    if off < half:
                        a[j, i, :3] = (14, 12, 20)
                    elif off < half + 1:
                        a[j, i, :3] = edge
    r = Rig(f"cryptic_{look}", (128, 128))
    r.bone("body", None, (0, 0, 0)).bone("head", None, (0, 0, 0))
    r.box("body", (-4, 2, -2), (8, 11, 4), over(cloth(), breast))
    r.box("body", (-5, 2, -2.5), (3, 2, 5), cloth(bottom=True)).box("body", (2, 2, -2.5), (3, 2, 5), cloth(bottom=True))
    for side, x in (("right", -1), ("left", 1)):
        r.bone(f"collar_{side}", "body", (x * 2.8, 3, -0.5), (6, 0, x * 17))
        r.box(f"collar_{side}", (-1.5, -5, -1), (3, 6, 2), cloth(top=True))
        r.box(f"collar_{side}", (-1 if x > 0 else 0, -8, -0.5), (1, 3, 1), cloth(top=True))
        r.box(f"collar_{side}", (-0.5 if x > 0 else -0.5, -6.5, -0.7), (1, 2, 1), cloth(top=True), 0.1)
        right = side == "right"
        # one hand held before the breast, the other open at its side
        r.bone(f"arm_{side}", None, (x * 5, 3.5, 0), (-52, -26, 0) if right else (-24, 0, -8))
        r.box(f"arm_{side}", (-1.5, -1.5, -1.5), (3, 5, 3), cloth())
        r.box(f"arm_{side}", (-2, 2.5, -2), (4, 5, 4), cloth(bottom=True))
        r.box(f"arm_{side}", (-1.5, 5.5, 1), (3, 4, 1), cloth(bottom=True))       # the cuff's long corner
        r.box(f"arm_{side}", (-1, 7, -0.5), (2, 2, 1), bone)
        for k in range(4):
            r.box(f"arm_{side}", (-1.5 + k * 0.75, 9 - (k in (0, 3)) * 0.5, -0.5), (1, 3, 1), bone, -0.18)
    r.bone("leg_right", None, (-1.9, 12, 0)).bone("leg_left", None, (1.9, 12, 0))
    r.bone("skirt", None, (0, 12, 0))
    for k, (y, n, w, d) in enumerate(((0, 4, 8, 5), (4, 4, 9, 6), (8, 4, 11, 8))):
        r.box("skirt", (-w / 2, y, -d / 2), (w, n, d), cloth(bottom=k == 2), 0.04)
    # splinters of the hem, stiff and uneven
    for k, (x, z, w, h, d) in enumerate(((-6, -3, 2, 6, 3), (4, -4, 2, 5, 4), (-4, -5, 3, 4, 2), (1, -5, 3, 7, 1), (-3, 3.5, 4, 5, 2),
                                         (2, 3, 3, 7, 2), (-6, 1, 1, 4, 3), (5, 1, 1, 3, 3))):
        r.box("skirt", (x, 12 - h, z), (w, h, d), cloth(top=True))
    return r


def mistspren(look):
    """What the fog wears: its mask and its clothes. The fog itself is mistspren_fog."""
    porcelain = (240, 242, 248)
    cloth = [(98, 108, 132), (140, 128, 158)][look]
    lips, line = (196, 176, 190), (120, 128, 156)
    r = Rig(f"mistspren_{look}")
    r.bone("body", None, (0, 0, 0)).bone("head", None, (0, 0, 0))
    r.bone("arm_right", None, (-5, 1.5, 0)).bone("arm_left", None, (5, 1.5, 0))
    r.bone("leg_right", None, (-1.9, 12, 0)).bone("leg_left", None, (1.9, 12, 0))
    mask = over(base(porcelain, 0.03, 0.08), on(("north",), S(3, 4), S(1, 3), line, 0.7), on(("north",), S(3, 4), S(4, 6), line, 0.7),
                on(("north",), S(4, 5), S(1, 3), (54, 60, 86)), on(("north",), S(4, 5), S(4, 6), (54, 60, 86)),
                on(("north",), S(6, 7), S(2, 5), lips), on(("north",), S(1, 2), S(3, 4), (170, 206, 240)))
    r.box("head", (-3.5, -8, -4.4), (7, 8, 1), mask)
    cp = over(base(cloth), folds(0.12), on(SIDES, S(8, 9), S(None), (64, 62, 78)), buttons((222, 226, 238), (3,), 1, 2))
    r.box("body", (-3.5, 0, -2), (7, 12, 4), cp)
    if look == 0:     # a sailor: many crew honorspren ships
        for side in ("right", "left"):
            r.box(f"leg_{side}", (-1.6, 0, -1.5), (3, 8, 3), over(base((74, 78, 96)), folds(0.1)))
            r.box(f"arm_{side}", (-1.5, -1.5, -1.5), (3, 4, 3), base(cloth))
    else:
        for side in ("right", "left"):
            r.box(f"arm_{side}", (-1.5, -1.5, -1.5), (3, 9, 3), over(base(cloth), folds(0.12)))
        skirt(r, over(base(cloth, 0.08, 0.1), folds(0.14)), 9, 11)
    return r


def mistspren_fog():
    fog = base((255, 255, 255), 0.0, 0.0)
    r = person("mistspren_fog", fog, fog, fog, fog, fog, fog)
    return r


def inkspren(look):
    ink = (20, 19, 26)

    def chisel(a, face, w, h, rng):              # facets: an unfinished statue
        for _ in range(max(1, w * h // 14)):
            j, i = rng.integers(0, h), rng.integers(0, w)
            a[j:j + 3, i:i + 2, :3] *= 2.0 if rng.random() < 0.5 else 0.6
    stone = over(base(ink, 0.12, 0.3), chisel)
    head = over(stone, on(("north",), S(2, 3), S(None), (10, 10, 14)), face_of((150, 150, 176), None, (44, 42, 56), (92, 92, 112)),
                hair((12, 12, 18), 2, 4, 6))
    seam = (58, 56, 74)
    torso = over(stone, on(("north",), S(None), S(3, 4), seam), on(SIDES, S(0, 1), S(None), seam), on(SIDES, S(9, 10), S(None), seam))
    r = person(f"inkspren_{look}", head, torso, over(stone, on(SIDES, S(-1, None), S(None), seam)), stone, stone, base((10, 10, 14)))
    # angular shoulders, stiff and fashionable
    for side, x in (("right", -2.2), ("left", -1.8)):
        r.box(f"arm_{side}", (x, -2.2, -2), (4, 2, 4), over(stone, on(SIDES, S(-1, None), S(None), seam)))
    if look == 0:
        coat_tails(r, over(stone, on(SIDES, S(-1, None), S(None), seam)), 8)
        # a sword that hangs in the air beside it
        r.bone("sword", None, (8, 6, 1), (0, 0, 6))
        r.box("sword", (-0.5, -5, -0.5), (1, 4, 1), stone)
        r.box("sword", (-2, -1, -0.5), (4, 1, 1), base(seam))
        r.box("sword", (-1, 0, -0.5), (2, 13, 1), over(base((48, 48, 64), 0.05), on(SIDES, S(None), S(0, 1), (118, 118, 146))))
    else:
        skirt(r, over(stone, folds(0.3)), 9, 12, hem=seam)
    return r


def reacher(look):
    bronze, deep, bright = (176, 118, 58), (124, 78, 36), (222, 166, 96)
    tan, earth = (178, 152, 112), [(116, 92, 62), (140, 106, 66)][look]
    head = over(base(bronze, 0.05, 0.25), hair(deep, 2, 4, 6), face_of((30, 18, 10), deep, (138, 88, 42), bright))
    flap = (92, 72, 48)

    def pockets(a, face, w, h, rng):             # buttoned pockets, plenty of them
        if face == "north":
            for (j, i) in ((2, 0), (2, w - 3), (7, 0), (7, w - 3)):
                a[j:j + 3, i:i + 3, :3] = np.array(tan, float) * 0.86
                a[j, i:i + 3, :3] = flap
                a[j + 1, i + 1, :3] = bright
    torso = over(base(tan), pockets, on(("north",), S(0, 2), S(3, 4), bronze), on(SIDES, S(10, 11), S(None), flap))
    trousers = over(base(earth), on(("west", "east"), S(3, 6), S(0, 2), flap), on(SIDES, S(-1, None), S(None), bronze))
    skin = over(base(bronze, 0.06, 0.2), on(SIDES, S(None), S(0, 1), bright, 0.5))
    r = person(f"reacher_{look}", head, torso, over(skin, on(SIDES, S(0, 4), S(None), tan)), skin, trousers, skin)  # barefoot
    if look == 0:
        r.box("head", (-1.5, -8.5, 2.5), (3, 3, 3), base(deep, 0.15))        # a bun
    else:
        r.bone("hair", "head", (0, -7, 3.4))
        r.box("hair", (-1, -0.5, 0), (2, 9, 2), over(base(deep, 0.15), folds(0.15, 2)))   # a ponytail
    return r


STONES = [((116, 112, 108), (255, 150, 46)), ((150, 100, 74), (255, 196, 70)), ((66, 66, 76), (255, 96, 40))]


def peakspren(look, glow=False):
    stone, molten = STONES[look]
    cloth = [(122, 60, 48), (74, 84, 108), (150, 128, 84)][look]
    blank = lambda face, w, h, rng: np.zeros((h, w, 4))

    def grain(a, face, w, h, rng):
        for _ in range(max(1, w * h // 10)):
            j, i = rng.integers(0, h), rng.integers(0, w)
            a[j, i:i + 2, :3] *= 1.22 if rng.random() < 0.5 else 0.78
    rock = over(base(stone, 0.14, 0.2), grain)
    # the cracks have their own generator, so skin and glow agree on where they are
    def veins(n):
        def d(a, face, w, h, rng):
            veins.k += 1
            cracks(molten, n)(a, face, w, h, np.random.default_rng(look * 1000 + veins.k))
        return d
    veins.k = 0
    skin = lambda n: over(blank if glow else rock, veins(n))
    plain = blank if glow else over(base(cloth, 0.12), folds(0.1))
    dark = tuple(c * 0.4 for c in stone)
    socket = lambda a, f, w, h, rng: None if glow else on(("north",), S(3, 5), S(1, w - 1), dark)(a, f, w, h, rng)
    eyes = lambda a, f, w, h, rng: (socket(a, f, w, h, rng), face_of(molten, None, None, molten)(a, f, w, h, rng))
    r = person(f"peakspren_{look}", over(skin(1.3), eyes), over(plain, *(() if glow else (on(SIDES, S(8, 10), S(None), (60, 44, 36)),))),
               skin(0.5), skin(0.5), blank if glow else base(tuple(c * 0.7 for c in cloth), 0.12), skin(0.4),
               slim=False, broad=3)
    for side in ("right", "left"):
        r.box(f"arm_{side}", (-2.5, -2.2, -2), (5, 4, 5), skin(0.6))       # boulder shoulders
    return r


BODIES = {"honorspren": (honorspren, 3), "highspren": (highspren, 2), "ashspren": (ashspren_skin, 2),
          "cultivationspren": (cultivationspren, 2), "mistspren": (mistspren, 2),
          "cryptic": (cryptic, 2), "inkspren": (inkspren, 2), "reacher": (reacher, 2), "peakspren": (peakspren, 3)}


def dead(kind):
    """How a kind's skin looks once its bond is broken: drained, and the eyes scratched out."""
    tint = {"cultivationspren": (1.02, 0.86, 0.66), "reacher": (0.9, 0.86, 0.8)}.get(kind, (0.86, 0.86, 0.88))
    keep = {"cultivationspren": 0.12, "reacher": 0.35, "peakspren": 0.5}.get(kind, 0.25)

    def change(a, b, face, rng):
        grey = a[..., :3].mean(axis=-1, keepdims=True)
        a[..., :3] = (a[..., :3] * keep + grey * (1 - keep)) * np.array(tint) * 0.8
        w, h, d = b["size"]
        if h == 8 and w in (7, 8):       # the head
            scratched((120, 120, 132) if kind == "inkspren" else (16, 14, 18))(a, face, a.shape[1], a.shape[0], rng)
        return a
    return change


# ---------------------------------------------------------------- tiles
def tileable(rng, n, octaves=((4, 1.0), (8, 0.5), (16, 0.25))):
    """Smooth noise that repeats, 0 to 1."""
    out = np.zeros((n, n))
    for cells, amp in octaves:
        g = rng.random((cells, cells))
        t = np.arange(n) * cells / n
        i, f = t.astype(int), t % 1
        f = f * f * (3 - 2 * f)
        j = (i + 1) % cells
        rows = g[:, i] * (1 - f) + g[:, j] * f
        out += amp * (rows[i] * (1 - f)[:, None] + rows[j] * f[:, None])
    return (out - out.min()) / (out.max() - out.min())


def tiles(rng):
    n = 128
    neb = tileable(rng, n)
    out = {}
    for name, dim in (("stars", 1.0), ("stars_dead", 0.22)):
        img = np.zeros((n, n, 4))
        img[..., :3] = np.array([5, 5, 12]) + neb[..., None] ** 2 * np.array([34, 26, 66]) * dim
        r2 = np.random.default_rng(77)
        for _ in range(260):
            x, y, m = r2.integers(0, n), r2.integers(0, n), r2.random() ** 3
            c = np.array([255, 255, 255]) * (0.35 + 0.65 * m) * dim
            img[y, x, :3] = np.maximum(img[y, x, :3], c)
            if m > 0.5:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    q = img[(y + dy) % n, (x + dx) % n]
                    q[:3] = np.maximum(q[:3], c * 0.45)
        img[..., 3] = 255
        out[name] = img
    f = tileable(rng, 64, ((3, 1.0), (6, 0.6), (12, 0.3)))
    fog = np.zeros((64, 64, 4))
    fog[..., :3] = 215 + 40 * f[..., None]
    fog[..., 3] = 255 * np.clip((f - 0.22) * 2.4, 0, 1)
    out["fog"] = fog
    sheen = np.full((16, 16, 4), 255.0)
    sheen[..., :3] *= 0.8 + 0.2 * tileable(rng, 16, ((4, 1.0), (8, 0.5)))[..., None]
    out["sheen"] = sheen
    out["white"] = np.full((4, 4, 4), 255.0)
    yy, xx = np.mgrid[0:32, 0:32] - 15.5
    d = np.sqrt(xx ** 2 + yy ** 2) / 16
    light = 255 * np.repeat(np.clip(1 - d, 0, 1)[..., None] ** 1.6, 4, axis=-1)      # added to what is behind it
    out["light"] = light
    return {k: Image.fromarray(np.clip(v, 0, 255).astype(np.uint8), "RGBA") for k, v in out.items()}


# ---------------------------------------------------------------- the cultivationspren in Roshar
def rootwalker(res):
    """A small plant that walks on its roots, half a block tall, on the big creatures' rig: four roots are legs that plant
    on the ground, two feel ahead, one trails; its flower is the head that looks about."""
    r = fauna.Rig("cultivationspren", 0.5)
    r.bone("trunk", None, (0, 16.5, 0))
    for lo, s, role in [((-3, 15.6, -3.2), (6, 4, 6.4), "bulb"), ((-2.2, 14.6, -2.4), (4.4, 1.2, 4.8), "crown"),
                        ((-2.2, 19.3, -2.4), (4.4, 1.2, 4.8), "root")]:
        r.abox("trunk", lo, s, role)
    legs = []
    # lateral sequence, a heavy quadruped's walk: left hind, left fore, right hind, right fore
    for g, (sx, sz) in enumerate([(1, 1), (1, -1), (-1, 1), (-1, -1)]):
        n = ("left" if sx > 0 else "right") + ("_hind" if sz > 0 else "_fore")
        hip, knee, foot = (sx*2.3, 18.4, sz*2.4), (sx*5.4, 16.8, sz*4.7), (sx*6.3, 24, sz*5.8)
        r.limb(n+"_upper", "trunk", hip, knee, 2.4, role="root", roll=20*sx, extra=[((-0.5, 1, 1), (0.8, 0.8, 1.6), "hair")])
        r.limb(n+"_lower", n+"_upper", knee, foot, 1.9, role="root", taper=1.2, extra=[
            ((0.6, 2.2, -0.3), (1.7, 0.6, 0.6), "hair"), ((-2.0, 4.2, -0.2), (1.6, 0.6, 0.6), "hair")])
        ln = float(np.linalg.norm(np.subtract(foot, knee)))
        for k, a in enumerate((-50, 0, 50)):   # toes: the root splays where it meets the ground
            a = math.atan2(foot[2], foot[0]) + math.radians(a)
            s = np.array(foot) + (0, -0.5, 0)
            r.limb(f"{n}_toe{k}", n+"_lower", s, s + (1.9*math.cos(a), 0.35, 1.9*math.sin(a)), 0.7, role="hair")
        legs.append({"upper": n+"_upper", "lower": n+"_lower", "foot": None, "group": g, "spread": 1.0, "_l": ln})
    def chain(names, parent, pts, w, role):
        for i, n in enumerate(names):
            r.limb(n, parent, pts[i], pts[i + 1], w[i], role=role)
            parent = n
    chain(["tap1", "tap2", "tap3"], "trunk", [(0,18.4,2.6), (0,19.6,5.4), (0,21.4,7.6), (0,22.4,10)], (1.6, 1.1, .7), "root")
    for s, q in ((1, "l"), (-1, "r")):
        chain([f"feel_{q}1", f"feel_{q}2"], "trunk", [(s*1,18.8,-2.8), (s*1.6,20.6,-4.8), (s*1.5,21.6,-6.8)], (.8, .6), "hair")
    chain(["stem1", "stem2"], "trunk", [(0,15,-.8), (0,12.4,-2.2), (0,10.9,-3)], (1.3, 1.1), "stem")
    r.bone("bud", "stem2", (0, 10.9, -3.2), fauna.rot((14, 0, 0)))
    r.box("bud", (-1.5, -1.5, -2.6), (3, 3, 2.8), "bud")
    r.box("bud", (-1.8, -1.8, -.5), (3.6, 3.6, .9), "stem")
    r.box("bud", (-.7, -.7, -3.2), (1.4, 1.4, .8), "heart")
    for k, (x, y, w, h) in enumerate([(-1.4,-2.5,2.8,1), (-1.4,1.5,2.8,1), (-2.5,-1.4,1,2.8), (1.5,-1.4,1,2.8)]):
        r.box("bud", (x, y, -2.9), (w, h, 1.8), "petal")
    leaves = []
    for k, deg in enumerate((28, 100, 152, 208, 260, 332)):   # 0 = +x; none straight ahead of the bud
        a = math.radians(deg)
        d = np.array([math.cos(a), 0, math.sin(a)])
        b = np.array([0, 15, .5]) + d*1.6
        m = b + d*2.3 + (0, -3.6 - .8*(k % 2), 0)
        e = m + d*3.6 + (0, -1.7, 0)
        for i, (p, q, w) in enumerate(((b, m, 2.8), (m, e, 4))):
            length = float(np.linalg.norm(q - p))
            y = (q - p) / length
            x = np.cross(y, (0, 1.0, 0))
            x /= np.linalg.norm(x)
            bx = [((-w/2, 0, -.3), (w, length, .6), "leaf"), ((-.35, 0, -.45), (.7, length, .9), "rib")]
            if i:
                bx.append(((-w / 4, length, -.3), (w / 2, 1.3, .6), "leaf"))
            r.bone(f"leaf{k}_{i + 1}", f"leaf{k}_1" if i else "trunk", p, np.stack([x, y, np.cross(x, y)], 1), bx)
        leaves.append([f"leaf{k}_1", f"leaf{k}_2"])
    for l in legs:
        l["foot"] = r.foot(l["lower"], l.pop("_l"))
    data = {"_comment": "Written by stormlight_archive/tools/spren.py: the cultivationspren in Roshar (32 model pixels a block).", 
            "scale": .5, "body": "trunk", "look": "bud", "legs": legs, "parts": [],
      "gait": {"step_distance": .42, "step_ticks": 6, "step_height": .24, "lead": 2.5, "reach_up": 1.1, "reach_down": 1.6,
               "max_tilt": 24, "body_spring": .3, "heavy": 0, "stomp": 0, "overlap": .6, "duty": .68, "body_damping": .7, "climb_tilt": 40},
      "sways": [{"bone": "trunk", "axis": "z", "amount": .8, "speed": .25, "walk": 4},
                {"bone": "stem1", "axis": "x", "amount": 2, "speed": .09, "walk": 2}],
      "chains": [{"bones": ["tap1","tap2","tap3"], "drag": .6, "stiffness": .14, "wobble": .6, "bounce": 4},
                 {"bones": ["stem1","stem2"], "drag": .4, "stiffness": .18, "wobble": .6, "bounce": 8}]
              + [{"bones": [f"feel_{q}1", f"feel_{q}2"], "drag": .8, "stiffness": .1, "wobble": .8, "bounce": 8} for q in "lr"]
              + [{"bones": l, "drag": .4, "stiffness": .16, "wobble": .7, "bounce": 12} for l in leaves]}

    def P(top, side, bottom, **more):
        return {"top": top, "side": side, "bottom": bottom, **more}
    pal = {"bulb": P((126,142,70), (142,108,68), (96,70,46), mottle=.2, spots=(.12,(104,136,58))),
      "crown": P((92,138,56), (84,126,52), (70,100,44)),
      "root": P((150,114,76), (134,98,64), (104,74,48), mottle=.2, blob=2, shade=-.15),
      "hair": P((190,160,116), (178,146,104), (150,120,84)),
      "stem": P((112,164,66), (98,150,58), (80,124,50)),
      "leaf": P((82,152,58), (76,146,54), (58,116,46), mottle=.18, shade=.1, rim=.2),
      "rib": P((156,200,104), (146,192,96), (120,166,80), rim=0, shade=0),
      "bud": P((238,120,104), (226,100,92), (196,78,82)), "petal": P((250,156,126), (246,140,116), (220,110,100), shade=.05),
      "heart": P((250,214,96), (246,204,84), (226,176,70))}
    size = fauna.write_rig(res, "cultivationspren", r, data)
    skin, _ = fauna.paint(r, size, pal, 7)
    fauna.save_skin(res, "spren/cultivationspren", skin)


ASH_STAGES = 6


def ash_stages(img, seed):
    """The skin whole (0) to mostly blown away (5): holes grow from the same spots. Eyes and all."""
    a = np.asarray(img).astype(float)
    n = tileable(np.random.default_rng(seed), 128, ((16, 1.0), (32, 0.7)))[:a.shape[0], :a.shape[1]]
    for k in range(ASH_STAGES):
        b = a.copy()
        cut = [-1, 0.24, 0.36, 0.47, 0.57, 0.66][k]
        skin = (a[..., 3] > 0) & (a[..., :3].min(axis=-1) > 130)                  # clothes and hair stay
        b[skin & (n < cut), 3] = 0
        b[skin & (n >= cut) & (n < cut + 0.05) & (k > 0), :3] = [150, 140, 134]    # curling grey edges
        yield k, Image.fromarray(b.astype(np.uint8), "RGBA")


def all_rigs():
    for kind, (make, looks) in BODIES.items():
        for look in range(looks):
            yield kind, look, make(look)
    yield "ashspren", None, ashspren_bones()
    yield "mistspren", None, mistspren_fog()


def export(res):
    models = os.path.join(res, "assets", NS, "models", "entity", "spren")
    tex = os.path.join(res, "assets", NS, "textures", "entity", "spren")
    os.makedirs(models, exist_ok=True)
    os.makedirs(tex, exist_ok=True)
    for kind, look, r in all_rigs():
        r.pack()
        with open(os.path.join(models, r.name + ".json"), "w") as f:
            json.dump(r.json(), f, indent=1)
            f.write("\n")
        if kind == "highspren" or r.name == "mistspren_fog":
            continue                                   # drawn with the stars or fog tile
        img = r.paint()
        if kind == "ashspren" and look is not None:
            for k, stage in ash_stages(img, 31 + look):
                stage.save(os.path.join(tex, f"{r.name}_{k}.png"))
        else:
            img.save(os.path.join(tex, r.name + ".png"))
        if look is not None:
            if kind == "peakspren":                    # paint again from a fresh rig: its cracks are counted
                r = peakspren(look)
                r.pack()
            r.paint(dead(kind)).save(os.path.join(tex, r.name + "_dead.png"))
        if kind == "peakspren":
            g = peakspren(look, True)
            g.pack()
            g.paint().save(os.path.join(tex, r.name + "_glow.png"))
    rootwalker(res)
    for name, img in tiles(np.random.default_rng(1173)).items():
        img.save(os.path.join(tex, name + ".png"))


# ---------------------------------------------------------------- data
# size: [width, height] in blocks. shadesmar: a person's size; roshar: the small form. egg: spawn egg colours (in Java).
# width and height in blocks, in Shadesmar (everyone a grown person, two blocks tall) and in Roshar (all under a block)
SIZES = {
    "honorspren": ([0.6, 2.0], [0.35, 0.6]), "highspren": ([0.6, 2.0], [0.35, 0.8]),
    "ashspren": ([0.6, 2.0], [0.5, 0.6]), "cultivationspren": ([0.6, 2.0], [0.45, 0.5]),
    "mistspren": ([0.6, 2.0], [0.5, 0.65]), "cryptic": ([0.6, 2.0], [0.6, 0.15]),
    "inkspren": ([0.6, 2.0], [0.35, 0.65]), "reacher": ([0.6, 2.0], [0.4, 0.5]), "peakspren": ([0.8, 2.0], [0.5, 0.6])}

# what each is drawn as in Roshar (client/spren/SprenLooks): figure, height in blocks, middle, edge and light colours
FIGURES = {
    "honorspren": dict(figure="wisp", height=0.62, core="2E9BE8", rim="C4FAFF", light="3FB4FF"),
    "highspren": dict(figure="rift", height=0.80, core="05060F", rim="E8F0FF", light="5A78E0"),
    "ashspren": dict(figure="imp", height=0.75, core="E6ECFA", rim="FFFFFF", light="9CC4FF"),
    "cultivationspren": dict(figure="rig", height=0.50),
    "mistspren": dict(figure="bloom", height=0.75, core="EAF2FF", rim="FFFFFF", light="DCE8FF"),
    "cryptic": dict(figure="pattern", height=0.75, core="14111C", rim="E6E2F2", strength=0.62),
    "inkspren": dict(figure="ink", height=0.70, core="07070D", rim="8FA0D8", light="222244"),
    "reacher": dict(figure="comet", height=0.70, core="E8942A", rim="FFF0B0", light="FFB040"),
    "peakspren": dict(figure="ember", height=0.75, core="3B3836", rim="FFD080", light="FF6A20")}

KINDS = {
    "honorspren": dict(names=["Aurelan", "Veshira", "Tolmen", "Sarielle", "Corvane", "Ilthuin", "Maressa", "Dauntel"],
                       voice="minecraft:block.amethyst_block.chime", pitch=1.7, weight=3),
    "highspren": dict(names=["Third Clause", "Verdict", "Codicil", "77", "Precept", "409", "Assize", "Statute"],
                      voice="minecraft:block.respawn_anchor.ambient", pitch=1.8, weight=2),
    "ashspren": dict(names=["Cinder", "Fissure", "Scoria", "Tinder", "Char", "Kiln", "Soot", "Flare"],
                     voice="minecraft:block.fire.ambient", pitch=1.4, weight=3),
    "cultivationspren": dict(names=["Tendrel", "Bramwyn", "Orlith", "Sedgewin", "Fernil", "Liandrel", "Quillan", "Mossary"],
                             voice="minecraft:block.azalea_leaves.step", pitch=1.2, weight=6),
    "mistspren": dict(names=["Resting-in-Stillness", "Asking-at-Dawn", "Vael", "Listening-While-Lost", "Osh",
                             "Turning-toward-Light", "Iru", "Waiting-between-Words"],
                      voice="minecraft:block.amethyst_block.resonate", pitch=1.5, weight=6),
    "cryptic": dict(names=["Tessellation", "Hatching", "Theorem", "Spiral", "Lemma", "Filigree", "Corollary", "Arabesque"],
                    voice="minecraft:entity.bee.loop", pitch=0.7, weight=3),
    "inkspren": dict(names=["Onyxe", "Deliberate", "Umber", "Exact", "Jet", "Reserved", "Sable", "Considered"],
                     voice="minecraft:block.glass.step", pitch=0.6, weight=6),
    "reacher": dict(names=["Mirel", "Tavik", "Ondo", "Sefa", "Karo", "Lisk", "Benno", "Hale"],
                    voice="minecraft:block.copper.step", pitch=0.9, weight=8),
    "peakspren": dict(names=["Ko'anatu", "Lua'mari", "Hapa'tolo", "Ni'olanu", "Tu'akepa", "Ala'unomi", "Mako'ali", "Puna'iki"],
                      voice="minecraft:block.grindstone.use", pitch=0.6, weight=5)}

ORDER = {"honorspren": "windrunner", "highspren": "skybreaker", "ashspren": "dustbringer", "cultivationspren": "edgedancer",
         "mistspren": "truthwatcher", "cryptic": "lightweaver", "inkspren": "elsecaller", "reacher": "willshaper",
         "peakspren": "stoneward"}
FLIES = ("honorspren", "highspren", "reacher")

# Shadesmar's biomes on dry land where spren are met (they live in mixed cities, not built yet). The nexuses are emptier.
SPAWN_BIOMES = ("obsidian_shore", "obsidian_isle", "obsidian_causeway", "obsidian_wastes")

TALK = {
    "honorspren": ["You stand straight, for a human. Good.", "An oath is not a thing you say. It is a thing you go on doing.",
                   "I have orders to stay away from your kind. I am still deciding how I feel about that.",
                   "We remember what the last Radiants did. Be patient with us. Or be better than them.",
                   "Is it always this heavy, having a body?"],
    "highspren": ["State your purpose.", "The law here is simple. Break it and you will find how simple.",
                  "Mercy is a question for the one who wrote the law. I did not write it.",
                  "You are being weighed. Do not be alarmed. Everyone is.", "Speak less. Mean more."],
    "ashspren": ["Careful. I come apart easily. So do you.", "Your ancestors killed mine. I like to mention it early.",
                 "Everything wants to break. We only listen to it.", "Hm. You haven't burned anything down today. Disappointing.",
                 "Don't stare. The skin grows back."],
    "cultivationspren": ["Oh! Oh dear. You are quite close, aren't you?", "I was assured this place would be safe. I was assured!",
                         "Mother says all things may be grown, with care. She has not met you, of course.",
                         "Please don't step on the vines. Some of them are me.", "I had a garden of chairs once. Lovely chairs."],
    "mistspren": ["What is it like, to have only one face?", "You see the light and call it a reflection. What do you call yourself?",
                  "I would like to hear what you think. Then I would like to hear the opposite.",
                  "The ships are quiet this season. I listen to the beads instead.", "Something is true here. Shall we find it?"],
    "cryptic": ["Mmm... You said a thing that was not. Say another!", "Your shoes are a kind of lie about your feet. Delicious.",
                "Hmm. Your pattern repeats when you are afraid.", "I have counted you. You are one. Mmm. For now.",
                "Humans say 'I am fine.' It is my favourite."],
    "inkspren": ["You are. This is noted.", "Trust between us is not. Caution is.", "Your kind changes. This is the trouble with it.",
                 "Logic is. Feeling is also, I am told.", "Speak plainly, or let silence be."],
    "reacher": ["Need directions? No charge.", "Watch the beads by the dock. They pull.",
                "I don't do oaths. Trade, though. Trade's honest.", "Shoes? No. I like to know what I'm standing on.",
                "Long road, wherever you're going. Drink something first."],
    "peakspren": ["Ha! He is small, this one, but he stands like stone.", "Come, sit. The ground, she is good here.",
                  "My cousin would sell you a boat. Do not buy boat from my cousin.",
                  "You are cold? Stand near. The cracks, they are warm.", "Some say, do not trust human. I say, feed human, then see."],
}


def ambient(biome):
    """Shadesmar spawns for a biome (export_mod_data.py's biome_json rows), or None."""
    return [(f"{NS}:{k}", d["weight"], 1, 2) for k, d in KINDS.items()] if biome in SPAWN_BIOMES else None


def export_data(res, write, lang):
    data = os.path.join(res, "data", NS)
    write(os.path.join(data, "creature", "spren.json"), {
        "_comment": "The intelligent spren's sizes in blocks (width, height) in each realm, and attributes. Read at startup. "
                    "Written by tools/spren.py.",
        "max_health": 20.0, "movement_speed": 0.23, "follow_range": 32.0,
        "sizes": {k: {"shadesmar": s, "roshar": r} for k, (s, r) in SIZES.items()}})
    for k, d in KINDS.items():
        write(os.path.join(data, "spren", k + ".json"), {
            "_comment": "Reloads with /reload (entity/spren/SprenTuning). talk_lines: how many "
                        f"spren.{NS}.{k}.talk.<n> lines the language file has, from 1. Written by tools/spren.py.",
            "names": d["names"], "talk_lines": len(TALK[k]), "voice": d["voice"], "voice_pitch": d["pitch"]})
        lang[f"entity.{NS}.{k}"] = k.capitalize()
        lang[f"item.{NS}.{k}_spawn_egg"] = f"{k.capitalize()} Spawn Egg"
        for i, line in enumerate(TALK[k]):
            lang[f"spren.{NS}.{k}.talk.{i + 1}"] = line
        write(os.path.join(res, "assets", NS, "models", "item", f"{k}_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
    lang[f"spren.{NS}.says"] = "%s: %s"
    write(os.path.join(data, "spren", "common.json"), {
        "_comment": "Every intelligent spren. Reloads with /reload. spawn_chance: of each try the biome allows; spawn_nearby: "
                    "no more than this many within spawn_radius. Distances in blocks. Written by tools/spren.py.",
        "spawn_chance": 0.15, "spawn_nearby": 3, "spawn_radius": 64, "follow_near": 2.5, "follow_far": 5.0,
        "teleport_distance": 24.0, "fly_speed": 0.09, "glide_speed": 0.14, "glide_wander_speed": 0.05, "hover_side": 1.0, "hover_ahead": 0.9, "hover_height": 1.5, "wander_radius": 6.0,
        "wander_ticks": 60, "deadeye_speed": 0.6, "talk_cooldown": 40, "voice_chance": 0.004})
    write(os.path.join(res, "assets", NS, "spren", "figures.json"), {
        "_comment": "What each kind is drawn as in Roshar; reload with F3+T. figure: wisp, imp, ink, bloom, comet, ember, "
                    "rift, pattern (flat on the blocks) or rig (a creature on legs, data/stormlight_archive/rig/<kind>.json, whose own size counts); give a kind another's by its name. height in blocks (the pattern's "
                    "width); strength: how solid the pattern's lines are, 0 to 1; halo: how bright the light round it is, 1 "
                    "the usual. Written by tools/spren.py.", **FIGURES})
    every = [f"{NS}:{k}" for k in KINDS]
    write(os.path.join(data, "tags", "entity_type", "radiant_spren.json"), {"values": every})
    write(os.path.join(data, "tags", "entity_type", "bead_dwellers.json"), {"values": [f"#{NS}:radiant_spren"]})


def main(res):
    def write(path, obj):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w") as f:
            json.dump(obj, f, indent=2)
            f.write("\n")
    export(res)
    path = os.path.join(res, "assets", NS, "lang", "en_us.json")
    with open(path) as f:
        lang = json.load(f)
    export_data(res, write, lang)
    write(path, dict(sorted(lang.items())))
    for b in SPAWN_BIOMES:
        path = os.path.join(res, "data", NS, "worldgen", "biome", "shadesmar", b + ".json")
        with open(path) as f:
            biome = json.load(f)
        biome["spawners"] = {"ambient": [{"type": t, "weight": w, "minCount": a, "maxCount": c} for t, w, a, c in ambient(b)]}
        write(path, biome)


if __name__ == "__main__":
    main(sys.argv[1])
