"""
Everything drawn or built for the Teselecta (docs/plans/teselecta.md): entity and block textures, block models, the
items, and its interior structure. Run `python3 tardis/tools/teselecta.py` from the repo root; deterministic.
"""
import json
import os
import random
import sys

from PIL import Image

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "..", "converter"))
import nbt  # noqa: E402

RES = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "tardis_rb")
DATA = os.path.join(RES, "data", "tardis_rb")

STEEL = [(62, 68, 74), (92, 100, 106), (124, 132, 136), (158, 165, 166), (196, 200, 198)]
BRONZE = [(58, 44, 34), (92, 69, 50), (128, 97, 68), (164, 129, 91), (200, 166, 122)]
DARK = [(16, 20, 24), (26, 32, 37), (38, 45, 51), (52, 60, 66), (72, 81, 86)]
TEAL = [(10, 60, 60), (22, 122, 116), (42, 186, 172), (92, 236, 218), (206, 255, 247)]


def save(img, *path):
    p = os.path.join(ASSETS, "textures", *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p)


def write_json(root, path, obj):
    p = os.path.join(root, *path.split("/"))
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w", newline="\n") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def shade(ramp, t):
    """A colour from a ramp, 0..1, between its steps."""
    t = max(0, min(0.999, t)) * (len(ramp) - 1)
    i = int(t)
    f = t - i
    return tuple(int(a + (b - a) * f) for a, b in zip(ramp[i], ramp[i + 1]))


# ---- tiles, the look of all of it

def tiles(img, x0, y0, w, h, ramp, rnd, light=0.55, size=2, gap=True):
    """Fills a rectangle with little tiles: each its own brightness, lit at its top left, dark in the seams."""
    x0, y0, w, h = int(x0), int(y0), max(1, round(w)), max(1, round(h))
    for ty in range(0, h, size):
        shift = 0
        for tx in range(-shift, w, size):
            lum = light + rnd.uniform(-0.10, 0.10) - 0.10 * ty / max(1, h)
            if rnd.random() < 0.05:
                lum += 0.16
            for dy in range(size):
                for dx in range(size):
                    x, y = tx + dx, ty + dy
                    if not (0 <= x < w and 0 <= y < h):
                        continue
                    v = lum
                    if dx == 0 or dy == 0:
                        v += 0.09
                    if gap and (dx == size - 1 or dy == size - 1):
                        v -= 0.13 if size == 2 else 0.28
                    img.putpixel((x0 + x, y0 + y), shade(ramp, v) + (255,))


def frame(img, x0, y0, w, h, ramp, hi=0.85, lo=0.12):
    """A lit upper and left edge and a dark lower and right one."""
    x0, y0, w, h = int(x0), int(y0), max(1, round(w)), max(1, round(h))
    for x in range(w):
        img.putpixel((x0 + x, y0), shade(ramp, hi) + (255,))
        img.putpixel((x0 + x, y0 + h - 1), shade(ramp, lo) + (255,))
    for y in range(h):
        img.putpixel((x0, y0 + y), shade(ramp, hi - 0.1) + (255,))
        img.putpixel((x0 + w - 1, y0 + y), shade(ramp, lo + 0.08) + (255,))


def box_faces(u, v, w, h, d):
    """Where a model box's faces are on its texture: name -> (x, y, w, h)."""
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + d + w + d, v + d, w, h)}


LIGHT = {"top": 0.72, "bottom": 0.28, "right": 0.5, "front": 0.58, "left": 0.5, "back": 0.52}


def box(img, u, v, w, h, d, ramp, rnd, framed=True):
    for name, (x, y, fw, fh) in box_faces(u, v, w, h, d).items():
        tiles(img, x, y, fw, fh, ramp, rnd, LIGHT[name])
        if framed and fw >= 3 and fh >= 3:
            frame(img, x, y, fw, fh, ramp)


