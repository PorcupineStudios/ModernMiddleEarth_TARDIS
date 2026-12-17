"""
The Create style's console body (docs/plans/console-redesign.md; 2026-12-08: "Bigger console, about 3.6 blocks"):
a hexagon 3.6 blocks across its flats with sloped andesite panels. Our own shapes in the spirit of the Create mod;
nothing copied from its jar.

2026-12-09 (Kayla: "plan it around some exposed steam-punk machinery since this is the Create Tardis. also make the
middle console a vacuum tube. make everything shader compatible"; and docs/plans/console-feel.md):
  - The centre column is a huge VACUUM TUBE: a bakelite base in a brass socket, a tall glass envelope with a domed
    top, its evacuation tip and a brass top cap with its lead up into the ceiling rings; inside, a mesh anode box,
    mica spacers, support rods, a copper grid wound round the cathode (it turns) and the glowing filament with a
    soft halo (emissive, brighter in flight).
  - EXPOSED MACHINERY, all driven by one drive angle that idles slowly and spins up in flight
    (ConsoleModel "machines", "drive"): a crown gear round the tube's socket, a drive shaft down every panel seam
    with a bevel gear meshing with it, meshing gear trains set into windows in the panels, a skeleton underside
    (struts instead of a solid skirt) showing six flywheels, three pumping pistons, copper steam pipes with valve
    wheels and pressure gauges round the pedestal.
  - Controls sit in GROUPS: each group in one dark slate inlay with a brass bezel (tools/console_stations.py
    writes where: console_stations/groups.json), riveted rim, no plate per control.
  - Shaders: plain cuboid quads with real normals, cutout for solids, one translucent pass for the glass, and every
    glowing bit its own emissive part drawn as RenderType.eyes (client/ConsoleRenderer).

The monitor is copied from console/capaldi.json (tools/capaldi.py); the shell (arches, rotor_spinners,
rotor_spinner_mid) is the steampunk dome framework of framework().

Writes:
  assets/tardis_rb/console/create.json                 the body (ConsoleModel format)
  assets/tardis_rb/textures/entity/console/create.png  its texture (+ create_glow.png)

Run from the repo root after tools/console_stations.py: python3 tardis/tools/create_console.py
"""
import json
import math
import os
import random

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "tardis_rb")
TEX_DIR = os.path.join(ASSETS, "textures", "entity", "console")
GROUPS = os.path.join(HERE, "console_stations", "groups.json")

PIVOT = (0.5, 0.0, 0.25)   # the rotor axis from the console block's corner (as the Capaldi model)
OUTER = 1.8                # the panels' outer edge from the axis (apothem): 3.6 blocks across the flats
INNER = 0.55               # where the panels meet the tube's socket
# 2026-12-08: low and shallow so a 1.5-block hobbit still sees the far edge of every panel (eye about 1.3) and a
# 3-block player looks down on it: rim lip 0.72 up, panels 15 degrees, their inner edge at about 1.05
SLOPE = 15.0
EDGE_Y = 0.72              # the top of the rim lip
TOP_Y = EDGE_Y + (OUTER - INNER) * math.tan(math.radians(SLOPE))
MONITOR = {"tilt": 68.4, "lift": 0.62, "inward": 0.1}
# the drive: degrees per tick standing and flying; the valve's glow standing and flying
DRIVE = {"idle": 0.6, "flight": 7.0}
GLOW = {"idle": 0.55, "flight": 1.0}

# texture: 4 x 4 tiles of 16 px on 64 x 64
T = 16
TILES = ["andesite", "andesite_dark", "panel", "brass", "brass_dark", "copper", "glass", "filament",
         "slate", "iron", "anode", "mica", "bakelite", "getter", "halo", "brass_light"]


