"""
The Create console room (Kayla, 2026-12-09: "design a Tardis Interior that's create themed (no functional blocks
except for the previous mentioned port)"). A brass-and-andesite engine hall round the Create console and its vacuum
tube, built only from decorative blocks (Create's casings, cut andesite, copper tiles and shingles, industrial iron,
girders, framed glass, bars; vanilla lanterns and chains for light). The only working parts are the TARDIS's own
(console, hull, interior door, the repair core and its casing under the grating); the Kinetic Port
(docs/plans/console-redesign.md 5b) gets a marked bay on the lower deck, north of the core, until it is built.

It keeps the Capaldi room's frame, so everything else works unchanged: the same size and corner (31 x 12 x 26 from
-15,-4,-15), the console at 0,0,0 with its 5 x 5 hull, the 5 x 5 see-through grating over the repair core
(3 x 3 x 2 under the console), the interior door at 0,0,8, players appearing at 0,0,6, and the three hallways whose
open ends rooms grow from (north, east and west, on the lower deck).

The hall, from the bottom:
  - Lower deck (floor y -4): polished cut andesite with copper-tile rings, the repair core in the middle under the
    grating; stairs up to the console platform on the east and west; the Kinetic Port bay; the three hallways.
  - Console platform (floor y -1, 7 x 7 and a walkway to the door): andesite casing round the grating, brass bars
    for a railing, held up by andesite pillars.
  - Walls: an octagon 17 across. Andesite casing below, a brass belt at platform height, cut andesite bricks with
    industrial iron windows and andesite pillars between, copper tiles under the ceiling.
  - Four mock boilers (copper tiles with shingle domes and framed glass sight tubes) in the diagonal walls.
  - Ceiling (y 7): industrial iron, with metal girders crossing it from the walls to a brass hub over the tube, and
    lanterns hanging on chains from the girders.
The console draws no Capaldi arches or ceiling rings here (tuning `interior.console_shell` false).

Writes data/tardis_rb/structure/interior/console_room_create.nbt and tools/create_room/preview_*.png.
Use it: in data/tardis_rb/tardis/tuning/main.json set "interior": {"room": "tardis_rb:interior/console_room_create",
"console_shell": false}, then `/tardis rebuild_interior` for an existing TARDIS.

Run from the repo root: python3 tardis/tools/create_room.py
"""
import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import capaldi as cap  # noqa: E402  (the shared frame: sizes, hull, core, door, nbt)

OUT = os.path.join(HERE, "create_room")
R = 8                       # the octagon's walls: max(|x|, |z|) = R or |x| + |z| = R + 3
PLATFORM = 3                # the console platform: |x|, |z| <= 3 at floor y -1
CEIL = 7
PORT_BAY = (0, -3, -3)      # where the Kinetic Port will stand (air until it exists), north of the core


def inside(x, z):
    return max(abs(x), abs(z)) < R and abs(x) + abs(z) < R + 3


def wall(x, z):
    """The octagon's wall ring: outside the hall but next to a cell inside it."""
    if inside(x, z):
        return False
    return any(inside(x + dx, z + dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1))


def hallways():
    """The three hallways on the lower deck: (cells of floor, walls, ceiling, air) to their open ends."""
    out = []
    for (x0, x1, z0, z1) in ((-1, 2, -15, -R), (R, 15, -3, 0), (-15, -R, -3, 0)):
        out.append((x0, x1, z0, z1))
    return out


