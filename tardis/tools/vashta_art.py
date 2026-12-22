"""The Vashta Nerada's pictures: the swarm's and the extra shadow's textures, the expedition suit, item icons and the
sunlamp. All drawn here from shapes and noise, nothing traced. Run from the repo root:

    python3 tardis/tools/vashta_art.py [preview.png]
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = "tardis/src/main/resources/assets/tardis_rb/textures"
RNG = np.random.default_rng(907)


def save(img, path):
    full = os.path.join(OUT, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    img.save(full)
    return img


def noise(size, cells, rng=RNG):
    """Smooth noise 0..1 that wraps."""
    grid = rng.random((cells, cells))
    t = np.arange(size) * cells / size
    i = t.astype(int)
    f = t - i
    f = f * f * (3 - 2 * f)
    a, b = grid[np.ix_(i, i)], grid[np.ix_(i, (i + 1) % cells)]
    c, d = grid[np.ix_((i + 1) % cells, i)], grid[np.ix_((i + 1) % cells, (i + 1) % cells)]
    fx, fy = f[None, :], f[:, None]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def swarm():
    n = 128
    grain = 0.5 * noise(n, 8) + 0.3 * noise(n, 24) + 0.2 * RNG.random((n, n))
    alpha = np.clip(205 + (grain - 0.5) * 130, 0, 255)
    rgb = np.zeros((n, n, 4), np.uint8)
    rgb[..., 0], rgb[..., 1], rgb[..., 2] = 5, 3, 9
    rgb[..., 3] = alpha
    return save(Image.fromarray(rgb), "entity/vashta/swarm.png")


def person():
    """An outline from the feet (bottom) to the head (top), soft at the head end as real shadows are."""
    w, h, s = 64, 128, 4
    m = Image.new("L", (w * s, h * s), 0)
    d = ImageDraw.Draw(m)

    def box(x0, y0, x1, y1, r):
        d.rounded_rectangle([x0 * s, y0 * s, x1 * s, y1 * s], r * s, fill=255)

    box(23, 8, 41, 27, 5)       # head
    box(28, 24, 36, 34, 2)      # neck
    box(18, 32, 46, 78, 4)      # body
    d.polygon([(p[0] * s, p[1] * s) for p in ((18, 34), (9, 40), (7, 80), (13, 82), (19, 46))], fill=255)
    d.polygon([(p[0] * s, p[1] * s) for p in ((46, 34), (55, 40), (57, 80), (51, 82), (45, 46))], fill=255)
    d.polygon([(p[0] * s, p[1] * s) for p in ((18, 74), (31, 74), (30, 127), (21, 127))], fill=255)
    d.polygon([(p[0] * s, p[1] * s) for p in ((33, 74), (46, 74), (43, 127), (34, 127))], fill=255)
    sharp = m.filter(ImageFilter.GaussianBlur(3)).resize((w, h), Image.BOX)
    soft = m.filter(ImageFilter.GaussianBlur(11)).resize((w, h), Image.BOX)
    t = np.linspace(0, 1, h)[:, None]
    a = np.asarray(sharp, float) * t + np.asarray(soft, float) * (1 - t)
    a[:1] = a[:, :1] = a[:, -1:] = 0
    rgb = np.zeros((h, w, 4), np.uint8)
    rgb[..., 2] = 6
    rgb[..., 3] = np.clip(a, 0, 255)
    return save(Image.fromarray(rgb), "entity/vashta/person.png")


# ------------------------------------------------------------------ the expedition suit (armour layout, 64 x 32)

CLOTH = (214, 206, 186)
SEAM = (150, 141, 122)
RUBBER = (62, 60, 64)
BRASS = (171, 128, 62)
RIM = (108, 102, 96)
STRIPE = (178, 74, 44)


def shade(c, k):
    return tuple(int(max(0, min(255, v * k))) for v in c)


def panel(px, x0, y0, w, h, base, light=1.0):
    """A quilted cloth face: lit from above, seams every 4 pixels, a dark edge, a little wear."""
    for y in range(h):
        for x in range(w):
            k = light * (1.06 - 0.2 * y / max(1, h - 1)) + (RNG.random() - 0.5) * 0.07
            c = base
            if base == CLOTH and y % 4 == 3:
                c = SEAM
            if x in (0, w - 1):
                k *= 0.86
            px[x0 + x, y0 + y] = shade(c, k) + (255,)


def band(px, x0, y, w, c, light=1.0):
    for x in range(w):
        px[x0 + x, y] = shade(c, light * (0.92 + 0.16 * ((x * 7 + y) % 3) / 2)) + (255,)


def suit():
    a = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    p = a.load()
    # helmet: top, bottom, right, front, left, back. The visor is a hole: whoever is inside looks out of it.
    panel(p, 8, 0, 8, 8, CLOTH, 1.1)
    for x, w in ((0, 8), (8, 8), (16, 8), (24, 8)):
        panel(p, x, 8, w, 8, CLOTH)
        band(p, x, 15, w, RUBBER)
        band(p, x, 14, w, BRASS)
    for y in range(9, 14):
        for x in range(9, 15):
            p[x, y] = (0, 0, 0, 0)
    for x in range(8, 16):
        p[x, 8] = shade(RIM, 1.15) + (255,)
        p[x, 14] = shade(RIM, 0.8) + (255,)
    for y in range(8, 15):
        p[8, y] = p[15, y] = shade(RIM, 0.95) + (255,)
        p[7, y] = p[16, y] = shade(RIM, 0.7) + (255,)
    for x in (9, 14):       # lamps in the visor's top corners
        p[x, 9] = (255, 236, 160, 255)
    p[3, 11] = p[4, 11] = p[3, 12] = p[4, 12] = shade(BRASS, 1.1) + (255,)      # ear valves
    p[19, 11] = p[20, 11] = p[19, 12] = p[20, 12] = shade(BRASS, 1.1) + (255,)
    # body
    panel(p, 20, 16, 8, 4, CLOTH, 1.1)
    panel(p, 28, 16, 8, 4, CLOTH, 0.7)
    for x, w in ((16, 4), (20, 8), (28, 4), (32, 8)):
        panel(p, x, 20, w, 12, CLOTH)
        band(p, x, 30, w, RUBBER)
    band(p, 20, 20, 8, BRASS)
    for y in range(23, 27):     # the chest unit
        for x in range(21, 27):
            p[x, y] = shade(RUBBER, 1.2 if y == 23 else 0.9) + (255,)
    p[22, 24] = (120, 220, 190, 255)
    p[23, 24] = (90, 170, 150, 255)
    p[25, 24] = (230, 90, 60, 255)
    p[22, 25] = p[24, 25] = p[25, 25] = shade(BRASS, 1) + (255,)
    for y in range(21, 29):     # the air pack
        for x in range(33, 39):
            p[x, y] = shade(RIM, 1.25 - 0.06 * (y - 21) - (0.25 if x in (35, 36) else 0)) + (255,)
    p[34, 22] = p[37, 22] = BRASS + (255,)
    # arm
    panel(p, 44, 16, 4, 4, CLOTH, 1.1)
    panel(p, 48, 16, 4, 4, RUBBER, 0.9)
    for x in (40, 44, 48, 52):
        panel(p, x, 20, 4, 12, CLOTH)
        band(p, x, 22, 4, STRIPE)
        band(p, x, 28, 4, BRASS)
        for y in (29, 30, 31):
            band(p, x, y, 4, RUBBER)
    # boots
    panel(p, 8, 16, 4, 4, RUBBER, 0.7)
    for x in (0, 4, 8, 12):
        for y in range(26, 32):
            band(p, x, y, 4, RUBBER, 1.15 - 0.07 * (y - 26))
        band(p, x, 26, 4, BRASS)
    save(a, "models/armor/expedition_suit_layer_1.png")

    b = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    p = b.load()
    for x, w in ((16, 4), (20, 8), (28, 4), (32, 8)):
        panel(p, x, 27, w, 5, CLOTH, 0.95)
        band(p, x, 28, w, RUBBER)
    p[23, 28] = p[24, 28] = shade(BRASS, 1.2) + (255,)
    panel(p, 4, 16, 4, 4, CLOTH, 1)
    for x in (0, 4, 8, 12):
        panel(p, x, 20, 4, 11, CLOTH, 0.97)
        band(p, x, 25, 4, SEAM, 0.9)
        band(p, x, 26, 4, RUBBER, 1.2)
    band(p, 0, 22, 4, STRIPE)
    save(b, "models/armor/expedition_suit_layer_2.png")
    return a, b


# ------------------------------------------------------------------ icons: a palette letter per pixel

PAL = {
    ".": (0, 0, 0, 0), "k": (28, 25, 30), "d": (62, 60, 64), "g": (108, 102, 96), "l": (152, 146, 138),
    "c": (214, 206, 186), "C": (236, 230, 214), "s": (164, 155, 135), "b": (120, 86, 40), "B": (171, 128, 62),
    "Y": (214, 172, 92), "o": (178, 74, 44), "y": (255, 236, 160), "w": (255, 252, 232), "n": (12, 8, 18),
    "v": (38, 28, 54), "V": (66, 50, 90), "e": (120, 220, 190), "E": (58, 122, 108), "r": (212, 74, 56),
    "a": (176, 208, 214, 130), "A": (222, 240, 242, 190), "h": (90, 104, 116), "p": (196, 184, 205), "t": (131, 118, 146),
}

ICONS = {
    "photon_torch": """
