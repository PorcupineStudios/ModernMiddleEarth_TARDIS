"""
All of the Silence's art and sound, made from scratch (docs/plans/silence.md): the Silent's model and skin, the photograph
of one, the eye drive, the items, the nest's blocks and the sounds.

The model is the PARTS table below: this script writes it both as Java (creature/silence/client/SilentShape.java) and as
the skin painted to fit it, so the two can't drift apart. Every pixel is painted from its place in 3D on the model
(noise, wrinkles, shading), so patterns run on across the edges between faces and boxes. Change numbers here and run
it again; don't edit SilentShape.java.

Run from the repo root: python3 tardis/tools/silence_art.py [skin|agents|photo|items|blocks|sounds ...]  (default: all)
Needs numpy, Pillow and ffmpeg (with libvorbis).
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

HERE = os.path.dirname(os.path.abspath(__file__))
MAIN = os.path.join(HERE, "..", "src", "main")
ASSETS = os.path.join(MAIN, "resources", "assets", "tardis_rb")
SOUND_ASSETS = os.path.join(MAIN, "resources", "assets", "tardis_rb_silence")
JAVA = os.path.join(MAIN, "java", "com", "porcupinestudios", "tardisrb", "creature", "silence", "client")
PX = 4            # pixels per model unit
SHEET = 128       # the sheet's side, in model units

# name: (parent, pivot, [(material, x, y, z, w, h, d), ...]); y runs down, the front is -z, the feet are at y 24
PARTS = {
    "body": ("root", (0, -6, 0), [("suit", -4.25, 0, -2.25, 8.5, 14, 4.5),
                                  ("suit", -5.25, 0.5, -1.75, 1.25, 3, 3.5), ("suit", 4, 0.5, -1.75, 1.25, 3, 3.5),
                                  ("shirt", -2, -0.75, -2, 4, 1, 4)]),
    "skirt": ("body", (0, 14, 0), [("suit", -4.5, -0.5, -2.5, 9, 4, 5)]),
    # the Confessor's cassock, in place of the skirt
    "robe": ("body", (0, 14, 0), [("suit", -4.75, -0.5, -2.75, 9.5, 7, 5.5), ("suit", -5.25, 6.5, -3.25, 10.5, 9, 6.5)]),
    "neck": ("body", (0, 0, 0), [("skin", -1.5, -2.5, -1.25, 3, 3, 3)]),
    # the great dome in steps, widest above the temples, so it swells instead of being a crate
    "head": ("body", (0, -2, 0), [("skin", -4, -8.5, -4.25, 8, 4, 8.5), ("skin", -4.5, -7.75, -3.5, 9, 2.5, 7),
                                  ("skin", -3.5, -9.75, -3.75, 7, 1.25, 7.5), ("skin", -2.75, -10.5, -2.75, 5.5, 0.75, 5.5),
                                  ("skin", -3.25, -8.25, 4.25, 6.5, 4, 1), ("skin", -2.25, -7.5, 5.25, 4.5, 2.5, 0.5),
                                  ("skin", -3.5, -7.75, -4.75, 7, 2.25, 0.5),
                                  ("skin", -3.25, -4.75, -4.5, 6.5, 1, 1),    # brow
                                  ("skin", -3.25, -4.5, -3.25, 6.5, 1.5, 7),
                                  ("face", -2.75, -4, -3.5, 5.5, 4, 5.5),     # the sunken face under it
                                  ("skin", -3.25, -2.25, -3.75, 1.25, 1, 2.75), ("skin", 2, -2.25, -3.75, 1.25, 1, 2.75),
                                  ("skin", -0.5, -3.75, -4, 1, 2.25, 0.75)]),  # cheekbones, the flat nose
    "jaw": ("head", (0, 0, 1), [("skin", -2, -0.5, -4.25, 4, 1.5, 4.5)]),
    "maw": ("head", (0, 0, 1), [("maw", -1.75, -1, -4, 3.5, 2.75, 3.5)]),
    "right_arm": ("body", (-5.5, 1.25, 0), [("suit", -1.75, -1, -1.5, 3, 9, 3)]),
    "right_forearm": ("right_arm", (-0.25, 8, 0), [("suit", -1.25, 0, -1.25, 2.5, 8, 2.5),
                                                   ("shirt", -1, 8, -1, 2, 0.5, 2)]),
    "right_hand": ("right_forearm", (0, 8.5, 0), [("skin", -0.75, 0, -1.25, 1.5, 2.5, 2.5),
                                                  ("skin", -0.5, 2.5, -1.25, 0.75, 4.5, 0.75),
                                                  ("skin", -0.5, 2.5, -0.35, 0.75, 5, 0.75),
                                                  ("skin", -0.5, 2.5, 0.5, 0.75, 4.25, 0.75),
                                                  ("skin", -0.25, 1, -2, 0.75, 3, 0.75)]),
    "right_leg": ("root", (-2.1, 8, 0), [("trouser", -2, 0, -2, 4, 15, 4), ("shoe", -1.75, 15, -3.5, 3.5, 1, 5.5)]),
}
MIRROR = {"right_arm": "left_arm", "right_forearm": "left_forearm", "right_hand": "left_hand",
          "right_leg": "left_leg"}


def mirrored():
    parts = dict(PARTS)
    for r, l in MIRROR.items():
        parent, (px, py, pz), boxes = PARTS[r]
        parts[l] = (MIRROR.get(parent, parent), (-px, py, pz),
                    [(m, -x - w, y, z, w, h, d) for m, x, y, z, w, h, d in boxes])
    return parts


# ---------------------------------------------------------------- laying the boxes out

def layout(parts):
    """Gives every box a place on the sheet: {(part, i): (u, v)}, whole units."""
    want = []
    for name, (_, _, boxes) in parts.items():
        for i, (_, _, _, _, w, h, d) in enumerate(boxes):
            want.append(((name, i), math.ceil(2 * (w + d)) + 1, math.ceil(h + d) + 1))
    want.sort(key=lambda t: (-t[2], -t[1]))
    at, x, y, row = {}, 0, 0, 0
    for key, w, h in want:
        if x + w > SHEET:
            x, y, row = 0, y + row, 0
        at[key] = (x, y)
        x += w
        row = max(row, h)
    assert y + row <= SHEET, f"the sheet is full: {y + row}"
    return at


def write_java(parts, at):
    f = lambda v: (f"{v:g}F" if v == int(v) else f"{v:g}F")
    out = ["package com.porcupinestudios.tardisrb.creature.silence.client;", "",
           "import net.minecraft.client.model.geom.PartPose;",
           "import net.minecraft.client.model.geom.builders.CubeListBuilder;",
           "import net.minecraft.client.model.geom.builders.LayerDefinition;",
           "import net.minecraft.client.model.geom.builders.MeshDefinition;",
           "import net.minecraft.client.model.geom.builders.PartDefinition;", "",
           "/** The Silent's boxes. Written by {@code tools/silence_art.py}, which paints the skin to fit: don't edit. */",
           "final class SilentShape {", "    private SilentShape() {}", "",
           "    static LayerDefinition create() {", "        MeshDefinition mesh = new MeshDefinition();",
           "        PartDefinition root = mesh.getRoot();"]
    names = {"root": "root"}
    done = {"root"}
    order = []
    while len(order) < len(parts):
        for n, (p, _, _) in parts.items():
            if n not in done and p in done:
                done.add(n)
                order.append(n)
    has_child = {p for p, _, _ in parts.values()}
    for n in order:
        parent, pivot, boxes = parts[n]
        var = n.split("_")[0] + "".join(s.title() for s in n.split("_")[1:])
        names[n] = var
        lead = f"PartDefinition {var} = " if n in has_child else ""
        out.append(f'        {lead}{names[parent]}.addOrReplaceChild("{n}", CubeListBuilder.create()')
        for i, (_, *b) in enumerate(boxes):
            u, v = at[n, i]
            end = "," if i == len(boxes) - 1 else ""
            out.append(f"                .texOffs({u}, {v}).addBox({', '.join(f(c) for c in b)}){end}")
        out.append(f"                PartPose.offset({', '.join(f(c) for c in pivot)}));")
    out += [f"        return LayerDefinition.create(mesh, {SHEET}, {SHEET});", "    }", "}", ""]
    with open(os.path.join(JAVA, "SilentShape.java"), "w") as fh:
        fh.write("\n".join(out))


# ---------------------------------------------------------------- noise and colour

def _hash(ix, iy, iz, seed):
    n = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263 + iz.astype(np.int64) * 2147483647
         + seed * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def noise(p, scale, seed=0):
    """Smooth value noise, 0 to 1, at points p (..., 3)."""
    q = p * scale + 1000
    i = np.floor(q).astype(np.int64)
    f = q - i
    f = f * f * (3 - 2 * f)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (f[..., 0] if dx else 1 - f[..., 0]) * (f[..., 1] if dy else 1 - f[..., 1]) \
                    * (f[..., 2] if dz else 1 - f[..., 2])
                out = out + w * _hash(i[..., 0] + dx, i[..., 1] + dy, i[..., 2] + dz, seed)
    return out


def fbm(p, scale, seed=0, octaves=4):
    out, amp, total = 0, 1, 0
    for o in range(octaves):
        out = out + amp * noise(p, scale * 2 ** o, seed + o * 17)
        total += amp
        amp *= 0.5
    return out / total


def step(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def mix(a, b, t):
    return a + (np.asarray(b, float) - a) * t[..., None]


def base(shape, colour):
    return np.broadcast_to(np.asarray(colour, float), shape + (3,)).copy()


# ---------------------------------------------------------------- the Silent's skin

def faces(box, uv):
    """Every face of a box: (name, pixel rect, points (h, w, 3) in the part's own space, face depth)."""
    x, y, z, w, h, d = box
    u, v = uv
    rects = {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "west": (u, v + d, d, h),
             "front": (u + d, v + d, w, h), "east": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}
    for name, (fu, fv, fw, fh) in rects.items():
        x0, y0, x1, y1 = (int(round(c * PX)) for c in (fu, fv, fu + fw, fv + fh))
        if x1 <= x0 or y1 <= y0:
            continue
        s = (np.arange(x0, x1) + 0.5 - fu * PX) / (fw * PX)
        t = (np.arange(y0, y1) + 0.5 - fv * PX) / (fh * PX)
        s, t = np.meshgrid(np.clip(s, 0, 1), np.clip(t, 0, 1))
        c = np.zeros(s.shape + (3,))
        if name == "front":
            c[..., 0], c[..., 1], c[..., 2] = x + s * w, y + t * h, z
        elif name == "back":
            c[..., 0], c[..., 1], c[..., 2] = x + w - s * w, y + t * h, z + d
        elif name == "west":
            c[..., 0], c[..., 1], c[..., 2] = x, y + t * h, z + d - s * d
        elif name == "east":
            c[..., 0], c[..., 1], c[..., 2] = x + w, y + t * h, z + s * d
        else:
            c[..., 0], c[..., 1], c[..., 2] = x + s * w, y if name == "top" else y + h, z + d - t * d
        yield name, (x0, y0, x1, y1), c, (s, t, fw, fh)


def edge_shade(st):
    """Darker into a face's edges, so boxes read as rounded."""
    s, t, w, h = st
    e = np.minimum(np.minimum(s, 1 - s) * w, np.minimum(t, 1 - t) * h)
    return 0.80 + 0.20 * step(0, 1.1, e)


LIGHT = {"top": 1.10, "front": 1.0, "west": 0.92, "east": 0.92, "back": 0.86, "bottom": 0.66}


def skin(part, face, p, st):
    """Pale, waxy and wrinkled, veined at the temples."""
    q = p + (np.array([0, -16, 0]) if part in ("head", "jaw") else np.zeros(3))
    n = fbm(q, 0.45, 3)
    c = mix(base(n.shape, (196, 172, 156)), (158, 128, 118), step(0.4, 0.75, n))
    c = mix(c, (214, 196, 180), step(0.55, 0.8, fbm(q, 0.3, 9)) * 0.7)
    if part in ("head", "jaw", "neck"):
        # folds: warped lines running round the skull, deeper towards the face
        warp = fbm(q, 0.35, 21, 3) * 5
        lines = np.abs(np.sin((p[..., 1] * 1.9 + warp + np.abs(p[..., 0]) * 0.35) * 1.5))
        depth = 0.75 if part == "neck" else 0.25 + 0.5 * step(-8.5, -3.5, p[..., 1])
        c = mix(c, (112, 82, 76), (1 - step(0.0, 0.30, lines)) * depth)
        c = mix(c, (226, 208, 192), step(0.86, 1.0, lines) * 0.35)
        vein = np.abs(fbm(q, 0.5, 41, 3) - 0.5)
        c = mix(c, (122, 100, 118), (1 - step(0.0, 0.022, vein)) * 0.5 * step(-10.6, -6, -np.abs(p[..., 1] + 6.5) - 4))
        # sockets: two black hollows under the brow
        if part == "head" and face in ("front", "west", "east", "bottom"):
            sock = np.hypot((np.abs(p[..., 0]) - 1.55) / 1.5, (p[..., 1] + 3.2) / 1.3)
            c = mix(c, (44, 26, 28), 1 - step(0.45, 1.25, sock))
    else:
        # hands: long tendons and dark knuckles
        ten = np.abs(np.sin(p[..., 2] * 4 + n * 2))
        c = mix(c, (128, 98, 90), (1 - step(0, 0.35, ten)) * 0.45)
        for k in (2.6, 4.2, 5.7):
            c = mix(c, (118, 84, 78), (1 - step(0.05, 0.35, np.abs(p[..., 1] - k))) * 0.6)
        c = mix(c, (84, 60, 58), step(6.2, 7.5, p[..., 1]) * 0.7)
    return c * (0.93 + 0.14 * noise(q, 3.7, 5))[..., None]


def face_front(p):
    """The sunken face: eyes far back in the dark, no mouth, only skin grown over where one would be."""
    c = skin("head", "front", p, None)
    x, y = np.abs(p[..., 0]), p[..., 1]
    c = mix(c, (30, 16, 18), 1 - step(0.7, 1.25, np.hypot((x - 1.5) / 1.2, (y + 2.85) / 0.95)))
    eye = np.hypot((x - 1.45) / 0.42, (y + 2.8) / 0.34)
    c = mix(c, (96, 74, 62), 1 - step(0.8, 1.1, eye))
    c = mix(c, (12, 8, 8), 1 - step(0.35, 0.6, eye))
    # vertical folds drawn together over the mouth
    folds = np.abs(np.sin(p[..., 0] * 5.2 + noise(p, 0.8, 77) * 1.6))
    low = step(-1.4, -0.7, y)
    c = mix(c, (104, 72, 68), (1 - step(0, 0.5, folds)) * 0.42 * low)
    return c


def cloth(p, colour, seed, stripe=0.0):
    n = fbm(p, 0.5, seed)
    weave = ((np.floor(p[..., 0] * PX) + np.floor(p[..., 1] * PX) + np.floor(p[..., 2] * PX)) % 2) * 2 - 1
    c = base(n.shape, colour) * (0.72 + 0.5 * n)[..., None] * (1 + 0.035 * weave)[..., None]
    crease = np.abs(fbm(p * np.array([1, 0.45, 1]), 0.7, seed + 5, 3) - 0.5)
    c = mix(c, np.asarray(colour) * 0.45, (1 - step(0, 0.03, crease)) * 0.55)
    if stripe:
        s = np.abs((p[..., 0] + p[..., 2] * 0.999) % 1.25 - 0.625)
        c = c + (step(0.5, 0.62, s) * stripe)[..., None]
    return c


ROBED = False      # set while the Confessor's sheet is painted
SUIT, TROUSER, SHIRT, TIE = (38, 38, 45), (33, 33, 39), (190, 188, 184), (16, 15, 18)


def cassock(part, face, p, st):
    """The Confessor's: black to the ground, a white band at the throat, a row of small buttons, a worn hem."""
    c = cloth(p, (24, 23, 27), 300)
    x, y = p[..., 0], p[..., 1] + (14 if part == "robe" else 0)
    if part in ("body", "robe"):
        fold = np.abs(np.sin((x + p[..., 2]) * 1.15 + fbm(p * np.array([1, 0.15, 1]), 0.5, 310) * 3))
        c = c * (0.72 + 0.5 * fold * step(6, 22, y) + 0.28 * (1 - step(6, 22, y)))[..., None]
        if face == "front" and st[2] > 5:
            c = mix(c, (8, 8, 10), 1 - step(0.03, 0.18, np.abs(x + 0.35)))
            b = np.hypot(x, (y - 0.9) % 1.5 - 0.75)
            c = mix(c, (126, 104, 66), 1 - step(0.16, 0.30, b))
            # a stole of dull violet down both sides, its ends stitched with the marks others make of them
            stole = (np.abs(np.abs(x) - 2.7) < 0.8) & (y < 24)
            v = base(x.shape, (66, 46, 74)) * (0.7 + 0.6 * fbm(p, 0.8, 320))[..., None]
            c = np.where(stole[..., None], v, c)
            c = mix(c, (146, 122, 76), (1 - step(0.05, 0.16, np.abs(np.abs(np.abs(x) - 2.7) - 0.72))) * (y < 24))
            k = (np.abs(x) - 2.05) / 0.32
            tally = (np.abs(k - np.round(k)) < 0.24) & (np.round(k) >= 0) & (np.round(k) <= 3) & (np.abs(y - 21.5) < 1)
            tally |= np.abs((np.abs(x) - 2.5) * 0.9 + (y - 21.5)) < 0.13
            c = np.where((tally & stole)[..., None], np.array([176., 150, 98]), c)
        c = mix(c, (62, 56, 50), step(27.2, 29.6, y + noise(p, 1.4, 330)) * 0.6)
    if part.endswith("forearm"):
        c = mix(c, (112, 92, 60), 1 - step(0.1, 0.28, np.abs(y - 7.2)))
    return c


def suit(part, face, p, st):
    if ROBED:
        return cassock(part, face, p, st)
    c = cloth(p, SUIT, 100, 5)
    x, y = p[..., 0], p[..., 1]
    if part == "body" and face == "front" and st[2] > 5:
        gap = np.clip(1.9 * (1 - y / 8.2), 0, None)                 # the V the jacket leaves open
        ax = np.abs(x)
        c = mix(c, np.asarray(SHIRT) * 0.9, 1 - step(gap - 0.12, gap + 0.12, ax))
        tie = 0.42 + 0.05 * y
        in_v = step(0, 0.2, gap - ax)
        c = mix(c, np.asarray(TIE) * (1 + 0.5 * step(0.4, 0.6, noise(p, 2.2, 8)))[..., None],
                (1 - step(tie - 0.1, tie + 0.1, ax)) * np.maximum(in_v, 0))
        lapel = (ax > gap) & (ax < gap + 1.15 + 0.25 * np.sin(y * 0.8)) & (y < 8.4)
        c = np.where(lapel[..., None], c * 1.28 + 5, c)
        rim = np.abs(ax - (gap + 1.15 + 0.25 * np.sin(y * 0.8)))
        c = mix(c, (12, 12, 15), (1 - step(0.05, 0.22, rim)) * (y < 8.4))
        c = mix(c, (10, 10, 12), (1 - step(0.02, 0.16, np.abs(x + 0.3))) * step(8.0, 8.5, y))   # the closing edge
        for by in (9.0, 11.6):
            b = np.hypot(x - 0.15, y - by)
            c = mix(c, (74, 70, 66), 1 - step(0.2, 0.36, b))
            c = mix(c, (14, 14, 16), 1 - step(0.05, 0.12, b))
        pocket = (np.abs(x - 2.6) < 0.85) & (np.abs(y - 3.4) < 0.14)
        c = np.where(pocket[..., None], np.array([14., 14, 17]), c)
        flap = (np.abs(ax - 2.7) < 1.05) & (np.abs(y - 11.2) < 0.35)
        c = np.where(flap[..., None], c * 1.25, c)
    if part == "body" and face == "back" and st[2] > 5:
        c = mix(c, (12, 12, 15), 1 - step(0.02, 0.16, np.abs(x)))
    if part == "skirt" and face in ("front", "back"):
        c = mix(c, (8, 8, 10), (1 - step(0.05, 0.3 + np.clip(y, 0, 4) * 0.12, np.abs(x + 0.2))))
    if part.endswith("forearm"):
        for by in (6.2, 6.9, 7.6):
            c = mix(c, (82, 78, 74), 1 - step(0.14, 0.3, np.hypot(p[..., 2] - 0.7, y - by)))
    return c


def paint(material, part, face, p, st):
    if material == "suit":
        return suit(part, face, p, st)
    if material == "trouser":
        c = cloth(p, TROUSER, 140)
        return mix(c, (58, 58, 66), (1 - step(0.02, 0.2, np.abs(p[..., 0]))) * (face == "front") * 0.8)
    if material == "shirt":
        return cloth(p, SHIRT, 160)
    if material == "shoe":
        c = cloth(p, (20, 18, 18), 170)
        return mix(c, (92, 90, 92), step(0.62, 0.8, noise(p, 0.7, 171)) * (face == "top") * 0.7)
    if material == "maw":
        n = fbm(p, 1.1, 180)
        return mix(base(n.shape, (26, 8, 10)), (88, 30, 30), step(0.55, 0.8, n) * 0.6)
    if material == "face":
        return face_front(p) if face == "front" else skin("head", face, p, st)
    return skin(part, face, p, st)


def do_skin():
    global ROBED
    parts = mirrored()
    at = layout(parts)
    write_java(parts, at)
    paint_skin(parts, at, "silent", True)
    ROBED = True
    paint_skin(parts, at, "confessor", False)
    ROBED = False


def paint_skin(parts, at, name_out, extras):
    side = SHEET * PX
    img = np.zeros((side, side, 4), np.uint8)
    glow = np.zeros((side, side, 4), np.uint8)
    hands = np.zeros((side, side, 4), np.uint8)
    for name, (_, _, boxes) in parts.items():
        for i, (material, *box) in enumerate(boxes):
            for face, (x0, y0, x1, y1), p, st in faces(box, at[name, i]):
                # the left limbs are the right's mirror, but no two hands have the same creases
                c = paint(material, name.replace("left", "right"), face, p, st) * edge_shade(st)[..., None]
                if ROBED and material in ("skin", "face"):
                    c = np.asarray(c) * np.array([1.05, 1.02, 1.0]) * (0.94 + 0.12 * fbm(p, 0.6, 340))[..., None] + 8
                c = c * LIGHT[face]
                img[y0:y1, x0:x1, :3] = np.clip(c, 0, 255).astype(np.uint8)
                img[y0:y1, x0:x1, 3] = 255
                if material == "face" and face == "front":
                    e = np.hypot(np.abs(p[..., 0]) - 1.37, p[..., 1] + 2.9)
                    a = 1 - step(0.10, 0.26, e)
                    glow[y0:y1, x0:x1, :3] = np.clip(a[..., None] * np.array([190, 170, 150]), 0, 255)
                    glow[y0:y1, x0:x1, 3] = (a > 0.02) * 255
                if name.endswith("hand"):
                    v = np.abs(fbm(p, 0.9, 200, 3) - 0.5)
                    a = np.clip((1 - step(0.0, 0.07, v)) * 0.9 + step(3, 7, p[..., 1]) * 0.6, 0, 1)
                    hands[y0:y1, x0:x1, :3] = np.clip(a[..., None] * np.array([150, 190, 255]), 0, 255)
                    hands[y0:y1, x0:x1, 3] = (a > 0.02) * 255
    d = os.path.join(ASSETS, "textures", "entity", "silent")
    os.makedirs(d, exist_ok=True)
    Image.fromarray(img).save(os.path.join(d, name_out + ".png"))
    if not extras:
        return
    Image.fromarray(glow).save(os.path.join(d, "silent_eyes.png"))
    Image.fromarray(hands).save(os.path.join(d, "silent_hands.png"))


# ---------------------------------------------------------------- the Order's agents

# (skin, hair, how the hair sits)
AGENTS = [((198, 156, 130), (46, 34, 28), "short"), ((112, 78, 58), (22, 18, 18), "cropped"),
          ((214, 176, 152), (120, 82, 46), "bun"), ((168, 124, 92), (58, 56, 58), "swept")]
UNIFORM, TRIM, GLOVE, STEEL = (34, 36, 44), (74, 78, 90), (20, 20, 23), (146, 150, 162)


def agent_face(p, skin_c, hair_c):
    x, y = p[..., 0], p[..., 1]
    ax = np.abs(x)
    c = base(x.shape, skin_c) * (0.92 + 0.16 * fbm(p, 0.8, 400))[..., None]
    c = mix(c, np.asarray(skin_c) * 0.72, (1 - step(0.4, 1.3, np.hypot((ax - 1.9) / 1.3, (y + 4) / 0.9))) * 0.7)
    white = (np.abs(ax - 1.9) < 0.75) & (np.abs(y + 4.0) < 0.34)
    c = np.where(white[..., None], np.array([206., 202, 196]), c)
    c = np.where(((np.abs(ax - 1.8) < 0.33) & (np.abs(y + 4.0) < 0.36))[..., None], np.array([46., 40, 38]), c)
    c = mix(c, np.asarray(hair_c) * 0.8, (np.abs(ax - 1.95) < 0.95) * (1 - step(0.1, 0.3, np.abs(y + 4.95))))
    c = mix(c, np.asarray(skin_c) * 0.78, (1 - step(0.45, 0.7, ax)) * step(-3.4, -2.4, y) * (y < -2.2))
    c = mix(c, np.asarray(skin_c) * 1.1, (1 - step(0.1, 0.4, ax)) * (np.abs(y + 3.3) < 0.8) * 0.6)
    c = mix(c, np.asarray(skin_c) * np.array([0.68, 0.5, 0.48]), (ax < 1.25) * (1 - step(0.12, 0.3, np.abs(y + 1.35))))
    return mix(c, np.asarray(skin_c) * 0.8, step(2.6, 4.0, ax) * 0.5)


def hairline(p, style):
    """How far each place on the head is inside the hair (above 0 is hair)."""
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    front = {"short": -6.6, "cropped": -7.0, "bun": -6.9, "swept": -6.3}[style]
    nape = {"short": -2.6, "cropped": -3.4, "bun": -2.2, "swept": -2.0}[style]
    line = front + (nape - front) * step(-2.6, 1.0, z) + (x * 0.16 if style == "swept" else 0)
    return line - y + (noise(p, 2.6, 410) - 0.5) * 0.7


def agent_uniform(part, face, p):
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    c = cloth(p, UNIFORM, 420)
    if part == "body":
        if face in ("front", "back"):
            yoke = 2.6 + 0.25 * np.abs(x)
            c = np.where((y < yoke)[..., None], c * 1.25 + 4, c)
            c = mix(c, (12, 12, 15), 1 - step(0.05, 0.2, np.abs(y - yoke)))
        if face == "front":
            seam = x - 1.1 + 0.05 * y                      # fastened to one side
            c = mix(c, (12, 12, 15), 1 - step(0.05, 0.2, np.abs(seam)))
            for by in (3.6, 5.6, 7.6):
                c = mix(c, STEEL, 1 - step(0.18, 0.34, np.hypot(x - 1.55 + 0.05 * y, y - by)))
            # the badge: a tall head in a ring, no mouth
            r = np.hypot(x + 2.3, y - 1.6)
            c = mix(c, STEEL, 1 - step(0.10, 0.22, np.abs(r - 0.75)))
            c = mix(c, STEEL, 1 - step(0.30, 0.42, np.hypot((x + 2.3) * 1.4, y - 1.6)))
        c = np.where((np.abs(y - 9.9) < 0.75)[..., None], np.asarray(GLOVE) * (0.9 + 0.5 * noise(p, 2, 9))[..., None], c)
        if face == "front":
            b = np.maximum(np.abs(x), np.abs(y - 9.9) * 1.3)
            c = mix(c, STEEL, (1 - step(0.75, 0.9, b)) * step(0.4, 0.55, b))
            c = np.where(((np.abs(np.abs(x) - 2.7) < 0.75) & (np.abs(y - 10.3) < 0.9))[..., None],
                         base(x.shape, (30, 30, 34)), c)
        c = mix(c, TRIM, (y < 0.7) * 0.9)
    elif part == "arm":
        c = mix(c, TRIM, 1 - step(0.15, 0.3, np.abs(y + 0.6)))
        c = np.where((y > 6.6)[..., None], base(y.shape, GLOVE) * (0.85 + 0.5 * noise(p, 1.8, 430))[..., None], c)
        c = mix(c, (64, 64, 70), 1 - step(0.1, 0.3, np.abs(y - 6.7)))
        patch = (np.abs(y - 1.8) < 0.9) & (np.abs(z) < 0.9) & (face in ("west", "east"))
        c = np.where(patch[..., None], np.asarray(TRIM) * 1.3 * (0.7 + 0.5 * (np.abs(y - 1.8) < 0.3))[..., None], c)
    elif part == "leg":
        c = c * 0.85
        c = mix(c, (12, 12, 15), (1 - step(0.05, 0.2, np.abs(z))) * (face in ("west", "east")))
        c = np.where((np.abs(y - 5) < 1.1)[..., None] & (face == "front"), c * 1.4 + 6, c)
        c = np.where((y > 7.4)[..., None], base(y.shape, (24, 22, 22)) * (0.8 + 0.6 * noise(p, 1.5, 440))[..., None], c)
        c = mix(c, (60, 56, 54), 1 - step(0.1, 0.25, np.abs(y - 7.5)))
        c = mix(c, (10, 9, 9), step(11.2, 11.6, y))
    return c


def do_agents():
    d = os.path.join(ASSETS, "textures", "entity", "silent")
    os.makedirs(d, exist_ok=True)
    # name: (box in the part's own space, where a player's sheet has it, where the sheet has its outer layer)
    boxes = {"head": ((-4, -8, -4, 8, 8, 8), (0, 0), (32, 0)), "body": ((-4, 0, -2, 8, 12, 4), (16, 16), None),
             "arm": ((-3, -2, -2, 4, 12, 4), (40, 16), None), "arm2": ((-1, -2, -2, 4, 12, 4), (32, 48), None),
             "leg": ((-2, 0, -2, 4, 12, 4), (0, 16), None), "leg2": ((-2, 0, -2, 4, 12, 4), (16, 48), None)}
    for n, (skin_c, hair_c, style) in enumerate(AGENTS):
        img = np.zeros((64 * PX, 64 * PX, 4), np.uint8)
        for part, (box, uv, outer) in boxes.items():
            for face, (x0, y0, x1, y1), p, st in faces(box, uv):
                shade = (edge_shade(st) * LIGHT[face])[..., None]
                if part == "head":
                    if face == "front":
                        c = agent_face(p, skin_c, hair_c)
                    else:
                        c = base(p.shape[:2], skin_c) * (0.86 + 0.16 * fbm(p, 0.8, 400))[..., None]
                        ear = np.hypot((p[..., 2] + 0.2) / 0.9, (p[..., 1] + 3.9) / 1.2)
                        if face in ("west", "east"):
                            c = mix(c, np.asarray(skin_c) * 0.66, (1 - step(0.08, 0.3, np.abs(ear - 0.85))))
                    strand = np.abs(np.sin((p[..., 0] + p[..., 2]) * 3.1 + fbm(p, 0.6, 450) * 5))
                    h = base(p.shape[:2], hair_c) * (0.65 + 0.6 * strand * noise(p, 1.4, 451) + 0.15)[..., None]
                    inside = hairline(p, style)
                    c = mix(c, h, step(-0.1, 0.12, inside))
                    c = mix(c, np.asarray(skin_c) * 0.62, (1 - step(0, 0.7, -inside)) * (inside < -0.1) * 0.5)
                    # the outer layer gives the hair a thickness of its own
                    ox, oy = (outer[0] - uv[0]) * PX, (outer[1] - uv[1]) * PX
                    keep = inside > (0.25 if style != "cropped" else 99)
                    if style == "bun" and face == "back":
                        bun = np.hypot(p[..., 0], p[..., 1] + 4.4)
                        h = h * np.where(bun < 1.9, 1.35 - bun * 0.25, 0.9)[..., None]
                    img[y0 + oy:y1 + oy, x0 + ox:x1 + ox, :3] = np.clip(h * shade * 1.08, 0, 255)
                    img[y0 + oy:y1 + oy, x0 + ox:x1 + ox, 3] = keep * 255
                else:
                    c = agent_uniform(part.rstrip("2"), face, p)
                img[y0:y1, x0:x1, :3] = np.clip(c * shade, 0, 255)
                img[y0:y1, x0:x1, 3] = 255
        Image.fromarray(img).save(os.path.join(d, f"agent_{n}.png"))


# ---------------------------------------------------------------- items

def grid(w, h=None):
    y, x = np.mgrid[0:h or w, 0:w]
    return x + 0.5, y + 0.5


def lay(img, mask, colour):
    a = np.clip(mask, 0, 1)[..., None]
    img[..., :3] = img[..., :3] * (1 - a) + np.asarray(colour, float) * a
    img[..., 3:] = np.maximum(img[..., 3:], a * 255)


def seg(x, y, ax, ay, bx, by):
    """Distance to a line piece, and how far along it."""
    dx, dy = bx - ax, by - ay
    t = np.clip(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy), 0, 1)
    return np.hypot(x - ax - t * dx, y - ay - t * dy), t


