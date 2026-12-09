"""
The Create console room's own decorative blocks (2026-12-09, from docs/plans/console-room-research.md: the room needs
a lit motif of its own, as the show's rooms have the roundel). Kayla (2026-12-09): "i dont like the blocks. maybe they
should be multi-block textures", so each is one big picture laid over several blocks (16 px a block):
  - porthole (3 x 3): a riveted brass porthole with spoked mullions, its glass lit pale storm-blue (the roundel).
  - exterior_window (3 x 3): the same porthole with its glass open; the view out of the police box stands in the
    recess behind it (door/Windows), lit glass further back shows in flight.
  - cog_medallion (3 x 3): a brass cog set in iron, lit amber from behind between its spokes.
  - firebox (3 x 2): a boiler's firebox door, its grate glowing.
One block per picture, `block/PanelBlock`: FACING (the side the picture is on, all six) and PART (row by row from the
top left as you look at it). Each part is a full cube (the window: a hollow front plate) with a full-bright overlay
element for its lit pixels (neoforge_data block_light 15), so shader packs treat it as an ordinary cutout block.
Textures are drawn here (our own art, nothing from Create). Writes blockstates, block and item models, textures,
lang names and tools/create_room/blocks.png.

Run from the repo root: python3 tardis/tools/create_room_blocks.py
"""
import json
import math
import os

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "tardis_rb")
TEX = os.path.join(ASSETS, "textures", "block", "create_room")
NAMES = {"porthole": "Porthole", "exterior_window": "Exterior Window", "cog_medallion": "Cog Medallion",
         "firebox": "Firebox Door"}
SIZE = {"porthole": (3, 3), "exterior_window": (3, 3), "cog_medallion": (3, 3), "firebox": (3, 2)}

IRON = (58, 56, 55)
IRON_D = (36, 35, 35)
IRON_L = (84, 80, 76)
BRASS = (196, 150, 74)
BRASS_D = (124, 86, 38)
BRASS_L = (240, 204, 128)
CLEAR = (0, 0, 0, 0)


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * max(0.0, min(1.0, t))) for i in range(3))


def metal(base, lit, dark, nx, ny):
    """Shade a surface whose normal leans (nx, ny) in the picture: light from the top left."""
    d = -(nx + ny) * 0.7
    return mix(base, lit, d) if d > 0 else mix(base, dark, -d)


