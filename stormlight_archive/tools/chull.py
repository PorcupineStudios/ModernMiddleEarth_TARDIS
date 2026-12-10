"""The chull: its rig (bones and boxes), skin and sounds, made here so they stay in step.

Writes, under the mod's generated resources:
- assets/stormlight_archive/models/entity/chull.json: the rig, read by client/JsonEntityModel (bones with pivots and
  rotations in model pixels, y down, -z forward; boxes with their texture offsets, packed here)
- assets/stormlight_archive/textures/entity/chull.png: the skin, painted per box face by what the box is (shell, belly,
  leg, claw, eye...)
- assets/stormlight_archive/sounds/entity/chull/*.ogg and the sounds.json entries: synthesised (low thrums, chitin
  clicks), encoded with ffmpeg's libvorbis

Run by export_mod_data.py; or alone: python3 chull.py <generated resources folder>.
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
TEX_W, TEX_H = 256, 128

# ---------------------------------------------------------------- the rig
# bone: name, parent, pivot (relative to the parent's pivot), rotation (degrees x, y, z), boxes
# box: origin (relative to the pivot), size, role (paint)
BONES = []


def bone(name, parent, pivot, rot=(0, 0, 0), boxes=()):
    BONES.append({"name": name, "parent": parent, "pivot": list(pivot), "rotation": list(rot),
                  "boxes": [{"origin": list(o), "size": list(s), "role": r} for o, s, r in boxes]})


# body: a domed shell on a pale belly, skirts over the legs, ridges along the back
bone("body", None, (0, 9, 0), boxes=[
    ((-10, -8, -10), (20, 10, 20), "shell"),
    ((-8, -11, -9), (16, 3, 17), "shell_top"),
    ((-8, 2, -9), (16, 3, 18), "belly"),
    ((-12, -3, -10), (2, 5, 20), "skirt"),
    ((10, -3, -10), (2, 5, 20), "skirt"),
    ((-1, -13, -6), (2, 2, 4), "ridge"),
    ((-1, -13, 1), (2, 2, 4), "ridge"),
])
# tail: three plates curling down behind
bone("tail1", "body", (0, -4, 10), (-10, 0, 0), [((-8, -4, 0), (16, 9, 6), "shell")])
bone("tail2", "tail1", (0, 0, 6), (-22, 0, 0), [((-6, -3, 0), (12, 7, 5), "shell")])
bone("tail3", "tail2", (0, 0, 5), (-30, 0, 0), [((-5, -2, 0), (10, 4, 4), "shell_dark")])
# head: blunt, with mouth plates, mandibles, eyestalks and long antennae
bone("head", "body", (0, 0, -10), boxes=[((-6, -4, -6), (12, 7, 6), "head"), ((-4, 1, -7), (8, 3, 1), "mouth")])
for side, s in (("left", -1), ("right", 1)):
    bone(f"mandible_{side}", "head", (2 * s, 3, -6), boxes=[((-1, 0, -2), (2, 3, 2), "claw_tip")])
    bone(f"eyestalk_{side}", "head", (3 * s, -4, -4), (0, 0, 15 * s),
         [((-0.5, -5, -0.5), (1, 5, 1), "stalk"), ((-1, -7, -1), (2, 2, 2), "eye")])
    bone(f"antenna_{side}", "head", (2 * s, -1, -6), (-25, -25 * s, 0), [((-0.5, -0.5, -16), (1, 1, 16), "antenna")])
    # claw arm: upper arm, forearm, a fixed upper jaw and a moving lower jaw
    # held low and forward, the forearms turned in so the pincers cross in front of the head like a crab's
    bone(f"arm_{side}", "body", (8 * s, 2, -9), (28, -32 * s, 0), [((-2, -2, -8), (4, 4, 8), "leg")])
    bone(f"forearm_{side}", f"arm_{side}", (0, 0, -8), (-30, 55 * s, 0), [((-2.5, -2.5, -6), (5, 5, 6), "claw")])
    bone(f"pincer_{side}", f"forearm_{side}", (0, -1, -6), (8, 0, 0), [((-3, -2.5, -9), (6, 3, 9), "claw")])
    bone(f"jaw_{side}", f"pincer_{side}", (0, 0.5, -1), boxes=[((-2.5, 0, -7), (5, 2, 7), "claw_tip")])
    # three walking legs a side: out and down from under the skirt, then straight to the ground
    for i, z in enumerate((-5, 1, 7)):
        yaw = (-20, 0, 20)[i] * (-s)            # front legs forward, back legs back
        upper = ((-9, -1, -1), (9, 2, 2), "leg") if s < 0 else ((0, -1, -1), (9, 2, 2), "leg")
        bone(f"leg_{side}_{i}", "body", (10 * s, 3, z), (0, yaw, 35 * s), [upper])
        bone(f"shin_{side}_{i}", f"leg_{side}_{i}", (9 * s, 0, 0), (0, 0, -25 * s),
             [((-1, 0, -1), (2, 6, 2), "leg"), ((-0.5, 6, -0.5), (1, 1, 1), "claw_tip")])


def pack_uvs():
    """Shelf-pack every box's unwrap ((2d + 2w) x (d + h), Minecraft's box UV) into the texture."""
    boxes = [b for bn in BONES for b in bn["boxes"]]
    for b in boxes:
        w, h, d = (math.ceil(v) for v in b["size"])
        b["_wh"] = (2 * d + 2 * w, d + h)
    order = sorted(boxes, key=lambda b: -b["_wh"][1])
    x = y = shelf = 0
    for b in order:
        bw, bh = b["_wh"]
        if x + bw > TEX_W:
            x, y, shelf = 0, y + shelf, 0
        if y + bh > TEX_H:
            raise SystemExit("chull texture too small for its boxes")
        b["uv"] = [x, y]
        x += bw
        shelf = max(shelf, bh)


# ---------------------------------------------------------------- the skin
PAL = {  # role: (top, sides, bottom) base colours
    "shell": ((94, 78, 70), (82, 66, 60), (60, 48, 44)),
    "shell_top": ((108, 90, 80), (90, 74, 66), (70, 56, 50)),
    "shell_dark": ((74, 60, 56), (66, 52, 48), (52, 42, 38)),
    "skirt": ((80, 64, 58), (72, 58, 52), (58, 46, 42)),
    "ridge": ((132, 110, 92), (112, 92, 78), (90, 74, 64)),
    "belly": ((176, 158, 132), (160, 142, 118), (184, 166, 140)),
    "head": ((100, 82, 72), (92, 76, 66), (150, 132, 110)),
    "mouth": ((140, 118, 96), (126, 104, 86), (110, 92, 76)),
    "leg": ((86, 70, 64), (76, 62, 56), (120, 104, 88)),
    "claw": ((112, 88, 76), (98, 76, 66), (150, 128, 104)),
    "claw_tip": ((44, 36, 34), (40, 32, 30), (36, 30, 28)),
    "stalk": ((150, 130, 108), (140, 120, 100), (130, 110, 92)),
    "eye": ((20, 18, 22), (20, 18, 22), (20, 18, 22)),
    "antenna": ((176, 156, 120), (160, 140, 108), (150, 130, 100)),
}


def paint(img, rng):
    px = img.load()
    for bn in BONES:
        for b in bn["boxes"]:
            w, h, d = (math.ceil(v) for v in b["size"])
            u, v = b["uv"]
            top, side, bottom = PAL[b["role"]]
            faces = {"top": (u + d, v, w, d, top), "bottom": (u + d + w, v, w, d, bottom),
                     "west": (u, v + d, d, h, side), "north": (u + d, v + d, w, h, side),
                     "east": (u + d + w, v + d, d, h, side), "south": (u + 2 * d + w, v + d, w, h, side)}
            for face, (fx, fy, fw, fh, base) in faces.items():
                for j in range(fh):
                    for i in range(fw):
                        c = np.array(base, float)
                        c *= 0.9 + 0.2 * rng.random()                        # mottling
                        if b["role"].startswith("shell") or b["role"] in ("skirt", "head"):
                            if face != "top" and fh > 2:
                                c *= 1.08 - 0.3 * j / max(fh - 1, 1)          # darker toward the ground
                            if face == "top" and (i % 5 == 0 or j % 6 == 0):
                                c *= 0.78                                     # plate seams
                            if rng.random() < 0.05:
                                c = c * 0.5 + np.array([150, 134, 112]) * 0.5  # crusted crem flecks
                        if b["role"] in ("leg", "claw") and face != "top" and fh > 3 and j == 0:
                            c *= 1.25                                         # lit edge of each segment
                        if b["role"] == "eye" and i == 0 and j == 0:
                            c = np.array([235, 235, 225])                     # glint
                        px[fx + i, fy + j] = tuple(int(np.clip(x, 0, 255)) for x in c) + (255,)


# ---------------------------------------------------------------- sounds
RATE = 22050


def _env(n, attack, release):
    e = np.ones(n)
    a, r = max(1, int(attack * RATE)), max(1, int(release * RATE))
    e[:a] = np.linspace(0, 1, a)
    e[-r:] *= np.linspace(1, 0, r)
    return e


def thrum(rng, dur=1.3, f0=58.0):
    """The chull's call: a low, rough, pulsing thrum with a breathy overtone."""
    t = np.arange(int(dur * RATE)) / RATE
    f = f0 * (1 + 0.06 * np.sin(2 * math.pi * 0.7 * t)) * (1 + 0.15 * (rng.random() - 0.5))
    ph = 2 * math.pi * np.cumsum(f) / RATE
    tone = np.sin(ph) + 0.6 * np.sin(2 * ph + 0.3) + 0.35 * np.sin(3 * ph) + 0.2 * np.sign(np.sin(ph)) * 0.5
    pulses = 0.55 + 0.45 * np.clip(np.sin(2 * math.pi * rng.uniform(5, 7) * t), 0, 1) ** 2
    breath = np.convolve(rng.normal(0, 1, t.size), np.ones(40) / 40, "same") * 0.25
    return (tone * pulses + breath) * _env(t.size, 0.15, 0.4)


