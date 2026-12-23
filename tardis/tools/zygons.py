"""The Zygons' art: entity models with their painted textures, blocks, items and effect icons. Everything is made here
from numbers (nothing copied); change it and run again from the repo root:
    python3 tardis/tools/zygons.py
Models go to assets/tardis_rb/zygon/model (read by creature/zygon/client/BoxModels). Boxes are packed onto the texture
here, and every pixel is coloured by where it sits on the body, so noise and veins run on across the joins.
"""
import json
import math
import os

import numpy as np
from PIL import Image

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "tardis_rb")
TEX = os.path.join(ASSETS, "textures")


# ---- noise ---------------------------------------------------------------------------------------------------------

def _hash(ix, iy, iz, seed):
    h = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263 + iz.astype(np.int64) * 2147483647
         + seed * 1274126177) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0


def noise(p, scale, seed=0):
    """Smooth value noise at points p (..., 3), 0 to 1."""
    q = p / scale
    i = np.floor(q)
    f = q - i
    f = f * f * (3 - 2 * f)
    i = i.astype(int)
    out = 0
    for c in range(8):
        d = [(c >> k) & 1 for k in range(3)]
        w = 1
        for k in range(3):
            w = w * (f[..., k] if d[k] else 1 - f[..., k])
        out = out + w * _hash(i[..., 0] + d[0], i[..., 1] + d[1], i[..., 2] + d[2], seed)
    return out


def veins(p, scale, seed=0):
    """1 along thin wandering lines, 0 away from them."""
    n = noise(p, scale, seed) * 0.7 + noise(p, scale / 2.3, seed + 7) * 0.3
    return np.clip(1 - np.abs(n - 0.5) * 14, 0, 1)


def ramp(t, colours):
    """Colour of t (0..1) along a list of colours."""
    t = np.clip(t, 0, 1) * (len(colours) - 1)
    c = np.array(colours, float)
    i = np.minimum(t.astype(int), len(colours) - 2)
    f = (t - i)[..., None]
    return c[i] * (1 - f) + c[i + 1] * f


# ---- models --------------------------------------------------------------------------------------------------------

class Model:
    """Bones and boxes in Minecraft's model space (pixels, y down, the front is -z, the ground at y 24)."""

    def __init__(self, size, density):
        self.size, self.density = size, density
        self.bones, self.cubes = [], []

    def bone(self, name, parent=None, pivot=(0, 0, 0), rotation=(0, 0, 0)):
        self.bones.append({"name": name, "parent": parent, "pivot": list(pivot), "rotation": list(rotation), "cubes": []})
        return name

    def box(self, bone, origin, size, paint="skin", inflate=0.0):
        c = {"bone": bone, "origin": list(origin), "size": [int(s) for s in size], "paint": paint, "inflate": inflate}
        self.cubes.append(c)
        return c

    def find(self, name):
        return next(b for b in self.bones if b["name"] == name)

    def matrix(self, name):
        """A bone's rest pose as rotation, offset."""
        b = self.find(name)
        x, y, z = (math.radians(a) for a in b["rotation"])
        rx = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
        ry = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
        rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
        r, t = rz @ ry @ rx, np.array(b["pivot"], float)
        if b["parent"]:
            pr, pt = self.matrix(b["parent"])
            return pr @ r, pr @ t + pt
        return r, t

    def pack(self):
        """Gives every box its place on the texture (tallest first, in rows). Boxes of one size and paint share."""
        x = y = row = 0
        seen = {}
        for c in sorted(self.cubes, key=lambda c: -(c["size"][1] + c["size"][2])):
            w, h, d = c["size"]
            if c["paint"] in ("sucker",):
                key = (w, h, d, c["paint"])
                if key in seen:
                    c["uv"] = seen[key]
                    continue
            fw, fh = 2 * (w + d), h + d
            if x + fw > self.size[0]:
                x, y, row = 0, y + row, 0
            c["uv"] = [x, y]
            if c["paint"] == "sucker":
                seen[key] = [x, y]
            x += fw
            row = max(row, fh)
        assert y + row <= self.size[1], f"texture too small: needs {y + row}"

    def faces(self, c):
        """(name, u, v, w, h, corner, right, down, normal) of each side; corner/right/down in the box's own space."""
        (x, y, z), (w, h, d) = c["origin"], c["size"]
        u, v = c["uv"]
        X, Y, Z = np.eye(3)
        o = np.array([x, y, z], float)
        return [("top", u + d, v, w, d, o + Z * d, X, -Z, -Y), ("bottom", u + d + w, v, w, d, o + Y * h + Z * d, X, -Z, Y),
                ("right", u, v + d, d, h, o + Z * d, -Z, Y, -X), ("front", u + d, v + d, w, h, o, X, Y, -Z),
                ("left", u + d + w, v + d, d, h, o + X * w, Z, Y, X),
                ("back", u + d + w + d, v + d, w, h, o + X * w + Z * d, -X, Y, Z)]

    def paint(self, painters):
        k = self.density
        img = np.zeros((self.size[1] * k, self.size[0] * k, 4))
        for c in self.cubes:
            r, t = self.matrix(c["bone"])
            for name, u, v, w, h, corner, right, down, normal in self.faces(c):
                if w == 0 or h == 0:
                    continue
                i, j = np.meshgrid((np.arange(w * k) + 0.5) / k, (np.arange(h * k) + 0.5) / k)
                p = (corner + i[..., None] * right + j[..., None] * down) @ r.T + t
                f = {"side": name, "p": p, "n": r @ normal, "u": i / w, "v": j / h, "w": w, "h": h, "i": i, "j": j,
                     "edge": np.minimum(np.minimum(i, w - i), np.minimum(j, h - j)), "cube": c}
                rgba = painters[c["paint"]](f)
                img[int(v * k):int((v + h) * k), int(u * k):int((u + w) * k)] = rgba
        return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA")

    def write(self, path):
        for b in self.bones:
            b["cubes"] = [dict(origin=[round(o, 3) for o in c["origin"]], size=c["size"], uv=c["uv"],
                               **({"inflate": c["inflate"]} if c["inflate"] else {}))
                          for c in self.cubes if c["bone"] == b["name"]]
        bones = [{k: v for k, v in b.items() if v is not None and (k != "cubes" or v)} for b in self.bones]
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w") as f:
            f.write('{"texture": ' + json.dumps(self.size) + ', "bones": [\n  '
                    + ",\n  ".join(json.dumps(b) for b in bones) + "\n]}\n")