def machine():
    rnd = random.Random(6018)
    img = Image.new("RGBA", (128, 64))
    glow = Image.new("RGBA", (128, 64))
    # the same boxes as client/TeselectaModels.machine
    box(img, 0, 0, 8, 8, 8, STEEL, rnd, False)
    box(img, 32, 0, 8.5, 3, 8.5, BRONZE, rnd)
    box(img, 68, 0, 7, 2, 2, BRONZE, rnd)
    box(img, 88, 0, 1, 3, 3, DARK, rnd)
    box(img, 100, 0, 4, 2, 4, DARK, rnd)
    box(img, 0, 18, 8, 12, 4, DARK, rnd, False)
    box(img, 26, 18, 4.2, 5, 1.2, STEEL, rnd)
    box(img, 40, 18, 5, 4, 1, STEEL, rnd)
    box(img, 54, 18, 7, 8, 1.4, STEEL, rnd)
    box(img, 74, 18, 8.4, 1.8, 4.6, BRONZE, rnd)
    box(img, 0, 36, 4, 12, 4, DARK, rnd, False)
    box(img, 18, 36, 4.5, 3.6, 5, STEEL, rnd)
    box(img, 38, 36, 4.6, 3.5, 4.6, BRONZE, rnd)
    box(img, 58, 36, 4, 12, 4, DARK, rnd, False)
    box(img, 76, 36, 4.4, 2.6, 1.6, BRONZE, rnd)
    box(img, 90, 36, 4.6, 3, 5.4, STEEL, rnd)
    # the face: a dark visor band with two lit windows, the bridge's
    for x in range(8, 16):
        for y in range(11, 14):
            img.putpixel((x, y), DARK[0] + (255,))
    for x, y in [(9, 12), (10, 12), (13, 12), (14, 12), (9, 11), (14, 11)]:
        c = TEAL[4] if y == 12 else TEAL[3]
        img.putpixel((x, y), c + (255,))
        glow.putpixel((x, y), c + (255,))
    # a lamp in the belly plate and lines down the limbs
    fx, fy, fw, fh = box_faces(40, 18, 5, 4, 1)["front"]
    for x, y in [(fx + 2, fy + 1), (fx + 2, fy + 2)]:
        img.putpixel((x, y), TEAL[3] + (255,))
        glow.putpixel((x, y), TEAL[2] + (255,))
    for u, w, h, d in [(0, 4, 12, 4), (58, 4, 12, 4)]:
        for side in ("right", "left"):
            x, y, fw, fh = box_faces(u, 36, w, h, d)[side]
            for k in range(3, 9):
                if k % 2:
                    img.putpixel((x + 1, y + k), TEAL[2] + (255,))
                    glow.putpixel((x + 1, y + k), TEAL[1] + (255,))
    save(img, "entity", "teselecta", "teselecta.png")
    save(glow, "entity", "teselecta", "teselecta_eyes.png")


def antibody():
    rnd = random.Random(421)
    img = Image.new("RGBA", (64, 32))
    glow = Image.new("RGBA", (64, 32))
    box(img, 0, 0, 8, 7, 8, STEEL, rnd)
    box(img, 32, 0, 6, 2, 6, BRONZE, rnd)
    box(img, 0, 15, 10, 1.5, 10, DARK, rnd, False)
    box(img, 40, 15, 4, 4, 1, DARK, rnd, False)
    box(img, 50, 8, 3, 1, 3, DARK, rnd, False)
    x, y, w, h = box_faces(40, 15, 4, 4, 1)["front"]
    for dx in range(4):
        for dy in range(4):
            edge = dx in (0, 3) or dy in (0, 3)
            c = TEAL[1] if edge and (dx in (0, 3)) != (dy in (0, 3)) else TEAL[4] if not edge else DARK[0]
            img.putpixel((x + dx, y + dy), c + (255,))
            if c != DARK[0]:
                glow.putpixel((x + dx, y + dy), c + (255,))
    for u in (0, 6):
        for px in range(u, u + 4):
            for py in range(27, 32):
                lit = py == 31 and u == 6
                c = TEAL[3] if lit else shade(STEEL, 0.35 + 0.3 * ((py + px) % 2))
                img.putpixel((px, py), c + (255,))
                if lit:
                    glow.putpixel((px, py), c + (255,))
    save(img, "entity", "teselecta", "antibody.png")
    save(glow, "entity", "teselecta", "antibody_eyes.png")


