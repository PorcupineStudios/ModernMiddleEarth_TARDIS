"""
The Ood's model and textures (docs/ood.md). The boxes below are the one place its shape is written: this script paints
every texture onto them and writes the Java that builds them (creature/ood/client/OodShape.java), so the two can't drift.

Textures are drawn at SCALE pixels per model unit. Skin and cloth are coloured from 3D noise at each pixel's own place on
the body, so folds and mottling run on from one box to the next instead of restarting at every edge.

Run from the repo root: python3 tardis/tools/ood_art.py
"""
import json
import os

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
MAIN = os.path.join(HERE, "..", "src", "main")
ASSETS = os.path.join(MAIN, "resources", "assets", "tardis_rb")
ENTITY = os.path.join(ASSETS, "textures", "entity", "ood")
SCALE = 2
W = H = 128

# part: (parent, pivot, [(material, u, v, origin, size, grow)])
PARTS = {
    "head": (None, (0, 0, 0), [
        ("skull", 0, 0, (-4, -9, -4), (8, 8, 8), 0),
        ("skull", 32, 0, (-3, -10, -3), (6, 1, 7), 0.3),
        ("skull", 60, 0, (-3, -8, 4), (6, 6, 1), 0.3),
        ("skull", 76, 0, (-4, -7, -5), (8, 1, 1), 0.1),
        ("muzzle", 96, 0, (-3, -5, -5), (6, 4, 2), 0),
        ("skin", 96, 8, (-2, -2, -2), (4, 3, 4), 0.2)]),
    "great_brain": ("head", (0, 0, 0), [
        ("brain", 0, 64, (-5, -14, -2), (10, 8, 9), 0),
        ("brain", 40, 64, (-4, -15, -1), (8, 1, 7), 0.2),
        ("brain", 72, 64, (-4, -12, 7), (8, 6, 2), 0)]),
    "body": (None, (0, 0, 0), [
        ("cloth", 0, 16, (-4, 0, -2), (8, 12, 4), 0),
        ("collar", 24, 16, (-4, -1, -2), (8, 3, 4), 0.35)]),
    "skirt": ("body", (0, 10, 0), [("skirt", 48, 16, (-4, 0, -2), (8, 11, 4), 0.45)]),
    "right_arm": (None, (-5, 2, 0), [
        ("sleeve", 72, 16, (-2, -2, -2), (3, 9, 4), 0),
        ("cuff", 86, 16, (-2, 6, -2), (3, 2, 4), 0.25),
        ("hand", 100, 16, (-2, 8, -1), (2, 2, 3), 0),
        ("hand", 110, 16, (-2, 10, -1), (1, 2, 3), 0)]),
    "left_arm": (None, (5, 2, 0), [
        ("sleeve", 72, 30, (-1, -2, -2), (3, 9, 4), 0),
        ("cuff", 86, 30, (-1, 6, -2), (3, 2, 4), 0.25),
        ("hand", 100, 30, (0, 8, -1), (2, 2, 3), 0),
        ("hand", 110, 30, (1, 10, -1), (1, 2, 3), 0)]),
    "right_leg": (None, (-1.9, 12, 0), [
        ("leg", 0, 34, (-2, 0, -2), (4, 9, 4), 0), ("boot", 16, 34, (-2, 9, -3), (4, 3, 5), 0.1)]),
    "left_leg": (None, (1.9, 12, 0), [
        ("leg", 36, 34, (-2, 0, -2), (4, 9, 4), 0), ("boot", 52, 34, (-2, 9, -3), (4, 3, 5), 0.1)]),
    # what it holds in front of it, and the cord to its face
    "hindbrain": (None, (0, 9, -6), [
        ("brain", 0, 50, (-2, -2, -2), (4, 4, 4), 0), ("brain", 16, 50, (-1, -3, -1), (3, 1, 3), 0.2)]),
    "sphere": (None, (0, 9, -6), [
        ("sphere", 30, 50, (-2, -2, -2), (4, 4, 4), -0.25), ("sphere_ring", 46, 50, (-1, -1, -2), (2, 2, 4), 0.15)]),
}
# the face's tendrils: x, y, z on the head, how many joints, resting tilt outwards
TENDRILS = [(-2.5, -2.4, -4.6, 3, .16), (-1.5, -2.1, -5.2, 4, .07), (-0.5, -1.9, -5.4, 4, .02), (0.5, -1.9, -5.4, 4, -.02),
            (1.5, -2.1, -5.2, 4, -.07), (2.5, -2.4, -4.6, 3, -.16), (-2.0, -1.4, -4.2, 3, .1), (0.0, -1.2, -4.5, 4, 0),
            (2.0, -1.4, -4.2, 3, -.1)]