................
...........ww...
..........wyyw..
.........ByyyYw.
........BYyyyYw.
.......kBBYyYB..
......kgkBBBB...
.....kglgkBb....
....kgldgk......
...kgldgk.......
..kgordk........
..kldgk.........
.kBgdk..........
.kbBk...........
..kk............
................""",
    "shadow_counter": """
................
......kk........
.....kYBk.......
......Bk........
..kkkkBkkkkk....
.kBBBBBBBBBbk...
.kBkkkkkkkBbk...
.kBkEvvvEkBbk...
.kBkvEevvkBbk...
.kBkvenevkBbk...
.kBkvvevEkBbk...
.kBkkkkkkkBbk...
.kBkyBkrBkBbk...
.kBBBBBBBBBbk...
..kbbbbbbbbk....
...kkkkkkkk.....""",
    "neural_relay": """
................
......kkkk......
....kkCCCCkk....
...kCcccccck....
..kCckkkkkcsk...
..kcckeeEkcsk...
..kcckeEEkcsk...
..kcckkkkkcsk...
..kcccYBcccsk...
...kccBbccsk....
....kkssskk.....
.......kBk......
.......kBk.kk...
........kBkYBk..
.........kBBk...
..........kk....""",
    "containment_jar": """
................
.....kkkkkk.....
....kYBBBBbk....
....kbbbbbbk....
.....kggggk.....
....kAaaaaak....
...kAa....aak...
...kA......ak...
...kA......ak...
...kA......ak...
...kA......ak...
...ka......ak...
...kaa....aak...
....kBBBBBbk....
....kkkkkkkk....
................""",
    "containment_jar_full": """
