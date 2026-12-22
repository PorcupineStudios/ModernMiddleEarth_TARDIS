#!/usr/bin/env python3
"""Draws the Radiants' own art: the Oathblade's shapes (32x32) and the Oathplate's skin (64x64, grey, tinted by order).

python3 tools/radiant_art.py   (from stormlight_archive/; needs Pillow)
Everything here is an original design: a leaf-shaped blade of pale glass with a bronze core and an open ring for a guard.
"""
import json
import os
import random

from PIL import Image, ImageDraw

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "generated", "resources", "assets",
                   "stormlight_archive")
GLASS, EDGE, CORE, GRIP = (206, 236, 226), (246, 255, 250), (178, 128, 72), (70, 58, 82)
DEAD = {GLASS: (112, 114, 120), EDGE: (150, 150, 154), CORE: (74, 66, 62), GRIP: (44, 42, 48)}

# the shapes are broad: smaller in the player's own view, so they don't fill its corner
SMALLER = {"firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.5, 0.5, 0.5]},
           "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.5, 0.5, 0.5]}}


def canvas():
    im = Image.new("RGBA", (32, 32))
    return im, ImageDraw.Draw(im)


def sword(c=lambda x: x):
    im, d = canvas()
    d.polygon([(30, 1), (28, 10), (17, 20), (12, 19), (11, 14), (21, 3)], fill=c(GLASS), outline=c(EDGE))
    d.line([(27, 4), (13, 18)], fill=c(CORE), width=2)
    d.ellipse([6, 16, 15, 25], outline=c(CORE), width=2)
    d.line([(8, 23), (2, 29)], fill=c(GRIP), width=3)
    return im


def spear():
    im, d = canvas()
    d.line([(1, 30), (22, 9)], fill=GRIP, width=2)
    d.polygon([(31, 0), (28, 9), (21, 12), (19, 10), (22, 3)], fill=GLASS, outline=EDGE)
    d.line([(28, 3), (21, 10)], fill=CORE)
    d.ellipse([15, 11, 20, 16], outline=CORE)
    return im


def hammer():
    im, d = canvas()
    d.line([(3, 28), (19, 12)], fill=GRIP, width=3)
    d.polygon([(13, 5), (18, 1), (30, 13), (26, 18)], fill=GLASS, outline=EDGE)
    d.line([(17, 5), (26, 14)], fill=CORE, width=2)
    return im


def shield():
    im, d = canvas()
    d.polygon([(16, 1), (28, 8), (26, 22), (16, 31), (6, 22), (4, 8)], fill=GLASS, outline=EDGE)
    d.ellipse([10, 9, 22, 21], outline=CORE, width=2)
    d.line([(16, 21), (16, 28)], fill=CORE)
    return im


def plate():
    rnd = random.Random(7)
    im = Image.new("RGBA", (64, 64))
    px = im.load()
    for y in range(64):
        for x in range(64):
            v = 205 - (y % 8) * 9 + rnd.randint(-5, 5)  # overlapping shells: each darkens to its lower edge
            if y % 8 == 0:
                v = 246
            if (x + y // 8 * 3) % 16 == 0:
                v -= 60
            px[x, y] = (v, v, v, 255)
    for x in range(9, 15):  # a dark slit to see through
        px[x, 12] = (24, 24, 30, 255)
    return im


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def main():
    items = os.path.join(RES, "textures", "item")
    skins = os.path.join(RES, "textures", "entity", "radiant")
    os.makedirs(skins, exist_ok=True)
    shapes = {"sword": sword(), "spear": spear(), "hammer": hammer(), "shield": shield(),
              "dead": sword(lambda x: DEAD[x])}
    for name, im in shapes.items():
        im.save(os.path.join(items, f"oathblade_{name}.png"))
        write(os.path.join(RES, "models", "item", f"oathblade_{name}.json"),
              {"parent": "minecraft:item/handheld", "textures": {"layer0": f"stormlight_archive:item/oathblade_{name}"},
               "display": SMALLER})
    order = ["sword", "spear", "hammer", "shield", "dead"]
    write(os.path.join(RES, "models", "item", "oathblade.json"),
          {"parent": "minecraft:item/handheld", "textures": {"layer0": "stormlight_archive:item/oathblade_sword"},
           "overrides": [{"predicate": {"stormlight_archive:shape": i / 4}, "model": f"stormlight_archive:item/oathblade_{n}"}
                         for i, n in enumerate(order)]})
    plate().save(os.path.join(skins, "oathplate.png"))


if __name__ == "__main__":
    main()
