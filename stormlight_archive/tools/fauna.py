"""Roshar's fauna, second pass: axehounds, chasmfiends and skyeels. Their rigs (bones, boxes, legs, springs, actions,
hitboxes), their skins and glow layers, and their sounds, made here so they stay in step (as chull.py does the chull).

Writes, under the mod's generated resources:
- data/stormlight_archive/rig/<name>.json: the API's RigDef (api/docs/rigs.md)
- assets/stormlight_archive/textures/entity/<name>[_<variant>].png and <name>_glow.png: skins painted per box face by
  what the box is (carapace plate, hide, joint, claw, eye, fin membrane...), and what glows
- assets/stormlight_archive/textures/particle/{luckspren,smokespren}_<n>.png: the spren that follow them
- assets/stormlight_archive/sounds/entity/<name>/*.ogg and their sounds.json entries: synthesised, libvorbis

Bones are written here by their real rest placement (absolute position and facing in model pixels, y down, head to -z,
ground at y 24); the tool turns them into Blockbench-style pivots and parent-relative rotations, which is what the rig
reads. A limb is a bone whose boxes run down its own +y from its pivot to the next joint, so legs line up with IK.

Canon (paraphrased, Stormlight Archive wiki) and our guesses: docs/plans/roshar-fauna.md.

Run by export_mod_data.py; or alone: python3 fauna.py <generated resources folder>.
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

NS = "stormlight_archive"


# ================================================================ geometry
def rot(deg):
    """Minecraft's part rotation (z, then y, then x: R = Rz Ry Rx), degrees, in model space (y down)."""
    x, y, z = (math.radians(v) for v in deg)
    rx = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
    ry = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
    rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
    return rz @ ry @ rx


def euler(r):
    """Degrees (x, y, z) with rot(...) == r."""
    y = math.asin(max(-1.0, min(1.0, -r[2, 0])))
    if abs(math.cos(y)) > 1e-6:
        x = math.atan2(r[2, 1], r[2, 2])
        z = math.atan2(r[1, 0], r[0, 0])
    else:
        x = math.atan2(-r[1, 2], r[1, 1])
        z = 0.0
    return [round(math.degrees(v), 3) for v in (x, y, z)]


def facing(d, roll=0.0):
    """A rotation turning the bone's +y onto direction d (model space), turned {@code roll} degrees about it."""
    d = np.asarray(d, float)
    d = d / np.linalg.norm(d)
    x = math.asin(max(-1.0, min(1.0, d[2])))
    z = math.atan2(-d[0], d[1])
    r = rot((math.degrees(x), 0, math.degrees(z)))
    if roll:
        a = math.radians(roll)
        k = d
        kx = np.array([[0, -k[2], k[1]], [k[2], 0, -k[0]], [-k[1], k[0], 0]])
        rr = np.eye(3) + math.sin(a) * kx + (1 - math.cos(a)) * kx @ kx
        r = rr @ r
    return r


class Rig:
    def __init__(self, name, scale):
        self.name = name
        self.scale = scale          # the rig's scale: model pixels per block = 16 / scale
        self.bones = {}             # name -> dict
        self.order = []

    def bone(self, name, parent, pos, r=None, boxes=()):
        """A bone at absolute rest position {@code pos} facing {@code r} (3x3, model space; None = unturned), with
        boxes [(origin relative to the pivot in the bone's own frame, size, role, inflate)]."""
        self.bones[name] = {"parent": parent, "pos": np.asarray(pos, float),
                            "r": np.eye(3) if r is None else np.asarray(r, float), "boxes": []}
        self.order.append(name)
        for b in boxes:
            self.box(name, *b)
        return name

    def box(self, bone, origin, size, role, inflate=0.0, mirror=False):
        self.bones[bone]["boxes"].append({"origin": [float(v) for v in origin], "size": [float(v) for v in size],
                                          "role": role, "inflate": inflate, "mirror": mirror})

    def abox(self, bone, lo, size, role, inflate=0.0):
        """A box given by its absolute corner (for unturned bones)."""
        p = self.bones[bone]["pos"]
        self.box(bone, np.asarray(lo, float) - p, size, role, inflate)

    def limb(self, name, parent, start, end, w, d=None, role="leg", taper=None, roll=0.0, extra=()):
        """A bone from {@code start} to {@code end} (absolute), its box running down its +y, {@code w} x {@code d}
        thick; {@code taper} adds a thinner second box over the far half. Returns the end point."""
        start, end = np.asarray(start, float), np.asarray(end, float)
        length = float(np.linalg.norm(end - start))
        d = w if d is None else d
        boxes = [((-w / 2, 0, -d / 2), (w, length, d), role)]
        if taper:
            boxes = [((-w / 2, 0, -d / 2), (w, length * 0.55, d), role),
                     ((-taper / 2, length * 0.5, -taper / 2), (taper, length * 0.5, taper), role)]
        self.bone(name, parent, start, facing(end - start, roll), boxes + list(extra))
        self.bones[name]["end"] = end
        self.bones[name]["thick"] = max(w, d)
        return end

    def limb_boxes(self, name, bone, n, damage, scale=1.0):
        """Hitboxes along a limb bone (from limb()): {@code n} pieces, each an upright box round its stretch of the
        limb at rest, so a slanted limb is covered by a stair of small boxes instead of one big one that is mostly air
        (the Ender Dragon's way: a box can't turn). Sizes in rig units (16 model pixels)."""
        b = self.bones[bone]
        start, end, w = b["pos"], b["end"], b["thick"] * scale
        length = float(np.linalg.norm(end - start))
        d = (end - start) / length
        piece = length / n
        out = []
        for k in range(n):
            ext = np.abs(d) * piece + w
            out.append({"name": name, "bone": bone, "center": self.bb_point(bone, (0, piece * (k + 0.5), 0)),
                        "width": round(float(max(ext[0], ext[2])) / 16, 3), "height": round(float(ext[1]) / 16, 3),
                        "damage": damage})
        return out

    def carry(self, dirs):
        """How bones are carried while the creature goes about: the direction (absolute, model space) each named bone
        then points along, reached by the smallest turn from its rest facing (no twist about itself); written as each
        bone's turn on top of its rest rotation (RigDef.Bone.carry), its parent carried too."""
        facings = {}
        for n, d in dirs.items():
            r0 = self.bones[n]["r"]
            a = r0 @ np.array([0.0, 1.0, 0.0])
            b = np.asarray(d, float) / np.linalg.norm(d)
            v = np.cross(a, b)
            c = float(np.dot(a, b))
            k = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])
            facings[n] = (np.eye(3) + k + k @ k / (1 + c)) @ r0
        for n, rc in facings.items():
            b = self.bones[n]
            p = b["parent"]
            pr = self.bones[p]["r"] if p else np.eye(3)
            prc = facings.get(p, pr)
            rest = pr.T @ b["r"]
            held = prc.T @ np.asarray(rc, float)
            b["carry"] = euler(rest.T @ held)

    def tip(self, name, local):
        """Where a point given in a bone's own frame (relative to its pivot) is, absolute at rest."""
        b = self.bones[name]
        return b["pos"] + b["r"] @ np.asarray(local, float)

    # ---------------------------------------------------------------- output
    def pivots(self):
        """Blockbench pivots: a root's is its position; a child's is its parent's plus the offset unturned by the
        parent's facing (which is how the rig places it)."""
        bb = {}
        for n in self.order:
            b = self.bones[n]
            if b["parent"] is None:
                bb[n] = b["pos"]
            else:
                p = self.bones[b["parent"]]
                bb[n] = bb[b["parent"]] + p["r"].T @ (b["pos"] - p["pos"])
        return bb

    def bone_json(self):
        bb = self.pivots()
        out = {}
        for n in self.order:
            b = self.bones[n]
            local = b["r"] if b["parent"] is None else self.bones[b["parent"]]["r"].T @ b["r"]
            out[n] = {**({"parent": b["parent"]} if b["parent"] else {}),
                      "pivot": [round(float(v), 3) for v in bb[n]], "rotation": euler(local),
                      "cubes": [{"uv": x.get("uv", [0, 0]), "origin": [round(v, 3) for v in x["origin"]],
                                 "size": [round(v, 3) for v in x["size"]],
                                 **({"inflate": x["inflate"]} if x["inflate"] else {}),
                                 **({"mirror": True} if x["mirror"] else {})} for x in b["boxes"]],
                      **({"carry": b["carry"]} if "carry" in b else {})}
        return out

    def foot(self, lower, length):
        """A leg's rest foot tip as the rig reads it: the lower bone's Blockbench pivot plus the tip in its frame."""
        bb = self.pivots()
        return [round(float(v), 3) for v in bb[lower] + np.array([0, length, 0])]

    def bb_point(self, bone, local):
        """A point given in a bone's frame, in the rig's Blockbench terms (hitbox centres, cue points)."""
        return [round(float(v), 3) for v in self.pivots()[bone] + np.asarray(local, float)]


# ================================================================ texture packing and painting
def pack(rig, width):
    boxes = [b for n in rig.order for b in rig.bones[n]["boxes"]]
    for b in boxes:
        w, h, d = (max(1, math.ceil(v - 1e-6)) for v in b["size"])
        b["_whd"] = (w, h, d)
        b["_wh"] = (2 * d + 2 * w, d + h)
    order = sorted(boxes, key=lambda b: (-b["_wh"][1], -b["_wh"][0]))
    x = y = shelf = 0
    for b in order:
        bw, bh = b["_wh"]
        if bw > width:
            return None
        if x + bw > width:
            x, y, shelf = 0, y + shelf, 0
        b["uv"] = [x, y]
        x += bw
        shelf = max(shelf, bh)
    return y + shelf