def officer(name, seed, skin, hair, long_hair, captain):
    """A crew skin: a dark tailored uniform with lit piping, a green wristband, and hair with depth in the hat layer."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (64, 64))
    cloth = [(24, 28, 40), (34, 40, 56), (46, 54, 72), (62, 71, 91), (84, 94, 114)]
    trim = [(120, 126, 132), (168, 174, 178), (206, 210, 210)] if not captain \
        else [(134, 98, 38), (190, 146, 66), (232, 196, 110)]

    def fill(rect, base, var=0.05, fall=0.12):
        x, y, w, h = rect
        for j in range(h):
            for i in range(w):
                v = 0.5 + rnd.uniform(-var, var) - fall * j / max(1, h) + (0.06 if i == 0 else 0)
                img.putpixel((x + i, y + j), shade(base, v) + (255,))

    def put(x, y, c):
        img.putpixel((x, y), tuple(c) + (255,))

    sk = [tuple(int(c * f) for c in skin) for f in (0.62, 0.8, 1.0, 1.06, 1.12)]
    sk = [tuple(min(255, c) for c in s) for s in sk]
    hr = [tuple(min(255, int(c * f)) for c in hair) for f in (0.55, 0.8, 1.0, 1.25, 1.5)]
    head = box_faces(0, 0, 8, 8, 8)
    for f in head.values():
        fill(f, sk, 0.03)
    fx, fy, _, _ = head["front"]
    for x in (1, 2, 5, 6):  # eyes and brows
        put(fx + x, fy + 3, hr[0])
    for x, c in ((1, (235, 235, 230)), (2, (52, 74, 84)), (5, (52, 74, 84)), (6, (235, 235, 230))):
        put(fx + x, fy + 4, c)
    put(fx + 3, fy + 5, sk[0])
    put(fx + 4, fy + 5, sk[1])
    for x in (3, 4):
        put(fx + x, fy + 6, (sk[0][0], int(sk[0][1] * 0.8), int(sk[0][2] * 0.8)))
    # hair, on the head and again raised in the hat layer
    for layer in (0, 32):
        faces = box_faces(layer, 0, 8, 8, 8)
        fill(faces["top"], hr, 0.12, 0)
        for side in ("right", "left", "back"):
            x, y, w, h = faces[side]
            deep = (7 if long_hair else 4) if side != "back" else (8 if long_hair else 5)
            for j in range(deep):
                for i in range(w):
                    front = (side == "right" and i > 5) or (side == "left" and i < 2)
                    if front and j > (5 if long_hair else 2):
                        continue
                    put(x + i, y + j, shade(hr, 0.5 + rnd.uniform(-0.15, 0.15) - 0.05 * j))
        x, y, w, h = faces["front"]
        for i in range(8):
            for j in range(1 + (1 if i in (0, 1, 7) or rnd.random() < 0.35 else 0)):
                put(x + i, y + j, shade(hr, 0.55 + rnd.uniform(-0.12, 0.12)))
    body = box_faces(16, 16, 8, 12, 4)
    for f in body.values():
        fill(f, cloth)
    bx, by, _, _ = body["front"]
    for j in range(12):  # an off-centre fastening
        put(bx + 5, by + j, trim[0] if j % 3 else trim[2])
    for i in range(8):
        put(bx + i, by, shade(cloth, 0.95))
        put(bx + i, by + 9, shade(DARK, 0.2))
    put(bx + 3, by + 9, trim[2])
    put(bx + 4, by + 9, trim[1])
    for i, j in ((1, 2), (2, 2), (1, 3), (2, 3)):  # the Department's badge: four tiles
        put(bx + i, by + j, TEAL[3] if (i + j) % 2 else TEAL[2])
    kx, ky, _, _ = body["back"]
    for i in range(8):
        put(kx + i, ky + 1, trim[0])
        put(kx + i, ky + 9, shade(DARK, 0.2))
    for u, v in ((40, 16), (32, 48)):  # arms
        arm = box_faces(u, v, 4, 12, 4)
        for f in arm.values():
            fill(f, cloth)
        for side in ("right", "front", "left", "back"):
            x, y, w, h = arm[side]
            for i in range(w):
                put(x + i, y, trim[1])
                put(x + i, y + 10, sk[2])
                put(x + i, y + 11, sk[1])
                if v == 48:
                    put(x + i, y + 9, (124, 240, 150) if i % 2 else (86, 204, 118))
                else:
                    put(x + i, y + 9, shade(cloth, 0.2))
        x, y, w, h = arm["bottom"]
        fill((x, y, w, h), sk)
    for u, v in ((0, 16), (16, 48)):  # legs
        leg = box_faces(u, v, 4, 12, 4)
        for f in leg.values():
            fill(f, cloth, 0.04, 0.2)
        for side in ("right", "front", "left", "back"):
            x, y, w, h = leg[side]
            for j in range(8, 12):
                for i in range(w):
                    put(x + i, y + j, shade(DARK, 0.55 if j == 8 else 0.25 + rnd.uniform(0, 0.1)))
        for i in range(3):
            put(leg["right"][0] + 1, leg["right"][1] + 1 + i * 2, trim[0])
    save(img, "entity", "teselecta", name + ".png")


# ---- blocks

def blocks():
    for i in range(3):
        rnd = random.Random(100 + i)
        img = Image.new("RGBA", (16, 16))
        tiles(img, 0, 0, 16, 16, STEEL, rnd, 0.56, 4)
        if i == 2:  # one with a few tiles turned over
            for tx, ty in ((1, 1), (2, 1), (2, 2)):
                tiles(img, tx * 4, ty * 4, 4, 4, BRONZE, rnd, 0.5, 4)
        save(img, "block", "teselecta", f"plate_{i}.png")
    for i in range(2):
        rnd = random.Random(200 + i)
        img = Image.new("RGBA", (16, 16))
        tiles(img, 0, 0, 16, 16, DARK, rnd, 0.6, 4)
        for x in range(16):
            for y in (0, 15):
                img.putpixel((x, y), shade(DARK, 0.9 if y == 0 else 0.1) + (255,))
        save(img, "block", "teselecta", f"plate_dark_{i}.png")
    rnd = random.Random(300)
    img = Image.new("RGBA", (16, 16))
    tiles(img, 0, 0, 16, 16, DARK, rnd, 0.72, 8)
    for x in range(16):
        for y in range(16):
            if (x + y) % 4 == 0 and x % 8 not in (0, 7) and y % 8 not in (0, 7):
                img.putpixel((x, y), shade(STEEL, 0.42) + (255,))
    save(img, "block", "teselecta", "floor.png")
    img = Image.new("RGBA", (16, 16))
    tiles(img, 0, 0, 16, 16, DARK, rnd, 0.55, 4)
    for x in range(2, 14):
        for y in range(4, 12):
            d = min(x - 2, 13 - x, y - 4, 11 - y)
            c = (255, 252, 236) if d > 1 else (220, 246, 236) if d == 1 else TEAL[2]
            if x % 4 == 1 and d:
                c = tuple(int(v * 0.88) for v in c)
            img.putpixel((x, y), c + (255,))
    save(img, "block", "teselecta", "light.png")
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            c = shade(TEAL, 0.05 + (0.12 if y % 4 == 0 else 0)) if (x + y) % 9 else shade(TEAL, 0.25)
            img.putpixel((x, y), tuple(int(v * 0.5) for v in c) + (255,))
    save(img, "block", "teselecta", "eye_glass.png")
    # the parts stations are made of
    for name, ramp, light, size, seed in (("steel", STEEL, 0.6, 2, 1), ("bronze", BRONZE, 0.6, 2, 2),
                                          ("dark", DARK, 0.6, 2, 3)):
        rnd = random.Random(400 + seed)
        img = Image.new("RGBA", (16, 16))
        tiles(img, 0, 0, 16, 16, ramp, rnd, light, size)
        save(img, "block", "teselecta", f"part_{name}.png")
    rnd = random.Random(410)
    img = Image.new("RGBA", (16, 16))  # padding, for the captain's chair
    for x in range(16):
        for y in range(16):
            v = 0.55 - (0.25 if x % 8 == 7 or y % 8 == 7 else 0) + (0.12 if x % 8 == 0 or y % 8 == 0 else 0)
            img.putpixel((x, y), shade([(40, 18, 18), (74, 32, 30), (108, 48, 42), (138, 68, 58)],
                                       v + rnd.uniform(-0.05, 0.05)) + (255,))
    save(img, "block", "teselecta", "part_leather.png")
    img = Image.new("RGBA", (16, 16))  # the reactor's light
    for x in range(16):
        for y in range(16):
            v = 0.62 + 0.3 * (1 - abs(x - 7.5) / 8) - (0.18 if y % 4 == 3 else 0) + rnd.uniform(-0.05, 0.05)
            img.putpixel((x, y), shade([(120, 58, 14), (206, 116, 30), (255, 184, 78), (255, 240, 190)], v) + (255,))
    save(img, "block", "teselecta", "part_core.png")
    screens()


def screens():
    """Four different screens: a person outlined, lines of a record, a shield, dials."""
    rnd = random.Random(500)

    def blank():
        img = Image.new("RGBA", (16, 16))
        for x in range(16):
            for y in range(16):
                img.putpixel((x, y), tuple(int(v * (0.75 if y % 2 else 0.6)) for v in TEAL[0]) + (255,))
        return img

    def dots(img, pts, c=3):
        for x, y in pts:
            img.putpixel((x, y), TEAL[c] + (255,))

    figure = blank()
    shape = ["......##........", ".....####.......", ".....####.......", "......##........", "....######......",
             "...########.....", "...##.##.##.....", "...#..##..#.....", "...#.####.#.....", ".....#..#.......",
             ".....#..#.......", ".....#..#.......", "....##..##......"]
    dots(figure, [(x, y + 1) for y, r in enumerate(shape) for x, ch in enumerate(r) if ch == "#"])
    dots(figure, [(13, y) for y in range(2, 14, 2)] + [(12, 4), (12, 8)], 2)
    save(figure, "block", "teselecta", "screen_figure.png")
    text = blank()
    for y in range(2, 14, 2):
        dots(text, [(x, y) for x in range(2, 2 + rnd.randint(5, 12))], 3 if y > 2 else 4)
    save(text, "block", "teselecta", "screen_text.png")
    shield = blank()
    rows = [(3, 12), (3, 12), (3, 12), (3, 12), (3, 12), (4, 11), (4, 11), (5, 10), (6, 9), (7, 8)]
    for i, (a, b) in enumerate(rows):
        dots(shield, [(a, i + 3), (b, i + 3)] + ([(x, 3) for x in range(a, b + 1)] if i == 0 else []))
    dots(shield, [(7, y) for y in range(5, 11)] + [(8, y) for y in range(5, 11)], 2)
    save(shield, "block", "teselecta", "screen_shield.png")
    dial = blank()
    for cx, cy in ((4, 5), (11, 5), (4, 11), (11, 11)):
        dots(dial, [(cx + dx, cy + dy) for dx, dy in ((-2, 0), (2, 0), (0, -2), (-1, -1), (1, -1), (-1, 1), (1, 1))], 2)
        dots(dial, [(cx, cy), (cx + rnd.choice((-1, 0, 1)), cy - 1)], 4)
    save(dial, "block", "teselecta", "screen_dials.png")


# each button's sign, 7 by 7
SIGNS = {
    "step": "...#...|..###..|.#.#.#.|...#...|...#...|...#...|.......",
    "run": "...#...|..###..|.#.#.#.|...#...|..###..|.#.#.#.|...#...",
    "back": ".......|...#...|...#...|...#...|.#.#.#.|..###..|...#...",
    "side_left": ".......|..#....|.#.....|######.|.#.....|..#....|.......",
    "side_right": ".......|....#..|.....#.|.######|.....#.|....#..|.......",
    "turn_left": "..#....|.#.....|######.|.#....#|..#...#|......#|...###.",
    "turn_right": "....#..|.....#.|.######|#....#.|#...#..|#......|.###...",
    "jump": "...#...|..###..|.#####.|.......|..###..|.......|#######",
    "look_left": ".......|..####.|.#....#|#.##..#|.#....#|..####.|.......",
    "look_right": ".......|.####..|#....#.|#..##.#|#....#.|.####..|.......",
    "look_up": "...#...|.##.##.|#..#..#|#.....#|#.....#|.#####.|.......",
    "look_down": ".......|.#####.|#.....#|#.....#|#..#..#|.##.##.|...#...",
    "level": ".......|.......|##.#.##|..#.#..|##.#.##|.......|.......",
    "square": "...#...|...#...|.#####.|##.#.##|.#####.|...#...|...#...",
    "use": "..#....|..#....|..###..|#.####.|.######|..####.|..####.",
    "break": "#...#..|.#.#...|..#..#.|.#.#.#.|#...#..|...#.#.|..#...#",
    "hold": ".......|#.....#|#..#..#|#.###.#|#..#..#|.#####.|.......",
    "gather": "#..#..#|.#.#.#.|..###..|#######|..###..|.#.#.#.|#..#..#",
    "scan": "##...##|#.....#|.......|#######|.......|#.....#|##...##",
    "shape": "..##...|..##...|.####..|...#.##|..#..##|...####|....##.",
    "speak": "...#...|..##..#|####.#.|####.#.|..##..#|...#...|.......",
    "beam": "#......|.#....#|..#..#.|...##..|..#..#.|.#....#|#......",
    "shrink": "#.....#|.#...#.|..#.#..|...#...|..#.#..|.#...#.|#.....#",
    "autopilot": "..###..|.#...#.|#..#..#|#..##.#|#.....#|.#...#.|..###..",
}


def panels():
    """A top for each panel, drawn from the same rows of buttons the game reads."""
    rows = json.load(open(os.path.join(DATA, "tardis", "teselecta", "tuning.json")))["controls"]["panels"]
    for n, (name, grid) in enumerate(sorted(rows.items())):
        rnd = random.Random(600 + n)
        size = 64  # sharper than a block: the signs must read
        img = Image.new("RGBA", (size, size))
        tiles(img, 0, 0, size, size, DARK, rnd, 0.5, 4)
        k = size / 16
        x0, x1, y0, y1 = (int(v * k) for v in (1, 15, 2, 15))
        for r, row in enumerate(grid):
            for c, act in enumerate(row):
                a, b = x0 + (x1 - x0) * c // len(row), x0 + (x1 - x0) * (c + 1) // len(row) - 1
                t, u = y0 + (y1 - y0) * r // len(grid), y0 + (y1 - y0) * (r + 1) // len(grid) - 1
                for x in range(a + 1, b):
                    for y in range(t + 1, u):
                        d = min(x - a - 1, b - 1 - x, y - t - 1, u - 1 - y)
                        ramp = BRONZE if d == 0 else STEEL if d == 1 else TEAL
                        v = (0.75 if y < (t + u) / 2 else 0.35) if d < 2 else 0.1 + 0.06 * (y % 2)
                        img.putpixel((x, y), tuple(shade(ramp, v)) + (255,))
                sign = SIGNS[act].split("|")
                ox, oy = (a + b) // 2 - 3, (t + u) // 2 - 3
                for y, line in enumerate(sign):
                    for x, ch in enumerate(line):
                        if ch == "#":
                            img.putpixel((ox + x, oy + y), TEAL[4 if (x + y) % 5 == 0 else 3] + (255,))
        save(img, "block", "teselecta", f"panel_{name}.png")
        PARTS[f"panel_{name}"] = T + f"panel_{name}"
        top = cuboid((0, 10, 0), (16, 12, 16), "steel", up=f"panel_{name}")
        top["faces"]["up"]["uv"] = [0, 0, 16, 16]
        model(name, [cuboid((2, 0, 2), (14, 1.5, 14), "dark"), cuboid((4, 1.5, 4), (12, 10, 12), "steel"),
                     cuboid((3.5, 3, 6.5), (12.5, 8, 9.5), "bronze"), cuboid((1, 8.5, 1), (15, 10, 15), "dark"), top,
                     *[cuboid((x, 9, 15.2), (x + 1.5, 12.3, 16.2), "bronze") for x in (0.5, 14)],
                     cuboid((1, 12, 0.2), (15, 13, 1.4), "bronze")])
        oriented(name, 0.6)


T = "tardis_rb:block/teselecta/"


def cuboid(a, b, tex, rotation=None, only=None, **faces):
    """A model box; {@code tex} on every face but those named (up=, north=...); each face takes its own bit of texture."""
    x0, y0, z0 = a
    x1, y1, z1 = b
    uv = {"north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
          "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0),
          "up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0)}
    out = {}
    for f in only or uv:
        t = faces.get(f, tex)
        u = (0, 0, 16, 16) if t.startswith("screen") else tuple(max(0, min(16, v)) for v in uv[f])
        out[f] = {"uv": list(u), "texture": "#" + t}
    e = {"from": list(a), "to": list(b), "faces": out}
    if rotation:
        axis, angle, origin = rotation
        e["rotation"] = {"origin": list(origin), "axis": axis, "angle": angle}
    return e


PARTS = {n: T + f for n, f in {"steel": "part_steel", "bronze": "part_bronze", "dark": "part_dark",
                               "leather": "part_leather", "core": "part_core", "screen_figure": "screen_figure",
                               "screen_text": "screen_text", "screen_shield": "screen_shield",
                               "screen_dials": "screen_dials"}.items()}


def model(name, elements):
    used = {f["texture"][1:] for e in elements for f in e["faces"].values()}
    write_json(ASSETS, f"models/block/teselecta/{name}.json", {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout",
        "textures": {"particle": PARTS["steel"], **{k: PARTS[k] for k in sorted(used)}}, "elements": elements})


def desk(screen, extra=()):
    """A console: foot, body, a sloped screen facing south, a row of keys."""
    return [cuboid((1, 0, 3), (15, 2, 15), "dark"), cuboid((3, 2, 5), (13, 8, 13), "steel"),
            cuboid((2.5, 2.5, 8), (13.5, 7, 10), "bronze"), cuboid((0, 8, 3), (16, 10, 16), "dark"),
            cuboid((0.5, 10, 12.5), (15.5, 10.6, 15.5), "steel"),
            *[cuboid((1.5 + i * 2.25, 10.5, 13), (3 + i * 2.25, 11 + 0.4 * (i % 3), 15), "bronze" if i % 2 else "steel")
              for i in range(6)],
            cuboid((0.5, 9.5, 8), (15.5, 20, 9.5), "dark", ("x", -22.5, (8, 10, 9)), south=screen),
            cuboid((0, 9.5, 7.8), (1, 20.5, 10), "bronze", ("x", -22.5, (8, 10, 9))),
            cuboid((15, 9.5, 7.8), (16, 20.5, 10), "bronze", ("x", -22.5, (8, 10, 9))), *extra]


def oriented(name, scale):
    """The blockstate and item of a station, turned to face whoever uses it."""
    turns = {"south": 0, "west": 90, "north": 180, "east": 270}
    write_json(ASSETS, f"blockstates/teselecta_{name}.json", {"variants": {
        f"facing={f}": {"model": f"{T}{name}", **({"y": y} if y else {})} for f, y in turns.items()}})
    write_json(ASSETS, f"models/item/teselecta_{name}.json", {"parent": f"{T}{name}", "display": {"gui": {
        "rotation": [30, 225 - 180, 0], "translation": [0, -2, 0], "scale": [scale] * 3}}})


def models():
    # models face south; the blockstate turns them
    model("helm", [cuboid((5, 0, 5), (11, 1.5, 11), "dark"), cuboid((7, 1.5, 7), (9, 6, 9), "steel"),
                   cuboid((2.5, 6, 2.5), (13.5, 7.5, 14), "dark"), cuboid((3, 7.5, 4), (13, 9.5, 14), "leather"),
                   cuboid((3, 9, 2), (13, 24, 4.5), "leather", ("x", 0, (8, 9, 3))),
                   cuboid((2, 9, 1.2), (14, 25, 2.4), "dark"), cuboid((4, 24, 1.6), (12, 28, 4.2), "leather"),
                   *[c for s in (0, 1) for c in (
                       cuboid((1 + s * 12, 7.5, 4), (3 + s * 12, 13, 6), "steel"),
                       cuboid((0.5 + s * 12.5, 13, 3.5), (3 + s * 12.5, 14.2, 14), "bronze"),
                       cuboid((1 + s * 12.6, 14.2, 11), (2.4 + s * 12.6, 15.2, 13), "core" if s else "screen_dials"))]])
    model("wardrobe", [cuboid((0, 0, 0), (16, 2, 16), "dark"), cuboid((0, 2, 0), (16, 32, 3), "dark"),
                       cuboid((0, 2, 3), (2, 32, 13), "steel"), cuboid((14, 2, 3), (16, 32, 13), "steel"),
                       cuboid((0, 29, 3), (16, 32, 14), "bronze"),
                       cuboid((3, 4, 3), (13, 28, 3.6), "screen_figure", only=["south"]),
                       cuboid((2, 2, 12), (3, 29, 13), "bronze"), cuboid((13, 2, 12), (14, 29, 13), "bronze"),
                       cuboid((4, 2, 4), (12, 3, 12), "steel")])
    model("records", desk("screen_text"))
    model("security", desk("screen_shield", [cuboid((1, 10, 3.5), (3, 16, 5.5), "bronze"),
                                             cuboid((1.3, 16, 3.8), (2.7, 17.5, 5.2), "core")]))
    model("desk", desk("screen_dials"))
    model("reactor", [cuboid((1, 0, 1), (15, 2, 15), "dark"), cuboid((3, 2, 3), (13, 3.5, 13), "bronze"),
                      cuboid((5, 3.5, 5), (11, 28, 11), "core"),
                      *[cuboid((3.5, y, 3.5), (12.5, y + 1.5, 12.5), "steel") for y in (8, 15, 22)],
                      *[cuboid((x, 2, z), (x + 1.5, 30, z + 1.5), "dark") for x in (2, 12.5) for z in (2, 12.5)],
                      cuboid((3, 28, 3), (13, 29.5, 13), "bronze"), cuboid((1, 29.5, 1), (15, 32, 15), "dark")])
    model("receiver", [cuboid((0, 0, 0), (16, 1, 16), "dark"), cuboid((1, 1, 1), (15, 1.6, 15), "bronze"),
                       cuboid((3, 1.6, 3), (13, 2, 13), "core"),
                       *[cuboid((x, 1, z), (x + 2, 2.6, z + 2), "steel") for x in (0, 14) for z in (0, 14)]])
    for s in ("helm", "wardrobe", "records", "security", "reactor", "receiver", "desk"):
        oriented(s, 0.42 if s in ("helm", "wardrobe", "reactor") else 0.56)
    panels()
    write_json(ASSETS, "models/block/teselecta/station_top.json", {"textures": {"particle": T + "part_steel"}})
    write_json(ASSETS, "blockstates/teselecta_station_top.json", {"variants": {"": {"model": T + "station_top"}}})
    cubes = {"plate": ["plate_0"] * 6 + ["plate_1"] * 6 + ["plate_2"], "plate_dark": ["plate_dark_0", "plate_dark_1"],
             "floor": ["floor"], "light": ["light"], "eye_glass": ["eye_glass"]}
    for name, looks in cubes.items():
        for t in set(looks):
            write_json(ASSETS, f"models/block/teselecta/cube_{t}.json",
                       {"parent": "minecraft:block/cube_all", "textures": {"all": T + t}})
        weights = {t: looks.count(t) for t in dict.fromkeys(looks)}
        variants = [{"model": f"{T}cube_{t}", "weight": w} for t, w in weights.items()]
        write_json(ASSETS, f"blockstates/teselecta_{name}.json",
                   {"variants": {"": variants if len(variants) > 1 else {"model": variants[0]["model"]}}})
        write_json(ASSETS, f"models/item/teselecta_{name}.json", {"parent": f"{T}cube_{looks[0]}"})


# ---- items

def items():
    rnd = random.Random(700)
    tile = Image.new("RGBA", (16, 16))
    for i, (x, y, ramp) in enumerate(((2, 7, DARK), (5, 4, BRONZE), (7, 6, STEEL))):
        tiles(tile, x, y, 7, 7, ramp, rnd, 0.6, 7, False)
        frame(tile, x, y, 7, 7, ramp)
    save(tile, "item", "teselecta_tile.png")
    band = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            r = (((x - 7.5) / 6.6) ** 2 + ((y - 8) / 4.6) ** 2) ** 0.5
            if 0.72 <= r <= 1.02:
                v = 0.75 - (y - 3) / 16 + (0.15 if r < 0.8 else 0)
                band.putpixel((x, y), shade([(20, 74, 44), (52, 150, 84), (104, 222, 134), (214, 255, 218)], v) + (255,))
    for x in range(6, 10):
        for y in range(11, 14):
            band.putpixel((x, y), (TEAL[4] if y == 12 and x in (7, 8) else DARK[2]) + (255,))
    save(band, "item", "teselecta_wristband.png")
    core = Image.new("RGBA", (16, 16))
    tiles(core, 3, 2, 10, 12, STEEL, rnd, 0.55, 2)
    frame(core, 3, 2, 10, 12, STEEL)
    for x in range(5, 11):
        for y in range(5, 11):
            edge = x in (5, 10) or y in (5, 10)
            core.putpixel((x, y), (DARK[1] if edge else TEAL[4] if 6 < x < 9 and 6 < y < 9 else TEAL[2]) + (255,))
    for x in (4, 11):
        for y in (3, 12):
            core.putpixel((x, y), BRONZE[4] + (255,))
    save(core, "item", "teselecta_core.png")
    for n in ("tile", "wristband", "core"):
        write_json(ASSETS, f"models/item/teselecta_{n}.json", {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"tardis_rb:item/teselecta_{n}"}})
    for n in ("teselecta_antibody", "justice_officer"):
        write_json(ASSETS, f"models/item/{n}_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})


# ---- the interior: x 0-20 across, z 0 (the eyes) to 35 (the receiving bay)

PLATE, RIB, FLOOR = "tardis_rb:teselecta_plate", "tardis_rb:teselecta_plate_dark", "tardis_rb:teselecta_floor"
LAMP, GLASS = "tardis_rb:teselecta_light", "tardis_rb:teselecta_eye_glass"
AIR = "minecraft:air"
SIZE = (21, 10, 37)


def station(name, facing):
    return f"tardis_rb:teselecta_{name}[facing={facing}]"


def room(cells, x0, x1, z0, z1, top, ribs=4):
    """A hall between these walls (inclusive), its ceiling cut in steps at the sides, with ribs standing out of them."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(0, top + 1):
                wall = x in (x0, x1) or z in (z0, z1)
                slope = min(x - x0, x1 - x) + (top - y) < 3  # the shoulders of the hull
                if y == 0:
                    edge = min(x - x0, x1 - x, z - z0, z1 - z) <= 1
                    s = RIB if edge else FLOOR
                elif y == top or wall or slope:
                    s = PLATE
                else:
                    s = AIR
                cells[(x, y, z)] = s
    for z in range(z0 + 2, z1 - 1, ribs):
        for x in range(x0, x1 + 1):
            for y in range(1, top + 1):
                near = min(x - x0, x1 - x)
                if near == 1 and y < top or near + (top - y) in (3,) and near > 0:
                    cells[(x, y, z)] = RIB
        for x in range(x0 + 3, x1 - 2):
            cells[(x, top, z)] = RIB
    mid = (x0 + x1) // 2
    for z in range(z0 + 4, z1 - 1, ribs):
        for dx in ((-3, 3) if x1 - x0 > 10 else (0,)):
            cells[(mid + dx, top, z)] = LAMP
    return cells


