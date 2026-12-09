"""
The Create style's console body (docs/plans/console-redesign.md; 2026-12-08: "Bigger console, about 3.6 blocks"):
a hexagon 3.6 blocks across its flats, sloped andesite panels with brass seams, a brass rim lip for the rim controls,
an andesite pedestal with brass shafts and cogs, and a glass rotor column in a brass collar. Our own shapes in the
spirit of the Create mod; nothing copied from its jar.

The ceiling rings, arches and monitor are the console room's, copied from console/capaldi.json (tools/capaldi.py).

Writes:
  assets/tardis_rb/console/create.json                 the body (ConsoleModel format: parts, panels, monitor)
  assets/tardis_rb/textures/entity/console/create.png  its texture (+ create_glow.png)

Run from the repo root: python3 tardis/tools/create_console.py
"""
import json
import math
import os
import random

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "tardis_rb")
TEX_DIR = os.path.join(ASSETS, "textures", "entity", "console")

PIVOT = (0.5, 0.0, 0.25)   # the rotor axis from the console block's corner (as the Capaldi model)
OUTER = 1.8                # the panels' outer edge from the axis (apothem): 3.6 blocks across the flats
INNER = 0.55               # where the panels meet the rotor collar
# 2026-12-08: low and shallow so a 1.5-block hobbit still sees the far edge of every panel (eye about 1.3) and a
# 3-block player looks down on it: rim lip 0.72 up, panels 15 degrees, their inner edge at about 1.05
SLOPE = 15.0
EDGE_Y = 0.72              # the top of the rim lip
TOP_Y = EDGE_Y + (OUTER - INNER) * math.tan(math.radians(SLOPE))
MONITOR = {"tilt": 68.4, "lift": 0.62, "inward": 0.1}

# texture: 4 x 4 tiles of 16 px on 64 x 64
T = 16
TILES = {"andesite": 0, "andesite_dark": 1, "panel": 2, "brass": 3, "brass_dark": 4, "copper": 5, "glass": 6,
         "core": 7, "spruce": 8}