def clicks(rng, n=3, gap=0.09, sharp=1.0):
    """Chitin on chitin: short bright clicks."""
    out = np.zeros(int((n * gap + 0.12) * RATE))
    for k in range(n):
        at = int((k * gap + rng.uniform(0, 0.02)) * RATE)
        m = int(0.025 * RATE)
        burst = rng.normal(0, 1, m) * np.exp(-np.arange(m) / (m / 6)) * sharp
        burst = burst - np.convolve(burst, np.ones(4) / 4, "same")     # keep the bright part
        tick = np.sin(2 * math.pi * rng.uniform(1800, 2600) * np.arange(m) / RATE) * np.exp(-np.arange(m) / (m / 4))
        out[at:at + m] += burst * 0.8 + tick * 0.5
    return out


def crunch(rng, dur=0.35):
    t = np.arange(int(dur * RATE)) / RATE
    noise = rng.normal(0, 1, t.size) * np.exp(-t * 14)
    grunt = np.sin(2 * math.pi * np.cumsum(140 - 220 * t) / RATE) * np.exp(-t * 6) * 0.8
    return noise * 0.7 + grunt


def mix(*parts):
    n = max(p.size for p in parts)
    out = np.zeros(n)
    for p in parts:
        out[:p.size] += p
    return out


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