def door(cells, x0, x1, top, z):
    for x in range(x0 - 1, x1 + 2):
        for y in range(1, top + 2):
            cells[(x, y, z)] = AIR if x0 <= x <= x1 and y <= top else RIB


def interior():
    cells = {}
    room(cells, 4, 16, 24, 36, 6)          # the receiving bay
    room(cells, 3, 17, 14, 24, 6)          # the hall: records and the wardrobe
    room(cells, 1, 19, 0, 14, 9, 5)        # the bridge
    door(cells, 9, 11, 3, 24)
    door(cells, 9, 11, 3, 14)
    # the eyes: two windows over the bridge, dark behind the portals, lidded
    for x0 in (3, 12):
        for x in range(x0 - 1, x0 + 7):
            for y in range(2, 8):
                inside = x0 <= x < x0 + 6 and 3 <= y < 7
                cells[(x, y, 0)] = GLASS if inside else RIB
        for x in range(x0 - 1, x0 + 7):
            cells[(x, 7, 1)] = "minecraft:polished_deepslate_stairs[facing=north,half=top,shape=straight]"
            cells[(x, 2, 1)] = "minecraft:polished_deepslate_slab[type=top]"
    for y in range(2, 8):
        cells[(10, y, 1)] = RIB
    # the captain's step
    for x in range(7, 14):
        for z in range(8, 12):
            cells[(x, 1, z)] = FLOOR
        cells[(x, 1, 7)] = "minecraft:polished_deepslate_stairs[facing=south,half=bottom,shape=straight]"
        cells[(x, 1, 12)] = "minecraft:polished_deepslate_stairs[facing=north,half=bottom,shape=straight]"
    cells[(10, 2, 9)] = station("helm", "north")
    for x in (7, 13):
        for z in (8, 11):
            cells[(x, 2, z)] = "minecraft:waxed_copper_grate"
            cells[(x, 3, z)] = "minecraft:waxed_copper_bulb[lit=true,powered=false]"
        for z in (9, 10):
            cells[(x, 2, z)] = "minecraft:iron_bars[north=true,south=true,east=false,west=false]"
    for x in (4, 5, 15, 16):
        cells[(x, 1, 4)] = station("desk", "south")
    # the panels she is worked from, under the windows
    for x, name in ((8, "legs"), (10, "neck"), (12, "hands"), (14, "systems")):
        cells[(x, 1, 5)] = station(name, "south")
    for z in (7, 9):
        cells[(3, 1, z)] = station("desk", "east")
        cells[(17, 1, z)] = station("desk", "west")
    # the hall
    cells[(5, 1, 19)] = station("wardrobe", "east")
    cells[(5, 1, 21)] = station("wardrobe", "east")
    cells[(15, 1, 19)] = station("records", "west")
    cells[(15, 1, 21)] = station("desk", "west")
    for z in (19, 21):
        cells[(5, 2, z)] = AIR
    # the bay
    cells[(10, 1, 33)] = station("receiver", "north")
    for x, z in ((9, 33), (11, 33), (10, 34), (9, 34), (11, 34), (9, 32), (11, 32)):
        cells[(x, 0, z)] = LAMP if (x, z) == (10, 34) else RIB
    cells[(7, 1, 25)] = station("security", "south")
    cells[(13, 1, 34)] = station("reactor", "north")
    cells[(7, 1, 34)] = station("reactor", "north")
    for x in (7, 13):
        cells[(x, 3, 34)] = "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]"
    for x, face in ((5, "east"), (15, "west")):  # the antibodies' docks, high in the walls
        for z in (28, 32):
            cells[(x, 4, z)] = "minecraft:waxed_exposed_copper_grate"
            cells[(x, 3, z)] = f"minecraft:waxed_copper_trapdoor[facing={face},half=top,open=false,powered=false]"
    for (x, y, z), state in list(cells.items()):  # the tall ones can be used by their upper half too
        if any(state.startswith(f"tardis_rb:teselecta_{s}[") for s in ("helm", "wardrobe", "reactor")):
            cells[(x, y + 1, z)] = "tardis_rb:teselecta_station_top"
    write_structure(os.path.join(DATA, "structure", "teselecta", "interior.nbt"), cells)


def write_structure(path, cells):
    palette, index, out = [], {}, []
    for pos, state in sorted(cells.items()):
        if state not in index:
            index[state] = len(palette)
            name, _, props = state.partition("[")
            entry = {"Name": name}
            if props:
                entry["Properties"] = dict(p.split("=") for p in props.rstrip("]").split(","))
            palette.append(entry)
        out.append({"pos": [nbt.Int(v) for v in pos], "state": nbt.Int(index[state])})
    os.makedirs(os.path.dirname(path), exist_ok=True)
    nbt.write(path, {"DataVersion": nbt.Int(3955), "size": [nbt.Int(v) for v in SIZE], "palette": palette,
                     "blocks": out, "entities": []})


if __name__ == "__main__":
    machine()
    antibody()
    officer("officer_captain", 1, (178, 126, 92), (38, 30, 28), False, True)
    officer("officer_1", 2, (232, 190, 160), (122, 72, 40), True, False)
    officer("officer_2", 3, (120, 80, 58), (22, 18, 18), False, False)
    officer("officer_3", 4, (244, 206, 180), (186, 150, 92), False, False)
    blocks()
    models()
    items()
    interior()