for n, (x, y, z, joints, _) in enumerate(TENDRILS):
    for j in range(joints):
        parent = "head" if j == 0 else "tendril_%d_%d" % (n, j - 1)
        PARTS["tendril_%d_%d" % (n, j)] = (parent, (x, y, z) if j == 0 else (0, 2, 0),
                                           [("tendril", 64 + (n % 3) * 4, 50 + j * 3, (-0.5, 0, -0.5), (1, 2, 1),
                                             0.12 - 0.1 * j)])
CORD = 6
for j in range(CORD):
    PARTS["cord_%d" % j] = ("head" if j == 0 else "cord_%d" % (j - 1), (0, -1, -4.4) if j == 0 else (0, 2, 0),
                            [("cord", 100, 50 + j * 3, (-0.5, 0, -0.5), (1, 2, 1), 0)])


# ---------------------------------------------------------------- noise

def lattice(p, seed):
    """Smooth value noise at points p (n, 3)."""
    i = np.floor(p).astype(np.int64)
    f = p - i
    f = f * f * (3 - 2 * f)
    out = 0
    for c in range(8):
        o = np.array([c & 1, c >> 1 & 1, c >> 2 & 1])
        q = i + o
        h = (q[..., 0] * 374761393 + q[..., 1] * 668265263 + q[..., 2] * 1440662683 + seed * 974711) & 0xFFFFFFFF
        h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
        h = ((h ^ (h >> 16)) & 0xFFFF) / 65535.0
        out = out + h * np.prod(np.where(o == 1, f, 1 - f), axis=-1)
    return out


def noise(p, size, seed, octaves=3):
    v = sum(lattice(p / size * 2 ** o + o * 17.3, seed + o) / 2 ** o for o in range(octaves))
    return v / sum(1 / 2 ** o for o in range(octaves))


def lerp(a, b, k):
    return a + (b - a) * np.clip(k, 0, 1)[..., None]


C = lambda *c: np.array(c, float)
SKIN, SKIN_D, SKIN_L, VEIN = C(205, 160, 143), C(142, 92, 86), C(232, 199, 180), C(150, 84, 96)


def skin(p, warm=0.0):
    m = noise(p, 3.2, 1)
    c = lerp(SKIN, SKIN_D, (0.5 - m) * 1.9)
    c = lerp(c, SKIN_L, (m - 0.55) * 1.8)
    # wrinkles: thin dark lines where a stretched, bent noise crosses its middle, with a lit lip under each
    q = p * C(0.55, 1.5, 0.55) + noise(p, 4, 9)[..., None] * 2.2
    w = np.abs(noise(q, 2.4, 5, 2) - 0.5)
    c = lerp(c, SKIN_D * 0.86, (0.032 - w) * 20)
    c = lerp(c, SKIN_L, (0.02 - np.abs(w - 0.055)) * 14)
    v = np.abs(noise(p, 3.4, 23, 2) - 0.5)
    c = lerp(c, VEIN, (0.022 - v) * 14)
    return lerp(c, C(200, 110, 104), np.full(m.shape, warm))


def brain(p):
    q = p + (noise(p, 2.2, 31)[..., None] - 0.5) * 3
    f = np.abs(np.sin(q[..., 0] * 1.5 + q[..., 2] * 0.9) + np.sin(q[..., 1] * 1.9 - q[..., 2] * 0.8)) / 2
    c = lerp(C(112, 50, 58), C(206, 128, 124), f * 1.7)
    c = lerp(c, C(240, 190, 180), (f - 0.62) * 1.5)
    return lerp(c, C(128, 34, 52), (0.03 - np.abs(noise(p, 2.6, 40, 2) - 0.5)) * 14)


def cloth(p, base, dark, light, weave=0.05, folds=0.5):
    q = p * C(1, 0.32, 1)
    f = noise(q, 2.1, 51)
    c = lerp(base, dark, (0.5 - f) * 2.2 * folds + 0.05)
    c = lerp(c, light, (f - 0.54) * 2.4 * folds)
    grid = ((np.floor(p[..., 0] * 2 + p[..., 2] * 2) + np.floor(p[..., 1] * 2)) % 2) - 0.5
    return c * (1 + grid * weave)[..., None]


def dirt(c, p, amount, y0, y1):
    k = np.clip((p[..., 1] - y0) / (y1 - y0), 0, 1) * noise(p, 1.6, 77)
    return lerp(c, C(74, 64, 58), k * amount)


# ---------------------------------------------------------------- outfits