def sounds(rng):
    return {
        "ambient": [mix(thrum(rng, 1.3, 56), clicks(rng, 2, 0.5, 0.5)) for _ in range(3)],
        "clack": [clicks(rng, 3, 0.08, 1.3) for _ in range(2)],
        "hurt": [mix(crunch(rng), clicks(rng, 1, 0.1, 1.0)) for _ in range(2)],
        "death": [mix(thrum(rng, 2.2, 44) * np.linspace(1, 0.2, int(2.2 * RATE)),
                      np.pad(clicks(rng, 5, 0.12, 1.0), (int(0.6 * RATE), 0)))],
        "step": [clicks(rng, 1, 0.05, 0.6) * 0.6 for _ in range(3)],
    }


SUBTITLES = {"ambient": "Chull thrums", "clack": "Chull clacks", "hurt": "Chull hurts", "death": "Chull dies",
             "step": "Chull walks"}


# ---------------------------------------------------------------- the rig, for chulls over two blocks tall
def _rot(deg):
    """Minecraft's part rotation (z, then y, then x: R = Rz Ry Rx), degrees."""
    x, y, z = (math.radians(v) for v in deg)
    rx = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
    ry = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
    rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
    return rz @ ry @ rx


def _rest():
    """Each bone's rest transform (rotation, position) in model pixels, from the root down."""
    out = {}
    for b in BONES:
        r = _rot(b["rotation"])
        if b["parent"] is None:
            out[b["name"]] = (r, np.array(b["pivot"], float))
        else:
            pr, pp = out[b["parent"]]
            out[b["name"]] = (pr @ r, pp + pr @ np.array(b["pivot"], float))
    return out


