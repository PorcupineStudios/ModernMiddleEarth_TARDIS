"""
The Create console room's own blocks (2026-12-09). Kayla turned down drawn single-block motifs ("i dont like the
blocks"), then big drawn pictures ("the cartoon art sucks"), so the room's look comes from Create's own decorative
blocks, and the only picture of ours left is the one Create has no block for: the exterior window you look out of
the police box through (door/Windows). Kayla: "this doesn't match the brown everywhere else. The window should
correspond to an exterior window. it needs to make logical sense". So it is the police box's own window seen from
inside, 3 panes across and 2 high (a pane per block), in the room's colours (picked from Create's weathered iron
block and copper casing, the colours only): a weathered-iron frame and glazing bars with a copper edge, its glass
open (the view out stands in the recess behind); further back, plain glass lit faintly (in flight).
One block, `block/ExteriorWindowBlock` (a `PanelBlock`: FACING, the side the picture is on, and PART, row by row
from the top left as you look at it). Each part is a hollow front plate. Writes blockstates, block and item models,
textures, lang names and tools/create_room/blocks.png.

Run from the repo root: python3 tardis/tools/create_room_blocks.py
"""
import json
import math
import os

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "tardis_rb")
TEX = os.path.join(ASSETS, "textures", "block", "create_room")
NAMES = {"exterior_window": "Exterior Window"}
SIZE = {"exterior_window": (3, 2)}
GONE = ("porthole", "cog_medallion", "firebox", "exterior_window_small")    # blocks Kayla turned down

# colours picked from Create's textures (railway casing, brass block, framed glass): the colours only, no pixels
IRON = (99, 82, 70)          # weathered iron block
IRON_L = (115, 92, 77)
IRON_D = (79, 65, 54)
IRON_DD = (60, 50, 42)
COPPER = (178, 98, 71)       # copper casing
COPPER_L = (214, 123, 91)
COPPER_D = (154, 80, 56)
GLASS = (196, 222, 232)
CLEAR = (0, 0, 0, 0)


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * max(0.0, min(1.0, t))) for i in range(3))


class Pic:
    def __init__(self, w, h):
        self.w, self.h = w * 16, h * 16
        self.img = Image.new("RGBA", (self.w, self.h))

    def put(self, x, y, c):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.img.putpixel((x, y), c if len(c) == 4 else c + (255,))

    def tiles(self, im=None):
        im = im or self.img
        return [im.crop((tx * 16, ty * 16, tx * 16 + 16, ty * 16 + 16))
                for ty in range(self.h // 16) for tx in range(self.w // 16)]


def box_window(w, h):
    """The police box's window from inside, w x h panes (a pane per block). Returns the front picture (glass cut
    out): a 3 px frame (copper edge, weathered iron) and 2 px glazing bars on the blocks' seams."""
    p = Pic(w, h)
    for y in range(p.h):
        for x in range(p.w):
            e = min(x, y, p.w - 1 - x, p.h - 1 - y)               # how far in from the picture's edge
            if e == 0:
                p.put(x, y, COPPER_L if x == 0 or y == 0 else COPPER_D)
            elif e == 1:
                p.put(x, y, COPPER)
            elif e == 2:
                p.put(x, y, IRON_L if x == 2 or y == 2 else IRON_D)
            elif e == 3:
                p.put(x, y, IRON_DD)                               # the frame's shadow on the glass edge
            elif x % 16 in (15, 0) or y % 16 in (15, 0):
                lit = x % 16 == 15 or y % 16 == 15                 # glazing bars: lit top/left, shadow bottom/right
                p.put(x, y, IRON_L if lit else IRON)
            else:
                p.put(x, y, CLEAR)
    for x, y in ((1, 1), (p.w - 2, 1), (1, p.h - 2), (p.w - 2, p.h - 2)):
        p.put(x, y, COPPER_L)                                      # rivets in the corners
    return p


def glass(w, h):
    """The glass far back in the recess: flat, with a few streaks, as Create's framed glass."""
    p = Pic(w, h)
    for y in range(p.h):
        for x in range(p.w):
            streak = (x - y) % 23 in (0, 1) and (x + y) % 5 != 0
            p.put(x, y, (226, 240, 246) if streak else GLASS)
    return p


FACES = ("north", "south", "east", "west", "up", "down")


def window_model(name, part):
    """The front plate (2 px, the ring with its glass cut out) and the lit glass 6 px back; the view out stands
    3 px back (door/Windows), in front of the glass."""
    t = f"tardis_rb:block/create_room/{name}_{part}"
    plate = {"from": [0, 0, 0], "to": [16, 16, 2],
             "faces": dict({f: {"texture": "#side", "cullface": f} for f in ("east", "west", "up", "down")},
                           north={"texture": "#front", "cullface": "north"}, south={"texture": "#front"})}
    glass = {"from": [0, 0, 6], "to": [16, 16, 6], "faces": {"north": {"texture": "#glass"}},
             "neoforge_data": {"block_light": 15, "sky_light": 15}}
    back = {"from": [0, 0, 6], "to": [16, 16, 16],
            "faces": {f: {"texture": "#side", "cullface": f} for f in ("south", "east", "west", "up", "down")}}
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": "tardis_rb:block/create_room/iron", "front": t,
                         "glass": f"tardis_rb:block/create_room/{name}_glass_{part}",
                         "side": "tardis_rb:block/create_room/iron"},
            "elements": [plate, glass, back]}


