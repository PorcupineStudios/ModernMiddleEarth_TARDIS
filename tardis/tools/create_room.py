"""
The Create console room (Kayla, 2026-12-09: "design a Tardis Interior that's create themed (no functional blocks
except for the previous mentioned port)"; rebuilt the same day to docs/plans/console-room-research.md and her "very
loose inspiration": riveted portholes, a ribbed dome with a lit oculus, a stoked boiler, gratings, chains; then "i dont
like the blocks. maybe they should be multi-block textures", so the motif is big 3 x 3 pictures on flat walls).
Decorative blocks only (Create's casings, industrial iron, cut andesite; our grille plate and the PanelBlock pictures
of tools/create_room_blocks.py); the working parts are the TARDIS's own (console, hull, interior door, repair core);
the Kinetic Port (docs/plans/console-redesign.md 5b) gets a marked bay on the lower deck until it is built.

It keeps the Capaldi room's frame (corner -15,-4,-15, the console at 0,0,0 with its 5 x 5 hull, the grating over the
repair core, the interior door at 0,0,8, players appearing at 0,0,6, the three hallway ends); it is 22 tall for the
dome (31 x 22 x 26).

The hall (19 x 18, flat walls so the pictures fit):
  - Lower deck (floor y -4), console platform (-1), a 2-deep gallery of grille plate (4, by a flying stair from the
    platform), a catwalk under the dome (8, by a brass ladder on the east wall).
  - 11 bays between brass pilasters (brackets under the gallery). Each bay, from the bottom: a cog medallion on the
    deck, an exterior window at eye height on the platform (views out of the police box, door/Windows), a porthole
    on the gallery, a porthole above the catwalk. Brass belts at the platform, gallery and catwalk.
  - Copper boiler towers in three corners; the fourth opens into the engineer's nook with a boiler and its firebox.
  - A dome (apex y 17) with eight brass ribs down to the walls and a porthole oculus looking down over the tube; the
    tube's copper lead meets a brass hub hung from it on a chain. Four cog medallions lit in the deck floor.
The console draws no Capaldi arches or ceiling rings here (tuning `interior.console_shell` false).

Writes data/tardis_rb/structure/interior/console_room_create.nbt and tools/create_room/cells.json (pictures:
tools/create_room_preview.py). Use it: in data/tardis_rb/tardis/tuning/main.json set "interior": {"room":
"tardis_rb:interior/console_room_create", "console_shell": false}, then `/tardis rebuild_interior`.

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
SIZE = (31, 22, 26)         # the Capaldi frame's corner and plan, 10 blocks taller for the dome
TOP = cap.ROOM_MIN[1] + SIZE[1] - 1   # y 17, the dome's apex
HX, Z0, Z1 = 9, -10, 7      # the hall: |x| <= 9, -10 <= z <= 7 (walls at x +-10, z -11 and the door wall at z 8)
PLATFORM = 3                # the console platform: |x|, |z| <= 3 at floor y -1
GALLERY = 4                 # the gallery's floor (2 deep along the walls and round the boilers)
CATWALK = 8                 # the catwalk under the dome (1 deep)
PORT_BAY = (0, -3, -3)      # where the Kinetic Port will stand (air until it exists), north of the core
NOOK = (7, 12, -14, -9)     # the engineer's nook: x0, x1, z0, z1 (off the north-east corner)
NOOK_BOILER = (10, -12)
TOWERS = [(-8, -9), (-8, 6), (8, 6)]   # corner boiler towers (3 x 3, middles)
# the bays: (wall, middle along it). Wall cells: north z -11 (facing south), south z 8 (north), west x -10 (east),
# east x 10 (west)
BAYS = [("north", -4), ("north", 0), ("north", 4), ("west", -5), ("west", -1), ("west", 3),
        ("east", -5), ("east", -1), ("east", 3), ("south", -4), ("south", 4)]
PILASTERS = [("north", t) for t in (-6, -2, 2, 6)] + [("west", t) for t in (-7, -3, 1, 5)] + \
    [("east", t) for t in (-7, -3, 1, 5)] + [("south", t) for t in (-6, -2, 2, 6)]
FLOOR_COGS = [(-5, -6), (5, -6), (-5, 3), (5, 3)]

IRON = "create:industrial_iron_block"
BRASS = "create:brass_casing"
COPPER = "create:copper_casing"
FLOOR = "create:polished_cut_andesite"
GRILLE = "tardis_rb:grille_plate"
STEP = "create:polished_cut_andesite_stairs[facing={},half=bottom,shape=straight]"
DIRS = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
WALLS = {"north": ((0, -11), "south"), "south": ((0, 8), "north"), "west": ((-10, 0), "east"),
         "east": ((10, 0), "west")}


def inside(x, z):
    """The main hall (not the nook)."""
    return abs(x) <= HX and Z0 <= z <= Z1


def nook(x, z):
    return NOOK[0] <= x <= NOOK[1] and NOOK[2] <= z <= NOOK[3]


def hall(x, z):
    return inside(x, z) or nook(x, z)


def wall(x, z):
    return not hall(x, z) and any(hall(x + dx, z + dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1))


def tower(x, z):
    return any(abs(x - tx) <= 1 and abs(z - tz) <= 1 for tx, tz in TOWERS)


def edge(x, z):
    """How far a hall cell is from a wall or a boiler tower (Chebyshev; 9 if far)."""
    for d in range(1, 4):
        if any(not inside(x + dx, z + dz) or tower(x + dx, z + dz)
               for dx in range(-d, d + 1) for dz in range(-d, d + 1)):
            return d
    return 9


def wall_cell(name, t):
    """The wall cell at position t along a wall, and the way it faces into the hall."""
    (x, z), facing = WALLS[name]
    return ((t, z) if name in ("north", "south") else (x, t)), facing


def ceiling(x, z):
    """The dome over the hall (apex y 17, flat over the oculus, springing at y 12 in the corners); the nook is 12."""
    if not inside(x, z):
        return 12
    if abs(x) <= 1 and abs(z) <= 1:
        return TOP
    r = math.hypot(x, z)
    return min(TOP, round(12 + 5 * math.sqrt(max(0.0, 1 - (r / 13.6) ** 2))))


def rib(x, z):
    """On one of the dome's eight ribs (22.5 + k * 45 degrees)."""
    r = math.hypot(x, z)
    a = (math.degrees(math.atan2(z, x)) - 22.5) % 45
    return math.radians(min(a, 45 - a)) * r < 0.72


