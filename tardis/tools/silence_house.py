"""
The Silence's stranded time ship (docs/plans/silence.md), hidden as the upper storey of a lonely house: a plain room
to let below, and above it, lined in dark stone behind the timber, the round control room with its console.

Writes data/tardis_rb/structure/silence/house.nbt (placed by creature/silence/world/HouseStructure; the door is in the
middle of the north side). Run from the repo root: python3 tardis/tools/silence_house.py
"""
import json
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import rooms  # noqa: E402

nbt = rooms.nbt
SIZE = (15, 18, 15)
C = 7
AIR = "minecraft:air"
rng = random.Random(2010)
cells = {}


def put(x, y, z, b):
    cells[x, y, z] = b


def stairs(kind, facing, half="bottom", shape="straight"):
    return f"minecraft:{kind}_stairs[facing={facing},half={half},shape={shape},waterlogged=false]"


def one_of(*weighted):
    return rng.choices([b for b, _ in weighted], [w for _, w in weighted])[0]


def ground_floor():
    for x in range(2, 13):
        for z in range(2, 13):
            edge = x in (2, 12) or z in (2, 12)
            corner = x in (2, 12) and z in (2, 12)
            put(x, 0, z, one_of(("minecraft:cobblestone", 3), ("minecraft:mossy_cobblestone", 1)) if edge
                else "minecraft:spruce_planks")
            for y in range(1, 5):
                b = AIR
                if corner:
                    b = "minecraft:stripped_dark_oak_log[axis=y]"
                elif edge:
                    b = one_of(("minecraft:cobblestone", 4), ("minecraft:mossy_cobblestone", 2),
                               ("minecraft:stone_bricks", 2), ("minecraft:cracked_stone_bricks", 1)) if y < 3 \
                        else "minecraft:stone_bricks" if rng.random() < 0.3 else "minecraft:cobblestone"
                if y == 4 and not edge:
                    b = "minecraft:dark_oak_planks" if x % 3 else "minecraft:stripped_dark_oak_log[axis=z]"
                put(x, y, z, b)
    # windows, each two wide, and the door
    ns = "minecraft:glass_pane[east=true,west=true,north=false,south=false,waterlogged=false]"
    ew = "minecraft:glass_pane[east=false,west=false,north=true,south=true,waterlogged=false]"
    for y in (2, 3):
        for a in (4, 10):
            put(a, y, 2, ns)
        for a in (5, 9):
            put(2, y, a, ew)
            put(12, y, a, ew)
    for half, y in (("lower", 1), ("upper", 2)):
        put(C, y, 2, f"minecraft:dark_oak_door[facing=south,half={half},hinge=left,open=false,powered=false]")
    put(C, 0, 1, stairs("cobblestone", "south"))
    put(C - 1, 2, 1, "minecraft:spruce_wall_sign[facing=north,waterlogged=false]")
    put(C + 1, 3, 1, "minecraft:wall_torch[facing=north]")
    # a room to let: bed, table, stove, shelves, all plain
    put(3, 1, 3, "minecraft:furnace[facing=south,lit=false]")
    put(4, 1, 3, "minecraft:barrel[facing=up,open=false]")
    put(11, 1, 3, "minecraft:bookshelf")
    put(11, 2, 3, "minecraft:bookshelf")
    put(11, 1, 5, "minecraft:white_bed[facing=south,part=foot,occupied=false]")
    put(11, 1, 6, "minecraft:white_bed[facing=south,part=head,occupied=false]")
    put(4, 1, 7, "minecraft:spruce_fence[east=false,west=false,north=false,south=false,waterlogged=false]")
    put(4, 2, 7, "minecraft:brown_carpet")
    put(3, 1, 7, stairs("spruce", "west"))
    put(5, 1, 7, stairs("spruce", "east"))
    for x in range(6, 9):
        for z in range(5, 9):
            put(x, 1, z, "minecraft:gray_carpet")
    put(C, 3, 6, "minecraft:lantern[hanging=true,waterlogged=false]")


