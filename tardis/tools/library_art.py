"""The Great Library's block and item pictures, models, block states, names, loot, recipe, advancements and tags. All
drawn and written here; edit this, not the files it makes. Run from the repo root:

    python3 tardis/tools/library_art.py [preview.png]
"""
import json
import os
import sys

import numpy as np
from PIL import Image

RES = "tardis/src/main/resources"
RNG = np.random.default_rng(4022)
BRASS, COPPER, SLATE, WOOD = (176, 134, 66), (150, 92, 66), (58, 62, 70), (74, 50, 32)
PAPER, GREEN = (222, 208, 172), (120, 220, 180)
MADE = {}


def out(path, data):
    full = os.path.join(RES, path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


def tone(c, k):
    return tuple(int(max(0, min(255, v * k))) for v in c)


def plate(base, grain=0.1, rim=True):
    """A 16 x 16 face lit from the top left, with a worn edge."""
    p = np.zeros((16, 16, 4), np.uint8)
    p[..., 3] = 255
    streak = RNG.random((16, 1)) * 0.6 + RNG.random((16, 16)) * 0.4
    for y in range(16):
        for x in range(16):
            k = 1.04 - 0.008 * (x + y) + (streak[y, x] - 0.5) * grain * 2
            if rim:
                k *= 1.22 if x == 0 or y == 0 else 0.68 if x == 15 or y == 15 else 1
            p[y, x, :3] = tone(base, k)
    return p


def box(p, x0, y0, x1, y1, c, light=1.0):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            p[y, x] = tone(c, light * (0.95 + RNG.random() * 0.1)) + (255,)


def inset(p, x0, y0, x1, y1, c):
    box(p, x0, y0, x1, y1, c)
    for x in range(x0, x1 + 1):
        p[y0, x, :3] = tone(c, 0.55)
        p[y1, x, :3] = tone(c, 1.25)
    for y in range(y0, y1 + 1):
        p[y, x0, :3] = tone(c, 0.6)
        p[y, x1, :3] = tone(c, 1.15)


def save(p, path):
    img = Image.fromarray(p)
    full = os.path.join(RES, "assets/tardis_rb/textures", path + ".png")
    os.makedirs(os.path.dirname(full), exist_ok=True)
    img.save(full)
    MADE[path] = img


def pictures():
    d = "block/library/"
    # the machines' plain side: copper over slate, riveted
    side = plate(SLATE)
    box(side, 0, 0, 15, 2, COPPER, 1.05)
    box(side, 0, 13, 15, 15, COPPER, 0.8)
    for x in (2, 7, 12):
        side[1, x, :3] = tone(BRASS, 1.3)
        side[14, x, :3] = tone(BRASS, 1.0)
    save(side, d + "machine_side")
    top = plate(COPPER)
    inset(top, 3, 3, 12, 12, tone(COPPER, 0.82))
    save(top, d + "machine_top")
    # lighting desk: a big two-pole knife switch and floor lamps
    desk = side.copy()
    inset(desk, 2, 4, 13, 12, (34, 40, 44))
    for x in (5, 10):
        box(desk, x, 5, x, 11, BRASS, 1.1)
        desk[5, x, :3] = tone(BRASS, 1.5)
    box(desk, 4, 6, 11, 7, (140, 44, 36))
    desk[6, 4:12, :3] = tone((190, 70, 54), 1)
    for x in (3, 7, 12):
        desk[11, x, :3] = (240, 196, 96)
    save(desk, d + "lighting_desk")
    # returns desk: a slot, paper in it, a brass flap
    ret = side.copy()
    inset(ret, 2, 5, 13, 9, (18, 16, 18))
    box(ret, 4, 7, 11, 8, PAPER)
    box(ret, 4, 8, 11, 8, PAPER, 0.8)
    box(ret, 2, 10, 13, 11, BRASS)
    ret[10, 2:14, :3] = tone(BRASS, 1.35)
    save(ret, d + "returns_desk")
    # courtesy node: carved stone, and a face somebody gave it
    stone = (168, 162, 150)
    ns = plate(stone, 0.08)
    save(ns, d + "node_side")
    face = np.zeros((16, 16, 4), np.uint8)
    for y in range(16):
        for x in range(16):
            r = ((x - 7.5) / 5.4) ** 2 + ((y - 7.5) / 7.2) ** 2
            if r <= 1:
                k = 1.12 - 0.3 * r - 0.012 * (x - 4)
                face[y, x] = tone((196, 178, 158), k * (0.97 + RNG.random() * 0.06)) + (255,)
    for x in (5, 10):
        face[6, x - 1:x + 1, :3] = (96, 82, 74)
        face[7, x - 1:x + 1, :3] = (150, 214, 196)
        face[5, x - 1:x + 1, :3] = (150, 132, 116)
    face[7:10, 7, :3] = (170, 150, 132)
    face[7:10, 8, :3] = (214, 196, 176)
    face[11, 6:10, :3] = (136, 92, 84)
    face[12, 6:10, :3] = (182, 160, 142)
    save(face, d + "node_face")
    # marked shelf: old spines, and a brass label
    shelf = plate(WOOD)
    colours = [(112, 40, 38), (44, 66, 92), (52, 86, 60), (128, 96, 48), (82, 54, 92), (60, 60, 64)]
    for row in (1, 9):
        x = 1
        while x < 15:
            w = int(RNG.integers(1, 4))
            w = min(w, 15 - x)
            c = colours[int(RNG.integers(len(colours)))]
            h = int(RNG.integers(4, 7))
            box(shelf, x, row, x + w - 1, row + 5, (20, 14, 12))
            box(shelf, x, row + 6 - h, x + w - 1, row + 5, c)
            shelf[row + 6 - h:row + 6, x, :3] = tone(c, 1.3)
            if h > 4:
                shelf[row + 3, x:x + w, :3] = tone(BRASS, 1.1)
            x += w
    box(shelf, 0, 7, 15, 8, WOOD, 1.2)
    box(shelf, 4, 6, 11, 9, BRASS)
    shelf[6, 4:12, :3] = tone(BRASS, 1.35)
    shelf[7, 5:11, :3] = PAPER
    shelf[8, 5:11, :3] = PAPER
    shelf[7, [5, 7, 8, 10], :3] = (70, 58, 48)
    shelf[8, [6, 7, 9], :3] = (70, 58, 48)
    save(shelf, d + "marked_shelf")
    save(plate(WOOD), d + "marked_shelf_top")
    # vault
    pl = plate((92, 98, 104), 0.06)
    for a in (2, 13):
        for b in (2, 13):
            pl[a, b, :3] = tone(BRASS, 1.25)
            pl[a + (1 if a < 8 else -1), b, :3] = tone((92, 98, 104), 0.7)
    inset(pl, 5, 5, 10, 10, (80, 86, 92))
    save(pl, d + "vault_plating")
    vd = plate((70, 72, 78), 0.05)
    box(vd, 7, 0, 8, 15, (24, 24, 28))
    for y in (3, 11):
        box(vd, 1, y, 14, y + 1, BRASS)
        vd[y, 1:15, :3] = tone(BRASS, 1.35)
    vd[7:9, 6:10, :3] = GREEN
    save(vd, d + "vault_door")
    # lamp: a milk glass globe
    for lit in (False, True):
        g = np.zeros((16, 16, 4), np.uint8)
        g[..., 3] = 255
        for y in range(16):
            for x in range(16):
                r = min(1.0, np.hypot(x - 7.5, y - 7) / 10)
                c = np.array((255, 248, 214)) * (1 - 0.18 * r) if lit else np.array((104, 108, 104)) * (1 - 0.35 * r)
                g[y, x, :3] = np.clip(c + RNG.random() * 5, 0, 255)
        for i in range(16):
            for e in (0, 15):
                g[e, i, :3] = g[i, e, :3] = tone(BRASS, 1.15 if e == 0 else 0.8)
        save(g, d + "lamp" + ("_on" if lit else ""))
    # core: light moving in glass, four frames
    frames = np.zeros((16 * 8, 16, 4), np.uint8)
    for f in range(8):
        for y in range(16):
            for x in range(16):
                r = np.hypot(x - 7.5, y - 7.5)
                w = 0.5 + 0.5 * np.sin(r * 1.1 - f * np.pi / 4) * np.cos(np.arctan2(y - 7.5, x - 7.5) * 3 + f * np.pi / 4)
                k = 0.45 + 0.55 * w + max(0, 0.5 - r / 10)
                frames[f * 16 + y, x] = tone((110, 214, 190), k) + (255,)
    save(frames, d + "core_light")
    out("assets/tardis_rb/textures/block/library/core_light.png.mcmeta", {"animation": {"frametime": 4,
                                                                                         "interpolate": True}})
    # items
    vol = np.zeros((16, 16, 4), np.uint8)
    box(vol, 3, 2, 12, 13, (36, 84, 74))
    box(vol, 3, 2, 4, 13, (24, 58, 52))
    box(vol, 5, 13, 12, 14, PAPER)
    box(vol, 3, 14, 12, 14, (24, 58, 52))
    for (x, y) in ((5, 3), (11, 3), (5, 12), (11, 12)):
        vol[y, x, :3] = tone(BRASS, 1.3)
    box(vol, 6, 5, 10, 8, BRASS, 1.1)
    vol[6:8, 7:10, :3] = GREEN
    save(vol, "item/index_volume")
    tic = np.zeros((16, 16, 4), np.uint8)
    box(tic, 1, 4, 14, 11, PAPER)
    tic[4, 1:15, :3] = tone(PAPER, 1.12)
    tic[11, 1:15, :3] = tone(PAPER, 0.72)
    for y in range(5, 11, 2):
        tic[y, 11] = tone(PAPER, 0.55) + (255,)
    for y in (4, 11):
        tic[y, [1, 14]] = 0
    box(tic, 3, 6, 6, 9, (36, 84, 74))
    tic[7, 4:6, :3] = GREEN
    for y in (6, 8):
        tic[y, 8:10, :3] = (96, 76, 60)
    save(tic, "item/readers_ticket")


FACES = ("north", "south", "east", "west", "up", "down")
T = "tardis_rb:block/library/"


def cube(a, b, tex, only=None, light=0):
    e = {"from": a, "to": b, "faces": {f: {"texture": "#" + (tex[f] if isinstance(tex, dict) else tex)}
                                       for f in (only or FACES)}}
    if light:
        e["neoforge_data"] = {"block_light": light, "sky_light": light}
    return e


def models():
    m = "assets/tardis_rb/models/"
    turn = {"north": 0, "east": 90, "south": 180, "west": 270}

    def horizontal(name, model):
        out(m + f"block/library/{name}.json", model)
        out(f"assets/tardis_rb/blockstates/{name}.json", {"variants": {f"facing={d}": {"model": T + name, "y": y}
                                                                      for d, y in turn.items()}})
        out(m + f"item/{name}.json", {"parent": T + name})

    for name, front in (("lighting_desk", "lighting_desk"), ("returns_desk", "returns_desk")):
        horizontal(name, {"parent": "minecraft:block/orientable", "textures": {
            "front": T + front, "side": T + "machine_side", "top": T + "machine_top"}})
    horizontal("marked_shelf", {"parent": "minecraft:block/cube_column", "textures": {
        "side": T + "marked_shelf", "end": T + "marked_shelf_top"}})
    head = {"north": "face"}
    horizontal("courtesy_node", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
                                 "textures": {"side": T + "node_side", "face": T + "node_face", "metal": T + "machine_top",
                                              "particle": T + "node_side"},
                                 "elements": [cube([3, 0, 3], [13, 2, 13], "metal"), cube([5, 2, 5], [11, 5, 11], "side"),
                                              cube([3, 5, 5], [13, 16, 13], "side"),
                                              {"from": [2, 4, 4.9], "to": [14, 16, 4.9],
                                               "faces": {"north": {"texture": "#face", "uv": [0, 0, 16, 16]}},
                                               "neoforge_data": {"block_light": 9, "sky_light": 9}}]})
    horizontal("library_core", {"parent": "minecraft:block/block", "textures": {
        "metal": T + "machine_side", "top": T + "machine_top", "light": T + "core_light", "particle": T + "core_light"},
        "elements": [cube([1, 0, 1], [15, 3, 15], {f: "metal" if f not in ("up", "down") else "top" for f in FACES}),
                     cube([3.5, 3.5, 3.5], [12.5, 13.5, 12.5], "light", light=15),
                     cube([2, 3, 2], [4, 14, 4], "top"), cube([12, 3, 2], [14, 14, 4], "top"),
                     cube([2, 3, 12], [4, 14, 14], "top"), cube([12, 3, 12], [14, 14, 14], "top"),
                     cube([1, 14, 1], [15, 16, 15], {f: "metal" if f not in ("up", "down") else "top" for f in FACES})]})
    for name in ("vault_plating", "vault_door"):
        out(m + f"block/library/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": T + name}})
        out(f"assets/tardis_rb/blockstates/{name}.json", {"variants": {"": {"model": T + name}}})
        out(m + f"item/{name}.json", {"parent": T + name})
    variants = {}
    for on in ("", "_on"):
        light = 15 if on else 0
        out(m + f"block/library/lamp_wall{on}.json", {"parent": "minecraft:block/cube_all", "textures": {
            "all": T + "lamp" + on}})
        out(m + f"block/library/lamp_hanging{on}.json", {"parent": "minecraft:block/block", "textures": {
            "globe": T + "lamp" + on, "metal": T + "machine_top", "particle": T + "lamp" + on},
            "elements": [cube([4, 3, 4], [12, 11, 12], "globe", light=light), cube([5, 11, 5], [11, 12, 11], "metal"),
                         cube([7, 12, 7], [9, 16, 9], "metal")]})
        for h in ("false", "true"):
            variants[f"hanging={h},lit={'true' if on else 'false'}"] = {
                "model": T + ("lamp_hanging" if h == "true" else "lamp_wall") + on}
    out("assets/tardis_rb/blockstates/library_lamp.json", {"variants": variants})
    out(m + "item/library_lamp.json", {"parent": T + "lamp_hanging_on"})
    for name in ("index_volume", "readers_ticket"):
        out(m + f"item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "tardis_rb:item/" + name}})


ROOMS = {"atrium": "Atrium", "vault": "Vault", "returns": "Returns", "stairs": "Stairs down", "landing": "Stairs up",
         "stacks": "Stacks", "reading": "Reading room", "node": "Courtesy node", "lights": "Lighting",
         "camp": "Reading room", "archive": "Archive", "nest": "Botany"}
ADVANCEMENTS = {
    "silence": ("Silence in the Library", "Set foot in a Great Library", "tardis_rb:readers_ticket", None),
    "lights": ("Who Turned On the Lights?", "Light a floor of the Library. For a while", "tardis_rb:lighting_desk", "silence"),
    "returns": ("Long Overdue", "Bring back every volume of the index", "tardis_rb:index_volume", "silence"),
    "saved": ("Saved", "Die in the Library, and be kept", "minecraft:totem_of_undying", "returns"),
    "lit": ("Everybody Lives", "Hold out until every lamp in the Library is lit", "tardis_rb:library_lamp", "returns"),
    "theirs": ("Not Every Shadow", "Leave the Library to those who hatched in it", "minecraft:dark_oak_sapling", "returns"),
}


def names():
    """Lang: names here, and every line written in the code beside its fallback."""
    import re
    lang = {"itemGroup.tardis_rb.great_library": "The Great Library"}
    for b, n in {"library_lamp": "Reading Lamp", "marked_shelf": "Marked Shelf", "courtesy_node": "Courtesy Node",
                 "lighting_desk": "Lighting Desk", "returns_desk": "Returns Desk", "vault_plating": "Vault Plating",
                 "vault_door": "Vault Door", "library_core": "Library Core"}.items():
        lang["block.tardis_rb." + b] = n
    lang["item.tardis_rb.index_volume"] = "Index Volume"
    lang["item.tardis_rb.readers_ticket"] = "Reader's Ticket"
    for k, (title, desc, _, _) in ADVANCEMENTS.items():
        lang[f"advancements.tardis_rb.great_library.{k}"] = title
        lang[f"advancements.tardis_rb.great_library.{k}.desc"] = desc
    p = "tardis_rb.great_library."
    for k, n in ROOMS.items():
        lang[p + "room." + k] = n
    for s in ("north", "east", "south", "west"):
        lang[p + "way." + s] = s
    for s in ("north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west"):
        lang[p + "point." + s] = s.replace("_", "-")
    src = "tardis/src/main/java/com/porcupinestudios/tardisrb/creature/vashta/library/"
    text = r'"((?:[^"\\]|\\.)*)"((?:\s*\+\s*"(?:[^"\\]|\\.)*")*)'
    for f in sorted(os.listdir(src)):
        if not f.endswith(".java"):
            continue
        code = open(src + f).read()
        for call, prefix in ((r"\btell\(\w+, ", p), (r"\bline\(", p), (r"\boption\(", p + "say."),
                             (r"translatableWithFallback\(\s*", "")):
            for m in re.finditer(call + r'"([\w.]+)",\s*' + text, code):
                whole = m.group(2) + "".join(re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(3)))
                lang[prefix + m.group(1)] = whole
        if f == "LibraryTalk.java":
            node = re.search(r'"node\.story\." \+.*?List\.of\((.*?)\)\s*\.get', code, re.S).group(1)
            for i, m in enumerate(re.finditer(text, node)):
                lang[f"{p}node.story.{i}"] = m.group(1) + "".join(re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(2)))
            down = re.search(r'last \? "node.returns" : "node.down", last \? ' + text + r"\s*:\s*" + text, code)
            for key, a, b in (("node.returns", 1, 2), ("node.down", 3, 4)):
                lang[p + key] = down.group(a) + "".join(re.findall(r'"((?:[^"\\]|\\.)*)"', down.group(b)))
            lang[p + "node.title"], lang[p + "core.title"] = "Courtesy Node", "Library Core"
            lang[p + "say.light!"], lang[p + "say.leave!"] = "Light it. All of it.", "It is theirs."
    out("assets/tardis_rb_library/lang/en_us.json", lang)


