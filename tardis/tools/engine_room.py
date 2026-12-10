"""
The TARDIS engine and its ports (Kayla, 2026-12-09: "make the basement console ... look like a furnace-boiler ...
3d directly underneath the console. There should be a way to feed SU, take SU, feed Water, take steam, feed fuel.
every input/output should have a 'port' that is connected to the furnace but not actually part of the furnace").
Plan: docs/plans/engine-room-and-rooms.md.

Writes block models, blockstates, item models, textures and lang names for:
  - engine (the firebox, the block entity's block, standing on the pit floor) and engine_top (the drum, its dome and
    the flue up to the console's grating): 3 x 3 across, 4 tall, as two blocks whose models reach over their
    neighbours (the cells round them are invisible core_casing);
  - fuel_hatch, water_inlet, steam_outlet, drive_input, drive_output: one port each, front on the facing side.
Every face gets a texture drawn at its own size (a texel to a model pixel), so big faces don't stretch. Colours are
picked from Create's copper casing, brass and weathered iron and from vanilla fire (colours only, our own pixels).

Run from the repo root: python3 tardis/tools/engine_room.py
"""
import json
import math
import os

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "tardis_rb")
TEX = os.path.join(ASSETS, "textures", "block", "engine")
MODELS = os.path.join(ASSETS, "models", "block", "engine")
NAMES = {"engine": "TARDIS Engine", "engine_top": "TARDIS Engine Drum", "fuel_hatch": "Fuel Hatch",
         "water_inlet": "Water Inlet", "steam_outlet": "Steam Outlet", "drive_input": "Drive Input",
         "drive_output": "Drive Output"}
PORTS = ("fuel_hatch", "water_inlet", "steam_outlet", "drive_input", "drive_output")

COPPER = (178, 98, 71)
COPPER_L = (214, 123, 91)
COPPER_D = (154, 80, 56)
COPPER_DD = (112, 58, 42)
BRASS = (206, 160, 90)
BRASS_L = (247, 203, 108)
BRASS_D = (158, 105, 71)
IRON = (86, 74, 61)
IRON_L = (115, 92, 77)
IRON_D = (60, 50, 42)
IRON_DD = (38, 32, 28)
ANDESITE = (132, 134, 130)
ANDESITE_L = (162, 164, 158)
ANDESITE_D = (98, 100, 97)
FIRE = (255, 170, 60)
FIRE_L = (255, 230, 140)
FIRE_D = (214, 90, 30)
EMBER = (140, 40, 20)
WATER = (60, 110, 200)
STEAM = (200, 60, 50)
CLEAR = (0, 0, 0, 0)


def rgba(c):
    return c if len(c) == 4 else c + (255,)


# ------------------------------------------------------------------ textures, drawn at the face's own size
def plate(w, h, base, light, dark, deep, seam=16, rivets=True):
    """Riveted plate: seams every `seam` texels both ways, a rivet row beside each, light from the top left."""
    im = Image.new("RGBA", (w, h), rgba(base))
    for y in range(h):
        for x in range(w):
            c = base
            if x % seam == 0 or y % seam == 0:
                c = deep
            elif x % seam == 1 or y % seam == 1:
                c = light
            elif x % seam == seam - 1 or y % seam == seam - 1:
                c = dark
            elif ((x * 7 + y * 13) % 29) == 0:
                c = dark                                            # a little wear
            im.putpixel((x, y), rgba(c))
    if rivets:
        for y in range(h):
            for x in range(w):
                if (y % seam == 3 and x % 4 == 2 and x % seam not in (0, 1, seam - 1)) or \
                        (x % seam == 3 and y % 4 == 2 and y % seam not in (0, 1, seam - 1)):
                    im.putpixel((x, y), rgba(light))
                    if x + 1 < w and y + 1 < h:
                        im.putpixel((x + 1, y + 1), rgba(dark))
    return im