OUTFITS = {
    # wild: undyed rough-spun with a cord belt, a long hem, wrapped feet
    "wild": dict(base=C(150, 143, 128), dark=C(94, 88, 78), light=C(188, 181, 164), skirt=True, belt=C(96, 70, 48),
                 boot=C(104, 92, 78), weave=0.12, folds=0.75, collar="wrap"),
    # captive: Ood Operations' issue grey, numbered, zipped to the neck
    "captive": dict(base=C(92, 96, 102), dark=C(56, 59, 66), light=C(124, 128, 134), skirt=False, belt=C(40, 42, 47),
                    boot=C(38, 38, 42), weave=0.05, folds=0.5, collar="stand", zip=True, tag=C(216, 222, 224)),
    # free: the same suit let out, the number torn away, a woven sash over it
    "free": dict(base=C(84, 92, 104), dark=C(48, 54, 66), light=C(120, 130, 142), skirt=False, belt=C(88, 62, 42),
                 boot=C(60, 48, 40), weave=0.06, folds=0.65, collar="wrap", sash=C(66, 132, 150), torn=True),
    # elder: pale robes worked in blue at the hem
    "elder": dict(base=C(202, 196, 182), dark=C(146, 138, 124), light=C(232, 228, 216), skirt=True, belt=C(70, 112, 136),
                  boot=C(120, 108, 92), weave=0.08, folds=0.9, collar="wrap", hem=C(64, 108, 140)),
    # Sigma: the dark suit it was dressed in for company
    "sigma": dict(base=C(52, 52, 60), dark=C(28, 28, 34), light=C(80, 80, 90), skirt=False, belt=C(24, 24, 28),
                  boot=C(26, 24, 26), weave=0.04, folds=0.45, collar="shirt"),
}