def rgba(rgb, a=255):
    return np.concatenate([rgb, np.full(rgb.shape[:-1] + (1,), a, float)], -1)


def light(f):
    """Light from above, darkness in the joins: what ties the boxes together."""
    k = 1.0 - 0.17 * f["n"][1] - 0.05 * abs(f["n"][0])
    return k * (0.82 + 0.18 * np.clip(f["edge"] / 1.6, 0, 1))


# ---- the Zygon -----------------------------------------------------------------------------------------------------

CASTES = {
    #            dark -> light flesh                                             sucker rim, pit        eye
    "zygon": (((92, 34, 18), (158, 66, 30), (201, 98, 46), (231, 148, 84)), ((236, 170, 108), (92, 30, 18)), (232, 214, 120)),
    "warrior": (((70, 20, 16), (132, 40, 26), (176, 66, 38), (206, 104, 62)), ((214, 132, 84), (64, 16, 14)), (240, 196, 80)),
    "commander": (((64, 14, 26), (122, 26, 34), (168, 44, 38), (216, 112, 56)), ((240, 178, 92), (70, 10, 22)), (255, 226, 110)),
    "hatchling": (((150, 104, 92), (196, 152, 134), (222, 188, 166), (240, 216, 196)), ((236, 206, 184), (170, 116, 104)), (70, 40, 44)),
}


def zygon_model():
    m = Model([128, 128], 2)
    m.bone("body", pivot=(0, 14, 1))
    b = lambda *a, **k: m.box("body", *a, **k)
    b((-5.5, -4, -4), (11, 6, 7))                     # hips
    b((-6.5, -12, -4.5), (13, 9, 8))                  # chest
    b((-5, -8, -5.5), (10, 7, 2), "belly")            # the soft front
    b((-7.5, -15, -4), (15, 4, 8))                    # the mound of the shoulders
    b((-4, -14, 2.5), (8, 12, 2), "ridge")            # the hump of the back
    m.bone("head", "body", pivot=(0, -13.5, -1.5))
    h = lambda *a, **k: m.box("head", *a, **k)
    h((-5, -7, -4), (10, 8, 8), "face")
    h((-6, -5, -2), (12, 6, 6), "cheek")              # the hood that runs into the shoulders
    h((-5.5, -8.5, -4.9), (11, 3, 5), "brow")         # the brow the eyes hide under
    h((-4.5, -11, -3.5), (9, 4, 7), "dome")
    h((-3, -13, -2.5), (6, 2, 5), "dome")
    h((-1.5, -14, -1.5), (3, 1, 3), "dome")
    h((-3, -1.6, -4.8), (6, 2, 2), "lip")
    for s, name in ((-1, "right"), (1, "left")):
        m.bone(f"{name}_flap", "head", pivot=(s * 5.5, -4, 1), rotation=(0, 0, s * -24))
        m.box(f"{name}_flap", (-1, -1, -2.2), (2, 7, 5), "ridge")
        a = m.bone(f"{name}_arm", "body", pivot=(s * 8, -12.5, -0.5))
        m.box(a, (-2.5, -2, -2.5), (5, 9, 5))
        fa = m.bone(f"{name}_forearm", a, pivot=(0, 7, 0))
        m.box(fa, (-2, -1, -2), (4, 7, 4))
        m.box(fa, (-2.5, 5.5, -2.5), (5, 3, 5), "palm")
        for i in range(3):
            m.box(fa, (-2.3 + i * 1.8, 8, -2.2), (1, 3, 1), "claw")
        m.box(fa, (-0.5 - s * 2, 7, -1.6), (1, 2, 1), "claw")
        leg = m.bone(f"{name}_leg", pivot=(s * 3.2, 14, 0.5))
        m.box(leg, (-2.8, -1, -3), (6, 6, 6))
        m.box(leg, (-2.2, 4.5, -2.2), (5, 4, 5))
        m.box(leg, (-2.6, 8, -4), (6, 2, 7), "foot")
    # suckers: round lips standing off the skin, big ones and small ones, in rows that aren't quite straight
    m.bone("body_suckers", "body")
    m.bone("head_suckers", "head")
    rnd = np.random.default_rng(11)

    def sucker(bone, x, y, z, size, side):
        """One centred at x, y, z on a face whose normal is along side: "x" or "z"."""
        x, y, z = x + rnd.uniform(-0.3, 0.3) * (side == "z"), y + rnd.uniform(-0.4, 0.4), z + rnd.uniform(-0.3, 0.3) * (side == "x")
        if side == "z":
            m.box(bone, (x - size / 2, y - size / 2, z - 0.5), (size, size, 1), "sucker")
        else:
            m.box(bone, (x - 0.5, y - size / 2, z - size / 2), (1, size, size), "sucker")

    for x, y, z, n in ((-4.4, -10.4, -4.5, 3), (0, -9.8, -4.5, 2), (4.4, -10.6, -4.5, 3), (-5.6, -6.6, -4.5, 2),
                       (5.6, -6.2, -4.5, 2), (-3.6, 0.2, -4, 2), (3.4, 0.4, -4, 2), (0, -0.2, -4, 3)):
        sucker("body_suckers", x, y, z, n, "z")
    for x, y, z, n in ((-2.2, -11.8, 4.5, 3), (2.4, -11.6, 4.5, 3), (0, -8.2, 4.5, 2), (-2.4, -5, 4.5, 2), (2.2, -4.8, 4.5, 3),
                       (-5.2, -8, 3.5, 2), (5.2, -7.6, 3.5, 2)):
        sucker("body_suckers", x, y, z, n, "z")
    for x, y, z, n in ((-2.7, -9.4, -3.5, 2), (0.1, -9.8, -3.5, 3), (3, -9.5, -3.5, 2), (-1.4, -12, -2.5, 2), (1.6, -11.9, -2.5, 2),
                       (-2.4, -8.6, 3.5, 3), (2, -9.2, 3.5, 2), (0.2, -5.4, 4, 3), (-3.4, -3.6, 4, 2), (3.6, -3.4, 4, 2)):
        sucker("head_suckers", x, y, z, n, "z")
    for s in (-1, 1):
        for y, z, n in ((-9.2, -1.4, 2), (-8.8, 1.6, 3)):
            sucker("head_suckers", s * 4.5, y, z, n, "x")
        a = f"{'right' if s < 0 else 'left'}_arm"
        m.bone(a + "_suckers", a)
        for y, z, n in ((0, -0.6, 3), (3.2, 0.9, 2), (4.6, -1.1, 2)):
            sucker(a + "_suckers", s * 2.5, y, z, n, "x")
        sucker(a + "_suckers", s * 0.6, 3, -2.5, 2, "z")
    m.pack()
    return m