def band(w, h):
    """A brass band: lit top edge, shadowed bottom, rivets along the middle."""
    im = Image.new("RGBA", (w, h), rgba(BRASS))
    for x in range(w):
        im.putpixel((x, 0), rgba(BRASS_L))
        im.putpixel((x, h - 1), rgba(BRASS_D))
        if h > 3 and x % 5 == 2:
            im.putpixel((x, h // 2), rgba(BRASS_L))
            im.putpixel((x, h // 2 + 1 if h // 2 + 1 < h - 1 else h // 2), rgba(BRASS_D))
    return im


def fire(w, h):
    """The open firebox mouth: a dark firebox lit from below, and a bed of coals at the bottom, lump by lump."""
    import random
    rnd = random.Random(7)
    im = Image.new("RGBA", (w, h))
    bed = int(h * 0.45)
    for y in range(h):
        t = y / max(1, h - 1)
        for x in range(w):
            glow = max(0.0, (t - 0.2) / 0.8)                       # the inside walls, lit more near the coals
            c = tuple(int(IRON_DD[i] + (FIRE_D[i] - IRON_DD[i]) * glow * 0.6) for i in range(3))
            im.putpixel((x, y), rgba(c))
    lumps = [(rnd.uniform(0, w), rnd.uniform(h - bed, h + 1), rnd.uniform(1.3, 2.6), rnd.random()) for _ in range(w)]
    for y in range(h - bed, h):
        for x in range(w):
            near = min(lumps, key=lambda l: ((x - l[0]) / l[2]) ** 2 + (y - l[1]) ** 2)
            edge = ((x - near[0]) / near[2]) ** 2 + (y - near[1]) ** 2 > near[2] ** 2 * 0.7
            heat = near[3] * 0.6 + (y - (h - bed)) / bed * 0.5
            c = EMBER if edge else FIRE_L if heat > 0.85 else FIRE if heat > 0.55 else FIRE_D if heat > 0.3 else EMBER
            im.putpixel((x, y), rgba(c))
    return im


def door(w, h):
    """The firebox door, iron with a brass rim and air slots."""
    if w < 4 or h < 4:
        return plate(w, h, IRON, IRON_L, IRON_D, IRON_DD, rivets=False)
    im = plate(w, h, IRON, IRON_L, IRON_D, IRON_DD, seam=64, rivets=False)
    for y in range(h):
        for x in range(w):
            if x in (0, w - 1) or y in (0, h - 1):
                im.putpixel((x, y), rgba(BRASS_D if x == w - 1 or y == h - 1 else BRASS_L))
            elif 3 <= y <= h - 6 and x % 3 == 1 and 2 <= x <= w - 3:
                im.putpixel((x, y), rgba(IRON_DD))
    im.putpixel((w - 3, h // 2), rgba(BRASS_L))                    # the latch
    return im


def gauge(w, h):
    im = Image.new("RGBA", (w, h), CLEAR)
    c = ((w - 1) / 2, (h - 1) / 2)
    for y in range(h):
        for x in range(w):
            r = math.hypot(x - c[0], y - c[1])
            if r <= w / 2:
                im.putpixel((x, y), rgba(BRASS_D if r > w / 2 - 1 else BRASS if r > w / 2 - 2 else (236, 228, 205)))
    for t in range(0, int(w / 2 - 2)):
        im.putpixel((int(c[0] + t * 0.6), int(c[1] - t * 0.7)), rgba(STEAM))      # the needle
    return im


def grille(w, h):
    im = Image.new("RGBA", (w, h), rgba(IRON_DD))
    for y in range(h):
        for x in range(w):
            if x % 3 == 0:
                im.putpixel((x, y), rgba(IRON_L))
    return im


def shaft_face(w, h, out):
    """Andesite casing face with a shaft opening and a brass arrow: in points in, out points out."""
    im = plate(w, h, ANDESITE, ANDESITE_L, ANDESITE_D, ANDESITE_D, seam=16, rivets=False)
    c = (w - 1) / 2
    for y in range(h):
        for x in range(w):
            r = math.hypot(x - c, y - (h - 1) / 2)
            if r < 3:
                im.putpixel((x, y), rgba(IRON_DD))
            elif r < 4.2:
                im.putpixel((x, y), rgba(BRASS))
    for i in range(3):                                              # the arrow under the hole
        y = h - 4 + (i if out else -i) - (0 if out else -2)
        for x in range(int(c) - i, int(c) + i + 2):
            if 0 <= y < h:
                im.putpixel((x, y), rgba(BRASS_L))
    return im


def tag(w, h, colour):
    im = Image.new("RGBA", (w, h), rgba(colour))
    for x in range(w):
        im.putpixel((x, 0), rgba(tuple(min(255, v + 40) for v in colour)))
    return im


def wheel(w, h):
    """A valve hand wheel seen from above: brass rim, four spokes, cut out between."""
    im = Image.new("RGBA", (w, h), CLEAR)
    c = (w - 1) / 2
    for y in range(h):
        for x in range(w):
            r = math.hypot(x - c, y - c)
            if w / 2 - 2 <= r <= w / 2 - 0.5 or (r < w / 2 - 1 and (abs(x - c) < 1 or abs(y - c) < 1)):
                im.putpixel((x, y), rgba(BRASS_L if (x + y) % 5 else BRASS))
    return im


KINDS = {
    "copper": lambda w, h: plate(w, h, COPPER, COPPER_L, COPPER_D, COPPER_DD),
    "iron": lambda w, h: plate(w, h, IRON, IRON_L, IRON_D, IRON_DD),
    "andesite": lambda w, h: plate(w, h, ANDESITE, ANDESITE_L, ANDESITE_D, ANDESITE_D, rivets=False),
    "band": band, "fire": fire, "door": door, "gauge": gauge, "grille": grille,
    "shaft_in": lambda w, h: shaft_face(w, h, False), "shaft_out": lambda w, h: shaft_face(w, h, True),
    "water_tag": lambda w, h: tag(w, h, WATER), "steam_tag": lambda w, h: tag(w, h, STEAM), "wheel": wheel,
    "hatch_mouth": lambda w, h: grille(w, h),
}
WRITTEN = set()


def tex(kind, w, h):
    w, h = max(1, round(w)), max(1, round(h))
    name = f"{kind}_{w}x{h}"
    if name not in WRITTEN:
        KINDS[kind](w, h).save(os.path.join(TEX, name + ".png"))
        WRITTEN.add(name)
    return f"tardis_rb:block/engine/{name}"


# ------------------------------------------------------------------ model elements
def box(frm, to, kinds, rot=None, light=False, skip=()):
    """An element whose faces take a texture kind each (`kinds`: one kind, or a dict per face with 'side' as the
    default), drawn at the face's size."""
    if isinstance(kinds, str):
        kinds = {"side": kinds}
    dx, dy, dz = (to[i] - frm[i] for i in range(3))
    size = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
    faces = {}
    for f, (w, h) in size.items():
        if f in skip or w <= 0 or h <= 0:
            continue
        k = kinds.get(f, kinds.get("side"))
        if k is None:
            continue
        faces[f] = {"texture": "#" + texref(tex(k, w, h)), "uv": [0, 0, 16, 16]}
    if not faces:
        return None
    e = {"from": list(frm), "to": list(to), "faces": faces}
    if rot:
        e["rotation"] = rot
    if light:
        e["neoforge_data"] = {"block_light": 15, "sky_light": 15}
    return e


TEXREFS = {}


def texref(t):
    if t not in TEXREFS:
        TEXREFS[t] = f"t{len(TEXREFS)}"
    return TEXREFS[t]


def model(elements):
    textures = {v: k for k, v in TEXREFS.items()}
    textures["particle"] = next(iter(TEXREFS)) if TEXREFS else "minecraft:block/iron_block"
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": textures,
            "elements": [e for e in elements if e]}


def octagon(y0, y1, a, kinds, cx=8, cz=8):
    """A drum section, an octagon `a` from its axis to each flat side: eight slabs, one per side (a slab facing a
    main direction turned 0 or 45 degrees reaches every side), and a cap of two squares inside it, top and bottom.
    Turning whole squares would make an eight-pointed star."""
    if isinstance(kinds, str):
        kinds = {"side": kinds}
    side = kinds.get("side")
    s = 2 * a * math.tan(math.pi / 8)
    d = max(3.0, 0.3 * a)
    e = []
    slabs = {"south": ((cx - s / 2, y0, cz + a - d), (cx + s / 2, y1, cz + a)),
             "north": ((cx - s / 2, y0, cz - a), (cx + s / 2, y1, cz - a + d)),
             "east": ((cx + a - d, y0, cz - s / 2), (cx + a, y1, cz + s / 2)),
             "west": ((cx - a, y0, cz - s / 2), (cx - a + d, y1, cz + s / 2))}
    for face, (frm, to) in slabs.items():
        k = {face: side, "up": kinds.get("up", side), "down": kinds.get("down", side)}
        e.append(box(frm, to, k))
        if face in ("south", "north"):
            for angle in (45, -45):
                e.append(box(frm, to, k, rot={"origin": [cx, y0, cz], "axis": "y", "angle": angle}))
    q = 0.75 * a
    cap = {"up": kinds.get("up", side), "down": kinds.get("down", side), "side": None}
    for angle in (0, 45):
        e.append(box((cx - q, y0, cz - q), (cx + q, y1, cz + q), cap,
                     rot={"origin": [cx, y0, cz], "axis": "y", "angle": angle} if angle else None))
    return e


def engine():
    """The firebox on the pit floor (y 0 = the pit floor, 32 = the lower deck's floor, a block up from it)."""
    e = []
    e.append(box((-14, 0, -14), (30, 2, 30), "iron"))                      # the plinth
    e.append(box((-12, 2, -12), (28, 22, 28), {"side": "iron", "up": None}))  # the firebox
    e.append(box((-1, 3, 28), (17, 18, 28.5), "fire", light=True))      # the mouth, glowing
    e.append(box((-1, 1, 28), (17, 2.5, 28.5), "grille", light=True))   # the ash grate
    e.append(box((17, 3, 28.5), (31, 18, 29.5), {"side": "iron", "south": "door", "north": "door"},
                 rot={"origin": [17, 3, 28.5], "axis": "y", "angle": -45}))        # the door, swung open
    e.extend(octagon(22, 26, 21, "band"))                               # the collar
    e.extend(octagon(26, 32, 20, {"side": "copper", "down": None, "up": None}))   # the drum's foot
    return model(e)


def engine_top():
    """The drum (y 0 = the lower deck's floor + 1, 32 = the grating's underside)."""
    e = []
    e.extend(octagon(0, 8, 20, {"side": "copper", "down": None, "up": None}))
    e.extend(octagon(8, 11, 21, "band"))
    e.extend(octagon(11, 20, 20, {"side": "copper", "down": None}))
    e.extend(octagon(20, 24, 15, {"side": "copper", "down": None}))     # the dome, stepped in
    e.extend(octagon(24, 26, 9, {"side": "band", "down": None}))
    e.append(box((5, 26, 1), (11, 32, 7), {"side": "copper", "down": None, "up": None}))   # the flue, to the column
    e.append(box((4, 30, 0), (12, 31, 8), "band"))
    e.append(box((2, 2, 28.5), (14, 14, 29), {"south": "gauge", "side": None}))   # the pressure gauge
    return model(e)


def port(kind):
    """A port, its front on the north side (the blockstate turns it to its facing)."""
    e = []
    if kind == "fuel_hatch":
        e.append(box((1, 0, 1), (15, 11, 15), {"side": "iron", "north": "iron"}))
        e.append(box((0, 11, 0), (16, 13, 16), "band"))
        e.append(box((2, 13, 2), (14, 16, 14), {"side": "iron", "up": "hatch_mouth"}))
        e.append(box((4, 3, 0.5), (12, 9, 1), {"north": "door", "side": None}))
    elif kind in ("water_inlet", "steam_outlet"):
        e.append(box((2, 0, 2), (14, 3, 14), "iron"))
        e.append(box((3, 3, 3), (13, 12, 13), {"side": "copper"}))
        e.append(box((5, 5, -0.01), (11, 11, 3), {"side": "copper"}))    # the pipe out of the front
        e.append(box((4, 4, 0), (12, 12, 1), "band"))                   # its flange
        e.append(box((3, 7, 13), (13, 9, 14), {"side": "water_tag" if kind == "water_inlet" else "steam_tag"}))
        if kind == "water_inlet":
            e.append(box((7, 12, 7), (9, 14, 9), "band"))
            e.append(box((3, 14, 3), (13, 14.5, 13), {"up": "wheel", "down": "wheel", "side": None}))
        else:
            e.append(box((6, 12, 6), (10, 16, 10), {"side": "band"}))   # the relief valve
            e.append(box((5, 15, 5), (11, 16, 11), "band"))
    else:
        out = kind == "drive_output"
        e.append(box((0, 0, 0), (16, 16, 16), {"side": "andesite", "north": "shaft_out" if out else "shaft_in"}))
        e.append(box((-0.01, 13, -0.01), (16.01, 14, 16.01), {"side": "band", "up": None, "down": None}))
    return model(e)


ROT = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270}}


def write(name, m):
    with open(os.path.join(MODELS, name + ".json"), "w") as f:
        json.dump(m, f, indent=2)


def main():
    for d in (TEX, MODELS):
        os.makedirs(d, exist_ok=True)
        for f in os.listdir(d):
            os.remove(os.path.join(d, f))
    for name, fn in (("engine", engine), ("engine_top", engine_top)):
        TEXREFS.clear()
        write(name, fn())
        with open(os.path.join(ASSETS, "blockstates", name + ".json"), "w") as f:
            json.dump({"variants": {"": {"model": f"tardis_rb:block/engine/{name}"}}}, f, indent=2)
    for p in PORTS:
        TEXREFS.clear()
        write(p, port(p))
        with open(os.path.join(ASSETS, "blockstates", p + ".json"), "w") as f:
            json.dump({"variants": {f"facing={d}": dict({"model": f"tardis_rb:block/engine/{p}"}, **r)
                                    for d, r in ROT.items()}}, f, indent=2)
    for n in NAMES:
        with open(os.path.join(ASSETS, "models", "item", n + ".json"), "w") as f:
            json.dump({"parent": f"tardis_rb:block/engine/{n}"}, f, indent=2)
    path = os.path.join(ASSETS, "lang", "en_us.json")
    lang = json.load(open(path))
    for k, v in NAMES.items():
        lang[f"block.tardis_rb.{k}"] = v
    with open(path, "w") as f:
        json.dump(lang, f, indent=2, ensure_ascii=False)
        f.write("\n")
    print(f"engine room: {len(WRITTEN)} textures")


if __name__ == "__main__":
    main()