def paint(material, p, face, uv, o, whole):
    """Colours (n, m, 4) for one face. p: place on the body; uv: 0..1 across and down the face."""
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    a = np.ones(x.shape)
    if material in ("skull", "skin", "muzzle"):
        c = skin(p, 0.18 if material == "muzzle" else 0)
        if material == "skull":
            c = lerp(c, SKIN_L, (-y - 7.5) * 0.12)
            if face == "north" and whole == (8, 8, 8):
                for s in (-1, 1):  # deep small eyes: a dark socket, a wet eye, a fold over and a bag under it
                    d = np.hypot((x - s * 2.2) / 1.45, (y + 5.1) / 1.1)
                    c = lerp(c, C(74, 40, 42), (1.05 - d) * 2.4)
                    c = np.where((d < 0.52)[..., None], C(214, 206, 188), c)
                    pupil = np.hypot(x - s * 2.05, y + 5.1) < 0.36
                    c = np.where(pupil[..., None], C(30, 22, 26), c)
                    c = lerp(c, SKIN_D * 0.8, (0.16 - np.abs(d - 1.35)) * (y > -5) * 4)
    elif material == "tendril":
        k = np.clip(uv[..., 1] * 0.33 + (y % 3) * 0.05, 0, 1)
        c = lerp(C(214, 158, 144), C(182, 98, 98), noise(p * 3, 1.5, 3) * 0.8 + k * 0.3)
        c = np.where(((np.floor(uv[..., 1] * 4) % 2) == 1)[..., None], c * 0.88, c)
    elif material == "cord":
        c = lerp(C(176, 104, 102), C(120, 58, 66), noise(p * 2, 1.2, 8))
    elif material == "brain":
        c = brain(p)
    elif material == "sphere":
        d = np.hypot(uv[..., 0] - 0.5, uv[..., 1] - 0.5)
        c = lerp(C(236, 240, 240), C(150, 160, 168), d * 1.5)
        c = np.where((np.abs(d - 0.38) < 0.07)[..., None], C(104, 112, 120), c)
    elif material == "sphere_ring":
        c = np.broadcast_to(C(196, 236, 244), p.shape).copy()
        c = lerp(c, C(120, 190, 210), np.hypot(uv[..., 0] - 0.5, uv[..., 1] - 0.5) * 1.4)
    elif material == "hand":
        c = skin(p * 1.6, 0.05)
        c = lerp(c, SKIN_D, (uv[..., 1] - 0.5) * 0.5)
    else:
        c = cloth(p, o["base"], o["dark"], o["light"], o["weave"], o["folds"])
        side = face in ("west", "east")
        if material == "cloth":
            c = lerp(c, o["dark"], np.where(side, (0.14 - np.abs(z - 0.2) * 0.5) * 4, 0))  # side seam
            if face == "north":
                if o.get("zip"):
                    zipper = np.abs(x) < 0.5
                    c = np.where(zipper[..., None], np.where((np.floor(y * 2) % 2 == 0)[..., None], C(168, 172, 176),
                                                           C(70, 72, 78)), c)
                if "tag" in o:  # the number plate on the chest
                    plate = (x > 1) & (x < 3.5) & (y > 2.5) & (y < 4.5)
                    c = np.where(plate[..., None], o["tag"], c)
                    ink = plate & (y > 3) & (y < 4) & (np.floor(x * 2) % 2 == 0)
                    c = np.where(ink[..., None], C(48, 52, 60), c)
                if o.get("torn"):
                    patch = (x > 1) & (x < 3.5) & (y > 2.5) & (y < 4.5)
                    c = lerp(c, o["light"] * 1.12, patch * 0.7)
                    stitch = patch & ((np.abs(y - 2.75) < 0.26) | (np.abs(y - 4.25) < 0.26)) & (np.floor(x * 2) % 2 == 0)
                    c = np.where(stitch[..., None], o["dark"] * 0.7, c)
                if o["collar"] == "shirt":
                    v = np.abs(x) < 2.4 - y * 0.42
                    c = np.where(v[..., None], lerp(C(228, 228, 224), C(176, 178, 182), noise(p, 1.5, 6)), c)
                    lapel = (np.abs(np.abs(x) - (2.6 - y * 0.42)) < 0.4) & (y < 6.5)
                    c = np.where(lapel[..., None], o["light"], c)
                    tie = (np.abs(x) < 0.5 + (y > 1) * 0.25) & (y < 5.6) & v
                    c = np.where(tie[..., None], C(70, 74, 92), c)
            if "sash" in o:  # from the left shoulder to the right hip, front and back
                d = x * 0.75 + (y - 6) * 0.62 if face != "south" else x * 0.75 + (y - 6) * 0.62
                on = (np.abs(d) < 1.8) & (face in ("north", "south", "up"))
                band = lerp(o["sash"], o["sash"] * 0.6, noise(p, 1.2, 12))
                band = np.where((np.abs(np.abs(d) - 1.3) < 0.22)[..., None], C(222, 196, 128), band)
                c = np.where(on[..., None], band, c)
            belt = (y > 9.5) & (y < 11)
            strap = lerp(o["belt"], o["belt"] * 0.6, noise(p, 1, 14))
            c = np.where(belt[..., None], strap, c)
            c = np.where(((y >= 11) & (y < 11.5))[..., None], c * 0.72, c)
            if face == "north":
                buckle = belt & (np.abs(x) < 1)
                c = np.where(buckle[..., None], C(156, 146, 118) if o["collar"] != "wrap" else o["belt"] * 1.35, c)
        elif material == "collar":
            if o["collar"] == "wrap":  # a loose cowl
                c = lerp(c, o["dark"], (np.sin(y * 3.2 + x * 0.6) * 0.5 + 0.1))
                a = np.where(y > 1.6 + noise(p, 2, 19) * 0.5, 0, 1)
            elif o["collar"] == "stand":
                c = lerp(c, o["light"], np.full(x.shape, 0.35))
                a = np.where(y > 0.9, 0, 1)
                c = np.where(((y > 0.3) & (y < 0.9))[..., None], C(190, 196, 200), c)
            else:
                c = np.broadcast_to(C(226, 226, 222), p.shape) * (0.85 + noise(p, 1.4, 6) * 0.2)[..., None]
                a = np.where(y > 0.4, 0, 1)
        elif material == "skirt":
            if not o["skirt"]:
                a = np.zeros(x.shape)
            fold = np.sin((x + z) * 1.9 + noise(p, 3, 60) * 5)
            c = lerp(c, o["dark"], (fold - 0.1) * 0.55)
            hem = 20.4 - noise(p * C(1, 0, 1), 1.3, 61) * 1.6
            if "hem" in o:
                hem = np.full(x.shape, 20.8)
                band = (y > 18.2) & (y < 19.8)
                key = (np.floor((x + z) * 1.0) + np.floor(y * 2)) % 2 == 0
                c = np.where(band[..., None], np.where(key[..., None], o["hem"], o["hem"] * 1.4), c)
            c = dirt(c, p, 0.8, 16, 21)
            a = np.where((y > hem) | (face in ("up", "down")), 0, a)
        elif material in ("sleeve", "leg"):
            c = lerp(c, o["dark"], (0.13 - np.abs(uv[..., 0] - 0.5)) * (4 if side else 0))
            if material == "leg":
                knee = np.exp(-((y - 16.5) / 1.6) ** 2)
                c = lerp(c, o["light"], knee * 0.35 * (face == "north"))
                c = dirt(c, p, 0.7, 17, 22)
            elif "tag" in o:  # Ood Operations' stripe at the shoulder
                c = np.where(((y > 3) & (y < 4))[..., None], C(190, 196, 200), c)
        elif material == "cuff":
            c = lerp(c, o["light"] if o["collar"] != "shirt" else C(226, 226, 222), np.full(x.shape, 0.55))
            c = np.where((uv[..., 1] > 0.75)[..., None], c * 0.7, c)
        elif material == "boot":
            c = lerp(o["boot"], o["boot"] * 0.55, noise(p, 1.4, 88) * 1.1)
            c = lerp(c, o["boot"] * 1.5, (noise(p, 0.9, 89) - 0.6) * 1.6)
            c = np.where((y > 23)[..., None], C(24, 22, 24), c)
            if o["skirt"]:  # strips of cloth wound round
                c = np.where((np.abs((y * 1.1 + x * 0.5) % 1.5 - 0.7) < 0.2)[..., None], c * 0.62, c)
    # light from above, and the shade every box throws at its edges
    c = c * {"up": 1.06, "down": 0.68, "north": 1.0, "south": 0.95, "west": 0.92, "east": 0.92}[face]
    if min(whole) > 2 and material not in ("sphere", "skirt", "collar"):
        c = c * (1 - 0.16 * np.clip(uv[..., 1] - 0.6, 0, 1) / 0.4)[..., None]
        edge = np.minimum(np.minimum(uv[..., 0], 1 - uv[..., 0]) * uv.shape[1], 3) / 3
        c = c * (0.93 + 0.07 * edge)[..., None]
    c = c * (0.97 + 0.06 * noise(p * 5, 1, 99, 1))[..., None]
    return np.concatenate([np.clip(c, 0, 255), (np.clip(a, 0, 1) * 255)[..., None]], axis=-1)


