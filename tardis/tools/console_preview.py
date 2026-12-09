"""
Pictures of the console as the game would draw it, without the game: the Create body (tools/create_console.py) with
every station's controls (tools/console_stations.py) standing in their sockets as the Create kinds
(tools/console_kinds.py), all at rest. A small software renderer (tools/console_layout.py's).

Writes tools/console_stations/preview_overview.png and preview_<station>.png.
Run from the repo root after the three generators: python3 tardis/tools/console_preview.py
"""
import json
import math
import os
import sys

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import console_kinds as ck  # noqa: E402  (sets the Create palette on flight_controls)
import console_layout as cl  # noqa: E402
import flight_controls as fc  # noqa: E402

RES = os.path.join(HERE, "..", "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "tardis_rb")
SDIR = os.path.join(RES, "data", "tardis_rb", "tardis", "station")
OUT = os.path.join(HERE, "console_stations")


def tile_colour(tex, q):
    u = sum(v[3] for v in q["v"]) / 4
    v = sum(v[4] for v in q["v"]) / 4
    x, y = int(u * tex.width), int(v * tex.height)
    return tex.getpixel((x, y))[:3]


def scene(console, stations, side):
    tex = Image.open(os.path.join(ASSETS, "textures", "entity", "console", "create.png")).convert("RGBA")
    tris = []
    for name in ("body", "rotor_column", "rotor_glass"):
        for q in console["parts"][name]:
            tris.append(([v[:3] for v in q["v"]], tile_colour(tex, q), name == "rotor_column"))
    for vs, is_glass in cl.monitor_quads(console, side):
        tris.append((vs, (70, 150, 180) if is_glass else (60, 48, 30), is_glass))
    kinds = {k.id: k for k in ck.KINDS}
    for st in stations.values():
        fr = cl.frame(console, st["panel"])
        for sock, s in st["sockets"].items():
            if sock not in st["tiers"][0]["controls"]:
                continue
            c = kinds[s["kind"]]
            transforms, lit = fc.pose(c, "off")
            for name, p in c.parts.items():
                t = transforms.get(name, [])
                for b in p["boxes"]:
                    for pts, n, colour in fc.quads_of(b):
                        pts = [fc.apply(pt, t, p["pivot"]) for pt in pts]
                        pts = [cl.place([x / 16 for x in pt], fr, s["u"], s["v"], s["scale"]) for pt in pts]
                        rgb = fc.COLOURS[colour]
                        if colour in fc.GLOWS and name not in lit:
                            rgb = tuple(int(ch * 0.4) for ch in rgb)
                        tris.append((pts, rgb, colour in fc.GLOWS))
    return tris


def main():
    console = json.load(open(os.path.join(ASSETS, "console", "create.json")))
    stations = {f[:-5]: json.load(open(os.path.join(SDIR, f))) for f in sorted(os.listdir(SDIR))}
    px, pz = console["pivot"][0], console["pivot"][2]
    try:
        bold = ImageFont.truetype("DejaVuSans-Bold.ttf", 16)
        body = ImageFont.truetype("DejaVuSans.ttf", 14)
    except OSError:
        bold = body = ImageFont.load_default()
    pic, proj = cl.render(scene(console, stations, 1), [px + 0.01, 6.6, pz + 3.6], [px, 0.8, pz], 1000, 860)
    d = ImageDraw.Draw(pic)
    for sid, st in stations.items():
        a = math.radians(90 - 60 * st["panel"])
        x, y = proj([px + math.cos(a) * 2.25, 0.9, pz + math.sin(a) * 2.25])
        d.text((x, y), st["_comment"].split(".")[0], fill=(250, 235, 190), font=bold, anchor="mm")
    d.text((10, 10), "Create-style console from above (door side at the bottom), 3.6 blocks across", fill=(210, 210, 220),
           font=body)
    pic.save(os.path.join(OUT, "preview_overview.png"))
    for sid, st in stations.items():
        a = math.radians(90 - 60 * st["panel"])
        eye = [px + math.cos(a) * 3.4, 2.55, pz + math.sin(a) * 3.4]
        target = [px + math.cos(a) * 1.0, 1.0, pz + math.sin(a) * 1.0]
        pic, _ = cl.render(scene(console, stations, st["panel"]), eye, target, 760, 520, fov=44)
        ImageDraw.Draw(pic).text((10, 10), st["_comment"].split(".")[0] + " station, as its operator sees it",
                                 fill=(230, 220, 190), font=bold)
        pic.save(os.path.join(OUT, f"preview_{sid}.png"))
    print("previews written")


if __name__ == "__main__":
    main()
