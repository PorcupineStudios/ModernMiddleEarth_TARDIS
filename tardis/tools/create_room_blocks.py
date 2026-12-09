"""
The Create console room's own blocks (2026-12-09). Kayla turned down drawn single-block motifs ("i dont like the
blocks"), then big drawn pictures ("the cartoon art sucks"), so the room's look comes from Create's own decorative
blocks, and the only picture of ours left is the one Create has no block for: the exterior window, a porthole you
look out of the police box through (door/Windows). It is drawn the way Create draws its casings (railway casing's
dark slate inside a brass frame, flat colour bands with a 1 px light and dark edge, no gradients), in colours picked
from Create's brass, railway casing and framed glass:
  - exterior_window (5 x 5) and exterior_window_small (3 x 3): a riveted brass porthole ring with a cross mullion,
    its glass open (the view out stands in the recess behind); further back, plain glass lit faintly (in flight).
One block per size, `block/ExteriorWindowBlock` (a `PanelBlock`: FACING, the side the picture is on, and PART, row
by row from the top left as you look at it). Each part is a hollow front plate. Writes blockstates, block and item
models, textures, lang names and tools/create_room/blocks.png.

Run from the repo root: python3 tardis/tools/create_room_blocks.py
"""
import json
import math
import os

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "tardis_rb")
TEX = os.path.join(ASSETS, "textures", "block", "create_room")
NAMES = {"exterior_window": "Exterior Window", "exterior_window_small": "Small Exterior Window"}
SIZE = {"exterior_window": (5, 5), "exterior_window_small": (3, 3)}

# colours picked from Create's textures (railway casing, brass block, framed glass): the colours only, no pixels
SLATE = (48, 54, 57)
SLATE_L = (62, 70, 74)
SLATE_D = (36, 40, 43)
BRASS = (206, 160, 90)
BRASS_L = (247, 203, 108)
BRASS_M = (158, 105, 71)
BRASS_D = (114, 71, 49)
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


def porthole(blocks):
    """A porthole over blocks x blocks, in Create's casing style. Returns the front picture (glass cut out)."""
    p = Pic(blocks, blocks)
    n = p.w
    c = (n - 1) / 2
    ring_out, ring_in = n / 2 - 2.5, n / 2 - 2.5 - (4 if blocks == 3 else 6)
    for y in range(n):
        for x in range(n):
            # the casing: a 2 px brass frame round slate, like railway casing
            if x < 2 or y < 2 or x >= n - 2 or y >= n - 2:
                outer = x == 0 or y == 0 or x == n - 1 or y == n - 1
                col = BRASS_D if outer else (BRASS_L if x < 2 or y < 2 else BRASS_M)
                if outer and (x == 0 or y == 0):
                    col = BRASS_M
                p.put(x, y, col)
                continue
            dx, dy = x - c, y - c
            r = math.hypot(dx, dy)
            if r > ring_out + 0.5:
                p.put(x, y, SLATE_L if (x + y) % 7 == 0 and False else SLATE)
            elif r > ring_out - 0.5:
                p.put(x, y, BRASS_D)                                  # the ring's outline
            elif r > ring_in + 0.5:
                # flat brass, lit edge on the upper left, shadow on the lower right
                if r > ring_out - 1.5:
                    p.put(x, y, BRASS_L if dx + dy < 0 else BRASS_M)
                elif r < ring_in + 1.5:
                    p.put(x, y, BRASS_M if dx + dy < 0 else BRASS_L)
                else:
                    p.put(x, y, BRASS)
            elif r > ring_in - 0.5:
                p.put(x, y, BRASS_D)                                  # the inner outline
            elif abs(dx) < 1 or abs(dy) < 1:
                p.put(x, y, BRASS if not (abs(dx) < 1 and abs(dy) < 1) else BRASS_L)   # the cross mullion
            else:
                p.put(x, y, CLEAR)
    # rivets on the ring: a light pixel over a dark one
    k = 8 if blocks == 3 else 12
    rr = (ring_out + ring_in) / 2
    for i in range(k):
        a = 2 * math.pi * i / k + math.pi / k
        x, y = round(c + rr * math.cos(a)), round(c + rr * math.sin(a))
        p.put(x, y, BRASS_L)
        p.put(x + 1, y + 1, BRASS_D)
    # slate corners: one rivet in each
    for x, y in ((3, 3), (n - 5, 3), (3, n - 5), (n - 5, n - 5)):
        p.put(x, y, SLATE_L)
        p.put(x + 1, y + 1, SLATE_D)
    return p


def glass(blocks):
    """The glass far back in the recess: flat, with a few streaks, as Create's framed glass."""
    p = Pic(blocks, blocks)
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
    for old in ("porthole", "cog_medallion", "firebox"):                 # the drawn blocks Kayla turned down
        for path in (os.path.join(ASSETS, "blockstates", old + ".json"),
                     os.path.join(ASSETS, "models", "item", old + ".json")):
            if os.path.exists(path):
                os.remove(path)
    iron = Image.new("RGBA", (16, 16), SLATE + (255,))
    iron.save(os.path.join(TEX, "iron.png"))
    sheet = Image.new("RGBA", (80 * 5 + 48 * 5 + 24, 80 * 5 + 16), (30, 30, 30, 255))
    sx = 8
    for name, (w, h) in SIZE.items():
        front, back = porthole(w), glass(w)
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
    for old in ("porthole", "cog_medallion", "firebox"):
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