class Pic:
    def __init__(self, w, h):
        self.w, self.h = w * 16, h * 16
        self.img = Image.new("RGBA", (self.w, self.h))
        self.glow = Image.new("RGBA", (self.w, self.h), CLEAR)

    def put(self, x, y, c, glow=False):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.img.putpixel((x, y), c if len(c) == 4 else c + (255,))
            if glow:
                self.glow.putpixel((x, y), c + (255,))

    def plate(self):
        """Iron plating: a bevelled edge round the whole picture, corner rivets."""
        for y in range(self.h):
            for x in range(self.w):
                c = IRON
                if (x * 7 + y * 13) % 11 == 0 or (x * 3 + y * 5) % 17 == 0:
                    c = tuple(v - 4 for v in IRON)
                if x == 0 or y == 0:
                    c = IRON_L
                elif x == self.w - 1 or y == self.h - 1:
                    c = IRON_D
                self.put(x, y, c)
        for x, y in ((2, 2), (self.w - 4, 2), (2, self.h - 4), (self.w - 4, self.h - 4)):
            self.rivet(x, y)

    def rivet(self, x, y):
        self.put(x, y, BRASS_L)
        self.put(x + 1, y, BRASS)
        self.put(x, y + 1, BRASS)
        self.put(x + 1, y + 1, BRASS_D)

    def tiles(self, layer):
        im = self.img if layer == "img" else self.glow
        return [im.crop((tx * 16, ty * 16, tx * 16 + 16, ty * 16 + 16))
                for ty in range(self.h // 16) for tx in range(self.w // 16)]


def porthole(open_glass=False):
    p = Pic(3, 3)
    p.plate()
    cx = cy = 23.5
    for y in range(48):
        for x in range(48):
            dx, dy = x - cx, y - cy
            r = math.hypot(dx, dy)
            nx, ny = (dx / r, dy / r) if r else (0, 0)
            a = math.degrees(math.atan2(dy, dx)) % 360
            if r < 15.5:
                spoke = abs(((a + 22.5) % 45) - 22.5) * math.pi / 180 * r < 0.75 and r > 4.5
                if r < 2.2:
                    p.put(x, y, BRASS_L if dx + dy < 0 else BRASS)
                elif r < 4.6:
                    p.put(x, y, metal(BRASS, BRASS_L, BRASS_D, nx, ny))
                elif spoke or 9.6 < r < 10.6:
                    p.put(x, y, BRASS)                                         # the mullions
                elif open_glass:
                    p.put(x, y, CLEAR)
                else:
                    t = y / 47
                    c = (int(206 - 90 * t), int(226 - 70 * t), int(232 - 50 * t))
                    if -14 < dx < -4 and -14 < dy < -4 and abs(dx - dy) < 1.6:
                        c = (246, 250, 250)                                    # a glint on the glass
                    p.put(x, y, c, glow=True)
            elif r < 17.0:
                p.put(x, y, metal(BRASS_D, BRASS, IRON_D, -nx, -ny))          # the bezel, sunk
            elif r < 22.8:
                p.put(x, y, BRASS_D if r > 22.0 else metal(BRASS, BRASS_L, BRASS_D, nx, ny))   # the ring, domed
    for k in range(16):
        a = math.radians(k * 22.5 + 11.25)
        p.rivet(round(cx + 19.9 * math.cos(a) - 0.5), round(cy + 19.9 * math.sin(a) - 0.5))
    return p


def cog_medallion():
    p = Pic(3, 3)
    p.plate()
    cx = cy = 23.5
    for y in range(48):
        for x in range(48):
            dx, dy = x - cx, y - cy
            r = math.hypot(dx, dy)
            nx, ny = (dx / r, dy / r) if r else (0, 0)
            a = math.atan2(dy, dx)
            phase = (math.degrees(a) % 30) / 30
            tooth = abs(phase - 0.5) < (0.27 - 0.08 * max(0, (r - 18) / 4))   # 12 teeth, narrower at the tip
            if r < 2.6:
                p.put(x, y, IRON_D if r < 1.4 else IRON_L)                     # the bolt
            elif r < 5.6:
                p.put(x, y, metal(BRASS, BRASS_L, BRASS_D, nx, ny))           # the hub
            elif r < 13.0:
                spoke = abs(((math.degrees(a) + 30) % 60) - 30) * math.pi / 180 * r < 1.7
                if spoke:
                    p.put(x, y, metal(BRASS, BRASS_L, BRASS_D, -ny, nx))
                else:
                    heat = 1 - (r - 5.6) / 7.4
                    p.put(x, y, mix((214, 108, 30), (255, 206, 110), heat), glow=True)   # lit from behind
            elif r < 17.5:
                p.put(x, y, metal(BRASS, BRASS_L, BRASS_D, nx, ny) if r > 13.8 else BRASS_D)   # the rim
            elif r < 22.0 and tooth:
                p.put(x, y, metal(BRASS, BRASS_L, BRASS_D, nx, ny) if r < 21.3 else BRASS_D)
            elif r < 23.0 and tooth:
                p.put(x, y, IRON_D)                                            # the tooth's shadow
    return p


def firebox():
    p = Pic(3, 2)
    p.plate()
    x0, x1, y0, y1 = 7, 40, 5, 29
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            e = math.hypot((x - 23.5) / 16.5, (y - (y0 + 6)) / 6)
            if y < y0 + 6 and e > 1:
                continue                                                       # the arched top
            if x in (x0, x0 + 1, x1 - 1, x1) or y in (y1 - 1, y1) or (y < y0 + 8 and e > 0.86):
                p.put(x, y, BRASS if x < 24 and y < 16 else BRASS_D)
            elif (x - x0) % 4 == 2 and y0 + 6 <= y <= y1 - 4:
                heat = (y - y0) / (y1 - y0)
                p.put(x, y, mix((255, 210, 90), (230, 70, 20), 1 - heat), glow=True)   # the grate
            else:
                p.put(x, y, metal(IRON, IRON_L, IRON_D, 0, -0.4 if y < 16 else 0.4))
    for x in range(x0 + 2, x1 - 1, 5):
        p.rivet(x, y1 - 1)
    for y in range(14, 19):
        for x in range(x1 + 2, x1 + 5):
            p.put(x, y, BRASS_L if y == 14 else BRASS)                         # the latch
    return p


FACES = ("north", "south", "east", "west", "up", "down")


def solid_model(name, part):
    t = f"tardis_rb:block/create_room/{name}_{part}"
    body = {"from": [0, 0, 0], "to": [16, 16, 16],
            "faces": {f: {"texture": "#front" if f == "north" else "#side", "cullface": f} for f in FACES}}
    glow = {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {"north": {"texture": "#glow", "cullface": "north"}},
            "neoforge_data": {"block_light": 15, "sky_light": 15}}
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": t, "front": t, "glow": t + "_glow", "side": "tardis_rb:block/create_room/iron"},
            "elements": [body, glow]}


def window_model(part):
    """The front plate (2 px, the ring with its glass cut out) and the lit glass 6 px back; the view out stands
    3 px back (door/Windows), in front of the glass."""
    t = f"tardis_rb:block/create_room/exterior_window_{part}"
    plate = {"from": [0, 0, 0], "to": [16, 16, 2],
             "faces": dict({f: {"texture": "#side", "cullface": f} for f in ("east", "west", "up", "down")},
                           north={"texture": "#front", "cullface": "north"}, south={"texture": "#front"})}
    glass = {"from": [0, 0, 6], "to": [16, 16, 6], "faces": {"north": {"texture": "#glass"}},
             "neoforge_data": {"block_light": 15, "sky_light": 15}}
    back = {"from": [0, 0, 6], "to": [16, 16, 16],
            "faces": {f: {"texture": "#side", "cullface": f} for f in ("south", "east", "west", "up", "down")}}
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": "tardis_rb:block/create_room/iron", "front": t,
                         "glass": f"tardis_rb:block/create_room/exterior_window_glass_{part}",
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
    iron = Image.new("RGBA", (16, 16), IRON + (255,))
    for i in range(16):
        iron.putpixel((i, 0), IRON_L + (255,))
        iron.putpixel((i, 15), IRON_D + (255,))
    iron.save(os.path.join(TEX, "iron.png"))
    pics = {"porthole": porthole(), "exterior_window": porthole(open_glass=True), "cog_medallion": cog_medallion(),
            "firebox": firebox()}
    glass = porthole().tiles("glow")
    for name, pic in pics.items():
        imgs, glows = pic.tiles("img"), pic.tiles("glow")
        for i, (im, gl) in enumerate(zip(imgs, glows)):
            im.save(os.path.join(TEX, f"{name}_{i}.png"))
            if name == "exterior_window":
                glass[i].save(os.path.join(TEX, f"exterior_window_glass_{i}.png"))
                model = window_model(i)
            else:
                gl.save(os.path.join(TEX, f"{name}_{i}_glow.png"))
                model = solid_model(name, i)
            with open(os.path.join(mdir, f"{name}_{i}.json"), "w") as f:
                json.dump(model, f, indent=2)
        # PART runs 0..8 for every picture; a smaller one's spare parts show its last piece
        variants = {f"facing={facing},part={i}": dict(
            {"model": f"tardis_rb:block/create_room/{name}_{min(i, len(imgs) - 1)}"}, **rot)
            for facing, rot in ROT.items() for i in range(9)}
        with open(os.path.join(ASSETS, "blockstates", name + ".json"), "w") as f:
            json.dump({"variants": variants}, f, indent=2)
        w, h = SIZE[name]
        with open(os.path.join(ASSETS, "models", "item", name + ".json"), "w") as f:
            json.dump({"parent": f"tardis_rb:block/create_room/{name}_{(h // 2) * w + w // 2}"}, f, indent=2)
    path = os.path.join(ASSETS, "lang", "en_us.json")
    lang = json.load(open(path))
    for k, v in NAMES.items():
        lang[f"block.tardis_rb.{k}"] = v
    with open(path, "w") as f:
        json.dump(lang, f, indent=2, ensure_ascii=False)
        f.write("\n")
    sheet = Image.new("RGBA", (4 * 296 + 16, 288 + 16), (30, 30, 30, 255))
    for i, name in enumerate(pics):
        im = pics[name].img
        bg = Image.new("RGBA", im.size, (120, 170, 210, 255))   # what the open window shows, for the sheet
        bg.alpha_composite(im)
        sheet.paste(bg.resize((im.width * 6, im.height * 6), Image.NEAREST), (8 + i * 296, 8))
    sheet.save(os.path.join(HERE, "create_room", "blocks.png"))
    print("create room blocks written")


if __name__ == "__main__":
    main()
