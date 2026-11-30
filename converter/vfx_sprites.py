"""
The atmosphere particles' sprites (docs/plans/atmosphere-and-terrain.md), drawn here from noise and shapes, so they are
the port's own art (none of LOTR's files). Writes lotr/src/main/resources/assets/lotr_port/textures/particle/*.png,
particles/<type>.json (the sprite list of each particle type in vfx/VfxParticles) and the storm sheets
textures/environment/sand_sheet.png and ash_sheet.png (vfx/StormSheets). Deterministic; run again after a
change: python vfx_sprites.py

Sprites are white or grey so the particle colours them (mist and steam by the region's look, leaves by the season).
"""
import json
import math
import os
import random

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "lotr", "src", "main", "resources", "assets", "lotr_port")
TEX = os.path.join(ASSETS, "textures", "particle")
DEFS = os.path.join(ASSETS, "particles")


def value_noise(rng, size, cells):
    grid = [[rng.random() for _ in range(cells + 1)] for _ in range(cells + 1)]

    def at(x, y):
        fx, fy = x / size * cells, y / size * cells
        x0, y0 = int(fx), int(fy)
        tx, ty = fx - x0, fy - y0
        tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        a = grid[y0][x0] + (grid[y0][x0 + 1] - grid[y0][x0]) * tx
        b = grid[y0 + 1][x0] + (grid[y0 + 1][x0 + 1] - grid[y0 + 1][x0]) * tx
        return a + (b - a) * ty
    return at


def blob(seed, size=32, softness=1.0, noise=0.55, stretch=1.0):
    """A soft cloud: a round falloff broken by two octaves of noise (mist, steam)."""
    rng = random.Random(seed)
    n1 = value_noise(rng, size, 4)
    n2 = value_noise(rng, size, 8)
    img = Image.new("RGBA", (size, size))
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            dx = (x - c) / c / stretch
            dy = (y - c) / c
            r = math.sqrt(dx * dx + dy * dy)
            fall = max(0.0, 1 - r) ** (1.4 * softness)
            n = 0.65 * n1(x, y) + 0.35 * n2(x, y)
            a = fall * (1 - noise + noise * n * 1.6)
            a = max(0.0, min(1.0, a))
            img.putpixel((x, y), (255, 255, 255, int(a * 255)))
    return img


def dot(size, core, halo, colour=(255, 255, 255)):
    """A bright core with a soft halo (spray drops, fireflies, embers, pollen)."""
    img = Image.new("RGBA", (size, size))
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            r = math.hypot(x - c, y - c) / c
            a = 1.0 if r <= core else max(0.0, 1 - (r - core) / max(1e-6, halo - core)) ** 2 if r < halo else 0.0
            img.putpixel((x, y), colour + (int(a * 255),))
    return img


def leaf(seed, kind):
    """An 8x8 leaf in light grey (the particle tints it): an oval, a pointed one, a lobed (maple-like) one."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (8, 8))
    for y in range(8):
        for x in range(8):
            u, v = (x - 3.5) / 3.5, (y - 3.5) / 3.5
            if kind == 0:  # oval, tilted
                a = (u * 0.8 + v * 0.6) ** 2 / 0.9 + (u * 0.6 - v * 0.8) ** 2 / 0.35
                inside = a < 1
            elif kind == 1:  # pointed (willow, beech)
                inside = abs(u) < (1 - abs(v)) * 0.55 and abs(v) < 0.95
            else:  # lobed
                ang = math.atan2(v, u)
                rad = 0.75 + 0.25 * math.cos(5 * ang)
                inside = math.hypot(u, v) < rad
            if inside:
                shade = 200 + rng.randint(-25, 35)
                if abs(u - v) < 0.12 or (kind == 1 and abs(u) < 0.1):
                    shade -= 50  # the vein
                img.putpixel((x, y), (shade, shade, shade, 255))
    return img


def streak(seed, size=16):
    """A blown grain of sand: a short soft horizontal streak, brighter at its head."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (size, size))
    length = rng.uniform(0.5, 0.9)
    for y in range(size):
        for x in range(size):
            u = x / (size - 1)
            v = abs(y - (size - 1) / 2) / ((size - 1) / 2)
            if u < 1 - length or v > 0.35:
                continue
            t = (u - (1 - length)) / length
            a = t ** 1.5 * (1 - v / 0.35)
            img.putpixel((x, y), (255, 255, 255, int(max(0, min(1, a)) * 255)))
    return img


