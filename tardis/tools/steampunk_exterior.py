"""
The steampunk exterior (Kayla 2026-12-17: "can you make a steampunk exterior"): an exterior for The Cyberman Mod's
TARDIS, as their data (data/tardis_rb/cybermanmod/tardis_exterior/steampunk.json) with a GeckoLib model, door animations
and textures. All our own art: a riveted copper and dark-iron cabin on an iron plinth, brass-ringed portholes, a glowing
vacuum-tube sign over the doors, a pressure gauge, valve wheel and steam pipe, a stepped roof with a cog-ringed lamp and
a chimney. Everything with depth is a cube (rings stand proud, glass sits back), so no detail is only painted on.

Sizes are in pixels, 16 to a block, model space as their exteriors use it: the doors face -Z, the block's middle is x=z=0.
The door is the same size outside and in (15 x 30), so the Immersive Portals view through it isn't scaled.

Writes (run from the repo root): python3 tardis/tools/steampunk_exterior.py
  assets/tardis_rb/geo/tardis/steampunk_exterior.geo.json, steampunk_interior_doors.geo.json
  assets/tardis_rb/animations/tardis/steampunk.animation.json
  assets/tardis_rb/textures/tardis/steampunk.png, steampunk_emissive.png (one sheet for both models)
  data/tardis_rb/cybermanmod/tardis_exterior/steampunk.json
"""
import json
import math
import os
import random

from PIL import Image

ASSETS = "tardis/src/main/resources/assets/tardis_rb"
DATA = "tardis/src/main/resources/data/tardis_rb/cybermanmod/tardis_exterior"
NAME = "steampunk"
SHEET = 256

# ---------------------------------------------------------------------------------------------------------------- art
# Palettes, dark to light. Close in value to Create's brass, copper and andesite so the box sits with Create builds.
IRON = [(30, 31, 35), (40, 42, 47), (52, 54, 60), (66, 68, 74), (84, 86, 92)]
BRASS = [(92, 64, 30), (138, 100, 46), (176, 134, 64), (206, 166, 88), (232, 202, 130)]
COPPER = [(86, 42, 28), (124, 62, 38), (158, 84, 50), (186, 110, 68), (212, 146, 98)]
PATINA = [(52, 98, 86), (70, 128, 110), (96, 154, 132)]
GLASS = [(70, 34, 8), (120, 62, 14), (176, 102, 26), (226, 152, 52), (255, 210, 120)]
WOOD = [(38, 24, 18), (56, 36, 25), (76, 50, 34), (98, 66, 44), (122, 86, 58)]
DIAL = [(196, 184, 150), (222, 212, 180), (238, 230, 204)]


def pick(pal, t):
    """A colour from a palette at 0..1, blended between steps."""
    t = max(0.0, min(1.0, t)) * (len(pal) - 1)
    i = min(int(t), len(pal) - 2)
    f = t - i
    a, b = pal[i], pal[i + 1]
    return tuple(int(a[k] + (b[k] - a[k]) * f) for k in range(3))


class Face:
    """One face's texels: w x h, v=0 at the top. side is north/south/east/west/up/down."""

    def __init__(self, w, h, side, seed):
        self.w, self.h, self.side = w, h, side
        self.px = [[(0, 0, 0, 0)] * w for _ in range(h)]
        self.glow = [[(0, 0, 0, 0)] * w for _ in range(h)]
        self.rng = random.Random(seed)

    def set(self, u, v, c, glow=None):
        if 0 <= u < self.w and 0 <= v < self.h:
            self.px[v][u] = c + (255,) if len(c) == 3 else c
            if glow:
                self.glow[v][u] = glow + (255,)


def shade(side):
    """Top faces a little lighter: the model is lit by the game too, so this is only a nudge."""
    return {"up": 0.08, "down": -0.1}.get(side, 0.0)


