"""The bead sea's own assets (docs/plans/bead-ocean.md): the sea's beads, firm beads and the soul bead, drawn here, and
their names. Near the eye the sea is drawn by a shader (assets/stormlight_archive/shaders/core/bead_sea); its texture is
what is seen far off and under shader packs, so its colours follow the shader's (shaders/include/beads.glsl).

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
    f"{NS}.configuration.bead_sea_detail": "Detailed bead sea",
    f"message.{NS}.bead_slips": "Too many souls at once: the impression slips away",
    f"message.{NS}.bead_found": "This one thinks of itself as: %s",
    f"message.{NS}.shape.no_beads": "There are no beads here to shape",
    f"message.{NS}.shape.no_room": "There is no room above to rise into",
    f"message.{NS}.shape.no_stormlight": "Not enough Stormlight",
    f"message.{NS}.shape.no_shape": "This soul has no shape to give",
    f"death.attack.{NS}.beads": "%1$s was smothered by the beads",
    f"death.attack.{NS}.beads.player": "%1$s was smothered by the beads while fighting %2$s",
}
# the glass the beads are made of and how common each is: beadTint in shaders/include/beads.glsl
TINTS = np.array([[0.17, 0.15, 0.42], [0.09, 0.22, 0.46], [0.31, 0.14, 0.42], [0.15, 0.40, 0.52], [0.80, 0.44, 0.16]])
SHARES = [0.34, 0.28, 0.18, 0.19, 0.01]
SEA_MEAN = np.array([0.105, 0.132, 0.262])  # BEAD_MEAN there: what the sea averages to
SUN = np.array([0.35, 0.80, -0.49])  # x and z along the texture, y out of it


def glass(nx, ny, nz, tint, polish):
    """A glass bead's colour where its surface faces (nx, ny, nz), z out of the texture: dark, the far side alight."""
    lit = nx * SUN[0] + nz * SUN[1] + ny * SUN[2]
    through = np.clip(-lit * 0.5 + 0.5, 0, 1) ** 2.5
    c = tint * (0.24 + 0.75 * through + 0.30 * nz)[..., None]
    rim = (1 - nz)[..., None] ** 3 * 0.45
    c = c * (1 - rim) + np.array([0.20, 0.21, 0.36]) * rim
    half = np.array([SUN[0], SUN[1] + 1, SUN[2]])
    half /= np.linalg.norm(half)
    shine = np.clip(nx * half[0] + nz * half[1] + ny * half[2], 0, 1) ** 60
    return c + shine[..., None] * polish


def sea(size=64, seed=1173):
    """Two layers of beads, 8 by 9 to a block, seamless; brought to the sea's mean colour."""
    rng = np.random.default_rng(seed)
    big = size * 4
    yy, xx = (np.mgrid[0:big, 0:big] + 0.5) / big
    img = np.full((big, big, 3), (0.012, 0.011, 0.03))
    for dim, shift in ((0.38, 0.06), (1.0, 0.0)):
        top = np.full((big, big), -1.0)
        for row in range(9):
            for col in range(8):
                cx = (col + 0.25 + (row % 2) * 0.5) / 8 + shift + (rng.random() - 0.5) * 0.034
                cy = (row + 0.5) / 9 + shift + (rng.random() - 0.5) * 0.03
                height = (rng.random() - 0.5) * 0.05
                tint = TINTS[rng.choice(len(TINTS), p=SHARES)] * (0.75 + 0.5 * rng.random())
                polish = 0.1 + 0.8 * rng.random() ** 3
                nx = ((xx - cx + 0.5) % 1 - 0.5) / 0.066
                ny = ((yy - cy + 0.5) % 1 - 0.5) / 0.066
                d = nx ** 2 + ny ** 2
                nz = np.sqrt(np.clip(1 - d, 0, 1))
                front = height + nz * 0.066
                here = (d < 1) & (front > top)
                top[here] = front[here]
                img[here] = (glass(nx, ny, nz, tint, polish) * dim)[here]
    img = img.reshape(size, 4, size, 4, 3).mean((1, 3))
    img *= SEA_MEAN * (1.0, 0.92, 1.25) / img.mean((0, 1))  # smaller pictures of it come out greyer
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8), "RGB").convert("RGBA")


def firm():
    """One bead in a tile, grey, 4 kinds across: a shape is made of these, each in its object's colour (FirmBeadsModel).
    The last is a gap where one has dropped out."""
    n, over = 16, 8
    yy, xx = (np.mgrid[0:n * over, 0:n * over] + 0.5) / (n * over) * 2 - 1
    img = np.zeros((n, n * 4, 3))
    for kind in range(4):
        size = (0.98, 0.93, 0.96, 0)[kind]
        nx, ny = xx / max(size, 1e-3), yy / max(size, 1e-3)
        d = nx ** 2 + ny ** 2
        nz = np.sqrt(np.clip(1 - d, 0, 1))
        c = np.full((n * over, n * over, 3), 0.16)  # the joint, with the Stormlight that holds it
        if kind < 3:
            lit = nx * SUN[0] + nz * SUN[1] + ny * SUN[2]
            body = 0.50 + 0.30 * np.clip(lit, 0, 1) + 0.28 * np.clip(-lit * 0.5 + 0.5, 0, 1) ** 2
            shine = np.clip(nx * 0.18 + nz * 0.92 + ny * -0.33, 0, 1) ** 40
            c[d < 1] = (body + shine * 0.5)[d < 1][..., None]
        else:
            c[:] = 0.10
        img[:, kind * n:(kind + 1) * n] = c.reshape(n, over, n, over, 3).mean((1, 3))
    sheet = np.zeros((n * 4, n * 4, 4), np.uint8)  # square: a taller or wider one would be read as an animation
    sheet[..., 3] = 255
    for row in range(4):
        sheet[row * n:(row + 1) * n, :, :3] = (np.clip(img, 0, 1) * 255).astype(np.uint8)
    return Image.fromarray(sheet, "RGBA")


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
    textures = os.path.join(assets, "textures", "block")
    sea().save(os.path.join(textures, "beads.png"))
    firm().save(os.path.join(textures, "firm_beads.png"))
    # the sea's face lies a little under the block's top, so the swell has somewhere to rise from
    sides = {d: {"texture": "#all", "uv": [0, 3, 16, 16], "cullface": d} for d in ("north", "south", "east", "west")}
    write(os.path.join(assets, "models", "block", "beads.json"), {
        "parent": "minecraft:block/block", "textures": {"all": f"{NS}:block/beads", "particle": f"{NS}:block/beads"},
        "elements": [{"from": [0, 0, 0], "to": [16, 13, 16], "faces": {
            **sides, "up": {"texture": "#all"}, "down": {"texture": "#all", "cullface": "down"}}}]})
    write(os.path.join(assets, "models", "item", "beads.json"), {"parent": f"{NS}:block/beads"})
    write(os.path.join(assets, "blockstates", "beads.json"), {"variants": {
        "": [{"model": f"{NS}:block/beads", "y": turn} if turn else {"model": f"{NS}:block/beads"}
             for turn in (0, 90, 180, 270)]}})
    write(os.path.join(assets, "models", "block", "firm_beads.json"), {
        "parent": "minecraft:block/block", "loader": f"{NS}:firm_beads",
        "textures": {"all": f"{NS}:block/firm_beads", "particle": f"{NS}:block/firm_beads"}})
    write(os.path.join(assets, "blockstates", "firm_beads.json"), {"variants": {"": {"model": f"{NS}:block/firm_beads"}}})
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
