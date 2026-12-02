"""Builds the port's own blocky creature models for procedural rigs (lotr/docs/rig.md).

Each model is boxes on bones in model pixels (Blockbench style: y down, ground at y 24, head towards -z). This script
packs every box's UV net into one texture, paints it (base colour, pixel noise, shaded edges, a few details) and writes:
  lotr/src/main/resources/data/lotr_port/rig/<name>.json            the rig (bones, legs, gait, parts...)
  lotr/src/main/resources/assets/lotr_port/textures/entity/rig/<name>.png

The shapes are our own, made with reference pictures Aaron picked (an elephant, a blocky dragon, a stone giant) for
proportions only; nothing is copied from them. Run: python3 converter/rig_models.py
"""

import json
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "lotr", "src", "main", "resources")
RIG_DIR = os.path.join(ROOT, "data", "lotr_port", "rig")
TEX_DIR = os.path.join(ROOT, "assets", "lotr_port", "textures", "entity", "rig")


# ---------------------------------------------------------------------------------------------------------- painting

def clamp(v):
    return max(0, min(255, int(v)))


def shade(c, f):
    return tuple(clamp(x * f) for x in c[:3]) + (255,)


class Material:
    """How a box's faces are painted."""

    def __init__(self, base, noise=0.12, top=None, bottom=None, pattern=None, edge=0.82):
        self.base = base
        self.noise = noise
        self.top = top or base
        self.bottom = bottom or base
        self.pattern = pattern  # f(img, x, y, w, h, face, rnd)
        self.edge = edge


def speckle(img, x0, y0, w, h, colour, noise, edge, rnd):
    for y in range(h):
        for x in range(w):
            f = 1 + rnd.uniform(-noise, noise)
            if x == 0 or y == 0 or x == w - 1 or y == h - 1:
                f *= edge
            img.putpixel((x0 + x, y0 + y), shade(colour, f))


def wrinkles(img, x0, y0, w, h, face, rnd):
    """Elephant hide: darker horizontal creases."""
    for y in range(1, h - 1):
        if rnd.random() < 0.28:
            x = rnd.randrange(w)
            ln = rnd.randint(2, 5)
            for i in range(ln):
                if 0 <= x + i < w:
                    c = img.getpixel((x0 + x + i, y0 + y))
                    img.putpixel((x0 + x + i, y0 + y), shade(c, 0.78))