def tile_uv(name):
    i = TILES.index(name)
    u, v = (i % 4) * T, (i // 4) * T
    return [(u + 0.5) / 64, (v + 0.5) / 64, (u + T - 0.5) / 64, (v + T - 0.5) / 64]


def texture(glow):
    rnd = random.Random(7)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    def fill(name, f):
        i = TILES.index(name)
        ox, oy = (i % 4) * T, (i // 4) * T
        for y in range(T):
            for x in range(T):
                c = f(x, y)
                if c:
                    px[ox + x, oy + y] = tuple(max(0, min(255, int(ch))) for ch in c)

    def noisy(base, noise, a=255):
        return lambda x, y: (*[ch + rnd.randint(-noise, noise) for ch in base], a)

    if glow:
        # emissive tiles only; everything else stays transparent BLACK (RenderType.eyes adds colour)
        fill("filament", lambda x, y: (255, 200 + rnd.randint(-20, 20), 120 + rnd.randint(-20, 20), 255))

        def halo(x, y):
            d = math.hypot(x - 7.5, y - 7.5) / 8.5
            k = max(0.0, 1 - d) ** 1.6
            return (255 * k, 150 * k, 60 * k, 255)
        fill("halo", halo)
        return img
    fill("andesite", noisy((132, 134, 128), 9))
    fill("andesite_dark", noisy((88, 90, 86), 7))

    def panel(x, y):
        base = [150, 152, 144]
        if x in (0, T - 1) or y in (0, T - 1):
            base = [112, 114, 108]
        if (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
            base = [190, 192, 184]
        return (*[ch + rnd.randint(-6, 6) for ch in base], 255)
    fill("panel", panel)
    fill("brass", noisy((204, 160, 72), 8))
    fill("brass_dark", noisy((140, 100, 40), 6))
    fill("brass_light", noisy((236, 206, 120), 6))
    fill("copper", noisy((190, 104, 66), 8))
    fill("slate", noisy((54, 52, 50), 4))
    fill("iron", noisy((196, 196, 192), 6))
    fill("mica", noisy((226, 212, 176), 10))
    fill("bakelite", lambda x, y: (58 + rnd.randint(-6, 6), 36 + rnd.randint(-4, 4), 24, 255))
    fill("filament", noisy((255, 190, 110), 10))
    # the anode: a dark punched-metal mesh; the holes are cut out so the glow shows through
    fill("anode", lambda x, y: (0, 0, 0, 0) if x % 4 == 2 and y % 4 == 2 else
         (78 + rnd.randint(-6, 6), 80 + rnd.randint(-6, 6), 84, 255))
    # glass: faint and clear with a few bright streaks (translucent pass)
    fill("glass", lambda x, y: (220, 236, 244, 120 if x in (3, 4) else 44))
    # the getter flash: a silvery mirror coat inside the dome
    fill("getter", lambda x, y: (186 + rnd.randint(-20, 20), 190, 200, 205))
    fill("halo", lambda x, y: None)
    return img


# ---------------------------------------------------------------- geometry

def sub(a, b):
    return [a[i] - b[i] for i in range(3)]


def add(a, b, k=1.0):
    return [a[i] + b[i] * k for i in range(3)]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def dot(a, b):
    return sum(a[i] * b[i] for i in range(3))


def norm(a):
    ln = math.sqrt(dot(a, a)) or 1
    return [x / ln for x in a]


def quad(pts, name, centre=None):
    """A quad (4 points in blocks) with the tile's UVs; if centre is given it faces away from it."""
    pts = [list(p) for p in pts]
    n = norm(cross(sub(pts[1], pts[0]), sub(pts[3], pts[0])))
    if centre is not None:
        mid = [sum(p[i] for p in pts) / 4 for i in range(3)]
        if dot(n, sub(mid, centre)) < 0:
            pts = [pts[0], pts[3], pts[2], pts[1]]
            n = [-x for x in n]
    u1, v1, u2, v2 = tile_uv(name)
    uv = [(u1, v1), (u1, v2), (u2, v2), (u2, v1)]
    return {"v": [[round(p[0], 5), round(p[1], 5), round(p[2], 5), round(uv[i][0], 5), round(uv[i][1], 5)]
                  for i, p in enumerate(pts)], "n": [round(x, 4) for x in n]}


def cuboid(c, a, b, n, ea, eb, en, name, faces=None):
    """A box centred at c with half-extents ea, eb, en along the unit axes a, b, n."""
    def p(i, j, k):
        return add(add(add(c, a, i * ea), b, j * eb), n, k * en)
    fs = {"+n": [p(-1, -1, 1), p(1, -1, 1), p(1, 1, 1), p(-1, 1, 1)],
          "-n": [p(-1, -1, -1), p(-1, 1, -1), p(1, 1, -1), p(1, -1, -1)],
          "+a": [p(1, -1, -1), p(1, 1, -1), p(1, 1, 1), p(1, -1, 1)],
          "-a": [p(-1, -1, -1), p(-1, -1, 1), p(-1, 1, 1), p(-1, 1, -1)],
          "+b": [p(-1, 1, -1), p(-1, 1, 1), p(1, 1, 1), p(1, 1, -1)],
          "-b": [p(-1, -1, -1), p(1, -1, -1), p(1, -1, 1), p(-1, -1, 1)]}
    return [quad(f, name, c) for k, f in fs.items() if faces is None or k in faces]


X, Y, Z = [1, 0, 0], [0, 1, 0], [0, 0, 1]


def box(lo, hi, name):
    c = [(lo[i] + hi[i]) / 2 for i in range(3)]
    return cuboid(c, X, Z, Y, (hi[0] - lo[0]) / 2, (hi[2] - lo[2]) / 2, (hi[1] - lo[1]) / 2, name)


def turn(a, b, deg):
    """The pair of in-plane axes a, b turned by deg."""
    r = math.radians(deg)
    return [a[i] * math.cos(r) + b[i] * math.sin(r) for i in range(3)], \
        [-a[i] * math.sin(r) + b[i] * math.cos(r) for i in range(3)]


def cog(c, a, b, n, r, thick, teeth, name, hub="brass", spokes=False):
    """A cogwheel lying in the a-b plane, turning about n: an octagonal body (or a spoked rim), teeth, a hub."""
    out = []
    if spokes:
        for i in range(12):
            ra, rb = turn(a, b, 30 * i)
            out += cuboid(add(c, rb, -r * 0.8), ra, rb, n, r * 0.22, r * 0.1, thick / 2, name)
        for i in range(4):
            ra, rb = turn(a, b, 45 * i + 22.5)
            out += cuboid(c, ra, rb, n, r * 0.06, r * 0.75, thick * 0.35, name)
    else:
        for deg in (0, 45):
            ra, rb = turn(a, b, deg)
            out += cuboid(c, ra, rb, n, r * 0.75, r * 0.75, thick / 2, name)
    for i in range(teeth):
        ra, rb = turn(a, b, 360 / teeth * i)
        out += cuboid(add(c, rb, -r * 0.9), ra, rb, n, max(0.012, r * 0.13), r * 0.12, thick / 2, name)
    out += cuboid(c, a, b, n, r * 0.25, r * 0.25, thick / 2 + 0.008, hub)
    return out


def corner(apothem, k, y):
    """Corner k (0-5) of a hexagon whose flats face the panels (panel k faces 90 - 60k degrees)."""
    a = math.radians(90 - 60 * k - 30)
    r = apothem / math.cos(math.radians(30))
    return (PIVOT[0] + r * math.cos(a), y, PIVOT[2] + r * math.sin(a))


def ring_pts(r, y, n, k):
    a = 2 * math.pi * k / n
    return (PIVOT[0] + r * math.cos(a), y, PIVOT[2] + r * math.sin(a))


def frustum(a0, y0, a1, y1, name, caps=False, n=6, out=True):
    """The sides of an n-sided frustum (radius a0 at y0 to a1 at y1, hexagon apothems when n = 6), facing out or in."""
    f = []
    pt = (lambda r, y, k: corner(r, k, y)) if n == 6 else (lambda r, y, k: ring_pts(r, y, n, k))
    for k in range(n):
        p = [pt(a0, y0, k + 1), pt(a0, y0, k), pt(a1, y1, k), pt(a1, y1, k + 1)]
        mid = [(p[0][i] + p[2][i]) / 2 for i in range(3)]
        axis = [PIVOT[0], mid[1], PIVOT[2]]
        away = add(axis, sub(axis, mid)) if out else add(mid, sub(mid, axis))
        f.append(quad(p, name, away))
    if caps:
        for y, a, up in ((y1, a1, True), (y0, a0, False)):
            c = (PIVOT[0], y, PIVOT[2])
            for k in range(n):
                p = [c, pt(a, y, k), pt(a, y, k + 1), c]
                f.append(quad(p, name, (PIVOT[0], y - (1 if up else -1), PIVOT[2])))
    return f


# ---------------------------------------------------------------- panels and their frames

def frames():
    """Each panel's frame: origin (middle of the outer edge, on top), right, normal and down-slope axes."""
    out = []
    s, c = math.sin(math.radians(SLOPE)), math.cos(math.radians(SLOPE))
    for k in range(6):
        a = math.radians(90 - 60 * k)
        o = (math.cos(a), 0.0, math.sin(a))
        out.append({"origin": [PIVOT[0] + o[0] * OUTER, EDGE_Y, PIVOT[2] + o[2] * OUTER],
                    "right": [math.sin(a), 0.0, -math.cos(a)],
                    "normal": [o[0] * s, c, o[2] * s],
                    "down": [o[0] * c, -s, o[2] * c]})
    return out


def on_panel(f, u, v, h=0.0):
    return add(add(add(f["origin"], f["right"], u), f["down"], -v), f["normal"], h)


def half_width(v):
    return (OUTER - v * math.cos(math.radians(SLOPE))) * math.tan(math.radians(30))


DEPTH = (OUTER - INNER) / math.cos(math.radians(SLOPE))


def body(fr, machines, parts):
    q = []
    # foot, pedestal and an open skeleton underside: six struts from the pedestal to the rim's corners, so the
    # machinery under the overhang shows
    q += frustum(1.0, 0.0, 1.0, 0.1, "brass_dark", caps=True)
    q += frustum(0.62, 0.1, 0.62, 0.56, "andesite_dark")
    q += frustum(0.62, 0.56, 0.9, 0.6, "andesite", caps=False)
    q += frustum(0.9, 0.58, OUTER - 0.02, 0.58, "slate", out=False)          # the panels' dark underside
    q += frustum(OUTER, 0.56, OUTER, EDGE_Y, "brass")                        # the rim lip
    q += frustum(OUTER - 0.04, 0.56, OUTER - 0.04, EDGE_Y - 0.02, "brass_dark", out=False)
    for k in range(6):
        lo, hi = corner(0.62, k, 0.12), corner(OUTER - 0.06, k, 0.58)
        mid = [(lo[i] + hi[i]) / 2 for i in range(3)]
        ax = norm(sub(hi, lo))
        side = norm(cross(ax, Y))
        q += cuboid(mid, ax, side, norm(cross(ax, side)), math.dist(lo, hi) / 2, 0.035, 0.035, "brass_dark")
        # rivets along the rim lip
        for t in range(1, 8):
            p0, p1 = corner(OUTER, k, EDGE_Y - 0.07), corner(OUTER, k + 1, EDGE_Y - 0.07)
            p = [p0[i] + (p1[i] - p0[i]) * t / 8 for i in range(3)]
            o = norm([p[0] - PIVOT[0], 0, p[2] - PIVOT[2]])
            q += cuboid(add(p, o, 0.006), o, norm(cross(o, Y)), Y, 0.008, 0.018, 0.018, "brass_light")
    # the six sloped panels
    for k in range(6):
        p = [corner(OUTER, k + 1, EDGE_Y), corner(OUTER, k, EDGE_Y), corner(INNER, k, TOP_Y),
             corner(INNER, k + 1, TOP_Y)]
        q.append(quad(p, "panel", (PIVOT[0], 0, PIVOT[2])))
    # the tube's socket: a brass collar round the column
    q += frustum(INNER, TOP_Y - 0.02, INNER, TOP_Y + 0.1, "brass", caps=True)
    q += frustum(INNER + 0.03, TOP_Y + 0.02, INNER + 0.03, TOP_Y + 0.05, "brass_dark")
    q += inlays(fr)
    q += seams(fr, machines, parts)
    q += under(machines, parts)
    q += dressing(fr, machines, parts)
    return q


def inlays(fr):
    """Each group of controls in one dark slate inlay with a brass bezel (console_stations/groups.json)."""
    q = []
    if not os.path.exists(GROUPS):
        return q
    data = json.load(open(GROUPS))
    for st in data["stations"].values():
        f = fr[st["panel"]]
        for u0, v0, u1, v1, empty in st["groups"]:
            cu, cv = (u0 + u1) / 2, (v0 + v1) / 2
            hu, hv = (u1 - u0) / 2, (v1 - v0) / 2
            c = on_panel(f, cu, cv, 0.004)
            q += cuboid(c, f["right"], f["down"], f["normal"], hu, hv, 0.004, "slate", faces=["+n"])
            if empty:
                # a socket kept for a later repair: a riveted brass blanking plate over it
                q += cuboid(on_panel(f, cu, cv, 0.012), f["right"], f["down"], f["normal"], hu - 0.02, hv - 0.02,
                            0.006, "brass_dark")
                for su in (-1, 1):
                    for sv in (-1, 1):
                        q += cuboid(on_panel(f, cu + su * (hu - 0.05), cv + sv * (hv - 0.05), 0.02), f["right"],
                                    f["down"], f["normal"], 0.012, 0.012, 0.004, "brass_light")
            bw = 0.014
            for su in (-1, 1):
                q += cuboid(on_panel(f, cu + su * (hu + bw / 2), cv, 0.008), f["right"], f["down"], f["normal"],
                            bw / 2, hv + bw, 0.008, "brass")
            for sv in (-1, 1):
                q += cuboid(on_panel(f, cu, cv + sv * (hv + bw / 2), 0.008), f["right"], f["down"], f["normal"],
                            hu, bw / 2, 0.008, "brass")
            for su in (-1, 1):
                for sv in (-1, 1):
                    q += cuboid(on_panel(f, cu + su * (hu + bw / 2), cv + sv * (hv + bw / 2), 0.014), f["right"],
                                f["down"], f["normal"], 0.011, 0.011, 0.005, "brass_light")
    return q


def seams(fr, machines, parts):
    """A drive shaft down every seam between two panels, in brass bearings, with a bevel gear at its top that
    meshes with the crown gear round the tube's socket."""
    q = []
    crown = []
    c = [PIVOT[0], TOP_Y + 0.13, PIVOT[2]]
    crown += cog(c, X, Z, Y, INNER + 0.1, 0.05, 36, "brass", hub="brass_dark")
    parts["mach_crown"] = crown
    machines.append({"part": "mach_crown", "pivot": c, "axis": Y, "ratio": 1.0})
    for k in range(6):
        lo, hi = list(corner(OUTER - 0.02, k, EDGE_Y + 0.04)), list(corner(INNER + 0.14, k, TOP_Y + 0.06))
        ax = norm(sub(hi, lo))
        side = norm(cross(ax, Y))
        up = norm(cross(side, ax))
        mid = [(lo[i] + hi[i]) / 2 for i in range(3)]
        shaft = []
        for deg in (0, 45):
            sa, sb = turn(side, up, deg)
            shaft += cuboid(mid, ax, sa, sb, math.dist(lo, hi) / 2, 0.026, 0.026, "iron")
        # a bevel gear at the top, facing the crown gear
        shaft += cog(add(hi, ax, -0.02), side, up, ax, 0.07, 0.03, 10, "brass", hub="iron")
        name = f"mach_shaft_{k}"
        parts[name] = shaft
        machines.append({"part": name, "pivot": hi, "axis": ax, "ratio": -3.6 if k % 2 else 3.6})
        # bearings (static): brass blocks holding the shaft to the seam
        for t in (0.12, 0.5, 0.86):
            p = [lo[i] + (hi[i] - lo[i]) * t for i in range(3)]
            # (narrow: tools/console_stations.py keeps inlays SEAM = 0.04 in from the seam)
            q += cuboid(add(p, up, -0.01), ax, side, up, 0.03, 0.035, 0.03, "brass_dark")
    return q


def under(machines, parts):
    """Under the overhang: six flywheels, three pumping pistons, steam pipes with valve wheels and gauges."""
    q = []
    for k in range(6):
        a = math.radians(90 - 60 * k)
        o = [math.cos(a), 0, math.sin(a)]
        t = [-math.sin(a), 0, math.cos(a)]
        # a flywheel standing radially, turning about the tangent
        c = [PIVOT[0] + o[0] * 1.32, 0.33, PIVOT[2] + o[2] * 1.32]
        name = f"mach_fly_{k}"
        parts[name] = cog(c, o, Y, t, 0.21, 0.05, 14, "brass", hub="iron", spokes=True)
        machines.append({"part": name, "pivot": c, "axis": t, "ratio": 1.6 if k % 2 else -1.6})
        # its axle into the pedestal and a bearing block
        q += cuboid(add(c, o, -0.35), o, t, Y, 0.35, 0.02, 0.02, "iron")
        q += cuboid(add(c, t, 0.04), o, t, Y, 0.05, 0.02, 0.06, "brass_dark")
        q += cuboid(add(c, t, -0.04), o, t, Y, 0.05, 0.02, 0.06, "brass_dark")
    for k in range(6):
        cx, _, cz = corner(1.12, k, 0)
        if k % 2 == 0:
            # a piston: a copper cylinder on the foot, its iron rod pumping up into the underside
            q += box((cx - 0.07, 0.0, cz - 0.07), (cx + 0.07, 0.32, cz + 0.07), "copper")
            q += box((cx - 0.08, 0.3, cz - 0.08), (cx + 0.08, 0.34, cz + 0.08), "brass")
            name = f"mach_piston_{k}"
            parts[name] = box((cx - 0.03, 0.3, cz - 0.03), (cx + 0.03, 0.5, cz + 0.03), "iron") + \
                box((cx - 0.05, 0.48, cz - 0.05), (cx + 0.05, 0.52, cz + 0.05), "brass_dark")
            machines.append({"part": name, "move": [0, 0.055, 0], "ratio": 2.0 + 0.3 * k / 2})
        else:
            # a steam pipe from the foot up to the underside, a valve wheel and a little gauge on it
            q += box((cx - 0.04, 0.0, cz - 0.04), (cx + 0.04, 0.58, cz + 0.04), "copper")
            for y in (0.16, 0.5):
                q += box((cx - 0.055, y, cz - 0.055), (cx + 0.055, y + 0.03, cz + 0.055), "brass_dark")
            o = norm([cx - PIVOT[0], 0, cz - PIVOT[2]])
            t = norm(cross(o, Y))
            q += cog(add([cx, 0.34, cz], o, 0.07), t, Y, o, 0.06, 0.015, 6, "brass_dark", hub="brass", spokes=True)
            g = add([cx, 0.24, cz], t, 0.06)
            q += cuboid(g, t, Y, o, 0.03, 0.03, 0.025, "brass")
            q += cuboid(add(g, o, 0.026), t, Y, o, 0.022, 0.022, 0.002, "mica")
    return q


def dressing(fr, machines, parts):
    """Exposed gear trains set in windows in the panels where no group stands: two or three meshing cogs in a slate
    window with a brass frame, turning off the drive."""
    q = []
    if not os.path.exists(GROUPS):
        return q
    data = json.load(open(GROUPS))
    rnd = random.Random(11)
    for sid, st in data["stations"].items():
        f = fr[st["panel"]]

        # a window's frame reaches FRAME beyond it, a group's bezel BEZEL beyond its inlay; windows keep CLEAR from
        # groups, seams, the rim and the crown gear like groups do (tools/console_stations.py), 2026-12-10
        frame, bezel, clear = 0.016, 0.018, 0.03
        groups = [tuple(r[:4]) for r in st["groups"]]
        windows = []

        def free(u0, v0, u1, v1):
            if v0 - frame < 0.03 + clear or v1 + frame > DEPTH - 0.11:
                return False
            if any(abs(u) + frame > half_width(v) - 0.04 - clear for u in (u0, u1) for v in (v0, v1)):
                return False
            gap = frame + bezel + clear
            if any(u0 < b[2] + gap and u1 > b[0] - gap and v0 < b[3] + gap and v1 > b[1] - gap for b in groups):
                return False
            gap = 2 * frame + clear
            return not any(u0 < b[2] + gap and u1 > b[0] - gap and v0 < b[3] + gap and v1 > b[1] - gap
                           for b in windows)
        placed = 0
        for size in (0.34, 0.28, 0.22, 0.18, 0.15):
            for _ in range(400):
                if placed >= 3:
                    break
                u = rnd.uniform(-1.0, 1.0)
                v = rnd.uniform(0.05, DEPTH - 0.1)
                # the window fits its two cogs (radii 0.42 and 0.3 of its depth, meshing) with a margin
                w, d = size * (0.84 + 0.276 + 0.3) + 0.04, size
                r = (u - w / 2, v - d / 2, u + w / 2, v + d / 2)
                if not free(*r):
                    continue
                windows.append(r)
                placed += 1
                n = f["normal"]
                c = on_panel(f, u, v, 0.004)
                q += cuboid(c, f["right"], f["down"], n, w / 2, d / 2, 0.004, "slate", faces=["+n"])
                for su in (-1, 1):
                    q += cuboid(on_panel(f, u + su * (w / 2 + 0.008), v, 0.009), f["right"], f["down"], n, 0.008,
                                d / 2 + 0.016, 0.009, "brass_dark")
                for sv in (-1, 1):
                    q += cuboid(on_panel(f, u, v + sv * (d / 2 + 0.008), 0.009), f["right"], f["down"], n,
                                w / 2, 0.008, 0.009, "brass_dark")
                # two meshing cogs (and a third small one in the bigger windows), turning opposite ways
                r1 = d * 0.42
                r2 = d * 0.3
                c1 = on_panel(f, u - w / 2 + r1 + 0.02, v, 0.016)
                c2 = on_panel(f, u - w / 2 + 2 * r1 + r2 * 0.92 + 0.02, v + d * 0.08, 0.022)
                for i, (cc, rr, ratio, col) in enumerate(((c1, r1, 2.0, "iron"), (c2, r2, -2.0 * r1 / r2, "brass"))):
                    name = f"mach_{sid}_{placed}_{i}"
                    parts[name] = cog(cc, f["right"], f["down"], n, rr, 0.014, 12 if i == 0 else 9, col,
                                      hub="brass_dark" if col == "iron" else "iron")
                    machines.append({"part": name, "pivot": cc, "axis": n, "ratio": ratio})
    return q


def tube(machines, parts, emissive):
    """The centre column: a vacuum tube."""
    y0 = TOP_Y + 0.1            # on the socket
    yb = y0 + 0.3               # the bakelite base's top
    yg = 3.45                   # the envelope's shoulder
    solid, glass = [], []
    # bakelite base with brass bands and key ribs
    solid += frustum(0.46, y0, 0.46, yb, "bakelite", caps=True, n=12)
    solid += frustum(0.475, y0, 0.475, y0 + 0.04, "brass", n=12)
    solid += frustum(0.475, yb - 0.05, 0.475, yb, "brass", n=12)
    for k in range(4):
        a = math.radians(45 + 90 * k)
        o = [math.cos(a), 0, math.sin(a)]
        solid += cuboid([PIVOT[0] + o[0] * 0.47, (y0 + yb) / 2, PIVOT[2] + o[2] * 0.47], o, norm(cross(o, Y)), Y,
                        0.025, 0.03, (yb - y0) / 2 - 0.04, "brass_dark")
    # the glass envelope, its dome and the evacuation tip
    glass += frustum(0.43, yb, 0.43, yg, "glass", n=12)
    glass += frustum(0.43, yg, 0.36, yg + 0.22, "glass", n=12)
    glass += frustum(0.36, yg + 0.22, 0.22, yg + 0.38, "getter", n=12)
    glass += frustum(0.22, yg + 0.38, 0.07, yg + 0.46, "getter", n=12)
    # the brass top cap and its lead up to the ceiling rings
    solid += frustum(0.09, yg + 0.42, 0.09, yg + 0.54, "brass", caps=True, n=8)
    solid += frustum(0.04, yg + 0.54, 0.04, 6.0, "copper", n=6)  # up to the ceiling hub (create_room.py)
    # inside: mica spacers, support rods, the anode box (punched mesh) with its flanges
    ya0, ya1 = yb + 0.25, yg - 0.15
    for y in (ya0 - 0.06, ya1 + 0.04):
        solid += frustum(0.41, y, 0.41, y + 0.02, "mica", caps=True, n=12)
    for k in range(4):
        a = math.radians(90 * k)
        x, z = PIVOT[0] + math.cos(a) * 0.3, PIVOT[2] + math.sin(a) * 0.3
        solid += box((x - 0.012, yb, z - 0.012), (x + 0.012, ya1 + 0.08, z + 0.012), "iron")
    for k in range(4):
        a = math.radians(90 * k)
        o = [math.cos(a), 0, math.sin(a)]
        t = norm(cross(o, Y))
        c = [PIVOT[0] + o[0] * 0.2, (ya0 + ya1) / 2, PIVOT[2] + o[2] * 0.2]
        solid += cuboid(c, t, Y, o, 0.14, (ya1 - ya0) / 2, 0.008, "anode")
        # a flange at every other edge
        if k % 2 == 0:
            for s in (-1, 1):
                solid += cuboid(add(c, t, s * 0.17), o, Y, t, 0.06, (ya1 - ya0) / 2, 0.006, "anode")
    # the grid: a copper wire wound round the cathode (turns with the drive)
    grid = []
    yy, i = ya0 + 0.02, 0
    while yy < ya1 - 0.02:
        for s in range(4):
            a = math.radians(90 * s + i * 14)
            o = [math.cos(a), 0, math.sin(a)]
            t = norm(cross(o, Y))
            grid += cuboid([PIVOT[0] + o[0] * 0.1, yy, PIVOT[2] + o[2] * 0.1], t, Y, o, 0.105, 0.006, 0.006, "copper")
        yy += 0.07
        i += 1
    for s in (-1, 1):
        grid += box((PIVOT[0] + s * 0.1 - 0.008, ya0, PIVOT[2] - 0.008), (PIVOT[0] + s * 0.1 + 0.008, ya1,
                                                                            PIVOT[2] + 0.008), "copper")
    parts["mach_tube_grid"] = grid
    machines.append({"part": "mach_tube_grid", "pivot": [PIVOT[0], 0, PIVOT[2]], "axis": Y, "ratio": -0.5})
    # the cathode and filament (emissive) and the glow round it (emissive halo)
    parts["glow_filament"] = box((PIVOT[0] - 0.025, ya0 - 0.04, PIVOT[2] - 0.025),
                                 (PIVOT[0] + 0.025, ya1 + 0.04, PIVOT[2] + 0.025), "filament")
    for s in (-1, 1):
        parts["glow_filament"] += box((PIVOT[0] + s * 0.045 - 0.008, ya0, PIVOT[2] - 0.008),
                                      (PIVOT[0] + s * 0.045 + 0.008, ya1, PIVOT[2] + 0.008), "filament")
    halo = []
    for deg in (0, 30, 60):
        ra, rb = turn(X, Z, deg)
        halo += cuboid([PIVOT[0], (ya0 + ya1) / 2, PIVOT[2]], ra, rb, Y, 0.0, 0.17, (ya1 - ya0) / 2 + 0.05, "halo",
                       faces=["+a", "-a"])
    parts["glow_halo"] = halo
    emissive += ["glow_filament", "glow_halo"]
    return glass, solid


def framework(machines, parts):
    """The Create console's own shell in place of the Capaldi arches (Kayla, 2026-12-09: "remove capaldi arcs but a
    steampunk dome-framework could be cool"): four riveted iron ribs, brass-edged, standing on the lower deck round
    the platform's corners and curving in over the console to a copper crown ring round the tube's lead; a brass ring
    girdles them overhead (above the tallest player on the platform), with a cog at each joint. Turning slowly
    inside: a tilted armillary ring (rotor_spinners) and the crown cog (rotor_spinner_mid)."""
    out = []
    r0, y0, yk, top, rc = 5.4, -3.0, 1.0, 6.0, 1.3
    profile = [(r0, y0), (r0, yk - 1.5), (r0, yk)]
    for i in range(1, 11):
        th = math.radians(9 * i)
        profile.append((rc + (r0 - rc) * math.cos(th), yk + (top - yk) * math.sin(th)))
    ring_y, ring_r = None, None
    for k in range(4):
        ang = math.radians(45 + 90 * k)
        radial = [math.cos(ang), 0, math.sin(ang)]
        tang = [-math.sin(ang), 0, math.cos(ang)]

        def at(r, y):
            return [PIVOT[0] + radial[0] * r, y, PIVOT[2] + radial[2] * r]
        for j in range(len(profile) - 1):
            a, b = at(*profile[j]), at(*profile[j + 1])
            d = sub(b, a)
            ln = math.sqrt(dot(d, d))
            n = norm(d)
            inward = norm(cross(tang, n))        # across the rib, in the plane of the rib
            c = [(a[i] + b[i]) / 2 for i in range(3)]
            out += cuboid(c, tang, inward, n, 0.085, 0.065, ln / 2 + 0.012, "iron")
            for s in (-1, 1):                    # brass flanges on both sides
                out += cuboid(add(c, tang, s * 0.095), tang, inward, n, 0.012, 0.08, ln / 2 + 0.012, "brass_dark")
            if j % 2 == 1:                       # rivets on the face toward the room's middle
                out += cuboid(add(c, inward, -0.075), tang, inward, n, 0.025, 0.012, 0.025, "brass_light")
        foot = at(r0, y0 + 0.08)
        out += cuboid(foot, tang, radial, Y, 0.2, 0.2, 0.08, "brass")
        out += cuboid(add(foot, Y, 0.2), tang, radial, Y, 0.13, 0.13, 0.14, "brass_dark")
        # where the brass ring meets the rib: a cog in the rib's plane
        th = math.radians(36)
        ring_r, ring_y = rc + (r0 - rc) * math.cos(th), yk + (top - yk) * math.sin(th)
        out += cog(at(ring_r - 0.02, ring_y), radial, Y, tang, 0.34, 0.06, 10, "brass")
    # the brass ring
    n = 32
    for i in range(n):
        a0, a1 = 2 * math.pi * i / n, 2 * math.pi * (i + 1) / n
        p0 = [PIVOT[0] + ring_r * math.cos(a0), ring_y, PIVOT[2] + ring_r * math.sin(a0)]
        p1 = [PIVOT[0] + ring_r * math.cos(a1), ring_y, PIVOT[2] + ring_r * math.sin(a1)]
        d = sub(p1, p0)
        c = [(p0[k] + p1[k]) / 2 for k in range(3)]
        t = norm(d)
        out += cuboid(c, t, Y, norm(cross(t, Y)), math.sqrt(dot(d, d)) / 2 + 0.01, 0.05, 0.03, "brass")
    # the crown: a copper ring round the lead where the ribs meet
    for i in range(16):
        a0, a1 = 2 * math.pi * i / 16, 2 * math.pi * (i + 1) / 16
        p0 = [PIVOT[0] + rc * math.cos(a0), top, PIVOT[2] + rc * math.sin(a0)]
        p1 = [PIVOT[0] + rc * math.cos(a1), top, PIVOT[2] + rc * math.sin(a1)]
        d = sub(p1, p0)
        c = [(p0[k] + p1[k]) / 2 for k in range(3)]
        t = norm(d)
        out += cuboid(c, t, Y, norm(cross(t, Y)), math.sqrt(dot(d, d)) / 2 + 0.01, 0.09, 0.07, "copper")
    parts["arches"] = out
    # a tilted armillary ring turning inside the dome, and the crown cog turning the other way
    arm = []
    tilt = math.radians(22)
    rr, cy = 3.0, 4.9
    for i in range(36):
        a0, a1 = 2 * math.pi * i / 36, 2 * math.pi * (i + 1) / 36

        def pt(a):
            x, z = rr * math.cos(a), rr * math.sin(a)
            return [PIVOT[0] + x, cy + z * math.sin(tilt), PIVOT[2] + z * math.cos(tilt)]
        p0, p1 = pt(a0), pt(a1)
        d = sub(p1, p0)
        c = [(p0[k] + p1[k]) / 2 for k in range(3)]
        t = norm(d)
        up = [0, math.cos(tilt), -math.sin(tilt)]
        arm += cuboid(c, t, up, norm(cross(t, up)), math.sqrt(dot(d, d)) / 2 + 0.01, 0.025, 0.06, "brass_dark")
    parts["rotor_spinners"] = arm
    parts["rotor_spinner_mid"] = cog([PIVOT[0], top + 0.1, PIVOT[2]], X, Z, Y, 0.75, 0.08, 16, "brass",
                                     spokes=True)


def main():
    capaldi = json.load(open(os.path.join(ASSETS, "console", "capaldi.json")))
    fr = frames()
    machines, parts, emissive = [], {}, []
    parts["body"] = body(fr, machines, parts)
    glass, solid = tube(machines, parts, emissive)
    parts["body"] += solid
    parts["rotor_glass"] = glass
    parts["ctl_screen_1"] = capaldi["parts"]["ctl_screen_1"]
    framework(machines, parts)
    panels = [{k: [round(x, 5) for x in f[k]] for k in ("origin", "right", "normal", "down")} for f in fr]
    for m in machines:
        for k in ("pivot", "axis", "move"):
            if k in m:
                m[k] = [round(x, 5) for x in m[k]]
    out = {"_comment": "Made by tardis/tools/create_console.py; edit the script, not this file.",
           "pivot": list(PIVOT), "body_texture": "tardis_rb:textures/entity/console/create.png",
           "own_rotor": True, "rotor_bob": 0.0, "drive": DRIVE, "glow": GLOW, "machines": machines,
           "emissive": emissive, "parts": parts, "controls": capaldi["controls"], "panels": panels,
           "monitor": MONITOR, "outer": OUTER, "depth": round(DEPTH, 4)}
    with open(os.path.join(ASSETS, "console", "create.json"), "w") as f:
        json.dump(out, f, separators=(",", ":"))
    os.makedirs(TEX_DIR, exist_ok=True)
    texture(False).save(os.path.join(TEX_DIR, "create.png"))
    texture(True).save(os.path.join(TEX_DIR, "create_glow.png"))
    nq = sum(len(v) for v in parts.values())
    print(f"create console: {len(parts['body'])} body quads, {len(machines)} machines, {nq} quads in all, panels "
          f"{out['depth']} deep, top at y {TOP_Y:.3f}")


if __name__ == "__main__":
    main()
    import zfight  # no clipping faces in anything written (2026-12-10)
    zfight.fix_all()