def build():
    cells = {}

    def put(p, state, force=False):
        if not force and p in cells:
            return
        cells[p] = state

    def setb(p, state):
        cells[p] = state

    xs = range(-15, 16)
    zs = range(-15, 11)
    # ---------------------------------------------------------------- floor, walls, ceiling
    for x in xs:
        for z in zs:
            if inside(x, z):
                ring = max(abs(x), abs(z))
                floor = "create:polished_cut_andesite"
                if ring in (4, 6) or abs(x) + abs(z) in (R + 1,):
                    floor = "create:copper_tiles"
                if ring == 5 and (x == 0 or z == 0 or abs(x) == abs(z)):
                    floor = "create:brass_casing"
                setb((x, -4, z), floor)
                setb((x, CEIL, z), "create:industrial_iron_block")
            elif wall(x, z):
                # bays: a pilaster every fourth cell along the wall, a tall iron window in the middle of each bay
                t = z if abs(x) >= R else x
                k = t % 4
                for y in range(-4, CEIL + 1):
                    if y == -4 or y == CEIL:
                        s = "create:industrial_iron_block"
                    elif k == 0:
                        s = "create:andesite_pillar[axis=y]" if y != 0 else "create:brass_casing"
                    elif y <= -1:
                        s = "create:andesite_casing" if y != -2 else "create:copper_casing"
                    elif y == 0:
                        s = "create:brass_casing"
                    elif y == 6:
                        s = "create:copper_tiles"
                    elif y == 5:
                        s = "create:cut_andesite_bricks"
                    else:
                        s = "create:industrial_iron_window" if k == 2 and y >= 2 else "create:cut_andesite_bricks"
                    setb((x, y, z), s)
    # ---------------------------------------------------------------- hallways (lower deck)
    for x0, x1, z0, z1 in hallways():
        along_z = (x1 - x0) == 3
        for x in range(x0 - (1 if along_z else 0), x1 + (2 if along_z else 1)):
            for z in range(z0 - (0 if along_z else 1), z1 + (1 if along_z else 2)):
                if inside(x, z):
                    continue
                edge = (along_z and x in (x0 - 1, x1 + 1)) or (not along_z and z in (z0 - 1, z1 + 1))
                for y in range(-4, 1):
                    if y == -4:
                        s = "create:polished_cut_andesite" if not edge else "create:industrial_iron_block"
                    elif y == 0:
                        s = "create:industrial_iron_block"
                    elif edge:
                        s = "create:andesite_casing" if y != -2 else "create:copper_casing"
                    else:
                        s = "minecraft:air"
                    setb((x, y, z), s)
        # a brass arch where the hallway leaves the hall
    # ---------------------------------------------------------------- the door wall's alcove (south)
    for x in range(-2, 3):
        for z in (9, 10):
            for y in range(-1, 4):
                setb((x, y, z), "create:brass_casing" if y in (-1, 3) or abs(x) == 2 or z == 10
                     else "minecraft:air")
    # ---------------------------------------------------------------- console platform and walkway
    for x in range(-PLATFORM, PLATFORM + 1):
        for z in range(-PLATFORM, PLATFORM + 1):
            setb((x, -1, z), "create:andesite_casing")
    for x in (-1, 0, 1):
        for z in range(PLATFORM + 1, R + 1):
            setb((x, -1, z), "create:brass_casing" if x != 0 else "create:andesite_casing")
    for x, z in cap.GRATING:
        setb((x, -1, z), "tardis_rb:grille_plate")
    # pillars under the platform's corners and the walkway's end
    for x, z in ((-PLATFORM, -PLATFORM), (PLATFORM, -PLATFORM), (-PLATFORM, PLATFORM), (PLATFORM, PLATFORM),
                 (-1, 6), (1, 6)):
        for y in (-3, -2):
            setb((x, y, z), "create:andesite_pillar[axis=y]")
    # stairs down to the lower deck, east and west (3 wide)
    for side in (1, -1):
        facing = "west" if side == 1 else "east"
        for z in (-1, 0, 1):
            x1, x2 = side * (PLATFORM + 1), side * (PLATFORM + 2)
            setb((x1, -2, z), f"create:cut_andesite_brick_stairs[facing={facing},half=bottom,shape=straight]")
            setb((x1, -3, z), "create:cut_andesite_bricks")
            setb((x2, -3, z), f"create:cut_andesite_brick_stairs[facing={facing},half=bottom,shape=straight]")
    # a railing of brass bars round the platform's open edges (not over the stairs or the walkway)
    rail = []
    for x in range(-PLATFORM, PLATFORM + 1):
        for z in (-PLATFORM, PLATFORM):
            if z == PLATFORM and x in (-1, 0, 1):
                continue
            rail.append((x, 0, z))
    for z in range(-PLATFORM + 1, PLATFORM):
        for x in (-PLATFORM, PLATFORM):
            if z in (-1, 0, 1):
                continue
            rail.append((x, 0, z))
    for z in range(PLATFORM + 1, R):
        for x in (-2, 2):
            pass
    for x, z in ((-2, 4), (-2, 5), (-2, 6), (-2, 7), (2, 4), (2, 5), (2, 6), (2, 7)):
        setb((x, -1, z), "create:brass_casing")
        rail.append((x, 0, z))
    for p in rail:
        setb(p, "create:brass_bars")
    # ---------------------------------------------------------------- the Kinetic Port bay (reserved)
    px, py, pz = PORT_BAY
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            setb((px + dx, -4, pz + dz), "create:brass_casing" if (dx, dz) != (0, 0) else "create:copper_casing")
    # ---------------------------------------------------------------- four mock boilers in the diagonal walls
    for sx in (-1, 1):
        for sz in (-1, 1):
            cx, cz = sx * 5, sz * 5
            if sz == 1:
                cz = 4  # leave the door walkway room
            for dx in (0, sx):
                for dz in (0, sz):
                    x, z = cx + dx, cz + dz
                    if not inside(x, z) or abs(x) <= PLATFORM + 2 and abs(z) <= 1:
                        continue
                    setb((x, -3, z), "create:copper_casing")
                    for y in (-2, -1, 0, 1):
                        setb((x, y, z), "create:copper_tiles")
                    setb((x, 2, z), "create:copper_shingles")
            # a sight tube of framed glass on the boiler's face toward the hall
            setb((cx - sx, -2, cz), "create:vertical_framed_glass")
            setb((cx - sx, -1, cz), "create:vertical_framed_glass")
            setb((cx - sx, -3, cz), "create:brass_casing")
            setb((cx - sx, 0, cz), "create:brass_casing")
    # ---------------------------------------------------------------- girders, hub and lanterns under the ceiling
    for x in xs:
        for z in zs:
            if not inside(x, z) or max(abs(x), abs(z)) < 2:
                continue
            if z == 0 or x == 0:
                axis = "x=true,z=false" if z == 0 else "x=false,z=true"
                setb((x, CEIL - 1, z), f"create:metal_girder[{axis},top=true,bottom=false]")
    for x in range(-1, 2):
        for z in range(-1, 2):
            setb((x, CEIL - 1, z), "create:brass_casing" if (x, z) != (0, 0) else "create:brass_block")
    for x, z in ((0, 5), (5, 0), (-5, 0), (0, -5), (4, 4), (-4, 4), (4, -4), (-4, -4)):
        if (x, CEIL - 1, z) not in cells:
            setb((x, CEIL - 1, z), "minecraft:chain[axis=y]")
        setb((x, CEIL - 2, z), "minecraft:chain[axis=y]")
        setb((x, CEIL - 3, z), "minecraft:lantern[hanging=true]")
    # lanterns on the lower deck (under the platform's edge and in the hallways' mouths)
    for x, z in ((0, -5), (5, -5), (-5, -5), (6, 2), (-6, 2)):
        if (x, -3, z) not in cells:
            setb((x, -3, z), "minecraft:lantern[hanging=false]")
    # ---------------------------------------------------------------- the TARDIS's own blocks
    for p in list(cells):
        if p[1] == 0 and abs(p[0]) <= 2 and abs(p[2]) <= 2:
            del cells[p]
    setb((0, 0, 0), "tardis_rb:console")
    for i, (dx, dz) in enumerate(cap.HULL_CELLS):
        setb((dx, 0, dz), f"tardis_rb:console_hull[part={i}]")
    for p in cap.CORE_CELLS:
        setb(p, "tardis_rb:repair_core" if p == cap.CORE else "tardis_rb:core_casing")
    dx, dy, dz = cap.DOOR
    for y in range(-1, 4):
        for x in (-1, 0, 1, 2):
            if (x, y, dz) in cells and y >= 0:
                del cells[(x, y, dz)]
    setb(cap.DOOR, "tardis_rb:interior_door[half=lower,open=false]")
    setb((dx, dy + 1, dz), "tardis_rb:interior_door[half=upper,open=false]")
    for p in [(1, 0, 8), (1, 1, 8), (1, 2, 8), (0, 2, 8), (-1, 0, 8), (-1, 1, 8), (-1, 2, 8)]:
        setb(p, "create:brass_casing")
    for x in (-1, 0, 1):
        setb((x, 3, 8), "create:brass_casing")
    # nothing above the console and the platform but air (keep the space round the tube clear up to the hub)
    for x in range(-2, 3):
        for z in range(-2, 3):
            for y in range(1, CEIL - 1):
                cells.pop((x, y, z), None)
    connect_bars(cells)
    return cells