def metal(f, pal, base, grain, streak="h"):
    """Brushed metal: value noise plus streaks along one direction, edges a touch darker (worn into)."""
    streaks = [f.rng.uniform(-grain, grain) for _ in range(max(f.w, f.h))]
    for v in range(f.h):
        for u in range(f.w):
            t = base + shade(f.side) + f.rng.uniform(-grain, grain) * 0.6
            t += streaks[v if streak == "h" else u]
            if u == 0 or v == f.h - 1:
                t -= 0.08
            if v == 0 and f.side not in ("up", "down"):
                t += 0.1  # a light catch on the top edge
            f.set(u, v, pick(pal, t))


def rivets(f, pal, step=3, inset=1, light=0.95, dark=0.15, patina=False):
    """Rivets round the border, one lit texel with its shadow below; on copper some weep a patina streak."""
    if f.w < 4 or f.h < 4:
        return
    spots = set()
    for u in range(inset, f.w - inset, step):
        spots.add((u, inset))
        spots.add((u, f.h - 1 - inset))
    for v in range(inset, f.h - inset, step):
        spots.add((inset, v))
        spots.add((f.w - 1 - inset, v))
    for u, v in sorted(spots):
        f.set(u, v, pick(pal, light))
        f.set(u, v + 1, pick(pal, dark))
        if patina and f.rng.random() < 0.35:
            for k in range(2, 2 + f.rng.randint(1, 4)):
                if v + k < f.h:
                    f.set(u, v + k, pick(PATINA, f.rng.uniform(0.0, 0.6)))


def seams(f, pal, every, vertical=True):
    """Plate seams: a dark line with a lit edge beside it."""
    if vertical:
        for u in range(every, f.w - 1, every):
            for v in range(f.h):
                f.set(u, v, pick(pal, 0.05))
                f.set(u + 1, v, pick(pal, 0.75))
    else:
        for v in range(every, f.h - 1, every):
            for u in range(f.w):
                f.set(u, v, pick(pal, 0.05))
                f.set(u, v + 1, pick(pal, 0.75))


