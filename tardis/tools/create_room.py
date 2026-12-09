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
SIZE = (31, 20, 26)         # the Capaldi frame's corner and plan, 8 blocks taller for the dome
TOP = cap.ROOM_MIN[1] + SIZE[1] - 1   # y 15, the dome's apex
R = 9                       # the hall: max(|x|, |z|) <= R, chamfered at |x| + |z| <= CHAMFER, door wall at z 8
CHAMFER = 13
PLATFORM = 3                # the console platform: |x|, |z| <= 3 at floor y -1
GALLERY = 3                 # the gallery ring's floor (2 deep along the walls)
CATWALK = 7                 # the catwalk ring under the dome (1 deep)
PORT_BAY = (0, -3, -3)      # where the Kinetic Port will stand (air until it exists), north of the core
NOOK = (6, 11, -11, -6)     # the engineer's nook: x0, x1, z0, z1 (north-east, off the mirror)
BOILER = (9, -9)
RIB = 22.5                  # 16 bays; ribs and pilasters at 11.25 + k * 22.5 degrees, bay centres at k * 22.5

IRON = "create:industrial_iron_block"
BRASS = "create:brass_casing"
COPPER = "create:copper_casing"
FLOOR = "create:polished_cut_andesite"
GRILLE = "tardis_rb:grille_plate"
PORTHOLE = "tardis_rb:porthole"
COG = "tardis_rb:cog_medallion"


def inside(x, z):
    """The main hall (not the nook)."""
    return max(abs(x), abs(z)) <= R and abs(x) + abs(z) <= CHAMFER and z <= 7


def nook(x, z):
    return NOOK[0] <= x <= NOOK[1] and NOOK[2] <= z <= NOOK[3]


def hall(x, z):
    return inside(x, z) or nook(x, z)


def wall(x, z):
    return not hall(x, z) and any(hall(x + dx, z + dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1))


def edge(x, z):
    """Cells of the hall from its wall: 1 next to it (Chebyshev)."""
    for d in range(1, 4):
        if any(not inside(x + dx, z + dz) for dx in range(-d, d + 1) for dz in range(-d, d + 1)):
            return d
    return 9


def bay(x, z, step=RIB):
    """(arc distance to the nearest rib, arc distance to the bay's centre) at this column, in blocks; the dome's ribs
    come down every other pilaster (step 45)."""
    r = math.hypot(x, z)
    a = (math.degrees(math.atan2(z, x)) - RIB / 2) % step
    to_rib = min(a, step - a)
    return math.radians(to_rib) * r, math.radians(abs(a - step / 2)) * r