def sand_sheet(seed, w=64, h=256, count=260):
    """A storm sheet of blown sand (client/vfx/StormSheets): thin horizontal streaks, brighter at the head, wrapping
    at the edges so the sheet tiles as it scrolls."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for _ in range(count):
        y = rng.randrange(h)
        x0 = rng.randrange(w)
        length = rng.randint(6, 40)
        peak = rng.uniform(0.35, 0.9)
        thick = 2 if rng.random() < 0.25 else 1
        for i in range(length):
            t = i / max(1, length - 1)
            a = peak * (t ** 1.3)
            for dy in range(thick):
                x, yy = (x0 + i) % w, (y + dy) % h
                old = px[x, yy][3] / 255
                px[x, yy] = (255, 255, 255, int(min(1, old + a * (0.6 if dy else 1)) * 255))
    return img


def ash_sheet(seed, w=64, h=256, count=420):
    """A storm sheet of falling ash: small ragged flakes, a few larger ones, wrapping at the edges."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for _ in range(count):
        cx, cy = rng.randrange(w), rng.randrange(h)
        size = 1 if rng.random() < 0.7 else 2
        a = rng.uniform(0.5, 1.0)
        for dy in range(-size + 1, size):
            for dx in range(-size + 1, size):
                if size > 1 and rng.random() < 0.35:
                    continue
                x, y = (cx + dx) % w, (cy + dy) % h
                px[x, y] = (255, 255, 255, int(a * 255))
    return img


# storm sheets (textures/environment), drawn as weather
SHEETS = {"sand_sheet": sand_sheet(91), "ash_sheet": ash_sheet(97)}

SPRITES = {
    "mist": [blob(11 + i, 32, 1.0, 0.6, 1.4) for i in range(4)],
    "steam": [blob(31 + i, 32, 0.8, 0.45, 1.0) for i in range(4)],
    "spray": [dot(8, 0.15 + i * 0.1, 0.7 + i * 0.1) for i in range(3)],
    "firefly": [dot(8, 0.45, 1.0, (255, 255, 255)), dot(8, 0.35, 0.9, (255, 255, 255))],
    "ember": [dot(8, 0.25, 0.9), dot(8, 0.12, 0.7)],
    "pollen": [dot(8, 0.3, 0.8), dot(8, 0.2, 0.7)],
    "leaf": [leaf(51 + i, i % 3) for i in range(6)],
    "sand": [streak(71 + i) for i in range(3)],
}


def run():
    os.makedirs(TEX, exist_ok=True)
    os.makedirs(DEFS, exist_ok=True)
    written = 0
    for name, imgs in SPRITES.items():
        textures = []
        for i, img in enumerate(imgs):
            img.save(os.path.join(TEX, f"{name}_{i}.png"))
            textures.append(f"lotr_port:{name}_{i}")
            written += 1
        with open(os.path.join(DEFS, f"{name}.json"), "w", encoding="utf-8", newline="\n") as f:
            json.dump({"textures": textures}, f, indent=2)
            f.write("\n")
    env = os.path.join(ASSETS, "textures", "environment")
    os.makedirs(env, exist_ok=True)
    for name, img in SHEETS.items():
        img.save(os.path.join(env, name + ".png"))
    return {"sprites": written, "types": len(SPRITES), "sheets": len(SHEETS)}


if __name__ == "__main__":
    print(json.dumps(run()))