def zygon_painters(flesh, sucker, eye):
    dark = np.array(flesh[0], float)

    def skin(f, lift=0.0, vein=0.5):
        p = f["p"]
        t = 0.30 + 0.34 * noise(p, 5.5, 1) + 0.2 * noise(p, 2.2, 2) + 0.12 * noise(p, 0.9, 3) + lift
        t = t - 0.012 * (p[..., 1] - 6)
        c = ramp(t, flesh)
        c = c * (1 - vein * 0.42 * veins(p, 6.5, 5)[..., None]) + dark * (vein * 0.2 * veins(p, 6.5, 5)[..., None])
        return c * light(f)[..., None]

    def spots(f, c, size=1.7, seed=9, strength=0.5):
        """Small flat pores between the raised suckers."""
        q = np.stack([f["p"][..., 0] + f["p"][..., 2] * 0.8, f["p"][..., 1], np.zeros_like(f["u"])], -1) / size
        i = np.floor(q)
        off = np.stack([_hash(i[..., 0].astype(int), i[..., 1].astype(int), i[..., 0].astype(int) * 0, seed + k)
                        for k in (0, 1)], -1) * 0.5 + 0.25
        d = np.hypot(q[..., 0] - i[..., 0] - off[..., 0], q[..., 1] - i[..., 1] - off[..., 1])
        has = _hash(i[..., 0].astype(int), i[..., 1].astype(int), i[..., 1].astype(int) * 0, seed + 5) > 0.55
        ring = np.where(has & (d < 0.3), 1.0, 0) * strength
        pit = np.where(has & (d < 0.15), 1.0, 0) * strength
        c = c * (1 - ring[..., None]) + np.array(sucker[0], float) * 0.85 * ring[..., None]
        return c * (1 - pit[..., None]) + np.array(sucker[1], float) * pit[..., None]

    def ridge(f):
        c = skin(f, -0.05)
        rib = 0.5 + 0.5 * np.sin(f["p"][..., 1] * 2.6 + noise(f["p"], 4, 21) * 3)
        return rgba(c * (0.72 + 0.4 * rib)[..., None])

    def belly(f):
        c = skin(f, 0.16, 0.8)
        fold = 0.5 + 0.5 * np.sin(f["p"][..., 1] * 2.1 + np.abs(f["p"][..., 0]) * 0.5)
        return rgba(c * (0.78 + 0.27 * fold)[..., None])

    def face(f):
        c = skin(f, 0.04)
        if f["side"] == "front":  # ten wide, eight tall: sunken eyes, nostrils, heavy folds beside the mouth
            x, y = f["i"] - 5, f["j"]
            hollow = np.exp(-(((np.abs(x) - 2.3) / 1.6) ** 2 + ((y - 2.7) / 1.5) ** 2))
            c = c * (1 - 0.8 * hollow)[..., None]
            ball = np.hypot((np.abs(x) - 2.25) / 1.05, (y - 2.75) / 0.75) < 1
            c[ball] = np.array(eye, float) * 0.92
            c[np.hypot(np.abs(x) - 2.25, y - 2.75) < 0.42] = (24, 8, 8)
            nose = np.exp(-((x / 0.8) ** 2 + ((y - 4.2) / 1.3) ** 2))
            c = c * (1 + 0.22 * nose)[..., None]
            c[(np.abs(np.abs(x) - 0.55) < 0.3) & (np.abs(y - 5.2) < 0.3)] *= 0.4
            crease = np.exp(-((np.abs(x) - 2.6 - (y - 4) * 0.35) / 0.4) ** 2) * (y > 4)
            c = c * (1 - 0.45 * crease)[..., None]
        return rgba(c)

    def dome(f):
        c = spots(f, skin(f, 0.08), 1.9, 31, 0.6)
        return rgba(c)

    def brow(f):
        c = skin(f, 0.02)
        if f["side"] in ("front", "bottom"):
            c = c * (0.62 + 0.5 * (1 - f["v"]))[..., None]
        return rgba(c)

    def lip(f):
        c = skin(f, 0.12)
        if f["side"] == "front":  # the mouth turns down
            x, y = f["i"] - 3, f["j"]
            c[np.abs(y - 0.55 - np.abs(x) * 0.28) < 0.3] = np.array(sucker[1], float) * 0.55
        return rgba(c)

    def ring(f):
        """A sucker: a round lip (its corners are cut away), dished in the middle, close to the skin's own colour."""
        near = skin(f, 0.22, 0)
        c = near * 0.45 + np.array(sucker[0], float) * 0.5 * light(f)[..., None]
        out = rgba(c)
        if min(f["w"], f["h"]) < 2:
            out[..., :3] *= 0.8
            return out
        r = f["w"] / 2
        d = np.hypot(f["i"] - r, f["j"] - r) / r
        out[d < 0.62, :3] = c[d < 0.62] * 0.45 + np.array(sucker[1], float) * 0.45
        out[d < 0.3, :3] = np.array(sucker[1], float) * 0.75
        out[(d >= 0.62) & (f["j"] < r * 0.7), :3] *= 1.14
        out[d > 1.06, 3] = 0
        return out

    def palm(f):
        c = skin(f, 0.08, 0.7)
        if f["side"] == "bottom":  # the barb
            c[np.hypot(f["u"] - 0.5, f["v"] - 0.45) < 0.22] = (120, 160, 60)
            c[np.hypot(f["u"] - 0.5, f["v"] - 0.45) < 0.1] = (232, 240, 190)
        return rgba(c)

    def claw(f):
        return rgba(skin(f, 0.05) * (1.08 - 0.5 * f["v"] * (abs(f["n"][1]) < 0.5))[..., None])

    return {"skin": lambda f: rgba(spots(f, skin(f), strength=0.4)), "cheek": lambda f: rgba(skin(f, 0.02, 0.8)),
            "belly": belly, "ridge": ridge, "face": face, "dome": dome, "brow": brow, "lip": lip, "sucker": ring,
            "palm": palm, "claw": claw, "foot": lambda f: rgba(skin(f, -0.14))}


