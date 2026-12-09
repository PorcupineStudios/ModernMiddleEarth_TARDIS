"""
The Create console room's own decorative blocks (2026-12-09, from docs/plans/console-room-research.md: the room needs
a lit motif of its own, as the show's rooms have the roundel). None of them does anything but give light:
  - porthole: a riveted brass porthole in a dark iron plate, its glass lit pale storm-blue (the room's roundel).
  - cog_medallion: a brass cog set in iron, lit amber from behind through its spokes and hub.
  - firebox: a boiler's firebox door, its grate glowing orange (the mock boiler in the engineer's nook).
Textures are drawn here (our own art, nothing from Create). Each block is a full cube with a full-bright overlay
element for the lit pixels (neoforge_data block_light 15, as the Capaldi roundels), so shader packs treat it as an
ordinary cutout block. Writes blockstates, block and item models, textures and lang names.

Run from the repo root: python3 tardis/tools/create_room_blocks.py
"""
import json
import math
import os

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "tardis_rb")
TEX = os.path.join(ASSETS, "textures", "block", "create_room")
NAMES = {"porthole": "Porthole", "cog_medallion": "Cog Medallion", "firebox": "Firebox Door",
         "exterior_window": "Exterior Window"}

IRON = (58, 56, 55)
IRON_D = (40, 39, 39)
IRON_L = (78, 75, 72)
BRASS = (196, 150, 74)
BRASS_D = (138, 98, 44)
BRASS_L = (236, 196, 116)


def plate(img, rivets=True):
    """Dark iron plate with a bevel and corner rivets."""
    for y in range(16):
        for x in range(16):
            c = IRON
            if x == 0 or y == 0:
                c = IRON_L
            elif x == 15 or y == 15:
                c = IRON_D
            elif (x * 7 + y * 13) % 11 == 0:
                c = tuple(v - 5 for v in IRON)
            img.putpixel((x, y), c + (255,))
    if rivets:
        for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
            img.putpixel((x, y), BRASS_L + (255,))


def porthole():
    img = Image.new("RGBA", (16, 16))
    glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    plate(img, rivets=False)
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            if r < 5.0:
                # storm glass: pale at the top, deeper teal below, a bright highlight
                t = (y - 2.5) / 10
                c = (int(200 - 80 * t), int(222 - 70 * t), int(228 - 50 * t))
                if 2 <= x <= 4 and 3 <= y <= 5 and x + y in (6, 7):
                    c = (245, 250, 250)
                if abs(x - y) == 0 and 4 < x < 11:
                    c = tuple(min(255, v + 12) for v in c)  # the window's cross bar catches light
                img.putpixel((x, y), c + (255,))
                glow.putpixel((x, y), c + (255,))
            elif r < 7.3:
                c = BRASS if r < 6.6 else BRASS_D
                if r < 5.6:
                    c = BRASS_D
                a = math.degrees(math.atan2(y - 7.5, x - 7.5))
                if 5.8 < r < 6.9 and round(a / 30) * 30 - 5 < a < round(a / 30) * 30 + 5:
                    c = BRASS_L  # rivets round the ring
                if y < 7.5 and 6.6 <= r < 7.3:
                    c = BRASS
                img.putpixel((x, y), c + (255,))
    return img, glow


def cog_medallion():
    img = Image.new("RGBA", (16, 16))
    glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    plate(img)
    amber = (255, 176, 70)
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            r = math.hypot(dx, dy)
            a = math.atan2(dy, dx)
            tooth = math.cos(a * 8) > 0.0
            c = None
            if r < 1.2:
                c = amber
            elif r < 2.3:
                c = BRASS_L
            elif r < 4.3:
                spoke = min(abs(dx), abs(dy)) < 0.9  # four spokes, the gaps lit from behind
                c = BRASS if spoke else amber
            elif r < 5.7:
                c = BRASS_L if dy < -1 else BRASS
            elif r < 7.4 and tooth:
                c = BRASS if dy < 0 else BRASS_D
            if c is None:
                continue
            img.putpixel((x, y), c + (255,))
            if c == amber:
                glow.putpixel((x, y), c + (255,))
    return img, glow


def firebox():
    img = Image.new("RGBA", (16, 16))
    glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    plate(img)
    for y in range(3, 14):
        for x in range(2, 14):
            c = BRASS_D if x in (2, 13) or y in (3, 13) else IRON_D
            if 4 <= y <= 11 and 3 <= x <= 12 and x % 2 == 0:
                heat = (255, 120 + (11 - y) * 12, 30 + (11 - y) * 6)
                c = heat
                glow.putpixel((x, y), c + (255,))
            img.putpixel((x, y), c + (255,))
    for x in range(4, 12):
        img.putpixel((x, 14), BRASS + (255,))  # the door's handle bar
    return img, glow


def exterior_window():
    """The ring of the porthole with its glass cut out (the view out stands in the recess behind), and the glass alone,
    set back, lit, which shows while there is no view (in flight)."""
    ring, glass = porthole()
    for y in range(16):
        for x in range(16):
            if math.hypot(x - 7.5, y - 7.5) < 5.0:
                ring.putpixel((x, y), (0, 0, 0, 0))
    back = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            t = y / 15
            back.putpixel((x, y), (int(150 - 70 * t), int(180 - 60 * t), int(196 - 40 * t), 255))
    return ring, back


