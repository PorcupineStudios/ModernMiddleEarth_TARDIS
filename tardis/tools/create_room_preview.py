"""
Pictures of the Create console room (tools/create_room.py) with the Create console in it, for review:
tools/create_room/preview_cutaway.png (from above, the ceiling and the near walls taken off) and
preview_door.png (from the interior door at eye height). Block colours are averaged from the textures of the Create
jar in the Gradle cache (only for these pictures; nothing from it is copied into the mod).

Run from the repo root after create_room.py and create_console.py: python3 tardis/tools/create_room_preview.py
"""
import glob
import io
import json
import math
import os
import sys
import zipfile

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import console_layout as cl  # noqa: E402
import console_preview as cp  # noqa: E402

OUT = os.path.join(HERE, "create_room")
MANUAL = {"minecraft:chain": (60, 64, 72), "minecraft:lantern": (255, 200, 110),
          "tardis_rb:porthole": (176, 206, 214), "tardis_rb:cog_medallion": (226, 160, 70),
          "tardis_rb:firebox": (240, 120, 40), "tardis_rb:exterior_window": (150, 200, 235),
          "create:brass_ladder": (190, 150, 80),
          "tardis_rb:grille_plate": (90, 92, 90), "create:metal_girder": (70, 74, 82)}
TEXTURE = {"create:andesite_casing": "andesite_casing.png", "create:polished_cut_andesite": "polished_cut_andesite.png",
           "create:cut_andesite_bricks": "cut_andesite_bricks.png", "create:cut_andesite_brick_stairs":
           "cut_andesite_bricks.png", "create:andesite_pillar": "andesite_pillar_side.png",
           "create:industrial_iron_block": "industrial_iron_block.png",
           "create:industrial_iron_window": "industrial_iron_window.png", "create:brass_bars": "brass_bars.png"}


def colours():
    jars = glob.glob(os.path.expanduser("~/.gradle/caches/**/create-6*.jar"), recursive=True)
    jars = [j for j in jars if "sources" not in j and "aeronautics" not in j]
    out = dict(MANUAL)
    if not jars:
        return out
    z = zipfile.ZipFile(jars[0])
    names = [n for n in z.namelist() if n.startswith("assets/create/textures/block/") and n.endswith(".png")]

    def avg(path):
        im = Image.open(io.BytesIO(z.read(path))).convert("RGBA")
        px = [p for p in im.getdata() if p[3] > 100]
        return tuple(sum(p[i] for p in px) // max(1, len(px)) for i in range(3))
    cells = json.load(open(os.path.join(OUT, "cells.json")))
    for s in set(cells.values()):
        name = s.split("[")[0]
        if name in out or not name.startswith("create:"):
            continue
        want = TEXTURE.get(name, name.split(":")[1] + ".png")
        hit = [n for n in names if n.endswith("/" + want)]
        if hit:
            out[name] = avg(hit[0])
    return out


def cube_quads(x, y, z, lo=(0, 0, 0), hi=(1, 1, 1)):
    x0, y0, z0 = x + lo[0], y + lo[1], z + lo[2]
    x1, y1, z1 = x + hi[0], y + hi[1], z + hi[2]
    return {(0, 1, 0): [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)],
            (0, -1, 0): [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)],
            (0, 0, 1): [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)],
            (0, 0, -1): [(x0, y0, z0), (x0, y1, z0), (x1, y1, z0), (x1, y0, z0)],
            (1, 0, 0): [(x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (x1, y0, z1)],
            (-1, 0, 0): [(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)]}


SKIP = ("tardis_rb:console", "tardis_rb:console_hull", "tardis_rb:core_casing", "tardis_rb:interior_door")
SMALL = {"minecraft:chain": ((0.44, 0, 0.44), (0.56, 1, 0.56)), "minecraft:lantern": ((0.31, 0.06, 0.31),
                                                                                       (0.69, 0.56, 0.69)),
         "create:brass_bars": ((0.0, 0, 0.44), (1.0, 1, 0.56)), "tardis_rb:grille_plate": ((0, 0.81, 0), (1, 1, 1)),
         "create:metal_girder": ((0.25, 0.3, 0.25), (0.75, 1, 0.75))}


PANELS = ("tardis_rb:porthole", "tardis_rb:cog_medallion", "tardis_rb:firebox", "tardis_rb:exterior_window")
TEXDIR = os.path.join(HERE, "..", "src", "main", "resources", "assets", "tardis_rb", "textures", "block", "create_room")
FACE = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0),
        "down": (0, -1, 0)}
_tiles = {}