def zygon_charge(m):
    """What lights up as the hands charge: the palms, and veins up the arms. Black is unlit."""
    def dark(f):
        return rgba(np.zeros(f["u"].shape + (3,)))

    def hands(f):
        v = np.maximum(veins(f["p"], 3, 40), 0.45)
        return rgba(np.array((255, 214, 120), float) * v[..., None])

    def arms(f):
        name = f["cube"]["bone"]
        if "arm" not in name:
            return dark(f)
        k = veins(f["p"], 4, 41) * (1 if "fore" in name else 0.45)
        return rgba(np.array((255, 150, 60), float) * k[..., None])

    painters = {c["paint"]: dark for c in m.cubes}
    painters.update(palm=hands, claw=hands, skin=arms)
    return m.paint(painters)


# ---- the Skarasen --------------------------------------------------------------------------------------------------

def skarasen_model():
    m = Model([512, 512], 1)
    m.bone("body", pivot=(0, 0, 0))
    b = lambda *a, **k: m.box("body", *a, **k)
    b((-20, -12, -28), (40, 26, 54), "hide")
    b((-15, -17, -24), (30, 6, 46), "plate")
    b((-22, -8, -18), (44, 16, 34), "plate")
    b((-13, 13, -22), (26, 4, 42), "under")
    for i in range(6):                                 # the ridge of armour fins
        s = 9 - abs(i - 2.5) * 1.4
        b((-2, -17 - s, -22 + i * 8), (4, int(round(s)), 6), "fin")
    at, widths = "body", (22, 19, 17, 15, 14, 13)
    for i, w in enumerate(widths):
        # an S: it rises off the shoulders, then bends forward again under the head
        turn = (-38, -14, -4, 6, 14, 16)[i]
        at = m.bone(f"neck{i}", at, pivot=(0, -4, -24) if i == 0 else (0, 0, -13), rotation=(turn, 0, 0))
        m.box(at, (-w / 2, -w / 2, -15), (w, w, 17), "hide")
        m.box(at, (-w / 2 + 2, -w / 2 - 2, -12), (w - 4, 3, 10), "plate")
        m.box(at, (-1, -w / 2 - 5, -9), (2, 4, 6), "fin")
    m.bone("head", at, pivot=(0, 0, -14), rotation=(20, 0, 0))
    h = lambda *a, **k: m.box("head", *a, **k)
    h((-9, -8, -13), (18, 13, 15), "skull")
    h((-7, -5, -27), (14, 8, 15), "snout")
    h((-10, -10, -11), (6, 5, 9), "plate")
    h((4, -10, -11), (6, 5, 9), "plate")
    for x in (-6, -2.5, 1.5, 5):
        h((x - 0.5, 2.5, -26.5), (1, 4, 1), "tooth")
    for z in (-22, -18):
        h((-6.8, 2.5, z), (1, 3, 1), "tooth")
        h((5.8, 2.5, z), (1, 3, 1), "tooth")
    m.bone("jaw", "head", pivot=(0, 4, -4), rotation=(4, 0, 0))
    m.box("jaw", (-6, 0, -21), (12, 4, 22), "jaw")
    for x in (-4.5, 0, 4.5):
        m.box("jaw", (x - 0.5, -3, -20.5), (1, 3, 1), "tooth")
    at = "body"
    for i, w in enumerate((24, 19, 14, 10, 6)):
        at = m.bone(f"tail{i}", at, pivot=(0, 2, 25) if i == 0 else (0, 0, 14), rotation=((-10, 2, 4, 4, 4)[i], 0, 0))
        m.box(at, (-w / 2, -w / 2 + 1, -2), (w, w - 2, 17), "hide")
        m.box(at, (-w / 2 + 2, -w / 2 - 1, 0), (w - 4, 3, 12), "plate")
        m.box(at, (-1, -w / 2 - 5, 3), (2, 4, 7), "fin")
    for i in range(4):
        s, front = (1 if i % 2 == 0 else -1), i < 2
        n = m.bone(f"paddle{i}", "body", pivot=(s * 18, 8, -18 if front else 18), rotation=(0, s * (-14 if front else -30), 0))
        long = 26 if front else 20
        m.box(n, (0 if s > 0 else -12, -5, -7), (12, 9, 13), "hide")
        m.box(n, (10 if s > 0 else -10 - long, -1, -6), (long, 4, 15), "paddle")
        m.box(n, (4 if s > 0 else -16, -7, -5), (12, 3, 9), "plate")
    # it stands on its paddles: the belly just clear of the ground
    m.find("body")["pivot"] = [0, 7, 4]
    m.pack()
    return m


HIDE = ((26, 34, 32), (48, 62, 56), (78, 94, 82), (122, 134, 112))
UNDER = ((92, 88, 70), (134, 128, 100), (170, 162, 128), (196, 190, 156))
STEEL = ((38, 42, 46), (74, 80, 84), (116, 122, 122), (168, 172, 166))


