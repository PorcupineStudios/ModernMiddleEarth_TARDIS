"""The intelligent spren: rigs and skins of their Shadesmar bodies, the tiles their Roshar forms are drawn with, and
their data (docs/plans/roshar-spren.md says what is canon and what is our guess).

Writes, under the mod's generated resources:
- assets/stormlight_archive/models/entity/spren/<rig>.json: rigs read by client/JsonEntityModel, all 32 pixels tall
- assets/stormlight_archive/textures/entity/spren/*.png: skins (<rig>.png, <rig>_dead.png for a deadeye, <rig>_glow.png
  where cracks shine) and tiles (stars, fog, sheen, light, white)
- data/stormlight_archive/creature/spren.json (sizes and attributes, read at startup), spren/<kind>.json and
  spren/common.json (behaviour, reloadable), the entity tags, spawn egg models and the words

Everything is drawn here, nothing is copied. Run by export_mod_data.py; or alone, which also adds the words to the lang
file and the spawns to Shadesmar's biomes: python3 spren.py <generated resources folder>.
"""
import json
import os
import sys
import zlib

import numpy as np
from PIL import Image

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


CRYSTAL = (214, 238, 236)


def crystal_flecks(n=0.05):
    def d(a, face, w, h, rng):
        hit = rng.random((h, w)) < n
        a[hit, :3] = np.array(CRYSTAL, float) * 0.95
    return d


def cultivationspren(look):
    green = (86, 142, 62)
    string = (112, 168, 82)
    cloth = [(196, 182, 148), (150, 78, 88)][look]
    head = over(vines(string), crystal_flecks(0.03), face_of(CRYSTAL, (70, 112, 52), None, (246, 255, 252)),
                on(("north",), S(6, 7), S(2, 5), CRYSTAL))
    if look == 0:
        torso = over(base(cloth), folds(0.12), on(("north",), S(0, 4), S(3, 4), green), on(SIDES, S(8, 9), S(None), (116, 92, 60)))
    else:       # a havah: buttoned up the side, a long left sleeve
        torso = over(base(cloth), buttons((230, 206, 140), (1,), 1, 2), on(SIDES, S(0, 1), S(None), (230, 206, 140)))
    crystal = over(base(CRYSTAL, 0.12, 0.25), on(SIDES, S(None), S(0, 1), (150, 206, 200)))
    r = person(f"cultivationspren_{look}", head, torso, over(base(cloth), folds(0.12)), crystal, vines(green), vines(green))
    skirt(r, over(base(cloth, 0.08, 0.12), folds(0.14)), 9, 11, hem=(230, 206, 140))
    # cords that hang and curl like hair
    for k, (x, z, n) in enumerate(((-3.2, 2.5, 8), (-1.2, 3.2, 10), (1.0, 3.2, 9), (2.8, 2.4, 7), (-3.6, -0.5, 5), (3.2, -0.6, 6))):
        r.bone(f"strand_{k}", "head", (x, -7.5, z), (6, 0, (-1) ** k * 5))
        r.box(f"strand_{k}", (-0.5, 0, -0.5), (1, n, 1), over(vines(green), crystal_flecks(0.12)))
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
          "inkspren": (inkspren, 2), "reacher": (reacher, 2), "peakspren": (peakspren, 3)}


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
    for name, img in tiles(np.random.default_rng(1173)).items():
        img.save(os.path.join(tex, name + ".png"))


# ---------------------------------------------------------------- data
# size: [width, height] in blocks. shadesmar: a person's size; roshar: the small form. egg: spawn egg colours (in Java).
# width and height in blocks, in Shadesmar (everyone a grown person, two blocks tall) and in Roshar (all under a block)
SIZES = {
    "honorspren": ([0.6, 2.0], [0.35, 0.55]), "highspren": ([0.6, 2.0], [0.35, 0.8]),
    "ashspren": ([0.6, 2.0], [0.5, 0.6]), "cultivationspren": ([0.6, 2.0], [0.4, 0.6]),
    "mistspren": ([0.6, 2.0], [0.5, 0.65]), "cryptic": ([0.6, 2.0], [0.6, 0.15]),
    "inkspren": ([0.6, 2.0], [0.35, 0.65]), "reacher": ([0.6, 2.0], [0.4, 0.5]), "peakspren": ([0.8, 2.0], [0.5, 0.6])}

# what each is drawn as in Roshar (client/spren/SprenLooks): figure, height in blocks, middle, edge and light colours
FIGURES = {
    "honorspren": dict(figure="wisp", height=0.60, core="2E9BE8", rim="C4FAFF", light="3FB4FF"),
    "highspren": dict(figure="rift", height=0.80, core="05060F", rim="E8F0FF", light="5A78E0"),
    "ashspren": dict(figure="imp", height=0.75, core="E6ECFA", rim="FFFFFF", light="9CC4FF"),
    "cultivationspren": dict(figure="sprout", height=0.80, core="2F9E4E", rim="C8FFC0", light="5CE07A"),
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
        "_comment": "What each kind is drawn as in Roshar; reload with F3+T. figure: wisp, imp, ink, sprout, bloom, comet, ember, "
                    "rift, or pattern (flat on the blocks); give a kind another's by its name. height in blocks (the pattern's "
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