def rig_json():
    """The same bones as a rig ({@code data/stormlight_archive/rig/chull.json}, the API's RigDef): absolute pivots,
    the legs for IK with their rest foot tips, a tripod gait, springy tail and antennae, part hitboxes, the clack."""
    rest = _rest()
    absolute = {}
    for b in BONES:                       # Blockbench pivots: the sum of offsets, unrotated
        absolute[b["name"]] = (np.array(b["pivot"], float) if b["parent"] is None
                               else absolute[b["parent"]] + np.array(b["pivot"], float))
    bones = {}
    for b in BONES:
        bones[b["name"]] = {**({"parent": b["parent"]} if b["parent"] else {}),
                            "pivot": [round(float(v), 3) for v in absolute[b["name"]]],
                            "rotation": b["rotation"],
                            "cubes": [{"uv": x["uv"], "origin": x["origin"], "size": x["size"]} for x in b["boxes"]]}
    legs = []
    for side in ("left", "right"):
        for i in range(3):
            r, p = rest[f"shin_{side}_{i}"]
            tip = p + r @ np.array([0, 7, 0], float)
            group = 0 if (side == "left") == (i % 2 == 0) else 1      # tripods: L0 R1 L2 / R0 L1 R2
            legs.append({"upper": f"leg_{side}_{i}", "lower": f"shin_{side}_{i}",
                         "foot": [round(float(tip[0]), 2), 24.0, round(float(tip[2]), 2)], "group": group,
                         "spread": 1.15})
    clack = {"ticks": 18, "lock": False, "keys": [
        {"t": 0, "pose": {}},
        {"t": 3, "pose": {"arm_left": [-25, 0, 0], "arm_right": [-25, 0, 0], "jaw_left": [45, 0, 0], "jaw_right": [45, 0, 0]}},
        {"t": 5, "pose": {"arm_left": [-25, 0, 0], "arm_right": [-25, 0, 0]}},
        {"t": 7, "pose": {"arm_left": [-25, 0, 0], "arm_right": [-25, 0, 0], "jaw_left": [45, 0, 0], "jaw_right": [45, 0, 0]}},
        {"t": 9, "pose": {"arm_left": [-25, 0, 0], "arm_right": [-25, 0, 0]}},
        {"t": 11, "pose": {"arm_left": [-25, 0, 0], "arm_right": [-25, 0, 0], "jaw_left": [45, 0, 0], "jaw_right": [45, 0, 0]}},
        {"t": 13, "pose": {"arm_left": [-25, 0, 0], "arm_right": [-25, 0, 0]}},
        {"t": 18, "pose": {}}]}
    return {
        "_comment": "Written by stormlight_archive/tools/chull.py: the chull's rig, used once a chull is over two blocks tall.",
        "texture": [TEX_W, TEX_H], "scale": 1.0, "bones": bones, "body": "body", "look": "head", "legs": legs,
        "gait": {"step_distance": 0.45, "step_ticks": 6, "step_height": 0.18, "lead": 3, "reach_up": 0.7,
                 "reach_down": 1.2, "max_tilt": 18, "body_spring": 0.28, "heavy": 0.35, "stomp": 0, "overlap": 0.6},
        "sways": [{"bone": "mandible_left", "axis": "y", "amount": 8, "speed": 0.5},
                  {"bone": "mandible_right", "axis": "y", "amount": -8, "speed": 0.5},
                  {"bone": "jaw_left", "axis": "x", "amount": 6, "speed": 0.07, "phase": 0},
                  {"bone": "jaw_right", "axis": "x", "amount": 6, "speed": 0.07, "phase": 2},
                  {"bone": "eyestalk_left", "axis": "z", "amount": 6, "speed": 0.06},
                  {"bone": "eyestalk_right", "axis": "z", "amount": 6, "speed": 0.06, "phase": 2.3},
                  {"bone": "body", "axis": "x", "amount": 1, "speed": 0.08, "walk": 0}],
        "chains": [{"bones": ["tail1", "tail2", "tail3"], "drag": 0.5, "stiffness": 0.12, "droop": 2,
                    "wobble": 0.55, "bounce": 4},
                   {"bones": ["antenna_left"], "drag": 0.9, "stiffness": 0.1, "wobble": 0.9, "bounce": 8},
                   {"bones": ["antenna_right"], "drag": 0.9, "stiffness": 0.1, "wobble": 0.9, "bounce": 8},
                   {"bones": ["arm_left", "forearm_left"], "drag": 0.3, "stiffness": 0.2, "wobble": 0.4, "bounce": 2},
                   {"bones": ["arm_right", "forearm_right"], "drag": 0.3, "stiffness": 0.2, "wobble": 0.4, "bounce": 2}],
        "parts": [{"name": "shell", "bone": "body", "center": [0, 6, 0], "width": 1.3, "height": 0.9, "solid": True},
                  {"name": "head", "bone": "head", "center": [0, 9, -13], "width": 0.7, "height": 0.6, "damage": 1.2},
                  {"name": "claw_left", "bone": "pincer_left", "center": [-9, 12, -24], "width": 0.5, "height": 0.4,
                   "damage": 0.6},
                  {"name": "claw_right", "bone": "pincer_right", "center": [9, 12, -24], "width": 0.5, "height": 0.4,
                   "damage": 0.6},
                  {"name": "tail", "bone": "tail2", "center": [0, 9, 14], "width": 0.8, "height": 0.5}],
        "actions": {"clack": clack}}


