"""Placeholder pictures, item models and recipes for the personal time gear (time/gear): the Chrono-Glasses and the
Time Watch. Original pixel art drawn here until Aaron's art replaces it. Run from the repo root:
    python3 tardis/tools/time_gear.py
"""
import json
import os

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
NS = "tardis_rb"
GOLD = (232, 200, 96, 255)
GOLD_DARK = (150, 112, 40, 255)
GOLD_LIGHT = (250, 230, 160, 255)
GLASS = (120, 200, 240, 210)
GLASS_HI = (220, 245, 255, 230)
FACE = (14, 18, 30, 255)
STRAP = (58, 40, 26, 255)
STRAP_HI = (92, 66, 42, 255)
VIOLET = (185, 140, 255, 255)
RED = (240, 100, 100, 255)


def put(img, pts, c):
    for x, y in pts:
        img.putpixel((x, y), c)


def glasses_item():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for cx in (4, 11):  # two round lenses with gold rims
        for y in range(4, 12):
            for x in range(cx - 4, cx + 4):
                dx, dy = x - cx + 0.5, y - 7.5
                d = (dx * dx + dy * dy) ** 0.5
                if d <= 3.9:
                    img.putpixel((x, y), GOLD if d > 2.8 else GLASS)
        put(img, [(cx - 2, 6), (cx - 1, 5)], GLASS_HI)
        put(img, [(cx + 1, 10), (cx + 2, 9)], GOLD_DARK)
    put(img, [(7, 7), (8, 7)], GOLD_LIGHT)  # the bridge
    put(img, [(0, 6), (15, 6)], GOLD_DARK)  # the arms
    return img


def watch_item():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in list(range(0, 4)) + list(range(12, 16)):  # strap
        for x in range(5, 11):
            img.putpixel((x, y), STRAP_HI if x in (5, 10) else STRAP)
    for y in range(2, 14):  # case and face
        for x in range(2, 14):
            dx, dy = x - 7.5, y - 7.5
            d = (dx * dx + dy * dy) ** 0.5
            if d <= 5.9:
                img.putpixel((x, y), GOLD_DARK if d > 5.0 else GOLD if d > 4.2 else FACE)
    put(img, [(4, 5), (5, 4)], GOLD_LIGHT)
    put(img, [(7, 4), (7, 5), (7, 6), (7, 7)], (240, 236, 220, 255))  # minute hand to 12
    put(img, [(8, 7), (9, 7), (10, 7)], GOLD_LIGHT)  # hour hand to 3
    put(img, [(6, 8), (5, 9)], RED)  # seconds
    put(img, [(10, 10), (11, 9)], VIOLET)  # a glint of the vortex
    put(img, [(14, 7), (14, 8)], GOLD)  # the crown
    return img


def glasses_armor():
    """The worn look (humanoid layer 1, 64x32): lenses on the front of the head, the band round it."""
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    # front face of the head: x 8-15, y 8-15; eyes at y 12
    for x in range(8, 16):
        img.putpixel((x, 11), GOLD_DARK)
    for x0 in (9, 13):
        for x in range(x0, x0 + 2):
            img.putpixel((x, 12), GLASS)
            img.putpixel((x, 13), GLASS)
        put(img, [(x0 - 1, 12), (x0 - 1, 13), (x0 + 2, 12), (x0 + 2, 13)], GOLD)
        put(img, [(x0, 14), (x0 + 1, 14), (x0, 11), (x0 + 1, 11)], GOLD)
        img.putpixel((x0, 12), GLASS_HI)
    # the band round the sides and back: right x 0-7, left x 16-23, back x 24-31
    for x in list(range(0, 8)) + list(range(16, 24)) + list(range(24, 32)):
        img.putpixel((x, 12), STRAP)
        img.putpixel((x, 11), STRAP_HI)
    return img


def model(name):
    return {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{name}"}}


RECIPES = {
    "chrono_glasses": {
        "type": "minecraft:crafting_shaped", "category": "equipment",
        "pattern": ["I I", "GCG"],
        "key": {"I": {"tag": "c:ingots/gold"}, "G": {"tag": "c:glass_panes"}, "C": {"item": "minecraft:clock"}},
        "result": {"id": f"{NS}:chrono_glasses", "count": 1},
    },
    "time_watch": {
        "type": "minecraft:crafting_shaped", "category": "equipment",
        "pattern": [" L ", "TCT", " L "],
        "key": {"L": {"item": "minecraft:leather"}, "T": {"item": f"{NS}:temporal_circuit"},
                "C": {"item": "minecraft:clock"}},
        "result": {"id": f"{NS}:time_watch", "count": 1},
    },
}


def main():
    tex = os.path.join(ROOT, "assets", NS, "textures")
    glasses_item().save(os.path.join(tex, "item", "chrono_glasses.png"))
    watch_item().save(os.path.join(tex, "item", "time_watch.png"))
    os.makedirs(os.path.join(tex, "models", "armor"), exist_ok=True)
    glasses_armor().save(os.path.join(tex, "models", "armor", "chrono_glasses_layer_1.png"))
    for name in ("chrono_glasses", "time_watch"):
        with open(os.path.join(ROOT, "assets", NS, "models", "item", name + ".json"), "w") as f:
            json.dump(model(name), f, indent=2)
            f.write("\n")
        with open(os.path.join(ROOT, "data", NS, "recipe", name + ".json"), "w") as f:
            json.dump(RECIPES[name], f, indent=2)
            f.write("\n")


if __name__ == "__main__":
    main()