def outline(img, colour=(18, 16, 20)):
    a = img[..., 3] > 127
    near = np.zeros_like(a)
    near[1:] |= a[:-1]
    near[:-1] |= a[1:]
    near[:, 1:] |= a[:, :-1]
    near[:, :-1] |= a[:, 1:]
    edge = near & ~a
    img[edge] = (*colour, 255)
    img[..., 3] = np.where(img[..., 3] > 127, 255, 0)


def save_item(img, name, frames=1):
    d = os.path.join(ASSETS, "textures", "item")
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).save(os.path.join(d, name + ".png"))
    if frames > 1:
        with open(os.path.join(d, name + ".png.mcmeta"), "w") as f:
            json.dump({"animation": {"frametime": 12}}, f)


def write_json(path, o):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(o, f, indent=2)
        f.write("\n")


def do_items():
    n = 32
    x, y = grid(n)
    pts = np.stack([x, y, x * 0], -1)
    grain = 0.88 + 0.24 * noise(pts, 0.6, 1)

    pen = np.zeros((n, n, 4))
    d, t = seg(x, y, 6, 26, 25, 7)
    across = ((x - 6) + (y - 26)) / math.sqrt(2)
    body = np.clip(1.0 + across * 0.16, 0.5, 1.4)
    for lo, hi, w, col in ((0.16, 0.62, 2.7, (44, 42, 52)), (0.60, 0.98, 3.0, (150, 88, 60)),
                           (0.06, 0.18, 1.8, (196, 188, 172)), (0.0, 0.07, 1.0, (26, 20, 32))):
        m = (d < w) & (t >= lo) & (t <= hi)
        lay(pen, m, (0, 0, 0))
        pen[m, :3] = (np.asarray(col) * (body * grain)[..., None])[m]
    m = (d < 3.0) & (np.abs(t - 0.62) < 0.02)
    pen[m, :3] = (222, 160, 110)
    outline(pen)
    save_item(pen, "tally_marker")

    def recorder(lit):
        img = np.zeros((n, n, 4))
        r = np.hypot(x - 16, y - 16)
        m = r < 12
        lay(img, m, (0, 0, 0))
        img[m, :3] = (base(x.shape, (128, 92, 76)) * (grain * np.clip(1.25 - (x + y) / 80, 0.5, 1.3))[..., None])[m]
        ring = np.abs(r - 9) < 1.1
        img[ring, :3] = (base(x.shape, (58, 54, 60)) * grain[..., None])[ring]
        for k in range(12):
            a = k * math.pi / 6
            h = np.hypot(x - 16 - 6 * math.cos(a), y - 16 - 6 * math.sin(a)) < 0.9
            img[h, :3] = (36, 28, 30)
        core = r < 3.6
        col = np.array([255, 70, 56]) if lit else np.array([88, 26, 26])
        img[core, :3] = (col * np.clip(1.3 - r / 7, 0.4, 1.3)[..., None])[core]
        shine = np.hypot(x - 14.8, y - 14.6) < 1.1
        img[shine, :3] = (255, 196, 180) if lit else (150, 84, 80)
        if lit:
            halo = (r >= 3.6) & (r < 7)
            img[halo, :3] = img[halo, :3] * 0.7 + np.array([200, 40, 30]) * 0.3
        outline(img)
        return img
    save_item(recorder(False), "nano_recorder")
    save_item(np.concatenate([recorder(True), recorder(False)]), "nano_recorder_unheard", 2)

    eye = np.zeros((n, n, 4))
    e = np.hypot((x - 16) / 11, (y - 15) / 8.5) + np.clip((y - 15) / 60, 0, 1)
    m = e < 1
    lay(eye, m, (0, 0, 0))
    eye[m, :3] = (base(x.shape, (30, 30, 36)) * (grain * np.clip(1.5 - e * 0.8, 0.5, 1.5))[..., None])[m]
    rim = (e < 1) & (e > 0.82)
    eye[rim, :3] = (base(x.shape, (108, 110, 120)) * (grain * np.clip(1.4 - y / 30, 0.5, 1.3))[..., None])[rim]
    lens = np.hypot(x - 16, y - 15)
    eye[lens < 4.2, :3] = (14, 14, 20)
    eye[np.abs(lens - 4.4) < 0.7, :3] = (140, 142, 154)
    eye[lens < 1.6, :3] = (92, 168, 220)
    for sx in (-1, 1):
        for cy in (11.5, 18.5):
            eye[np.hypot(x - 16 - sx * 7.2, y - cy) < 0.8, :3] = (180, 182, 192)
    strap = (np.abs(y - 13 + (x - 16) * 0.12) < 1.1) & (e >= 1)
    lay(eye, strap, (40, 36, 38))
    outline(eye)
    save_item(eye, "eye_drive")

    # the Confessor's own: the same thing in violet and gold
    gold = eye.copy()
    lum = gold[..., :3].mean(-1, keepdims=True) / 255
    gold[..., :3] = np.where(lum > 0.32, lum * np.array([270, 214, 128]), lum * np.array([300, 210, 340]))
    gold[lens < 1.8, :3] = (232, 70, 60)
    gold[..., 3] = eye[..., 3]
    save_item(gold, "confessor_drive")

    # the Order's sidearm is a small 3D model; its texture is a sheet of metals: steel, dark grip, copper, glow
    metal = np.zeros((16, 16, 4))
    mx, my = grid(16)
    mp = np.stack([mx, my, mx * 0], -1)
    for (cx, cy, col) in ((0, 0, (104, 108, 120)), (8, 0, (34, 34, 40)), (0, 8, (176, 104, 66)), (8, 8, (120, 200, 255))):
        m = (mx >= cx) & (mx < cx + 8) & (my >= cy) & (my < cy + 8)
        k = 0.72 + 0.5 * fbm(mp, 0.7, 60 + cx + cy)
        k = k * np.where((mx - cx < 1) | (my - cy < 1), 1.22, np.where((mx - cx > 7) | (my - cy > 7), 0.68, 1))
        metal[m, :3] = (np.asarray(col) * k[..., None])[m]
        metal[m, 3] = 255
    save_item(metal, "order_sidearm")

    # the rotor out of their ship: a caged column of light between two copper heads
    rotor = np.zeros((n, n, 4))
    d, t = seg(x, y, 7, 25, 25, 7)
    side = ((x - 7) + (y - 25)) / math.sqrt(2)
    col = (d < 2.6) & (t > 0.16) & (t < 0.84)
    lay(rotor, col, (0, 0, 0))
    glow_ = np.clip(1.25 - np.abs(side) / 3.2, 0.2, 1.2) * (0.8 + 0.4 * noise(pts, 0.5, 90))
    rotor[col, :3] = (np.array([120, 170, 255]) * glow_[..., None] + 30)[col]
    for off in (-4.1, 4.1):
        q = off / math.sqrt(2)
        d2, t2 = seg(x, y, 7 + q, 25 + q, 25 + q, 7 + q)
        m = (d2 < 0.9) & (t2 > 0.1) & (t2 < 0.9)
        lay(rotor, m, (0, 0, 0))
        rotor[m, :3] = (np.array([66, 66, 78]) * grain[..., None])[m]
    for lo, hi, w in ((0, 0.17, 5.4), (0.83, 1, 5.4), (0.46, 0.54, 5.0)):
        m = (d < w) & (t >= lo) & (t <= hi)
        lay(rotor, m, (0, 0, 0))
        rotor[m, :3] = (np.array([164, 100, 70]) * (np.clip(1.05 - side * 0.09, 0.5, 1.5) * grain)[..., None])[m]
    outline(rotor)
    save_item(rotor, "silence_ship_rotor")

    shard = np.zeros((n, n, 4))
    poly = [(16, 3), (22, 11), (20, 24), (14, 29), (9, 20), (10, 9)]
    inside = np.ones(x.shape, bool)
    for (ax, ay), (bx, by) in zip(poly, poly[1:] + poly[:1]):
        inside &= (bx - ax) * (y - ay) - (by - ay) * (x - ax) > 0
    lay(shard, inside, (0, 0, 0))
    ridge = x - (15.5 + np.sin(y * 0.35) * 1.2)
    tone = np.where(ridge < 0, 1.15, 0.7) * grain
    shard[inside, :3] = (base(x.shape, (62, 70, 92)) * tone[..., None])[inside]
    seam = np.abs(noise(pts, 0.35, 12) - 0.5)
    glowm = inside & (seam < 0.035)
    shard[glowm, :3] = (150, 200, 255)
    shard[inside & (np.abs(ridge) < 0.6), :3] = (176, 188, 214)
    outline(shard)
    save_item(shard, "filter_shard")

    models = os.path.join(ASSETS, "models", "item")
    flat = lambda t: {"parent": "minecraft:item/generated", "textures": {"layer0": f"tardis_rb:item/{t}"}}
    for i in ("tally_marker", "eye_drive", "confessor_drive", "silence_ship_rotor", "filter_shard", "nano_recorder_unheard"):
        write_json(os.path.join(models, i + ".json"), flat(i))
    write_json(os.path.join(models, "nano_recorder.json"), dict(flat("nano_recorder"), overrides=[
        {"predicate": {"tardis_rb:unheard": 1}, "model": "tardis_rb:item/nano_recorder_unheard"}]))
    for i in ("silent", "confessor", "order_agent"):
        write_json(os.path.join(models, i + "_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})

    def part(a, b, u, v, tilt=None):
        """One box of the gun, on the 8 x 8 patch of the sheet at (u, v)."""
        w, h, l = (min(8, b[k] - a[k]) for k in range(3))
        size = {"north": (w, h), "south": (w, h), "east": (l, h), "west": (l, h), "up": (w, l), "down": (w, l)}
        e = {"from": list(a), "to": list(b), "faces": {
            f: {"uv": [u, v, u + s, v + t], "texture": "#t"} for f, (s, t) in size.items()}}
        if tilt:
            e["rotation"] = {"origin": [8, 6, 10], "axis": "x", "angle": tilt}
        return e
    hold = lambda r, t, k: {"rotation": r, "translation": t, "scale": [k, k, k]}
    write_json(os.path.join(models, "order_sidearm.json"), {
        "textures": {"t": "tardis_rb:item/order_sidearm", "particle": "tardis_rb:item/order_sidearm"},
        "elements": [
            part((7, 1.5, 9.5), (9, 7, 12), 8, 0, 22.5),                                                # grip
            part((6.75, 6.5, 4), (9.25, 9, 12.5), 0, 0),                                                # body
            part((7.25, 7, -1), (8.75, 8.5, 4), 0, 0), part((7.5, 5.75, 0), (8.5, 6.5, 4), 8, 0),       # barrel
            *[part((7, 6.75, z), (9, 8.75, z + 0.75), 0, 8) for z in (-0.25, 1.25, 2.75)],              # coils
            part((7.6, 7.35, -1.25), (8.4, 8.15, -1), 8, 8),                                            # muzzle
            part((7.5, 9, 5.5), (8.5, 9.4, 9.5), 8, 8),                                                 # charge strip
            part((7.6, 9, 11.4), (8.4, 9.8, 12), 8, 0), part((7.75, 5, 7.75), (8.25, 5.4, 9.5), 0, 0),  # sight, guard
            part((7.75, 5, 7.25), (8.25, 6.5, 7.75), 0, 0)],
        "display": {"thirdperson_righthand": hold([0, 0, 0], [0, 2.5, 0.5], 0.8),
                    "thirdperson_lefthand": hold([0, 0, 0], [0, 2.5, 0.5], 0.8),
                    "firstperson_righthand": hold([0, 0, 0], [1.5, 3.5, 0], 0.8),
                    "firstperson_lefthand": hold([0, 0, 0], [1.5, 3.5, 0], 0.8),
                    "ground": hold([0, 0, 0], [0, 3, 0], 0.6), "gui": hold([20, 235, 0], [-0.5, 2, 0], 1.1),
                    "fixed": hold([0, 90, 0], [0, 1, 0], 1)}})

    # worn: the helmet sheet is 64 x 32 units; only the front of the head box has anything on it
    k = 4
    worn = np.zeros((32 * k, 64 * k, 4))
    wx, wy = grid(64 * k, 32 * k)
    wx, wy = wx / k, wy / k
    wp = np.stack([wx, wy, wx * 0], -1)
    g = 0.85 + 0.3 * noise(wp, 1.3, 4)
    band = (np.abs(wy - 11.6) < 0.32) & (wx < 32)
    lay(worn, band, (30, 27, 30))
    e = np.hypot((wx - 13.9) / 1.75, (wy - 12.1) / 1.5)
    m = e < 1
    lay(worn, m, (0, 0, 0))
    worn[m, :3] = (base(wx.shape, (28, 28, 34)) * (g * 1.1)[..., None])[m]
    rim = m & (e > 0.8)
    worn[rim, :3] = (base(wx.shape, (112, 114, 124)) * g[..., None])[rim]
    worn[np.hypot(wx - 13.9, wy - 12.1) < 0.36, :3] = (92, 168, 220)
    d = os.path.join(ASSETS, "textures", "models", "armor")
    os.makedirs(d, exist_ok=True)
    Image.fromarray(np.clip(worn, 0, 255).astype(np.uint8)).save(os.path.join(d, "eye_drive_layer_1.png"))


# ---------------------------------------------------------------- blocks

def tile(colour, seed, n=32, contrast=0.35, scale=0.25):
    x, y = grid(n)
    # noise on a ring, so the tile repeats without a seam
    a, b = x / n * math.tau, y / n * math.tau
    r = n * scale / math.tau
    p = np.stack([np.cos(a) * r + np.cos(b) * r, np.sin(a) * r, np.sin(b) * r + 50], -1)
    return base(x.shape, colour) * (1 - contrast / 2 + contrast * fbm(p, 1, seed))[..., None]


def save_block(c, name, frames=0):
    d = os.path.join(ASSETS, "textures", "block", "silence")
    os.makedirs(d, exist_ok=True)
    Image.fromarray(np.clip(c, 0, 255).astype(np.uint8)).save(os.path.join(d, name + ".png"))
    if frames:
        with open(os.path.join(d, name + ".png.mcmeta"), "w") as f:
            json.dump({"animation": {"frametime": 6, "interpolate": True}}, f)


def do_photo():
    """
    The photograph a trap camera takes: a real one of a Silent in the game (tools/silence_photo.png, the middle of
    silence_shots.py's scene "portrait"), printed with grain, a falling-off flash and faded chemistry on instant film.
    """
    src = Image.open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "silence_photo.png")).convert("RGB")
    k = 104
    im = np.asarray(src.resize((k, k), Image.BOX), float) / 255
    x, y = grid(k)
    p = np.stack([x, y, x * 0], -1)
    lum = im.mean(-1, keepdims=True)
    im = (im * 0.45 + lum * 0.55 * np.array([1.06, 1.0, 0.86])) ** 0.8
    fall = np.clip(1.25 - (np.hypot(x - k / 2, y - k * 0.42) / (k * 0.62)) ** 2, 0.12, 1.2)
    im = im * fall[..., None] * (0.86 + 0.28 * noise(p, 0.9, 7))[..., None]
    im = 0.055 + im * np.array([1.12, 1.03, 0.9])
    n = 128
    x, y = grid(n)
    p = np.stack([x, y, x * 0], -1)
    out = np.zeros((n, n, 4))
    card = (np.abs(x - 64) < 59) & (np.abs(y - 64) < 63)
    paper = np.array([226, 220, 204]) * (0.93 + 0.1 * fbm(p, 0.12, 21))[..., None]
    stain = step(0.55, 0.8, fbm(p, 0.045, 23))[..., None]
    out[..., :3] = paper * (1 - stain * np.array([0.10, 0.17, 0.30]))
    edge = (np.abs(x - 64) > 57.6) | (np.abs(y - 64) > 61.6)
    out[edge, :3] *= 0.78
    out[card, 3] = 255
    out[8:8 + k, 12:12 + k, :3] = np.clip(im, 0, 1) * 255
    rim = (np.abs(x - 64) < k / 2 + 1) & (np.abs(y - 60) < k / 2 + 1) & ~((np.abs(x - 64) < k / 2) & (np.abs(y - 60) < k / 2))
    out[rim, :3] *= 0.6
    save_item(out, "silent_photograph")
    face = {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
    hold = lambda r, t_, k_: {"rotation": r, "translation": t_, "scale": [k_] * 3}
    write_json(os.path.join(ASSETS, "models", "item", "silent_photograph.json"), {
        "parent": "minecraft:item/generated", "textures": {"layer0": "tardis_rb:item/silent_photograph"},
        "display": {"firstperson_righthand": hold([0, 0, 4], [0.5, 3.2, 0], 0.42),
                    "firstperson_lefthand": hold([0, 0, 4], [0.5, 3.2, 0], 0.42),
                    "thirdperson_righthand": hold([0, 180, 0], [0, 4, 1], 0.45),
                    "thirdperson_lefthand": hold([0, 180, 0], [0, 4, 1], 0.45),
                    "fixed": dict(face, rotation=[0, 180, 0])}})


def do_blocks():
    from PIL import ImageDraw
    rng = np.random.default_rng(11)
    n = 32
    x, y = grid(n)

    # deepslate somebody has counted on: courses of dark stone, scratched in fives
    c = tile((82, 82, 88), 31, contrast=0.5, scale=0.9)
    row = (y // 16).astype(int)
    shift = np.where(row % 2 == 0, 0, 16)
    fx, fy = (x + shift) % 32, y % 16
    c = mix(c, (38, 38, 43), ((fx < 1.1) | (fy < 1.1)).astype(float))
    c = mix(c, (112, 112, 120), ((fx >= 1.1) & (fx < 2.1) | (fy >= 1.1) & (fy < 2.1)) * 0.45)
    marks = Image.new("L", (n * 8, n * 8), 0)
    draw = ImageDraw.Draw(marks)
    for gx, gy in ((4, 4), (17, 5), (9, 20), (22, 19)):
        for i in range(5 if (gx, gy) != (22, 19) else 3):
            j = rng.normal(0, 0.35, 4)
            s = (gx + i * 1.9 + j[0], gy + j[1], gx + i * 1.9 + j[2], gy + 7 + j[3]) if i < 4 else \
                (gx - 1.2, gy + 5.4, gx + 7.2, gy + 1.8)
            draw.line([v * 8 for v in s], fill=255, width=6)
    m = np.asarray(marks.resize((n, n), Image.BOX)) / 255.0
    c = mix(c, (176, 174, 168), np.clip(m * 1.3, 0, 1))
    save_block(c, "scratched_deepslate")

    # the filter core's casing, its lit heart, and the transmitter's parts
    c = tile((44, 44, 54), 40, contrast=0.5)
    c = mix(c, (20, 20, 26), ((x < 1) | (y < 1) | (x > 31) | (y > 31)).astype(float))
    c = mix(c, (92, 94, 110), (((x > 1) & (x < 2)) | ((y > 1) & (y < 2))) * 0.6)
    for cx in (4.5, 27.5):
        for cy in (4.5, 27.5):
            c = mix(c, (118, 112, 104), (np.hypot(x - cx, y - cy) < 1.5).astype(float))
    save_block(c, "core_casing")
    out = []
    for f in range(8):
        a = f / 8 * math.tau
        p = np.stack([x, y, x * 0], -1)
        v = np.abs(fbm(p + np.array([0, 0, 1.0]) * (2 + math.cos(a)) * 2, 0.16, 51, 3) - 0.5)
        v2 = np.abs(fbm(p + np.array([0, 0, 1.0]) * (2 + math.sin(a)) * 2 + 40, 0.16, 53, 3) - 0.5)
        g = base(x.shape, (16, 20, 38))
        g = mix(g, (60, 92, 190), 1 - step(0, 0.10, np.minimum(v, v2)))
        out.append(mix(g, (206, 226, 255), 1 - step(0, 0.025, np.minimum(v, v2))))
    save_block(np.concatenate(out), "core_heart", 8)

    c = tile((150, 96, 72), 60, contrast=0.4)
    c = mix(c, (78, 120, 104), step(0.56, 0.75, fbm(np.stack([x, y, x * 0], -1), 0.15, 61)) * 0.6)
    c = mix(c, (74, 46, 38), ((x < 1) | (y < 1) | (x > 31) | (y > 31)).astype(float))
    c = mix(c, (208, 150, 116), (((x > 1) & (x < 2)) | ((y > 1) & (y < 2))) * 0.6)
    save_block(c, "transmitter_casing")
    for lit in (False, True):
        f = c.copy()
        r = np.hypot(x - 11, y - 16)
        f = mix(f, (30, 26, 28), (r < 8).astype(float))
        f = mix(f, (96, 90, 90), ((r < 8) & (np.abs(r % 2.6 - 1.3) < 0.5)).astype(float))
        for i, dy in enumerate((9, 15, 21)):
            on = lit or False
            f = mix(f, (255, 84, 60) if on and i == 0 else (240, 190, 90) if on else (70, 40, 36),
                    (np.hypot(x - 25, y - dy) < 1.9).astype(float))
        save_block(f, "transmitter_front" + ("_on" if lit else ""))
    c = tile((168, 170, 178), 70, contrast=0.35)
    r = np.hypot(x - 16, y - 16)
    c = mix(c, (92, 94, 104), (np.abs(r % 5 - 2.5) < 0.5) * 0.7)
    save_block(c, "transmitter_dish")

    # tally marks on a wall, one picture for each count: black ink with a pale scraped edge, so it reads on any wall
    rng = np.random.default_rng(17)
    strokes = []
    for g in range(4):
        gx, gy = (3.5, 18.5)[g % 2], (4.5, 18.5)[g // 2]
        for i in range(5):
            j = rng.normal(0, 0.4, 4)
            strokes.append((gx + i * 2.3 + j[0], gy + j[1], gx + i * 2.3 + j[2], gy + 8.5 + j[3]) if i < 4 else
                           (gx - 1.4, gy + 6.6 + j[1], gx + 8.6, gy + 2 + j[3]))
    for k in range(1, len(strokes) + 1):
        out = np.zeros((n, n, 4))
        for width, colour, alpha in ((1.05, (196, 190, 178), 70), (0.62, (20, 16, 22), 235)):
            m = np.zeros((n, n))
            for s in strokes[:k]:
                d, t = seg(x, y, *s)
                m = np.maximum(m, np.clip(width - d * (0.9 + 0.3 * t) + 0.45, 0, 1))
            a = m * alpha / 255.0
            keep = out[..., 3] / 255.0 * (1 - a)
            total = np.maximum(a + keep, 1e-6)
            out[..., :3] = (np.asarray(colour, float) * a[..., None] + out[..., :3] * keep[..., None]) / total[..., None]
            out[..., 3] = (a + keep) * 255
        Image.fromarray(out.clip(0, 255).astype(np.uint8), "RGBA").save(
            os.path.join(ASSETS, "textures", "block", "silence", f"tally_wall_{k}.png"))

    write_models()


def box(a, b, tex, faces_=None, rotation=None, uv=None):
    e = {"from": a, "to": b, "faces": {}}
    for f in faces_ or ("north", "south", "east", "west", "up", "down"):
        t = tex if isinstance(tex, str) else tex.get(f, tex["*"])
        e["faces"][f] = {"texture": "#" + t}
        if uv:
            e["faces"][f]["uv"] = uv
    if rotation:
        e["rotation"] = rotation
    return e


def write_models():
    m = os.path.join(ASSETS, "models")
    s = os.path.join(ASSETS, "blockstates")
    t = "tardis_rb:block/silence/"
    write_json(os.path.join(m, "block", "scratched_deepslate.json"),
               {"parent": "minecraft:block/cube_all", "textures": {"all": t + "scratched_deepslate"}})
    write_json(os.path.join(s, "scratched_deepslate.json"), {"variants": {"": [
        {"model": "tardis_rb:block/scratched_deepslate"}, {"model": "tardis_rb:block/scratched_deepslate", "y": 90},
        {"model": "tardis_rb:block/scratched_deepslate", "y": 180},
        {"model": "tardis_rb:block/scratched_deepslate", "y": 270}]}})

    # a heart of light held between two claws
    els = [box([2, 0, 2], [14, 2, 14], "casing"), box([4, 2, 4], [12, 3, 12], "casing"),
           box([5, 14, 5], [11, 16, 11], "casing"), box([6, 13, 6], [10, 14, 10], "casing"),
           box([5.5, 5, 5.5], [10.5, 11, 10.5], "heart"),
           box([5, 5.5, 5], [11, 10.5, 11], "heart", rotation={"origin": [8, 8, 8], "axis": "y", "angle": 45})]
    for x0, z0 in ((2.5, 2.5), (11.5, 2.5), (2.5, 11.5), (11.5, 11.5)):
        els.append(box([x0, 2, z0], [x0 + 2, 11, z0 + 2], "casing"))
        ix, iz = (3.5 if x0 < 8 else 10.5), (3.5 if z0 < 8 else 10.5)
        els.append(box([ix, 11, iz], [ix + 2, 14, iz + 2], "casing"))
    write_json(os.path.join(m, "block", "perception_filter_core.json"), {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout",
        "textures": {"particle": t + "core_casing", "casing": t + "core_casing", "heart": t + "core_heart"},
        "elements": els})
    write_json(os.path.join(s, "perception_filter_core.json"),
               {"variants": {"": {"model": "tardis_rb:block/perception_filter_core"}}})

    # a squat set with a speaker in its face, a recorder's cradle on top and a dish on a mast
    def transmitter(on):
        return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": {
            "particle": t + "transmitter_casing", "case": t + "transmitter_casing",
            "front": t + ("transmitter_front_on" if on else "transmitter_front"), "dish": t + "transmitter_dish",
            "dark": t + "core_casing", "heart": t + "core_heart"}, "elements": [
            box([1, 0, 3], [15, 8, 14], {"*": "case", "north": "front"}),
            box([0.5, 0, 2.5], [15.5, 1, 14.5], "dark"), box([1.5, 8, 4], [14.5, 9, 13], "dark"),
            box([3, 9, 5], [7, 10, 9], "heart" if on else "dark"),
            box([10.5, 9, 8], [11.5, 13, 9], "dark"),
            box([7, 11, 5], [15, 12, 13], "dish", rotation={"origin": [11, 11.5, 9], "axis": "x", "angle": -22.5}),
            box([10.5, 12, 8.5], [11.5, 15, 9.5], "heart" if on else "dark",
                rotation={"origin": [11, 11.5, 9], "axis": "x", "angle": -22.5})]}
    write_json(os.path.join(m, "block", "transmitter.json"), transmitter(False))
    write_json(os.path.join(m, "block", "transmitter_on.json"), transmitter(True))
    turn = {"north": 0, "east": 90, "south": 180, "west": 270}

    # a wooden box camera on a tripod: brass lens, a flash dish at its side, and the picture hanging out in front
    def camera(flash, print_):
        els = [box([4, 8, 5], [12, 14, 12], "wood"), box([3.7, 13.4, 4.7], [12.3, 14.2, 12.3], "case"),
               box([3.7, 7.8, 4.7], [12.3, 8.5, 12.3], "case"),
               box([5.8, 9.6, 3.6], [9.8, 13, 5], "case"), box([6.3, 10.1, 2.6], [9.3, 12.5, 3.6], "dark"),
               box([6.8, 10.6, 2.5], [8.8, 12, 2.6], "heart" if flash else "glass"),
               box([10.4, 14.2, 7.5], [11.2, 15.4, 8.3], "case"),
               box([9, 14.6, 6.1], [12.6, 17.2, 7.1], {"*": "case", "north": "white" if flash else "dish"}),
               box([5.2, 14.2, 7], [6.8, 15, 9], "dark"),
               box([7, 6.6, 7], [9, 8, 9], "dark")]
        for x0, z0, ax, an in ((5.4, 4.6, "x", 22.5), (9.8, 4.6, "x", 22.5), (7.6, 9.6, "x", -22.5)):
            els.append(box([x0, -0.4, z0], [x0 + 0.9, 7.6, z0 + 0.9], "wood",
                           rotation={"origin": [x0, 7.4, 8], "axis": ax, "angle": an}))
        if print_:
            els.append(box([5.9, 4.2, 4.4], [9.7, 8.2, 4.5], "photo", ["north", "south"], uv=[0, 0, 16, 16]))
        return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "ambientocclusion": False,
                "textures": {"particle": "minecraft:block/dark_oak_planks", "wood": "minecraft:block/dark_oak_planks",
                             "case": t + "transmitter_casing", "dark": t + "core_casing", "dish": t + "transmitter_dish",
                             "heart": t + "core_heart", "glass": "minecraft:block/tinted_glass",
                             "white": "minecraft:block/white_concrete", "photo": "tardis_rb:item/silent_photograph"},
                "elements": els}
    name = lambda f, p: "trap_camera" + ("_flash" if f else "") + ("_print" if p else "")
    for f_ in (False, True):
        for p_ in (False, True):
            write_json(os.path.join(m, "block", name(f_, p_) + ".json"), camera(f_, p_))
    write_json(os.path.join(s, "trap_camera.json"), {"variants": {
        f"facing={f},flash={str(a).lower()},print={str(b).lower()}": dict(
            {"model": "tardis_rb:block/" + name(a, b)}, **({"y": r} if r else {}))
        for f, r in turn.items() for a in (False, True) for b in (False, True)}})
    write_json(os.path.join(m, "block", "tally_wall.json"), {
        "parent": "minecraft:block/block", "render_type": "minecraft:translucent", "ambientocclusion": False,
        "textures": {"particle": "#marks"}, "elements": [box([0, 0, 15.9], [16, 16, 15.9], "marks", ["north"])]})
    for k in range(1, 21):
        write_json(os.path.join(m, "block", f"tally_wall_{k}.json"), {
            "parent": "tardis_rb:block/tally_wall", "textures": {"marks": t + f"tally_wall_{k}"}})
    write_json(os.path.join(s, "tally_wall.json"), {"variants": {
        f"facing={f},marks={k}": dict({"model": f"tardis_rb:block/tally_wall_{k}"}, **({"y": r} if r else {}))
        for f, r in turn.items() for k in range(1, 21)}})
    write_json(os.path.join(s, "transmitter.json"), {"variants": {
        f"facing={f},lit={str(l).lower()}": dict({"model": "tardis_rb:block/transmitter" + ("_on" if l else "")},
                                                 **({"y": r} if r else {}))
        for f, r in turn.items() for l in (False, True)}})

    # their ship's controls: a stepped pedestal, a sloped ring of levers, and a globe that is dark once it is stopped
    def controls(on):
        heart = "heart" if on else "casing"
        els = [box([2, 0, 2], [14, 2, 14], "casing"), box([4.5, 2, 4.5], [11.5, 8, 11.5], "casing"),
               box([4.5, 2, 4.5], [11.5, 8, 11.5], "casing", rotation={"origin": [8, 8, 8], "axis": "y", "angle": 45}),
               box([1, 8, 1], [15, 10, 15], {"*": "copper"}), box([3, 10, 3], [13, 11, 13], "casing"),
               box([5.5, 11, 5.5], [10.5, 15, 10.5], heart),
               box([5.2, 11.4, 5.2], [10.8, 14.6, 10.8], heart, rotation={"origin": [8, 8, 8], "axis": "y", "angle": 45}),
               box([6.5, 15, 6.5], [9.5, 15.6, 9.5], "copper")]
        lean = 22.5 if on else -22.5
        for a, b, axis in (([3, 10, 1.4], [4, 13.5, 2.4], "x"), ([12, 10, 1.4], [13, 13.5, 2.4], "x"),
                           ([3, 10, 13.6], [4, 13.5, 14.6], "x"), ([12, 10, 13.6], [13, 13.5, 14.6], "x")):
            o = [(a[k] + b[k]) / 2 for k in range(3)]
            rot = {"origin": [o[0], 10, o[2]], "axis": axis, "angle": lean if a[2] < 8 else -lean}
            els.append(box(a, b, "dish", rotation=rot))
        for p in ([5.5, 10, 1.6], [7.5, 10, 1.6], [9.5, 10, 1.6], [5.5, 10, 13.4], [7.5, 10, 13.4], [9.5, 10, 13.4],
                  [1.6, 10, 5.5], [1.6, 10, 9.5], [13.4, 10, 5.5], [13.4, 10, 9.5]):
            els.append(box(p, [p[0] + 1, 10.6, p[2] + 1], heart))
        return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": {
            "particle": t + "core_casing", "casing": t + "core_casing", "heart": t + "core_heart",
            "copper": t + "transmitter_casing", "dish": t + "transmitter_dish"}, "elements": els}
    write_json(os.path.join(m, "block", "silence_ship_console.json"), controls(True))
    write_json(os.path.join(m, "block", "silence_ship_console_dead.json"), controls(False))
    write_json(os.path.join(s, "silence_ship_console.json"), {"variants": {
        "lit=true": {"model": "tardis_rb:block/silence_ship_console"},
        "lit=false": {"model": "tardis_rb:block/silence_ship_console_dead"}}})
    for b in ("scratched_deepslate", "perception_filter_core", "transmitter", "silence_ship_console", "trap_camera"):
        write_json(os.path.join(m, "item", b + ".json"), {"parent": "tardis_rb:block/" + b})