def export(res):
    rng = np.random.default_rng(1847)
    assets = os.path.join(res, "assets", NS)
    pack_uvs()
    os.makedirs(os.path.join(assets, "models", "entity"), exist_ok=True)
    rig = {"_comment": "Written by stormlight_archive/tools/chull.py. Model pixels, y down, -z forward.",
           "texture": [TEX_W, TEX_H],
           "bones": [{"name": b["name"], "parent": b["parent"], "pivot": b["pivot"], "rotation": b["rotation"],
                      "boxes": [{"origin": x["origin"], "size": x["size"], "uv": x["uv"]} for x in b["boxes"]]}
                     for b in BONES]}
    with open(os.path.join(assets, "models", "entity", "chull.json"), "w") as f:
        json.dump(rig, f, indent=1)
    os.makedirs(os.path.join(res, "data", NS, "rig"), exist_ok=True)
    with open(os.path.join(res, "data", NS, "rig", "chull.json"), "w") as f:
        json.dump(rig_json(), f, indent=1)
    img = Image.new("RGBA", (TEX_W, TEX_H), (0, 0, 0, 0))
    paint(img, rng)
    os.makedirs(os.path.join(assets, "textures", "entity"), exist_ok=True)
    img.save(os.path.join(assets, "textures", "entity", "chull.png"))
    sdir = os.path.join(assets, "sounds", "entity", "chull")
    os.makedirs(sdir, exist_ok=True)
    entries, lang = {}, {}
    for kind, sigs in sounds(rng).items():
        names = []
        for i, sig in enumerate(sigs):
            write_ogg(sig, os.path.join(sdir, f"{kind}{i + 1}.ogg"))
            names.append(f"{NS}:entity/chull/{kind}{i + 1}")
        key = f"entity.chull.{kind}"
        entries[key] = {"subtitle": f"subtitles.{NS}.{key}", "sounds": names}
        lang[f"subtitles.{NS}.{key}"] = SUBTITLES[kind]
    return entries, lang


if __name__ == "__main__":
    e, l = export(sys.argv[1])
    print(len(e), "sounds")