................
.....kkkkkk.....
....kYBBBBbk....
....kbbbbbbk....
.....kggggk.....
....kAavnaak....
...kAavnnvak....
...kAvnnnnvak...
...kAnnVnnnak...
...kAnnnnnvak...
...kvnnnVnnak...
...knnvnnnnvk...
...kvnnnnnvnk...
....kBBBBBbk....
....kkkkkkkk....
................""",
    "vashta_spores": """
................
................
......n.........
...v.....vn.....
....nn..n..v....
..n.vVnn.nn.....
...nnpnVnvn.n...
....vnnntnn.....
..nnVntnnnpnv...
...npnnnVnnnn...
..vnnntnnnnVn...
...nVnnnnpnnv.n.
....nnvntnnn....
..n...nn..v.....
................
................""",
    "expedition_suit_helmet": """
................
....kkkkkkkk....
...kCCCCccccsk..
..kCCccccccccsk.
..kCkkkkkkkkcsk.
..kckyvvvvykcsk.
.kBkvhvvvvvvkBk.
.kYkhvvvvvvvkBk.
.kBkvvvvvvhvkBk.
..kckvvvvhvkcsk.
..kckkkkkkkkcsk.
..kccccccccccsk.
...kBBBBBBBBbk..
....kdddddddk...
.....kkkkkkk....
................""",
    "expedition_suit_chestplate": """