def skarasen_painters():
    def hide(f, colours=HIDE, lift=0.0):
        p = f["p"]
        scale = np.stack([p[..., 0] + p[..., 2], p[..., 1] * 1.2, p[..., 2] - p[..., 0]], -1)
        cells = noise(scale, 2.1, 12)
        t = 0.2 + 0.4 * noise(p, 14, 10) + 0.18 * noise(p, 5, 11) + 0.26 * cells + lift - 0.006 * (p[..., 1] + 4)
        belly = np.clip((p[..., 1] - 8) / 14, 0, 1)[..., None] * (0.6 if colours is HIDE else 0)
        c = ramp(t, colours) * (1 - belly) + ramp(t, UNDER) * belly
        c = c * (1 - 0.25 * veins(p, 16, 13))[..., None]
        return c * (1.0 - 0.17 * f["n"][1]) * (0.84 + 0.16 * np.clip(f["edge"] / 2.5, 0, 1))[..., None]

    def plate(f):
        """Steel grown into the back: seams, rivets, scratches, slime and weed in the corners."""
        p = f["p"]
        t = 0.42 + 0.2 * noise(p, 9, 20) + 0.16 * noise(p * np.array([1, 1, 6.0]), 5, 21)
        c = ramp(t, STEEL) * (1.0 - 0.2 * f["n"][1])
        e = f["edge"]
        c[e < 1] *= 0.55
        c[(e >= 1) & (e < 2)] *= 1.22
        if f["w"] >= 9 and f["h"] >= 9:
            across, down = max(1, round(f["w"] / 11)), max(1, round(f["h"] / 11))
            su, sv = np.abs((f["u"] * across) % 1 * f["w"] / across), np.abs((f["v"] * down) % 1 * f["h"] / down)
            seam = ((su < 1) & (f["i"] > 1)) | ((sv < 1) & (f["j"] > 1))
            c[seam] *= 0.6
            c[(np.abs(su - 2.5) < 0.6) & (np.abs(sv - 2.5) < 0.6)] *= 1.5
        weed = np.clip((noise(p, 7, 22) - 0.55) * 4, 0, 0.75)[..., None]
        return rgba(c * (1 - weed) + ramp(noise(p, 2, 23), HIDE) * weed)

    def fin(f):
        c = hide(f, STEEL, 0.05) * (0.8 + 0.5 * (1 - f["v"]))[..., None]
        return rgba(c)

    def skull(f):
        c = hide(f, lift=0.05)
        if f["side"] in ("left", "right"):  # an eye well forward, in a heavy socket
            front = f["i"] if f["side"] == "left" else f["w"] - f["i"]
            d = np.hypot((front - 4) / 1.3, f["j"] - 4.5)
            c = c * (1 - 0.7 * np.exp(-(d / 3) ** 2))[..., None]
            c[d < 1.7] = (226, 190, 64)
            c[(np.abs(front - 4) < 0.6) & (np.abs(f["j"] - 4.5) < 1.6)] = (18, 12, 8)
        return rgba(c)

    def snout(f):
        c = hide(f, lift=0.03)
        if f["side"] == "front":
            for x in (4, 10):
                c[np.hypot(f["i"] - x, (f["j"] - 2.5) * 1.3) < 1.3] = (14, 16, 16)
        if f["side"] == "bottom":
            c = np.ones_like(c) * (104, 44, 46) * (0.8 + 0.3 * noise(f["p"], 3, 30))[..., None]
        return rgba(c)

    def jaw(f):
        if f["side"] == "top":
            c = np.ones(f["u"].shape + (3,)) * (124, 50, 50) * (0.75 + 0.4 * noise(f["p"], 3, 31))[..., None]
            return rgba(c)
        return rgba(hide(f, UNDER, -0.2))

    def paddle(f):
        c = hide(f, lift=0.02)
        web = 0.5 + 0.5 * np.sin(f["p"][..., 2] * 1.6)
        return rgba(c * (0.75 + 0.35 * web)[..., None])

    def tooth(f):
        return rgba(np.ones(f["u"].shape + (3,)) * (222, 212, 180) * (1.05 - 0.4 * f["v"])[..., None])

    return {"hide": lambda f: rgba(hide(f)), "under": lambda f: rgba(hide(f, UNDER)), "plate": plate, "fin": fin,
            "skull": skull, "snout": snout, "jaw": jaw, "paddle": paddle, "tooth": tooth}


def skarasen_glow(m):
    def dark(f):
        return rgba(np.zeros(f["u"].shape + (3,)))

    def eye(f):
        c = np.zeros(f["u"].shape + (3,))
        if f["side"] in ("left", "right"):
            front = f["i"] if f["side"] == "left" else f["w"] - f["i"]
            d = np.hypot((front - 4) / 1.3, f["j"] - 4.5)
            c[d < 1.7] = (220, 170, 40)
            c[(np.abs(front - 4) < 0.6) & (np.abs(f["j"] - 4.5) < 1.6)] = 0
        return rgba(c)

    def lamp(f):
        """Small lamps in the armour's corners: it is as much machine as beast."""
        c = np.zeros(f["u"].shape + (3,))
        if f["side"] == "top" and f["w"] >= 9 and f["h"] >= 9:
            on = (np.abs(np.abs(f["i"] - f["w"] / 2) - f["w"] / 2 + 3) < 0.6) & (np.abs(f["j"] - f["h"] / 2) < 0.6)
            c[on] = (90, 230, 170)
        return rgba(c)

    painters = {c["paint"]: dark for c in m.cubes}
    painters.update(skull=eye, plate=lamp)
    return m.paint(painters)


# ---- blocks --------------------------------------------------------------------------------------------------------

FLESH = ((74, 26, 18), (132, 52, 30), (176, 84, 44), (212, 128, 76))
AMBER = ((150, 66, 12), (214, 120, 26), (246, 176, 62), (255, 224, 140))


def torus(size, period=16.0):
    """Points on a tiling square, so noise on them has no edge."""
    k = (np.arange(size) + 0.5) / size * 2 * math.pi
    x, y = np.meshgrid(k, k)
    r = period / (2 * math.pi)
    # two circles folded into three axes: tiles both ways
    return np.stack([np.cos(x) * r + np.sin(y) * r * 0.31, np.sin(x) * r + np.cos(y) * r * 0.83,
                     np.sin(y) * r - np.cos(y) * r * 0.4], -1), x / (2 * math.pi), y / (2 * math.pi)


def flesh_block(ribs=False):
    p, u, v = torus(32)
    t = 0.18 + 0.42 * noise(p, 3.1, 50) + 0.3 * noise(p, 1.2, 51)
    c = ramp(t, FLESH)
    k = veins(p, 3.4, 52)
    c = c * (1 - 0.45 * k)[..., None]
    if ribs:
        wave = (u * 2 + 0.05 * np.sin(v * 2 * math.pi)) % 1
        rib = np.sin(wave * math.pi)
        c = c * (0.5 + 0.75 * rib)[..., None]
        c[(np.abs(wave - 0.42) < 0.05)] *= 1.18
    else:  # suckers
        for cx, cy, r in ((0.25, 0.3, 0.12), (0.72, 0.68, 0.14), (0.78, 0.18, 0.07), (0.3, 0.8, 0.08)):
            d = np.hypot((u - cx + 0.5) % 1 - 0.5, (v - cy + 0.5) % 1 - 0.5) / r
            ring = d < 1
            c[ring] = c[ring] * 0.5 + np.array((226, 150, 92)) * 0.5 * (1.15 - 0.3 * d[ring])[..., None]
            c[d < 0.55] = np.array((86, 28, 20)) * (0.7 + 0.6 * d[d < 0.55])[..., None]
            c[(d >= 1) & (d < 1.25)] *= 0.72
    return rgba(c)


def nodule_block():
    p, u, v = torus(32)
    c = flesh_block()[..., :3] * 0.8
    d = np.hypot(u - 0.5, v - 0.5) / 0.42
    glow = ramp(1.1 - d * 0.8 + 0.25 * (noise(p, 1.6, 60) - 0.5), AMBER)
    c = np.where((d < 1)[..., None], glow, c)
    c[(d >= 0.86) & (d < 1.06)] *= 0.55
    c[np.hypot(u - 0.38, v - 0.36) < 0.06] = (255, 248, 214)
    return rgba(c)


