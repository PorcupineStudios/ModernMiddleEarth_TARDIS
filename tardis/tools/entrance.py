"""
The entrance: a frame built round The Cyberman Mod's interior door in our rooms (Kayla 2026-12-16: the doorway "looks
out of place, maybe make a custom entrance model?"). Their door's leaves are narrower and shorter than the block it
stands in and change with the exterior, so the frame is not a fixed model: compat/cyberman/client/DoorSurround builds it
round the leaves it measures, from the part sizes in assets/tardis_rb/entrance/<style>.json (pixels, 16 to a block), and
draws its faces with the textures named there. This writes the default style and its two textures (our own art):
brushed brass with rivets for the casing, dark iron for the reveal (the doorway's sides seen past the leaves).

Run from the repo root: python3 tardis/tools/entrance.py
"""
import json
import os
import random

from PIL import Image

ROOT = "tardis/src/main/resources/assets/tardis_rb"

STYLE = {
    "_comment": "Sizes in pixels (16 to a block). The frame is built round the door's leaves by DoorSurround.",
    "casing": "tardis_rb:block/entrance/casing",
    "reveal": "tardis_rb:block/entrance/reveal",
    # the side posts: how wide (out from the leaves), how far they stand out of the wall, how far over the leaves
    "jamb_width": 3.5,
    "jamb_depth": 1.5,
    "overlap": 0.5,
    # the head over the leaves: its height, how far out of the wall, how far past the posts each side
    "head_height": 3.0,
    "head_depth": 2.0,
    "head_overhang": 1.0,
    # a ledge on the head
    "cornice_height": 1.0,
    "cornice_depth": 2.5,
    "cornice_overhang": 1.5,
    # a block at each post's foot
    "plinth_height": 3.0,
    "plinth_depth": 2.0,
    "plinth_overhang": 0.5,
}


def brass():
    """Brushed brass, rivets in two corners: the casing (tiled along posts and head)."""
    rnd = random.Random(16)
    tones = [(118, 82, 34), (150, 106, 44), (178, 132, 58), (204, 160, 78), (226, 190, 104)]
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        streak = rnd.choice([0, 0, 1, -1])            # brushed along the length: rows share a tone shift
        for x in range(16):
            t = 2 + streak + (1 if rnd.random() < 0.12 else 0) - (1 if rnd.random() < 0.10 else 0)
            img.putpixel((x, y), tones[max(0, min(4, t))] + (255,))
    for cx, cy in ((3, 3), (12, 11)):                   # rivets: a lit top-left, a shadowed bottom-right
        img.putpixel((cx, cy), tones[4] + (255,))
        img.putpixel((cx + 1, cy), tones[3] + (255,))
        img.putpixel((cx, cy + 1), tones[2] + (255,))
        img.putpixel((cx + 1, cy + 1), tones[0] + (255,))
    return img


def iron():
    """Dark iron with faint upright streaks: the reveal."""
    rnd = random.Random(61)
    tones = [(34, 34, 38), (42, 42, 47), (50, 50, 56), (60, 60, 66)]
    img = Image.new("RGBA", (16, 16))
    cols = [rnd.choice([1, 1, 2, 0]) for _ in range(16)]
    for x in range(16):
        for y in range(16):
            t = cols[x] + (1 if rnd.random() < 0.08 else 0)
            img.putpixel((x, y), tones[min(3, t)] + (255,))
    return img


def main():
    tex = os.path.join(ROOT, "textures", "block", "entrance")
    os.makedirs(tex, exist_ok=True)
    brass().save(os.path.join(tex, "casing.png"))
    iron().save(os.path.join(tex, "reveal.png"))
    out = os.path.join(ROOT, "entrance")
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "default.json"), "w") as f:
        json.dump(STYLE, f, indent=2)
        f.write("\n")
    print("wrote", tex, out)


if __name__ == "__main__":
    main()