def paint(kind, f):
    big = f.w >= 6 and f.h >= 6
    if kind == "iron":
        metal(f, IRON, 0.45, 0.07)
        if big:
            rivets(f, IRON, step=4, light=1.0, dark=0.0)
    elif kind == "iron_plain":
        metal(f, IRON, 0.42, 0.06)
    elif kind == "brass":
        metal(f, BRASS, 0.55, 0.08)
    elif kind == "brass_riveted":
        metal(f, BRASS, 0.5, 0.08)
        rivets(f, BRASS, step=3, light=1.0, dark=0.1)
    elif kind == "copper":
        # copper sheet in plates a little over half a block tall, each plate its own tone; rivets along the seams,
        # some weeping a thin patina streak (no loose specks: they read as noise from a few blocks away)
        metal(f, COPPER, 0.5, 0.05, streak="v")
        side = f.side not in ("up", "down")
        plate = 10
        if side:
            tones = [f.rng.uniform(-0.06, 0.06) for _ in range(f.h // plate + 1)]
            for v in range(f.h):
                for u in range(f.w):
                    r, g, b = f.px[v][u][:3]
                    k = 1 + tones[v // plate]
                    f.set(u, v, (min(255, int(r * k)), min(255, int(g * k)), min(255, int(b * k))))
            if f.h > 12:
                seams(f, COPPER, plate, vertical=False)
        if big and side:
            rows = [1, f.h - 2] + [v + 2 for v in range(plate, f.h - 3, plate)]
            for v in rows:
                for u in range(2, f.w - 2, 4):
                    f.set(u, v, pick(COPPER, 1.0))
                    f.set(u, v + 1, pick(COPPER, 0.05))
                    if f.rng.random() < 0.25:
                        for k in range(2, 2 + f.rng.randint(2, 5)):
                            if v + k < f.h:
                                f.set(u, v + k, pick(PATINA, 0.25 + 0.1 * k / 5))
    elif kind == "door":
        # a door leaf: dark oak planks, upright, in a brass edge; an iron rail across the middle
        planks = [f.rng.uniform(0.35, 0.6) for _ in range(f.w // 2 + 2)]
        for v in range(f.h):
            for u in range(f.w):
                t = planks[u // 2] + f.rng.uniform(-0.05, 0.05)
                if (v + 3 * (u // 2)) % 9 == 0:
                    t -= 0.12  # grain
                if u % 2 == 0 and f.side in ("north", "south"):
                    t -= 0.18  # the gap between planks
                f.set(u, v, pick(WOOD, t))
        if f.side in ("north", "south") and big:
            for v in range(f.h):
                for u in range(f.w):
                    if u == 0 or u == f.w - 1 or v == 0 or v == f.h - 1:
                        f.set(u, v, pick(BRASS, 0.5 + f.rng.uniform(-0.05, 0.05)))
            mid = f.h // 2
            for u in range(1, f.w - 1):
                f.set(u, mid, pick(IRON, 0.45))
                f.set(u, mid + 1, pick(IRON, 0.2))
                if u % 3 == 1:
                    f.set(u, mid, pick(IRON, 1.0))
    elif kind == "glass":
        cx, cy = (f.w - 1) / 2, (f.h - 1) / 2
        r = max(1.0, min(f.w, f.h) / 2)
        for v in range(f.h):
            for u in range(f.w):
                d = math.hypot(u - cx, v - cy) / r
                t = 0.9 - 0.45 * d + f.rng.uniform(-0.04, 0.04)
                c = pick(GLASS, t)
                f.set(u, v, c, glow=pick(GLASS, t + 0.05))
        # a glint up and to the left
        if f.w >= 4 and f.h >= 4:
            f.set(1, 1, (255, 236, 190), glow=(255, 236, 190))
            f.set(2, 1, (255, 224, 160), glow=(255, 224, 160))
    elif kind == "tube":
        # the vacuum tube: a glowing filament line along the middle, the glass darker at the edges
        for v in range(f.h):
            for u in range(f.w):
                edge = abs(v - (f.h - 1) / 2) / max(1, f.h / 2)
                t = 0.95 - 0.55 * edge + f.rng.uniform(-0.03, 0.03)
                if f.side in ("up", "down"):
                    t = 0.55 + f.rng.uniform(-0.05, 0.05)
                f.set(u, v, pick(GLASS, t), glow=pick(GLASS, t + 0.05))
        if f.side in ("north", "south") and f.h >= 3:
            for u in range(1, f.w - 1):
                if (u // 2) % 2 == 0:
                    f.set(u, f.h // 2, (255, 246, 214), glow=(255, 246, 214))
    elif kind == "dial":
        metal(f, BRASS, 0.5, 0.05)
        if f.side == "north" and f.w >= 5:
            cx, cy = (f.w - 1) / 2, (f.h - 1) / 2
            for v in range(f.h):
                for u in range(f.w):
                    d = math.hypot(u - cx, v - cy)
                    if d <= f.w / 2 - 1.0:
                        f.set(u, v, pick(DIAL, 0.6 + f.rng.uniform(-0.1, 0.1)))
            f.set(int(cx), int(cy), (40, 30, 26))
            f.set(int(cx) + 1, int(cy) - 1, (150, 34, 26))  # the needle, past halfway
            f.set(1, int(cy), (60, 50, 40))
            f.set(int(cx), 1, (60, 50, 40))
    elif kind == "dark":
        metal(f, IRON, 0.12, 0.04)
    else:
        raise ValueError(kind)


# ------------------------------------------------------------------------------------------------------------ geometry
class Model:
    def __init__(self, ident):
        self.ident = ident
        self.bones = {}
        self.order = []

    def bone(self, name, pivot=(0, 0, 0), parent=None, rotation=None):
        b = {"name": name, "pivot": list(pivot), "cubes": []}
        if parent:
            b["parent"] = parent
        if rotation:
            b["rotation"] = list(rotation)
        self.bones[name] = b
        self.order.append(name)
        return name

    def box(self, bone, lo, hi, kind, faces=None):
        """A cube from corner lo to corner hi; kind is a paint() material, or a dict per face."""
        self.bones[bone]["cubes"].append({"lo": lo, "hi": hi, "kind": kind, "faces": faces})


def cube_faces(lo, hi):
    w, h, d = (hi[i] - lo[i] for i in range(3))
    # side: (face width, face height) in pixels
    return {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h), "up": (w, d), "down": (w, d)}


class Sheet:
    """Packs faces in rows on one texture; every face gets its own texels (no sharing, so no repeats)."""

    def __init__(self, size):
        self.size = size
        self.img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        self.glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        self.x = self.y = self.row = 0
        self.seed = 1
        self.queue = []

    def place(self, kind, side, w, h):
        """Queues a face; its texels are placed by pack(), tallest first (shelves waste less)."""
        tw, th = max(1, math.ceil(w - 1e-6)), max(1, math.ceil(h - 1e-6))
        f = Face(tw, th, side, self.seed)
        self.seed += 1
        paint(kind, f)
        uv = {"uv": [0, 0], "uv_size": [round(w, 4), round(h, 4)]}
        self.queue.append((f, uv))
        return uv

    def pack(self):
        for f, uv in sorted(self.queue, key=lambda q: (-q[0].h, -q[0].w)):
            if self.x + f.w > self.size:
                self.x, self.y, self.row = 0, self.y + self.row, 0
            if self.y + f.h > self.size:
                raise ValueError("texture sheet full")
            for v in range(f.h):
                for u in range(f.w):
                    self.img.putpixel((self.x + u, self.y + v), f.px[v][u])
                    self.glow.putpixel((self.x + u, self.y + v), f.glow[v][u])
            uv["uv"] = [self.x, self.y]
            self.x += f.w
            self.row = max(self.row, f.h)


def export(model, sheet, bounds):
    bones = []
    for name in model.order:
        b = model.bones[name]
        out = {k: v for k, v in b.items() if k != "cubes"}
        cubes = []
        for c in b["cubes"]:
            lo, hi = c["lo"], c["hi"]
            uv = {}
            for side, (w, h) in cube_faces(lo, hi).items():
                kind = c["kind"] if isinstance(c["kind"], str) else c["kind"].get(side, c["kind"]["else"])
                if c["faces"] is not None and side not in c["faces"]:
                    kind = "dark"
                uv[side] = sheet.place(kind, side, w, h)
            cubes.append({"origin": [round(v, 4) for v in lo],
                          "size": [round(hi[i] - lo[i], 4) for i in range(3)], "uv": uv})
        if cubes:
            out["cubes"] = cubes
        bones.append(out)
    return {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": "geometry." + model.ident, "texture_width": sheet.size,
                        "texture_height": sheet.size, "visible_bounds_width": bounds[0],
                        "visible_bounds_height": bounds[1], "visible_bounds_offset": [0, bounds[1] / 2, 0]},
        "bones": bones}]}


# door opening, the same inside and out: 15 wide, 30 tall
DOOR_W, DOOR_H = 15, 30
HALF = DOOR_W / 2


def porthole(m, bone, cx, cy, z, size, ring, axis="z", sign=-1, depth=1.0):
    """A round-ish window: glass set back, a brass ring standing proud with its inner corners filled (eight-sided).
    axis/sign: which way the wall faces (z -1 = front). cx is along the wall, cy is height."""
    s = size / 2
    inner = s - ring
    def put(a0, a1, y0, y1, d0, d1, kind):
        if axis == "z":
            lo, hi = [a0, y0, z + sign * d0], [a1, y1, z + sign * d1]
        else:
            lo, hi = [z + sign * d0, y0, a0], [z + sign * d1, y1, a1]
        lo2 = [min(lo[i], hi[i]) for i in range(3)]
        hi2 = [max(lo[i], hi[i]) for i in range(3)]
        m.box(bone, lo2, hi2, kind)
    put(cx - inner, cx + inner, cy - inner, cy + inner, 0, 0.25, "glass")
    put(cx - s, cx + s, cy + inner, cy + s, 0, depth, "brass_riveted")  # top
    put(cx - s, cx + s, cy - s, cy - inner, 0, depth, "brass_riveted")  # bottom
    put(cx - s, cx - inner, cy - inner, cy + inner, 0, depth, "brass")  # sides
    put(cx + inner, cx + s, cy - inner, cy + inner, 0, depth, "brass")
    c = ring * 0.8
    for ax, ay in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
        x0 = cx + ax * inner - (c if ax > 0 else 0)
        y0 = cy + ay * inner - (c if ay > 0 else 0)
        put(x0, x0 + c, y0, y0 + c, 0, depth * 0.6, "brass")


def exterior():
    m = Model("tardis_rb_steampunk_exterior")
    m.bone("box")
    # plinth: dark iron, a brass step under the doors
    m.box("box", [-13, 0, -13], [13, 2, 13], "iron")
    m.box("box", [-12.5, 2, -12.5], [12.5, 2.5, 12.5], "brass")
    # four corner columns with brass collars
    for sx in (-1, 1):
        for sz in (-1, 1):
            x0, x1 = sorted((sx * 8, sx * 12))
            z0, z1 = sorted((sz * 8, sz * 12))
            m.box("box", [x0, 2.5, z0], [x1, 44, z1], "iron")
            for y0, y1 in ((2.5, 5), (21, 22.5), (40.5, 44)):
                m.box("box", [x0 - 0.5, y0, z0 - 0.5], [x1 + 0.5, y1, z1 + 0.5], "brass")
    # side and back walls: copper sheet between the columns, a brass band at each third
    walls = {"west": ([-11, 2.5, -8], [-9, 44, 8]), "east": ([9, 2.5, -8], [11, 44, 8]),
             "back": ([-8, 2.5, 9], [8, 44, 11])}
    for lo, hi in walls.values():
        m.box("box", lo, hi, "copper")
    for y in (14, 33):
        m.box("box", [-11.5, y, -8], [-11, y + 1.5, 8], "brass_riveted")
        m.box("box", [11, y, -8], [11.5, y + 1.5, 8], "brass_riveted")
        m.box("box", [-8, y, 11], [8, y + 1.5, 11.5], "brass_riveted")
    # front: the door frame (brass jambs, a lintel) and the panel over the doors
    m.box("box", [-8, 2.5, -11], [-HALF, 2 + DOOR_H, -9], "brass")
    m.box("box", [HALF, 2.5, -11], [8, 2 + DOOR_H, -9], "brass")
    m.box("box", [-8, 2 + DOOR_H, -11.5], [8, 2 + DOOR_H + 2, -9], "brass_riveted")
    m.box("box", [-8, 2 + DOOR_H + 2, -10], [8, 44, -9], "copper")
    m.box("box", [-HALF, 2.5, -9], [HALF, 2 + DOOR_H, -8.5], "dark")  # the dark behind the leaves
    # the vacuum-tube sign over the doors: a glass tube between brass end caps
    m.box("box", [-6, 37, -12], [6, 41, -10], "tube")
    m.box("box", [-7.5, 36, -12.5], [-6, 42, -10], "brass_riveted")
    m.box("box", [6, 36, -12.5], [7.5, 42, -10], "brass_riveted")
    # west: a porthole over a pressure gauge on a steam pipe
    porthole(m, "box", 0, 26, -11, 10, 1.5, axis="x", sign=-1)
    m.box("box", [-13, 9, -8], [-11, 11, 8], "copper")          # pipe along the wall
    m.box("box", [-13.5, 8.5, -3], [-11, 11.5, -2], "brass")     # a flange
    m.box("box", [-13.5, 8.5, 2], [-11, 11.5, 3], "brass")
    m.box("box", [-12.5, 11, -1.5], [-11, 15, 1.5], "iron_plain")  # gauge stem
    m.box("box", [-13, 15, -3], [-11, 21, 3], {"west": "dial", "else": "brass"})
    # east: a porthole over a valve wheel
    porthole(m, "box", 0, 26, 11, 10, 1.5, axis="x", sign=1)
    m.box("box", [11, 9, -1], [12.5, 11, 1], "iron_plain")       # the spindle
    m.box("box", [12.5, 6, -3.5], [13.5, 7, 3.5], "brass")       # the wheel's rim, four sides
    m.box("box", [12.5, 13, -3.5], [13.5, 14, 3.5], "brass")
    m.box("box", [12.5, 7, -3.5], [13.5, 13, -2.5], "brass")
    m.box("box", [12.5, 7, 2.5], [13.5, 13, 3.5], "brass")
    m.box("box", [12.75, 9.5, -2.5], [13.25, 10.5, 2.5], "iron_plain")  # spokes
    m.box("box", [12.75, 7, -0.5], [13.25, 13, 0.5], "iron_plain")
    # back: a riveted boiler hatch and the exhaust pipe up to the roof
    porthole(m, "box", 0, 20, 11, 12, 2, axis="z", sign=1)
    m.box("box", [-4, 16, 11.25], [4, 24, 11.5], "iron")          # the hatch is shut: iron, not glass
    m.box("box", [-7, 2.5, 11], [-4.5, 48, 13.5], "copper")
    for y in (6, 20, 34):
        m.box("box", [-7.5, y, 10.75], [-4, y + 1.5, 14], "brass")
    # the cornice: a brass band, an iron overhang
    m.box("box", [-12.5, 44, -12.5], [12.5, 46, 12.5], "brass_riveted")
    m.box("box", [-13.5, 46, -13.5], [13.5, 48, 13.5], "iron")
    # stepped roof
    m.box("box", [-11.5, 48, -11.5], [11.5, 50, 11.5], "iron")
    m.box("box", [-9, 50, -9], [9, 52, 9], "copper")
    m.box("box", [-6.5, 52, -6.5], [6.5, 53, 6.5], "brass")
    # the chimney at the back, on the exhaust pipe
    m.box("box", [-7.5, 48, 9.5], [-3.5, 58, 13.5], "iron")
    m.box("box", [-8, 55, 9], [-3, 56, 14], "brass")
    m.box("box", [-8.5, 58, 8.5], [-2.5, 59.5, 14.5], "iron")
    # the lamp: a cog round its foot (two squares turned against each other), glass in a brass cage, cap, finial
    m.bone("cog_a", pivot=(0, 53, 0), parent="box")
    m.box("cog_a", [-5, 53, -5], [5, 54.5, 5], "brass")
    m.bone("cog_b", pivot=(0, 53, 0), parent="box", rotation=(0, 45, 0))
    m.box("cog_b", [-5, 53, -5], [5, 54.5, 5], "brass")
    m.box("box", [-3.5, 54.5, -3.5], [3.5, 55.5, 3.5], "iron")
    m.box("box", [-2, 55.5, -2], [2, 61.5, 2], "glass")
    for sx in (-1, 1):
        for sz in (-1, 1):
            x0 = 2 if sx > 0 else -2.75
            z0 = 2 if sz > 0 else -2.75
            m.box("box", [x0, 55.5, z0], [x0 + 0.75, 61.5, z0 + 0.75], "brass")
    m.box("box", [-3, 61.5, -3], [3, 62.5, 3], "brass_riveted")
    m.box("box", [-1, 62.5, -1], [1, 64, 1], "brass")
    # the doors: two copper leaves on brass hinges, a porthole each, a handle on the right
    for name, sx in (("doorleft", -1), ("doorright", 1)):
        hinge = sx * HALF
        m.bone(name, pivot=(hinge, 2.5, -10), parent="box")
        x0, x1 = sorted((0, hinge))
        m.box(name, [x0, 2.5, -10.25], [x1, 2 + DOOR_H, -9.25], "door")
        porthole(m, name, (x0 + x1) / 2, 23, -10.25, 5, 1, axis="z", sign=-1, depth=0.75)
        for y in (6, 27):
            hx0, hx1 = sorted((hinge, hinge - sx * 3))
            m.box(name, [hx0, y, -10.75], [hx1, y + 1.5, -10.25], "brass")
    m.box("doorright", [1, 14, -11.25], [2, 19, -10.25], "brass")      # handle
    m.box("doorright", [0.5, 13, -10.5], [2.5, 14, -10.25], "brass")
    return m


def interior_doors():
    """The doors seen from the room: the two leaves only (our entrance frame, DoorSurround, is built round them in our
    rooms), standing where their own interior doors stand in the doorway block."""
    m = Model("tardis_rb_steampunk_interior_doors")
    m.bone("doors")
    z0, z1 = 4.5, 5.5
    for name, sx in (("doorleft", 1), ("doorright", -1)):
        hinge = sx * HALF
        m.bone(name, pivot=(hinge, 1, z1), parent="doors")
        x0, x1 = sorted((0, hinge))
        m.box(name, [x0, 1, z0], [x1, 1 + DOOR_H, z1], "door")
        porthole(m, name, (x0 + x1) / 2, 22, z1, 5, 1, axis="z", sign=1, depth=0.75)
        for y in (5, 26):
            hx0, hx1 = sorted((hinge, hinge - sx * 3))
            m.box(name, [hx0, y, z1], [hx1, y + 1.5, z1 + 0.5], "brass")
    m.box("doorleft", [-2, 13, z1], [-1, 18, z1 + 1], "brass")
    return m


def animations():
    def swing(left, right, t=0.75):
        return {"animation_length": t, "bones": {
            "doorleft": {"rotation": {"0.0": {"vector": [0, left[0], 0]},
                                      str(t): {"vector": [0, left[1], 0], "easing": "easeInOutSine"}}},
            "doorright": {"rotation": {"0.0": {"vector": [0, right[0], 0]},
                                       str(t): {"vector": [0, right[1], 0], "easing": "easeInOutSine"}}}}}
    # outside the leaves swing in, inside they swing into the room
    return {"format_version": "1.8.0", "animations": {
        "doors_open": swing((0, -85), (0, 85)), "doors_close": swing((-85, 0), (85, 0)),
        "inner_open": swing((0, 85), (0, -85)), "inner_close": swing((85, 0), (-85, 0))}}


def definition():
    tex = f"tardis_rb:textures/tardis/{NAME}.png"
    glow = f"tardis_rb:textures/tardis/{NAME}_emissive.png"
    anim = f"tardis_rb:animations/tardis/{NAME}.animation.json"
    door_h = DOOR_H / 16
    return {
        "display_name": "Steampunk",
        "exterior": {"model": f"tardis_rb:geo/tardis/{NAME}_exterior.geo.json", "texture": tex, "animations": anim,
                     "open_animation": "doors_open", "close_animation": "doors_close", "emissive_texture": glow},
        "interior_doors": {"model": f"tardis_rb:geo/tardis/{NAME}_interior_doors.geo.json", "texture": tex,
                           "animations": anim, "open_animation": "inner_open", "close_animation": "inner_close",
                           "emissive_texture": glow},
        "exterior_aperture": {"center": [0, (2.5 + DOOR_H / 2) / 16, -9.75 / 16], "width_axis": [-1, 0, 0],
                              "height_axis": [0, 1, 0], "width": DOOR_W / 16, "height": door_h},
        "interior_aperture": {"center": [0, (1 + DOOR_H / 2) / 16, 5 / 16], "width_axis": [1, 0, 0],
                              "height_axis": [0, 1, 0], "width": DOOR_W / 16, "height": door_h},
    }


def main():
    sheet = Sheet(SHEET)
    ext = export(exterior(), sheet, (2, 4.5))
    inner = export(interior_doors(), sheet, (1.5, 2.5))
    sheet.pack()
    os.makedirs(f"{ASSETS}/geo/tardis", exist_ok=True)
    os.makedirs(f"{ASSETS}/animations/tardis", exist_ok=True)
    os.makedirs(f"{ASSETS}/textures/tardis", exist_ok=True)
    os.makedirs(DATA, exist_ok=True)
    for path, obj in ((f"{ASSETS}/geo/tardis/{NAME}_exterior.geo.json", ext),
                      (f"{ASSETS}/geo/tardis/{NAME}_interior_doors.geo.json", inner),
                      (f"{ASSETS}/animations/tardis/{NAME}.animation.json", animations()),
                      (f"{DATA}/{NAME}.json", definition())):
        with open(path, "w") as f:
            json.dump(obj, f, indent=1)
            f.write("\n")
    sheet.img.save(f"{ASSETS}/textures/tardis/{NAME}.png")
    sheet.glow.save(f"{ASSETS}/textures/tardis/{NAME}_emissive.png")
    print("rows used", sheet.y + sheet.row, "of", SHEET)


if __name__ == "__main__":
    main()