................
..kkk......kkk..
.kCcck.kk.kccsk.
kCccckBBBBkcccsk
kcccccccccccccsk
koocCccccccccook
kcckcdddddcckcsk
kcckcdeErdcckcsk
kBBkcdBdBdcckBBk
kddkcdddddcckddk
.kk.kccccccck.kk
....ksssssssk...
....kccccccck...
....kcccccsck...
....kdddYdddk...
.....kkkkkkk....""",
    "expedition_suit_leggings": """
................
...kkkkkkkkkk...
...kdddYYdddk...
...kCcccccccsk..
...kccccccccsk..
...kcccksccccsk.
...koock.kccook.
...kcccsk.kccsk.
...ksssk..ksssk.
...kcccsk.kccsk.
...kddddk.kdddk.
...kcccsk.kccsk.
...ksssk..ksssk.
...kcccsk.kccsk.
...kcccsk.kccsk.
....kkkk...kkk..""",
    "expedition_suit_boots": """
................
................
................
..kkkk....kkkk..
..kCcsk...kCcsk.
..kccsk...kccsk.
..kBBbk...kBBbk.
..kgddk...kgddk.
..kgddk...kgddk.
..kgddkk..kgddkk
..kgdddgk.kgdddk
..kddddddkkddddk
..kkkkkkkkkkkkkk
..kBBBBBbkkBBBbk
...kkkkkk..kkkk.
................""",
}


def icons():
    out = []
    for name, rows in ICONS.items():
        rows = rows.strip("\n").split("\n")
        assert len(rows) == 16 and all(len(r) == 16 for r in rows), (name, [len(r) for r in rows])
        img = Image.new("RGBA", (16, 16))
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                c = PAL[ch]
                img.putpixel((x, y), c if len(c) == 4 else c + (255,))
        out.append(save(img, f"item/{name}.png"))
    return out


def sunlamp():
    out = []
    for lit in (False, True):
        img = Image.new("RGBA", (16, 16))
        p = img.load()
        for y in range(16):
            for x in range(16):
                edge = min(x, y, 15 - x, 15 - y)
                r = math.hypot(x - 7.5, y - 7.5)
                if edge == 0:
                    c = shade(BRASS, 1.15 if y == 0 or x == 0 else 0.7)
                elif edge == 1:
                    c = shade(BRASS, 0.75 if y == 1 or x == 1 else 1)
                elif r > 6.4:
                    c = shade(RUBBER, 0.9)
                elif r > 5.5:
                    c = shade(RIM, 1.3 if y < 8 else 0.8)
                else:
                    rings = (int(r) + (x + y) % 2 * 0.3) % 2 < 1       # a ribbed glass lens
                    glow = 1 - r / 8
                    if lit:
                        c = tuple(int(255 * v) for v in (1, 0.88 + 0.12 * glow, 0.55 + 0.45 * glow))
                        c = c if rings else shade(c, 0.94)
                    else:
                        c = shade((150, 146, 128), 0.6 + 0.45 * glow - (0 if rings else 0.1))
                        if x - y in (2, 3) and r < 4.5:
                            c = shade(c, 1.35)
                p[x, y] = c + (255,)
        for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
            p[x, y] = shade(BRASS, 1.4) + (255,)
        out.append(save(img, f"block/sunlamp{'_on' if lit else ''}.png"))
    return out


if __name__ == "__main__":
    shown = [swarm(), person(), *suit(), *sunlamp(), *icons()]
    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (8 * 170, 3 * 170), (118, 128, 110, 255))
        for i, img in enumerate(shown):
            k = 160 / max(img.size)
            big = img.resize((int(img.width * k), int(img.height * k)), Image.NEAREST)
            sheet.alpha_composite(big, (i % 8 * 170 + 5, i // 8 * 170 + 5))
        sheet.save(sys.argv[1])