# blockstate turns for a model whose picture is on its north face
ROT = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270}, "down": {"x": 90}, "up": {"x": 270}}


def main():
    os.makedirs(TEX, exist_ok=True)
    mdir = os.path.join(ASSETS, "models", "block", "create_room")
    os.makedirs(mdir, exist_ok=True)
    for d in (TEX, mdir):
        for f in os.listdir(d):
            os.remove(os.path.join(d, f))
    for old in GONE:
        for path in (os.path.join(ASSETS, "blockstates", old + ".json"),
                     os.path.join(ASSETS, "models", "item", old + ".json")):
            if os.path.exists(path):
                os.remove(path)
    iron = Image.new("RGBA", (16, 16), IRON_D + (255,))
    iron.save(os.path.join(TEX, "iron.png"))
    sheet = Image.new("RGBA", (48 * 5 + 16, 32 * 5 + 16), (30, 30, 30, 255))
    sx = 8
    for name, (w, h) in SIZE.items():
        front, back = box_window(w, h), glass(w, h)
        for i, (im, gl) in enumerate(zip(front.tiles(), back.tiles())):
            im.save(os.path.join(TEX, f"{name}_{i}.png"))
            gl.save(os.path.join(TEX, f"{name}_glass_{i}.png"))
            with open(os.path.join(mdir, f"{name}_{i}.json"), "w") as f:
                json.dump(window_model(name, i), f, indent=2)
        n = w * h
        variants = {f"facing={facing},part={i}": dict(
            {"model": f"tardis_rb:block/create_room/{name}_{min(i, n - 1)}"}, **rot)
            for facing, rot in ROT.items() for i in range(25)}
        with open(os.path.join(ASSETS, "blockstates", name + ".json"), "w") as f:
            json.dump({"variants": variants}, f, indent=2)
        with open(os.path.join(ASSETS, "models", "item", name + ".json"), "w") as f:
            json.dump({"parent": f"tardis_rb:block/create_room/{name}_{(h // 2) * w + w // 2}"}, f, indent=2)
        bg = Image.new("RGBA", front.img.size, (120, 170, 210, 255))   # what the open window shows, for the sheet
        bg.alpha_composite(front.img)
        sheet.paste(bg.resize((front.w * 5, front.h * 5), Image.NEAREST), (sx, 8))
        sx += front.w * 5 + 8
    path = os.path.join(ASSETS, "lang", "en_us.json")
    lang = json.load(open(path))
    for old in GONE:
        lang.pop(f"block.tardis_rb.{old}", None)
    for k, v in NAMES.items():
        lang[f"block.tardis_rb.{k}"] = v
    with open(path, "w") as f:
        json.dump(lang, f, indent=2, ensure_ascii=False)
        f.write("\n")
    sheet.save(os.path.join(HERE, "create_room", "blocks.png"))
    print("create room blocks written")


if __name__ == "__main__":
    main()
