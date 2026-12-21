"""The soft crem's textures (client/crem/CremShell) and the crem chisel's icon; drawn here, nothing copied.

One tiling noise, 8 blocks (128 px) across, cut at six rising heights: 1 is a few specks, 6 nearly covers, so patches
only ever spread. "full" is the same crem with no holes. Run from the mod's folder: python3 tools/crem_coat.py
"""
import os
import numpy as np
from PIL import Image

N = 128
ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets",
                      "stormlight_archive", "textures")
rng = np.random.default_rng(1221)


def noise(cells):
    """Smooth value noise that tiles over N px."""
    g = rng.random((cells, cells))
    t = np.arange(N) * cells / N
    i = t.astype(int)
    f = t - i
    f = f * f * (3 - 2 * f)
    j = (i + 1) % cells
    a = g[i][:, i] * (1 - f) + g[i][:, j] * f
    b = g[j][:, i] * (1 - f) + g[j][:, j] * f
    return a * (1 - f[:, None]) + b * f[:, None]


def flat(a):
    """Ranks, so that a cut at h covers exactly h of the sheet."""
    return a.ravel().argsort().argsort().reshape(a.shape) / a.size


height = flat(noise(10) * 0.55 + noise(24) * 0.3 + noise(56) * 0.12 + rng.random((N, N)) * 0.05)
tone = flat(noise(12) * 0.4 + noise(32) * 0.35 + noise(64) * 0.2 + rng.random((N, N)) * 0.35) - 0.5
base = np.array([146, 119, 110], float)                    # between fresh and dried crem
colour = base + tone[..., None] * 26
colour[rng.random((N, N)) < 0.03] -= 16                    # grit
colour[rng.random((N, N)) < 0.03] += 12

out = os.path.join(ASSETS, "block", "crem_coat")
os.makedirs(out, exist_ok=True)
for level, cover in enumerate((0.10, 0.22, 0.36, 0.52, 0.70, 0.87), 1):
    on = height < cover
    rgb = colour.copy()
    edge = on & (height > cover - 0.05)
    rgb[edge] -= 12                                        # patches thin to a darker, wetter rim
    img = np.dstack([np.clip(rgb, 0, 255), np.where(on, 255, 0)]).astype(np.uint8)
    Image.fromarray(img, "RGBA").save(os.path.join(out, f"{level}.png"))
Image.fromarray(np.dstack([np.clip(colour, 0, 255), np.full((N, N), 255)]).astype(np.uint8), "RGBA").save(
    os.path.join(out, "full.png"))

PAL = {"w": (104, 78, 52), "W": (134, 102, 68), "i": (150, 154, 160), "I": (206, 210, 214), "d": (96, 100, 108),
       "b": (70, 52, 36)}
ICON = ["................", "............II..", "...........IIid.", "..........IIid..", ".........IIid...",
        "........IIid....", ".......IIid.....", ".......iid......", "......bWd.......", ".....bWwb.......",
        "....bWwb........", "...bWwb.........", "..bWwb..........", "..bwb...........", "...b............",
        "................"]
icon = np.zeros((16, 16, 4), np.uint8)
for y, row in enumerate(ICON):
    for x, c in enumerate(row):
        if c != ".":
            icon[y, x] = (*PAL[c], 255)
os.makedirs(os.path.join(ASSETS, "item"), exist_ok=True)
Image.fromarray(icon, "RGBA").save(os.path.join(ASSETS, "item", "crem_chisel.png"))