def upper_storey():
    log = "minecraft:stripped_dark_oak_log"
    for x in range(1, 14):
        for z in range(1, 14):
            edge = x in (1, 13) or z in (1, 13)
            lining = not edge and (x in (2, 12) or z in (2, 12) or abs(x - C) + abs(z - C) > 6)
            put(x, 5, z, (f"{log}[axis={'x' if z in (1, 13) else 'z'}]" if edge else "minecraft:dark_oak_planks"
                          if lining else ship_floor(x, z)))
            for y in range(6, 11):
                if edge:
                    post = (x in (1, 13) and z in (1, 13)) or (x - 1) % 4 == 0 and z in (1, 13) \
                        or (z - 1) % 4 == 0 and x in (1, 13)
                    b = f"{log}[axis=y]" if post else "minecraft:mushroom_stem" if rng.random() < 0.85 \
                        else "minecraft:calcite"
                    if y in (7, 8) and not post and ((x in (1, 13) and z in (3, 11)) or (z in (1, 13) and x in (3, 11))):
                        b = "minecraft:gray_stained_glass"
                elif lining:
                    b = "tardis_rb:scratched_deepslate" if y in (7, 8) and rng.random() < 0.12 else one_of(
                        ("minecraft:deepslate_tiles", 6), ("minecraft:cracked_deepslate_tiles", 1),
                        ("minecraft:polished_deepslate", 2))
                else:
                    b = AIR
                put(x, y, z, b)
            put(x, 11, z, f"{log}[axis={'x' if z in (1, 13) else 'z'}]" if edge else "minecraft:deepslate_tiles")


def ship_floor(x, z):
    d = max(abs(x - C), abs(z - C))
    if d == 3:
        return "minecraft:waxed_oxidized_copper_bulb[lit=true,powered=false]" if (x + z) % 3 == 0 \
            else "minecraft:waxed_oxidized_cut_copper"
    return "minecraft:polished_blackstone" if x == C or z == C else "minecraft:deepslate_tiles"


def ship():
    for sx in (-1, 1):
        for sz in (-1, 1):
            # ribs out of the corners, leaning in to the rotor
            for a, b in ((4, 2), (2, 4)):
                x, z = C + sx * a, C + sz * b
                for y in range(6, 11):
                    put(x, y, z, "minecraft:waxed_exposed_copper_bulb[lit=true,powered=false]" if y == 8 else
                        "minecraft:polished_blackstone_bricks")
            for r in (1, 2, 3):
                put(C + sx * r, 10, C + sz * r, "minecraft:polished_blackstone_bricks")
    put(C, 6, C, "tardis_rb:silence_ship_console[lit=true]")
    down = "minecraft:lightning_rod[facing=down,powered=false,waterlogged=false]"
    chain = "minecraft:chain[axis=y,waterlogged=false]"
    put(C, 10, C, "minecraft:waxed_weathered_copper_grate")
    put(C, 9, C, down)
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        put(C + dx, 10, C + dz, chain)
        put(C + dx, 9, C + dz, down)
    put(3, 6, C, "minecraft:chest[facing=east,type=single,waterlogged=false]")


def stair():
    """Up along the back wall, from the west."""
    for i in range(5):
        x, y = 4 + i, 1 + i
        for under in range(1, y):
            put(x, under, 11, "minecraft:spruce_planks")
        put(x, y, 11, stairs("spruce", "east"))
        for over in range(y + 1, y + 4):
            if over <= 5 or over < 9 and cells[x, over, 11] != AIR:
                put(x, over, 11, AIR)
    for x in range(5, 9):
        put(x, 6, 10, "minecraft:iron_bars[east=%s,west=%s,north=false,south=false,waterlogged=false]"
            % (str(x < 8).lower(), str(x > 5).lower()))


def roof():
    for i in range(7):
        y = 11 + i if i else 11
        for x in range(0, 15):
            gable = x in (1, 13)
            for z, facing in ((i, "south"), (14 - i, "north")):
                put(x, y, z, stairs("dark_oak", facing))
            if gable:
                for z in range(i + 1, 14 - i):
                    if y > 11:
                        put(x, y, z, "minecraft:stripped_dark_oak_log[axis=y]" if z == C else
                            "minecraft:mushroom_stem")
            elif y > 11 and 1 < x < 13:
                for z in range(i + 1, 14 - i):
                    put(x, y, z, AIR)
    for x in range(0, 15):
        put(x, 17, C, "minecraft:dark_oak_slab[type=double,waterlogged=false]" if x in (0, 14)
            else "minecraft:dark_oak_planks")


def write():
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
        elif state.startswith("minecraft:barrel"):
            block["nbt"] = {"id": "minecraft:barrel", "LootTable": "minecraft:chests/village/village_plains_house"}
        elif "wall_sign" in state:
            say = [json.dumps({"text": t}) for t in ("", "ROOM TO LET", "ask upstairs", "")]
            block["nbt"] = {"id": "minecraft:sign", "front_text": {"messages": say, "color": "black"}}
        blocks.append(block)
    out = os.path.join(rooms.OUT, "..", "silence")
    nbt.write(os.path.join(out, "house.nbt"), {"DataVersion": nbt.Int(rooms.DATA_VERSION),
                                               "size": [nbt.Int(v) for v in SIZE], "palette": palette,
                                               "blocks": blocks, "entities": []})


if __name__ == "__main__":
    ground_floor()
    upper_storey()
    ship()
    stair()
    roof()
    write()
    print(len(cells), "cells")