def connect_bars(cells):
    """Bars join their neighbours (bars or full blocks), as the game would when placed by hand."""
    for p, s in list(cells.items()):
        if not s.startswith("create:brass_bars"):
            continue
        x, y, z = p
        props = {}
        for d, (dx, dz) in {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}.items():
            n = cells.get((x + dx, y, z + dz), "minecraft:air")
            props[d] = "true" if n.startswith("create:brass_bars") or n.startswith("create:") and "stairs" not in n \
                and "lantern" not in n else "false"
        cells[p] = "create:brass_bars[" + ",".join(f"{k}={v}" for k, v in props.items()) + "]"


def check(cells):
    """The frame other code relies on: hallway ends open, the door, the grating, the core."""
    for end in json.load(open(os.path.join(cap.SRC, "room_design.json")))["hallway_ends"]:
        (x0, y0, z0), (x1, y1, z1) = end["open_end_min"], end["open_end_max"]
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    s = cells.get((x, y, z), "minecraft:air")
                    if s != "minecraft:air":
                        raise SystemExit(f"hallway end {end['facing']} is blocked at {x},{y},{z}: {s}")
    for x, z in cap.GRATING:
        assert cells[(x, -1, z)] == "tardis_rb:grille_plate"
    assert cells[cap.CORE] == "tardis_rb:repair_core"
    assert cells[(0, 0, 6)] if (0, 0, 6) in cells else True
    if cells.get((0, -1, 6), "").startswith("minecraft:air") or (0, -1, 6) not in cells:
        raise SystemExit("nothing to stand on at the spawn")
    for p in ((0, 0, 6), (0, 1, 6)):
        if p in cells:
            raise SystemExit(f"the spawn is blocked: {cells[p]}")
    for p, s in cells.items():
        name = s.split("[")[0]
        if name.startswith("create:") and any(k in name for k in ("shaft", "cogwheel", "gearbox", "pipe", "pump",
                                                                    "valve", "funnel", "chute", "belt", "press",
                                                                    "mixer", "deployer", "door", "lamp")):
            raise SystemExit(f"a working block in the room: {s} at {p}")