def hallways():
    """The three hallways on the lower deck to their open ends: x0, x1, z0, z1 of their floor."""
    return ((-1, 2, -15, -11), (10, 15, -3, 0), (-15, -10, -3, 0))


def mouth(x, z):
    """Hall cells in front of a hallway (kept clear on the lower deck)."""
    return (-2 <= x <= 3 and z <= Z0 + 1) or (abs(x) >= HX - 1 and -4 <= z <= 1)


def panel(cells, name, facing, top_left, w, h):
    """A picture of w x h blocks (block/PanelBlock): parts row by row from the top left as you look at it."""
    x0, y0, z0 = top_left
    if facing in ("up", "down"):
        right, down = (1, 0, 0), (0, 0, 1)
    else:
        fx, fz = DIRS[facing]
        right, down = (fz, 0, -fx), (0, -1, 0)   # looking against the facing, right is its turn clockwise
    for row in range(h):
        for col in range(w):
            p = (x0 + col * right[0] + row * down[0], y0 + col * right[1] + row * down[1],
                 z0 + col * right[2] + row * down[2])
            cells[p] = f"tardis_rb:{name}[facing={facing},part={row * w + col}]"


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
        setb((x, -4, z), BRASS if 7.5 <= r < 8.4 or 4.6 <= r < 5.4 else FLOOR)
        s = BRASS if inside(x, z) and (r < 2.6 or rib(x, z)) else IRON
        hi = max([c] + [ceil.get((x + dx, z + dz), c) - 1 for dx, dz in DIRS.values()])
        for y in range(c, min(hi, TOP) + 1):
            setb((x, y, z), s if y == c else IRON)
    panel(cells, "porthole", "down", (-1, TOP, -1), 3, 3)   # the oculus
    # ---------------------------------------------------------------- walls
    for x in xs:
        for z in zs:
            if not wall(x, z):
                continue
            top = max(ceil.get((x + dx, z + dz), 0) for dx in (-1, 0, 1) for dz in (-1, 0, 1))
            for y in range(-4, top + 1):
                setb((x, y, z), BRASS if y in (0, GALLERY, CATWALK) else IRON)
    for name, t in PILASTERS:
        (x, z), facing = wall_cell(name, t)
        for y in range(-4, ceil.get((x - DIRS[facing][0] * 0, z), 12) + 6):
            if (x, y, z) in cells:
                setb((x, y, z), BRASS)
        fx, fz = DIRS[facing]
        n = (x + fx, z + fz)
        if inside(*n) and not tower(*n) and not mouth(*n) and not (abs(n[0]) <= 2 and n[1] >= 4):
            for y in range(-3, GALLERY):
                setb((n[0], y, n[1]), BRASS)                        # a bracket under the gallery
    for name, t in BAYS:
        (x, z), facing = wall_cell(name, t)
        fx, fz = DIRS[facing]
        rx, rz = fz, -fx
        tl = lambda y: (x - rx, y, z - rz)  # noqa: E731  (the bay's top-left cell as you look at it)
        if not mouth(x + fx, z + fz):
            panel(cells, "cog_medallion", facing, tl(-1), 3, 3)
        panel(cells, "exterior_window", facing, tl(3), 3, 3)
        panel(cells, "porthole", facing, tl(7), 3, 3)
        panel(cells, "porthole", facing, tl(11), 3, 3)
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
                        s = IRON if side else FLOOR
                    elif y == 0:
                        s = BRASS
                    else:
                        s = IRON if side else "minecraft:air"
                    setb((x, y, z), s)
    # ---------------------------------------------------------------- the door's alcove (south)
    for x in range(-2, 3):
        for z in (9, 10):
            for y in range(-1, 4):
                setb((x, y, z), BRASS if y in (-1, 3) or abs(x) == 2 or z == 10 else "minecraft:air")
    # ---------------------------------------------------------------- boiler towers in three corners
    for tx, tz in TOWERS:
        for x in range(tx - 1, tx + 2):
            for z in range(tz - 1, tz + 2):
                corner = abs(x - tx) == 1 and abs(z - tz) == 1
                for y in range(-3, ceil[(x, z)]):
                    s = BRASS if y in (0, GALLERY, CATWALK) else COPPER
                    if corner and y not in (0, GALLERY, CATWALK):
                        s = IRON                                      # rounder: the corners sit back in shadow
                    setb((x, y, z), s)
    # ---------------------------------------------------------------- the gallery and the catwalk
    rails = []
    for (x, z) in ceil:
        if not inside(x, z) or tower(x, z):
            continue
        d = edge(x, z)
        for level, depth in ((GALLERY, 2), (CATWALK, 1)):
            if d <= depth and (x, level, z) not in cells:
                setb((x, level, z), GRILLE)
                if any(inside(x + dx, z + dz) and not tower(x + dx, z + dz) and edge(x + dx, z + dz) > depth
                       for dx, dz in DIRS.values()):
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
    for side in (1, -1):                                              # stairs down to the deck, east and west
        facing = "west" if side == 1 else "east"
        for z in (-1, 0, 1):
            setb((side * (PLATFORM + 1), -2, z), STEP.format(facing))
            setb((side * (PLATFORM + 1), -3, z), FLOOR)
            setb((side * (PLATFORM + 2), -3, z), STEP.format(facing))
    # a flying stair from the platform's north-west corner up to the gallery (west only: the room isn't a mirror)
    stair = [(-PLATFORM - 1 - i, i, -PLATFORM) for i in range(GALLERY + 1)]
    for p in stair:
        setb(p, STEP.format("west"))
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
        if p not in cells and (p[0], p[1] - 1, p[2]) not in stair:
            setb(p, "create:brass_bars")
    for y in range(GALLERY + 1, CATWALK + 1):                         # a ladder from the gallery to the catwalk
        setb((HX, y, 1), "create:brass_ladder[facing=west,waterlogged=false]")
    # ---------------------------------------------------------------- the Kinetic Port bay (reserved)
    px, py, pz = PORT_BAY
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            setb((px + dx, -4, pz + dz), BRASS if (dx, dz) != (0, 0) else COPPER)
    for cx, cz in FLOOR_COGS:                                          # lit cogs in the deck floor
        panel(cells, "cog_medallion", "up", (cx - 1, -4, cz - 1), 3, 3)
    # ---------------------------------------------------------------- the engineer's nook: a boiler and its firebox
    bx, bz = NOOK_BOILER
    for x in range(bx - 1, bx + 2):
        for z in range(bz - 1, bz + 2):
            for y in range(-3, 10):
                setb((x, y, z), BRASS if y in (0, 4) else COPPER)
    for x, z in ((bx, bz), (bx - 1, bz), (bx + 1, bz), (bx, bz - 1), (bx, bz + 1)):
        setb((x, 10, z), COPPER)
    setb((bx, 11, bz), COPPER)                                         # the stack, into the ceiling
    panel(cells, "firebox", "south", (bx - 1, -1, bz + 1), 3, 2)
    for x in range(bx + 2, NOOK[1] + 1):
        setb((x, 6, bz), COPPER)                                       # steam pipes to the walls
    for z in range(NOOK[2], bz - 1):
        setb((bx, 7, z), COPPER)
    for x, z in ((NOOK[0], NOOK[2]), (NOOK[1], NOOK[3])):
        for y in range(-3, 12):
            setb((x, y, z), COPPER)
    # ---------------------------------------------------------------- the hub over the tube, hung from the oculus
    setb((0, 6, 0), BRASS)
    for y in range(7, TOP):
        setb((0, y, 0), "minecraft:chain[axis=y]")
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
    setb(cap.DOOR, "tardis_rb:interior_door[half=lower,open=false]")
    setb((dx, dy + 1, dz), "tardis_rb:interior_door[half=upper,open=false]")
    for p in [(1, 0, 8), (1, 1, 8), (1, 2, 8), (0, 2, 8), (-1, 0, 8), (-1, 1, 8), (-1, 2, 8)]:
        setb(p, BRASS)
    for x in (-1, 0, 1):
        setb((x, 3, 8), BRASS)
    for x in range(-2, 3):                                             # nothing above the console but air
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