def amber_block(alpha):
    p, u, v = torus(32)
    t = 0.25 + 0.5 * noise(p, 3.6, 70) + 0.2 * noise(p, 1.1, 71)
    c = ramp(t, AMBER)
    k = veins(p, 3.0, 72)
    c = c * (1 - 0.5 * k)[..., None]
    out = rgba(c)
    out[..., 3] = np.clip(alpha + 70 * k + 40 * (t - 0.5), 30, 235)
    return out


def milk_block(poison=False):
    p, u, v = torus(32)
    t = 0.5 + 0.5 * noise(p, 3, 80) - 0.3 * veins(p, 4, 81)
    # spoiled milk is only a shade off: a careful player can tell, a Zygon can't
    top = ((176, 178, 150), (206, 208, 178), (226, 228, 200)) if poison else ((190, 186, 176), (222, 218, 206), (244, 240, 230))
    return rgba(ramp(t, top))


def box_block(base, sides):
    """An Osgood box: brushed metal, a bevel, two buttons' worth of nothing written on it."""
    p, u, v = torus(32)
    grain = noise(np.stack([u * 60, v * 5, u * 0], -1), 1, 90)
    c = np.ones((32, 32, 3)) * np.array(base, float) * (0.82 + 0.26 * grain)[..., None]
    e = np.minimum(np.minimum(u, 1 - u), np.minimum(v, 1 - v)) * 32
    c[e < 1] *= 0.5
    c[(e >= 1) & (e < 2)] *= 1.3
    if sides:
        c[np.abs(v * 32 - 9) < 0.6] *= 0.45
    return rgba(c)