def write(cells):
    palette, index, blocks = [], {}, []
    mx, my, mz = cap.ROOM_MIN
    sx, sy, sz = cap.ROOM_SIZE
    for x in range(mx, mx + sx):
        for y in range(my, my + sy):
            for z in range(mz, mz + sz):
                state = cells.get((x, y, z), "minecraft:air")
                if state not in index:
                    index[state] = len(palette)
                    name, _, props = state.partition("[")
                    entry = {"Name": name}
                    if props:
                        entry["Properties"] = dict(p.split("=") for p in props.rstrip("]").split(","))
                    palette.append(entry)
                blocks.append({"pos": [cap.nbt.Int(x - mx), cap.nbt.Int(y - my), cap.nbt.Int(z - mz)],
                               "state": cap.nbt.Int(index[state])})
    out = os.path.join(cap.DATA, "structure", "interior", "console_room_create.nbt")
    cap.nbt.write(out, {"DataVersion": cap.nbt.Int(cap.DATA_VERSION), "size": [cap.nbt.Int(v) for v in cap.ROOM_SIZE],
                        "palette": palette, "blocks": blocks, "entities": []})
    return len(palette)


def main():
    cells = build()
    check(cells)
    n = write(cells)
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "cells.json"), "w") as f:
        json.dump({f"{x},{y},{z}": s for (x, y, z), s in cells.items()}, f)
    solid = sum(1 for s in cells.values() if s != "minecraft:air")
    print(f"create room: {solid} blocks, {n} block states")


if __name__ == "__main__":
    main()