def layout(rig):
    for w in (64, 128, 256, 512, 1024, 2048):
        h = pack(rig, w)
        if h is not None and h <= w:
            return w, (w // 2 if h <= w // 2 else w)
    raise SystemExit(rig.name + ": boxes don't fit a 2048 skin")


def smooth_noise(rng, h, w, cell):
    """Value noise, about {@code cell} pixels a blob, -1..1."""
    gh, gw = h // cell + 2, w // cell + 2
    g = rng.random((gh, gw)) * 2 - 1
    yy = np.linspace(0, gh - 1.001, h)
    xx = np.linspace(0, gw - 1.001, w)
    y0, x0 = yy.astype(int), xx.astype(int)
    fy, fx = (yy - y0)[:, None], (xx - x0)[None, :]
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    a = g[y0][:, x0]
    b = g[y0][:, x0 + 1]
    c = g[y0 + 1][:, x0]
    d = g[y0 + 1][:, x0 + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def paint_face(rgb, glow, x0, y0, fw, fh, spec, face, rng):
    """One face of one box: base colour by face, mottling, darker toward the ground, patterns, rim shading."""
    key = "top" if face == "top" else "bottom" if face == "bottom" else "side"
    base = np.array(spec[key], float)
    j = np.arange(fh)[:, None] * np.ones((1, fw))
    i = np.ones((fh, 1)) * np.arange(fw)[None, :]
    c = np.ones((fh, fw, 3)) * base
    k = 1 + spec.get("mottle", 0.12) * smooth_noise(rng, fh, fw, max(2, spec.get("blob", 3)))
    k *= 1 + spec.get("grain", 0.06) * (rng.random((fh, fw)) * 2 - 1)
    if key == "side" and fh > 2:
        k *= 1.06 - spec.get("shade", 0.28) * j / max(fh - 1, 1)         # darker toward the ground
    seam = spec.get("seams")
    if seam:                                                           # plate seams across the long way
        period, dark = seam
        if key in ("top", "bottom"):
            k *= np.where((j % period) == period - 1, dark, 1.0)
            k *= np.where((j % period) == 0, 1.08, 1.0)                # each plate's lit leading edge
        elif face in ("west", "east"):
            k *= np.where((i % period) == period - 1, dark, 1.0)
    sc = spec.get("scales")
    if sc:                                                             # small offset scales
        row = (j // sc).astype(int)
        cell_i = (i + (row % 2) * sc / 2) % sc
        cell_j = j % sc
        k *= np.where((cell_j == sc - 1) | (cell_i < 0.75), 0.86, 1.0)
        k *= np.where(cell_j == 0, 1.06, 1.0)
    st = spec.get("stripe")
    if st and key == "top":                                            # a dorsal stripe down the middle
        col, width = st
        m = np.abs(i - (fw - 1) / 2) <= width / 2
        c[m] = c[m] * 0.4 + np.array(col, float) * 0.6
    bands = spec.get("bands")
    if bands and key == "side":                                        # bands across (fins, banded tails)
        period, col = bands
        m = (i % period) < max(1, period // 3)
        c[m] = c[m] * 0.5 + np.array(col, float) * 0.5
    sp = spec.get("spots")
    if sp:                                                             # flecks: crem crust, pale speckles
        share, col = sp
        m = rng.random((fh, fw)) < share * (1.4 if key == "top" else 0.8)
        c[m] = c[m] * 0.45 + np.array(col, float) * 0.55
    edge = spec.get("edge", 0.0)
    if edge and key == "side" and fh > 2:
        k = k * np.where(j == 0, 1 + edge, 1.0)                        # lit upper edge
    rim = spec.get("rim", 0.12)
    if rim and fw > 2 and fh > 2:
        border = (i == 0) | (j == 0) | (i == fw - 1) | (j == fh - 1)
        k = k * np.where(border & (j > 0), 1 - rim, 1.0)
    vein = spec.get("veins")
    if vein and key != "side":                                         # fin membrane: rays across
        period, dark = vein
        k *= np.where((i % period) == 0, dark, 1.0)
    c = c * k[..., None]
    eye = spec.get("eye")
    if eye and face == "front" or (eye and spec.get("eye_all")):
        c[...] = np.array(eye, float)
        if fw >= 2 and fh >= 2:
            c[0, 0] = (230, 236, 226)                                  # the glint
    rgb[y0:y0 + fh, x0:x0 + fw, :3] = np.clip(c, 0, 255).astype(np.uint8)
    rgb[y0:y0 + fh, x0:x0 + fw, 3] = 255
    g = spec.get("glow")
    if g is not None and glow is not None:
        gc = np.ones((fh, fw, 3)) * np.array(g, float)
        gc *= (0.85 + 0.15 * rng.random((fh, fw)))[..., None]
        glow[y0:y0 + fh, x0:x0 + fw, :3] = np.clip(gc, 0, 255).astype(np.uint8)
        glow[y0:y0 + fh, x0:x0 + fw, 3] = 255


def paint(rig, size, palette, seed):
    tw, th = size
    rgb = np.zeros((th, tw, 4), np.uint8)
    glow = np.zeros((th, tw, 4), np.uint8)
    rng = np.random.default_rng(seed)
    for n in rig.order:
        for b in rig.bones[n]["boxes"]:
            w, h, d = b["_whd"]
            u, v = b["uv"]
            spec = palette[b["role"]]
            faces = {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "west": (u, v + d, d, h),
                     "front": (u + d, v + d, w, h), "east": (u + d + w, v + d, d, h),
                     "back": (u + 2 * d + w, v + d, w, h)}
            for face, (fx, fy, fw, fh) in faces.items():
                paint_face(rgb, glow, fx, fy, fw, fh, spec, face, rng)
    return rgb, (glow if glow[..., 3].any() else None)


# ================================================================ sounds
RATE = 22050


def env(n, attack, release):
    e = np.ones(n)
    a, r = max(1, int(attack * RATE)), max(1, int(release * RATE))
    e[:a] = np.linspace(0, 1, a)
    e[-r:] *= np.linspace(1, 0, r)
    return e


def osc(freq, kind="saw"):
    """A tone following a frequency curve (Hz per sample)."""
    ph = 2 * math.pi * np.cumsum(freq) / RATE
    if kind == "sine":
        return np.sin(ph)
    if kind == "square":
        return np.tanh(3 * np.sin(ph))
    out = np.zeros_like(ph)
    for h in range(1, 9):                       # a soft saw: brassy, not buzzy
        out += np.sin(h * ph) / h * (0.92 ** h)
    return out


def band(sig, lo, hi):
    """Keeps the frequencies between lo and hi (soft edges)."""
    f = np.fft.rfftfreq(sig.size, 1 / RATE)
    s = np.fft.rfft(sig)
    m = 1 / (1 + ((lo / np.maximum(f, 1)) ** 4)) * 1 / (1 + ((f / hi) ** 4))
    return np.fft.irfft(s * m, sig.size)


def formant(sig, centres, q=6.0):
    """A voice's resonances: peaks at the given frequencies over the source."""
    f = np.fft.rfftfreq(sig.size, 1 / RATE)
    s = np.fft.rfft(sig)
    m = np.full(f.size, 0.15)
    for c, gain in centres:
        m += gain / (1 + ((f - c) / (c / q)) ** 2)
    return np.fft.irfft(s * m, sig.size)


def curve(n, *points):
    """A curve through (share of the length, value) points."""
    xs = [p[0] for p in points]
    ys = [p[1] for p in points]
    return np.interp(np.linspace(0, 1, n), xs, ys)


def noise(rng, n, smooth=1):
    x = rng.normal(0, 1, n)
    return np.convolve(x, np.ones(smooth) / smooth, "same") if smooth > 1 else x


def mix(*parts, at=None):
    at = at or [0] * len(parts)
    n = max(int(a * RATE) + p.size for p, a in zip(parts, at))
    out = np.zeros(n)
    for p, a in zip(parts, at):
        s = int(a * RATE)
        out[s:s + p.size] += p
    return out


def clicks(rng, n=3, gap=0.09, sharp=1.0, pitch=(1800, 2600)):
    out = np.zeros(int((n * gap + 0.12) * RATE))
    for k in range(n):
        at = int((k * gap + rng.uniform(0, 0.02)) * RATE)
        m = int(0.025 * RATE)
        burst = rng.normal(0, 1, m) * np.exp(-np.arange(m) / (m / 6)) * sharp
        burst = burst - np.convolve(burst, np.ones(4) / 4, "same")
        tick = np.sin(2 * math.pi * rng.uniform(*pitch) * np.arange(m) / RATE) * np.exp(-np.arange(m) / (m / 4))
        out[at:at + m] += burst * 0.8 + tick * 0.5
    return out


def thud(rng, dur=0.5, f0=42):
    t = np.arange(int(dur * RATE)) / RATE
    body = np.sin(2 * math.pi * np.cumsum(f0 * (1 + 0.6 * np.exp(-t * 18))) / RATE) * np.exp(-t * 7)
    grit = band(noise(rng, t.size), 80, 900) * np.exp(-t * 22) * 0.6
    return body + grit


def write_ogg(sig, path):
    sig = sig / max(np.abs(sig).max(), 1e-6) * 0.85
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        wav = tmp.name
    with wave.open(wav, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes((sig * 32767).astype(np.int16).tobytes())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", "4", path],
                   check=True)
    os.unlink(wav)


# ================================================================ the axehound
# Canon (paraphrased): domesticated, dog-like, arthropod; angular head with two sensitive antennae and ear holes; six
# legs, running on four with the front two claws pulled in close to the body; a scaly hide where carapace and skin
# fuse, smooth and more pliable than true shell, barely shelled; up to a man's waist; noted for intelligence and a
# trumpeting call; wild ones are larger and rove in packs. Ours: 32 model pixels a block (rig scale 0.5), so the skin
# is twice as fine as a vanilla mob's; a tapering tail is our guess.
def axehound():
    r = Rig("axehound", 0.5)
    S = 1.0
    # spine: chest (front body, the root) and loin (rear), springy against each other
    r.bone("chest", None, (0, 2, -8))
    # canon: barely shelled, a lean hound; the hide is carapace fused with skin, so the "plates" are thin, flush and
    # close to the hide's colour, and the belly tucks up to a narrow waist
    r.abox("chest", (-5, -3, -19), (10, 10, 15), "hide")
    r.abox("chest", (-4, 6, -18), (8, 2.5, 12), "belly")
    for k, z in enumerate((-19, -14.5, -10)):                     # fused shoulder shell, barely raised
        r.abox("chest", (-4.6, -3.6, z), (9.2, 1, 5), "plate", 0.1)
    r.bone("loin", "chest", (0, 2, -4))
    r.abox("loin", (-4, -2.5, -4.5), (8, 7.5, 14), "hide")
    r.abox("loin", (-3, 4, -3.5), (6, 1.5, 9), "belly")
    for z in (-4.5, -0.5, 3.5):
        r.abox("loin", (-3.6, -3.1, z), (7.2, 1, 4.5), "plate", 0.1)
    # tail (our guess): four tapering plated segments, carried low and out
    prev, pt = "loin", np.array([0, 0.0, 9.5])
    for k, (L, w) in enumerate(((5, 5.5), (5, 4.5), (4.5, 3.5), (4, 2.5))):
        nxt = pt + np.array([0, 1.4 - 0.2 * k, L])
        r.bone(f"tail{k + 1}", prev, pt, facing(nxt - pt), [
            ((-w / 2, 0, -w / 2 + 0.3), (w, L, w * 0.8), "hide"),
            ((-w / 2 + 0.4, 0.4, -w / 2 - 0.4), (w - 0.8, L - 0.8, 1), "plate")])
        prev, pt = f"tail{k + 1}", nxt
    # neck and head: long and angular, held forward
    r.bone("neck", "chest", (0, -0.5, -18.5), facing((0, -0.45, -1)))
    r.box("neck", (-3.5, 0, -3), (7, 8, 6), "hide")
    r.box("neck", (-3, 0, -3.9), (6, 7, 1.2), "plate", 0.2)
    head = r.tip("neck", (0, 8, 0))
    r.bone("head", "neck", head)
    r.abox("head", head + (-4, -4, -6), (8, 7, 7), "hide")                 # skull
    r.abox("head", head + (-3.5, -5, -6.5), (7, 1.5, 6.5), "plate", 0.2)   # crest plate
    r.abox("head", head + (-1, -5.8, -5.5), (2, 1, 5), "plate")            # crest ridge
    r.abox("head", head + (-3, -3, -11), (6, 4.5, 5), "hide")              # snout: angular, not long
    r.abox("head", head + (-2, -2.6, -13.5), (4, 3.4, 2.5), "snout")       # muzzle tip
    r.abox("head", head + (-3.2, -3.6, -10.5), (6.4, 1, 4), "plate", 0.1)
    for s in (-1, 1):
        r.abox("head", head + (3.6 * s - 0.6, -2.5, -5.5), (1.2, 1.4, 1.6), "eye")
        r.abox("head", head + (4 * s - 0.5, -1.5, -2.5), (1, 2, 2), "earhole")
        r.abox("head", head + (3.8 * s - 0.7, 0.5, -9), (1.4, 1, 5), "plate")    # cheek ridge
    r.bone("jaw", "head", head + (0, 2.5, -4))
    r.abox("jaw", head + (-2.8, 2.5, -13), (5.6, 2, 9), "belly")
    r.abox("jaw", head + (-2.3, 1.7, -13), (4.6, 0.8, 8), "teeth")
    r.abox("head", head + (-2.3, 1.7, -13), (4.6, 0.8, 8), "teeth")
    # antennae: long, sensitive, from the brow, three springy segments each
    for side, s in (("left", 1), ("right", -1)):
        a = head + np.array([1.6 * s, -4.6, -5.5])
        prev = "head"
        for k, (L, d) in enumerate(((5, (0.25 * s, -1, -0.5)), (5, (0.3 * s, -0.4, -1)), (4.5, (0.2 * s, 0.25, -1)))):
            b = a + np.asarray(d, float) / np.linalg.norm(d) * L
            t = 0.9 - 0.2 * k
            r.bone(f"antenna_{side}{k + 1}", prev, a, facing(b - a), [((-t / 2, 0, -t / 2), (t, L, t), "antenna")])
            prev, a = f"antenna_{side}{k + 1}", b
    # the front claws: a third pair of limbs held folded tight under the chest (a mantis' fold)
    for side, s in (("left", 1), ("right", -1)):
        sh = np.array([3.8 * s, 6.5, -17.5])
        el = sh + np.array([0.6 * s, 4.5, -3])
        wr = el + np.array([-0.2 * s, -4.5, -1.2])
        r.limb(f"claw_arm_{side}", "chest", sh, el, 2.4, role="hide")
        r.limb(f"claw_fore_{side}", f"claw_arm_{side}", el, wr, 2, role="plate")
        tipp = wr + np.array([0, 1.5, -4.5])
        r.limb(f"claw_hand_{side}", f"claw_fore_{side}", wr, tipp, 1.8, 1.4, role="claw", extra=[
            ((-0.4, 2.5, -1.6), (0.8, 2.8, 0.8), "claw"), ((-0.9, 3.5, 0.3), (0.7, 1.8, 0.7), "claw")])
    # four walking legs: shoulders and hips, knees bending as a dog's
    legs = []
    for side, s in (("left", 1), ("right", -1)):
        for end, (hip, knee, foot) in (("front", ((4.6, 5, -13), (5.4, 14.5, -14.2), (5.6, 24, -12.6))),
                                       ("back", ((4.4, 4.5, 4.2), (5.2, 12.5, 8.4), (5.4, 24, 5.6)))):
            hip, knee, foot = (np.array([p[0] * s, p[1], p[2]]) for p in (hip, knee, foot))
            r.limb(f"{end}_thigh_{side}", "chest" if end == "front" else "loin", hip, knee, 3.6, 4.2, role="hide")
            L = float(np.linalg.norm(foot - knee))
            r.limb(f"{end}_shin_{side}", f"{end}_thigh_{side}", knee, foot, 2.4, role="leg", extra=[
                ((-1.6, L - 1.6, -2.6), (3.2, 1.6, 3.6), "foot"),
                ((-1.4, L - 1.1, -3.6), (0.8, 1.1, 1.2), "claw"), ((0.6, L - 1.1, -3.6), (0.8, 1.1, 1.2), "claw")])
            r.box(f"{end}_thigh_{side}", (-2.1, -0.5, -2.6), (4.2, 5, 1.2), "plate", 0.15)
            legs.append({"upper": f"{end}_thigh_{side}", "lower": f"{end}_shin_{side}",
                         "foot": r.foot(f"{end}_shin_{side}", L),
                         "group": 0 if (side == "left") == (end == "front") else 1, "spread": 1.0})
    return r, legs


AXEHOUND_PAL = {
    # muted: a dusky umber-grey hide, slate-brown plates with paler rims, a bone-pale belly
    "hide": {"top": (122, 106, 94), "side": (108, 93, 82), "bottom": (151, 134, 118), "scales": 2, "mottle": 0.1,
             "shade": 0.3},
    "belly": {"top": (177, 158, 134), "side": (165, 146, 125), "bottom": (184, 165, 141), "scales": 2, "shade": 0.1},
    "plate": {"top": (112, 98, 90), "side": (100, 87, 79), "bottom": (128, 113, 103), "seams": (4, 0.88), "edge": 0.15,
              "mottle": 0.12, "spots": (0.01, (160, 146, 128))},
    "snout": {"top": (99, 87, 82), "side": (89, 77, 73), "bottom": (141, 122, 108), "shade": 0.2},
    "leg": {"top": (103, 89, 80), "side": (96, 82, 73), "bottom": (129, 113, 99), "scales": 2},
    "foot": {"top": (82, 73, 68), "side": (75, 66, 61), "bottom": (61, 54, 49)},
    "claw": {"top": (61, 51, 49), "side": (51, 44, 42), "bottom": (42, 35, 33), "edge": 0.4},
    "antenna": {"top": (75, 66, 63), "side": (68, 59, 56), "bottom": (68, 59, 56), "bands": (3, (141, 127, 108))},
    "eye": {"top": (25, 23, 25), "side": (25, 23, 25), "bottom": (25, 23, 25), "eye": (28, 25, 30), "eye_all": True,
            "rim": 0},
    "earhole": {"top": (47, 40, 37), "side": (33, 28, 28), "bottom": (47, 40, 37), "rim": 0},
    "teeth": {"top": (231, 219, 193), "side": (212, 200, 177), "bottom": (200, 188, 165), "rim": 0},
}
# coat variants (synced): the same body in other muted hides
AXEHOUND_VARIANTS = {
    "slate": {"hide": ((108, 108, 108), (94, 94, 96), (141, 139, 132)), "plate": ((97, 97, 97), (84, 84, 86), (126, 125, 118))},
    "rust": {"hide": ((136, 106, 84), (120, 92, 73), (162, 139, 115)), "plate": ((122, 95, 75), (108, 82, 65), (145, 125, 103))},
    "sand": {"hide": ((155, 139, 113), (139, 122, 99), (177, 162, 136)), "plate": ((139, 125, 101), (125, 109, 89), (159, 145, 122))},
}


def axehound_rig(r, legs):
    def pose(**kw):
        return {k: list(v) for k, v in kw.items()}
    jaw_open = pose(jaw=(28, 0, 0))
    actions = {
        # trumpet: head thrown up, jaw wide, antennae back, chest lifted (the call that gathers a pack)
        "trumpet": {"ticks": 36, "lock": True, "keys": [
            {"t": 6, "pose": pose(neck=(-28, 0, 0), head=(-18, 0, 0), jaw=(10, 0, 0), chest=(-6, 0, 0),
                                  antenna_left1=(-25, 0, 0), antenna_right1=(-25, 0, 0)), "move": [0, -1, 0]},
            {"t": 12, "pose": pose(neck=(-34, 0, 0), head=(-24, 0, 0), jaw=(38, 0, 0), chest=(-8, 0, 0),
                                   antenna_left1=(-35, 0, 0), antenna_right1=(-35, 0, 0)), "move": [0, -1.5, 0]},
            {"t": 26, "pose": pose(neck=(-30, 0, 0), head=(-20, 0, 0), jaw=(32, 0, 0), chest=(-7, 0, 0),
                                   antenna_left1=(-35, 0, 0), antenna_right1=(-35, 0, 0)), "move": [0, -1.5, 0]}]},
        # bite: crouch, lunge with the head, the folded claws lashing out
        "bite": {"ticks": 14, "lock": False, "keys": [
            {"t": 3, "pose": pose(neck=(14, 0, 0), head=(-8, 0, 0), chest=(4, 0, 0)), "move": [0, 2, 2]},
            {"t": 6, "pose": pose(neck=(-8, 0, 0), head=(6, 0, 0), jaw=(34, 0, 0), chest=(-4, 0, 0),
                                  claw_arm_left=(-50, 0, 0), claw_arm_right=(-50, 0, 0),
                                  claw_fore_left=(60, 0, 0), claw_fore_right=(60, 0, 0)), "move": [0, 0, -3]},
            {"t": 8, "pose": pose(neck=(-4, 0, 0), head=(8, 0, 0), jaw=(0, 0, 0), chest=(-2, 0, 0),
                                  claw_arm_left=(-20, 0, 0), claw_arm_right=(-20, 0, 0)), "move": [0, 0, -2]}],
            "cues": [{"t": 7, "shake": 0.0, "at": r.bb_point("head", (0, 2, -15))}]},
        # sniff: nose to the ground, antennae sweeping forward
        "sniff": {"ticks": 40, "lock": False, "keys": [
            {"t": 8, "pose": pose(neck=(40, 0, 0), head=(20, 0, 0), antenna_left1=(30, 0, 10),
                                  antenna_right1=(30, 0, -10))},
            {"t": 18, "pose": pose(neck=(42, 8, 0), head=(22, 10, 0), antenna_left1=(36, 0, 18),
                                   antenna_right1=(26, 0, -4))},
            {"t": 28, "pose": pose(neck=(42, -8, 0), head=(22, -10, 0), antenna_left1=(26, 0, 4),
                                   antenna_right1=(36, 0, -18))}]},
        # shake: dust and storm water off the hide, a shudder down the spine
        "shake": {"ticks": 22, "lock": True, "keys": [
            {"t": 3, "pose": pose(chest=(0, 0, 12), loin=(0, 0, -16), neck=(0, 0, -14), tail1=(0, 25, 0))},
            {"t": 6, "pose": pose(chest=(0, 0, -12), loin=(0, 0, 16), neck=(0, 0, 14), tail1=(0, -25, 0))},
            {"t": 9, "pose": pose(chest=(0, 0, 10), loin=(0, 0, -14), neck=(0, 0, -12), tail1=(0, 22, 0))},
            {"t": 12, "pose": pose(chest=(0, 0, -9), loin=(0, 0, 12), neck=(0, 0, 10), tail1=(0, -20, 0))},
            {"t": 15, "pose": pose(chest=(0, 0, 5), loin=(0, 0, -6), neck=(0, 0, -5))}]},
        # eat: head down, tearing and chewing
        "eat": {"ticks": 50, "lock": True, "keys": [
            {"t": 6, "pose": pose(neck=(46, 0, 0), head=(16, 0, 0), jaw=(24, 0, 0)), "move": [0, 1, 0]},
            {"t": 12, "pose": pose(neck=(40, 0, 0), head=(4, 0, 0), jaw=(0, 0, 0)), "move": [0, 0.5, 0]},
            {"t": 18, "pose": pose(neck=(46, 6, 0), head=(18, 0, 0), jaw=(24, 0, 0)), "move": [0, 1, 0]},
            {"t": 24, "pose": pose(neck=(38, 0, 0), head=(-2, 0, 0), jaw=(0, 0, 0)), "move": [0, 0.5, 0]},
            {"t": 32, "pose": pose(neck=(46, -6, 0), head=(18, 0, 0), jaw=(24, 0, 0)), "move": [0, 1, 0]},
            {"t": 40, "pose": pose(neck=(36, 0, 0), head=(0, 0, 0), jaw=(0, 0, 0))}]},
        # whine: a storm is coming: head low, antennae flat, a tremble
        "whine": {"ticks": 30, "lock": False, "keys": [
            {"t": 6, "pose": pose(neck=(24, 0, 0), head=(10, 0, 0), antenna_left1=(55, 0, 10), antenna_right1=(55, 0, -10),
                                  tail1=(30, 0, 0)), "move": [0, 1.5, 1]},
            {"t": 24, "pose": pose(neck=(22, 0, 0), head=(14, 0, 0), antenna_left1=(55, 0, 10), antenna_right1=(55, 0, -10),
                                   tail1=(30, 0, 0)), "move": [0, 1.5, 1]}]},
    }
    return {
        "_comment": "Written by stormlight_archive/tools/fauna.py: the axehound (32 model pixels a block).",
        "scale": r.scale, "bones": r.bone_json(), "body": "chest", "look": "head", "legs": legs,
        # a trot: diagonal pairs (numbers in rig blocks: half a real block each, at scale 0.5)
        "gait": {"step_distance": 0.9, "step_ticks": 4, "step_height": 0.35, "lead": 2.5, "reach_up": 1.4,
                 "reach_down": 2.2, "max_tilt": 22, "body_spring": 0.4, "heavy": 0, "stomp": 0, "overlap": 0.55},
        "sways": [{"bone": "chest", "axis": "x", "amount": 1.2, "speed": 0.09, "walk": 0},      # breathing
                  {"bone": "loin", "axis": "z", "amount": 0.5, "speed": 0.5, "walk": 6},        # hips roll at a trot
                  {"bone": "neck", "axis": "x", "amount": 1.5, "speed": 0.5, "phase": 1.2, "walk": 3},
                  {"bone": "jaw", "axis": "x", "amount": 1.5, "speed": 0.13, "walk": 1},
                  {"bone": "claw_arm_left", "axis": "x", "amount": 2, "speed": 0.5, "walk": 3},
                  {"bone": "claw_arm_right", "axis": "x", "amount": 2, "speed": 0.5, "phase": 3.1, "walk": 3},
                  {"bone": "antenna_left1", "axis": "z", "amount": 5, "speed": 0.07},
                  {"bone": "antenna_right1", "axis": "z", "amount": -5, "speed": 0.07, "phase": 1.7},
                  {"bone": "antenna_left2", "axis": "x", "amount": 6, "speed": 0.11, "phase": 0.6},
                  {"bone": "antenna_right2", "axis": "x", "amount": 6, "speed": 0.11, "phase": 2.4},
                  {"bone": "tail1", "axis": "y", "amount": 6, "speed": 0.06, "walk": 2}],
        "chains": [{"bones": ["loin"], "drag": 0.35, "stiffness": 0.25, "wobble": 0.3},
                   {"bones": ["tail1", "tail2", "tail3", "tail4"], "drag": 0.6, "stiffness": 0.14, "droop": 3,
                    "wobble": 0.6, "bounce": 3},
                   {"bones": ["antenna_left1", "antenna_left2", "antenna_left3"], "drag": 0.8, "stiffness": 0.1,
                    "wobble": 0.85, "bounce": 7},
                   {"bones": ["antenna_right1", "antenna_right2", "antenna_right3"], "drag": 0.8, "stiffness": 0.1,
                    "wobble": 0.85, "bounce": 7}],
        "parts": [],
        # lying down (the seat, with no seat: it sinks onto its folded legs where it stands)
        "seat": {"ticks": 16, "drop": 9, "back": 0, "feet": [1, 0, 0], "reach": 1, "pose": {
            "neck": [18, 0, 0], "head": [-10, 0, 0], "tail1": [20, 30, 0], "tail2": [0, 30, 0], "tail3": [0, 25, 0],
            "claw_arm_left": [-20, 0, 0], "claw_arm_right": [-20, 0, 0]},
            "rise": {"chest": [-6, 0, 0]}},
        "actions": actions}


# ================================================================ the chasmfiend
# Canon (paraphrased): a greatshell of the Shattered Plains' chasms, up to fifty feet; long and narrow like a crayfish
# with a flattened tail; carapace the colour of dark violet ink; fourteen trunk-like legs; four huge foreclaws set in
# broad shoulders; a dozen smaller legs by the mouth that grasp its food; a twisted, arrowhead face, uniform green eyes
# and a mouth of barbed mandibles; a deep, overlapping trumpeting; in the chasms it holds its legs up on the walls so
# its body barely touches the floor. Ours: 8 model pixels a block (rig scale 2); about 24 blocks nose to tail fan.
def chasmfiend():
    r = Rig("chasmfiend", 2.0)
    # body: cephalothorax (the root) and the thorax behind it, then five abdominal segments and the tail fan
    r.bone("thorax", None, (0, -4, -26))
    # the fore-thorax (head, foreclaws, feeding claws, first legs) hinged to the thorax between the first and second
    # legs, so the front bends into a chasm's curves as the abdomen follows them; the plates overlap at the hinge
    r.bone("forebody", "thorax", (0, -4, -30))
    r.abox("forebody", (-20, -24, -52), (40, 30, 23), "shell")           # broad shoulders
    r.abox("thorax", (-19.5, -23.5, -31), (39, 29, 19), "shell")
    r.abox("forebody", (-16, 5, -50), (32, 6, 21), "under")
    r.abox("thorax", (-15.5, 5, -31), (31, 6, 17), "under")
    r.abox("forebody", (-17, -29, -50), (34, 6, 21), "shell_top", 0.5)
    r.abox("thorax", (-16.5, -28.5, -30), (33, 6, 14), "shell_top", 0.5)
    for k, z in enumerate((-52, -40, -28)):
        bone = "forebody" if z < -30 else "thorax"
        r.abox(bone, (-21.5, -20, z), (2, 18, 11), "plate", 0.3)       # flank plates
        r.abox(bone, (19.5, -20, z), (2, 18, 11), "plate", 0.3)
    r.abox("forebody", (-3, -33, -46), (6, 5, 16), "ridge")              # dorsal keel
    r.abox("thorax", (-3, -33, -31), (6, 5, 13), "ridge")
    # the trunk behind it in two hinged segments (fourth and fifth legs, then sixth and seventh), so the whole body
    # flexes over what it crawls across; the plates overlap at each hinge
    r.bone("midbody", "thorax", (0, -4, -12))
    r.bone("hindbody", "midbody", (0, -4, 3))
    r.abox("midbody", (-17, -22, -14), (34, 27, 18), "shell")
    r.abox("hindbody", (-16.5, -21.5, 2), (33, 26, 14), "shell")
    r.abox("midbody", (-14, 5, -13), (28, 5, 15), "under")
    r.abox("hindbody", (-13.5, 5, 1), (27, 5, 14), "under")
    r.abox("midbody", (-15, -27, -12), (30, 6, 15), "shell_top", 0.5)
    r.abox("hindbody", (-14.5, -26.5, 2), (29, 6, 13), "shell_top", 0.5)
    r.abox("midbody", (-2.5, -31, -10), (5, 5, 12), "ridge")
    r.abox("hindbody", (-2.5, -31, 2), (5, 5, 10), "ridge")
    for z in (-14, -4, 6):
        bone = "midbody" if z < 2 else "hindbody"
        r.abox(bone, (-18.5, -18, z), (2, 15, 10), "plate", 0.3)
        r.abox(bone, (16.5, -18, z), (2, 15, 10), "plate", 0.3)
    # abdomen: flattened, tapering, each segment a plate over the next
    prev, z0, y0 = "hindbody", 16.0, -6.0
    widths = (30, 27, 24, 20, 16)
    for k, w in enumerate(widths):
        L = 13
        name = f"abdomen{k + 1}"
        r.bone(name, prev, (0, y0, z0))
        hgt = 18 - 2.2 * k
        r.box(name, (-w / 2, -hgt * 0.75, 0), (w, hgt, L), "shell")
        r.box(name, (-w / 2 - 1, -hgt * 0.75 - 2.5, -1.5), (w + 2, 4, L * 0.75), "shell_top", 0.4)
        r.box(name, (-w / 2 + 2, hgt * 0.25 - 1, 1), (w - 4, 2, L - 2), "under")
        for s in (-1, 1):                                               # swimmeret stubs underneath
            r.box(name, (s * (w / 2 - 4) - 1, hgt * 0.25, 4), (2, 4, 3), "joint")
        prev, z0, y0 = name, L, 1.0 + 0.8 * k
        if k < len(widths) - 1:
            pass
    # each child pivot is given absolute: recompute abdomen pivots from the chain
    zs = 16.0
    ys = -6.0
    for k in range(len(widths)):
        b = r.bones[f"abdomen{k + 1}"]
        b["pos"] = np.array([0, ys, zs])
        zs += 13
        ys += 1.2
    # tail fan: telson and two uropods a side, flat
    tz = zs
    r.bone("telson", f"abdomen{len(widths)}", (0, ys, tz))
    r.box("telson", (-6, -4, 0), (12, 3, 18), "shell_top")
    r.box("telson", (-4, -1, 0), (8, 2, 15), "under")
    for side, s in (("left", 1), ("right", -1)):
        r.bone(f"uropod_{side}", "telson", (4 * s, ys - 1, tz + 1), rot((0, 28 * s, 0)))
        r.box(f"uropod_{side}", (-5, -3, 0), (10, 2, 17), "shell_top")
        r.box(f"uropod_{side}", (-4, -1, 1), (8, 1, 14), "fan")
    # head: the arrowhead, twisted (its plates set a few degrees askew), green eyes, barbed mandibles
    hp = np.array([0, -8, -52])
    r.bone("head", "forebody", hp)
    r.abox("head", hp + (-13, -12, -16), (26, 20, 16), "shell")
    r.abox("head", hp + (-9, -10, -28), (18, 15, 12), "shell")
    r.abox("head", hp + (-5, -8, -38), (10, 10, 10), "shell")
    r.abox("head", hp + (-2, -6, -44), (4, 6, 6), "ridge")               # the arrow's point
    r.bone("brow", "head", hp + (0, -12, -8), rot((-6, 4, -5)))         # askew crest: the twist
    r.box("brow", (-14, -3, -12), (28, 4, 14), "shell_top", 0.4)
    r.box("brow", (-10, -2.5, -26), (20, 3, 14), "shell_top", 0.3)
    r.box("brow", (-5, -2, -34), (10, 3, 8), "shell_top", 0.2)
    for s in (-1, 1):
        r.abox("head", hp + (11 * s - 2.5, -8, -14), (5, 4, 5), "eye")
        r.abox("head", hp + (7 * s - 2, -9, -24), (4, 3, 4), "eye")      # a smaller second pair
        r.abox("head", hp + (13 * s - 1.5, -4, -12), (3, 10, 12), "plate")
    # mandibles: two barbed pairs, the outer swinging sideways, the inner up and down
    for side, s in (("left", 1), ("right", -1)):
        m0 = hp + np.array([5 * s, 6, -30])
        r.bone(f"mandible_{side}", "head", m0, rot((10, -18 * s, 0)))
        r.box(f"mandible_{side}", (-2, -2, -14), (4, 4, 14), "claw")
        for k in range(4):
            r.box(f"mandible_{side}", (-s * 2.6 - 0.8, -1.2, -13 + 3.2 * k), (1.6, 2.4, 1.2), "barb")
        mi = hp + np.array([2.2 * s, 7, -27])
        r.bone(f"palp_{side}", "head", mi, rot((24, -6 * s, 0)))
        r.box(f"palp_{side}", (-1.2, -1.2, -10), (2.4, 2.4, 10), "claw")
        r.box(f"palp_{side}", (-0.8, 0.8, -10), (1.6, 1.4, 1.4), "barb")
    # antennae: long whips from the head, four springy segments each
    for side, s in (("left", 1), ("right", -1)):
        a = hp + np.array([9 * s, -10, -30])
        prev = "head"
        for k, d in enumerate(((0.5 * s, -0.7, -1), (0.6 * s, -0.2, -1), (0.5 * s, 0.15, -1), (0.4 * s, 0.35, -1))):
            L = 18 - 2 * k
            b = a + np.asarray(d, float) / np.linalg.norm(d) * L
            t = 2.2 - 0.4 * k
            r.bone(f"antenna_{side}{k + 1}", prev, a, facing(b - a), [((-t / 2, 0, -t / 2), (t, L, t), "antenna")])
            prev, a = f"antenna_{side}{k + 1}", b
    # the dozen smaller legs: six pairs of jointed feeding claws under the head and fore-thorax
    for k in range(6):
        for side, s in (("left", 1), ("right", -1)):
            base = np.array([(5 + k * 1.2) * s, 4 + k * 0.8, -50 + k * 4.5])
            mid = base + np.array([3.5 * s, 5, -6])
            end = mid + np.array([-2 * s, -2.5, -7])
            r.limb(f"feeder{k + 1}_{side}", "forebody", base, mid, 2.2, role="joint")
            r.limb(f"feederclaw{k + 1}_{side}", f"feeder{k + 1}_{side}", mid, end, 1.8, role="claw",
                   extra=[((-0.5, 5, -1.6), (1, 3, 1), "barb")])
    # four foreclaws in the shoulders, horse-sized: the upper pair higher and larger, the lower pair beneath
    for tier, (y, sc, out) in enumerate(((-12, 1.0, 20), (2, 0.82, 17))):
        for side, s in (("left", 1), ("right", -1)):
            nm = f"{'upper' if tier == 0 else 'lower'}_{side}"
            sh = np.array([out * s, y, -44 + tier * 6])
            el = sh + np.array([10 * s * sc, -10 * sc, -16 * sc])
            wr = el + np.array([-5 * s * sc, 4 * sc, -24 * sc])
            r.limb(f"arm_{nm}", "forebody", sh, el, 9 * sc, 8 * sc, role="shell", extra=[
                ((-5 * sc, 1, -4.5 * sc), (10 * sc, 8, 1.5), "plate")])
            r.limb(f"forearm_{nm}", f"arm_{nm}", el, wr, 8 * sc, 7 * sc, role="shell", extra=[
                ((-4.5 * sc, 2, -4 * sc), (9 * sc, 12 * sc, 1.5), "plate")])
            tipp = wr + np.array([-4 * s * sc, 6 * sc, -32 * sc])
            L = float(np.linalg.norm(tipp - wr))
            r.limb(f"claw_{nm}", f"forearm_{nm}", wr, tipp, 10 * sc, 7 * sc, role="claw", taper=6 * sc, extra=[
                ((-1, L * 0.2, -4.5 * sc), (2, L * 0.7, 2), "barb")])
            # the moving finger, hinged at the wrist
            fin = wr + np.array([2 * s * sc, 2 * sc, 0])
            ftip = fin + np.array([1 * s * sc, -6 * sc, -28 * sc])
            r.limb(f"finger_{nm}", f"forearm_{nm}", fin, ftip, 6 * sc, 5 * sc, role="claw", taper=3.5 * sc)
            # carried high while it goes about, like a mantis's (nor: claws "typically in the air"): the elbow up and
            # out, the forearm rising, the claw held forward over the ground; the attacks still play from the rest
            # pose above (the rig eases the carry out as one starts)
            el_c = sh + np.array([10 * s * sc, -14 * sc, -14 * sc])
            wr_c = el_c + np.array([-5 * s * sc, -12 * sc, -18 * sc])
            tip_c = wr_c + np.array([-4 * s * sc, -2 * sc, -30 * sc])
            fin_c = wr_c + np.array([2 * s * sc, 2 * sc, 0])
            ftip_c = fin_c + np.array([1 * s * sc, -10 * sc, -26 * sc])
            r.carry({f"arm_{nm}": el_c - sh, f"forearm_{nm}": wr_c - el_c, f"claw_{nm}": tip_c - wr_c,
                     f"finger_{nm}": ftip_c - fin_c})
    # fourteen trunk-like legs: seven pairs splayed out like a crayfish's, thick as columns
    legs = []
    zs = [-34, -24, -14, -4, 6, 16, 25]
    for i, z in enumerate(zs):
        for side, s in (("left", 1), ("right", -1)):
            half = 18 if i < 4 else 16
            hip = np.array([half * s, 0, z])
            # fanned: front legs reach forward, back legs back, so the feet stand twice the hips' spacing apart and
            # a stride doesn't carry one leg through the next (nor: "the legs phase through each other")
            knee = np.array([(half + 22) * s, -26, z + (i - 3) * 5])
            foot = np.array([(half + 30) * s, 24, z + (i - 3) * 10])
            parent = "forebody" if z < -30 else "thorax" if z < -12 else "midbody" if z < 10 else "hindbody"
            r.limb(f"leg{i + 1}_{side}", parent, hip, knee, 7, 8, role="leg", extra=[
                ((-3.2, 3, -4.6), (6.4, 16, 1.4), "plate"), ((-4, 0, -4.4), (8, 5, 8.8), "joint")])
            L = float(np.linalg.norm(foot - knee))
            r.limb(f"shin{i + 1}_{side}", f"leg{i + 1}_{side}", knee, foot, 6, 6.5, role="leg", taper=4.6, extra=[
                ((-3.6, 0, -3.6), (7.2, 5, 7.2), "joint"), ((-2.8, 8, -3.8), (5.6, L * 0.35, 1.4), "plate"),
                ((-3.6, L - 5, -3.6), (7.2, 5, 7.2), "foot"), ((-1.5, L - 2, -5.5), (3, 2, 2.5), "barb")])
            front_back = i in (0, 6)
            # a ripple from the back legs forward, the two sides half a cycle apart, as many-legged animals walk:
            # neighbouring legs on a side lift nearly together, so their feet never swing through each other (nor:
            # "the legs phase through each other"; alternating neighbours, the old two groups, crossed every stride)
            legs.append({"upper": f"leg{i + 1}_{side}", "lower": f"shin{i + 1}_{side}",
                         "foot": r.foot(f"shin{i + 1}_{side}", L), "group": (i + (0 if side == "left" else 1)) % 2,
                         "phase": round(((len(zs) - 1 - i) * 0.08 + (0 if side == "left" else 0.5)) % 1, 4),
                         "spread": 1.05, "brace": not front_back})
    carapace(r, ("head", "forebody", "thorax", "midbody", "hindbody", "abdomen1", "abdomen2", "abdomen3", "abdomen4"),
             {"brow": "head"})
    return r, legs


# the chasmfiend's carapace is a layer of its own (nor 2026-12-21): its body segments' armour (shell, top plates,
# keel, flank plates) on bones plate_<segment> over soft flesh, so a plate cracked or burned off (ChasmfiendFight)
# is cut from the rig and the flesh beneath shows, and is its weak spot
CARAPACE_ROLES = ("shell", "shell_top", "ridge", "plate")


def carapace(r, segments, onto):
    """Moves each segment's armour boxes onto a bone {@code plate_<segment>} at the same pivot (it moves exactly with
    the segment), and lays a flesh box a little inside each shell box on the segment itself; {@code onto}: bones
    (crests) that hang from a segment's plate instead, so they come off with it."""
    for seg in segments:
        b = r.bones[seg]
        armour = [x for x in b["boxes"] if x["role"] in CARAPACE_ROLES]
        keep = [x for x in b["boxes"] if x["role"] not in CARAPACE_ROLES]
        for x in armour:
            if x["role"] != "shell":
                continue
            o, sz = x["origin"], x["size"]
            inset = min(2.0, min(sz) * 0.15)
            keep.append({"origin": [v + inset for v in o], "size": [v - 2 * inset for v in sz], "role": "flesh",
                         "inflate": 0.0, "mirror": False})
        b["boxes"] = keep
        name = f"plate_{seg}"
        r.bones[name] = {"parent": seg, "pos": b["pos"].copy(), "r": b["r"].copy(), "boxes": armour}
        r.order.insert(r.order.index(seg) + 1, name)
    for bone, seg in onto.items():
        r.bones[bone]["parent"] = f"plate_{seg}"
        r.order.remove(bone)
        r.order.insert(r.order.index(f"plate_{seg}") + 1, bone)


CHASMFIEND_PAL = {
    # dark violet ink, muted toward slate, crusted with the chasms' crem on its legs and belly
    "shell": {"top": (70, 56, 82), "side": (59, 47, 70), "bottom": (92, 77, 96), "mottle": 0.16, "blob": 6,
              "seams": (9, 0.72), "shade": 0.35, "spots": (0.01, (146, 127, 122))},
    "shell_top": {"top": (80, 63, 92), "side": (66, 51, 77), "bottom": (73, 59, 82), "mottle": 0.18, "blob": 5,
                  "seams": (7, 0.7), "edge": 0.35, "spots": (0.012, (153, 134, 127))},
    "ridge": {"top": (99, 82, 108), "side": (77, 63, 87), "bottom": (70, 56, 77), "seams": (4, 0.7), "edge": 0.3},
    "plate": {"top": (84, 68, 94), "side": (73, 59, 82), "bottom": (63, 51, 70), "seams": (5, 0.74), "edge": 0.4,
              "mottle": 0.15},
    "under": {"top": (127, 110, 122), "side": (113, 99, 110), "bottom": (139, 122, 129), "seams": (6, 0.82),
              "spots": (0.05, (155, 136, 122))},
    "joint": {"top": (108, 92, 106), "side": (99, 84, 99), "bottom": (118, 103, 113), "scales": 3, "mottle": 0.1},
    "leg": {"top": (68, 54, 77), "side": (61, 49, 70), "bottom": (82, 70, 87), "seams": (8, 0.76), "shade": 0.45,
            "spots": (0.04, (148, 129, 120)), "blob": 5},
    "foot": {"top": (82, 70, 80), "side": (115, 101, 99), "bottom": (70, 61, 68), "spots": (0.2, (155, 136, 125)),
             "mottle": 0.2},
    "claw": {"top": (54, 42, 63), "side": (47, 37, 56), "bottom": (68, 56, 73), "edge": 0.45, "mottle": 0.12,
             "seams": (10, 0.8)},
    "barb": {"top": (184, 172, 158), "side": (162, 151, 139), "bottom": (141, 129, 120), "rim": 0.05},
    "fan": {"top": (96, 80, 108), "side": (82, 68, 94), "bottom": (103, 89, 113), "veins": (3, 0.8)},
    "antenna": {"top": (87, 70, 96), "side": (77, 63, 87), "bottom": (77, 63, 87), "bands": (6, (122, 108, 120))},
    # the soft body under the carapace, seen where a plate is torn or burned away: wet, pale violet-pink, veined
    "flesh": {"top": (156, 98, 124), "side": (138, 84, 110), "bottom": (124, 76, 100), "mottle": 0.22, "blob": 4,
              "spots": (0.04, (196, 142, 164)), "shade": 0.3},
    "eye": {"top": (47, 108, 70), "side": (54, 141, 84), "bottom": (42, 94, 61), "eye": (70, 184, 106), "eye_all": True,
            "rim": 0.1, "glow": (40, 96, 54)},  # canon: green eyes; a faint sheen is ours
}


def chasmfiend_rig(r, legs):
    def pose(**kw):
        return {k: list(v) for k, v in kw.items()}

    def both(prefix, v, mirror_y=True):
        a = list(v)
        b = [v[0], -v[1], -v[2]] if mirror_y else list(v)
        return {f"{prefix}_left": a, f"{prefix}_right": b}

    claws_up = {**both("arm_upper", (-55, 0, 25)), **both("forearm_upper", (-40, 0, 0)),
                **both("finger_upper", (-35, 0, 0))}
    claws_braced = {**both("arm_upper", (10, 0, 22)), **both("forearm_upper", (5, 0, 0)),
                    **both("finger_upper", (-10, 0, 0))}
    slam_down = {**both("arm_upper", (35, 0, 10)), **both("forearm_upper", (30, 0, 0)),
                 **both("finger_upper", (0, 0, 0))}
    feeders = {}
    for k in range(6):
        feeders.update(both(f"feeder{k + 1}", (-30 - 4 * k, 0, -15)))
    actions = {
        # trumpet: rears its fore-body, claws raised and spread, mandibles wide, the overlapping voices
        "trumpet": {"ticks": 70, "lock": True, "keys": [
            {"t": 14, "pose": {"thorax": [-14, 0, 0], "head": [-16, 0, 0], **claws_up,
                               **both("mandible", (0, -30, 0)), **both("palp", (-25, 0, 0)),
                               **both("arm_lower", (-20, 0, 15))}, "move": [0, -6, 4]},
            {"t": 50, "pose": {"thorax": [-16, 0, 0], "head": [-20, 0, 0], **claws_up,
                               **both("mandible", (0, -36, 0)), **both("palp", (-30, 0, 0)),
                               **both("arm_lower", (-20, 0, 15))}, "move": [0, -7, 4]}],
            "cues": [{"t": 14, "shake": 0.4, "at": [0, 24, -30]}]},
        # grab: one great claw reaches out, its pincer opening, snaps shut, and holds what it caught up before the
        # mouth until the hold ends (ChasmfiendFight; a miss stops the action)
        **{f"grab_{side}": {"ticks": 110, "lock": False, "keys": [
            {"t": 6, "pose": {f"arm_upper_{side}": [-50, 0, 20 * m], f"forearm_upper_{side}": [-35, 0, 0],
                              f"finger_upper_{side}": [-45, 0, 0], "head": [-6, 0, 0]}},
            {"t": 12, "pose": {f"arm_upper_{side}": [-15, 0, 8 * m], f"forearm_upper_{side}": [-5, 0, 0],
                               f"finger_upper_{side}": [22, 0, 0]}},
            {"t": 26, "pose": {f"arm_upper_{side}": [-62, 0, 24 * m], f"forearm_upper_{side}": [-48, 0, 0],
                               f"finger_upper_{side}": [22, 0, 0], "head": [-8, 0, 0]}},
            {"t": 100, "pose": {f"arm_upper_{side}": [-58, 0, 22 * m], f"forearm_upper_{side}": [-44, 0, 0],
                                f"finger_upper_{side}": [22, 0, 0], "head": [-8, 0, 0]}}]}
           for side, m in (("left", 1), ("right", -1))},
        # slam: both upper foreclaws raised and brought down before it (the blow that met Shardplate)
        "slam": {"ticks": 30, "lock": True, "keys": [
            {"t": 10, "pose": {"thorax": [-10, 0, 0], **claws_up}, "move": [0, -3, 3]},
            {"t": 15, "pose": {"thorax": [6, 0, 0], "head": [8, 0, 0], **slam_down}, "move": [0, 2, -4]},
            {"t": 22, "pose": {"thorax": [5, 0, 0], **slam_down}, "move": [0, 2, -3]}],
            "cues": [{"t": 15, "shake": 0.9, "at": [0, 24, -100]}]},
        # sweep: the left upper and lower claws swing across in front (a wide blow)
        "sweep": {"ticks": 26, "lock": True, "keys": [
            {"t": 8, "pose": {"thorax": [0, 18, -6], "arm_upper_left": [-30, -40, 30], "arm_lower_left": [-20, -40, 20],
                              "forearm_upper_left": [-30, 0, 0]}, "move": [0, -1, 0]},
            {"t": 14, "pose": {"thorax": [0, -16, 6], "arm_upper_left": [-10, 60, 10], "arm_lower_left": [-5, 55, 5],
                               "forearm_upper_left": [-10, 0, 0]}, "move": [0, 0, -2]},
            {"t": 19, "pose": {"thorax": [0, -12, 4], "arm_upper_left": [-8, 50, 8], "arm_lower_left": [-4, 45, 4]}}],
            "cues": [{"t": 13, "shake": 0.3, "at": [-30, 24, -90]}]},
        # bite: lunge with the head, mandibles snapping, the feeding claws grabbing
        "bite": {"ticks": 22, "lock": True, "keys": [
            {"t": 6, "pose": {"head": [-12, 0, 0], **both("mandible", (0, -34, 0)), **feeders}, "move": [0, -1, 3]},
            {"t": 10, "pose": {"head": [14, 0, 0], "thorax": [6, 0, 0], **both("mandible", (0, 10, 0)),
                               **both("palp", (20, 0, 0))}, "move": [0, 2, -8]},
            {"t": 14, "pose": {"head": [8, 0, 0], "thorax": [4, 0, 0], **both("mandible", (0, 4, 0))},
             "move": [0, 1, -5]}],
            "cues": [{"t": 10, "shake": 0.2, "at": [0, 16, -100]}]},
        # feed: tearing at carrion before it, the small claws working, mandibles grinding
        "feed": {"ticks": 60, "lock": True, "keys": [
            {"t": 8, "pose": {"head": [18, 0, 0], "thorax": [5, 0, 0], **feeders, **both("mandible", (0, -24, 0))},
             "move": [0, 3, 0]},
            {"t": 16, "pose": {"head": [22, 6, 0], "thorax": [6, 0, 0], **both("mandible", (0, 6, 0)),
                               **both("palp", (25, 0, 0))}, "move": [0, 4, 0]},
            {"t": 24, "pose": {"head": [16, -4, 0], "thorax": [5, 0, 0], **feeders, **both("mandible", (0, -24, 0))},
             "move": [0, 3, 0]},
            {"t": 34, "pose": {"head": [24, 0, 6], "thorax": [6, 0, 0], **both("mandible", (0, 8, 0)),
                               **both("palp", (25, 0, 0))}, "move": [0, 4, 0]},
            {"t": 44, "pose": {"head": [18, 4, 0], "thorax": [5, 0, 0], **feeders, **both("mandible", (0, -20, 0))},
             "move": [0, 3, 0]}]},
        # topple: legs cut from under it, it crashes down on its belly, head low (the moment for the killing blow)
        "topple": {"ticks": 120, "lock": True, "keys": [
            {"t": 10, "pose": {"thorax": [10, 0, 12], "head": [22, 0, 0], **both("arm_upper", (30, 0, -10))},
             "move": [0, 22, 0]},
            {"t": 100, "pose": {"thorax": [9, 0, 10], "head": [24, 0, 0], **both("arm_upper", (30, 0, -10))},
             "move": [0, 22, 0]}],
            "cues": [{"t": 10, "shake": 1.0, "at": [0, 24, -20]}]},
        # leap: the tell (ChasmfiendLeap: leap_windup ticks, keep the two in step): it rears its head, mandibles wide,
        # sinks low on its legs with its claws drawn up, holds there coiled, then springs (t 24) with its claws thrown
        # forward and spread, and flies like that (not locked: it turns to follow its prey, and in the air)
        "leap": {"ticks": 60, "lock": False, "keys": [
            {"t": 6, "pose": {"head": [-14, 0, 0], **both("mandible", (0, -34, 0)), **both("palp", (-25, 0, 0)),
                              **claws_up}, "move": [0, 4, 3]},
            {"t": 18, "pose": {"thorax": [8, 0, 0], "head": [-20, 0, 0], **both("mandible", (0, -38, 0)),
                               **both("palp", (-30, 0, 0)), **claws_up, **both("arm_lower", (-20, 0, 15))},
             "move": [0, 10, 6]},
            {"t": 22, "pose": {"thorax": [9, 0, 0], "head": [-20, 0, 0], **both("mandible", (0, -38, 0)),
                               **claws_up, **both("arm_lower", (-20, 0, 15))}, "move": [0, 11, 7]},
            {"t": 26, "pose": {"thorax": [-10, 0, 0], "head": [-10, 0, 0], **both("mandible", (0, -40, 0)),
                               **both("arm_upper", (-35, -25, 40)), **both("forearm_upper", (-10, 0, 0)),
                               **both("finger_upper", (-40, 0, 0)), **both("arm_lower", (-30, -20, 25))},
             "move": [0, -3, -4]},
            {"t": 56, "pose": {"thorax": [-8, 0, 0], "head": [-8, 0, 0], **both("mandible", (0, -36, 0)),
                               **both("arm_upper", (-35, -25, 40)), **both("forearm_upper", (-10, 0, 0)),
                               **both("finger_upper", (-40, 0, 0)), **both("arm_lower", (-30, -20, 25))},
             "move": [0, -2, -2]}]},
        # land: it comes down claws first, its body slamming low on its legs, and rises out of it
        "land": {"ticks": 34, "lock": True, "keys": [
            {"t": 2, "pose": {"thorax": [10, 0, 0], "head": [8, 0, 0], **claws_braced, **both("mandible", (0, -30, 0))},
             "move": [0, 12, -2]},
            {"t": 12, "pose": {"thorax": [6, 0, 0], "head": [4, 0, 0], **claws_braced}, "move": [0, 7, -1]},
            {"t": 30, "pose": {"thorax": [0, 0, 0]}, "move": [0, 1, 0]}],
            "cues": [{"t": 1, "shake": 1.0, "at": [0, 24, -20]}]},
        # hunker: braced low through a flood or a storm, claws drawn in over the head
        "hunker": {"ticks": 200, "lock": False, "keys": [
            {"t": 20, "pose": {"head": [16, 0, 0], **both("arm_upper", (20, 0, -15)), **both("forearm_upper", (40, 0, 0)),
                               "abdomen1": [6, 0, 0], "abdomen2": [6, 0, 0]}, "move": [0, 8, 0]},
            {"t": 180, "pose": {"head": [16, 0, 0], **both("arm_upper", (20, 0, -15)),
                                **both("forearm_upper", (40, 0, 0)), "abdomen1": [6, 0, 0], "abdomen2": [6, 0, 0]},
             "move": [0, 8, 0]}]},
    }
    # the chrysalis: an oblong dome like a huge rockbud, on a foot of crem (cells: blocks from its feet, x z y up)
    cells = []
    for x in range(-3, 4):
        for z in range(-6, 7):
            for y in range(0, 5):                                      # canon: about 15 ft high
                ex = (x / 3.6) ** 2 + (z / 6.6) ** 2 + ((y + 0.5) / 4.6) ** 2
                if ex <= 1:
                    cells.append([x, y, z, 2 if y == 0 and (x / 3.6) ** 2 + (z / 6.6) ** 2 > 0.45 else 1])
    hide = {"block": f"{NS}:chasmfiend_chrysalis", "palette": [f"{NS}:chasmfiend_chrysalis", f"{NS}:crem"],
            "blocks": cells, "ticks": 80, "drop": 30, "pose": {
                **{f"leg{i}_{s}": [0, 0, (-40 if s == 'left' else 40)] for i in range(1, 8) for s in ("left", "right")},
                **both("arm_upper", (40, 0, -30)), **both("arm_lower", (40, 0, -30)), "head": [30, 0, 0],
                "abdomen1": [10, 0, 0], "abdomen2": [15, 0, 0], "abdomen3": [20, 0, 0], "abdomen4": [20, 0, 0]}}
    parts = [
        {"name": "head", "bone": "head", "center": r.bb_point("head", (0, -2, -18)), "width": 1.5, "height": 1.3,
         "damage": 1.3},
        {"name": "mouth", "bone": "head", "center": r.bb_point("head", (0, 7, -32)), "width": 0.9, "height": 0.8,
         "damage": 2.5},
        {"name": "shoulders", "bone": "forebody", "center": r.bb_point("forebody", (0, -6, -12)), "width": 2.6,
         "height": 2.2, "damage": 0.5, "solid": True},
        {"name": "shell", "bone": "thorax", "center": r.bb_point("thorax", (0, -6, 4)), "width": 2.6, "height": 2.2,
         "damage": 0.5, "solid": True},
        {"name": "back", "bone": "midbody", "center": r.bb_point("midbody", (0, -6, -5)), "width": 2.4, "height": 2.0,
         "damage": 0.5, "solid": True},
        {"name": "hind", "bone": "hindbody", "center": r.bb_point("hindbody", (0, -6, 9)), "width": 2.3, "height": 1.9,
         "damage": 0.5, "solid": True},
        # the whole length (each segment) and every limb has a box, so a player beside any part of it can reach one
        {"name": "abdomen_front", "bone": "abdomen1", "center": r.bb_point("abdomen1", (0, -4, 6)), "width": 2.0,
         "height": 1.4, "damage": 0.7, "solid": True},
        {"name": "abdomen", "bone": "abdomen2", "center": r.bb_point("abdomen2", (0, -4, 6)), "width": 1.8,
         "height": 1.2, "damage": 0.7, "solid": True},
        {"name": "abdomen_back", "bone": "abdomen3", "center": r.bb_point("abdomen3", (0, -3, 6)), "width": 1.6,
         "height": 1.1, "damage": 0.7, "solid": True},
        {"name": "tail", "bone": "abdomen4", "center": r.bb_point("abdomen4", (0, -2, 6)), "width": 1.4,
         "height": 1.0, "damage": 0.7},
        {"name": "tail_tip", "bone": "telson", "center": r.bb_point("telson", (0, -2, 9)), "width": 1.2,
         "height": 0.6, "damage": 0.7},
        # every limb, bone by bone, in small boxes along it (nor: hitboxes like the Ender Dragon's, each known by
        # name, so a leg can be broken off): the great claws (claw_: forearm and pincer come off together; the upper
        # arm is upper_claw_), the lower claws (arm_, upper_arm_), every leg (legs_: the shin, which comes off and
        # topples it; the thigh is thigh_, its blows counted to the same leg)
        *[x for s in ("left", "right") for x in (
            r.limb_boxes(f"upper_claw_{s}", f"arm_upper_{s}", 1, 0.4)
            + r.limb_boxes(f"claw_{s}", f"forearm_upper_{s}", 1, 0.4)
            + r.limb_boxes(f"claw_{s}", f"claw_upper_{s}", 2, 0.4)
            + r.limb_boxes(f"upper_arm_{s}", f"arm_lower_{s}", 1, 0.4)
            + r.limb_boxes(f"arm_{s}", f"forearm_lower_{s}", 1, 0.4)
            + r.limb_boxes(f"arm_{s}", f"claw_lower_{s}", 2, 0.4))],
        *[x for i in range(1, 8) for s in ("left", "right") for x in (
            r.limb_boxes(f"thigh_{i}_{s}", f"leg{i}_{s}", 2, 0.8) + r.limb_boxes(f"legs_{i}_{s}", f"shin{i}_{s}", 2, 0.8))],
    ]
    sways = [{"bone": "thorax", "axis": "x", "amount": 0.6, "speed": 0.03, "walk": 0},
             {"bone": "head", "axis": "y", "amount": 2, "speed": 0.025},
             {"bone": "mandible_left", "axis": "y", "amount": 5, "speed": 0.21},
             {"bone": "mandible_right", "axis": "y", "amount": -5, "speed": 0.21},
             {"bone": "palp_left", "axis": "x", "amount": 6, "speed": 0.17, "phase": 1},
             {"bone": "palp_right", "axis": "x", "amount": 6, "speed": 0.17, "phase": 2.5},
             {"bone": "uropod_left", "axis": "y", "amount": 4, "speed": 0.05},
             {"bone": "uropod_right", "axis": "y", "amount": -4, "speed": 0.05},
             {"bone": "arm_upper_left", "axis": "x", "amount": 2, "speed": 0.04, "walk": 2},
             {"bone": "arm_upper_right", "axis": "x", "amount": 2, "speed": 0.04, "phase": 2, "walk": 2},
             {"bone": "finger_upper_left", "axis": "x", "amount": 5, "speed": 0.06},
             {"bone": "finger_upper_right", "axis": "x", "amount": 5, "speed": 0.06, "phase": 1.4}]
    for k in range(6):                                  # the small claws by the mouth never quite stop
        for side, ph in (("left", 0), ("right", 1.6)):
            sways.append({"bone": f"feeder{k + 1}_{side}", "axis": "x", "amount": 7, "speed": 0.19,
                          "phase": ph + k * 0.9})
    return {
        "_comment": "Written by stormlight_archive/tools/fauna.py: the chasmfiend (8 model pixels a block).",
        "scale": r.scale, "bones": r.bone_json(), "body": "thorax", "look": "head", "legs": legs,
        # shorter, quicker steps than its size suggests: a long stride swung each foot past its neighbours' (nor: "the
        # legs phase through each other"); 0.75 halved those crossings without the knee flicker shorter ones brought
        "gait": {"step_distance": 0.75, "step_ticks": 8, "step_height": 0.45, "lead": 4, "reach_up": 1.6,
                 "reach_down": 2.4, "max_tilt": 16, "body_spring": 0.18, "heavy": 0.8, "stomp": 8, "overlap": 0.5,
                 "brace": 3.6, "brace_rise": 0.35, "brace_lift": -1.0, "climb_tilt": 30,
                 "wall_gap": 0.5, "wall_splay": 1.2, "wall_hip": 0.6, "wall_fan": 1.5,
                 # legs cut off: its weight goes over the side that has them, the neighbours of a gap reach into it,
                 # and the weak side dips a little as a leg on it swings (more dip snapped the knees)
                 "loss_shift": 0.12, "loss_spread": 0.35, "loss_limp": 1,
                 # falling: feet reach down past their reach and take the landing; climbing: the body sags while
                 # more feet than usual are off the rock and pulls up once they grip
                 "fall_reach": 0.75, "land_give": 0.5, "climb_surge": 4},
        "sways": sways,
        "chains": [{"bones": ["midbody", "hindbody", "abdomen1", "abdomen2", "abdomen3", "abdomen4", "abdomen5",
                              "telson"],
                    "drag": 0.55, "stiffness": 0.08, "droop": 1.5, "wobble": 0.35, "bounce": 2, "clear": 0.6,
                    "follow": 0.85, "conform": 0.9},
                   # the trunk and abdomen lie along the path it took, round a chasm's bends, and flex over its bumps
                   # the fore-thorax and neck: turn into a bend ahead of the body (a front chain's lag points it the
                   # way the body turns, mirroring the abdomen on the arc), and bend to keep the head out of the rock
                   {"bones": ["forebody", "head"], "drag": 0.8, "stiffness": 0.25, "clear": 0.35,
                    "hug": 1.5, "anticipate": 1.5},
                   {"bones": [f"antenna_left{k}" for k in range(1, 5)], "drag": 0.9, "stiffness": 0.06,
                    "wobble": 0.85, "bounce": 6},
                   {"bones": [f"antenna_right{k}" for k in range(1, 5)], "drag": 0.9, "stiffness": 0.06,
                    "wobble": 0.85, "bounce": 6},
                   # all four foreclaws: the same lag, and kept out of the rock as the neck and tail are
                   *[{"bones": [f"arm_{nm}", f"forearm_{nm}"], "drag": 0.25, "stiffness": 0.12, "wobble": 0.4,
                      "bounce": 2, "clear": 0.25}
                     for nm in ("upper_left", "upper_right", "lower_left", "lower_right")]],
        "parts": parts, "hide": hide, "actions": actions,
        "flinch": {"degrees": 7, "ticks": 12, "body_bone": "thorax"}}


# ================================================================ the skyeel
# Canon (paraphrased): an eel-like flier of Roshar's coasts, four to five feet long (some seven), with a pattern of fins
# along its sides and top; it flies on lighter-than-air gas in pouches under its wings, which it lets out to dive; it
# takes fish just under the surface and crabs and rats on the docks in a rolling pounce, curls up to eat, then wriggles
# to a hollow to fill its pouches again (an hour or two); clumsy on land, unafraid of people, trailed by tiny darting
# spren. Ours: 32 model pixels a block (rig scale 0.5), about 1.5 blocks long.
def skyeel():
    r = Rig("skyeel", 0.5)
    y = 12.0                                         # the body's line: a little over the feet
    r.bone("body", None, (0, y, -6))                 # the fore-body, where the wings are (the root)
    r.abox("body", (-3, y - 3, -12), (6, 6, 12), "hide")
    r.abox("body", (-2.4, y + 1.6, -11.5), (4.8, 1.6, 11), "belly")
    r.abox("body", (-0.6, y - 5.5, -11), (1.2, 2.6, 10), "fin")          # dorsal fin
    # head: a narrow wedge with a hinged jaw
    r.bone("head", "body", (0, y, -12))
    r.abox("head", (-2.6, y - 2.6, -19), (5.2, 5, 7), "hide")
    r.abox("head", (-1.8, y - 2.0, -23.5), (3.6, 3, 4.5), "snout")
    r.abox("head", (-2.7, y - 2.9, -18.5), (5.4, 1, 6), "plate", 0.1)
    for s in (-1, 1):
        r.abox("head", (2.3 * s - 0.6, y - 1.8, -18), (1.2, 1.2, 1.4), "eye")
        r.abox("head", (2.2 * s - 0.4, y - 0.4, -14.5), (0.8, 3, 1.5), "gill")
    r.bone("jaw", "head", (0, y + 1.6, -17))
    r.abox("jaw", (-1.6, y + 1.2, -23), (3.2, 1.2, 6), "belly")
    r.abox("jaw", (-1.3, y + 0.6, -22.8), (2.6, 0.6, 5.4), "teeth")
    # wings: broad finned membranes on the fore-body, two bones each so they ripple; pouches beneath
    for side, s in (("left", 1), ("right", -1)):
        r.bone(f"wing_{side}", "body", (3 * s, y - 0.5, -9))
        r.box(f"wing_{side}", (0 if s > 0 else -5, -0.4, -4), (5, 0.8, 10), "wing")
        r.box(f"wing_{side}", (5 if s > 0 else -10, -0.4, -3.2), (5, 0.8, 8.4), "wing")
        r.box(f"wing_{side}", (0 if s > 0 else -10, -0.6, -4.3), (10, 0.4, 1.2), "fin")    # leading spar
        r.bone(f"wingtip_{side}", f"wing_{side}", (13 * s, y - 0.5, -9))
        r.box(f"wingtip_{side}", (0 if s > 0 else -4.5, -0.3, -2.6), (4.5, 0.6, 7), "wing")
        r.box(f"wingtip_{side}", (4.5 if s > 0 else -8, -0.3, -1.6), (3.5, 0.6, 5), "wing")
        r.box(f"wingtip_{side}", (8 if s > 0 else -10, -0.3, -0.4), (2, 0.6, 2.8), "wing")
        r.box(f"wingtip_{side}", (0 if s > 0 else -9, -0.5, -3.0), (9, 0.4, 1), "fin")
        r.bone(f"pouch_{side}", f"wing_{side}", (5 * s, y + 0.5, -7))
        r.box(f"pouch_{side}", (-3, 0, -3.5), (6, 3.2, 7), "pouch")
        r.box(f"pouch_{side}", (-2.2, 2.8, -2.5), (4.4, 1, 5), "pouch")
    # the long body behind: eight segments tapering to a finned tail
    prev, z = "body", 0.0
    for k in range(8):
        w = 5.6 - 0.55 * k
        L = 5.2 - 0.15 * k
        nm = f"seg{k + 1}"
        r.bone(nm, prev, (0, y, z))
        r.abox(nm, (-w / 2, y - w / 2, z), (w, w, L), "hide")
        r.abox(nm, (-w / 2 + 0.5, y + w / 2 - 0.9, z + 0.2), (w - 1, 1, L - 0.4), "belly")
        if k % 2 == 0:
            r.abox(nm, (-0.4, y - w / 2 - 2.2, z + 0.5), (0.8, 2.4, L - 1), "fin")
            for s in (-1, 1):                                              # the side fin pattern
                r.abox(nm, (s * (w / 2) - (0.2 if s > 0 else 0.6), y - 0.4, z + 0.8), (0.8, 0.8, L - 1.6), "fin")
        prev, z = nm, z + L
    r.bone("tailfin", prev, (0, y, z))
    r.abox("tailfin", (-0.4, y - 2.5, z), (0.8, 5, 3), "fin")
    r.abox("tailfin", (-0.35, y - 4, z + 2.5), (0.7, 8, 3), "fin")
    r.abox("tailfin", (-0.3, y - 5, z + 5), (0.6, 4, 2.5), "fin")
    r.abox("tailfin", (-0.3, y + 1, z + 5), (0.6, 4, 2.5), "fin")
    return r


SKYEEL_PAL = {
    # a muted blue-grey back over a pale belly, fins washed ochre with dark bands, pouches a pale rose-grey
    "hide": {"top": (108, 120, 127), "side": (99, 110, 118), "bottom": (177, 172, 155), "scales": 2, "mottle": 0.1,
             "stripe": ((73, 82, 92), 1.5), "shade": 0.35},
    "belly": {"top": (200, 193, 172), "side": (188, 181, 160), "bottom": (207, 200, 179), "scales": 2, "shade": 0.1},
    "plate": {"top": (87, 99, 108), "side": (80, 92, 101), "bottom": (106, 115, 120), "edge": 0.3},
    "snout": {"top": (96, 108, 115), "side": (89, 101, 108), "bottom": (165, 160, 146)},
    "fin": {"top": (184, 155, 108), "side": (174, 146, 101), "bottom": (165, 139, 99), "bands": (3, (96, 82, 70)),
            "rim": 0.2},
    "wing": {"top": (151, 151, 141), "side": (139, 136, 127), "bottom": (177, 172, 158), "veins": (2, 0.78),
             "mottle": 0.08, "rim": 0.25},
    "pouch": {"top": (193, 172, 172), "side": (202, 181, 179), "bottom": (214, 195, 191), "mottle": 0.12,
              "grain": 0.03, "edge": 0.2},
    "gill": {"top": (70, 75, 82), "side": (61, 66, 73), "bottom": (70, 75, 82), "rim": 0},
    "eye": {"top": (18, 25, 35), "side": (18, 25, 35), "bottom": (18, 25, 35), "eye": (23, 33, 44), "eye_all": True,
            "rim": 0},
    "teeth": {"top": (236, 231, 212), "side": (224, 219, 200), "bottom": (212, 207, 188), "rim": 0},
}


def skyeel_rig(r):
    segs = [f"seg{k}" for k in range(1, 9)]
    sways = []
    # the swim through the air: a wave down the body, growing toward the tail
    for k, nm in enumerate(segs + ["tailfin"]):
        sways.append({"bone": nm, "axis": "y", "amount": 3.5 + 1.4 * k, "speed": 0.22, "phase": -0.75 * k,
                      "walk": 1.8})
    sways += [{"bone": "head", "axis": "y", "amount": 2.5, "speed": 0.22, "phase": 0.8, "walk": 1.5},
              {"bone": "body", "axis": "y", "amount": 1.5, "speed": 0.22, "phase": 0.2, "walk": 1.5},
              {"bone": "wing_left", "axis": "z", "amount": 7, "speed": 0.16, "walk": 1.6},
              {"bone": "wing_right", "axis": "z", "amount": -7, "speed": 0.16, "walk": 1.6},
              {"bone": "wingtip_left", "axis": "z", "amount": 12, "speed": 0.16, "phase": -1.1, "walk": 1.6},
              {"bone": "wingtip_right", "axis": "z", "amount": -12, "speed": 0.16, "phase": -1.1, "walk": 1.6},
              {"bone": "jaw", "axis": "x", "amount": 2, "speed": 0.1}]

    def pose(**kw):
        return {k: list(v) for k, v in kw.items()}
    curl = {nm: [0, 38, 0] for nm in segs}
    actions = {
        # dive: wings swept back, pouches emptied and drawn up into the body, jaw open
        "dive": {"ticks": 30, "lock": False, "keys": [
            {"t": 5, "pose": pose(wing_left=(0, 55, 10), wing_right=(0, -55, -10), wingtip_left=(0, 30, 0),
                                  wingtip_right=(0, -30, 0), pouch_left=(0, 0, -70), pouch_right=(0, 0, 70),
                                  jaw=(20, 0, 0))},
            {"t": 25, "pose": pose(wing_left=(0, 60, 12), wing_right=(0, -60, -12), wingtip_left=(0, 35, 0),
                                   wingtip_right=(0, -35, 0), pouch_left=(0, 0, -70), pouch_right=(0, 0, 70),
                                   jaw=(26, 0, 0))}]},
        # pounce: the rolling strike that ends the dive (the roll itself is the body's tilt, from the mob)
        "pounce": {"ticks": 14, "lock": False, "keys": [
            {"t": 4, "pose": pose(jaw=(35, 0, 0), head=(-15, 0, 0), seg1=(0, 25, 0), seg2=(0, 30, 0))},
            {"t": 8, "pose": pose(jaw=(0, 0, 0), head=(10, 0, 0), seg1=(0, 35, 0), seg2=(0, 40, 0), seg3=(0, 40, 0))}]},
        # curl: coiled round its catch, or round itself in a hollow while its pouches fill
        "curl": {"ticks": 60, "lock": True, "keys": [
            {"t": 12, "pose": {**curl, "head": [20, -20, 0], "wing_left": [0, 40, 20], "wing_right": [0, -40, -20]}},
            {"t": 48, "pose": {**curl, "head": [22, -24, 0], "wing_left": [0, 40, 20], "wing_right": [0, -40, -20]}}]},
        # chew: head working at its catch
        "chew": {"ticks": 24, "lock": True, "keys": [
            {"t": 4, "pose": pose(jaw=(26, 0, 0), head=(18, 0, 0))}, {"t": 8, "pose": pose(jaw=(0, 0, 0), head=(14, 0, 0))},
            {"t": 12, "pose": pose(jaw=(26, 0, 0), head=(18, 0, 0))}, {"t": 16, "pose": pose(jaw=(0, 0, 0), head=(14, 0, 0))}]},
        # call: a chirruping whistle, head up
        "call": {"ticks": 20, "lock": False, "keys": [
            {"t": 5, "pose": pose(head=(-20, 0, 0), jaw=(30, 0, 0))}, {"t": 15, "pose": pose(head=(-16, 0, 0), jaw=(20, 0, 0))}]},
    }
    return {
        "_comment": "Written by stormlight_archive/tools/fauna.py: the skyeel (32 model pixels a block).",
        "scale": r.scale, "bones": r.bone_json(), "body": "body", "look": "head", "legs": [],
        "sways": sways,
        "chains": [{"bones": segs + ["tailfin"], "drag": 0.9, "stiffness": 0.1, "wobble": 0.55, "bounce": 10},
                   {"bones": ["wing_left", "wingtip_left"], "drag": 0.2, "stiffness": 0.2, "wobble": 0.6,
                    "bounce": 12},
                   {"bones": ["wing_right", "wingtip_right"], "drag": 0.2, "stiffness": 0.2, "wobble": 0.6,
                    "bounce": 12}],
        "parts": [], "actions": actions}


# ================================================================ spren (particles)
def spren_textures(out):
    """Luckspren: tiny darting arrowheads of soft blue light (several frames of a flick); smokespren: silver wisps."""
    os.makedirs(out, exist_ok=True)
    for n in range(4):
        img = np.zeros((8, 8, 4), np.uint8)
        # an arrowhead pointing up, its tail flicking a little each frame
        shape = ["...##...", "..####..", ".##..##.", "##....##", "...##...", "...##...", "..#..#..", "........"]
        flick = (0, 1, 0, -1)[n]
        for y, row in enumerate(shape):
            for x, ch in enumerate(row):
                if ch == "#":
                    xx = min(7, max(0, x + (flick if y >= 5 else 0)))
                    core = y < 4
                    img[y, xx] = (170, 220, 255, 255) if core else (110, 170, 230, 220)
        Image.fromarray(img, "RGBA").save(os.path.join(out, f"luckspren_{n}.png"))
    rng = np.random.default_rng(77)
    for n in range(4):
        h = w = 16
        yy, xx = np.mgrid[0:h, 0:w]
        cx = 8 + 2.5 * np.sin(yy / 3 + n)
        a = np.clip(1 - np.abs(xx - cx) / (2.5 + yy / 6), 0, 1) * np.clip(1 - yy / 16, 0, 1) * np.clip(yy / 3, 0, 1)
        a *= 0.75 + 0.25 * rng.random((h, w))
        img = np.zeros((h, w, 4), np.uint8)
        img[..., 0] = 214
        img[..., 1] = 216
        img[..., 2] = 226
        img[..., 3] = (a * 220).astype(np.uint8)
        Image.fromarray(img, "RGBA").save(os.path.join(out, f"smokespren_{n}.png"))


# ================================================================ sounds per creature
def axehound_sounds(rng):
    def trumpet(dur, f0, f1, f2):
        n = int(dur * RATE)
        f = curve(n, (0, f0), (0.25, f1), (0.8, f2), (1, f2 * 0.92))
        f = f * (1 + 0.025 * np.sin(2 * math.pi * 6 * np.arange(n) / RATE))
        src = osc(f, "saw") + 0.3 * band(noise(rng, n), 600, 3000)
        return formant(src, [(900, 1.0), (1500, 0.8), (2600, 0.45)]) * env(n, 0.04, 0.12)

    def whine(dur):
        n = int(dur * RATE)
        f = curve(n, (0, 820), (0.4, 960), (0.7, 860), (1, 700)) * (1 + 0.04 * np.sin(2 * math.pi * 9 * np.arange(n) / RATE))
        return formant(osc(f, "sine") + 0.2 * osc(f * 2, "sine"), [(1100, 1.0), (2200, 0.5)]) * env(n, 0.08, 0.25)

    def growl(dur):
        n = int(dur * RATE)
        t = np.arange(n) / RATE
        f = 92 * (1 + 0.05 * np.sin(2 * math.pi * 3 * t))
        g = osc(f, "saw") * (0.6 + 0.4 * np.abs(np.sin(2 * math.pi * 23 * t))) + 0.4 * band(noise(rng, n), 100, 700)
        return formant(g, [(320, 1.0), (700, 0.6)]) * env(n, 0.1, 0.2)
    return {
        "trumpet": [trumpet(0.9, 330, 540, 400), trumpet(1.1, 300, 500, 360), trumpet(0.8, 360, 600, 430)],
        "ambient": [mix(trumpet(0.22, 380, 470, 400), trumpet(0.22, 380, 470, 400), at=[0, 0.3]),
                    mix(clicks(rng, 2, 0.12, 0.4), whine(0.35) * 0.4, at=[0, 0.15]), growl(0.6) * 0.5],
        "whine": [whine(0.8), whine(1.0)],
        "growl": [growl(0.9), growl(1.2)],
        "hurt": [trumpet(0.25, 700, 900, 520), trumpet(0.3, 650, 820, 480)],
        "death": [trumpet(1.4, 420, 460, 160) * np.linspace(1, 0.3, int(1.4 * RATE))],
        "step": [clicks(rng, 1, 0.05, 0.3, (2400, 3200)) * 0.5 for _ in range(3)],
    }


def chasmfiend_sounds(rng):
    def voices(dur, roots, spread=0.25):
        """The deep, overlapping trumpeting: several voices, each sliding, starting a little apart."""
        n = int(dur * RATE)
        out = np.zeros(n + int(spread * len(roots) * RATE))
        for k, f0 in enumerate(roots):
            m = int(dur * RATE * rng.uniform(0.75, 1.0))
            f = curve(m, (0, f0 * 0.82), (0.2, f0 * 1.06), (0.7, f0), (1, f0 * 0.86))
            f *= 1 + 0.02 * np.sin(2 * math.pi * rng.uniform(3, 5) * np.arange(m) / RATE)
            v = formant(osc(f, "saw"), [(220, 1.0), (480, 0.8), (900, 0.35)], q=4) * env(m, 0.25, 0.5)
            s = int(k * spread * RATE * rng.uniform(0.6, 1.0))
            out[s:s + m] += v * rng.uniform(0.7, 1.0)
        grit = band(noise(rng, out.size), 60, 400) * 0.25 * np.convolve(np.abs(out), np.ones(800) / 800, "same")
        return out + grit
    return {
        "trumpet": [voices(2.8, [58, 73, 87, 110]), voices(3.2, [52, 66, 78, 98, 131])],
        "ambient": [mix(voices(1.6, [62, 78]) * 0.6, clicks(rng, 4, 0.11, 1.0, (900, 1400)), at=[0, 0.4]),
                    clicks(rng, 6, 0.09, 1.0, (800, 1300)), voices(1.2, [55]) * 0.5],
        "click": [clicks(rng, 5, 0.07, 1.4, (700, 1200)) for _ in range(2)],
        "hurt": [mix(voices(0.9, [90, 120], 0.08), thud(rng, 0.4, 60)) for _ in range(2)],
        "death": [voices(4.5, [70, 56, 47, 40], 0.5) * np.linspace(1, 0.25, int(4.5 * RATE) + int(2.0 * RATE))[:int(4.5 * RATE) + int(2.0 * RATE)]],
        "step": [thud(rng, 0.6, 36) for _ in range(3)],
        "feed": [mix(band(noise(rng, int(0.5 * RATE)), 200, 2500) * env(int(0.5 * RATE), 0.01, 0.2),
                     clicks(rng, 3, 0.1, 1.2, (900, 1500)), at=[0, 0.05]) for _ in range(2)],
        "slam": [mix(thud(rng, 0.9, 30) * 1.4, band(noise(rng, int(0.6 * RATE)), 100, 1200) *
                     np.exp(-np.arange(int(0.6 * RATE)) / RATE * 8))],
    }


def skyeel_sounds(rng):
    def chirr(dur, f0):
        n = int(dur * RATE)
        t = np.arange(n) / RATE
        f = f0 * (1 + 0.18 * np.sin(2 * math.pi * 14 * t)) * curve(n, (0, 0.9), (0.5, 1.1), (1, 0.95))
        am = 0.5 + 0.5 * np.sign(np.sin(2 * math.pi * 22 * t))
        return osc(f, "sine") * am * env(n, 0.02, 0.1)

    def hiss(dur):
        n = int(dur * RATE)
        return band(noise(rng, n), 2000, 8000) * curve(n, (0, 0), (0.05, 1), (0.6, 0.6), (1, 0))

    def whoosh(dur):
        n = int(dur * RATE)
        return band(noise(rng, n), 200, 1200) * np.sin(np.linspace(0, math.pi, n)) ** 2
    return {
        "call": [chirr(0.5, 1900), mix(chirr(0.25, 2200), chirr(0.3, 2000), at=[0, 0.3]), chirr(0.7, 1700)],
        "hiss": [hiss(0.7), hiss(0.9)],
        "fill": [band(noise(rng, int(1.2 * RATE)), 300, 1500) * 0.4 * curve(int(1.2 * RATE), (0, 0), (0.3, 1), (1, 0))],
        "flap": [whoosh(0.35) * 0.6 for _ in range(2)],
        "hurt": [chirr(0.2, 2600), chirr(0.25, 2400)],
        "death": [chirr(0.9, 1600) * np.linspace(1, 0.1, int(0.9 * RATE))],
    }


SUBTITLES = {
    "axehound": {"trumpet": "Axehound trumpets", "ambient": "Axehound chuffs", "whine": "Axehound whines",
                 "growl": "Axehound growls", "hurt": "Axehound yelps", "death": "Axehound dies",
                 "step": "Axehound patters"},
    "chasmfiend": {"trumpet": "Chasmfiend trumpets", "ambient": "Chasmfiend rumbles", "click": "Mandibles click",
                   "hurt": "Chasmfiend bellows", "death": "Chasmfiend dies", "step": "Chasmfiend treads",
                   "feed": "Chasmfiend tears flesh", "slam": "Claws strike"},
    "skyeel": {"call": "Skyeel chirrups", "hiss": "Skyeel vents its gas", "fill": "Skyeel fills its pouches",
               "flap": "Skyeel fins beat", "hurt": "Skyeel squeals", "death": "Skyeel dies"},
}


# ================================================================ export
def write_rig(res, name, rig, data):
    tw, th = layout(rig)
    data["texture"] = [tw, th]
    data["bones"] = rig.bone_json()
    os.makedirs(os.path.join(res, "data", NS, "rig"), exist_ok=True)
    with open(os.path.join(res, "data", NS, "rig", name + ".json"), "w") as f:
        json.dump(data, f, indent=1)
    return tw, th


def save_skin(res, file, rgb):
    out = os.path.join(res, "assets", NS, "textures", "entity")
    os.makedirs(out, exist_ok=True)
    Image.fromarray(rgb, "RGBA").save(os.path.join(out, file + ".png"))


def variant_palette(base, v):
    pal = {k: dict(s) for k, s in base.items()}
    for role, (top, side, bottom) in v.items():
        pal[role].update({"top": top, "side": side, "bottom": bottom})
    return pal


def export(res):
    entries, lang = {}, {}
    # axehound
    r, legs = axehound()
    data = axehound_rig(r, legs)
    size = write_rig(res, "axehound", r, data)
    rgb, _ = paint(r, size, AXEHOUND_PAL, 3001)
    save_skin(res, "axehound", rgb)
    for k, (vn, v) in enumerate(AXEHOUND_VARIANTS.items()):
        rgb, _ = paint(r, size, variant_palette(AXEHOUND_PAL, v), 3002 + k)
        save_skin(res, f"axehound_{vn}", rgb)
    # chasmfiend
    r, legs = chasmfiend()
    data = chasmfiend_rig(r, legs)
    size = write_rig(res, "chasmfiend", r, data)
    rgb, glow = paint(r, size, CHASMFIEND_PAL, 4001)
    save_skin(res, "chasmfiend", rgb)
    save_skin(res, "chasmfiend_glow", glow)
    # skyeel
    r = skyeel()
    data = skyeel_rig(r)
    size = write_rig(res, "skyeel", r, data)
    rgb, _ = paint(r, size, SKYEEL_PAL, 5001)
    save_skin(res, "skyeel", rgb)
    spren_textures(os.path.join(res, "assets", NS, "textures", "particle"))
    # sounds
    rng = np.random.default_rng(2026)
    for name, fn in (("axehound", axehound_sounds), ("chasmfiend", chasmfiend_sounds), ("skyeel", skyeel_sounds)):
        sdir = os.path.join(res, "assets", NS, "sounds", "entity", name)
        os.makedirs(sdir, exist_ok=True)
        for kind, sigs in fn(rng).items():
            names = []
            for i, sig in enumerate(sigs):
                write_ogg(sig, os.path.join(sdir, f"{kind}{i + 1}.ogg"))
                names.append(f"{NS}:entity/{name}/{kind}{i + 1}")
            key = f"entity.{name}.{kind}"
            entries[key] = {"subtitle": f"subtitles.{NS}.{key}", "sounds": names}
            lang[f"subtitles.{NS}.{key}"] = SUBTITLES[name][kind]
    return entries, lang


if __name__ == "__main__":
    e, l = export(sys.argv[1])
    print(len(e), "sounds")


# ================================================================ data: numbers, tags, spawns' companions, items, lang
STATS = {  # attributes, read at startup (entity/CreatureStats)
    "axehound": {"max_health": 22.0, "movement_speed": 0.32, "attack_damage": 5.0, "armor": 3.0, "follow_range": 32.0,
                 "step_height": 1.0},
    "chasmfiend": {"max_health": 600.0, "movement_speed": 0.2, "attack_damage": 24.0, "armor": 18.0,
                   "armor_toughness": 8.0, "follow_range": 48.0, "step_height": 1.0},
    "skyeel": {"max_health": 10.0, "movement_speed": 0.18, "flying_speed": 0.45, "attack_damage": 6.0},
}
TUNING = {  # behaviour, reloadable (entity/fauna/FaunaTuning); ticks are game ticks (20 a second, 1000 an hour)
    "axehound": {
        "wild_scale_min": 1.15, "wild_scale_max": 1.35, "wild_health": 1.4, "pack_radius": 24, "pack_max": 6,
        "pack_keep": 7, "hunger_ticks": 12000, "hunt_radius": 28, "hunt_speed": 1.45, "flank_distance": 6,
        "bite_cooldown": 18, "break_share": 0.5, "rout_ticks": 200, "flee_speed": 1.6, "tame_chance_pup": 0.34,
        "tame_chance_adult": 0.1, "guard_radius": 6, "guard_alert_radius": 14, "alarm_glow_ticks": 100,
        "storm_sense_ticks": 2400, "shelter_radius": 24, "shelter_speed": 1.3},
    "chasmfiend": {
        "adult_scale": 0.8, "max_scale": 2.6,
        # size classes: weight (how often), min..max scale; elders and ancients are bigger than the old cap of 1.3
        "sizes": [{"name": "young", "weight": 30, "min": 0.45, "max": 0.7},
                  {"name": "grown", "weight": 50, "min": 0.85, "max": 1.1},
                  {"name": "elder", "weight": 15, "min": 1.3, "max": 1.7},
                  {"name": "ancient", "weight": 5, "min": 2.0, "max": 2.6}],
        # its collision box is its core between the legs, so a big one fits a chasm narrower than its legs' span
        "core_width": 0.55, "core_height": 0.75,
        # crawling along a chasm wall past a blocked floor, its body following the rock (SurfaceWalker): sideways,
        # over bumps and ledges, up steps lower than crawl_step times its centre's height, under an overhang upside
        # down; its tilt and turn, degrees a tick
        "crawl_speed": 0.14, "crawl_reach": 4, "crawl_step": 2, "crawl_tilt_rate": 3, "crawl_turn_rate": 4,
        "crawl_min_distance": 6, "crawl_timeout": 600, "crawl_cooldown": 100, "hunger_ticks": 9000, "carrion_ticks": 6000, "carrion_radius": 40,
        "bait_radius": 24, "feed_ticks": 240, "feed_ignore": 7, "aggro_radius": 20, "reach_up": 10,
        # prey below it (on the chasm floor while it is up a wall or a ledge) is noticed from further: ambush_radius
        "ambush_radius": 32, "ambush_below": 3,
        # the leap (ChasmfiendLeap): a wind-up of leap_windup ticks (a low trumpet, it sinks and coils; the rig's "leap"
        # action springs at its tick 24), its aim following the prey until leap_lock ticks before it springs (a click
        # rattle): whoever moves then is not where it lands. Range leap_min..leap_reach blocks (times 0.6 + 0.4 x its
        # size), up to leap_up higher, leap_drop lower; flies leap_speed blocks a tick (times 0.7 + 0.3 x size), its arc
        # leap_apex + leap_apex_per x distance high (higher if that hits rock). It tries a leap every leap_check ticks
        # with leap_chance (always when walking can't get there); leap_cooldown between. The landing: everything within
        # leap_impact_radius x size takes leap_damage x its attack (half at the edge; capped like every blow), thrown
        # leap_knock and slowed (leap_slow_level) for leap_slow_ticks. Hitting a wall in flight it clings and crawls.
        "leap_windup": 24, "leap_lock": 8, "leap_min": 7, "leap_reach": 26, "leap_up": 8, "leap_drop": 30,
        "leap_speed": 0.85, "leap_apex": 2.5, "leap_apex_per": 0.18, "leap_check": 10, "leap_chance": 0.25,
        "leap_cooldown": 160, "leap_impact_radius": 3.5, "leap_damage": 1.3, "leap_knock": 1.4,
        "leap_slow_ticks": 40, "leap_slow_level": 2,
        "leap_turn_rate": 8,  # degrees a tick its body turns in the air (3 on rock)
        "bite_reach": 4.5, "slam_reach": 13, "sweep_reach": 11, "attack_cooldown": 20, "charge_speed": 1.25,
        # the fight takes a team (ChasmfiendFight): each limb's own health (a share of its max health); legs lost slow
        # it and list it, past climb_max_lost_legs it can't climb, topple_lost_legs off one side topple it; no blow
        # kills a player outright (max_hit_share of their health); its claw seizes (grab_reach, grab_radius), squeezes
        # (squeeze_share of its attack every squeeze_ticks), and after hold_ticks bites (held_bite x attack); others free
        # the held by doing grip_break of that claw's health to it (the held one's own blows count held_self_factor)
        "leg_health": 0.06, "claw_health": 0.1, "arm_health": 0.07, "leg_loss_slow": 0.06, "limp_roll": 5,
        "limp_roll_max": 14, "climb_max_lost_legs": 3, "topple_lost_legs": 3, "max_hit_share": 0.6,
        "grab_reach": 9, "grab_radius": 2.5, "grab_every": 3, "squeeze_share": 0.15, "squeeze_ticks": 20,
        "hold_ticks": 100, "held_bite": 2.0, "grip_break": 0.25, "held_self_factor": 0.4,
        # its carapace (ChasmfiendFight, nor 2026-12-21): each body segment's plates (head, shoulders, shell, back,
        # hind, the first four abdomen segments) have plate_health of its max health; blows on them count once,
        # fire plate_fire times, carapace_breakers (pickaxes, a mace) plate_tool times, divides_carapace damage
        # plate_division times; burning it chars every plate by plate_burn of the fire's harm. A plate gone leaves soft
        # flesh that takes flesh_damage times a blow there; the torn plate drops plate_drop carapace (times its size)
        "plate_health": 0.04, "plate_fire": 2.5, "plate_burn": 0.5, "plate_tool": 2.0, "plate_division": 40,
        "flesh_damage": 3.0, "plate_drop": 2,
        "topple_share": 0.1, "topple_ticks": 120, "toppled_mouth_damage": 3.0, "death_ichor": 120, "mature_ticks": 48000, "pupate_lead_ticks": 9000,
        "pupa_min_ticks": 2400, "pupa_max_ticks": 96000, "pupa_armor_loss": 12, "pupa_growth": 1.12,
        "max_climb": 60, "plateau_depth": 18, "walk_in": 12, "climb_speed": 0.12, "climb_pitch": 85,
        "over_feet": 0.55, "over_speed": 0.1,
        "route_range": 96, "route_nodes": 60000, "route_cooldown": 60, "route_speed": 1.1, "route_stuck_ticks": 100,
        "route_drop": 3, "route_climb_cost": 2.5, "route_down_cost": 1.5, "route_replan_distance": 8,
        "climb_timeout": 1200, "spawn_interval": 1200, "spawn_chance": 0.25,
        "spawn_spacing": 160, "spawn_min": 48,
        "spawn_max": 112},
    "skyeel": {
        "scale_min": 0.6, "scale_max": 1.0,  # canon: most 4-5 ft, some 7 (the rig is ~7 ft at 1) "hunger_ticks": 3600, "hunt_radius": 20, "dive_speed": 0.85,
        "dive_ticks": 60, "eat_ticks": 100, "crawl_speed": 0.6, "crawl_give_up": 400, "refill_ticks": 1500,
        "range": 28, "soar_min": 5, "soar_max": 16, "soar_speed": 1.0, "storm_sense_ticks": 1800,
        "shelter_radius": 32},
}


def points(name, rig):
    """Points the behaviour strikes from (claw tips, the jaws), in the rig's terms."""
    if name == "chasmfiend":
        out = {}
        for nm in ("upper_left", "upper_right", "lower_left", "lower_right"):
            b = rig.bones[f"claw_{nm}"]
            # the claw bone's box runs down its +y; its length is the far box's end
            L = max(x["origin"][1] + x["size"][1] for x in b["boxes"])
            out[f"claw_{nm}_tip"] = rig.bb_point(f"claw_{nm}", (0, L, 0))
            out[f"claw_{nm}_grip"] = rig.bb_point(f"claw_{nm}", (0, L * 0.55, 0))  # in the pincer: who it holds
        out["jaws"] = rig.bb_point("head", (0, 2, -40))
        return out
    return {}


def gem_icon(path, r, light, dark):
    yy, xx = np.mgrid[0:16, 0:16] + 0.5
    img = np.zeros((16, 16, 4), np.uint8)
    rng = np.random.default_rng(int(r * 100))
    # a raw, lumpy stone: a rhombus pushed about by noise, faceted light
    d = np.abs(xx - 8) + np.abs(yy - 8.5) * 0.85 + smooth_noise(rng, 16, 16, 4) * 1.2
    inside = d < r
    shade = np.clip(1.15 - (xx + yy) / 26 + ((xx - 8) * (yy - 8) < 0) * 0.14, 0, 1)
    col = np.array(dark)[None, None, :] * (1 - shade[..., None]) + np.array(light)[None, None, :] * shade[..., None]
    edge = inside & (d > r - 1.1)
    img[inside, :3] = col[inside]
    img[edge, :3] = (np.array(dark) * 0.6).astype(np.uint8)
    img[inside, 3] = 255
    hl = inside & (np.abs(xx - (8 - r * 0.35)) < 1) & (np.abs(yy - (8.5 - r * 0.35)) < 1)
    img[hl, :3] = 255
    Image.fromarray(img, "RGBA").save(path)


def carapace_icon(path):
    """A torn piece of chasmfiend carapace: a curved dark-violet plate, segment seams, a pale torn edge below."""
    rng = np.random.default_rng(277)
    yy, xx = np.mgrid[0:16, 0:16] + 0.5
    img = np.zeros((16, 16, 4), np.uint8)
    top = 3.5 + 0.06 * (xx - 8) ** 2                    # an arched upper edge
    bottom = 12.5 - 0.04 * (xx - 8) ** 2 + rng.uniform(-0.8, 0.8, (16, 16))
    inside = (yy > top) & (yy < bottom) & (np.abs(xx - 8) < 7)
    shade = np.clip(1.1 - (yy - top) / 12 - (xx - 8) / 30, 0.4, 1.1)
    base = np.array([84, 66, 96])[None, None, :] * shade[..., None]
    base *= (1 + rng.uniform(-0.08, 0.08, (16, 16)))[..., None]
    img[inside, :3] = np.clip(base[inside], 0, 255)
    seams = inside & (np.abs(((xx - 8) % 5) - 2.5) > 2.1)
    img[seams, :3] = (img[seams, :3] * 0.7).astype(np.uint8)
    rim = inside & (yy < top + 1.2)
    img[rim, :3] = (110, 92, 120)
    torn = inside & (yy > bottom - 1.6)
    img[torn, :3] = (168, 112, 136)                    # flesh still on its underside
    img[inside, 3] = 255
    Image.fromarray(img, "RGBA").save(path)


def chrysalis_texture(path):
    """The chrysalis shell: rockbud-like, grey-mauve, ridged in rings, crusted pale."""
    rng = np.random.default_rng(91)
    yy, xx = np.mgrid[0:16, 0:16]
    base = np.array((112, 100, 104), float)
    k = 1 + 0.14 * smooth_noise(rng, 16, 16, 4) + 0.06 * (rng.random((16, 16)) * 2 - 1)
    k *= np.where((yy % 5) == 4, 0.78, 1.0) * np.where((yy % 5) == 0, 1.1, 1.0)
    img = np.ones((16, 16, 3)) * base * k[..., None]
    crust = rng.random((16, 16)) < 0.08
    img[crust] = img[crust] * 0.4 + np.array((168, 152, 138)) * 0.6
    out = np.dstack([np.clip(img, 0, 255).astype(np.uint8), np.full((16, 16), 255, np.uint8)])
    Image.fromarray(out, "RGBA").save(path)


def export_data(res, write, lang):
    """The rest each creature needs beside its rig: numbers, tags, navigation, particles, items, the chrysalis, lang."""
    data = os.path.join(res, "data", NS)
    assets = os.path.join(res, "assets", NS)
    rigs = {"axehound": axehound()[0], "chasmfiend": chasmfiend()[0], "skyeel": skyeel()}
    for name, s in STATS.items():
        write(os.path.join(data, "creature", name + ".json"),
              {"_comment": "Read at startup (attributes can't change while the game runs). Written by tools/fauna.py.", **s})
    for name, t in TUNING.items():
        write(os.path.join(data, "fauna", name + ".json"),
              {"_comment": "Behaviour, reloads with /reload (entity/fauna/FaunaTuning). Written by tools/fauna.py.",
               **t, "points": points(name, rigs[name])})
    write(os.path.join(data, "tags", "item", "axehound_food.json"), {"values": [
        "minecraft:beef", "minecraft:porkchop", "minecraft:mutton", "minecraft:chicken", "minecraft:rabbit",
        "minecraft:cod", "minecraft:salmon"]})
    write(os.path.join(data, "tags", "entity_type", "axehound_prey.json"), {"values": [
        "minecraft:rabbit", "minecraft:chicken", "minecraft:sheep", "minecraft:pig", "minecraft:goat",
        "minecraft:silverfish"]})
    # what cracks a chasmfiend's carapace plates faster (ChasmfiendFight: plate_tool), and damage that divides it
    # outright (plate_division: a Dustbringer's Division when Surgebinding comes; empty until then)
    write(os.path.join(data, "tags", "item", "carapace_breakers.json"), {"values": [
        "#minecraft:pickaxes", {"id": "minecraft:mace", "required": False}]})
    write(os.path.join(data, "tags", "damage_type", "divides_carapace.json"), {"values": []})
    write(os.path.join(data, "tags", "item", "chasmfiend_bait.json"), {"values": [
        "minecraft:beef", "minecraft:porkchop", "minecraft:mutton", "minecraft:chicken", "minecraft:rabbit",
        "minecraft:rotten_flesh", "minecraft:cod", "minecraft:salmon"]})
    write(os.path.join(data, "tags", "entity_type", "skyeel_prey.json"), {"values": [
        "minecraft:cod", "minecraft:salmon", "minecraft:tropical_fish", "minecraft:rabbit", "minecraft:silverfish",
        "minecraft:endermite"]})
    write(os.path.join(data, "tags", "item", "skyeel_prey_items.json"), {"values": [
        "minecraft:cod", "minecraft:salmon", "minecraft:tropical_fish"]})
    # it climbs straight over anything up to "step" x its scale (a grown one over 5 blocks, a young one 2.5): a wall it
    # can climb is a bump to scramble over; only higher than that it crawls along the chasm wall instead
    write(os.path.join(data, "ringbearer", "navigation", "chasmfiend.json"), {
        "min_height": 0.0, "step": 5.0, "crush": f"#{NS}:chasmfiend_crushes", "turn": 4.0, "sync_path": True})
    write(os.path.join(data, "tags", "block", "chasmfiend_crushes.json"), {"values": [
        f"#{NS}:chull_crushes", "minecraft:vine", "minecraft:glow_lichen", f"{NS}:chasmvine"]})
    # axehounds: lean meat (Lift thinks them good eating; mutton stands in) and now and then a tiny gemheart (canon)
    write(os.path.join(data, "loot_table", "entities", "axehound.json"), {"type": "minecraft:entity", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:mutton", "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 0, "max": 2}},
            {"function": "minecraft:furnace_smelt", "conditions": [{"condition": "minecraft:entity_properties",
             "entity": "this", "predicate": {"flags": {"is_on_fire": True}}}]},
            {"function": "minecraft:enchanted_count_increase", "enchantment": "minecraft:looting",
             "count": {"type": "minecraft:uniform", "min": 0, "max": 1}}]}]},
        {"rolls": 1, "conditions": [{"condition": "minecraft:killed_by_player"},
                                    {"condition": "minecraft:random_chance", "chance": 0.06}],
         "entries": [{"type": "minecraft:item", "name": f"{NS}:tiny_gemheart"}]}]})
    # particles
    write(os.path.join(assets, "particles", "luckspren.json"),
          {"textures": [f"{NS}:luckspren_{n}" for n in range(4)]})
    write(os.path.join(assets, "particles", "smokespren.json"),
          {"textures": [f"{NS}:smokespren_{n}" for n in range(4)]})
    # items: gemhearts, spawn eggs
    items = os.path.join(assets, "textures", "item")
    os.makedirs(items, exist_ok=True)
    gem_icon(os.path.join(items, "large_gemheart.png"), 6.2, (120, 240, 160), (8, 92, 44))
    gem_icon(os.path.join(items, "great_gemheart.png"), 7.4, (150, 255, 180), (6, 84, 40))
    carapace_icon(os.path.join(items, "chasmfiend_carapace.png"))
    for n, title in (("large_gemheart", "Large Gemheart"), ("great_gemheart", "Great Gemheart"),
                     ("chasmfiend_carapace", "Chasmfiend Carapace")):
        write(os.path.join(assets, "models", "item", n + ".json"),
              {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{n}"}})
        lang[f"item.{NS}.{n}"] = title
    for n, title in (("axehound", "Axehound"), ("chasmfiend", "Chasmfiend"), ("skyeel", "Skyeel")):
        write(os.path.join(assets, "models", "item", n + "_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
        lang[f"entity.{NS}.{n}"] = title
        lang[f"item.{NS}.{n}_spawn_egg"] = title + " Spawn Egg"
    # the chrysalis block (drawn only as a pupating chasmfiend)
    blocks = os.path.join(assets, "textures", "block")
    os.makedirs(blocks, exist_ok=True)
    chrysalis_texture(os.path.join(blocks, "chasmfiend_chrysalis.png"))
    write(os.path.join(assets, "models", "block", "chasmfiend_chrysalis.json"),
          {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/chasmfiend_chrysalis"}})
    write(os.path.join(assets, "blockstates", "chasmfiend_chrysalis.json"),
          {"variants": {"": {"model": f"{NS}:block/chasmfiend_chrysalis"}}})
    lang[f"block.{NS}.chasmfiend_chrysalis"] = "Chasmfiend Chrysalis"
    lang[f"message.{NS}.axehound.guard"] = "Your axehound guards this place"
    lang[f"message.{NS}.axehound.unguard"] = "Your axehound stops guarding"