def cracks(img, x0, y0, w, h, face, rnd):
    """Stone: dark cracks wandering across, lighter chips."""
    for _ in range(max(1, (w * h) // 40)):
        x, y = rnd.randrange(w), rnd.randrange(h)
        for _ in range(rnd.randint(3, 8)):
            if 0 <= x < w and 0 <= y < h:
                c = img.getpixel((x0 + x, y0 + y))
                img.putpixel((x0 + x, y0 + y), shade(c, 0.6))
            x += rnd.choice((-1, 0, 1))
            y += rnd.choice((0, 1))
    for _ in range((w * h) // 30):
        x, y = rnd.randrange(w), rnd.randrange(h)
        c = img.getpixel((x0 + x, y0 + y))
        img.putpixel((x0 + x, y0 + y), shade(c, 1.18))


def mossy(img, x0, y0, w, h, face, rnd):
    cracks(img, x0, y0, w, h, face, rnd)
    if face == "top":
        for y in range(h):
            for x in range(w):
                if rnd.random() < 0.55:
                    img.putpixel((x0 + x, y0 + y), shade((74, 104, 52), 1 + rnd.uniform(-0.15, 0.15)))


def scales(img, x0, y0, w, h, face, rnd):
    """Dragon scales: offset rows of darker pixels."""
    for y in range(h):
        for x in range(w):
            if (x + (y // 2) * 2) % 4 == 0 and y % 2 == 0:
                c = img.getpixel((x0 + x, y0 + y))
                img.putpixel((x0 + x, y0 + y), shade(c, 0.72))


def planks(img, x0, y0, w, h, face, rnd):
    for y in range(h):
        if y % 4 == 3:
            for x in range(w):
                c = img.getpixel((x0 + x, y0 + y))
                img.putpixel((x0 + x, y0 + y), shade(c, 0.7))


# ---------------------------------------------------------------------------------------------------------- models

class Model:
    def __init__(self, name, scale):
        self.name = name
        self.scale = scale
        self.bones = {}
        self.order = []
        self.boxes = []  # (bone, abs origin, size, material, details)
        self.extra = {}

    def bone(self, name, parent, pivot, rotation=None):
        b = {"pivot": [float(v) for v in pivot]}
        if parent:
            b["parent"] = parent
        if rotation:
            b["rotation"] = [float(v) for v in rotation]
        self.bones[name] = b
        self.order.append(name)
        return name

    def box(self, bone, origin, size, mat, details=None):
        """A box at an absolute origin (model pixels, unrotated) on a bone. mat is a Material (painted on the
        texture) or a block id string (that block's texture tiled at real block size, no texture space)."""
        self.boxes.append((bone, [float(v) for v in origin], [int(v) for v in size], mat, details or {}))

    def mirror_x(self, name):
        return name.replace("_l", "_r") if name.endswith("_l") or "_l_" in name else name

    def build(self):
        # pack UV nets on shelves, biggest first
        nets = []
        for i, (bone, o, s, mat, det) in enumerate(self.boxes):
            if isinstance(mat, str):
                continue
            w, h, d = s
            nets.append((i, 2 * (d + w), d + h))
        nets.sort(key=lambda n: -n[2])
        size = 64
        while True:
            placed = {}
            x = y = row = 0
            ok = True
            for i, nw, nh in nets:
                if nw > size:
                    ok = False
                    break
                if x + nw > size:
                    x = 0
                    y += row
                    row = 0
                if y + nh > size:
                    ok = False
                    break
                placed[i] = (x, y)
                x += nw
                row = max(row, nh)
            if ok:
                break
            size *= 2
        img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        rnd = random.Random(self.name)
        for i, (bone, o, s, mat, det) in enumerate(self.boxes):
            if isinstance(mat, str):
                self.boxes[i] = (bone, o, s, mat, det, None)
                continue
            u, v = placed[i]
            w, h, d = s
            faces = {
                "top": (u + d, v, w, d, mat.top),
                "bottom": (u + d + w, v, w, d, mat.bottom),
                "right": (u, v + d, d, h, mat.base),
                "front": (u + d, v + d, w, h, mat.base),
                "left": (u + d + w, v + d, d, h, mat.base),
                "back": (u + 2 * d + w, v + d, w, h, mat.base),
            }
            for face, (fx, fy, fw, fh, col) in faces.items():
                if fw <= 0 or fh <= 0:
                    continue
                speckle(img, fx, fy, fw, fh, col, mat.noise, mat.edge, rnd)
                if mat.pattern:
                    mat.pattern(img, fx, fy, fw, fh, face, rnd)
                if det.get("paint"):
                    det["paint"](img, fx, fy, fw, fh, face, rnd)
                for (dface, px, py, colour) in det.get("pixels", []):
                    if dface == face and 0 <= px < fw and 0 <= py < fh:
                        img.putpixel((fx + px, fy + py), tuple(colour) + (255,))
            self.boxes[i] = (bone, o, s, mat, det, (u, v))
        bones = {}
        for name in self.order:
            bones[name] = dict(self.bones[name])
            bones[name]["cubes"] = []
        for bone, o, s, mat, det, uv in self.boxes:
            p = self.bones[bone]["pivot"]
            cube = {"origin": [o[k] - p[k] for k in range(3)], "size": s}
            if isinstance(mat, str):
                cube["block"] = mat
            else:
                cube["uv"] = list(uv)
            bones[bone]["cubes"].append(cube)
        rig = {"texture": [size, size], "scale": self.scale}
        rig.update(self.extra)
        rig["bones"] = bones
        return rig, img

    def write(self):
        rig, img = self.build()
        os.makedirs(RIG_DIR, exist_ok=True)
        os.makedirs(TEX_DIR, exist_ok=True)
        with open(os.path.join(RIG_DIR, self.name + ".json"), "w") as f:
            json.dump(rig, f, indent=1)
            f.write("\n")
        img.save(os.path.join(TEX_DIR, self.name + ".png"))
        print(self.name, "bones", len(rig["bones"]), "boxes", len(self.boxes), "texture", rig["texture"])


def eye_pixels(face, xs, y, colour):
    return [(face, x, y, colour) for x in xs]


# ---------------------------------------------------------------------------------------------------------- mumak

def mumak():
    m = Model("mumak", 3.0)
    hide = Material((122, 112, 102), 0.08, top=(132, 121, 110), bottom=(98, 90, 82), pattern=wrinkles)
    dark = Material((96, 88, 80), 0.08, pattern=wrinkles)
    tusk = Material((228, 218, 190), 0.05, edge=0.9)
    foot = Material((70, 64, 58), 0.06)
    wood = Material((112, 74, 42), 0.1, pattern=planks)
    cloth = Material((150, 32, 28), 0.08, edge=0.75)
    gold = Material((206, 160, 54), 0.1)

    m.bone("body", None, [0, 0, 0])
    m.box("body", [-13, -19, -17], [26, 25, 34], hide)              # barrel of the body
    m.box("body", [-10, -23, -15], [20, 4, 14], hide)               # shoulder hump
    m.box("body", [-11, 6, -12], [22, 3, 26], dark)                 # belly
    # war howdah: a tower on a red cloth
    m.box("body", [-14, -20, -11], [28, 2, 22], cloth)
    m.box("body", [-11, -26, -9], [22, 6, 18], wood)
    m.box("body", [-12, -27, -10], [24, 1, 20], gold)
    for x in (-11, 9):
        for z in (-9, 7):
            m.box("body", [x, -38, z], [2, 11, 2], wood)
    m.box("body", [-12, -40, -10], [24, 2, 20], cloth)

    m.bone("head", "body", [0, -8, -17])
    m.box("head", [-9, -17, -30], [18, 18, 13], hide,
          {"pixels": eye_pixels("left", [3, 4], 7, (24, 18, 14)) + eye_pixels("right", [8, 9], 7, (24, 18, 14))})
    m.box("head", [-7, 1, -28], [14, 4, 9], dark)                   # jaw
    for side, sx in (("l", -1), ("r", 1)):
        ear = m.bone("ear_" + side, "head", [9 * sx, -13, -21])
        m.box(ear, [9 if sx > 0 else -11, -16, -22], [2, 16, 12], dark)    # flat against the head side
        # two tusks a side, angled forward and down
        for k, (dx, dy, ang) in enumerate(((7, 0, 35), (5, 3, 20))):
            t = m.bone("tusk_%s%d" % (side, k), "head", [dx * sx, dy, -27], [ang, 0, 0])
            m.box(t, [dx * sx - 1, dy - 1, -27 - 16 + 2 * k], [2, 2, 16 - 2 * k], tusk)
    m.bone("trunk1", "head", [0, -2, -30])
    m.box("trunk1", [-3, -3, -34], [6, 10, 5], hide)
    m.bone("trunk2", "trunk1", [0, 7, -32])
    m.box("trunk2", [-2.5, 7, -34], [5, 9, 4], hide)
    m.bone("trunk3", "trunk2", [0, 16, -32])
    m.box("trunk3", [-2, 16, -33.5], [4, 6, 3], hide)
    m.bone("trunk4", "trunk3", [0, 22, -32])
    m.box("trunk4", [-1.5, 21, -34], [3, 2, 4], dark)

    m.bone("tail1", "body", [0, -14, 17])
    m.box("tail1", [-1, -14, 17], [2, 10, 2], hide)
    m.bone("tail2", "tail1", [0, -4, 18])
    m.box("tail2", [-1.5, -4, 17.5], [3, 6, 3], dark)

    legs = []
    for name, x, z, grp in (("fl", -8, -10, 0), ("fr", 8, -10, 2), ("bl", -8, 11, 3), ("br", 8, 11, 1)):
        up = m.bone("leg_" + name, "body", [x, 3, z])
        lo = m.bone("leg_" + name + "_lower", up, [x, 13, z - 1])
        m.box(up, [x - 4.5, -1, z - 4.5], [9, 14, 9], hide)
        m.box(lo, [x - 4, 13, z - 5], [8, 9, 8], hide)
        m.box(lo, [x - 4.5, 22, z - 5.5], [9, 2, 9], foot)
        legs.append({"upper": up, "lower": lo, "foot": [x, 24, z - 1], "group": grp, "bend": [0, 0, -1]})

    m.extra = {
        "npc_types": ["lotr_port:mumak"],
        "body": "body",
        "look": "head",
        "legs": legs,
        "gait": {"step_distance": 0.75, "step_ticks": 12, "step_height": 0.12, "lead": 6, "reach_up": 0.5,
                 "reach_down": 0.6, "max_tilt": 10, "body_spring": 0.15, "heavy": 1.0, "stomp": 8,
                 "overlap": 0.5},
        "sways": [{"bone": "ear_l", "axis": "y", "amount": 10, "speed": 0.05, "walk": 2},
                  {"bone": "ear_r", "axis": "y", "amount": -10, "speed": 0.05, "walk": 2},
                  {"bone": "trunk1", "axis": "x", "amount": 6, "speed": 0.04, "walk": 2.5},
                  {"bone": "trunk2", "axis": "x", "amount": 8, "speed": 0.04, "phase": 0.8, "walk": 2},
                  {"bone": "trunk3", "axis": "x", "amount": 10, "speed": 0.04, "phase": 1.6, "walk": 2},
                  {"bone": "tail1", "axis": "z", "amount": 8, "speed": 0.07, "walk": 2},
                  {"bone": "body", "axis": "z", "amount": 1.2, "speed": 0.15, "walk": 1.5}],
        "chains": [{"bones": ["trunk1", "trunk2", "trunk3", "trunk4"], "drag": 0.5, "stiffness": 0.1},
                   {"bones": ["tail1", "tail2"], "drag": 0.6, "stiffness": 0.12}],
        "parts": [
            {"name": "head", "bone": "head", "center": [0, -8, -24], "width": 1.1, "height": 1.1, "damage": 1.5},
            {"name": "trunk", "bone": "trunk2", "center": [0, 12, -32], "width": 0.5, "height": 1.0},
            {"name": "front", "bone": "body", "center": [0, -7, -9], "width": 1.6, "height": 1.6, "solid": True},
            {"name": "back", "bone": "body", "center": [0, -7, 9], "width": 1.6, "height": 1.6, "solid": True},
            {"name": "howdah", "bone": "body", "center": [0, -30, 0], "width": 1.4, "height": 1.0},
            {"name": "leg_fl", "bone": "leg_fl_lower", "center": [-8, 17, -11], "width": 0.55, "height": 0.9,
             "damage": 0.75},
            {"name": "leg_fr", "bone": "leg_fr_lower", "center": [8, 17, -11], "width": 0.55, "height": 0.9,
             "damage": 0.75},
            {"name": "leg_bl", "bone": "leg_bl_lower", "center": [-8, 17, 10], "width": 0.55, "height": 0.9,
             "damage": 0.75},
            {"name": "leg_br", "bone": "leg_br_lower", "center": [8, 17, 10], "width": 0.55, "height": 0.9,
             "damage": 0.75},
        ],
    }
    m.write()


# ---------------------------------------------------------------------------------------------------------- stone giant

def stone_giant():
    """A Misty Mountains stone giant (Aaron's film reference, 2026-11-16): tall and gaunt, slab chest, boulder
    shoulders, small head set low and forward, long arms with fists near the knees. Built of real block textures
    (mostly stone) at 4 model pixels a block, so its hide pile (the same boxes crouched, filled into blocks by
    RigVoxels) matches it block for block."""
    m = Model("stone_giant", 4.0)
    S, C, A, M, G = ("minecraft:stone", "minecraft:cobblestone", "minecraft:andesite", "minecraft:mossy_cobblestone",
                     "minecraft:gravel")
    glow = Material((170, 228, 255), 0.04, edge=1.0)

    m.bone("hips", None, [0, 2, 0])
    m.box("hips", [-8, -2, -5], [16, 6, 10], S)
    m.box("hips", [-5, 3, -6], [10, 4, 2], C)                      # slab hanging in front
    m.bone("chest", "hips", [0, -2, 0])
    m.box("chest", [-6, -8, -4], [12, 6, 8], A)                    # gaunt waist
    m.box("chest", [-12, -22, -7], [24, 14, 13], S)                # slab chest
    m.box("chest", [-10, -20, -9], [20, 8, 2], S)                  # breast ledge
    m.box("chest", [-9, -25, -1], [18, 8, 9], M)                   # hunched back, moss on top
    m.box("chest", [-4, -28, 2], [8, 5, 6], A)                     # crag on the back
    m.box("chest", [-12, -11, 1], [6, 4, 6], C)                    # broken ribs at the sides
    m.box("chest", [6, -13, 1], [6, 4, 6], C)
    for side, sx in (("l", -1), ("r", 1)):
        x0 = 9 if sx > 0 else -18
        m.box("chest", [x0, -27, -6], [9, 10, 12], S)              # boulder shoulders, higher than the head
        m.box("chest", [x0 + (2 if sx > 0 else 1), -29, -3], [6, 2, 6], M)

    m.bone("head", "chest", [0, -21, -5])
    m.box("head", [-5, -30, -12], [10, 9, 9], S)
    m.box("head", [-6, -29, -13], [12, 3, 3], C)                   # heavy brow
    m.box("head", [-4, -22, -12], [8, 3, 7], A)                    # jaw
    m.box("head", [-4, -26, -12.5], [2, 1, 1], glow)               # eyes, deep under the brow
    m.box("head", [2, -26, -12.5], [2, 1, 1], glow)

    for side, sx in (("l", -1), ("r", 1)):
        sh = m.bone("arm_" + side, "chest", [14 * sx, -22, 0], [0, 0, 4 * sx])
        m.box(sh, [10 if sx > 0 else -17, -22, -4], [7, 16, 8], S)
        m.box(sh, [11 if sx > 0 else -17, -9, -1], [6, 4, 6], C)    # elbow knob
        fa = m.bone("forearm_" + side, sh, [14 * sx, -6, 0])
        m.box(fa, [10 if sx > 0 else -18, -6, -4], [8, 14, 8], S)
        m.box(fa, [9 if sx > 0 else -19, 8, -5], [10, 7, 10], C)     # fist

    legs = []
    for side, sx, grp in (("l", -1, 0), ("r", 1, 1)):
        up = m.bone("leg_" + side, "hips", [5 * sx, 3, 0])
        lo = m.bone("leg_" + side + "_lower", up, [5 * sx, 13, -1])
        m.box(up, [5 * sx - 4.5, 2, -4.5], [9, 11, 9], S)
        m.box(lo, [5 * sx - 3.5, 13, -4], [7, 8, 7], S)
        m.box(lo, [5 * sx - 3, 11, -6], [6, 4, 3], C)               # knee cap
        m.box(lo, [5 * sx - 4.5, 21, -7], [9, 3, 11], A)            # foot slab
        legs.append({"upper": up, "lower": lo, "foot": [5 * sx, 24, -1], "group": grp, "bend": [0, 0, -1],
                     "spread": 1.0})

    m.extra = {
        "npc_types": ["lotr_port:stone_giant"],
        "body": "hips",
        "look": "head",
        "legs": legs,
        "gait": {"step_distance": 0.5, "step_ticks": 14, "step_height": 0.1, "lead": 5, "reach_up": 0.3,
                 "reach_down": 0.45, "max_tilt": 8, "body_spring": 0.18, "heavy": 1.5, "stomp": 12},
        "sways": [{"bone": "arm_l", "axis": "x", "amount": 3, "speed": 0.05, "walk": 4},
                  {"bone": "arm_r", "axis": "x", "amount": -3, "speed": 0.05, "walk": 4},
                  {"bone": "chest", "axis": "z", "amount": 1.5, "speed": 0.1, "walk": 2.5},
                  {"bone": "chest", "axis": "x", "amount": 1.2, "speed": 0.04, "walk": 1}],
        "parts": [
            {"name": "head", "bone": "head", "center": [0, -25, -8], "width": 0.65, "height": 0.6, "damage": 1.5},
            {"name": "chest", "bone": "chest", "center": [0, -17, 0], "width": 1.6, "height": 1.0, "solid": True},
            {"name": "waist", "bone": "chest", "center": [0, -5, 0], "width": 0.8, "height": 0.5},
            {"name": "arm_l", "bone": "forearm_l", "center": [-14, 5, 0], "width": 0.65, "height": 1.3,
             "damage": 0.6},
            {"name": "arm_r", "bone": "forearm_r", "center": [14, 5, 0], "width": 0.65, "height": 1.3,
             "damage": 0.6},
            {"name": "leg_l", "bone": "leg_l", "center": [-5, 8, 0], "width": 0.6, "height": 0.7, "damage": 0.75},
            {"name": "leg_r", "bone": "leg_r", "center": [5, 8, 0], "width": 0.6, "height": 0.7, "damage": 0.75},
            {"name": "shin_l", "bone": "leg_l_lower", "center": [-5, 18, -1], "width": 0.5, "height": 0.6,
             "damage": 0.75},
            {"name": "shin_r", "bone": "leg_r_lower", "center": [5, 18, -1], "width": 0.5, "height": 0.6,
             "damage": 0.75},
        ],
        # crouched into a boulder: sinks, kneels (IK), folds over its knees, head tucked, arms wrapped round
        "hide": {"block": S, "wake": 6, "settle": 100, "ticks": 40, "drop": 12,
                 "pose": {"chest": [50, 0, 0], "head": [35, 0, 0],
                          "arm_l": [-25, 0, -10], "arm_r": [-25, 0, 10],
                          "forearm_l": [-50, 0, -15], "forearm_r": [-50, 0, 15]}},
    }
    m.write()



# ---------------------------------------------------------------------------------------------------------- goblin king

def blend(c, t, a):
    return tuple(clamp(c[k] * (1 - a) + t[k] * a) for k in range(3)) + (255,)


def flesh(img, x0, y0, w, h, face, rnd):
    """The Goblin King's skin: pale and blotched, boils and warts, loose creases (Aaron's film references)."""
    for _ in range(max(1, (w * h) // 70)):                          # red-purple blotches
        cx, cy, r = rnd.uniform(0, w), rnd.uniform(0, h), rnd.uniform(1.2, 3.4)
        tint = rnd.choice(((150, 72, 84), (128, 82, 112), (168, 98, 92)))
        for y in range(max(0, int(cy - r)), min(h, int(cy + r) + 1)):
            for x in range(max(0, int(cx - r)), min(w, int(cx + r) + 1)):
                d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5 / r
                if d < 1 and rnd.random() < 0.8:
                    img.putpixel((x0 + x, y0 + y), blend(img.getpixel((x0 + x, y0 + y)), tint, 0.32 * (1 - d)))
    for _ in range((w * h) // 40):                                  # boils: a light top, a shadow under
        x, y = rnd.randrange(w), rnd.randrange(h)
        img.putpixel((x0 + x, y0 + y), blend(img.getpixel((x0 + x, y0 + y)), (238, 196, 184), 0.6))
        if y + 1 < h:
            img.putpixel((x0 + x, y0 + y + 1), shade(img.getpixel((x0 + x, y0 + y + 1)), 0.78))
    if face not in ("top", "bottom"):                               # creases of loose skin
        for y in range(2, h - 1, 4):
            if rnd.random() < 0.5:
                x = rnd.randrange(w)
                for i in range(rnd.randint(2, 5)):
                    if 0 <= x + i < w:
                        img.putpixel((x0 + x + i, y0 + y), shade(img.getpixel((x0 + x + i, y0 + y)), 0.82))


def warts(img, x0, y0, w, h, face, rnd):
    """The goitre: flesh, more boils, deep sagging folds."""
    flesh(img, x0, y0, w, h, face, rnd)
    if face in ("front", "left", "right"):
        for y in range(3, h, 3):
            for x in range(w):
                if rnd.random() < 0.7:
                    img.putpixel((x0 + x, y0 + y), shade(img.getpixel((x0 + x, y0 + y)), 0.8))
        for _ in range((w * h) // 12):
            x, y = rnd.randrange(w), rnd.randrange(h)
            img.putpixel((x0 + x, y0 + y), blend(img.getpixel((x0 + x, y0 + y)), (176, 92, 96), 0.55))


def strands(img, x0, y0, w, h, face, rnd):
    """Lank grey-white hair: vertical streaks."""
    for x in range(w):
        f = rnd.choice((0.78, 0.9, 1.0, 1.08))
        for y in range(h):
            img.putpixel((x0 + x, y0 + y), shade(img.getpixel((x0 + x, y0 + y)), f))


def bone_grain(img, x0, y0, w, h, face, rnd):
    """Crown spikes and the staff's horns: ivory darkening towards the tip (the top of the box)."""
    for y in range(h):
        f = 0.72 + 0.28 * (y + 1) / h
        for x in range(w):
            img.putpixel((x0 + x, y0 + y), shade(img.getpixel((x0 + x, y0 + y)), f))


def lashing(img, x0, y0, w, h, face, rnd):
    """The crown's band: rope wound round, diagonal turns."""
    for y in range(h):
        for x in range(w):
            if (x + y) % 3 == 0:
                img.putpixel((x0 + x, y0 + y), shade(img.getpixel((x0 + x, y0 + y)), 0.7))


def king_face(img, x0, y0, w, h, face, rnd):
    """The Goblin King's face on the head's front (14 x 13): sunken eye sockets, small amber eyes, a wide mouth with
    snaggle teeth over the goitre, wrinkles."""
    if face != "front":
        return
    sock = (112, 70, 84)
    for ex in (2, 9):
        for x in range(ex - 1, ex + 4):                             # sunk under the brow (rows 4-5)
            for y in (6, 7, 8):
                if 0 <= x < w:
                    img.putpixel((x0 + x, y0 + y), blend(img.getpixel((x0 + x, y0 + y)), sock, 0.5))
        for x in range(ex, ex + 3):                                 # small yellowed eyes, an amber iris
            img.putpixel((x0 + x, y0 + 6), (226, 206, 150, 255))
        ix = ex + 1
        img.putpixel((x0 + ix, y0 + 6), (222, 148, 34, 255))
        img.putpixel((x0 + ix, y0 + 7), (30, 16, 12, 255))
    for x in range(3, 11):                                          # the mouth
        img.putpixel((x0 + x, y0 + 10), (62, 26, 28, 255))
        img.putpixel((x0 + x, y0 + 11), (132, 72, 74, 255))
    for x in (4, 7, 9):                                             # snaggle teeth
        img.putpixel((x0 + x, y0 + 10), (226, 208, 158, 255))
    img.putpixel((x0 + 5, y0 + 9), (226, 208, 158, 255))
    for (x, y) in ((1, 9), (2, 9), (12, 9), (11, 9), (1, 2), (6, 1), (7, 1), (5, 2), (12, 3)):   # wrinkles
        img.putpixel((x0 + x, y0 + y), shade(img.getpixel((x0 + x, y0 + y)), 0.72))


def belly_paint(img, x0, y0, w, h, face, rnd):
    """A navel and the fold under the chest on the belly's front."""
    if face != "front":
        return
    cx = w // 2
    for (x, y, f) in ((cx, h - 7, 0.45), (cx - 1, h - 7, 0.7), (cx, h - 6, 0.6)):
        img.putpixel((x0 + x, y0 + y), shade(img.getpixel((x0 + x, y0 + y)), f))
    for x in range(2, w - 2):
        img.putpixel((x0 + x, y0 + 1), shade(img.getpixel((x0 + x, y0 + 1)), 0.75))


def skull_face(img, x0, y0, w, h, face, rnd):
    """The staff's skull: eye holes and a nose hole."""
    if face != "front":
        return
    for (x, y) in ((1, 2), (4, 2), (1, 3), (4, 3), (2, 5), (3, 5)):
        if x < w and y < h:
            img.putpixel((x0 + x, y0 + y), (34, 26, 22, 255))


def goblin_king():
    """The Great Goblin, king of Goblin Town (Aaron 2026-12-02, film references: huge, pale and bloated, a goitre hanging
    from the chin, a crown of bone spikes lashed with rope, lank grey hair, a staff topped with a horned skull). About
    4.7 blocks to the top of his head standing. Mostly sits on his throne: the rig's seat pose (RigDef.Seat) settles him
    onto it, knees out, a hand on his knee and the staff upright; getting up he leans forward first."""
    m = Model("goblin_king", 1.1)
    skin = Material((214, 182, 168), 0.07, top=(222, 192, 178), bottom=(182, 150, 140), pattern=flesh, edge=0.86)
    goitre = Material((200, 160, 150), 0.08, pattern=warts, edge=0.8)
    hair = Material((196, 192, 180), 0.06, pattern=strands, edge=0.9)
    ivory = Material((222, 206, 168), 0.05, pattern=bone_grain, edge=0.88)
    tip = Material((176, 154, 118), 0.05, edge=0.9)
    rope = Material((150, 118, 80), 0.08, pattern=lashing, edge=0.85)
    leather = Material((84, 60, 42), 0.1, edge=0.75)
    wood = Material((74, 54, 38), 0.1, pattern=planks, edge=0.8)
    skull = Material((198, 182, 146), 0.07, edge=0.85)
    horn = Material((70, 56, 46), 0.08, pattern=bone_grain, edge=0.8)
    fur = Material((54, 46, 40), 0.14, pattern=strands, edge=0.8)
    nail = Material((120, 104, 82), 0.05)
    sole = Material((150, 120, 110), 0.06, pattern=flesh)

    m.bone("hips", None, [0, 4, 0])
    m.box("hips", [-12, -2, -9], [24, 10, 18], skin)
    m.box("hips", [-6, 5, -14], [12, 9, 1], leather)                 # loincloth, front and back
    m.box("hips", [-7, 4, 9], [14, 8, 1], leather)
    m.box("hips", [-12.5, -1, -9.5], [25, 2, 19], rope)             # the belt under the belly

    m.bone("belly", "hips", [0, -4, -6])
    m.box("belly", [-14, -16, -15], [28, 19, 18], skin, {"paint": belly_paint})
    m.box("belly", [-12, 3, -13], [24, 4, 13], skin)               # hanging over the belt
    m.box("belly", [-15, -12, -13], [30, 11, 14], skin)            # rounder at the middle

    m.bone("chest", "hips", [0, -14, 0])
    m.box("chest", [-15, -29, -9], [30, 16, 18], skin)
    m.box("chest", [-12.5, -24, -12], [10, 8, 3], skin)             # sagging breasts
    m.box("chest", [2.5, -24, -12], [10, 8, 3], skin)
    m.box("chest", [-12, -34, -7], [24, 6, 15], skin)               # the hunch
    m.box("chest", [-20, -32, -7], [8, 9, 14], skin)                # shoulders above the head's base
    m.box("chest", [12, -32, -7], [8, 9, 14], skin)
    m.box("chest", [-13, -20, 8], [26, 6, 3], skin)                 # rolls of back fat
    for (x, y, z) in ((-9, -31, -8), (6, -33, -6), (-17, -29, -8), (15, -27, -8), (-5, -19, -10), (9, -14, -10)):
        m.box("chest", [x, y, z], [1, 1, 1], goitre)                # boils that stand out

    m.bone("head", "chest", [0, -31, -7])
    m.box("head", [-7, -44, -19], [14, 13, 12], skin, {"paint": king_face})
    m.box("head", [-7.5, -40, -20], [15, 2, 2], skin)               # heavy brow
    m.box("head", [-1.5, -38, -21.5], [3, 4, 3], skin,
          {"pixels": [("bottom", 0, 0, (70, 36, 36)), ("bottom", 2, 0, (70, 36, 36))]})   # bulbous nose
    m.box("head", [-8, -36, -18], [16, 5, 8], skin)                 # jowls
    m.box("head", [-6, -32, -20], [12, 2, 4], skin)                 # the lower lip
    m.bone("wattle", "head", [0, -31, -13])
    m.box("wattle", [-6.5, -31, -20], [13, 11, 11], goitre)          # the goitre
    m.box("wattle", [-4.5, -20, -18.5], [9, 3, 8], goitre)
    for (x, y, z) in ((-5, -28, -21), (3, -25, -21), (-2, -22, -21), (5, -29, -21), (-7, -24, -15), (6, -23, -16)):
        m.box("wattle", [x, y, z], [1, 1, 1], goitre)
    for side, sx in (("l", -1), ("r", 1)):
        ear = m.bone("ear_" + side, "head", [7 * sx, -37, -12])
        m.box(ear, [7 if sx > 0 else -12, -38, -12.5], [5, 4, 1], skin)
        m.box(ear, [12 if sx > 0 else -15, -40, -12.5], [3, 3, 1], skin)
    m.bone("hair", "head", [0, -42, -8])
    m.box("hair", [-7.5, -43, -7.5], [15, 19, 1], hair)              # down the back to the shoulders
    m.box("hair", [-8.5, -42, -10], [1, 17, 3], hair)
    m.box("hair", [7.5, -42, -10], [1, 17, 3], hair)
    m.box("hair", [-6.5, -26, -7], [13, 5, 1], hair)                # the ends, lying on the hunch
    m.bone("crown", "head", [0, -44, -13])
    m.box("crown", [-7.5, -45, -19.5], [15, 2, 13], rope)
    for i, (x, z, h) in enumerate(((-6, -18, 7), (-2.5, -19, 10), (1.5, -19, 9), (5.5, -18, 8), (-7, -11, 6),
                                   (7, -12, 6))):
        lean_out = (-14 if x < 0 else 14) * min(1, abs(x) / 6)
        sp = m.bone("crown_spike%d" % i, "crown", [x, -44, z], [10 if z < -15 else -6, 0, lean_out])
        base = (h * 3 + 4) // 5
        m.box(sp, [x - 1, -44 - base, z - 1], [2, base, 2], ivory)
        m.box(sp, [x - 0.5, -44 - h, z - 0.5], [1, h - base, 1], tip)

    for side, sx in (("l", -1), ("r", 1)):
        arm = m.bone("arm_" + side, "chest", [16 * sx, -28, -1], [0, 0, -8 * sx])
        m.box(arm, [14 if sx > 0 else -23, -30, -6], [9, 17, 10], skin)
        fa = m.bone("forearm_" + side, arm, [18.5 * sx, -14, -1])
        m.box(fa, [14.5 if sx > 0 else -22.5, -14, -5.5], [8, 13, 9], skin)
        m.box(fa, [14 if sx > 0 else -23, -1, -6.5], [9, 6, 10], skin)                 # hand
        m.box(fa, [14 if sx > 0 else -23, 4, -7.5], [9, 1, 1], nail)
    st = m.bone("staff", "forearm_r", [18.5, 2, -1.5], [0, 0, 8])
    m.box(st, [17.5, -38, -2.5], [2, 62, 2], wood)
    m.box(st, [15.5, -46, -5.5], [6, 7, 7], skull, {"paint": skull_face})
    m.box(st, [16.5, -39, -6.5], [4, 2, 4], skull)
    m.box(st, [13.5, -46, -3], [3, 2, 2], horn)
    m.box(st, [20.5, -46, -3], [3, 2, 2], horn)
    m.box(st, [12.5, -45, -3], [1, 4, 2], horn)
    m.box(st, [23.5, -45, -3], [1, 4, 2], horn)
    m.box(st, [17, -51, -2.5], [1, 6, 1], horn)
    m.box(st, [19, -51, -2.5], [1, 6, 1], horn)
    m.box(st, [16.5, -37, -3.5], [4, 4, 3], fur)

    legs = []
    for side, sx, grp in (("l", -1, 0), ("r", 1, 1)):
        x = 7 * sx
        up = m.bone("leg_" + side, "hips", [x, 4, 0])
        lo = m.bone("leg_" + side + "_lower", up, [x, 14, -0.5])
        m.box(up, [x - 6, 1, -6], [12, 12, 12], skin)
        m.box(lo, [x - 4.5, 13, -4.5], [9, 9, 9], skin)
        m.box(lo, [x - 5, 22, -8], [10, 2, 12], sole)
        m.box(lo, [x - 4.5, 23, -9], [9, 1, 1], nail)
        legs.append({"upper": up, "lower": lo, "foot": [x, 24, -0.5], "group": grp, "bend": [0, 0, -1],
                     "spread": 1.0})

    m.extra = {
        "npc_types": ["lotr_port:great_goblin"],
        "body": "hips",
        "look": "head",
        "legs": legs,
        # a slow, heavy waddle: short steps, the body rolling side to side
        "gait": {"step_distance": 0.5, "step_ticks": 13, "step_height": 0.12, "lead": 5, "reach_up": 0.6,
                 "reach_down": 0.7, "max_tilt": 8, "body_spring": 0.2, "heavy": 0.45, "stomp": 0},
        "sways": [{"bone": "chest", "axis": "x", "amount": 1.4, "speed": 0.06, "walk": 1},      # breathing
                  {"bone": "belly", "axis": "x", "amount": 1.0, "speed": 0.06, "phase": 0.4, "walk": 3},
                  {"bone": "hips", "axis": "z", "amount": 0.5, "speed": 0.22, "walk": 8},       # the waddle
                  {"bone": "chest", "axis": "z", "amount": 0.4, "speed": 0.22, "phase": 3.4, "walk": 6},
                  {"bone": "wattle", "axis": "x", "amount": 1.2, "speed": 0.13, "walk": 5},
                  {"bone": "wattle", "axis": "z", "amount": 0.6, "speed": 0.22, "phase": 1.0, "walk": 6},
                  {"bone": "arm_l", "axis": "x", "amount": 1.2, "speed": 0.11, "walk": 9},
                  {"bone": "arm_r", "axis": "x", "amount": -0.6, "speed": 0.11, "walk": 7},
                  {"bone": "hair", "axis": "x", "amount": 2, "speed": 0.05, "walk": 2.5},
                  {"bone": "ear_l", "axis": "y", "amount": 3, "speed": 0.031, "walk": 1},
                  {"bone": "ear_r", "axis": "y", "amount": -3, "speed": 0.027, "walk": 1}],
        "parts": [
            {"name": "head", "bone": "head", "center": [0, -37, -13], "width": 0.95, "height": 0.95, "damage": 1.5},
            {"name": "goitre", "bone": "wattle", "center": [0, -25, -15], "width": 0.8, "height": 0.7,
             "damage": 1.2},
            {"name": "chest", "bone": "chest", "center": [0, -24, 0], "width": 2.0, "height": 1.2},
            {"name": "belly", "bone": "belly", "center": [0, -6, -6], "width": 1.9, "height": 1.4},
            {"name": "arm_l", "bone": "forearm_l", "center": [-18.5, -4, -1], "width": 0.7, "height": 1.2,
             "damage": 0.7},
            {"name": "arm_r", "bone": "forearm_r", "center": [18.5, -4, -1], "width": 0.7, "height": 1.2,
             "damage": 0.7},
            {"name": "leg_l", "bone": "leg_l", "center": [-7, 8, 0], "width": 0.85, "height": 0.9, "damage": 0.8},
            {"name": "leg_r", "bone": "leg_r", "center": [7, 8, 0], "width": 0.85, "height": 0.9, "damage": 0.8},
            {"name": "shin_l", "bone": "leg_l_lower", "center": [-7, 19, -1], "width": 0.7, "height": 0.75,
             "damage": 0.8},
            {"name": "shin_r", "bone": "leg_r_lower", "center": [7, 19, -1], "width": 0.7, "height": 0.75,
             "damage": 0.8},
        ],
        # on the throne: the hips sink onto the seat, his feet go forward and down off its front, knees apart; he
        # leans back, a hand on his knee, the staff held upright. Getting up and sitting down he leans forward over
        # his knees half way (rise), as a heavy body does.
        "seat": {"ticks": 50, "drop": 16, "feet": [3, 0, -14.5], "reach": 1.0,
                 "pose": {"hips": [-6, 0, 0], "chest": [-4, 0, 0], "head": [8, 0, 0],
                          "arm_l": [-36, 0, -4], "forearm_l": [-34, 0, 0],
                          "arm_r": [-22, 0, 6], "forearm_r": [-48, 0, 0], "staff": [80, 0, -6]},
                 "rise": {"hips": [26, 0, 0], "chest": [10, 0, 0], "head": [-26, 0, 0],
                          "arm_l": [-18, 0, 0], "forearm_l": [-16, 0, 0], "arm_r": [-8, 0, 0],
                          "staff": [16, 0, 0]}},
    }
    m.write()


# ---------------------------------------------------------------------------------------------------------- dragon

def dragon():
    m = Model("dragon", 3.0)
    red = Material((150, 34, 38), 0.1, top=(166, 40, 42), bottom=(120, 28, 30), pattern=scales)
    belly = Material((222, 196, 150), 0.08, pattern=planks)
    wing = Material((112, 22, 30), 0.1, pattern=scales, edge=0.7)
    bone_white = Material((236, 232, 220), 0.05, edge=0.9)
    claw = Material((40, 34, 34), 0.05)
    eye = (246, 214, 40)

    m.bone("body", None, [0, 4, 0])
    m.box("body", [-8, -6, -12], [16, 13, 26], red)
    m.box("body", [-6, 7, -10], [12, 2, 22], belly)
    for z in (-10, -4, 2, 8):
        m.box("body", [-1, -8, z], [2, 2, 2], bone_white)          # back spikes
    # neck: three segments rising forward
    prev = "body"
    pivots = [[0, -2, -12], [0, -6, -18], [0, -10, -24]]
    for i, p in enumerate(pivots):
        n = m.bone("neck%d" % (i + 1), prev, p)
        m.box(n, [-4 + i * 0.5, p[1] - 4, p[2] - 7], [8 - i, 8 - i, 7], red)
        m.box(n, [-1, p[1] - 6, p[2] - 5], [2, 2, 2], bone_white)
        prev = n
    m.bone("head", prev, [0, -12, -31])
    m.box("head", [-5, -17, -40], [10, 8, 10], red,
          {"pixels": [("right", 2, 2, eye), ("right", 3, 2, eye), ("left", 6, 2, eye), ("left", 7, 2, eye)]})
    m.box("head", [-4, -14, -48], [8, 5, 8], red)                   # snout
    for sx in (-1, 1):
        h = m.bone("horn_%s" % ("l" if sx < 0 else "r"), "head", [4 * sx, -17, -33], [-25, 0, 0])
        m.box(h, [4 * sx - 1, -18, -33], [2, 2, 9], bone_white)
    m.bone("jaw", "head", [0, -10, -38])
    m.box("jaw", [-4, -10, -48], [8, 3, 10], red)
    for x in (-3, 2):
        m.box("jaw", [x, -11, -47], [1, 1, 1], bone_white)

    # tail: four segments tapering back
    prev = "body"
    z = 14
    for i in range(4):
        t = m.bone("tail%d" % (i + 1), prev, [0, -1 + i * 1.5, z])
        w = 8 - 2 * i
        m.box(t, [-w / 2, -1 + i * 1.5 - w / 2 + 1, z], [w, w - 1, 8], red)
        m.box(t, [-1, -1 + i * 1.5 - w / 2 - 1, z + 2], [2, 2, 2], bone_white)
        prev = t
        z += 8

    # folded wings along the back: arm bone at the shoulder, membrane on it
    for side, sx in (("l", -1), ("r", 1)):
        a = m.bone("wing_" + side, "body", [7 * sx, -5, -8], [0, 0, 25 * -sx])
        m.box(a, [7 * sx - 1.5 if sx > 0 else -8.5, -6, -8], [3, 3, 20], red)
        m.box(a, [7 * sx - 0.5 if sx > 0 else -7.5, -3, -6], [1, 8, 20], wing)
        f = m.bone("wing_tip_" + side, a, [7 * sx, -5, 12])
        m.box(f, [7 * sx - 1 if sx > 0 else -8, -5, 12], [2, 2, 12], red)
        m.box(f, [7 * sx - 0.5 if sx > 0 else -7.5, -3, 12], [1, 6, 12], wing)

    legs = []
    spec = (("fl", -6, -8, 0, 4), ("fr", 6, -8, 1, 4), ("bl", -6, 9, 1, 3), ("br", 6, 9, 0, 3))
    for name, x, z, grp, thick in spec:
        up = m.bone("leg_" + name, "body", [x, 5, z])
        lo = m.bone("leg_" + name + "_lower", up, [x, 14, z + (2 if name[0] == "b" else -1)])
        kz = z + (2 if name[0] == "b" else -1)
        m.box(up, [x - thick / 2 - 1, 3, z - 3], [thick + 2, 12, 6], red)
        m.box(lo, [x - thick / 2, 14, kz - 2], [thick, 9, 4], red)
        m.box(lo, [x - thick / 2 - 0.5, 22, kz - 4], [thick + 1, 2, 6], claw)
        legs.append({"upper": up, "lower": lo, "foot": [x, 24, kz], "group": grp,
                     "bend": [0, 0, 1 if name[0] == "b" else -1]})

    m.extra = {
        "npc_types": ["lotr_port:dragon"],
        "body": "body",
        "look": "head",
        "legs": legs,
        "gait": {"step_distance": 0.6, "step_ticks": 7, "step_height": 0.18, "lead": 4, "reach_up": 0.5,
                 "reach_down": 0.7, "max_tilt": 18, "body_spring": 0.25, "heavy": 0.7, "stomp": 6},
        "sways": [{"bone": "neck1", "axis": "x", "amount": 3, "speed": 0.05, "walk": 1.5},
                  {"bone": "neck2", "axis": "x", "amount": 3, "speed": 0.05, "phase": 0.6, "walk": 1.5},
                  {"bone": "jaw", "axis": "x", "amount": 4, "speed": 0.03, "walk": 1},
                  {"bone": "tail1", "axis": "y", "amount": 6, "speed": 0.06, "walk": 2},
                  {"bone": "tail3", "axis": "y", "amount": 8, "speed": 0.06, "phase": 1.2, "walk": 2},
                  {"bone": "wing_l", "axis": "z", "amount": 2, "speed": 0.04, "walk": 1},
                  {"bone": "wing_r", "axis": "z", "amount": -2, "speed": 0.04, "walk": 1}],
        "chains": [{"bones": ["neck1", "neck2", "neck3"], "drag": 0.35, "stiffness": 0.12},
                   {"bones": ["tail1", "tail2", "tail3", "tail4"], "drag": 0.7, "stiffness": 0.08}],
        "parts": [
            {"name": "head", "bone": "head", "center": [0, -14, -42], "width": 0.8, "height": 0.6, "damage": 1.5},
            {"name": "neck", "bone": "neck2", "center": [0, -6, -21], "width": 0.6, "height": 0.6},
            {"name": "body", "bone": "body", "center": [0, 0, 0], "width": 1.4, "height": 1.0, "solid": True},
            {"name": "tail", "bone": "tail2", "center": [0, 1, 26], "width": 0.6, "height": 0.5, "damage": 0.75},
            {"name": "tail_tip", "bone": "tail4", "center": [0, 3, 42], "width": 0.4, "height": 0.4,
             "damage": 0.5},
        ],
    }
    m.write()


if __name__ == "__main__":
    mumak()
    stone_giant()
    dragon()
    goblin_king()