# ---------------------------------------------------------------- sounds

RATE = 44100


def band(sig, lo, hi):
    f = np.fft.rfft(sig)
    k = np.fft.rfftfreq(len(sig), 1 / RATE)
    f *= np.exp(-(np.maximum(0, lo - k) / (lo * 0.25 + 1)) ** 2) * np.exp(-(np.maximum(0, k - hi) / (hi * 0.25)) ** 2)
    return np.fft.irfft(f, len(sig))


def room(sig, seconds, wet, rng):
    """A short dark echo."""
    n = int(RATE * seconds)
    ir = rng.normal(0, 1, n) * np.exp(-np.arange(n) / RATE * 5 / seconds)
    ir = band(ir, 120, 2600)
    size = len(sig) + n
    r = np.fft.irfft(np.fft.rfft(sig, size) * np.fft.rfft(ir, size), size)
    r /= np.abs(r).max() + 1e-9
    out = np.zeros(size)
    out[:len(sig)] = sig / (np.abs(sig).max() + 1e-9)
    return out * (1 - wet) + r * wet


def save_sound(name, sig, peak=0.8):
    n = min(len(sig) // 4, 400)
    sig = sig / (np.abs(sig).max() + 1e-9) * peak
    sig[-n:] *= np.linspace(1, 0, n)
    d = os.path.join(SOUND_ASSETS, "sounds")
    os.makedirs(d, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        w = os.path.join(tmp, "s.wav")
        with wave.open(w, "wb") as f:
            f.setnchannels(1)
            f.setsampwidth(2)
            f.setframerate(RATE)
            f.writeframes((sig * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", w, "-map_metadata", "-1", "-fflags", "+bitexact",
                        "-flags:a", "+bitexact", "-c:a", "libvorbis", "-q:a", "3", os.path.join(d, name + ".ogg")],
                       check=True)


def throat(seconds, rng, pitch, syllables):
    """A voice with no words left in it: a rough low source through moving formants, chopped into syllables."""
    n = int(RATE * seconds)
    t = np.arange(n) / RATE
    wob = np.cumsum(rng.normal(0, 1, n))
    wob = band(wob, 0.8, 7)
    wob /= np.abs(wob).max()
    ph = np.cumsum(pitch * (1 + 0.10 * wob)) / RATE
    src = 2 * (ph % 1) - 1 + 0.6 * (2 * ((ph * 0.503) % 1) - 1) + rng.normal(0, 0.55, n)
    out = np.zeros(n)
    env = np.zeros(n)
    edges = np.linspace(0.04, 0.96, syllables + 1)
    for i in range(syllables):
        a, b = edges[i], edges[i + 1] - 0.02
        e = np.exp(-((t / seconds - (a + b) / 2) / ((b - a) * 0.36)) ** 4)
        env += e * rng.uniform(0.6, 1)
        f1, f2 = rng.uniform(260, 620), rng.uniform(800, 1700)
        out += e * (band(src, f1 * 0.8, f1 * 1.2) * 1.5 + band(src, f2 * 0.9, f2 * 1.1) + band(src, 2400, 3300) * 0.35)
    rattle = 0.75 + 0.25 * np.sign(np.sin(math.tau * 31 * t + wob * 9))
    return out * rattle


def do_sounds():
    rng = np.random.default_rng(1969)
    for i in (1, 2):
        n = int(RATE * 1.9)
        t = np.arange(n) / RATE
        s = band(rng.normal(0, 1, n), 260, 1500 + 300 * i) * np.sin(math.pi * t / 1.9) ** 1.5
        s *= 0.65 + 0.35 * np.abs(np.sin(math.tau * (15 + 4 * i) * t))
        save_sound(f"breath{i}", room(s, 0.7, 0.35, rng), 0.6)
    for i, syl in ((1, 7), (2, 9), (3, 6)):
        save_sound(f"voice{i}", room(throat(2.2 + 0.25 * i, rng, 62 + 5 * i, syl), 0.8, 0.35, rng), 0.75)
    for i in (1, 2):
        n = int(RATE * 0.8)
        t = np.arange(n) / RATE
        s = (band(rng.normal(0, 1, n), 700, 4200) + throat(0.8, rng, 118, 1) * 0.8) * np.exp(-t * 5) * step(0, 0.03, t)
        save_sound(f"hurt{i}", room(s, 0.4, 0.25, rng), 0.7)
    n = int(RATE * 2.1)
    t = np.arange(n) / RATE
    f = 50 + 70 * (t / 2.1) ** 2
    hum = np.sign(np.sin(math.tau * np.cumsum(f) / RATE)) * 0.4 + np.sin(math.tau * np.cumsum(f * 2.01) / RATE)
    crackle = (rng.random(n) > 1 - 0.0022 * (t / 2.1) ** 2) * rng.normal(0, 6, n)
    s = (band(hum, 40, 900) + band(np.convolve(crackle, np.exp(-np.arange(300) / 40), "same"), 900, 9000)) * (
        0.15 + (t / 2.1) ** 1.6)
    save_sound("charge", s, 0.7)
    n = int(RATE * 0.9)
    t = np.arange(n) / RATE
    gate = np.repeat(rng.random(n // 380 + 1) > 0.32, 380)[:n]
    s = band(rng.normal(0, 1, n), 200, 11000) * np.exp(-t * 4.5) * (0.35 + 0.65 * gate)
    s += np.sin(math.tau * (120 * t - 40 * t ** 2)) * np.exp(-t * 9) * 1.2
    save_sound("discharge", room(s, 0.8, 0.3, rng), 0.95)
    n = int(RATE * 0.22)
    t = np.arange(n) / RATE
    s = band(rng.normal(0, 1, n), 90, 700) * (t / 0.22) ** 3
    save_sound("skip", s, 0.35)
    n = int(RATE * 0.28)
    t = np.arange(n) / RATE
    s = (np.sin(math.tau * 1870 * t) + 0.3 * np.sin(math.tau * 3740 * t)) * ((t < 0.07) | ((t > 0.13) & (t < 0.2)))
    save_sound("recorder", s, 0.4)
    v = throat(3.4, rng, 66, 11)
    n = len(v)
    hiss = band(rng.normal(0, 1, n), 1200, 5200)
    v = band(np.tanh(v / np.abs(v).max() * 4), 420, 2900)
    save_sound("broadcast", v / np.abs(v).max() + hiss / np.abs(hiss).max() * 0.16, 0.7)
    n = int(RATE * 0.38)
    t = np.arange(n) / RATE
    f = 240 + 1500 * np.exp(-t * 26)
    s = np.sin(math.tau * np.cumsum(f) / RATE) * np.exp(-t * 14) + band(rng.normal(0, 1, n), 1500, 8000) * np.exp(-t * 40)
    save_sound("sidearm", room(s, 0.25, 0.2, rng), 0.6)


if __name__ == "__main__":
    kinds = {"skin": do_skin, "agents": do_agents, "photo": do_photo, "items": do_items, "blocks": do_blocks, "sounds": do_sounds}
    for k in sys.argv[1:] or kinds:
        kinds[k]()
        print(k)