def window_model():
    """Facing north (the front, toward the room): a 2 px ring plate, a 1 px liner round the recess, the glass 6 px
    back (lit). The view out is put 3 px back by door/Windows."""
    t = "tardis_rb:block/create_room/exterior_window"
    sides = {f: {"texture": "#ring", "cullface": f} for f in ("east", "west", "up", "down")}
    plate = {"from": [0, 0, 0], "to": [16, 16, 2],
             "faces": dict(sides, north={"texture": "#ring", "cullface": "north"}, south={"texture": "#ring"})}
    liner = []
    for a, b in (([2, 2, 2], [14, 3, 6]), ([2, 13, 2], [14, 14, 6]), ([2, 3, 2], [3, 13, 6]), ([13, 3, 2], [14, 13, 6])):
        liner.append({"from": a, "to": b, "faces": {f: {"texture": "#liner"} for f in ("north", "east", "west", "up",
                                                                                         "down")}})
    glass = {"from": [3, 3, 6], "to": [13, 13, 6],
             "faces": {"north": {"texture": "#glass", "uv": [3, 3, 13, 13]}},
             "neoforge_data": {"block_light": 15, "sky_light": 15}}
    back = {"from": [0, 0, 6], "to": [16, 16, 16],
            "faces": {f: {"texture": "#liner", "cullface": f} for f in ("south", "east", "west", "up", "down")}}
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": t, "ring": t, "glass": t + "_glass",
                         "liner": "tardis_rb:block/create_room/exterior_window_liner"},
            "elements": [plate] + liner + [glass, back]}


def model(name):
    faces = ("north", "south", "east", "west", "up", "down")

    def el(tex, glow):
        e = {"from": [0, 0, 0], "to": [16, 16, 16],
             "faces": {f: {"texture": tex, "cullface": f} for f in faces}}
        if glow:
            e["neoforge_data"] = {"block_light": 15, "sky_light": 15}
        return e
    t = f"tardis_rb:block/create_room/{name}"
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": t, "all": t, "glow": t + "_glow"},
            "elements": [el("#all", False), el("#glow", True)]}


def main():
    os.makedirs(TEX, exist_ok=True)
    for d in ("blockstates", "models/block/create_room", "models/item"):
        os.makedirs(os.path.join(ASSETS, d), exist_ok=True)
    for name, fn in (("porthole", porthole), ("cog_medallion", cog_medallion), ("firebox", firebox)):
        img, glow = fn()
        img.save(os.path.join(TEX, name + ".png"))
        glow.save(os.path.join(TEX, name + "_glow.png"))
        with open(os.path.join(ASSETS, "models", "block", "create_room", name + ".json"), "w") as f:
            json.dump(model(name), f, indent=2)
        with open(os.path.join(ASSETS, "blockstates", name + ".json"), "w") as f:
            json.dump({"variants": {"": {"model": f"tardis_rb:block/create_room/{name}"}}}, f, indent=2)
        with open(os.path.join(ASSETS, "models", "item", name + ".json"), "w") as f:
            json.dump({"parent": f"tardis_rb:block/create_room/{name}"}, f, indent=2)
    ring, glass = exterior_window()
    ring.save(os.path.join(TEX, "exterior_window.png"))
    glass.save(os.path.join(TEX, "exterior_window_glass.png"))
    liner = Image.new("RGBA", (16, 16), IRON_D + (255,))
    liner.save(os.path.join(TEX, "exterior_window_liner.png"))
    with open(os.path.join(ASSETS, "models", "block", "create_room", "exterior_window.json"), "w") as f:
        json.dump(window_model(), f, indent=2)
    with open(os.path.join(ASSETS, "blockstates", "exterior_window.json"), "w") as f:
        json.dump({"variants": {f"facing={d}": dict({"model": "tardis_rb:block/create_room/exterior_window"},
                                                    **({"y": r} if r else {}))
                                for d, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}}, f, indent=2)
    with open(os.path.join(ASSETS, "models", "item", "exterior_window.json"), "w") as f:
        json.dump({"parent": "tardis_rb:block/create_room/exterior_window"}, f, indent=2)
    path = os.path.join(ASSETS, "lang", "en_us.json")
    lang = json.load(open(path))
    for k, v in NAMES.items():
        lang[f"block.tardis_rb.{k}"] = v
    with open(path, "w") as f:
        json.dump(lang, f, indent=2, ensure_ascii=False)
        f.write("\n")
    # a contact sheet for review
    sheet = Image.new("RGBA", (3 * 16 * 8 + 4 * 8, 16 * 8 + 16), (30, 30, 30, 255))
    for i, name in enumerate(list(NAMES)[:3]):
        im = Image.open(os.path.join(TEX, name + ".png")).resize((128, 128), Image.NEAREST)
        sheet.paste(im, (8 + i * 136, 8))
    sheet.save(os.path.join(HERE, "create_room", "blocks.png"))
    print("create room blocks written")


if __name__ == "__main__":
    main()