def place(part):
    """The part's pivot on the resting body."""
    at = np.zeros(3)
    while part:
        parent, pivot, _ = PARTS[part]
        at += pivot
        part = parent
    return at


def faces(u, v, size):
    """name: (left, top, width, height), and how a face's across/down run over the box (0..1 each axis)."""
    dx, dy, dz = size
    return {
        "up": ((u + dz, v, dx, dz), lambda s, t: (s, 0 * s, 1 - t)),
        "down": ((u + dz + dx, v, dx, dz), lambda s, t: (s, 0 * s + 1, 1 - t)),
        "west": ((u, v + dz, dz, dy), lambda s, t: (0 * s, t, 1 - s)),
        "north": ((u + dz, v + dz, dx, dy), lambda s, t: (s, t, 0 * s)),
        "east": ((u + dz + dx, v + dz, dz, dy), lambda s, t: (0 * s + 1, t, s)),
        "south": ((u + 2 * dz + dx, v + dz, dx, dy), lambda s, t: (1 - s, t, 0 * s + 1)),
    }


def texture(outfit, colonist=False):
    img = np.zeros((H * SCALE, W * SCALE, 4))
    seen = {}
    for name, (_, _, boxes) in PARTS.items():
        at = place(name)
        for material, u, v, origin, size, grow in boxes:
            for face, ((l, t, w, h), where) in faces(u, v, size).items():
                key = (l, t, w, h)
                if key in seen:
                    assert seen[key] == material, (name, key)
                    continue
                seen[key] = material
                s, q = np.meshgrid((np.arange(w * SCALE) + 0.5) / (w * SCALE), (np.arange(h * SCALE) + 0.5) / (h * SCALE))
                k = np.stack(where(s, q), axis=-1)
                p = at + np.array(origin) + k * np.array(size, float)
                box = img[t * SCALE:(t + h) * SCALE, l * SCALE:(l + w) * SCALE]
                assert box.shape[:2] == s.shape and not box.any(), ("overlap", name, material, face)
                box[:] = paint(material, p, face, np.stack([s, q], axis=-1), outfit, tuple(size))
    return img


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(img.astype(np.uint8), "RGBA").save(path)


def eyes():
    """White where the eyes are: drawn at full brightness in the colour of whatever looks out of them."""
    img = np.zeros((H * SCALE, W * SCALE, 4))
    (l, t, w, h), where = faces(0, 0, (8, 8, 8))["north"]
    s, q = np.meshgrid((np.arange(w * SCALE) + 0.5) / (w * SCALE), (np.arange(h * SCALE) + 0.5) / (h * SCALE))
    x, y = -4 + s * 8, -9 + q * 8
    for side in (-1, 1):
        d = np.hypot((x - side * 2.2) / 1.45, (y + 5.1) / 1.1)
        glow = np.where(d < 0.56, 1.0, np.clip(1.15 - d, 0, 1) * 0.55)
        box = img[t * SCALE:(t + h) * SCALE, l * SCALE:(l + w) * SCALE]
        box[..., :3] = np.maximum(box[..., :3], (glow * 255)[..., None])
        box[..., 3] = np.maximum(box[..., 3], (glow > 0.02) * 255)
    # the sphere's window lights up with them
    for face, ((l, t, w, h), _) in faces(46, 50, (2, 2, 4)).items():
        img[t * SCALE:(t + h) * SCALE, l * SCALE:(l + w) * SCALE] = 255
    return img


def colonist():
    """The free Ood's clothes laid out as a player skin (64 x 64), for Ring Realms' bodies; the head is OodShape's own."""
    src = Image.fromarray(texture(OUTFITS["free"]).astype(np.uint8), "RGBA").resize((W, H), Image.BOX)
    out = Image.new("RGBA", (64, 64))
    out.paste(src.crop((0, 16, 24, 32)), (16, 16))  # body
    for (u, v), (su, sv) in {(0, 16): (0, 34), (16, 48): (36, 34)}.items():  # legs, with the boot over the foot
        leg = src.crop((su, sv, su + 16, sv + 13))
        out.paste(leg, (u, v))
        boot = src.crop((su + 16 + 1, sv + 5, su + 16 + 17, sv + 8))
        out.paste(boot, (u, v + 13))
    for (u, v), (su, sv) in {(40, 16): (72, 16), (32, 48): (72, 30)}.items():  # arms are a pixel narrower: stretched
        arm = src.crop((su, sv, su + 14, sv + 13)).resize((16, 13), Image.NEAREST)
        out.paste(arm, (u, v))
        hand = src.crop((su + 28, sv + 3, su + 38, sv + 5)).resize((16, 3), Image.NEAREST)
        out.paste(hand, (u, v + 13))
    head = src.crop((0, 0, 32, 16))
    out.paste(head, (0, 0))
    return np.array(out).astype(float)


