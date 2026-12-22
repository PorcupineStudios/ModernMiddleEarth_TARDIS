"""The bead sea's own assets (docs/plans/bead-ocean.md): firm beads and the soul bead, drawn here, and their names.

Run by export_mod_data.py; alone, `python3 beads.py ../src/generated/resources` writes just these (no map needed).
"""
import json
import os
import sys

import numpy as np
from PIL import Image

NS = "stormlight_archive"
LANG = {
    f"block.{NS}.firm_beads": "Firm Beads",
    f"item.{NS}.soul_bead": "Bead",
    f"item.{NS}.soul_bead.of": "Bead (%s)",
    f"item.{NS}.soul_bead.tip": "Use on Shadesmar's beads, with Stormlight, to shape them",
    f"message.{NS}.bead_slips": "Too many souls at once: the impression slips away",
    f"message.{NS}.bead_found": "This one thinks of itself as: %s",
    f"message.{NS}.shape.no_beads": "There are no beads here to shape",
    f"message.{NS}.shape.no_room": "There is no room above to rise into",
    f"message.{NS}.shape.no_stormlight": "Not enough Stormlight",
    f"message.{NS}.shape.no_shape": "This soul has no shape to give",
    f"death.attack.{NS}.beads": "%1$s was smothered by the beads",
    f"death.attack.{NS}.beads.player": "%1$s was smothered by the beads while fighting %2$s",
}
PALETTE = np.array([[96, 88, 190], [64, 134, 206], [150, 88, 188], [124, 186, 232], [240, 184, 116]], float)


def firm(cracked):
    """Beads packed four to a side, bright and opaque, with light in the joints; cracked, the joints go dark."""
    rng = np.random.default_rng(1173)
    img = np.zeros((16, 16, 4), np.uint8)
    img[..., :3] = (26, 24, 52) if cracked else (150, 200, 240)
    img[..., 3] = 255
    for by in range(0, 16, 4):
        for bx in range(0, 16, 4):
            c = PALETTE[rng.choice(len(PALETTE), p=[0.3, 0.3, 0.2, 0.15, 0.05])]
            lost = cracked and rng.random() < 0.3
            for y in range(4):
                for x in range(4):
                    d = (x - 1.5) ** 2 + (y - 1.5) ** 2
                    if d < 3.2:
                        k = (1.3 if x == 1 and y == 1 else 1 - d * 0.08) * (0.4 if lost else 0.75 if cracked else 1)
                        img[by + y, bx + x, :3] = np.clip(c * k, 0, 255)
    return Image.fromarray(img, "RGBA")


def soul_bead():
    """A single dark glass bead, light caught in it."""
    yy, xx = np.mgrid[0:16, 0:16] + 0.5
    d = np.hypot(xx - 8, yy - 8.5)
    glass = d < 4.6
    img = np.zeros((16, 16, 4), np.uint8)
    halo = np.clip(1 - np.hypot(xx - 9, yy - 10) / 5, 0, 1)
    for i, (dark, light) in enumerate(((52, 150), (44, 170), (104, 240))):
        img[glass, i] = (dark + (light - dark) * halo)[glass]
    img[glass, 3] = 240
    img[glass & (d > 3.7)] = (30, 26, 66, 255)
    img[6, 6] = img[6, 7] = (235, 240, 255, 255)
    return Image.fromarray(img, "RGBA")


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def export(res):
    """Writes the assets under a resources folder; answers their names for the lang file."""
    assets = os.path.join(res, "assets", NS)
    for sub in ("block", "item"):
        os.makedirs(os.path.join(assets, "textures", sub), exist_ok=True)
    for name, cracked in (("firm_beads", False), ("firm_beads_cracked", True)):
        firm(cracked).save(os.path.join(assets, "textures", "block", f"{name}.png"))
        write(os.path.join(assets, "models", "block", f"{name}.json"),
              {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/{name}"}})
    write(os.path.join(assets, "blockstates", "firm_beads.json"), {"variants": {
        f"firmness={n}": {"model": f"{NS}:block/firm_beads{'_cracked' if n == 0 else ''}"} for n in range(8)}})
    soul_bead().save(os.path.join(assets, "textures", "item", "soul_bead.png"))
    write(os.path.join(assets, "models", "item", "soul_bead.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/soul_bead"}})
    return LANG


if __name__ == "__main__":
    names = export(sys.argv[1])
    path = os.path.join(sys.argv[1], "assets", NS, "lang", "en_us.json")
    with open(path) as f:
        lang = json.load(f)
    lang.update(names)
    with open(path) as f:
        ends = f.read().endswith("\n")
    with open(path, "w") as f:
        f.write(json.dumps(dict(sorted(lang.items())), indent=2) + ("\n" if ends else ""))
