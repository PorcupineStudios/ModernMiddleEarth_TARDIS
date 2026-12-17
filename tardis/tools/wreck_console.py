"""
The dead TARDIS's console (Kayla, 2026-12-09, docs/plans/dead-tardis.md): "The Tardis console will be gutted and be
basically just the structural-wireframe with ruined controls and most of the console being gaps of air."

The Create console's frame (create_console: the same hexagon, 3.6 blocks across, the same panel frames, so every
control socket sits where it will be once repaired) with nothing but its structure left, in plain grey iron:
  - six struts from the floor to the rim, a base ring, two of them bent;
  - the rim's six beams, one snapped and hanging;
  - the six seam ribs from the rim up to the tube's socket ring, one broken off short;
  - two scraps of panel plate still bolted on; everything else between the ribs is air;
  - the tube's socket with a ring of shattered glass stumps, no filament;
  - cables hanging slack from the rim into the gaps.
Big shapes only. Every control kind is a snapped stub on its socket (style "wreck": console/style/wreck.json).

Writes assets/tardis_rb/console/wreck.json, console/style/wreck.json, console/controls/wreck/stub.json and
textures/entity/console/wreck.png, textures/entity/controls/wreck.png.

Run from the repo root: python3 tardis/tools/wreck_console.py
"""
import json
import math
import os
import random

from PIL import Image

import create_console as cc

ASSETS = cc.ASSETS
NS = "tardis_rb"
P = cc.PIVOT
TILES = ["iron", "iron_dark", "rust", "glass", "cable", "slate", "steel", "edge"]
T = 16