# ---------------------------------------------------------------- blocks and items

def tile(n, fn):
    y, x = np.mgrid[0:n, 0:n] / n
    return fn(x, y)


def wrapped(x, y, size, seed, octaves=3):
    """Tiling noise: walked round two circles."""
    tau = 2 * np.pi
    r = size / tau
    a = np.stack([np.cos(x * tau) * r + 9, np.sin(x * tau) * r + 9, np.cos(y * tau) * r + 9], -1)
    b = np.stack([np.sin(y * tau) * r + 5, np.cos(x * tau) * r + 5, np.cos(y * tau) * r + 5], -1)
    return (noise(a, 1, seed, octaves) + noise(b, 1, seed + 50, octaves)) / 2


def blocks():
    tex = os.path.join(ASSETS, "textures", "block", "ood")
    frames = []
    for k in range(8):  # the brain's folds, lit from inside by a pulse that runs over them
        def one(x, y, k=k):
            n = wrapped(x, y, 3, 3, 2)
            f = np.abs(np.sin((n + wrapped(x, y, 2, 11, 2) * 0.7) * 17))
            c = lerp(C(96, 40, 52), C(204, 126, 124), f * 1.4)
            c = lerp(c, C(244, 200, 190), (f - 0.72) * 1.8)
            pulse = 0.5 + 0.5 * np.sin(2 * np.pi * (k / 8 + wrapped(x, y, 2, 20) * 2))
            c = lerp(c, C(255, 176, 196), (0.35 - f) * pulse * 1.6)
            return np.concatenate([c, np.full(x.shape + (1,), 255.0)], -1)
        frames.append(tile(32, one))
    save(np.concatenate(frames, 0), os.path.join(tex, "brain.png"))
    with open(os.path.join(tex, "brain.png.mcmeta"), "w", newline="\n") as f:
        json.dump({"animation": {"frametime": 5, "interpolate": True}}, f)

    def metal(x, y):
        n = wrapped(x, y, 5, 70)
        c = lerp(C(126, 130, 138), C(84, 88, 98), n * 1.2)
        c = c * (1 + 0.05 * np.sin(y * 64 * np.pi))[..., None]
        edge = np.minimum(np.minimum(x, 1 - x), np.minimum(y, 1 - y))
        c = np.where((edge < 0.035)[..., None], C(62, 65, 74), c)
        c = np.where(((edge >= 0.035) & (edge < 0.07) & (y < 0.5))[..., None], C(166, 170, 178), c)
        for bx in (0.15, 0.85):
            for by in (0.15, 0.85):
                d = np.hypot(x - bx, y - by)
                c = np.where((d < 0.055)[..., None], C(178, 182, 188), c)
        return np.concatenate([c, np.full(x.shape + (1,), 255.0)], -1)

    def ring(on):
        def one(x, y):
            c = lerp(C(70, 74, 84), C(46, 48, 58), wrapped(x, y, 5, 71))
            band = np.abs((y * 4) % 1 - 0.5)
            lit = C(132, 220, 240) if on else C(66, 82, 90)
            c = lerp(c, lit, (0.26 - band) * 7)
            c = lerp(c, C(236, 252, 255) if on else lit, (0.11 - band) * 9)
            c = np.where((np.abs(x * 4 % 1 - 0.5) > 0.44)[..., None], C(58, 61, 70), c)
            return np.concatenate([c, np.full(x.shape + (1,), 255.0)], -1)
        return one
    save(tile(32, metal), os.path.join(tex, "damper_metal.png"))
    save(tile(32, ring(True)), os.path.join(tex, "damper_ring.png"))
    save(tile(32, ring(False)), os.path.join(tex, "damper_ring_off.png"))

    def box(a, b, t, **kw):
        faces_ = {f: {"texture": "#" + t} for f in ("north", "south", "east", "west", "up", "down")}
        return {"from": list(a), "to": list(b), "faces": faces_, **kw}

    def damper(rings):
        parts = [box((2, 0, 2), (14, 2, 14), "metal"), box((3, 2, 3), (13, 4, 13), "metal"),
                 box((6.5, 4, 6.5), (9.5, 24, 9.5), "metal")]
        for y, r in ((7, 4.5), (11.5, 4), (16, 3.5), (20.5, 3)):
            parts.append(box((8 - r, y, 8 - r), (8 + r, y + 2, 8 + r), "ring", shade=rings == "damper_ring_off"))
            if rings == "damper_ring":
                parts[-1]["neoforge_data"] = {"block_light": 13, "sky_light": 13}
        for x, z in ((3, 3), (11, 3), (3, 11), (11, 11)):  # stays up to the first ring
            parts.append(box((x + .5, 4, z + .5), (x + 1.5, 9, z + 1.5), "metal"))
        parts.append(box((7.25, 24, 7.25), (8.75, 28, 8.75), "metal"))
        for p in parts:  # each face takes its own size of texture, so nothing is stretched
            (x0, y0, z0), (x1, y1, z1) = p["from"], p["to"]
            for f, d in p["faces"].items():
                w, h = {"up": (x1 - x0, z1 - z0), "down": (x1 - x0, z1 - z0), "north": (x1 - x0, y1 - y0),
                        "south": (x1 - x0, y1 - y0)}.get(f, (z1 - z0, y1 - y0))
                top = 1 if d["texture"] == "#ring" else 0
                d["uv"] = [8 - min(w, 16) / 2, top, 8 + min(w, 16) / 2, top + min(h, 16)]
        return {"parent": "minecraft:block/block", "textures": {
            "metal": "tardis_rb:block/ood/damper_metal", "ring": "tardis_rb:block/ood/" + rings,
            "particle": "tardis_rb:block/ood/damper_metal"}, "elements": parts}

    def write(path, data):
        path = os.path.join(ASSETS, path + ".json")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", newline="\n") as f:
            json.dump(data, f, indent=1)
            f.write("\n")
    write("models/block/telepathic_damper", damper("damper_ring"))
    write("models/block/telepathic_damper_off", damper("damper_ring_off"))
    write("models/block/ood_brain", {"parent": "minecraft:block/cube_all",
                                     "textures": {"all": "tardis_rb:block/ood/brain"}})
    write("blockstates/telepathic_damper", {"variants": {
        "powered=false": {"model": "tardis_rb:block/telepathic_damper"},
        "powered=true": {"model": "tardis_rb:block/telepathic_damper_off"}}})
    write("blockstates/ood_brain", {"variants": {"": [
        {"model": "tardis_rb:block/ood_brain", "y": r} for r in (0, 90, 180, 270)]}})
    write("models/item/ood_brain", {"parent": "tardis_rb:block/ood_brain"})
    write("models/item/telepathic_damper", {"parent": "tardis_rb:block/telepathic_damper", "display": {
        "gui": {"rotation": [30, 225, 0], "translation": [0, -2.5, 0], "scale": [0.5, 0.5, 0.5]}}})
    for egg in ("ood_spawn_egg", "captive_ood_spawn_egg"):
        write("models/item/" + egg, {"parent": "minecraft:item/template_spawn_egg"})
    for item in ("translator_sphere", "telepathic_gauge"):
        write("models/item/" + item, {"parent": "minecraft:item/" + ("handheld" if "gauge" in item else "generated"),
                                      "textures": {"layer0": "tardis_rb:item/" + item}})


