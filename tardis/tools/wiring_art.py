"""Makes the wiring blocks' look (docs/wiring.md): textures, block and item models, blockstates, loot, recipes and the
breadboard's example circuits. Run from the repo root: python3 tardis/tools/wiring_art.py"""
import json
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
ASSETS = os.path.join(ROOT, "assets", "tardis_rb")
DATA = os.path.join(ROOT, "data", "tardis_rb")
TEX = "tardis_rb:block/wiring/"
PANELS = {"logic_panel_small": (1, 1), "logic_panel_medium": (2, 1), "logic_panel_large": (3, 2)}


def save(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


# ---------------------------------------------------------------- textures

def paint(name, size, at, folder="block/wiring"):
    path = os.path.join(ASSETS, "textures", folder, name + ".png")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            img.putpixel((x, y), tuple(max(0, min(255, int(c))) for c in at(x, y)) + (255,))
    img.save(path)


def metal(base, seed, spread=9, brushed=True):
    """A cast metal: grain in short streaks, lighter toward the top left."""
    r = random.Random(seed)
    rows = [r.uniform(-spread, spread) for _ in range(16)]
    grain = [[r.uniform(-spread, spread) for _ in range(16)] for _ in range(16)]

    def at(x, y):
        g = grain[y][x // 3 if brushed else x] * 0.6 + rows[y] * 0.5 + (15 - x - y) * 0.5
        return [c + g for c in base]
    return at


def textures():
    r = random.Random(4)
    paint("strand", 16, lambda x, y: [r.randint(226, 255)] * 3)
    paint("frame", 16, metal((124, 84, 48), 1))
    paint("bracket", 16, metal((168, 122, 66), 2))
    paint("back", 16, metal((52, 47, 58), 3, 6))
    paint("copper", 16, metal((176, 104, 72), 5))
    grain = random.Random(6)

    def board(x, y):
        n = grain.uniform(-5, 5)
        hole = x % 2 == 1 and y % 2 == 1
        return [c + n for c in ((150, 140, 122) if hole else (214, 205, 184))]
    paint("board", 16, board)
    paint("case", 16, metal((206, 200, 196), 7, 10))
    r = random.Random(8)
    paint("knob", 16, lambda x, y: [236 - 5 * ((x + y) % 2) + r.uniform(-5, 5)] * 3)
    paint("glass", 16, lambda x, y: [255 if (x + y) % 16 in (3, 4) else 236 + r.uniform(-4, 4)] * 3)
    paint("screen", 16, lambda x, y: (23 + (y % 2) * 3, 19 + (y % 2) * 3, 29 + (y % 2) * 4))
    paint("trim_bronze", 16, metal((168, 118, 64), 11))
    paint("trim_iron", 16, metal((152, 156, 164), 12))
    paint("trim_oak", 16, metal((168, 122, 66), 13))

    def riveted(base, seed):
        m = metal(base, seed, 7)

        def at(x, y):
            c = m(x, y)
            if x in (1, 14) and y in (1, 14):
                return [v + 34 for v in c]
            if (x in (1, 14) and y in (2, 15)) or x in (0, 15) or y in (0, 15):
                return [v - 16 for v in c]
            return c
        return at
    paint("console_bronze", 16, riveted((126, 84, 48), 14))
    paint("console_iron", 16, riveted((104, 108, 118), 15))
    wood = random.Random(16)
    streak = [[wood.uniform(-9, 9) for _ in range(4)] for _ in range(16)]

    def planks(x, y):
        seam = y % 4 == 3 or x == (5 if y // 4 % 2 else 12)
        n = streak[y][x // 4] + (y // 4 * 7 % 5) * 3 - (34 if seam else 0) + wood.uniform(-3, 3)
        return [c + n for c in (150, 110, 66)]
    paint("console_oak", 16, planks)
    paint("stud_out", 16, lambda x, y: (214 + (x * 7 + y * 5) % 18, 58, 46))
    paint("stud_in", 16, lambda x, y: (84, 168 + (x * 7 + y * 5) % 18, 214))
    paint("socket", 16, lambda x, y: (22, 20, 26))

    def holes(x, y):
        d = max(abs(x - 4.5), abs(y - 4.5))
        if d < 1:
            return 116, 107, 92
        if d < 2:
            return (190, 181, 160) if x + y < 9 else (226, 219, 201)
        return 214, 206, 186
    paint("holes", 10, holes, "gui/logic")


# ---------------------------------------------------------------- models

def cube(a, b, tex, faces="nsewud"):
    names = {"n": "north", "s": "south", "e": "east", "w": "west", "u": "up", "d": "down"}

    def uv(f):
        lo, hi = {"n": ((0, 1), (0, 1)), "s": ((0, 1), (0, 1)), "e": ((2, 1), (2, 1)), "w": ((2, 1), (2, 1)),
                  "u": ((0, 2), (0, 2)), "d": ((0, 2), (0, 2))}[f]
        return [a[lo[0]] % 16, a[lo[1]] % 16, a[lo[0]] % 16 + min(16, b[lo[0]] - a[lo[0]]),
                a[lo[1]] % 16 + min(16, b[lo[1]] - a[lo[1]])]

    def fit(v):
        out = list(v)
        for i in (0, 1):
            if out[i + 2] > 16:
                out[i], out[i + 2] = out[i] - (out[i + 2] - 16), 16
        return [max(0, c) for c in out]
    return {"from": list(a), "to": list(b), "faces": {names[f]: {"uv": fit(uv(f)), "texture": "#" + tex} for f in faces}}


def panel(w, h, col, row):
    """One block of a panel that faces north, its back on the block to the south; column 0 is the reader's left."""
    left, right, top, bottom = col == 0, col == w - 1, row == h - 1, row == 0
    e = [cube((1 if right else 0, 1 if bottom else 0, 13), (15 if left else 16, 15 if top else 16, 16), "board", "ns")]
    y0, y1 = (1 if bottom else 0), (15 if top else 16)
    if top:
        e.append(cube((0, 15, 12), (16, 16, 16), "frame"))
    if bottom:
        e.append(cube((0, 0, 12), (16, 1, 16), "frame"))
    if left:
        e.append(cube((15, y0, 12), (16, y1, 16), "frame"))
    if right:
        e.append(cube((0, y0, 12), (1, y1, 16), "frame"))
    for on, x in ((left, 13.5), (right, 0)):
        for at, y in ((top, 13.5), (bottom, 0)):
            if on and at:
                e.append(cube((x, y, 11.7), (x + 2.5, y + 2.5, 14), "bracket"))
    return e


def scaled(elements, dx, dy, s, z):
    out = []
    for e in elements:
        c = json.loads(json.dumps(e))
        for k in ("from", "to"):
            x, y, d = e[k]
            c[k] = [(x + dx) * s, (y + dy) * s, (d - 14) * s + z]
        out.append(c)
    return out


def models():
    tex = {k: TEX + k for k in ("frame", "bracket", "board", "back", "copper", "socket")}
    tex["particle"] = TEX + "frame"
    turn = {"north": 0, "east": 90, "south": 180, "west": 270}
    for name, (w, h) in PANELS.items():
        variants = {}
        whole = []
        s = 1 / max(w, h)
        for i in range(6):
            col, row = i % w, min(i // w, h - 1)
            if i < w * h:
                e = panel(w, h, col, row)
                save(f"{ASSETS}/models/block/wiring/{name}_{i}.json",
                     {"parent": "minecraft:block/block", "textures": tex, "elements": e})
                whole += scaled(e, (w - 1 - col) * 16, row * 16 + (max(w, h) - h) * 8, s, 8)
            for f, y in turn.items():
                v = {"model": f"tardis_rb:block/wiring/{name}_{min(i, w * h - 1)}"}
                if y:
                    v["y"] = y
                variants[f"facing={f},part={i}"] = v
        save(f"{ASSETS}/blockstates/{name}.json", {"variants": variants})
        save(f"{ASSETS}/models/item/{name}.json", {
            "parent": "minecraft:block/block", "textures": tex, "elements": whole,
            "display": {"gui": {"rotation": [20, 205, 0], "scale": [0.86, 0.86, 0.86]},
                        "ground": {"translation": [0, 3, 0], "scale": [0.35, 0.35, 0.35]},
                        "fixed": {"rotation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
                        "firstperson_righthand": {"rotation": [0, 200, 0], "scale": [0.45, 0.45, 0.45]},
                        "thirdperson_righthand": {"rotation": [75, 200, 0], "translation": [0, 2.5, 0],
                                                  "scale": [0.4, 0.4, 0.4]}}})
    plates()
    consoles()
    screens()
    hub()
    small_items()


# ---------------------------------------------------------------- consoles, screens, hub, controls and buses

TURN = {"north": 0, "east": 90, "south": 180, "west": 270}
FINISHES = ("bronze", "iron", "oak")
COLS, ROWS, WIDE, HIGH, TOP, GAP = 4, 2, 4, 6.25, 1, 0.6  # as in DeskBlock


def textured(*names):
    return {k: TEX + k for k in names} | {"particle": TEX + names[0]}


def drops(name):
    save(f"{DATA}/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": f"tardis_rb:{name}"}],
        "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def on_surface(shape, x0, y0, x1, y1, z0, z1, tex, faces="nsewud"):
    """A box on a console's surface: x from the player's left, y down from the far edge, z off it; it faces north."""
    if shape == "wall":
        return cube((16 - x1, 15 - y1, 11 - z1), (16 - x0, 15 - y0, 11 - z0), tex, faces)
    if shape == "table":
        return cube((16 - x1, 13 + z0, 15 - y1), (16 - x0, 13 + z1, 15 - y0), tex, faces)
    e = cube((16 - x1, 9 + z0, 16.15 - y1), (16 - x0, 9 + z1, 16.15 - y0), tex, faces)
    e["rotation"] = {"origin": [8, 9, 1], "axis": "x", "angle": -22.5}
    return e


def slots(shape):
    e = []
    for c in range(COLS):
        for r in range(ROWS):
            x0, y0 = c * WIDE + GAP, TOP + r * HIGH + GAP
            x1, y1 = (c + 1) * WIDE - GAP, TOP + (r + 1) * HIGH - GAP
            e.append(on_surface(shape, x0, y0, x1, y1, 0, 0.12, "socket"))
            for a in ((x0, y0, x1, y0 + 0.3), (x0, y1 - 0.3, x1, y1), (x0, y0 + 0.3, x0 + 0.3, y1 - 0.3),
                      (x1 - 0.3, y0 + 0.3, x1, y1 - 0.3)):
                e.append(on_surface(shape, *a, 0, 0.35, "trim"))
            m = (x0 + x1) / 2
            for y in (y0 + 0.9, y1 - 1.4):
                e.append(on_surface(shape, m - 0.25, y, m + 0.25, y + 0.5, 0, 0.3, "bracket"))
    return e


def console_body(shape):
    if shape == "desk":
        e = [cube((0, 0, 2), (16, 1.5, 15), "trim"), cube((0, 1.5, 3), (16, 7.2, 14.6), "body"),
             cube((0, 7.2, 5), (16, 9.2, 14.6), "body"), cube((0, 9.2, 9.5), (16, 11.2, 14.6), "body"),
             cube((0, 11.2, 13), (16, 12.6, 14.6), "body"),
             on_surface(shape, 0, 0, 16, 15.15, -1.6, 0, "body"),
             on_surface(shape, 0, 14.2, 16, 15.3, -1.8, 0.45, "trim"),
             on_surface(shape, 0, -0.1, 16, 0.8, -1.4, 0.6, "trim")]
        for i in range(4):  # louvres to look at from the front, and the sockets the wires come from at the back
            e.append(cube((3, 2.4 + i * 1.1, 2.6), (13, 3 + i * 1.1, 3), "trim"))
        e.append(cube((0.5, 0.5, 14.6), (15.5, 2.6, 15), "bracket"))
        e.append(cube((3, 4.5, 14.6), (13, 8.5, 14.9), "back"))
        return e
    if shape == "table":
        e = [on_surface(shape, 0, 0, 16, 14, -2, 0, "body"), cube((0, 9.6, 2), (16, 11, 14), "trim"),
             on_surface(shape, 0, 13.5, 16, 14.2, -2.2, 0.4, "trim"), on_surface(shape, 0, -0.2, 16, 0.5, -2.2, 0.4, "trim"),
             cube((6.5, 1.5, 6.5), (9.5, 9.6, 9.5), "body"), cube((5.5, 0, 5.5), (10.5, 1.5, 10.5), "trim"),
             cube((6, 5, 6), (10, 6, 10), "trim"), cube((0, 2.5, 7.4), (16, 3.6, 8.6), "body"),
             cube((0.5, 0.5, 14.2), (15.5, 2.6, 15), "bracket"), cube((7, 0.8, 9.5), (9, 2.2, 14.2), "back")]
        return e
    return [on_surface(shape, 0, 0, 16, 14, -5, 0, "body", "nsud"), on_surface(shape, 0, -0.2, 16, 0.6, -5, 0.6, "trim"),
            on_surface(shape, 0, 13.6, 16, 14.2, -5, 0.6, "trim"), cube((0.5, 0.2, 12.5), (15.5, 1, 14.5), "bracket")]


def cheek(shape, left):
    """The end of a row, on the player's left or right (the player's left is east of a console that faces north)."""
    x = (15.45, 16) if left else (0, 0.55)
    if shape == "desk":
        return [on_surface(shape, 0 if left else 15.45, -0.2, 0.55 if left else 16, 15.4, -1.9, 0.9, "trim"),
                cube((x[0], 0, 1.8), (x[1], 8.6, 15), "trim"), cube((x[0], 8.6, 6), (x[1], 11, 15), "trim"),
                cube((x[0], 11, 11), (x[1], 13.4, 15), "trim")]
    if shape == "table":
        l0 = 13.6 if left else 0.4
        return [on_surface(shape, 0 if left else 15.45, -0.3, 0.55 if left else 16, 14.3, -2.3, 0.8, "trim")] + [
            cube((l0, 0, z), (l0 + 2, 11, z + 2), "body") for z in (2, 12)] + [
            cube((l0 - 0.3, 0, z - 0.3), (l0 + 2.3, 1, z + 2.3), "trim") for z in (2, 12)]
    return [on_surface(shape, 0 if left else 15.45, -0.3, 0.55 if left else 16, 14.3, -5, 0.9, "trim")]


def consoles():
    show = {"gui": {"rotation": [28, 200, 0], "translation": [0, 0.5, 0], "scale": [0.66, 0.66, 0.66]},
            "firstperson_righthand": {"rotation": [0, 200, 0], "scale": [0.4, 0.4, 0.4]},
            "thirdperson_righthand": {"rotation": [75, 200, 0], "translation": [0, 2.5, 0], "scale": [0.38, 0.38, 0.38]},
            "fixed": {"rotation": [0, 0, 0], "scale": [0.6, 0.6, 0.6]}}
    for shape in ("desk", "table", "wall"):
        base = {"middle": console_body(shape) + slots(shape), "left": cheek(shape, True), "right": cheek(shape, False)}
        for part, e in base.items():
            save(f"{ASSETS}/models/block/wiring/console_{shape}_{part}.json",
                 {"parent": "minecraft:block/block", "textures": textured("socket", "bracket", "back"), "elements": e})
        for finish in FINISHES:
            name = f"console_{shape}_{finish}"
            skin = {"body": TEX + "console_" + finish, "trim": TEX + "trim_" + finish, "particle": TEX + "console_" + finish}
            for part in base:
                save(f"{ASSETS}/models/block/wiring/{name}_{part}.json",
                     {"parent": f"tardis_rb:block/wiring/console_{shape}_{part}", "textures": skin})
            rows = []
            for f, y in TURN.items():
                for part, when in (("middle", {}), ("left", {"left": "false"}), ("right", {"right": "false"})):
                    m = {"model": f"tardis_rb:block/wiring/{name}_{part}"}
                    if y:
                        m["y"] = y
                    rows.append({"when": {"facing": f, **when}, "apply": m})
            save(f"{ASSETS}/blockstates/{name}.json", {"multipart": rows})
            save(f"{ASSETS}/models/item/{name}.json", {
                "parent": "minecraft:block/block", "textures": textured("socket", "bracket", "back") | skin,
                "elements": base["middle"] + base["left"] + base["right"], "display": show})
            drops(name)


def screens():
    tex = textured("frame", "bracket", "screen", "back")
    parts = {
        "middle": [cube((0, 0, 14), (16, 16, 16), "screen", "n"), cube((0, 0, 15), (16, 16, 16), "back", "s")],
        "up": [cube((0, 15, 13), (16, 16, 16), "frame")], "down": [cube((0, 0, 13), (16, 1, 16), "frame")],
        "left": [cube((15, 0, 13), (16, 16, 16), "frame")], "right": [cube((0, 0, 13), (1, 16, 16), "frame")],
    }
    for k in ("up", "down"):  # bolts at the middle of every outer edge
        y = 14.7 if k == "up" else -0.0
        parts[k].append(cube((7, y, 12.7), (9, y + 1.3, 13.2), "bracket"))
    rows = []
    for part, e in parts.items():
        save(f"{ASSETS}/models/block/wiring/display_screen_{part}.json",
             {"parent": "minecraft:block/block", "textures": tex, "elements": e})
        for f, y in TURN.items():
            m = {"model": f"tardis_rb:block/wiring/display_screen_{part}"}
            if y:
                m["y"] = y
            rows.append({"when": {"facing": f} | ({} if part == "middle" else {part: "false"}), "apply": m})
    save(f"{ASSETS}/blockstates/display_screen.json", {"multipart": rows})
    save(f"{ASSETS}/models/item/display_screen.json", {
        "parent": "minecraft:block/block", "textures": tex | {"on": TEX + "strand"},
        "elements": sum(parts.values(), []) + [tinted(cube((3 + i * 2.2, 4, 13.6), (4.4 + i * 2.2, 5 + h, 14), "on"), 0)
                                               for i, h in enumerate((2, 5, 3, 7, 6))],
        "display": {"gui": {"rotation": [20, 205, 0], "translation": [2, 0, 0], "scale": [0.8, 0.8, 0.8]},
                    "firstperson_righthand": {"rotation": [0, 200, 0], "scale": [0.4, 0.4, 0.4]}}})
    drops("display_screen")


def tinted(e, index):
    for f in e["faces"].values():
        f["tintindex"] = index
    return e


def hub():
    tex = textured("case", "frame", "bracket", "back", "copper", "socket")
    body = [cube((2.5, 0, 2.5), (13.5, 8, 13.5), "frame"), cube((2, 0, 2), (14, 1.2, 14), "bracket"),
            cube((2, 7, 2), (14, 8, 14), "bracket")]
    for a, b in (((4, 1.6, 1.8), (12, 5.6, 2.5)), ((4, 1.6, 13.5), (12, 5.6, 14.2)), ((1.8, 1.6, 4), (2.5, 5.6, 12)),
                 ((13.5, 1.6, 4), (14.2, 5.6, 12))):  # a socket on every side
        body.append(cube(a, b, "back"))
    for a, b in (((2.4, 0, 0), (13.6, 6, 2)), ((2.4, 0, 14), (13.6, 6, 16)), ((0, 0, 2.4), (2, 6, 13.6)),
                 ((14, 0, 2.4), (16, 6, 13.6))):  # reaching out to the edge, where the buses plug in
        body.append(cube(a, b, "back"))
    lid = [cube((2.4, 8, 2.4), (13.6, 9.2, 13.6), "frame"), cube((5, 9.2, 5), (11, 9.8, 11), "copper"),
           cube((7, 9.8, 7), (9, 10.4, 9), "bracket")]
    open_ = [cube((3.5, 8, 3.5), (12.5, 8.05, 12.5), "socket", "u")]
    for i in range(4):
        open_.append(cube((4 + i * 2.3, 8.05, 3.5), (5 + i * 2.3, 8.9, 12.5), "copper"))
        open_.append(cube((3.5, 8.05, 4 + i * 2.3), (12.5, 8.6, 5 + i * 2.3), "bracket"))
    up = cube((2.4, 8, 12.6), (13.6, 9.2, 23.8), "frame")
    up["rotation"] = {"origin": [8, 8, 13.2], "axis": "x", "angle": -45}
    open_.append(up)
    for name, e in (("bus_hub", body + lid), ("bus_hub_open", body + open_)):
        save(f"{ASSETS}/models/block/wiring/{name}.json",
             {"parent": "minecraft:block/block", "textures": tex, "elements": e})
    save(f"{ASSETS}/blockstates/bus_hub.json", {"variants": {
        "open=false": {"model": "tardis_rb:block/wiring/bus_hub"},
        "open=true": {"model": "tardis_rb:block/wiring/bus_hub_open"}}})
    save(f"{ASSETS}/models/item/bus_hub.json", {"parent": "tardis_rb:block/wiring/bus_hub"})
    drops("bus_hub")


def small_items():
    # what a cover looks like in the hand: a thin panel; in the world it wears another block's look
    tex = textured("frame", "bracket", "case")
    plate = [cube((0, 0, 0), (16, 3, 16), "frame"), cube((1, 3, 1), (15, 3.6, 15), "case")]
    plate += [cube((x, 3, z), (x + 1.5, 4, z + 1.5), "bracket") for x in (1, 13.5) for z in (1, 13.5)]
    save(f"{ASSETS}/models/block/wiring/wire_cover.json",
         {"parent": "minecraft:block/block", "textures": tex, "elements": plate})
    save(f"{ASSETS}/blockstates/wire_cover.json", {"variants": {"": {"model": "tardis_rb:block/wiring/wire_cover"}}})
    save(f"{ASSETS}/models/item/wire_cover.json", {"parent": "tardis_rb:block/wiring/wire_cover", "display": {
        "gui": {"rotation": [30, 225, 0], "translation": [0, 3, 0], "scale": [0.62, 0.62, 0.62]}}})

    flat = {"gui": {"rotation": [40, 205, 0], "translation": [0, 0, 0], "scale": [1.15, 1.15, 1.15]},
            "firstperson_righthand": {"rotation": [30, 200, 0], "translation": [0, 3, 0], "scale": [0.55, 0.55, 0.55]},
            "thirdperson_righthand": {"rotation": [75, 200, 0], "translation": [0, 3, 1], "scale": [0.45, 0.45, 0.45]},
            "ground": {"translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
            "fixed": {"rotation": [-90, 0, 0], "scale": [1, 1, 1]}}

    # buses: a length of casing with strands in it, more and in more layers for each tier
    tint = {4: "case_4", 8: "case_8", 16: "case_16", 32: "case_32"}
    for n, name in tint.items():
        base = {4: (229, 155, 120), 8: (199, 154, 102), 16: (240, 207, 114), 32: (159, 176, 196)}[n]
        paint(name, 16, metal([c * 0.85 for c in base], n, 10))
        row, layers = min(n, 8), (n + 7) // 8
        half = {4: 2.6, 8: 5}[row]
        h = 1.6 + (layers - 1) * 1.2
        y = 8 - h / 2
        e = [cube((8 - half, y, 0), (8 + half, y + 0.5, 16), "back"),
             cube((8 - half - 0.6, y, 0), (8 - half, y + h + 0.4, 16), "case"),
             cube((8 + half, y, 0), (8 + half + 0.6, y + h + 0.4, 16), "case")]
        colors = ["red", "yellow", "lime", "light_blue", "orange", "white", "magenta", "cyan"]
        for i in range(n):
            x = 8 + (i % row - (row - 1) / 2) * (2 * half / row)
            z = y + 0.6 + (i // 8) * 1.2
            end = 1 + (i * 5 % 4) * 0.5
            e.append(cube((x - 0.4, z, end), (x + 0.4, z + 0.8, 16 - end), colors[(i * 3 + i // 8) % 8]))
        for z in (3, 11.5):
            e.append(cube((8 - half - 0.9, y - 0.2, z), (8 + half + 0.9, y + h + 0.8, z + 1.5), "bracket"))
        save(f"{ASSETS}/models/item/bus_{n}.json", {
            "parent": "minecraft:block/block", "textures": textured("back", "bracket") | {"case": TEX + name}
            | {c: f"minecraft:block/{c}_concrete" for c in colors}, "elements": e,
            "display": flat | {"gui": {"rotation": [35, 225, 0], "scale": [0.85, 0.85, 0.85]}}})

    # controls, lying flat as they do on a table console
    tex = textured("back", "bracket", "case", "knob", "board", "glass", "socket") | {
        "red": "minecraft:block/red_concrete", "blue": "minecraft:block/light_blue_concrete",
        "lime": "minecraft:block/lime_concrete", "ink": "minecraft:block/black_concrete",
        "white": "minecraft:block/white_concrete", "orange": "minecraft:block/orange_concrete"}

    def spun(e, angle, axis="y", at=(8, 8, 8)):
        e["rotation"] = {"origin": list(at), "axis": axis, "angle": angle}
        return e
    ring = [cube((3.5, 7, 3.5), (12.5, 8, 12.5), "case"), spun(cube((3.5, 7, 3.5), (12.5, 8.02, 12.5), "case"), 45)]
    controls = {
        "switch": [cube((4, 6, 3), (12, 7, 13), "back"), cube((6, 7, 5), (10, 8, 11), "bracket"),
                   spun(cube((7.3, 7, 7.3), (8.7, 12, 8.7), "case"), 22.5, "x", (8, 7, 8)),
                   spun(cube((7, 11, 7), (9, 14, 9), "red"), 22.5, "x", (8, 7, 8))],
        "button": [cube((4, 6, 4), (12, 7, 12), "back"), cube((4.7, 7, 4.7), (11.3, 8.2, 11.3), "bracket"),
                   cube((5.7, 8.2, 5.7), (10.3, 10, 10.3), "red")],
        "lever": [cube((5, 6, 0), (11, 7, 16), "back"), cube((7.5, 7, 1), (8.5, 7.1, 15), "ink"),
                  cube((7.4, 7, 5), (8.6, 11, 6.2), "case"), cube((5.4, 10.5, 4.6), (10.6, 12.5, 6.6), "blue")]
        + [cube((x, 7, 1.5 + i * 2.5), (x + 1.4, 7.2, 1.9 + i * 2.5), "white") for i in range(6) for x in (5.5, 9.1)],
        "dial": [cube((1, 6, 2.5), (15, 7, 13.5), "back")] + ring + [
            cube((5.5, 8, 5.5), (10.5, 11, 10.5), "orange"), spun(cube((5.5, 8, 5.5), (10.5, 11.02, 10.5), "orange"), 45),
            cube((7.6, 11, 5.2), (8.4, 11.4, 8), "white")],
        "drum": [cube((0, 6, 5), (16, 7, 11), "back"), cube((0, 7, 5), (16, 8.2, 5.6), "case"),
                 cube((0, 7, 10.4), (16, 8.2, 11), "case")]
        + [cube((0.4 + i * 2.2, 7, 5.8), (2.2 + i * 2.2, 8.8, 10.2), "board" if i else "bracket") for i in range(7)]
        + [cube((1 + i * 2.2, 8.8, 7), (1.6 + i * 2.2, 8.85, 9), "ink") for i in range(7)],
        "lamp": [cube((4, 6, 4), (12, 7, 12), "back"), cube((4.7, 7, 4.7), (11.3, 8.2, 11.3), "bracket"),
                 cube((5.7, 8.2, 5.7), (10.3, 9.6, 10.3), "lime"), cube((6.5, 9.6, 6.5), (9.5, 10.4, 9.5), "white")],
        "gauge": [cube((1, 6, 2.5), (15, 7, 13.5), "back")] + ring + [
            cube((4.3, 8, 4.3), (11.7, 8.2, 11.7), "white"),
            spun(cube((7.7, 8.2, 4.2), (8.3, 8.5, 8.6), "red"), -45, "y"), cube((7.2, 8.2, 7.2), (8.8, 8.9, 8.8), "bracket")],
        "readout": [cube((0, 6, 5), (16, 7, 11), "back"), cube((0, 7, 5), (16, 7.8, 11), "case"),
                    cube((0.8, 7.8, 5.7), (15.2, 7.9, 10.3), "ink")]
        + [cube((2 + i * 2.6, 7.9, 6.8), (3.4 + i * 2.6, 8, 9.2), "lime") for i in range(5)],
    }
    for name, e in controls.items():
        save(f"{ASSETS}/models/item/control_{name}.json", {
            "parent": "minecraft:block/block", "textures": tex, "elements": e, "display": flat})


def plates():
    turn = {"up": (0, 0), "down": (180, 0), "north": (90, 0), "south": (90, 180), "west": (90, 270), "east": (90, 90)}
    tex = {k: TEX + k for k in ("frame", "bracket", "back", "copper", "socket", "stud_in", "stud_out")}
    tex["particle"] = TEX + "copper"
    for other in (False, True):
        stud = "stud_in" if other else "stud_out"
        plate = [cube((4, 0, 4), (12, 1, 12), "back"), cube((5, 1, 5), (11, 2, 11), "copper"),
                 cube((7, 2, 7), (9, 3, 9), stud)]
        plate += [cube((x, 1, z), (x + 1, 1.5, z + 1), "bracket") for x in (4, 11) for z in (4, 11)]
        plate.append(cube((11, 1, 7), (13, 2.6, 9), "bracket"))
        outs = [cube((11, 1, 10.5 - 2 * i), (13, 2.6, 11.5 - 2 * i), "stud_in" if other else "bracket") for i in range(4)]
        split = [cube((3, 0, 3), (13, 1, 13), "back"), cube((5, 1, 4), (11, 2.4, 12), "copper"),
                 cube((3, 1, 7), (5, 2.6, 9), "bracket"), cube((7, 2.4, 6), (9, 2.9, 10), stud)] + outs
        for name, e in (("signal_plate", plate), ("splitter", split)):
            save(f"{ASSETS}/models/block/wiring/{name}{'_other' if other else ''}.json",
                 {"parent": "minecraft:block/block", "textures": tex, "elements": e})
    for name in ("signal_plate", "splitter"):
        v = {}
        for f, (x, y) in turn.items():
            for other in ("false", "true"):
                m = {"model": f"tardis_rb:block/wiring/{name}{'_other' if other == 'true' else ''}"}
                if x:
                    m["x"] = x
                if y:
                    m["y"] = y
                v[f"facing={f},other={other}"] = m
        save(f"{ASSETS}/blockstates/{name}.json", {"variants": v})
        save(f"{ASSETS}/models/item/{name}.json", {
            "parent": f"tardis_rb:block/wiring/{name}",
            "display": {"gui": {"rotation": [40, 225, 0], "translation": [0, 3.5, 0], "scale": [1.05, 1.05, 1.05]}}})
        save(f"{DATA}/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": f"tardis_rb:{name}"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    # the spool: a wooden reel wound with cable, one pixel a turn
    tex = {"rim": "minecraft:block/spruce_planks", "core": "minecraft:block/stripped_spruce_log",
           "wire": TEX + "strand", "copper": TEX + "copper", "particle": TEX + "copper"}
    e = [cube((3, 2, 3), (13, 3, 13), "rim"), cube((3, 12, 3), (13, 13, 13), "rim"),
         cube((7, 1, 7), (9, 14, 9), "core")]
    for i in range(9):
        k = 4 if i % 2 else 4.4
        c = cube((k, 3 + i, k), (16 - k, 4 + i, 16 - k), "wire")
        for f in c["faces"].values():
            f["tintindex"] = 0 if i % 3 else 1
        e.append(c)
    c = cube((12, 5, 11), (13, 6, 16), "wire")
    for f in c["faces"].values():
        f["tintindex"] = 0
    e += [c, cube((12, 5, 16), (13, 6, 17), "copper")]
    save(f"{ASSETS}/models/item/wire_spool.json", {"parent": "minecraft:block/block", "textures": tex, "elements": e})


# ---------------------------------------------------------------- recipes

def recipes():
    def shaped(name, pattern, key, count=1):
        save(f"{DATA}/recipe/{name}.json", {
            "type": "minecraft:crafting_shaped", "category": "redstone", "pattern": pattern,
            "key": {k: ({"tag": v[1:]} if v[0] == "#" else {"item": v}) for k, v in key.items()},
            "result": {"id": f"tardis_rb:{name}", "count": count}})
    copper, red = "#c:ingots/copper", "#c:dusts/redstone"
    shaped("wire_spool", [" C ", "RSR", " C "], {"C": copper, "R": red, "S": "#c:rods/wooden"})
    shaped("signal_plate", ["R", "C"], {"R": red, "C": copper}, 4)
    shaped("splitter", ["RRR", "CTC"], {"R": red, "C": copper, "T": "minecraft:comparator"}, 2)
    shaped("logic_panel_small", ["CCC", "RTR", "PPP"],
           {"C": copper, "R": red, "T": "tardis_rb:temporal_circuit", "P": "#minecraft:planks"})
    shaped("logic_panel_medium", ["CTC", "SRS", "CTC"],
           {"C": copper, "R": red, "T": "tardis_rb:temporal_circuit", "S": "tardis_rb:logic_panel_small"})
    shaped("logic_panel_large", ["GTG", "MQM", "GTG"],
           {"G": "#c:ingots/gold", "Q": "#c:gems/quartz", "T": "tardis_rb:temporal_circuit",
            "M": "tardis_rb:logic_panel_medium"})
    # each bigger bus is made from two smaller ones, so nothing is thrown away by starting small
    shaped("bus_4", ["CCC", "RRR"], {"C": copper, "R": red})
    gold, quartz, iron = "#c:ingots/gold", "#c:gems/quartz", "#c:ingots/iron"
    shaped("bus_8", ["CBC", "CBC"], {"C": copper, "B": "tardis_rb:bus_4"})
    shaped("bus_16", ["GBG", "GBG"], {"G": gold, "B": "tardis_rb:bus_8"})
    shaped("bus_32", ["IBI", "QTQ", "IBI"], {"I": iron, "Q": quartz, "T": "tardis_rb:temporal_circuit",
                                             "B": "tardis_rb:bus_16"})
    shaped("bus_hub", ["CIC", "RRR", "CIC"], {"C": copper, "I": iron, "R": red})
    shaped("wire_cover", ["PIP"], {"P": "#minecraft:planks", "I": iron}, 8)
    glass = "#c:glass_panes"
    shaped("display_screen", ["CGC", "RQR", "CCC"], {"C": copper, "G": glass, "R": red, "Q": quartz}, 2)
    for finish, stuff in (("bronze", copper), ("iron", iron), ("oak", "#minecraft:planks")):
        shaped(f"console_desk_{finish}", ["SSS", "SRS", "S S"], {"S": stuff, "R": red}, 2)
        shaped(f"console_table_{finish}", ["SSS", " R ", " S "], {"S": stuff, "R": red}, 2)
        shaped(f"console_wall_{finish}", ["SS", "RR", "SS"], {"S": stuff, "R": red}, 2)
    stick = "#c:rods/wooden"
    for name, pattern, key in (
            ("switch", ["S", "R", "C"], {"S": stick, "R": red, "C": copper}),
            ("button", ["B", "R", "C"], {"B": "#minecraft:buttons", "R": red, "C": copper}),
            ("lever", ["L", "R", "C"], {"L": "minecraft:lever", "R": red, "C": copper}),
            ("dial", [" S ", "CRC"], {"S": stick, "R": red, "C": copper}),
            ("drum", ["PPP", "CRC"], {"P": "minecraft:paper", "R": red, "C": copper}),
            ("lamp", ["G", "L", "C"], {"G": glass, "L": "#c:dusts/glowstone", "C": copper}),
            ("gauge", [" G ", "CRC"], {"G": glass, "R": red, "C": copper}),
            ("readout", ["GGG", "CRC"], {"G": glass, "R": red, "C": copper})):
        shaped("control_" + name, pattern, key, 2)


# ---------------------------------------------------------------- example boards

def examples():
    """name: inputs, outputs (name, kind), parts (id: type, x, y, settings, rests, label), wires "a.i>b.j";
    a terminal is i0, i1 ... or o0, o1 ..."""
    api = "ringbearer_api:"
    none = "NaN"
    boards = {
        "warning_lamp": ([("Heat", "level")], [("Lamp", "switch")],
                         {1: ("above", 14, 4, [], [0, 12, 9], "")}, "i0.0>1.0 1.0>o0.0"),
        "launch_check": ([("Doors shut", "switch"), ("World locked", "switch")], [("Clear", "switch")],
                         {1: ("and", 14, 6, [2], [1, 1], "")}, "i0.0>1.0 i1.0>1.1 1.0>o0.0"),
        "cooler": ([("Heat", "level"), ("Burst", "switch")], [("Cooler", "switch")],
                   {1: ("above", 6, 2, [], [0, 12, 9], ""), 2: ("timer", 6, 12, [60], [0, 0], ""),
                    3: ("or", 22, 6, [2], [0, 0], "")}, "i0.0>1.0 i1.0>2.0 1.0>3.0 2.0>3.1 3.0>o0.0"),
        "governor": ([("Heat", "level"), ("Throttle", "level")], [("Throttle", "level")],
                     {1: ("above", 4, 2, [], [0, 12, 9], ""), 2: ("switch", 16, 2, [], [15, 6, 0], ""),
                      3: ("smaller", 26, 12, [2], [none, none], "")},
                     "i0.0>1.0 1.0>2.2 2.0>3.0 i1.0>3.1 3.0>o0.0"),
        "home": ([("X", "number"), ("Z", "number"), ("Save", "switch"), ("Go home", "switch")],
                 [("Target X", "number"), ("Target Z", "number")],
                 {1: ("memory", 7, 2, [0], [none, 0, 0], "Home X"), 2: ("memory", 7, 13, [0], [none, 0, 0], "Home Z"),
                  3: ("valve", 23, 4, [], [none, 0], ""), 4: ("valve", 23, 18, [], [none, 0], "")},
                 "i0.0>1.0 i1.0>2.0 i2.0>1.1 i2.0>2.1 1.0>3.0 2.0>4.0 i3.0>3.1 i3.0>4.1 3.0>o0.0 4.0>o1.0"),
        "counting": ([("Arrived", "switch"), ("Start over", "switch")], [("Trips", "number")],
                     {1: ("memory", 21, 6, [0], [none, 0, 0], "Trips"), 2: ("add", 8, 14, [2], [none, 1], ""),
                      3: ("recall", 8, 22, [1], [1], "")},
                     "3.0>2.0 2.0>1.0 i0.0>1.1 i1.0>1.2 1.0>o0.0"),
        "crew": ([("Pilot", "level"), ("Engineer", "level"), ("Crew mode", "switch")], [("Throttle", "level")],
                 {1: ("switch", 14, 8, [], [0, 0, 0], "")}, "i0.0>1.0 i1.0>1.1 i2.0>1.2 1.0>o0.0"),
        "dials": ([("Ones", "level"), ("Tens", "level"), ("Hundreds", "level"), ("Minus", "switch")],
                  [("Target X", "number")],
                  {1: ("join_digits", 14, 8, [3], [0, 0, 0, 0], "")},
                  "i3.0>1.0 i0.0>1.1 i1.0>1.2 i2.0>1.3 1.0>o0.0"),
        "vote": ([("Pilot", "switch"), ("Engineer", "switch"), ("Navigator", "switch")], [("Take off", "switch")],
                 {1: ("at_least", 7, 6, [3, 2], [0, 0, 0], ""), 2: ("pulse", 22, 7, [0], [0], "")},
                 "i0.0>1.0 i1.0>1.1 i2.0>1.2 1.0>2.0 2.0>o0.0"),
        "recorder": ([("Heat", "level")], [("A minute ago", "number")],
                     {1: ("clock", 3, 2, [2, 98], [1], "Every 5 s"), 2: ("counter", 15, 10, [1], [0, 0, 0, 1, 8], ""),
                      3: ("memory_bank", 27, 3, [0], [none, 0, 1, 1, 0], "Heat log")},
                     "i0.0>3.0 1.0>3.1 1.0>2.0 2.0>3.2 2.0>3.3 3.0>o0.0"),
    }
    boards["recorder"][1][0] = ("Latest", "number")
    colors = [14, 4, 5, 3, 1, 2, 9, 10]

    def end(t):
        n, i = t.split(".")
        return (-1 - int(n[1:]) if n[0] in "io" else int(n)), int(i)
    for name, (ins, outs, parts, wires) in boards.items():
        c = {"dataVersion": 1, "parts": [], "wires": [],
             "inputs": [{"name": n, "kind": k, "color": colors[i]} for i, (n, k) in enumerate(ins)],
             "outputs": [{"name": n, "kind": k, "color": colors[-1 - i]} for i, (n, k) in enumerate(outs)]}
        for i, (t, x, y, settings, rests, label) in parts.items():
            c["parts"].append({"id": i, "type": api + t, "x": x, "y": y, "settings": [str(s) for s in settings],
                               "rests": [str(s) for s in rests], "label": label})
        for i, w in enumerate(wires.split()):
            a, b = (end(t) for t in w.split(">"))
            color = c["inputs"][-1 - a[0]]["color"] if a[0] < 0 else colors[(a[0] + 3) % 8]
            c["wires"].append({"from": a[0], "out": a[1], "to": b[0], "in": b[1], "color": color})
        save(f"{ASSETS}/logic_examples/{name}.json", c)


if __name__ == "__main__":
    textures()
    models()
    recipes()
    examples()