def item(name, weight=1, low=1, high=1, **functions):
    e = {"type": "minecraft:item", "name": name, "weight": weight}
    f = []
    if high > 1:
        f.append({"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}})
    if functions.get("enchant"):
        f.append({"function": "minecraft:enchant_with_levels", "levels": {"type": "minecraft:uniform", "min": 15, "max": 30}})
    if functions.get("worn"):
        f.append({"function": "minecraft:set_damage", "damage": {"type": "minecraft:uniform", "min": 0.3, "max": 0.8}})
    if f:
        e["functions"] = f
    return e


def pool(rolls, *entries):
    return {"rolls": rolls if isinstance(rolls, int) else {"type": "minecraft:uniform", "min": rolls[0], "max": rolls[1]},
            "entries": list(entries)}


def data():
    d = "data/tardis_rb/"
    rb = "tardis_rb:"
    suit = [item(rb + "expedition_suit_" + p, worn=True) for p in ("helmet", "chestplate", "leggings", "boots")]
    tables = {
        "camp": [pool(1, item(rb + "photon_torch", 3, worn=True), item(rb + "shadow_counter", 2), item(rb + "neural_relay", 1)),
                 pool((2, 4), item("minecraft:torch", 4, 4, 12), item(rb + "containment_jar", 2, 1, 2),
                      item("minecraft:bread", 3, 2, 5), item(rb + "sunlamp", 1), item("minecraft:map", 1)),
                 pool((0, 1), *suit)],
        "archive": [pool((3, 5), item("minecraft:book", 6, 2, 6), item("minecraft:paper", 4, 4, 12),
                         item("minecraft:ink_sac", 2, 1, 4), item("minecraft:emerald", 2, 1, 4),
                         item("minecraft:amethyst_shard", 2, 2, 5), item("minecraft:book", 2, enchant=True)),
                    pool((0, 1), item("minecraft:name_tag"), item("minecraft:experience_bottle", 2, 2, 5))],
        "nest": [pool((2, 4), item(rb + "vashta_spores", 5, 2, 5), item("minecraft:bone", 4, 2, 7),
                      item("minecraft:dark_oak_sapling", 2, 1, 3)), pool(1, *suit),
                 pool(1, item("minecraft:book", 1, enchant=True))],
        "vault": [pool((2, 3), item("minecraft:book", 3, enchant=True), item("minecraft:diamond", 2, 1, 4),
                       item("minecraft:experience_bottle", 3, 4, 10), item("minecraft:echo_shard", 1, 1, 2))],
        "lit": [pool(1, item(rb + "sunlamp", 1, 3, 4)), pool(3, item("minecraft:book", 1, enchant=True)),
                pool(1, item("minecraft:nether_star"))],
        "theirs": [pool(1, item(rb + "vashta_spores", 1, 8, 16)), pool(2, item("minecraft:book", 1, enchant=True)),
                   pool(1, item("minecraft:echo_shard", 1, 4, 8))],
    }
    for k, pools in tables.items():
        out(d + f"loot_table/great_library/{k}.json", {"type": "minecraft:" + ("gift" if k in ("lit", "theirs") else "chest"),
                                                      "pools": pools})
    for b in ("library_lamp", "marked_shelf", "courtesy_node", "lighting_desk", "returns_desk"):
        out(d + f"loot_table/blocks/{b}.json", {"type": "minecraft:block", "pools": [
            {"rolls": 1, "entries": [{"type": "minecraft:item", "name": rb + b}],
             "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    out(d + "recipe/readers_ticket.json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [
        {"item": "minecraft:paper"}, {"item": rb + "vashta_spores"}, {"tag": "c:gems/amethyst"}],
        "result": {"id": rb + "readers_ticket", "count": 1}})
    out(d + "recipe/library_lamp.json", {"type": "minecraft:crafting_shaped", "category": "building", "pattern": [
        " C ", "GLG", " G "], "key": {"C": {"tag": "c:ingots/copper"}, "G": {"tag": "c:glass_blocks"},
                                      "L": {"item": "minecraft:redstone_lamp"}},
        "result": {"id": rb + "library_lamp", "count": 2}})
    for k, (_, _, icon, parent) in ADVANCEMENTS.items():
        a = {"display": {"icon": {"id": icon}, "title": {"translate": f"advancements.tardis_rb.great_library.{k}"},
                         "description": {"translate": f"advancements.tardis_rb.great_library.{k}.desc"}},
             "criteria": {"done": {"trigger": "minecraft:impossible"}},
             "parent": rb + ("vashta/great_library/" + parent if parent else "vashta/count_the_shadows")}
        if k in ("lit", "theirs"):
            a["display"]["frame"] = "goal"
        out(d + f"advancement/vashta/great_library/{k}.json", a)
    out(d + "tags/enchantment/great_library.json", {"values": ["#minecraft:in_enchanting_table", "minecraft:mending"]})
    out(d + "tags/worldgen/biome/has_structure/great_library.json", {"values": [
        "minecraft:dark_forest", "minecraft:old_growth_spruce_taiga", "minecraft:old_growth_pine_taiga"]})
    out(d + "worldgen/structure/great_library.json", {
        "type": rb + "great_library", "biomes": "#tardis_rb:has_structure/great_library", "step": "surface_structures",
        "spawn_overrides": {"monster": {"bounding_box": "piece", "spawns": []}}, "size": 5, "floors": 3})
    out(d + "worldgen/structure_set/great_library.json", {
        "structures": [{"structure": rb + "great_library", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "spacing": 16, "separation": 7, "salt": 740219}})


def main():
    pictures()
    models()
    names()
    data()
    if len(sys.argv) > 1:
        s = 8
        sheet = Image.new("RGB", (len(MADE) * 17 * s // 2 + 17 * s, 2 * 17 * s), (40, 40, 44))
        for i, img in enumerate(MADE.values()):
            t = img.crop((0, 0, 16, 16)).resize((16 * s, 16 * s), Image.NEAREST)
            half = (len(MADE) + 1) // 2
            sheet.paste(t, ((i % half) * 17 * s, i // half * 17 * s), t)
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