def window_facing(x, z):
    """The way a wall cell at eye height faces into the main hall (for exterior windows), or None (the nook, corners
    with no open side, the door wall)."""
    if z >= 8 or nook(x, z) or any(nook(x + dx, z + dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1)):
        return None
    for name, (dx, dz) in sorted({"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}.items(),
                                 key=lambda kv: -abs(kv[1][0] * x + kv[1][1] * z)):
        if inside(x + dx, z + dz) and (dx * x + dz * z) < 0:
            return name
    return None


def ceiling(x, z):
    """The dome over the hall (apex y 15 over the tube, springing at y 11-12 by the walls); the nook is flat at 11."""
    if not inside(x, z):
        return 11
    r = math.hypot(x, z)
    return round(10 + 5 * math.sqrt(max(0.0, 1 - (r / 10.6) ** 2)))


# one porthole in each of the dome's eight panels, half way up
DOME_LIGHTS = {(round(6.2 * math.cos(math.radians(RIB / 2 + RIB + 2 * RIB * k))),
                round(6.2 * math.sin(math.radians(RIB / 2 + RIB + 2 * RIB * k)))) for k in range(8)}


def hallways():
    """The three hallways on the lower deck to their open ends: x0, x1, z0, z1 of their floor."""
    return ((-1, 2, -15, -R - 1), (R + 1, 15, -3, 0), (-15, -R - 1, -3, 0))


def mouth(x, z):
    """Wall cells a hallway leaves through, and the hall cells in front of them (kept clear on the lower deck)."""
    return (-2 <= x <= 3 and z <= -R + 1) or (abs(x) >= R - 1 and -4 <= z <= 1)


def build():
    cells = {}

    def setb(p, state):
        cells[p] = state

    xs = range(-15, 16)
    zs = range(-15, 11)
    ceil = {(x, z): ceiling(x, z) for x in xs for z in zs if hall(x, z)}
    # ---------------------------------------------------------------- floor and dome
    for (x, z), c in ceil.items():
        r = math.hypot(x, z)
        floor = FLOOR
        if 7.5 <= r < 8.4 or 4.6 <= r < 5.4:
            floor = COG if 7.5 <= r and bay(x, z)[0] < 0.5 else BRASS   # lit medallions where the ribs come down
        setb((x, -4, z), floor)
        to_rib, to_mid = bay(x, z, 2 * RIB)
        if r < 1.6:
            s = PORTHOLE                      # the oculus
        elif r < 2.5 or (inside(x, z) and to_rib < 0.72):
            s = BRASS                         # the crown and the ribs
        elif (x, z) in DOME_LIGHTS:
            s = PORTHOLE                      # a ring of portholes between the ribs
        else:
            s = IRON
        hi = max([c] + [ceil.get((x + dx, z + dz), c) - 1 for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))])
        for y in range(c, min(hi, TOP) + 1):
            setb((x, y, z), s if y == c else IRON)
    # ---------------------------------------------------------------- walls: 16 bays, brass pilasters, lit motif
    for x in xs:
        for z in zs:
            if not wall(x, z):
                continue
            top = max(ceil.get((x + dx, z + dz), 0) for dx in (-1, 0, 1) for dz in (-1, 0, 1))
            to_rib, to_mid = bay(x, z)
            pilaster = to_rib < 0.6 and not nook(x - 1, z) and not nook(x, z + 1)
            centre = to_mid < 0.6
            for y in range(-4, top + 1):
                if y == -4:
                    s = IRON
                elif pilaster or y in (0, GALLERY, CATWALK):
                    s = BRASS
                elif centre and y == -2:
                    s = COG
                elif centre and y == 1 and window_facing(x, z):
                    s = f"tardis_rb:exterior_window[facing={window_facing(x, z)}]"   # views out of the police box
                elif centre and y in (1, 5, 9):
                    s = PORTHOLE
                else:
                    s = IRON
                setb((x, y, z), s)
            # pilasters stand out of the wall below the gallery, as its brackets
            if pilaster:
                for dx, dz in ((-1 if x > 0 else 1, 0), (0, -1 if z > 0 else 1)):
                    n = (x + dx, z + dz)
                    if inside(*n) and not mouth(*n) and not (abs(n[0]) <= 3 and n[1] >= 3):
                        for y in range(-3, GALLERY):
                            setb((n[0], y, n[1]), COG if y in (-1, 1) else BRASS)
                        break
    # ---------------------------------------------------------------- hallways (lower deck)
    for x0, x1, z0, z1 in hallways():
        along_z = (x1 - x0) == 3
        for x in range(x0 - (1 if along_z else 0), x1 + (2 if along_z else 1)):
            for z in range(z0 - (0 if along_z else 1), z1 + (1 if along_z else 2)):
                if hall(x, z):
                    continue
                side = (along_z and x in (x0 - 1, x1 + 1)) or (not along_z and z in (z0 - 1, z1 + 1))
                for y in range(-4, 1):
                    if y == -4:
                        s = FLOOR if not side else IRON
                    elif y == 0 or side:
                        s = BRASS if y == 0 else IRON
                    else:
                        s = "minecraft:air"
                    if side and y == -2:
                        s = COG
                    setb((x, y, z), s)
    # ---------------------------------------------------------------- the door's alcove (south)
    for x in range(-2, 3):
        for z in (9, 10):
            for y in range(-1, 4):
                setb((x, y, z), BRASS if y in (-1, 3) or abs(x) == 2 or z == 10 else "minecraft:air")
    # ---------------------------------------------------------------- the gallery and the catwalk
    rails = []
    for (x, z) in ceil:
        if not inside(x, z):
            continue
        d = edge(x, z)
        for level, depth in ((GALLERY, 2), (CATWALK, 1)):
            if d <= depth and (x, level, z) not in cells:
                setb((x, level, z), GRILLE)
                if any(inside(x + dx, z + dz) and edge(x + dx, z + dz) > depth
                       for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    rails.append((x, level + 1, z))
    # ---------------------------------------------------------------- console platform and walkway
    for x in range(-PLATFORM, PLATFORM + 1):
        for z in range(-PLATFORM, PLATFORM + 1):
            setb((x, -1, z), BRASS if max(abs(x), abs(z)) == PLATFORM else FLOOR)
    for x in (-1, 0, 1):
        for z in range(PLATFORM + 1, 8):
            setb((x, -1, z), FLOOR)
    for x, z in cap.GRATING:
        setb((x, -1, z), GRILLE)
    for x, z in ((-PLATFORM, -PLATFORM), (PLATFORM, -PLATFORM), (-PLATFORM, PLATFORM), (PLATFORM, PLATFORM),
                 (-1, 6), (1, 6)):
        for y in (-3, -2):
            setb((x, y, z), BRASS)
    # stairs down to the lower deck, east and west (3 wide)
    for side in (1, -1):
        facing = "west" if side == 1 else "east"
        for z in (-1, 0, 1):
            x1, x2 = side * (PLATFORM + 1), side * (PLATFORM + 2)
            setb((x1, -2, z), f"create:polished_cut_andesite_stairs[facing={facing},half=bottom,shape=straight]")
            setb((x1, -3, z), FLOOR)
            setb((x2, -3, z), f"create:polished_cut_andesite_stairs[facing={facing},half=bottom,shape=straight]")
    # a flying stair from the platform's north-west corner up to the gallery (west only: the room isn't a mirror)
    for i in range(4):
        setb((-PLATFORM - 1 - i, i, -PLATFORM),
             "create:polished_cut_andesite_stairs[facing=west,half=bottom,shape=straight]")
    # railings: the platform's open edges, the walkway, the gallery and catwalk
    for x in range(-PLATFORM, PLATFORM + 1):
        for z in (-PLATFORM, PLATFORM):
            if not (z == PLATFORM and x in (-1, 0, 1)) and (x, z) != (-PLATFORM, -PLATFORM):
                rails.append((x, 0, z))
    for z in range(-PLATFORM + 1, PLATFORM):
        for x in (-PLATFORM, PLATFORM):
            if z not in (-1, 0, 1):
                rails.append((x, 0, z))
    for x in (-2, 2):
        for z in range(PLATFORM + 1, 8):
            setb((x, -1, z), BRASS)
            rails.append((x, 0, z))
    for p in rails:
        if p not in cells and p != (-PLATFORM - 5, GALLERY + 1, -PLATFORM):
            setb(p, "create:brass_bars")
    # a ladder from the gallery to the catwalk on the east wall
    for y in range(GALLERY + 1, CATWALK + 1):
        setb((R, y, 3), "create:brass_ladder[facing=west,waterlogged=false]")
    # ---------------------------------------------------------------- the Kinetic Port bay (reserved)
    px, py, pz = PORT_BAY
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            setb((px + dx, -4, pz + dz), BRASS if (dx, dz) != (0, 0) else COPPER)
    # ---------------------------------------------------------------- the engineer's nook: a mock boiler
    bx, bz = BOILER
    body = [(bx + dx, bz + dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1)]
    bulge = [(bx - 2, bz), (bx + 2, bz), (bx, bz - 2), (bx, bz + 2)]
    for y in range(-3, 5):
        for x, z in body + (bulge if -2 <= y <= 3 else []):
            setb((x, y, z), BRASS if y in (-1, 3) else COPPER)
    for x, z in body:
        if (x, z) == (bx, bz) or abs(x - bx) + abs(z - bz) == 1:
            setb((x, 5, z), COPPER)
    for y in range(6, 11):
        setb((bx, y, bz), COPPER)                             # the stack, into the ceiling
    setb((bx, -2, bz + 2), "tardis_rb:firebox")               # firebox doors toward the hall
    setb((bx - 2, -2, bz), "tardis_rb:firebox")
    for x in range(bx + 1, NOOK[1] + 1):
        setb((x, 6, bz), COPPER)                              # steam pipes to the walls
    for z in range(NOOK[2], bz):
        setb((bx, 7, z), COPPER)
    for x, z in ((NOOK[0], NOOK[2]), (NOOK[1], NOOK[3])):
        for y in range(-3, 11):
            setb((x, y, z), COPPER)
    # ---------------------------------------------------------------- the hub over the tube, hung from the dome
    setb((0, 6, 0), BRASS)
    for x, z in ((0, 0),):
        for y in range(7, ceil[(x, z)]):
            setb((x, y, z), "minecraft:chain[axis=y]")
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
        setb(p, BRASS)
    for x in (-1, 0, 1, 2):
        setb((x, 3, 8), BRASS)
    setb((2, 0, 8), IRON)
    setb((2, 1, 8), IRON)
    setb((2, 2, 8), IRON)
    # nothing above the console but air, up to the hub
    for x in range(-2, 3):
        for z in range(-2, 3):
            for y in range(1, 6):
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
    sx, sy, sz = SIZE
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
    cap.nbt.write(out, {"DataVersion": cap.nbt.Int(cap.DATA_VERSION), "size": [cap.nbt.Int(v) for v in SIZE],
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