def panel_face(p, s, n=8):
    """The picture on a PanelBlock's front, as n x n coloured squares from its texture (lit pixels glow; an exterior
    window's open glass shows a sky colour, as if looking out)."""
    name = s.split("[")[0].split(":")[1]
    props = dict(kv.split("=") for kv in s[s.index("[") + 1:-1].split(","))
    key = (name, props["part"])
    if key not in _tiles:
        im = Image.open(os.path.join(TEXDIR, f"{name}_{props['part']}.png")).convert("RGBA")
        gpath = os.path.join(TEXDIR, f"{name}_{props['part']}_glow.png")
        gl = Image.open(gpath).convert("RGBA") if os.path.exists(gpath) else None
        out = []
        for j in range(n):
            row = []
            for i in range(n):
                box = (i * 16 // n, j * 16 // n, (i + 1) * 16 // n, (j + 1) * 16 // n)
                px = list(im.crop(box).getdata())
                op = [q for q in px if q[3] > 100]
                if not op:
                    row.append(((140, 190, 225), True))
                    continue
                rgb = tuple(sum(q[k] for q in op) // len(op) for k in range(3))
                lit = gl is not None and any(q[3] > 100 for q in gl.crop(box).getdata())
                row.append((rgb, lit))
            out.append(row)
        _tiles[key] = out
    f = props["facing"]
    nx, ny, nz = FACE[f]
    if f in ("up", "down"):
        right, down = (1, 0, 0), (0, 0, 1)
    else:
        right, down = (nz, 0, -nx), (0, -1, 0)
    c = (p[0] + 0.5 + nx * 0.5, p[1] + 0.5 + ny * 0.5, p[2] + 0.5 + nz * 0.5)
    tl = tuple(c[k] - right[k] * 0.5 - down[k] * 0.5 + (nx, ny, nz)[k] * 0.002 for k in range(3))
    tris = []
    for j in range(n):
        for i in range(n):
            def at(a, b):
                return tuple(tl[k] + right[k] * a / n + down[k] * b / n for k in range(3))
            rgb, lit = _tiles[key][j][i]
            tris.append(([at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1)], rgb, lit))
    return tris, (nx, ny, nz)


def room_tris(cells, col, keep):
    full = {p for p, s in cells.items() if s.split("[")[0] not in SMALL and s.split("[")[0] not in SKIP
            and s != "minecraft:air"}
    tris = []
    for p, s in cells.items():
        name = s.split("[")[0]
        if name in SKIP or s == "minecraft:air" or name == "tardis_rb:repair_core" or not keep(p):
            continue
        rgb = col.get(name, (150, 150, 150))
        lo, hi = SMALL.get(name, ((0, 0, 0), (1, 1, 1)))
        if name == "create:brass_bars" and "east=true" not in s and "west=true" not in s:
            lo, hi = (0.44, 0, 0), (0.56, 1, 1)
        if name == "create:metal_girder" and "x=true" in s:
            lo, hi = (0, 0.3, 0.25), (1, 1, 0.75)
        if name == "create:metal_girder" and "z=true" in s:
            lo, hi = (0.25, 0.3, 0), (0.75, 1, 1)
        glow = name == "minecraft:lantern"
        front = None
        if name in PANELS:
            face, front = panel_face(p, s)
            tris.extend(face)
            rgb = (58, 56, 55)
        for n, quad in cube_quads(*p, lo, hi).items():
            nb = (p[0] + n[0], p[1] + n[1], p[2] + n[2])
            if n == front or (name not in SMALL and nb in full and keep(nb)):
                continue
            shade = 1.0 if glow else (0.9 if n[1] == 0 else 1.0)
            entry = (quad, tuple(min(255, c * shade) for c in rgb), glow)
            if name == "create:vertical_framed_glass":
                entry = entry + (0.45,)
            tris.append(entry)
    return tris


def main():
    cells = {tuple(map(int, k.split(","))): v for k, v in json.load(open(os.path.join(OUT, "cells.json"))).items()}
    col = colours()
    console = json.load(open(os.path.join(cp.ASSETS, "console", "create.json")))
    stations = {f[:-5]: json.load(open(os.path.join(cp.SDIR, f))) for f in sorted(os.listdir(cp.SDIR))}
    try:
        bold = ImageFont.truetype("DejaVuSans-Bold.ttf", 18)
    except OSError:
        bold = ImageFont.load_default()
    con = cp.scene(console, stations, 0)
    shots = [
        ("preview_cutaway.png", "Create console room, dome and near walls cut away",
         lambda p: p[1] < 9 and not (p[0] + p[2] > 4 and p[1] > -4 and (p[0] > 3 or p[2] > 3)
                                     and not (abs(p[0]) <= 3 and abs(p[2]) <= 3)),
         [17.5, 17.0, 17.5], [0.0, -1.0, -0.5], 50),
        ("preview_door.png", "From the door, at eye height", None, [0.5, 1.62, 6.8], [0.5, 1.8, -3], 80),
        ("preview_dome.png", "Looking up at the dome from the platform", None, [2.6, 1.0, 3.4], [-0.5, 12.0, -3.0],
         88),
        ("preview_nook.png", "The engineer's nook and its boiler, from the lower deck", None, [-1.5, -1.4, -6.0],
         [9.0, 0.0, -9.0], 80),
        ("preview_deck.png", "The lower deck, by the west hallway", None, [-8.0, -1.4, -1.5], [0.5, -1.5, 0.5], 80),
    ]
    for name, title, keep, eye, target, fov in shots:
        tris = room_tris(cells, col, keep or (lambda p: True))
        pic, _ = cl.render(tris + con, eye, target, 1200, 800 if keep is None else 900, fov=fov)
        ImageDraw.Draw(pic).text((12, 10), title, fill=(235, 225, 195), font=bold)
        pic.save(os.path.join(OUT, name))
    print("room previews written")


if __name__ == "__main__":
    main()