def tile_uv(name):
    i = TILES[name]
    u, v = (i % 4) * T, (i // 4) * T
    return [(u + 0.5) / 64, (v + 0.5) / 64, (u + T - 0.5) / 64, (v + T - 0.5) / 64]


def texture(glow):
    rnd = random.Random(7)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    def fill(name, base, noise=10, rivets=False, frame=None):
        i = TILES[name]
        ox, oy = (i % 4) * T, (i // 4) * T
        for y in range(T):
            for x in range(T):
                n = rnd.randint(-noise, noise)
                c = [max(0, min(255, ch + n)) for ch in base]
                if frame and (x in (0, T - 1) or y in (0, T - 1)):
                    c = list(frame)
                if rivets and (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
                    c = [min(255, ch + 50) for ch in base]
                px[ox + x, oy + y] = (*c, 255)

    if not glow:
        fill("andesite", (132, 134, 128), 9)
        fill("andesite_dark", (88, 90, 86), 7)
        fill("panel", (150, 152, 144), 6, rivets=True, frame=(112, 114, 108))
        fill("brass", (204, 160, 72), 8)
        fill("brass_dark", (140, 100, 40), 6)
        fill("copper", (190, 104, 66), 8)
        fill("spruce", (110, 76, 46), 6)
    fill("glass", (170, 220, 240) if not glow else (150, 220, 255), 4, frame=(204, 160, 72) if not glow else None)
    fill("core", (255, 196, 96), 12)
    if glow:  # only the glowing tiles stay in the glow texture
        i = TILES["glass"]
        for y in range(T):
            for x in range(T):
                r, g, b, a = px[(i % 4) * T + x, (i // 4) * T + y]
                px[(i % 4) * T + x, (i // 4) * T + y] = (r, g, b, 60)
    return img


def quad(pts, name):
    """A quad (4 points in blocks, counter-clockwise seen from outside) with the tile's UVs."""
    u1, v1, u2, v2 = tile_uv(name)
    uv = [(u1, v1), (u1, v2), (u2, v2), (u2, v1)]
    a, b, c = pts[0], pts[1], pts[3]
    e1 = [b[i] - a[i] for i in range(3)]
    e2 = [c[i] - a[i] for i in range(3)]
    n = [e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0]]
    ln = math.sqrt(sum(x * x for x in n)) or 1
    return {"v": [[round(p[0], 5), round(p[1], 5), round(p[2], 5), round(uv[i][0], 5), round(uv[i][1], 5)]
                  for i, p in enumerate(pts)], "n": [round(x / ln, 4) for x in n]}


def corner(apothem, k, y):
    """Corner k (0-5) of a hexagon whose flats face the panels (panel k faces 90 - 60k degrees)."""
    a = math.radians(90 - 60 * k - 30)
    r = apothem / math.cos(math.radians(30))
    return (PIVOT[0] + r * math.cos(a), y, PIVOT[2] + r * math.sin(a))


def frustum(a0, y0, a1, y1, name, caps=False):
    """The six sides of a hexagonal frustum from apothem a0 at y0 to a1 at y1 (and its top and bottom if caps)."""
    out = []
    for k in range(6):
        p = [corner(a0, k + 1, y0), corner(a0, k, y0), corner(a1, k, y1), corner(a1, k + 1, y1)]
        out.append(quad(p, name))
    if caps:
        for y, a, up in ((y1, a1, True), (y0, a0, False)):
            c = (PIVOT[0], y, PIVOT[2])
            for k in range(6):
                p = [c, corner(a, k, y), corner(a, k + 1, y), c] if up else [c, corner(a, k + 1, y), corner(a, k, y), c]
                out.append(quad(p, name))
    return out


def box(lo, hi, name):
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    faces = [
        [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)],
        [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)],
        [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
        [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)],
        [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)],
        [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)],
    ]
    return [quad(f, name) for f in faces]


def body():
    q = []
    q += frustum(1.0, 0.0, 1.0, 0.1, "brass_dark", caps=True)            # foot ring
    q += frustum(0.78, 0.1, 0.78, 0.38, "andesite_dark")                 # pedestal
    q += frustum(0.78, 0.38, OUTER - 0.05, EDGE_Y - 0.14, "andesite")    # underside, flaring to the rim
    q += frustum(OUTER, EDGE_Y - 0.14, OUTER, EDGE_Y, "brass")           # the rim lip
    # the six sloped panels, each its own quad (andesite plates with rivets)
    for k in range(6):
        p = [corner(OUTER, k + 1, EDGE_Y), corner(OUTER, k, EDGE_Y), corner(INNER, k, TOP_Y),
             corner(INNER, k + 1, TOP_Y)]
        q.append(quad(p, "panel"))
        # a brass seam along the edge between two panels: a thin raised strip
        c0, c1 = corner(OUTER, k, EDGE_Y), corner(INNER, k, TOP_Y)
        a = math.radians(90 - 60 * k - 30)
        t = (-math.sin(a) * 0.035, 0, math.cos(a) * 0.035)
        lift = 0.03
        q.append(quad([(c0[0] - t[0], c0[1] + lift, c0[2] - t[2]), (c0[0] + t[0], c0[1] + lift, c0[2] + t[2]),
                       (c1[0] + t[0], c1[1] + lift, c1[2] + t[2]), (c1[0] - t[0], c1[1] + lift, c1[2] - t[2])],
                      "brass"))
    q += frustum(INNER, TOP_Y - 0.02, INNER, TOP_Y + 0.16, "brass", caps=True)  # rotor collar
    # brass shafts up the pedestal's corners and a cog on every other face
    for k in range(6):
        x, _, z = corner(0.8, k, 0)
        q += box((x - 0.05, 0.1, z - 0.05), (x + 0.05, 0.44, z + 0.05), "brass")
        if k % 2 == 0:
            a = math.radians(90 - 60 * k)
            cx, cz = PIVOT[0] + math.cos(a) * 0.8, PIVOT[2] + math.sin(a) * 0.8
            q += box((cx - 0.15, 0.13, cz - 0.15), (cx + 0.15, 0.37, cz + 0.15), "andesite")
            q += box((cx - 0.06, 0.2, cz - 0.06), (cx + 0.06, 0.3, cz + 0.06), "brass")
    return q


def rotor():
    glass = frustum(0.42, TOP_Y + 0.16, 0.42, 3.2, "glass")
    column = frustum(0.16, TOP_Y, 0.16, 2.7, "core", caps=True)
    caps = frustum(0.5, 3.2, 0.5, 3.36, "brass", caps=True)
    return glass, column + caps


def panels():
    out = []
    s, c = math.sin(math.radians(SLOPE)), math.cos(math.radians(SLOPE))
    for k in range(6):
        a = math.radians(90 - 60 * k)
        o = (math.cos(a), 0.0, math.sin(a))
        out.append({
            "origin": [round(PIVOT[0] + o[0] * OUTER, 5), EDGE_Y, round(PIVOT[2] + o[2] * OUTER, 5)],
            "right": [round(math.sin(a), 5), 0.0, round(-math.cos(a), 5)],
            "normal": [round(o[0] * s, 5), round(c, 5), round(o[2] * s, 5)],
            "down": [round(o[0] * c, 5), round(-s, 5), round(o[2] * c, 5)],
        })
    return out


def main():
    capaldi = json.load(open(os.path.join(ASSETS, "console", "capaldi.json")))
    glass, column = rotor()
    parts = {"body": body(), "rotor_glass": glass, "rotor_column": column}
    for keep in ("rotor_spinners", "rotor_spinner_mid", "arches", "ctl_screen_1"):
        parts[keep] = capaldi["parts"][keep]
    out = {"_comment": "Made by tardis/tools/create_console.py; edit the script, not this file.",
           "pivot": list(PIVOT), "body_texture": "tardis_rb:textures/entity/console/create.png",
           "own_rotor": True, "parts": parts, "controls": capaldi["controls"], "panels": panels(),
           "monitor": MONITOR, "outer": OUTER, "depth": round((OUTER - INNER) / math.cos(math.radians(SLOPE)), 4)}
    with open(os.path.join(ASSETS, "console", "create.json"), "w") as f:
        json.dump(out, f, separators=(",", ":"))
    os.makedirs(TEX_DIR, exist_ok=True)
    texture(False).save(os.path.join(TEX_DIR, "create.png"))
    texture(True).save(os.path.join(TEX_DIR, "create_glow.png"))
    print(f"create console: {len(parts['body'])} body quads, panels {out['depth']} deep, top at y {TOP_Y:.3f}")


if __name__ == "__main__":
    main()
