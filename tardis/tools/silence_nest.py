"""
The Silence's nest (docs/plans/silence.md): the buried chamber a NestStructure puts at the foot of its shaft.
An octagonal hall like the inside of their time ship: dark ribs rising to a stepped dome, a dais with the perception
filter core under a hanging rotor of rods and chains, a ring of old copper and dim bulbs in the floor, and
alcoves behind bars. The Silents hang from the dome; the core's block entity puts them there.

Writes data/tardis_rb/structure/silence/nest.nbt. The passage comes in at the middle of the north side, floor at y 0
(creature/silence/world/NestStructure: SIZE, SHAFT). Run from the repo root: python3 tardis/tools/silence_nest.py
"""
import math
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import rooms  # noqa: E402

nbt = rooms.nbt
SIZE = (25, 13, 25)
C = 12
R = 11          # to the inside face of the wall
AIR = "minecraft:air"
rng = random.Random(1969)


def pick(*weighted):
    n = rng.uniform(0, sum(w for _, w in weighted))
    for b, w in weighted:
        n -= w
        if n <= 0:
            return b
    return weighted[-1][0]


def wall(y):
    if y in (3, 4) and rng.random() < 0.10:
        return "tardis_rb:scratched_deepslate"
    if y == 1:
        return "minecraft:polished_deepslate"
    if y >= 8:
        return pick(("minecraft:deepslate_tiles", 6), ("minecraft:cracked_deepslate_tiles", 2),
                    ("minecraft:polished_blackstone", 1))
    return pick(("minecraft:deepslate_bricks", 7), ("minecraft:cracked_deepslate_bricks", 2),
                ("minecraft:deepslate_tiles", 1), ("minecraft:tuff_bricks", 1))


def octagon(x, z):
    """Distance from the middle measured the octagon's way."""
    dx, dz = abs(x - C), abs(z - C)
    return max(dx, dz, (dx + dz) / math.sqrt(2))


def height(d):
    """Where the dome's underside is, by distance from the middle."""
    return 11 if d <= 5 else 10 if d <= 7.5 else 9 if d <= 9.5 else 8


def build():
    cells = {}
    for x in range(SIZE[0]):
        for z in range(SIZE[2]):
            d = octagon(x, z)
            if d > R + 1.2:
                continue
            for y in range(SIZE[1]):
                if y == 0:
                    b = floor(x, z, d)
                elif d > R:
                    b = wall(y)
                elif y >= height(d):
                    b = wall(y)
                else:
                    b = AIR
                cells[x, y, z] = b
    ribs(cells)
    alcoves(cells)
    dais(cells)
    rotor(cells)
    passage(cells)
    return cells


def floor(x, z, d):
    dx, dz = abs(x - C), abs(z - C)
    if 7 <= d < 8:
        return ("minecraft:waxed_oxidized_copper_bulb[lit=true,powered=false]" if (x * 3 + z) % 4 == 0 else
                "minecraft:waxed_oxidized_cut_copper")
    if (dx == dz or dx == 0 or dz == 0) and d > 4:
        return "minecraft:polished_blackstone"
    return pick(("minecraft:deepslate_tiles", 6), ("minecraft:cracked_deepslate_tiles", 1),
                ("minecraft:polished_deepslate", 1))


def ribs(cells):
    """Eight ribs: posts at the octagon's corners, leaning in along the dome towards the rotor."""
    for k in range(8):
        a = math.radians(22.5 + 45 * k)
        ux, uz = math.sin(a), math.cos(a)
        for y in range(1, 8):
            r = 10.6 - (0.5 if y > 5 else 0)
            p = (round(C + ux * r), y, round(C + uz * r))
            cells[p] = "minecraft:waxed_exposed_copper_bulb[lit=true,powered=false]" if y == 4 else \
                "minecraft:polished_blackstone" if y < 6 else "minecraft:polished_blackstone_bricks"
        for i in range(30):
            r = 10.4 - i * 0.22
            y = height(octagon(round(C + ux * r), round(C + uz * r))) - 1
            p = (round(C + ux * r), y, round(C + uz * r))
            if r > 4:
                cells[p] = "minecraft:polished_blackstone_bricks"


