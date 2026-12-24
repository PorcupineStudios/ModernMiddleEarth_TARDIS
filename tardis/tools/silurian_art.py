#!/usr/bin/env python3
"""Paints the Silurians' textures and writes the block and item files that only follow from their names.

    python3 tardis/tools/silurian_art.py        (from the repository root; needs Pillow and numpy)

Skins are painted box by box from the same layout as creature/silurian/client/SilurianModel and RaptorModel: scales,
light from above, darker edges, then the details (faces, straps, seams). Everything is seeded: the same script makes
the same pictures. Our own art throughout.
"""
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSETS = RES / "assets/tardis_rb"
DATA = RES / "data"
MOD = "tardis_rb"


def rng(*key):
    return np.random.default_rng(abs(hash_(*key)))


def hash_(*key):
    h = 2166136261
    for c in "/".join(map(str, key)):
        h = (h ^ ord(c)) * 16777619 & 0xFFFFFFFF
    return h


def col(c, a=255):
    return np.array([*c, a], float)


def mix(a, b, t):
    return tuple(x + (y - x) * t for x, y in zip(a, b))


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA").save(path)


# ---------------------------------------------------------------------------------------------- skins

LIGHT = {"top": 1.18, "front": 1.0, "back": 0.9, "right": 0.88, "left": 0.88, "bottom": 0.66}


def faces(u, v, w, h, d):
    """A box's faces on the texture: x, y, width, height."""
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}


