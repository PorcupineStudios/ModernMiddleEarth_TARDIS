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