def alcoves(cells):
    """Barred recesses in the east, west and south walls: two hold what they took from people."""
    for side, (sx, sz) in enumerate(((1, 0), (-1, 0), (0, 1))):
        for w in range(-1, 2):
            x, z = C + sx * 11 + sz * w, C + sz * 11 + sx * w
            for y in (1, 2, 3):
                cells[x, y, z] = AIR
            bx, bz = C + sx * 12 + sz * w, C + sz * 12 + sx * w
            for y in range(0, 5):
                cells[bx, y, bz] = "tardis_rb:scratched_deepslate" if y in (2, 3) else "minecraft:deepslate_bricks"
            cells[x, 0, z] = "minecraft:polished_blackstone"
        x, z = C + sx * 11, C + sz * 11
        if side < 2:
            facing = "west" if sx > 0 else "east"
            cells[x, 1, z] = f"minecraft:chest[facing={facing},type=single,waterlogged=false]"
        else:
            cells[x, 1, z] = "minecraft:polished_blackstone"
            cells[x, 2, z] = "minecraft:waxed_oxidized_copper_bulb[lit=true,powered=false]"
        for w in (-1, 1):
            along = "north=true,south=true,east=false,west=false" if sx else \
                "north=false,south=false,east=true,west=true"
            for y in (1, 2, 3):
                cells[C + sx * 10 + sz * w, y, C + sz * 10 + sx * w] = f"minecraft:iron_bars[{along},waterlogged=false]"


def dais(cells):
    for x in range(C - 3, C + 4):
        for z in range(C - 3, C + 4):
            d = octagon(x, z)
            if d <= 2.2:
                cells[x, 1, z] = "minecraft:polished_blackstone_bricks"
            elif d <= 3.2:
                cells[x, 1, z] = "minecraft:polished_blackstone_brick_slab[type=bottom,waterlogged=false]"
    for dx, dz in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
        cells[C + dx, 2, C + dz] = "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]"
    cells[C, 2, C] = "tardis_rb:perception_filter_core"


def rotor(cells):
    """What hangs over the core."""
    chain = "minecraft:chain[axis=y,waterlogged=false]"
    down = "minecraft:lightning_rod[facing=down,powered=false,waterlogged=false]"
    for y in range(7, 11):
        cells[C, y, C] = "minecraft:waxed_weathered_copper_grate"
    cells[C, 6, C] = "minecraft:waxed_exposed_copper_bulb[lit=true,powered=false]"
    cells[C, 5, C] = down
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        cells[C + dx, 10, C + dz] = "minecraft:polished_blackstone_bricks"
        cells[C + dx, 9, C + dz] = "minecraft:polished_blackstone_brick_wall"
        cells[C + dx, 8, C + dz] = chain
        cells[C + dx, 7, C + dz] = down
    for dx, dz in ((3, 2), (-2, 3), (-3, -2), (2, -3)):
        for y in range(8 if dx > 0 else 7, 11):
            cells[C + dx, y, C + dz] = chain


def passage(cells):
    for x in range(C - 2, C + 3):
        for z in range(0, 3):
            for y in range(0, 5):
                inside = abs(x - C) <= 1 and 1 <= y <= 3
                cells[x, y, z] = AIR if inside else wall(y) if y else "minecraft:deepslate_tiles"


def write(cells):
    palette, index, blocks = [], {}, []
    for pos, state in sorted(cells.items()):
        if state not in index:
            index[state] = len(palette)
            name, _, props = state.partition("[")
            entry = {"Name": name}
            if props:
                entry["Properties"] = dict(p.split("=") for p in props.rstrip("]").split(","))
            palette.append(entry)
        block = {"pos": [nbt.Int(v) for v in pos], "state": nbt.Int(index[state])}
        if state.startswith("minecraft:chest"):
            block["nbt"] = {"id": "minecraft:chest", "LootTable": "tardis_rb:chests/silence_nest"}
        blocks.append(block)
    out = os.path.join(rooms.OUT, "..", "silence")
    os.makedirs(out, exist_ok=True)
    nbt.write(os.path.join(out, "nest.nbt"), {"DataVersion": nbt.Int(rooms.DATA_VERSION),
                                              "size": [nbt.Int(v) for v in SIZE], "palette": palette,
                                              "blocks": blocks, "entities": []})


if __name__ == "__main__":
    c = build()
    write(c)
    print(len(c), "cells")