def items():
    n = 32
    y, x = np.mgrid[0:n, 0:n] + 0.5
    img = np.zeros((n, n, 4))

    def put(mask, c):
        img[mask, :3] = np.broadcast_to(c, img.shape[:2] + (3,))[mask] if np.ndim(c) > 1 else c
        img[mask, 3] = 255
    # the sphere: lit from the upper left, a glowing window, the cut end of its cord
    d = np.hypot(x - 15, y - 15)
    light = np.clip(1.05 - np.hypot(x - 10.5, y - 10) / 17, 0, 1)
    cord = (np.abs(np.hypot(x - 24, y - 20) - 6.5) < 1.6) & (y > 18) & (x > 19)
    put(cord, lerp(C(128, 62, 70), C(196, 120, 116), np.clip((26 - y) / 8, 0, 1)))
    put(d < 11.5, C(84, 92, 102))
    put(d < 10.6, lerp(C(126, 138, 148), C(248, 250, 250), light * 1.3))
    w = np.hypot(x - 15, y - 15.5)
    put(w < 5.8, C(92, 102, 112))
    put(w < 4.9, lerp(C(92, 178, 204), C(222, 248, 252), 1 - w / 5.2))
    save(img, os.path.join(ASSETS, "textures", "item", "translator_sphere.png"))
    # the gauge: a copper-cased dial on a grip
    img[:] = 0
    grip = (np.abs((x - 9) + (y - 23)) < 0) | (np.abs((x + y) - 32) < 3.4) & (y > 18) & (y < 30.5)
    put(grip, lerp(C(84, 56, 40), C(52, 34, 26), ((x - y) % 4 < 1.5) * 0.8))
    d = np.hypot(x - 19, y - 12)
    put(d < 10.8, C(92, 50, 34))
    put(d < 9.9, lerp(C(166, 94, 64), C(232, 158, 116), np.clip(1.2 - np.hypot(x - 14, y - 7) / 12, 0, 1)))
    put(d < 7.6, C(60, 40, 36))
    put(d < 6.9, lerp(C(214, 224, 220), C(168, 184, 184), np.clip(np.hypot(x - 17, y - 9) / 10, 0, 1)))
    a = np.arctan2(12 - y, x - 19)
    for i, c in enumerate((C(96, 178, 196), C(96, 178, 196), C(216, 162, 66), C(196, 58, 46))):
        lo = np.pi - (i + 1) * np.pi / 4
        put((d > 4.6) & (d < 6.6) & (a > lo + 0.09) & (a < lo + np.pi / 4 - 0.09) & (y < 12.5), c)
    t = np.clip(((x - 19) * -0.62 + (y - 12.5) * -0.78) / 5.4, 0, 1)
    put(np.hypot(x - (19 - 0.62 * 5.4 * t), y - (12.5 - 0.78 * 5.4 * t)) < 0.75, C(40, 30, 34))
    put(np.hypot(x - 19, y - 12.5) < 1.5, C(120, 66, 46))
    save(img, os.path.join(ASSETS, "textures", "item", "telepathic_gauge.png"))
    # song sight, the effect: a mind as a light, the song spreading from it in rings
    n = 18
    y, x = np.mgrid[0:n, 0:n] + 0.5
    img = np.zeros((n, n, 4))
    d = np.hypot(x - 9, y - 9)
    for r, c in ((7.4, C(70, 116, 150)), (4.9, C(122, 176, 204))):
        ring = (np.abs(d - r) < 0.62) & (np.abs(np.sin(np.arctan2(y - 9, x - 9) * 2 + r)) > 0.35)
        put(ring, c)
    put(d < 2.9, C(170, 214, 232))
    put(d < 1.6, C(250, 240, 226))
    save(img, os.path.join(ASSETS, "textures", "mob_effect", "song_sight.png"))