def scales(x, y, size=3):
    """Brightness of overlapping scales: rows offset by half, each lit at its top and dark under its rim."""
    row = y // 2
    sx = (x + (row % 2) * (size // 2 + 1)) % size
    return 1.0 + (0.09 if y % 2 == 0 and sx else 0) - (0.13 if y % 2 == 1 and sx == 0 else 0) - (0.05 if sx == 0 else 0)


def paint(img, box, material, name):
    """Fills every face of a box from material(face, x, y, w, h, rand) -> colour, with light and worn edges."""
    r = rng(name, *box)
    for face, (fx, fy, fw, fh) in faces(*box).items():
        for y in range(fh):
            for x in range(fw):
                c = material(face, x, y, fw, fh, r)
                if c is None:
                    continue
                k = LIGHT[face]
                if face not in ("top", "bottom"):
                    k *= 1.07 - 0.2 * y / max(1, fh - 1)
                if x in (0, fw - 1) and fw > 3:
                    k *= 0.93
                img[fy + y, fx + x] = [*(min(255, v * k) for v in c[:3]), 255]


def skin(back, belly, stripe):
    def m(face, x, y, w, h, r):
        c = back
        if face in ("front", "bottom"):
            edge = abs(x - (w - 1) / 2) / max(1, w / 2)
            c = mix(belly, back, min(1, edge ** 1.5 * 1.1))
        if face in ("back", "top", "right", "left") and (y * 2 + (x % 5)) % 7 == 0:
            c = mix(c, stripe, 0.55)
        k = scales(x, y) * (1 + r.normal(0, 0.035))
        return tuple(v * k for v in c)
    return m


def cloth(base, trim, fold=4):
    def m(face, x, y, w, h, r):
        k = 1 + 0.10 * math.sin((x + 0.5) * 2 * math.pi / fold) + r.normal(0, 0.025)
        c = trim if y >= h - 1 or (face == "front" and x in (w // 2 - 1, w // 2) and w >= 6) else base
        if c is trim and (x + y) % 2:
            k *= 0.86
        return tuple(v * k for v in c)
    return m


def plate(base, edge):
    """Lacquered armour in overlapping bands with stitched edges."""
    def m(face, x, y, w, h, r):
        band = y % 3
        k = {0: 1.2, 1: 1.0, 2: 0.7}[band] * (1 + r.normal(0, 0.03))
        c = base
        if band == 1 and x % 3 == 1:
            c = edge
        if y == 0 or face == "top" and (x in (0, w - 1)):
            c = mix(edge, base, 0.25)
        return tuple(v * k for v in c)
    return m


def netting(under, cord):
    """The open net shirt they wear, over skin."""
    def m(face, x, y, w, h, r):
        on = (x + y) % 4 == 0 or (x - y) % 4 == 0
        skin = under(face, x, y, w, h, r)
        c = mix(skin, cord, 0.55) if on else skin
        k = 1 + r.normal(0, 0.03)
        return tuple(v * k for v in c)
    return m


def put(img, x, y, c):
    img[y, x] = [*c, 255]


HEAD = (0, 0, 8, 8, 8)
MASK = (32, 0, 8, 9, 8)


def face_details(img, iris, lip, dark):
    fx, fy, _, _ = faces(*HEAD)["front"]
    for x0 in (1, 5):
        put(img, fx + x0, fy + 3, dark)
        put(img, fx + x0 + 1, fy + 3, dark)
        inner = x0 + 1 if x0 == 1 else x0
        outer = x0 if x0 == 1 else x0 + 1
        put(img, fx + outer, fy + 4, iris)
        put(img, fx + inner, fy + 4, (22, 16, 8))
    for x in (3, 4):
        put(img, fx + x, fy + 5, mix(lip, dark, 0.35))
    for x in range(2, 6):
        put(img, fx + x, fy + 6, mix(dark, lip, 0.25))
    put(img, fx + 1, fy + 6, mix(dark, lip, 0.6))
    put(img, fx + 6, fy + 6, mix(dark, lip, 0.6))
    # cheek folds
    for y in (5, 6):
        put(img, fx, fy + y, mix(dark, lip, 0.4))
        put(img, fx + 7, fy + y, mix(dark, lip, 0.4))


def mask_details(img, glow):
    """Grey bone mask: a ridge down the middle, slanted eye slots, vents at the jaw."""
    bone, seam = (138, 142, 130), (58, 62, 56)

    def m(face, x, y, w, h, r):
        c = bone
        if face == "front":
            if x in (3, 4):
                c = mix(bone, (190, 192, 176), 0.6)
            if y >= 7 and x % 2 == 0:
                c = seam
            if abs(x - 3.5) > 1 and y == 2 + int(abs(x - 3.5) < 2.5):
                c = seam
        elif face in ("right", "left"):
            c = seam if (x + y) % 5 == 0 else bone
        elif face in ("back", "top"):
            c = mix(bone, seam, 0.5 if y % 3 == 0 else 0.1)
        k = 1 + r.normal(0, 0.045)
        return tuple(v * k for v in c)
    paint(img, MASK, m, "mask")
    fx, fy, _, _ = faces(*MASK)["front"]
    for x in (1, 2, 5, 6):
        put(img, fx + x, fy + 4, glow if x in (2, 5) else mix(glow, (40, 10, 0), 0.45))
        put(img, fx + x, fy + 5, (30, 24, 20))
    paint(img, (64, 12, 2, 5, 2), lambda f, x, y, w, h, r: tuple(v * (1.1 - 0.05 * y) for v in (168, 170, 154)), "beak")


def silurian(name, back, belly, stripe, iris, garment, trim, armoured):
    img = np.zeros((128, 128, 4))
    hide = skin(back, belly, stripe)
    dark = mix(back, (10, 14, 8), 0.72)
    paint(img, HEAD, hide, name)
    paint(img, (64, 0, 2, 3, 9), skin(mix(back, stripe, 0.5), stripe, dark), name)
    paint(img, (86, 0, 1, 2, 8), skin(mix(back, stripe, 0.4), stripe, dark), name)
    paint(img, (104, 0, 1, 4, 3), lambda f, x, y, w, h, r: mix(stripe, dark, 0.5 if (x + y) % 2 else 0.1), name)
    paint(img, (112, 8, 7, 1, 1), skin(mix(back, dark, 0.25), back, dark), name)
    paint(img, (112, 0, 2, 2, 1), lambda f, x, y, w, h, r: ((214, 60, 34) if x != y else (120, 20, 22)) if f == "front" else dark, name)
    paint(img, (0, 64, 1, 1, 10), lambda f, x, y, w, h, r: mix((196, 70, 92), (120, 30, 60), (x % 3) / 3), name)
    face_details(img, iris, belly, dark)
    mask_details(img, (255, 120, 40))
    if armoured:
        shirt = netting(hide, mix(garment, (20, 20, 16), 0.45))
        paint(img, (0, 32, 8, 12, 4), shirt, name)
        paint(img, (40, 48, 8, 7, 4), plate(garment, trim), name)
        paint(img, (0, 48, 5, 4, 5), plate(garment, trim), name)
        paint(img, (24, 48, 4, 6, 1), plate(garment, trim), name)
        limb = netting(hide, mix(garment, (20, 20, 16), 0.45))
        trousers = cloth(mix(garment, (24, 26, 22), 0.62), mix(garment, (24, 26, 22), 0.4), 5)
    else:
        paint(img, (0, 32, 8, 12, 4), cloth(garment, trim), name)
        paint(img, (88, 32, 8, 12, 4), cloth(mix(garment, (0, 0, 0), 0.08), trim), name)
        limb = cloth(garment, trim)
        trousers = cloth(mix(garment, (20, 18, 14), 0.5), garment, 5)

    def arm(f, x, y, w, h, r):
        # hands and forearms are bare, with a bracer over the wrist
        if y >= 9 or f == "bottom":
            return hide(f, x, y, w, h, r)
        if y in (7, 8):
            return tuple(v * (1.1 if y == 7 else 0.8) for v in trim)
        return limb(f, x, y, w, h, r)

    def leg(f, x, y, w, h, r):
        if y >= 9:
            return tuple(v * (1 + r.normal(0, 0.05)) for v in (mix(trim, (30, 24, 18), 0.6) if y == 9 else (52, 44, 34)))
        return trousers(f, x, y, w, h, r)

    for u in (24, 40):
        paint(img, (u, 32, 4, 12, 4), arm, name + str(u))
    for u in (56, 72):
        paint(img, (u, 32, 4, 12, 4), leg, name + str(u))
    # belt
    for f, (fx, fy, fw, fh) in faces(0, 32, 8, 12, 4).items():
        if f in ("front", "back", "left", "right"):
            for x in range(fw):
                put(img, fx + x, fy + 9, mix(trim, (40, 26, 12), 0.45))
                if armoured:
                    put(img, fx + x, fy + 10, (46, 36, 26))
    save(img, ASSETS / f"textures/entity/silurian/{name}.png")


def colonist():
    """A Silurian on the player's body layout (64 x 64), for Ring Realms' colonists."""
    img = np.zeros((64, 64, 4))
    back, belly, stripe, garment, trim = (92, 124, 72), (200, 192, 134), (62, 76, 44), (120, 104, 74), (72, 108, 98)
    hide = skin(back, belly, stripe)
    paint(img, (0, 0, 8, 8, 8), hide, "colonist")
    face_details(img, (236, 200, 76), belly, mix(back, (10, 14, 8), 0.72))
    paint(img, (16, 16, 8, 12, 4), cloth(garment, trim), "colonist")
    for u, v in ((40, 16), (32, 48)):
        paint(img, (u, v, 4, 12, 4), lambda f, x, y, w, h, r: (hide if y >= 7 or f == "bottom" else cloth(garment, trim))(f, x, y, w, h, r), "colonist")
    for u, v in ((0, 16), (16, 48)):
        paint(img, (u, v, 4, 12, 4), lambda f, x, y, w, h, r: (52, 44, 34) if y >= 9 or f == "bottom" else
              cloth(mix(garment, (20, 18, 14), 0.5), garment, 5)(f, x, y, w, h, r), "colonist")
    save(img, ASSETS / "textures/entity/silurian/colonist.png")


def silurian_eyes():
    img = np.zeros((128, 128, 4))
    fx, fy, _, _ = faces(*HEAD)["front"]
    put(img, fx + 1, fy + 4, (96, 76, 18))
    put(img, fx + 6, fy + 4, (96, 76, 18))
    fx, fy, _, _ = faces(*MASK)["front"]
    for x in (2, 5):
        put(img, fx + x, fy + 4, (230, 100, 30))
    fx, fy, _, _ = faces(112, 0, 2, 2, 1)["front"]
    for x in range(2):
        for y in range(2):
            put(img, fx + x, fy + y, (120, 18, 10) if (x + y) % 2 else (56, 8, 6))
    save(img, ASSETS / "textures/entity/silurian/eyes.png")


def raptor():
    img = np.zeros((128, 128, 4))
    back, belly, stripe, dark = (92, 104, 58), (196, 172, 118), (52, 44, 28), (34, 30, 22)

    def hide(face, x, y, w, h, r):
        c = back
        t = y / max(1, h - 1)
        if face in ("left", "right"):
            c = mix(back, belly, max(0, t - 0.45) * 1.6)
            if (x + int(1.2 * math.sin(y * 0.9))) % 5 == 0 and t < 0.65:
                c = mix(c, stripe, 0.75)
        elif face in ("bottom", "front"):
            c = mix(belly, back, 0.12)
        elif face == "top":
            c = mix(back, stripe, 0.75 if y % 4 == 0 else 0.15)
        else:
            c = mix(back, stripe, 0.6 if y % 4 == 0 else 0)
        k = scales(x, y, 3) * (1 + r.normal(0, 0.04))
        return tuple(v * k for v in c)

    def limb(face, x, y, w, h, r):
        c = mix(back, dark, 0.05 + 0.4 * y / max(1, h - 1))
        if y % 3 == 0 and face != "front":
            c = mix(c, stripe, 0.6)
        k = scales(x, y, 3) * (1 + r.normal(0, 0.04))
        return tuple(v * k for v in c)

    def horn(face, x, y, w, h, r):
        return mix((206, 192, 158), dark, y / max(1, h))

    def crest(face, x, y, w, h, r):
        return tuple(v * (0.85 + 0.3 * ((x + y) % 2)) for v in mix((186, 82, 40), stripe, y / max(1, h)))

    def claw_foot(face, x, y, w, h, r):
        if face == "front" or face in ("left", "right") and (x < 2 if face == "left" else x > w - 3):
            return (44, 38, 30)
        return limb("front", x, y, w, h, r)

    for box in [(0, 0, 8, 9, 15), (46, 0, 4, 11, 5), (64, 0, 5, 5, 5), (64, 10, 4, 3, 6), (0, 26, 5, 6, 10), (30, 26, 3, 3, 14)]:
        paint(img, box, hide, "raptor")
    for box in [(0, 44, 4, 10, 6), (66, 26, 2, 6, 2), (20, 44, 2, 9, 3)]:
        paint(img, box, limb, "raptor")
    paint(img, (84, 0, 3, 1, 8), lambda f, x, y, w, h, r: (150, 62, 62) if f == "top" else hide("bottom", x, y, w, h, r), "jaw")
    paint(img, (0, 60, 1, 2, 13), crest, "ridge")
    paint(img, (106, 0, 1, 2, 7), crest, "crest")
    paint(img, (74, 26, 2, 2, 5), claw_foot, "hand")
    paint(img, (30, 44, 3, 2, 7), claw_foot, "foot")
    paint(img, (50, 44, 1, 3, 2), horn, "claw")
    # eyes on the sides of the skull; teeth along the snout
    for f, xs in (("right", (3, 4)), ("left", (0, 1))):
        fx, fy, _, _ = faces(64, 0, 5, 5, 5)[f]
        put(img, fx + xs[0], fy + 1, (226, 170, 40) if f == "right" else (18, 14, 8))
        put(img, fx + xs[1], fy + 1, (18, 14, 8) if f == "right" else (226, 170, 40))
        for x in xs:
            put(img, fx + x, fy, dark)
        fx, fy, fw, _ = faces(64, 10, 4, 3, 6)[f]
        for x in range(fw):
            put(img, fx + x, fy + 2, (222, 212, 184) if x % 2 else dark)
    fx, fy, fw, _ = faces(64, 10, 4, 3, 6)["front"]
    put(img, fx, fy + 1, dark)
    put(img, fx + 3, fy + 1, dark)
    for x in range(fw):
        put(img, fx + x, fy + 2, (222, 212, 184) if x % 2 else dark)
    save(img, ASSETS / "textures/entity/silurian/raptor.png")


def mask_layer():
    """The mask worn by a player: vanilla's helmet layout, 64 x 32."""
    img = np.zeros((128, 128, 4))
    mask_details(img, (255, 120, 40))
    out = np.zeros((32, 64, 4))
    for face, (fx, fy, fw, fh) in faces(0, 0, 8, 8, 8).items():
        sx, sy, _, _ = faces(*MASK)[face]
        for y in range(fh):
            for x in range(fw):
                out[fy + y, fx + x] = img[sy + y + (1 if face == "front" and y > 5 else 0), sx + x]
    save(out, ASSETS / "textures/models/armor/silurian_mask_layer_1.png")


# ---------------------------------------------------------------------------------------------- blocks

TEAL, TEAL_DARK, TEAL_LIGHT = (74, 96, 88), (36, 50, 46), (112, 136, 122)
BRONZE = (150, 112, 58)


def tile(fn, name, size=16, frames=1):
    img = np.zeros((size * frames, size, 4))
    r = rng(name)
    for f in range(frames):
        for y in range(size):
            for x in range(size):
                c = fn(x, y, r, f)
                if c is not None:
                    img[f * size + y, x] = c if len(c) == 4 else [*c, 255]
    save(img, ASSETS / f"textures/block/silurian/{name}.png")
    if frames > 1:
        meta = ASSETS / f"textures/block/silurian/{name}.png.mcmeta"
        meta.write_text(json.dumps({"animation": {"frametime": 3, "interpolate": True}}, indent=2) + "\n")


def shade(c, k):
    return tuple(min(255, v * k) for v in c)


def soft(name, cell=4):
    """Smooth mottling that wraps round the tile, so big walls don't look flat."""
    n = 16 // cell
    g = rng("soft", name).random((n, n))

    def at(x, y):
        fx, fy = x / cell, y / cell
        x0, y0 = int(fx) % n, int(fy) % n
        tx, ty = fx % 1, fy % 1
        a = g[y0, x0] * (1 - tx) + g[y0, (x0 + 1) % n] * tx
        b = g[(y0 + 1) % n, x0] * (1 - tx) + g[(y0 + 1) % n, (x0 + 1) % n] * tx
        return a * (1 - ty) + b * ty
    return at


def blocks():
    mottle = soft("stone")

    def stone(x, y, r, f):
        # courses of big scales, each block pointed at its foot
        row = y // 8
        sx, sy = (x + row * 4) % 8, y % 8
        foot = 7 - abs(sx - 3.5) * 0.55
        k = 0.82 + 0.3 * mottle(x, y) + r.normal(0, 0.025)
        if sy >= foot or sx == 0 and sy < 6:
            return shade(TEAL_DARK, k)
        if sy == 0 or sx == 1:
            k *= 1.16
        if sy >= foot - 1:
            k *= 0.8
        return shade(TEAL, k)
    tile(stone, "stone")

    def tiles(x, y, r, f):
        k = 0.82 + 0.3 * mottle((x + 5) % 16, (y + 9) % 16) + r.normal(0, 0.02)
        a, b = (x + y) % 8, (x - y) % 8
        if a == 0 or b == 0:
            return shade(TEAL_DARK, k)
        if a == 1 or b == 7:
            k *= 1.12
        if a == 4 and b == 4:
            return shade(BRONZE, k)
        return shade(mix(TEAL, (58, 66, 66), 0.5), k)
    tile(tiles, "tiles")

    def pillar(x, y, r, f):
        k = 0.85 + 0.25 * mottle(x, y) + r.normal(0, 0.02)
        if x in (0, 15):
            return shade(TEAL_DARK, k)
        if x in (3, 12):
            return shade(BRONZE, k * (1.15 if y % 4 else 0.7))
        round_ = 1.15 - abs(x - 7) * 0.05
        return shade(TEAL_LIGHT if (y + abs(x - 7)) % 5 == 0 else TEAL, k * round_)
    tile(pillar, "pillar")

    def pillar_top(x, y, r, f):
        d = max(abs(x - 7.5), abs(y - 7.5))
        return shade(BRONZE if 4 <= d < 5 else TEAL_DARK if d > 7 else TEAL, 0.95 + r.normal(0, 0.04))
    tile(pillar_top, "pillar_top")

    glowm = soft("glow")

    def lamp(x, y, r, f):
        if x in (0, 15) or y in (0, 15):
            return shade(TEAL_DARK, 1)
        row = y // 5
        sx = (x + row * 3) % 5
        if sx == 0 or y % 5 == 0:
            return shade((120, 62, 20), 1)
        hot = 1 - math.hypot(x - 7.5, y - 7.5) / 13
        return mix((214, 118, 34), (255, 226, 148), min(1, hot * 0.9 + 0.3 * glowm(x, y) - 0.1))
    tile(lamp, "lamp")

    def grass(x, y, r, f):
        k = 0.8 + 0.35 * mottle(x, y) + r.normal(0, 0.09)
        return shade(mix((52, 92, 120), (86, 150, 168), r.random() ** 2), k)
    tile(grass, "blue_grass_top")

    def grass_side(x, y, r, f):
        edge = 3 + hash_("edge", x) % 3
        if y < edge:
            return grass(x, y, r, f)
        return shade(mix((98, 74, 54), (122, 94, 68), r.random()), 0.85 + 0.25 * mottle(x, y))
    tile(grass_side, "blue_grass_side")

    def barrier(x, y, r, f):
        # a lattice of light, a slow wave running up it
        row = y // 4
        sx = (x + row * 2) % 4
        line = sx == 0 or y % 4 == 0
        wave = 0.5 + 0.5 * math.sin((y + f * 2) * math.pi / 8)
        return [70 + 70 * wave, 200 + 30 * wave, 130 + 30 * wave, (70 if line else 22) + 45 * wave]
    tile(barrier, "barrier", frames=8)

    def metal(x, y, r, f):
        k = 0.85 + 0.25 * mottle(x, y) + r.normal(0, 0.03)
        if x % 8 == 0 or y % 8 == 0:
            return shade((44, 40, 34), k)
        return shade((112, 92, 62), k * (1.15 if x % 8 == 1 or y % 8 == 1 else 1))
    tile(metal, "bronze")

    def ring(x, y, r, f):
        d = math.hypot(x - 7.5, y - 7.5)
        if 4.4 < d < 5.6:
            return (150, 240, 210)
        if d < 2:
            return (210, 255, 236)
        return metal(x, y, r, f) if d >= 5.6 else shade((40, 62, 58), 1 - 0.05 * d)
    tile(ring, "lift_top")

    def crystal(tint):
        def at(x, y, r, f):
            v = abs((x * 2 + y) % 9 - 4) / 4
            return mix(shade(tint, 0.55), mix(tint, (255, 255, 255), 0.5), v * 0.8 + 0.2 * mottle(x, y))
        return at
    for phase, tint in PHASES.items():
        tile(crystal(tint), f"core_{phase}")

    def egg(x, y, r, f):
        k = 0.85 + 0.25 * mottle(x, y)
        return shade((78, 96, 62) if hash_("spot", x // 2, y // 2) % 4 else (142, 120, 70), k * scales(x, y))
    tile(egg, "egg")
    for i in (1, 2):
        def cracked(x, y, r, f, n=i):
            path = 7 + int(3 * math.sin(y * 1.7))
            if y < 6 * n and (x == path or n == 2 and x == (path + 5) % 16):
                return (232, 150, 60)
            return egg(x, y, r, f)
        tile(cracked, f"egg_{i}")

    # the pod's front: a sleeper behind cloudy glass, two blocks tall, or only light
    for full in (True, False):
        img = np.zeros((32, 16, 4))
        r = rng("pod", full)
        for y in range(32):
            for x in range(16):
                d = math.hypot((x - 7.5) / 6.3, max(0, abs(y - 15.5) - 9) / 6.3)
                if d > 1:
                    img[y, x] = [*metal(x, y % 16, r, 0), 255]
                    continue
                glass = mix((58, 98, 84), (120, 176, 140), 0.5 + 0.5 * math.sin((x + y) * 0.45)) if full else \
                    mix((22, 34, 32), (44, 66, 60), 0.5 + 0.5 * math.sin((x + y) * 0.45))
                c = glass
                if full:
                    head = math.hypot((x - 7.5) / 2.6, (y - 8) / 3.2) < 1
                    trunk = 11 <= y < 22 and abs(x - 7.5) < 4.2 - (y - 11) * 0.08
                    legs = y >= 22 and 0.4 < abs(x - 7.5) < 3
                    if head or trunk or legs:
                        c = mix(glass, (34, 48, 34) if not head else (74, 104, 62), 0.62)
                    if y == 8 and x in (6, 9):
                        c = (20, 26, 18)
                    if trunk and y in (15, 16) and abs(x - 7.5) < 3.5:
                        c = mix(glass, (86, 112, 70), 0.6)
                if d > 0.86:
                    c = shade(c, 0.6)
                if x - y % 32 // 2 in (1, 2) and d < 0.85:
                    c = mix(c, (220, 240, 226), 0.3)
                img[y, x] = [*c, 255]
        name = "pod_full" if full else "pod_empty"
        for part, at in (("upper", 0), ("lower", 16)):
            save(img[at:at + 16], ASSETS / f"textures/block/silurian/{name}_{part}.png")


PHASES = {"sleeping": (92, 112, 168), "dormant": (84, 156, 128), "stirring": (226, 164, 58), "awake": (226, 62, 40)}


# ---------------------------------------------------------------------------------------------- items

def icon(name, rows, colours):
    """A drawn icon: a letter per pixel, looked up in colours; '.' is nothing. Outlined dark where it meets nothing."""
    img = np.zeros((16, 16, 4))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                img[y, x] = [*colours[ch], 255]
    save(img, ASSETS / f"textures/item/{name}.png")


def items():
    bone = {"o": (40, 42, 38), "b": (146, 150, 136), "l": (192, 194, 178), "d": (92, 96, 86), "e": (255, 130, 44), "k": (24, 18, 14)}
    icon("warrior_mask", ["................", "....oooooooo....", "...oblbllbbdo...", "..obbblllbbbdo..", "..obdbbllbbdbo..",
                          "..obbdbllbdbbo..", "..odkkdlldkkdo..", "..obekbllbkebo..", "..obbkbllbkbbo..", "...obbbllbbdo...",
                          "...obdbllbddo...", "....odkbbkdo....", "....odkddkdo....", ".....odkkdo.....", "......oooo......",
                          "................"], bone)
    seal = {"o": (44, 30, 14), "b": (150, 112, 58), "l": (206, 166, 92), "g": (74, 150, 116), "w": (170, 236, 200), "d": (100, 72, 34)}
    icon("treaty_seal", ["................", ".....oooooo.....", "...oolbbbbboo...", "..olbbooooobdo..", "..olboggggobdo..",
                         ".olboggwwggobdo.", ".olbogwggwgobdo.", ".olbogwggwgobdo.", ".obboggwwggobdo.", ".obbbogwwgobbdo.",
                         "..obbbowwobbdo..", "..obbbbwwbbbdo..", "...oobbbbbddo...", ".....oodddo.....", ".......ooo......",
                         "................"], seal)
    sac = {"o": (34, 46, 22), "g": (92, 142, 60), "l": (168, 206, 96), "d": (62, 96, 44), "p": (188, 84, 104), "q": (128, 48, 72)}
    icon("venom_sac", ["................", "......oqqo......", "......qppq......", ".....oqppqo.....", "....odgppgdo....",
                       "...odggggggdo...", "..odgllgggggdo..", "..oglllggggggo..", "..oglggggdgggo..", "..ogggggdgggdo..",
                       "..odggdggggddo..", "...odggggggdo...", "....oddggddo....", "......oooo......", "................",
                       "................"], sac)
    vial = {"o": (40, 48, 46), "c": (134, 92, 52), "g": (186, 214, 208), "a": (238, 170, 60), "l": (255, 220, 136), "d": (190, 112, 34)}
    icon("silurian_antidote", ["................", "......occo......", "......occo......", ".....oggggo.....", "......ogo.......",
                               "......oggo......", ".....oggggo.....", "....ogggggo.....", "...oglaaaado....", "...olaaaaado....",
                               "...olaalaado....", "...oaaaaaddo....", "...odaaadddo....", "....oddddoo.....", ".....oooo.......",
                               "................"], vial)
    # the heat ray is a model of boxes: one small sheet of its materials
    img = np.zeros((16, 16, 4))
    r = rng("ray")
    for y in range(16):
        for x in range(16):
            c = (58, 62, 56) if x < 8 and y < 8 else (150, 112, 58) if y < 8 else (255, 140 + 40 * (x % 2), 50) if x < 8 else (96, 74, 52)
            img[y, x] = [*shade(c, 0.9 + 0.2 * ((x + y) % 3 == 0) + r.normal(0, 0.03)), 255]
    save(img, ASSETS / "textures/item/heat_ray.png")


# ---------------------------------------------------------------------------------------------- files

def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


def tex(name):
    return f"{MOD}:block/silurian/{name}"


def box(a, b, texture, up=None, down=None, faces_=None):
    """One element with the same texture all round; uvs follow the box, so nothing is stretched."""
    x0, y0, z0 = a
    x1, y1, z1 = b
    uv = {"north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0], "west": [z0, 16 - y1, z1, 16 - y0],
          "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0], "up": [x0, z0, x1, z1], "down": [x0, 16 - z1, x1, 16 - z0]}
    out = {}
    for f, u in uv.items():
        t = {"up": up, "down": down}.get(f) or (faces_ or {}).get(f) or texture
        out[f] = {"uv": u, "texture": "#" + t}
    return {"from": list(a), "to": list(b), "faces": out}


def models():
    m = ASSETS / "models"
    s = ASSETS / "blockstates"
    for name, t in (("silurian_stone", "stone"), ("silurian_tiles", "tiles"), ("silurian_lamp", "lamp")):
        write(m / f"block/{name}.json", {"parent": "block/cube_all", "textures": {"all": tex(t)}})
        write(s / f"{name}.json", {"variants": {"": {"model": f"{MOD}:block/{name}"}}})
    write(m / "block/blue_grass.json", {"parent": "block/cube_bottom_top", "textures": {
        "top": tex("blue_grass_top"), "side": tex("blue_grass_side"), "bottom": "minecraft:block/dirt"}})
    write(s / "blue_grass.json", {"variants": {"": [{"model": f"{MOD}:block/blue_grass", "y": y} for y in (0, 90, 180, 270)]}})
    write(m / "block/silurian_pillar.json", {"parent": "block/cube_column", "textures": {"end": tex("pillar_top"), "side": tex("pillar")}})
    write(s / "silurian_pillar.json", {"variants": {"axis=y": {"model": f"{MOD}:block/silurian_pillar"},
                                                    "axis=z": {"model": f"{MOD}:block/silurian_pillar", "x": 90},
                                                    "axis=x": {"model": f"{MOD}:block/silurian_pillar", "x": 90, "y": 90}}})
    three = {"bottom": tex("stone"), "top": tex("stone"), "side": tex("stone")}
    write(m / "block/silurian_slab.json", {"parent": "block/slab", "textures": three})
    write(m / "block/silurian_slab_top.json", {"parent": "block/slab_top", "textures": three})
    write(s / "silurian_slab.json", {"variants": {"type=bottom": {"model": f"{MOD}:block/silurian_slab"},
                                                  "type=top": {"model": f"{MOD}:block/silurian_slab_top"},
                                                  "type=double": {"model": f"{MOD}:block/silurian_stone"}}})
    for suffix, parent in (("", "stairs"), ("_inner", "inner_stairs"), ("_outer", "outer_stairs")):
        write(m / f"block/silurian_stairs{suffix}.json", {"parent": f"block/{parent}", "textures": three})
    turn = {"east": 0, "south": 90, "west": 180, "north": 270}
    variants = {}
    for facing, base in turn.items():
        for half in ("bottom", "top"):
            for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                y = base
                if half == "bottom" and shape.endswith("left"):
                    y += 270
                if half == "top" and shape.endswith("right"):
                    y += 90
                v = {"model": f"{MOD}:block/silurian_stairs" + ("" if shape == "straight" else "_" + shape.split("_")[0])}
                if half == "top":
                    v["x"] = 180
                if y % 360:
                    v["y"] = y % 360
                if len(v) > 1:
                    v["uvlock"] = True
                variants[f"facing={facing},half={half},shape={shape}"] = v
    write(s / "silurian_stairs.json", {"variants": variants})

    # core: a bronze claw holding a crystal that shows the phase
    for phase in PHASES:
        def tilted(e, angle, axis="y"):
            return {**e, "rotation": {"origin": [8, 8, 8], "axis": axis, "angle": angle}}
        # the crystal stands two blocks tall, in lengths of one texture each
        elements = [box((1, 0, 1), (15, 3, 15), "bronze"), box((3, 3, 3), (13, 5, 13), "stone"),
                    tilted(box((5, 5, 5), (11, 16, 11), "crystal"), 45), box((5.5, 4, 5.5), (10.5, 16, 10.5), "crystal")]
        for e in (box((5.5, 0, 5.5), (10.5, 8, 10.5), "crystal"), box((6, 0, 6), (10, 12, 10), "crystal"), box((7, 0, 7), (9, 15, 9), "crystal")):
            e["from"][1] += 16
            e["to"][1] += 16
            elements.append(tilted(e, 45) if e["to"][1] == 28 else e)
        # shards leaning out round it
        for a, b, axis, angle in (((-3, 2, 6), (1, 14, 10), "z", 22.5), ((15, 1, 5), (19, 17, 9), "z", -22.5),
                                  ((5, 0, -4), (9, 16, 0), "x", -22.5), ((7, 1, 16), (11, 12, 20), "x", 22.5)):
            shard = box((8 - (b[0] - a[0]) / 2, 0, 8 - (b[2] - a[2]) / 2), (8 + (b[0] - a[0]) / 2, b[1] - a[1], 8 + (b[2] - a[2]) / 2), "crystal")
            elements.append({**shard, "from": list(a), "to": list(b), "rotation": {
                "origin": [(a[0] + b[0]) / 2, a[1], (a[2] + b[2]) / 2], "axis": axis, "angle": angle}})
        for e in elements:
            if e["faces"]["up"]["texture"] == "#crystal":
                e.update(shade=False, neoforge_data={"block_light": 15, "sky_light": 15})
        for x, z in ((2, 2), (12, 2), (2, 12), (12, 12)):
            elements.append(box((x, 3, z), (x + 2, 11, z + 2), "bronze"))
        write(m / f"block/shelter_core_{phase}.json", {"parent": "block/block", "render_type": "minecraft:cutout", "ambientocclusion": False,
              "textures": {"particle": tex("bronze"), "bronze": tex("bronze"), "stone": tex("pillar_top"), "crystal": tex(f"core_{phase}")},
              "elements": elements})
    write(s / "shelter_core.json", {"variants": {f"phase={p}": {"model": f"{MOD}:block/shelter_core_{p}"} for p in PHASES}})

    # pod: a shell of bronze, the glass front set back between its ribs
    for full in ("full", "empty"):
        for part in ("lower", "upper"):
            elements = [box((2, 0, 2), (14, 16, 15), "side", faces_={"north": "front"}),
                        box((1, 0, 1), (3, 16, 15), "side"), box((13, 0, 1), (15, 16, 15), "side")]
            elements.append(box((1, 0, 1), (15, 2, 15), "side") if part == "lower" else box((1, 14, 1), (15, 16, 15), "side"))
            # the front picture spans the whole width
            elements[0]["faces"]["north"]["uv"] = [2, 0, 14, 16]
            write(m / f"block/hibernation_pod_{full}_{part}.json", {"parent": "block/block", "textures": {
                "particle": tex("bronze"), "side": tex("bronze"), "front": tex(f"pod_{full}_{part}")}, "elements": elements})
    write(s / "hibernation_pod.json", {"variants": {
        f"facing={f},half={h},occupied={o}": {"model": f"{MOD}:block/hibernation_pod_{'full' if o == 'true' else 'empty'}_{h}", "y": y}
        for f, y in {"north": 0, "east": 90, "south": 180, "west": 270}.items() for h in ("lower", "upper") for o in ("true", "false")}})
    write(m / "block/restraint_slab.json", {"parent": "block/block", "textures": {"particle": tex("tiles"), "top": tex("tiles"), "bronze": tex("bronze")},
          "elements": [box((0, 0, 0), (16, 5, 16), "bronze", up="top"), box((0, 5, 3), (2, 6, 5), "bronze"), box((14, 5, 3), (16, 6, 5), "bronze"),
                       box((0, 5, 11), (2, 6, 13), "bronze"), box((14, 5, 11), (16, 6, 13), "bronze")]})
    write(s / "restraint_slab.json", {"variants": {"": {"model": f"{MOD}:block/restraint_slab"}}})
    write(m / "block/energy_barricade.json", {"parent": "block/cube_all", "render_type": "minecraft:translucent", "textures": {"all": tex("barrier")}})
    write(s / "energy_barricade.json", {"variants": {"": {"model": f"{MOD}:block/energy_barricade"}}})
    write(m / "block/gravity_lift.json", {"parent": "block/block", "textures": {"particle": tex("bronze"), "top": tex("lift_top"), "side": tex("bronze")},
          "elements": [box((0, 0, 0), (16, 3, 16), "side", up="top"), box((0, 3, 0), (16, 4, 1), "side"), box((0, 3, 15), (16, 4, 16), "side"),
                       box((0, 3, 1), (1, 4, 15), "side"), box((15, 3, 1), (16, 4, 15), "side")]})
    write(s / "gravity_lift.json", {"variants": {"": {"model": f"{MOD}:block/gravity_lift"}}})
    for i in range(3):
        write(m / f"block/raptor_egg_{i}.json", {"parent": "block/block", "textures": {"particle": tex("egg"), "egg": tex("egg" if i == 0 else f"egg_{i}")},
              "elements": [box((5, 0, 5), (11, 1, 11), "egg"), box((4, 1, 4), (12, 7, 12), "egg"), box((5, 7, 5), (11, 10, 11), "egg"),
                           box((6, 10, 6), (10, 11, 10), "egg")]})
    write(s / "raptor_egg.json", {"variants": {f"hatch={i}": {"model": f"{MOD}:block/raptor_egg_{i}"} for i in range(3)}})

    # items
    for name in ("silurian_stone", "silurian_tiles", "silurian_lamp", "blue_grass", "silurian_pillar", "silurian_slab", "silurian_stairs",
                 "restraint_slab", "energy_barricade", "gravity_lift"):
        write(m / f"item/{name}.json", {"parent": f"{MOD}:block/{name}"})
    write(m / "item/shelter_core.json", {"parent": f"{MOD}:block/shelter_core_dormant"})
    write(m / "item/hibernation_pod.json", {"parent": f"{MOD}:block/hibernation_pod_empty_upper"})
    write(m / "item/raptor_egg.json", {"parent": f"{MOD}:block/raptor_egg_0"})
    for name in ("warrior_mask", "treaty_seal", "venom_sac", "silurian_antidote"):
        write(m / f"item/{name}.json", {"parent": "item/generated", "textures": {"layer0": f"{MOD}:item/{name}"}})
    for name in ("silurian_warrior", "silurian_scholar", "silurian_elder", "shelter_raptor"):
        write(m / f"item/{name}_spawn_egg.json", {"parent": "item/template_spawn_egg"})

    def part(a, b, uv):
        return {"from": a, "to": b, "faces": {f: {"uv": uv, "texture": "#0"} for f in ("north", "south", "east", "west", "up", "down")}}
    dark, brass, glow, grip = [0, 0, 8, 8], [8, 0, 16, 8], [0, 8, 8, 16], [8, 8, 16, 16]
    write(m / "item/heat_ray.json", {"textures": {"0": f"{MOD}:item/heat_ray", "particle": f"{MOD}:item/heat_ray"}, "elements": [
        part([7, 6, 2], [9, 9, 13], dark), part([6.5, 6.5, 4], [9.5, 8.5, 6], brass), part([6.5, 6.5, 8], [9.5, 8.5, 10], brass),
        part([7.4, 9, 5], [8.6, 10.2, 11], glow), part([5.5, 5.5, 0], [10.5, 10.5, 2], brass), part([7, 7, -0.4], [9, 9, 0.4], glow),
        {**part([7.2, 1, 10], [8.8, 6.5, 12.5], grip), "rotation": {"origin": [8, 6, 11], "axis": "x", "angle": -22.5}}],
        "display": {"thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.8, 0.8, 0.8]},
                    "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.8, 0.8, 0.8]},
                    "firstperson_righthand": {"rotation": [0, 4, 0], "translation": [1, 3, 0], "scale": [0.55, 0.55, 0.55]},
                    "firstperson_lefthand": {"rotation": [0, -4, 0], "translation": [1, 3, 0], "scale": [0.55, 0.55, 0.55]},
                    "gui": {"rotation": [20, 125, 0], "translation": [0, 1, 0], "scale": [1.05, 1.05, 1.05]},
                    "ground": {"translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
                    "fixed": {"rotation": [0, 90, 0], "scale": [0.9, 0.9, 0.9]}}})


def data():
    loot = DATA / MOD / "loot_table/blocks"
    drops = ["silurian_stone", "silurian_tiles", "silurian_pillar", "silurian_stairs", "silurian_lamp", "restraint_slab", "gravity_lift",
             "raptor_egg", "blue_grass"]

    def pool(entry, conditions=None):
        p = {"rolls": 1, "entries": [entry]}
        if conditions:
            p["conditions"] = conditions
        return p
    for name in drops:
        write(loot / f"{name}.json", {"type": "minecraft:block", "pools": [pool({"type": "minecraft:item", "name": f"{MOD}:{name}"},
              [{"condition": "minecraft:survives_explosion"}])]})
    write(loot / "silurian_slab.json", {"type": "minecraft:block", "pools": [pool({"type": "minecraft:item", "name": f"{MOD}:silurian_slab",
          "functions": [{"function": "minecraft:set_count", "count": 2, "add": False, "conditions": [
              {"condition": "minecraft:block_state_property", "block": f"{MOD}:silurian_slab", "properties": {"type": "double"}}]}]})]})
    write(loot / "hibernation_pod.json", {"type": "minecraft:block", "pools": [pool({"type": "minecraft:item", "name": f"{MOD}:hibernation_pod"}, [
        {"condition": "minecraft:block_state_property", "block": f"{MOD}:hibernation_pod", "properties": {"half": "lower"}}])]})


def main():
    silurian("warrior", (74, 118, 62), (176, 178, 110), (44, 74, 40), (238, 190, 52), (88, 40, 34), (186, 140, 70), True)
    silurian("scholar", (112, 126, 72), (206, 192, 138), (84, 74, 44), (232, 206, 90), (196, 186, 160), (88, 120, 110), False)
    silurian("elder", (122, 146, 112), (218, 212, 172), (88, 104, 92), (246, 214, 110), (44, 82, 84), (200, 156, 72), False)
    silurian_eyes()
    colonist()
    raptor()
    mask_layer()
    blocks()
    items()
    models()
    data()


if __name__ == "__main__":
    main()