def save(img, *path):
    path = os.path.join(TEX, *path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if not isinstance(img, Image.Image):
        img = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA")
    img.save(path)


def write(data, *path):
    path = os.path.join(ASSETS, *path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=1)
        f.write("\n")


def el(a, b, tex, rot=None, faces="north south east west up down", uv=None):
    out = {"from": list(a), "to": list(b), "faces": {}}
    for f in faces.split():
        out["faces"][f] = {"texture": tex}
        if uv:
            out["faces"][f]["uv"] = uv
    if rot:
        out["rotation"] = {"origin": rot[0], "axis": rot[1], "angle": rot[2]}
    return out


def blocks():
    save(flesh_block(), "block", "zygon", "flesh.png")
    save(flesh_block(True), "block", "zygon", "ribbed_flesh.png")
    save(nodule_block(), "block", "zygon", "nodule.png")
    save(amber_block(112), "block", "zygon", "amber.png")
    save(amber_block(150), "block", "zygon", "membrane.png")
    save(milk_block(), "block", "zygon", "milk.png")
    save(milk_block(True), "block", "zygon", "milk_spoiled.png")
    for name, base in (("red", (166, 34, 30)), ("blue", (34, 62, 150))):
        save(box_block(base, True), "block", "zygon", f"box_{name}.png")
        save(box_block([c * 0.35 for c in base], False), "block", "zygon", f"box_{name}_inside.png")
    save(box_block((190, 190, 196), False), "block", "zygon", "box_button.png")

    t = lambda n: f"tardis_rb:block/zygon/{n}"
    for name in ("flesh", "ribbed_flesh", "nodule"):
        write({"parent": "minecraft:block/cube_all", "textures": {"all": t(name)}}, "models", "block", f"zygon_{name}.json")
        write({"variants": {"": [{"model": f"tardis_rb:block/zygon_{name}", **({"y": y} if y else {})}
                                 for y in ((0,) if name == "ribbed_flesh" else (0, 90, 180, 270))]}},
              "blockstates", f"zygon_{name}.json")
        write({"parent": f"tardis_rb:block/zygon_{name}"}, "models", "item", f"zygon_{name}.json")
    write({"parent": "minecraft:block/cube_all", "render_type": "minecraft:translucent", "textures": {"all": t("membrane")}},
          "models", "block", "zygon_membrane.json")
    write({"variants": {"": {"model": "tardis_rb:block/zygon_membrane"}}}, "blockstates", "zygon_membrane.json")
    write({"parent": "tardis_rb:block/zygon_membrane"}, "models", "item", "zygon_membrane.json")

    # the pod: a rooted cup and a hood of flesh, ribs up the sides leaning in, amber between them (front is north)
    tex = {"flesh": t("flesh"), "rib": t("ribbed_flesh"), "amber": t("amber"), "light": t("nodule"), "particle": t("flesh")}
    F, R, A, L = "#flesh", "#rib", "#amber", "#light"
    lower = [el((1, 0, 1), (15, 2, 15), F), el((2, 2, 2), (14, 3, 14), L),
             el((0.5, 0, 3), (2.5, 4, 13), R), el((13.5, 0, 3), (15.5, 4, 13), R),
             el((3, 0, 0.5), (13, 3, 2.5), R), el((3, 0, 13), (13, 16, 15), R),
             el((1, 2, 1.5), (3, 16, 3.5), R), el((13, 2, 1.5), (15, 16, 3.5), R),
             el((1, 2, 12), (3.5, 16, 14.5), F), el((12.5, 2, 12), (15, 16, 14.5), F),
             el((1.6, 3, 3.5), (2.2, 16, 12), A, faces="east west"), el((13.8, 3, 3.5), (14.4, 16, 12), A, faces="east west"),
             el((3, 3, 1.9), (13, 16, 2.5), A, faces="north south")]
    upper = [el((3, 0, 13), (13, 13, 15), R), el((1, 0, 1.5), (3, 10, 3.5), R), el((13, 0, 1.5), (15, 10, 3.5), R),
             el((1, 0, 12), (3.5, 12, 14.5), F), el((12.5, 0, 12), (15, 12, 14.5), F),
             el((1.6, 0, 3.5), (2.2, 11, 12), A, faces="east west"), el((13.8, 0, 3.5), (14.4, 11, 12), A, faces="east west"),
             el((3, 0, 1.9), (13, 10, 2.5), A, faces="north south"),
             el((1.5, 10, 1.5), (14.5, 13, 14.5), F), el((3, 13, 3), (13, 15, 13), R), el((6, 15, 6), (10, 16, 10), F),
             el((2, 9, 1), (14, 11, 3), F, ((8, 10, 2), "x", 22.5)), el((4, 9.6, 4), (12, 10, 12), L)]
    for half, parts in (("lower", lower), ("upper", upper)):
        write({"parent": "minecraft:block/block", "render_type": "minecraft:translucent", "textures": tex, "elements": parts},
              "models", "block", f"zygon_pod_{half}.json")
    whole = lower + [json.loads(json.dumps(e)) for e in upper]
    for e in whole[len(lower):]:
        e["from"][1] += 16
        e["to"][1] += 16
        if "rotation" in e:
            e["rotation"]["origin"] = [8, 26, 2]
    write({"parent": "minecraft:block/block", "render_type": "minecraft:translucent", "textures": tex, "elements": whole,
           "display": {"gui": {"rotation": [20, 205, 0], "translation": [0, -3.6, 0], "scale": [0.44] * 3},
                       "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 0, 0], "scale": [0.25] * 3},
                       "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.3] * 3},
                       "ground": {"scale": [0.22] * 3}, "fixed": {"translation": [0, -4, 0], "scale": [0.4] * 3}}},
          "models", "item", "zygon_pod.json")
    turn = {"north": 0, "east": 90, "south": 180, "west": 270}
    write({"variants": {f"facing={d},half={h}": {"model": f"tardis_rb:block/zygon_pod_{h}", **({"y": y} if y else {})}
                        for d, y in turn.items() for h in ("lower", "upper")}}, "blockstates", "zygon_pod.json")

    # the vat: a squat gourd on roots, open at the top
    cup = [el((3, 0, 3), (13, 2, 13), F), el((1, 2, 2), (3, 11, 14), R), el((13, 2, 2), (15, 11, 14), R),
           el((3, 2, 1), (13, 11, 3), R), el((3, 2, 13), (13, 11, 15), R), el((3, 2, 3), (13, 3, 13), F),
           el((1.5, 11, 1.5), (14.5, 13, 3.5), F), el((1.5, 11, 12.5), (14.5, 13, 14.5), F),
           el((1.5, 11, 3.5), (3.5, 13, 12.5), F), el((12.5, 11, 3.5), (14.5, 13, 12.5), F)]
    cup += [el((x, 0, z), (x + 3, 3, z + 3), R) for x in (0.5, 12.5) for z in (0.5, 12.5)]
    tex = {"flesh": t("flesh"), "rib": t("ribbed_flesh"), "particle": t("flesh"), "milk": t("milk")}
    variants = {}
    for lvl in range(4):
        for bad in (False, True):
            name = f"zygon_vat_{lvl}" + ("_spoiled" if bad and lvl else "")
            parts = cup + ([el((3, 3, 3), (13, 3 + lvl * 2.7, 13), "#milk", faces="up")] if lvl else [])
            write({"parent": "minecraft:block/block", "elements": parts,
                   "textures": {**tex, "milk": t("milk_spoiled" if bad else "milk")}}, "models", "block", name + ".json")
            variants[f"level={lvl},poisoned={str(bad).lower()}"] = {"model": f"tardis_rb:block/{name}"}
    write({"variants": variants}, "blockstates", "zygon_vat.json")
    write({"parent": "tardis_rb:block/zygon_vat_0"}, "models", "item", "zygon_vat.json")

    # the Osgood boxes: 12 x 7 x 8, the lid hinged at the back (front is north)
    for name in ("red", "blue"):
        tex = {"box": t(f"box_{name}"), "in": t(f"box_{name}_inside"), "button": t("box_button"), "particle": t(f"box_{name}")}
        base = el((2, 0, 4), (14, 4, 12), "#box")
        shut = [base, el((2, 4, 4), (14, 7, 12), "#box"), el((7, 3.2, 3.6), (9, 5, 4), "#button")]
        opened = [base, el((2.7, 3.9, 4.7), (13.3, 4.1, 11.3), "#in"),
                  el((3.6, 4, 6), (6.9, 5, 9.4), "#button"), el((9.1, 4, 6), (12.4, 5, 9.4), "#button"),
                  el((2, 4, 11.4), (14, 12, 14.4), "#box", ((8, 4, 12), "x", -22.5)),
                  el((2.7, 4.6, 11.3), (13.3, 11.4, 11.5), "#in", ((8, 4, 12), "x", -22.5))]
        write({"parent": "minecraft:block/block", "textures": tex, "elements": shut}, "models", "block", f"osgood_box_{name}.json")
        write({"parent": "minecraft:block/block", "textures": tex, "elements": opened}, "models", "block", f"osgood_box_{name}_open.json")
        write({"parent": f"tardis_rb:block/osgood_box_{name}"}, "models", "item", f"osgood_box_{name}.json")
        write({"variants": {f"facing={d},open={o}": {"model": f"tardis_rb:block/osgood_box_{name}" + ("_open" if o == "true" else ""),
                                                      **({"y": y} if y else {})}
                            for d, y in turn.items() for o in ("true", "false")}}, "blockstates", f"osgood_box_{name}.json")


# ---- items and effect icons ----------------------------------------------------------------------------------------

def shaded(mask, height, colours, seed, size):
    """A lump: mask, a height map lit from the upper left, noise for the flesh."""
    gy, gx = np.gradient(height)
    k = np.clip(0.52 - (gx + gy) * 1.5, 0, 1)
    y, x = np.mgrid[0:size, 0:size].astype(float)
    n = noise(np.stack([x, y, x * 0], -1), size / 8, seed)
    c = ramp(k * 0.75 + n * 0.25, colours)
    out = rgba(c)
    out[..., 3] = np.where(mask, 255, 0)
    inner = mask & np.roll(mask, 1, 0) & np.roll(mask, -1, 0) & np.roll(mask, 1, 1) & np.roll(mask, -1, 1)
    out[mask & ~inner, :3] *= 0.45
    return out


def blob(size, parts):
    """Round lumps (x, y, rx, ry, height) joined: their mask and height."""
    y, x = (np.mgrid[0:size, 0:size] + 0.5) * 16 / size
    h = np.zeros((size, size))
    for cx, cy, rx, ry, top in parts:
        h = np.maximum(h, top * np.sqrt(np.clip(1 - ((x - cx) / rx) ** 2 - ((y - cy) / ry) ** 2, 0, None)))
    return h > 0, h


def over(img, other):
    a = other[..., 3:] / 255
    img[..., :3] = img[..., :3] * (1 - a) + other[..., :3] * a
    img[..., 3] = np.maximum(img[..., 3], other[..., 3])
    return img


def items():
    S = 32
    out = {}
    out["zygon_tissue"] = shaded(*blob(S, [(6, 9, 4.6, 4, 3), (10.5, 7.5, 4, 4.4, 3), (9, 11.5, 4.6, 2.8, 2)]), FLESH, 100, S)
    over(out["zygon_tissue"], shaded(*blob(S, [(10.5, 7, 1.5, 1.5, 1)]), ((80, 24, 18), (236, 170, 108)), 101, S))
    over(out["zygon_tissue"], shaded(*blob(S, [(5.6, 9, 1.2, 1.2, 1)]), ((80, 24, 18), (236, 170, 108)), 102, S))

    y, x = (np.mgrid[0:S, 0:S] + 0.5) * 16 / S
    d = np.hypot(x - 8, y - 8.5)
    a = np.arctan2(y - 8.5, x - 8)
    strands = 0.5 + 0.5 * np.sin(a * 7 + d * 3.4 + 3 * noise(np.stack([x, y, x * 0], -1), 2.6, 103))
    ball = rgba(ramp(strands * 0.75 + (1 - d / 6) * 0.3, ((40, 26, 18), (92, 60, 38), (150, 106, 68), (196, 154, 104))))
    ball[..., 3] = np.where(d < 5.4 + 1.1 * np.sin(a * 9 + 1) * (strands > 0.4), 255, 0)
    out["hair_ball"] = ball

    glass = np.zeros((S, S, 4))
    body = ((np.abs(x - 8) < 3.6) & (y > 6) & (y < 15)) | ((np.abs(x - 8) < 1.6) & (y > 2.5) & (y <= 6))
    glass[body] = (206, 224, 226, 120)
    edge = body & ~(np.roll(body, 1, 0) & np.roll(body, -1, 0) & np.roll(body, 1, 1) & np.roll(body, -1, 1))
    milk = (np.abs(x - 8) < 3) & (y > 8) & (y < 14.4)
    glass[milk, :3] = ramp(np.clip((x[milk] - 5) / 6, 0, 1), ((250, 246, 236), (232, 226, 210), (196, 188, 170)))
    glass[milk, 3] = 255
    glass[edge] = (236, 246, 248, 230)
    glass[(np.abs(x - 8) < 1.9) & (y > 1.2) & (y < 3)] = (150, 72, 42, 255)
    out["lactic_fluid"] = glass

    # the receptor: a palm of flesh with fingers closing on an amber eye
    r = shaded(*blob(S, [(8, 11, 5, 4.4, 4), (4, 6, 1.5, 4, 2), (12, 6, 1.5, 4, 2), (8, 4.6, 1.4, 3.6, 2)]), FLESH, 104, S)
    over(r, shaded(*blob(S, [(8, 10, 2.9, 2.9, 2.6)]), AMBER, 105, S))
    out["body_print_receptor"] = r

    # the scanner: human hands made it from Zygon parts. A brass-edged case, an amber screen, a feeler
    case = np.zeros((S, S, 4))
    frame = (np.abs(x - 8) < 4.6) & (y > 5) & (y < 15)
    case[frame] = (70, 74, 80, 255)
    case[frame & ((np.abs(x - 8) > 3.9) | (y < 5.8) | (y > 14.2))] = (176, 140, 74, 255)
    screen = (np.abs(x - 8) < 3.1) & (y > 6.8) & (y < 11.4)
    case[screen] = (40, 26, 10, 255)
    rings = np.abs((np.hypot(x - 8, y - 11.4) % 1.6) - 0.8) < 0.3
    case[screen & rings] = (255, 186, 70, 255)
    for bx in (5.8, 8, 10.2):
        case[(np.abs(x - bx) < 0.6) & (np.abs(y - 12.9) < 0.6)] = (210, 90, 50, 255)
    over(case, shaded(*blob(S, [(11, 3.8, 0.8, 2.4, 1), (11, 1.9, 1.3, 1.3, 1)]), FLESH, 106, S))
    out["zygon_scanner"] = case

    # the activator: a sea-urchin of a thing that clings
    act = shaded(*blob(S, [(8, 8, 3.8, 3.8, 3.6)] + [(8 + 4.6 * math.cos(k), 8 + 4.6 * math.sin(k), 1.3, 1.3, 1)
                                                  for k in np.arange(8) * math.pi / 4]), FLESH, 107, S)
    over(act, shaded(*blob(S, [(8, 8, 1.9, 1.9, 1.8)]), ((20, 90, 70), (70, 210, 160), (200, 255, 230)), 108, S))
    out["trilanic_activator"] = act
    for name, img in out.items():
        save(img, "item", f"{name}.png")
        write({"parent": "minecraft:item/generated", "textures": {"layer0": f"tardis_rb:item/{name}"}}, "models", "item", f"{name}.json")
    for egg in ("zygon", "skarasen"):
        write({"parent": "minecraft:item/template_spawn_egg"}, "models", "item", f"{egg}_spawn_egg.json")

    sting = shaded(*blob(18, [(8, 9, 5.5, 5.5, 4)]), FLESH, 110, 18)
    over(sting, shaded(*blob(18, [(8, 9, 2.4, 2.4, 2)]), ((70, 100, 30), (160, 200, 80), (236, 246, 190)), 111, 18))
    save(sting, "mob_effect", "zygon_venom.png")
    sig = np.zeros((18, 18, 4))
    y, x = (np.mgrid[0:18, 0:18] + 0.5) * 16 / 18
    d = np.hypot(x - 8, y - 8)
    sig[(d < 7.4) & (np.abs(d % 2.6 - 1.3) < 0.7)] = (90, 220, 170, 255)
    sig[d < 1.4] = (220, 255, 236, 255)
    save(sig, "mob_effect", "trilanic_signal.png")


def creatures():
    m = zygon_model()
    m.write(os.path.join(ASSETS, "zygon", "model", "zygon.json"))
    for name, look in CASTES.items():
        save(m.paint(zygon_painters(*look)), "entity", "zygon", f"{name}.png")
    save(zygon_charge(m), "entity", "zygon", "charge.png")
    s = skarasen_model()
    s.write(os.path.join(ASSETS, "zygon", "model", "skarasen.json"))
    save(s.paint(skarasen_painters()), "entity", "zygon", "skarasen.png")
    save(skarasen_glow(s), "entity", "zygon", "skarasen_glow.png")
    return m, s


if __name__ == "__main__":
    creatures()
    blocks()
    items()