# ---------------------------------------------------------------- the Java

def number(v):
    return ("%.3f" % v).rstrip("0").rstrip(".") + "F"


def java():
    out = ["package com.porcupinestudios.tardisrb.creature.ood.client;", "",
           "import net.minecraft.client.model.geom.PartPose;",
           "import net.minecraft.client.model.geom.builders.CubeDeformation;",
           "import net.minecraft.client.model.geom.builders.CubeListBuilder;",
           "import net.minecraft.client.model.geom.builders.LayerDefinition;",
           "import net.minecraft.client.model.geom.builders.MeshDefinition;",
           "import net.minecraft.client.model.geom.builders.PartDefinition;", "",
           "/** The Ood's boxes. Written by {@code tardis/tools/ood_art.py}, which paints the textures on the same boxes: change"
           " it there. */", "final class OodShape {",
           "    /** Joints in each of the face's tendrils, and how far each leans outwards at rest. */",
           "    static final int[] TENDRILS = {%s};" % ", ".join(str(t[3]) for t in TENDRILS),
           "    static final float[] LEAN = {%s};" % ", ".join(number(t[4]) for t in TENDRILS),
           "    static final int CORD = %d;" % CORD, "", "    private OodShape() {}", ""]

    def body(names, method, doc):
        lines = ["    /** %s */" % doc, "    static LayerDefinition %s() {" % method,
                 "        MeshDefinition mesh = new MeshDefinition();", "        PartDefinition root = mesh.getRoot();"]
        parents = {PARTS[n][0] for n in names}
        for n in names:
            parent, pivot, boxes = PARTS[n]
            head = "        " + ("PartDefinition %s = " % n if n in parents else "") + "%s.addOrReplaceChild(\"%s\"," % (
                parent or "root", n)
            lines.append(head + " CubeListBuilder.create()")
            for _, u, v, o, s, g in boxes:
                lines.append("                .texOffs(%d, %d).addBox(%s, %s)" % (
                    u, v, ", ".join(number(k) for k in o + s), "new CubeDeformation(%s)" % number(g)))
            lines[-1] += ","
            lines.append("                PartPose.offset(%s));" % ", ".join(number(k) for k in pivot))
        return lines + ["        return LayerDefinition.create(mesh, %d, %d);" % (W, H), "    }"]
    out += body(list(PARTS), "whole", "The whole Ood.")
    out.append("")
    heads = [n for n in PARTS if n == "head" or n.startswith("tendril")]
    out += body(heads, "head", "The head alone, for colonists (API {@code ColonistHeads}).")
    out.append("}")
    with open(os.path.join(MAIN, "java", "com", "porcupinestudios", "tardisrb", "creature", "ood", "client",
                           "OodShape.java"), "w", newline="\n") as f:
        f.write("\n".join(out) + "\n")


if __name__ == "__main__":
    for name_, outfit_ in OUTFITS.items():
        save(texture(outfit_), os.path.join(ENTITY, name_ + ".png"))
    save(eyes(), os.path.join(ENTITY, "eyes.png"))
    save(colonist(), os.path.join(ENTITY, "colonist.png"))
    blocks()
    items()
    java()