def tile_uv(name):
    i = TILES.index(name)
    u, v = (i % 4) * T, (i // 4) * T
    return [(u + 0.5) / 64, (v + 0.5) / 64, (u + T - 0.5) / 64, (v + T - 0.5) / 64]


cc.tile_uv = tile_uv   # the shared geometry helpers draw with this texture's tiles


def texture():
    rnd = random.Random(11)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    def fill(name, base, noise, a=255):
        i = TILES.index(name)
        ox, oy = (i % 4) * T, (i // 4) * T
        for y in range(T):
            for x in range(T):
                px[ox + x, oy + y] = tuple([max(0, min(255, c + rnd.randint(-noise, noise))) for c in base] + [a])
    fill("iron", (150, 156, 166), 8)        # the plain grey with a blue cast (reference picture 2)
    fill("iron_dark", (92, 98, 110), 7)
    fill("rust", (112, 96, 88), 9)
    fill("glass", (210, 228, 240), 6, 70)
    fill("cable", (40, 40, 44), 5)
    fill("slate", (66, 70, 78), 5)
    fill("steel", (176, 182, 190), 5)
    fill("edge", (120, 126, 136), 10)
    return img


def beam(a, b, w, name):
    """A square beam from a to b, w thick."""
    d = cc.sub(b, a)
    length = math.sqrt(cc.dot(d, d))
    n = cc.norm(d)
    side = cc.norm(cc.cross(n, [0, 1, 0])) if abs(n[1]) < 0.95 else [1, 0, 0]
    up = cc.cross(side, n)
    c = [(a[i] + b[i]) / 2 for i in range(3)]
    return cc.cuboid(c, side, up, n, w / 2, w / 2, length / 2, name)


def lerp(a, b, t):
    return [a[i] + (b[i] - a[i]) * t for i in range(3)]


def body():
    q = []
    y0 = 0.02
    rim_y = cc.EDGE_Y - 0.06
    top_y = cc.TOP_Y
    outer = [cc.corner(cc.OUTER, k, rim_y) for k in range(6)]
    base = [cc.corner(cc.OUTER * 0.55, k, y0) for k in range(6)]
    inner = [cc.corner(cc.INNER, k, top_y) for k in range(6)]
    # the struts from the base ring up to the rim's corners: two bent at the knee
    for k in range(6):
        if k in (1, 4):
            knee = lerp(base[k], outer[k], 0.55)
            knee = [knee[0] + (0.12 if k == 1 else -0.1), knee[1] - 0.05, knee[2] + 0.06]
            q += beam(base[k], knee, 0.09, "iron_dark") + beam(knee, outer[k], 0.09, "iron_dark")
        else:
            q += beam(base[k], outer[k], 0.09, "iron_dark")
        q += beam(base[k], base[(k + 1) % 6], 0.08, "iron_dark")
    # the rim: beam 2 snapped in the middle, its two halves hanging
    for k in range(6):
        a, b = outer[k], outer[(k + 1) % 6]
        if k == 2:
            m1, m2 = lerp(a, b, 0.42), lerp(a, b, 0.58)
            q += beam(a, [m1[0], m1[1] - 0.22, m1[2]], 0.1, "iron")
            q += beam(b, [m2[0], m2[1] - 0.35, m2[2]], 0.1, "iron")
        else:
            q += beam(a, b, 0.1, "iron")
    # the seam ribs up the slope to the socket ring: rib 5 broken off short
    for k in range(6):
        end = inner[k] if k != 5 else lerp(outer[k], inner[k], 0.4)
        q += beam(outer[k], end, 0.07, "steel")
    for k in range(6):
        q += beam(inner[k], inner[(k + 1) % 6], 0.07, "steel")
    # two scraps of panel plate left: a ragged triangle on panels 0 and 3
    fr = cc.frames()
    for k, (u0, u1, v1) in ((0, (-0.55, 0.3, 0.55)), (3, (-0.2, 0.5, 0.42))):
        f = fr[k]
        pts = [cc.on_panel(f, u0[0] if False else u0, 0.03, 0.01), cc.on_panel(f, u1, 0.03, 0.01),
               cc.on_panel(f, (u0 + u1) / 2 + 0.1, v1, 0.01), cc.on_panel(f, (u0 + u1) / 2 - 0.05, v1 * 0.8, 0.01)]
        centre = cc.add(pts[0], f["normal"], -1)
        q.append(cc.quad(pts, "slate", centre))
        q.append(cc.quad(list(reversed(pts)), "slate", cc.add(pts[0], f["normal"], 1)))
    # the tube's socket, and the cables hanging slack from the rim into the gaps
    q += cc.frustum(cc.INNER * 0.9, top_y - 0.1, cc.INNER * 0.75, top_y + 0.12, "iron_dark", caps=True)
    rnd = random.Random(5)
    for k in (0, 2, 3, 5):
        a = lerp(outer[k], outer[(k + 1) % 6], 0.3 + 0.4 * rnd.random())
        b = lerp(inner[k], inner[(k + 1) % 6], 0.5)
        sag = [lerp(a, b, t) for t in (0.0, 0.33, 0.66, 1.0)]
        for i, p in enumerate(sag):
            p[1] -= math.sin(math.pi * i / 3) * 0.45
        for i in range(3):
            q += beam(sag[i], sag[i + 1], 0.035, "cable")
    return q


def glass():
    """Shattered stumps of the tube's glass round its socket."""
    out = []
    rnd = random.Random(9)
    y = cc.TOP_Y + 0.12
    for i in range(9):
        a = 2 * math.pi * i / 9
        r = cc.INNER * 0.62
        c = [P[0] + r * math.cos(a), y, P[2] + r * math.sin(a)]
        h = rnd.choice((0.12, 0.2, 0.32, 0.45))
        t, n = [-math.sin(a), 0, math.cos(a)], [math.cos(a), 0, math.sin(a)]
        out += cc.cuboid([c[0], y + h / 2, c[2]], t, n, [0, 1, 0], 0.09, 0.015, h / 2, "glass")
    return out


def stub():
    """A ruined control: a scorched plinth and a snapped stub, sized to sit in any socket."""
    def q(lo, hi):
        c = [(lo[i] + hi[i]) / 2 for i in range(3)]
        quads = cc.cuboid(c, [1, 0, 0], [0, 0, 1], [0, 1, 0], (hi[0] - lo[0]) / 2, (hi[2] - lo[2]) / 2,
                          (hi[1] - lo[1]) / 2, "slate")
        for x in quads:                     # the stub's own 16 x 16 texture: whole-tile UVs
            for i, v in enumerate(x["v"]):
                v[3], v[4] = [(0.03, 0.03), (0.03, 0.97), (0.97, 0.97), (0.97, 0.03)][i]
        return quads
    quads = q((-0.12, 0.0, -0.12), (0.12, 0.05, 0.12)) + q((-0.03, 0.05, -0.04), (0.03, 0.16, 0.02))
    return {"_comment": "Made by tardis/tools/wreck_console.py; edit the script, not this file.",
            "name": "Ruined control", "texture": f"{NS}:textures/entity/controls/wreck.png",
            "glow_texture": f"{NS}:textures/entity/controls/wreck.png", "size": [0.24, 0.16, 0.24],
            "parts": {"base": {"pivot": [0.0, 0.0, 0.0], "quads": quads}}, "actions": {}}


def main():
    create = json.load(open(os.path.join(ASSETS, "console", "create.json")))
    parts = {"body": body(), "rotor_glass": glass()}
    out = {"_comment": "Made by tardis/tools/wreck_console.py; edit the script, not this file.",
           "pivot": list(P), "body_texture": f"{NS}:textures/entity/console/wreck.png", "own_rotor": True,
           "rotor_bob": 0.0, "drive": {"idle": 0.0, "flight": 0.0}, "glow": {"idle": 0.0, "flight": 0.0},
           "machines": [], "emissive": [], "parts": parts, "controls": create["controls"], "panels": create["panels"],
           "monitor": create["monitor"], "outer": create["outer"], "depth": create["depth"]}
    with open(os.path.join(ASSETS, "console", "wreck.json"), "w") as f:
        json.dump(out, f, separators=(",", ":"))
    style = json.load(open(os.path.join(ASSETS, "console", "style", "create.json")))
    wreck = {"_comment": "Made by tardis/tools/wreck_console.py. The dead TARDIS: every control a snapped stub.",
             "name": "Wreck", "body": "wreck", "texture": f"{NS}:textures/entity/controls/wreck.png",
             "glow_texture": f"{NS}:textures/entity/controls/wreck.png",
             "kinds": {k: "wreck/stub" for k in style["kinds"]}}
    with open(os.path.join(ASSETS, "console", "style", "wreck.json"), "w") as f:
        json.dump(wreck, f, indent=2)
        f.write("\n")
    os.makedirs(os.path.join(ASSETS, "console", "controls", "wreck"), exist_ok=True)
    with open(os.path.join(ASSETS, "console", "controls", "wreck", "stub.json"), "w") as f:
        json.dump(stub(), f, separators=(",", ":"))
    texture().save(os.path.join(cc.TEX_DIR, "wreck.png"))
    rnd = random.Random(3)
    ctl = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            g = 70 + rnd.randint(-10, 10) - (20 if (x + y) % 7 == 0 else 0)
            ctl.putpixel((x, y), (g, g + 2, g + 8, 255))
    ctl.save(os.path.join(ASSETS, "textures", "entity", "controls", "wreck.png"))
    print(f"wreck console: {len(parts['body'])} body quads, {len(parts['rotor_glass'])} glass quads")


if __name__ == "__main__":
    main()
    import zfight  # no clipping faces in anything written (2026-12-10)
    zfight.fix_all()
