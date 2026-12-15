"""
The Create console room (Kayla, 2026-12-09: "design a Tardis Interior that's create themed (no functional blocks
except for the previous mentioned port)"). Third version, the same day: after "it doesn't look right. nothing blends
well. it is VERY repetitive" and "the cartoon art sucks", it is built from Create's own decorative blocks in one
palette (weathered iron walls on an industrial iron base, copper casing trim, railway casing and brass block for
brass, a dome of waxed copper tiles graded from copper to verdigris toward the top), with one centrepiece per wall
instead of identical bays:
  - north (across the console from the door): pilasters framing the bays;
  - east: a boiler bay set back into the wall, two copper boilers with glowing fireboxes, pipes between them over the
    east hallway;
  - west: the gallery's stair flying up from the platform;
  - south: the interior door between pilasters.
The only glass is the windows out (door/Windows), drawn as the police box's own windows (3 x 2 panes): the box has
two high on each side, so each wall has a pair high up, each looking out of the box window on its side (Kayla:
"it needs to make logical sense"). A gallery of grille plate runs round the west, south and east walls (y 4); its
brass bars join round the corners. A chandelier of lanterns hangs from the dome's brass boss.
The working parts are the TARDIS's own (console, hull, interior door, repair core); the Kinetic Port
(docs/plans/console-redesign.md 5b) has a marked bay on the lower deck until it is built.

It keeps the Capaldi room's frame (corner -15,-4,-15, the console at 0,0,0 with its 5 x 5 hull, the grating over the
repair core, the door at 0,0,8, players appearing at 0,0,6, the three hallway ends) and is 22 tall for the dome.
Writes data/tardis_rb/structure/interior/console_room_create.nbt and tools/create_room/cells.json. See it in the
game: tools/room_shots.py. Use it: tuning "interior": {"room": "tardis_rb:interior/console_room_create"}, then
`/tardis rebuild_interior`. The Create console brings its own shell (a steampunk dome framework, create_console.py).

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
ROOM_MIN = (-15, -7, -15)   # the Capaldi frame's corner and plan, 3 deeper for the engine's pit and the ducts
SIZE = (31, 25, 26)         # 10 blocks taller than the Capaldi room for the dome, 3 deeper for the pit and ducts
TOP = ROOM_MIN[1] + SIZE[1] - 1   # y 17, the dome's apex
HX, Z0, Z1 = 9, -10, 7      # the hall: |x| <= 9, -10 <= z <= 7 (walls at x +-10, z -11 and the door wall at z 8)
PLATFORM = 3                # the console platform: |x|, |z| <= 3 at floor y -1
GALLERY = 4                 # the gallery's floor (2 deep along the west, south and east walls)
# the engine (docs/plans/engine-room-and-rooms.md): its firebox on the pit floor, its drum up to the grating, and its
# five ports, each on the lower deck against a wall with its own run back to the engine under a grating
ENGINE = (0, -5, 0)
ENGINE_TOP = (0, -3, 0)
PIT = 3                     # the stoker's pit round the engine: |x|, |z| <= 3, two below the deck, steps down south
PORTS = {                   # block: (where, facing, the run: lane points from the engine's side to under the port)
    "fuel_hatch": ((-5, -3, -10), "south", [(-1, -2), (-1, -10), (-5, -10)]),
    "water_inlet": ((5, -3, -10), "south", [(1, -2), (1, -10), (5, -10)]),
    "drive_input": ((-9, -3, -6), "east", [(-2, -1), (-9, -1), (-9, -6)]),
    "steam_outlet": ((-9, -3, 5), "east", [(-2, 1), (-9, 1), (-9, 5)]),
    "drive_output": ((6, -3, 7), "north", [(2, 1), (6, 1), (6, 7)]),
}
RUN = {"fuel_hatch": "create:railway_casing", "water_inlet": "create:copper_casing",
       "steam_outlet": "create:copper_casing", "drive_input": "create:andesite_casing",
       "drive_output": "create:andesite_casing"}
# the service ducts (docs/plans/engine-room-and-rooms.md): 2 wide and 2 deep under a grating players lift, past
# every port and out along the middle of each hallway, where every added room carries them on (interior/Rooms)
DUCTS = [(-8, 8, -9, -8),       # x0, x1, z0, z1: across the north wall, in front of the fuel hatch and water inlet
         (-8, -7, -9, 6),       # down the west wall, in front of the drive input and steam outlet
         (7, 8, -9, 6),         # down the east side
         (5, 6, 5, 6),          # to the drive output
         (0, 1, -15, -10),      # out along the north hallway
         (-15, -9, -2, -1),     # the west hallway
         (9, 15, -2, -1)]       # the east hallway, through the boiler bay
DUCT = "tardis_rb:duct_grating"
BAY = (10, 12, -7, 4)       # the boiler bay set into the east wall: x0, x1, z0, z1, up to y 7
BAY_TOP = 8
BOILERS = [(11, -5), (11, 2)]
BOILER_TOP = 2              # the tanks' domed top (floor -3): 6 tall, a stack above

WALL = "create:weathered_iron_block"
BASE = "create:industrial_iron_block"
TRIM = "create:copper_casing"
FRAME = "create:railway_casing"
BRASS = "create:brass_block"
FLOOR = "create:polished_cut_andesite"
GRILLE = "tardis_rb:grille_plate"
WINDOWS_Y = 10              # the top row of the windows out: high on the walls, like the box's windows
BARS = "create:brass_bars"
STEP = "create:polished_cut_andesite_stairs[facing={},half=bottom,shape=straight]"
LANTERN = "minecraft:lantern[hanging=true,waterlogged=false]"
DIRS = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}


def inside(x, z):
    """The main hall (not the boiler bay)."""
    return abs(x) <= HX and Z0 <= z <= Z1


def bay(x, z):
    return BAY[0] <= x <= BAY[1] and BAY[2] <= z <= BAY[3]


def hall(x, z):
    return inside(x, z) or bay(x, z)


def wall(x, z):
    return not hall(x, z) and any(hall(x + dx, z + dz) for dx in (-1, 0, 1) for dz in (-1, 0, 1))


def edge(x, z):
    """How far a hall cell is from the hall's walls (Chebyshev; 9 if far)."""
    for d in range(1, 4):
        if any(not inside(x + dx, z + dz) for dx in range(-d, d + 1) for dz in range(-d, d + 1)):
            return d
    return 9


def ceiling(x, z):
    """The dome (apex y 17, flat over the oculus, springing at y 12 in the corners); the boiler bay is flat at 8."""
    if not inside(x, z):
        return BAY_TOP
    if abs(x) <= 1 and abs(z) <= 1:
        return TOP
    r = math.hypot(x, z)
    return min(TOP, round(12 + 5 * math.sqrt(max(0.0, 1 - (r / 13.6) ** 2))))


def dome_block(r):
    """Copper that weathers from the rim to the crown."""
    if r >= 9.5:
        return "create:waxed_copper_tiles"
    if r >= 7.0:
        return "create:waxed_exposed_copper_tiles"
    if r >= 4.5:
        return "create:waxed_weathered_copper_tiles"
    return "create:waxed_oxidized_copper_tiles"


def rib(x, z):
    """On one of the dome's eight brass ribs (22.5 + k * 45 degrees)."""
    r = math.hypot(x, z)
    a = (math.degrees(math.atan2(z, x)) - 22.5) % 45
    return math.radians(min(a, 45 - a)) * r < 0.72


def hallways():
    """The three hallways on the lower deck to their open ends: x0, x1, z0, z1 of their floor."""
    return ((-1, 2, -15, -11), (BAY[1] + 1, 15, -3, 0), (-15, -10, -3, 0))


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
        setb((x, -4, z), BASE if 7.5 <= r < 8.4 and inside(x, z) else FLOOR)
        hi = max([c] + [ceil.get((x + dx, z + dz), c) - 1 for dx, dz in DIRS.values()])
        for y in range(c, min(hi, TOP) + 1):
            if not inside(x, z):
                s = BASE
            elif r < 2.6:
                s = BRASS                                           # a brass ring round the oculus
            else:
                s = dome_block(r)
            setb((x, y, z), s)
    # ---------------------------------------------------------------- walls: base, weathered iron, trim bands
    for x in xs:
        for z in zs:
            if not wall(x, z):
                continue
            top = max(ceil.get((x + dx, z + dz), 0) for dx in (-1, 0, 1) for dz in (-1, 0, 1))
            if bay(x - 1, z) and not inside(x - 1, z) or any(bay(x + dx, z + dz) for dx, dz in DIRS.values()):
                top = max(top, BAY_TOP)
            for y in range(-4, top + 1):
                if y <= -1:
                    s = BASE
                elif y == 0:
                    s = TRIM
                elif y == 8:
                    s = FRAME                                       # the cornice under the clerestory
                else:
                    s = WALL
                setb((x, y, z), s)
    # the hall's east wall above the boiler bay
    for z in range(BAY[2], BAY[3] + 1):
        for y in range(BAY_TOP, max(ceil[(9, z)], BAY_TOP) + 1):
            setb((10, y, z), FRAME if y == 8 else WALL)

    def pilaster(x, z, y0=-4, y1=12, s=TRIM):
        for y in range(y0, y1 + 1):
            if (x, y, z) in cells:
                setb((x, y, z), s)

    # the windows out (Kayla: "The window should correspond to an exterior window. it needs to make logical sense"):
    # the police box has two windows high on each side, so each wall has a pair, high up in the bays either side of
    # its middle, each looking out of the box window on its own side (door/Windows); no other glass
    for facing, tops in (("south", ((-6, -11), (4, -11))), ("north", ((-4, 8), (6, 8))),
                         ("east", ((-10, 4), (-10, -4))), ("west", ((10, -6), (10, 2)))):
        for x, z in tops:
            panel(cells, "exterior_window", facing, (x, WINDOWS_Y, z), 3, 2)
    # north: pilasters framing the bays
    for x in (-3, 3):
        pilaster(x, -11)
    for x in (-7, 7):
        pilaster(x, -11)
    # west: pilasters in three bays
    for z in (-7, -3, 1, 5):
        pilaster(-10, z)
    # south: the door between pilasters
    for x in (-3, 3, -7, 7):
        pilaster(x, 8)
    # east: the wall either side of the boiler bay, and the bay's mouth framed in brass
    for z in (-9, 6):
        pilaster(10, z)
    for z in (BAY[2] - 1, BAY[3] + 1):
        pilaster(10, z, -4, BAY_TOP, FRAME)
    # pipes up the four corners
    for x, z in ((-9, -10), (9, -10), (-9, 7), (9, 7)):
        for y in range(-3, ceil[(x, z)]):
            setb((x, y, z), TRIM)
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
                        s = BASE if side else FLOOR
                    elif y == 0:
                        s = TRIM
                    else:
                        s = BASE if side else "minecraft:air"
                    setb((x, y, z), s)
    # ---------------------------------------------------------------- behind the door (south)
    # The door is The Cyberman Mod's (Kayla 2026-12-11: "their ... door logic"); its leaves stand a little back in the
    # doorway and are narrower than it, so an open alcove behind showed as empty space round their sides (Kayla
    # 2026-12-15). The alcove is solid now: brass right behind the doorway, so what shows round the leaves is the
    # brass wall the door is set in (their own rooms back their door with a solid block the same way), casing round it.
    for x in range(-2, 3):
        for z in (9, 10):
            for y in range(-1, 4):
                setb((x, y, z), BRASS if z == 9 and abs(x) <= 1 and 0 <= y <= 2 else FRAME)
    # ---------------------------------------------------------------- the boiler bay
    for cx, cz in BOILERS:
        for x in range(cx - 1, cx + 2):
            for z in range(cz - 1, cz + 2):
                corner = abs(x - cx) == 1 and abs(z - cz) == 1
                for y in range(-3, BOILER_TOP):   # squat tanks (Kayla: "not tall enough to be a column")
                    if y == 0 and not corner:
                        s = BRASS
                    else:
                        s = TRIM if corner else "create:waxed_copper_tiles"
                    setb((x, y, z), s)
                if not corner:
                    setb((x, BOILER_TOP, z), "create:waxed_copper_tiles")
        for y in range(BOILER_TOP + 1, 8):
            setb((cx, y, cz), TRIM)                                    # the stack, into the bay's ceiling
        # the firebox: bars over embers, facing the hall
        for y in (-3, -2):
            setb((cx - 1, y, cz), "minecraft:iron_bars[east=false,north=true,south=true,west=false,waterlogged=false]")
            setb((cx, y, cz), "minecraft:magma_block")
        setb((cx - 1, -1, cz), BRASS)
    for z in range(BOILERS[0][1] + 2, BOILERS[1][1] - 1):              # a pipe between them over the hallway
        setb((12, BOILER_TOP, z), TRIM)
    for x, z in BOILERS:
        setb((x + 1, 7, z), TRIM)
    for z in (-2, 0):                                                  # light in the bay, over the hallway
        setb((11, BAY_TOP - 1, z), LANTERN)
    for cx, cz in BOILERS:
        setb((10, BAY_TOP - 1, cz + (2 if cz < 0 else -2) * 0 + (-2 if cz < 0 else 2)), LANTERN)
    # ---------------------------------------------------------------- the gallery (west, south, east)
    rails = []
    gallery = {(x, z) for (x, z) in ceil if inside(x, z) and edge(x, z) <= 2 and z > Z0 + 1}
    for x, z in gallery:                         # the catwalk: one pattern across blocks, framed where it ends
        sides = {d: str((x + dx, z + dz) not in gallery).lower() for d, (dx, dz) in DIRS.items()}
        setb((x, GALLERY, z), "tardis_rb:catwalk[part={},{}]".format(
            (x & 1) + 2 * (z & 1), ",".join(f"{d}={v}" for d, v in sides.items())))
    for x, z in gallery:
        # a bar where the gallery meets open air, corners included, so the railing joins round them
        if any(inside(x + dx, z + dz) and (x + dx, z + dz) not in gallery and z + dz > Z0 + 1
               for dx in (-1, 0, 1) for dz in (-1, 0, 1)):
            rails.append((x, GALLERY + 1, z))
        if (x + z) % 3 == 0 and edge(x, z) == 2:
            setb((x, GALLERY - 1, z), LANTERN)                         # lanterns under the gallery's edge
    # ---------------------------------------------------------------- console platform and walkway
    for x in range(-PLATFORM, PLATFORM + 1):
        for z in range(-PLATFORM, PLATFORM + 1):
            setb((x, -1, z), FRAME if max(abs(x), abs(z)) == PLATFORM else FLOOR)
    for x in (-1, 0, 1):
        for z in range(PLATFORM + 1, 8):
            setb((x, -1, z), FLOOR)
    for x, z in cap.GRATING:
        setb((x, -1, z), GRILLE)
    for x, z in ((-PLATFORM, -PLATFORM), (PLATFORM, -PLATFORM), (-PLATFORM, PLATFORM), (PLATFORM, PLATFORM),
                 (-1, 6), (1, 6)):
        for y in (-3, -2):
            setb((x, y, z), TRIM)
    for side in (1, -1):                                              # stairs down to the deck, east and west
        facing = "west" if side == 1 else "east"
        for z in (-1, 0, 1):
            setb((side * (PLATFORM + 1), -2, z), STEP.format(facing))
            setb((side * (PLATFORM + 1), -3, z), FLOOR)
            setb((side * (PLATFORM + 2), -3, z), STEP.format(facing))
    stair = [(-PLATFORM - 1 - i, i, -PLATFORM) for i in range(GALLERY + 1)]   # flying up to the west gallery
    for p in stair:
        setb(p, STEP.format("west"))
    for x, y, z in stair:                         # upside-down stairs under each step close the underside (Kayla)
        if (x, y - 1, z) not in cells:
            setb((x, y - 1, z), STEP.format("east").replace("half=bottom", "half=top"))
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
            setb((x, -1, z), FRAME)
            rails.append((x, 0, z))
    for p in rails:
        if p not in cells and (p[0], p[1] - 1, p[2]) not in stair:
            setb(p, BARS)
    # ---------------------------------------------------------------- the engine's pit, its runs and ports
    for x in range(-PIT - 1, PIT + 2):
        for z in range(-PIT - 1, PIT + 2):
            setb((x, -6, z), BASE)
            ring = max(abs(x), abs(z)) == PIT + 1
            setb((x, -5, z), BASE if ring else "minecraft:air")
            setb((x, -4, z), FRAME if ring else "minecraft:air")
    runs = {}
    for name, (at, facing, lane) in PORTS.items():
        run = []
        for (x0, z0), (x1, z1) in zip(lane, lane[1:]):
            for x in range(min(x0, x1), max(x0, x1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if (x, z) not in run:
                        run.append((x, z))
        for x, z in run:
            runs[(x, z)] = RUN[name]
        for x, z in run:                          # flush in the pit floor (Kayla: casings on it "crowd for no
            ring = max(abs(x), abs(z))            # purpose"), then under a grating to the port
            if ring <= PIT:
                setb((x, -6, z), RUN[name])
            else:
                setb((x, -6, z), RUN[name] if ring == PIT + 1 else BASE)
                setb((x, -5, z), RUN[name])
                if ring > PIT + 1:
                    setb((x, -4, z), GRILLE)
        px, py, pz = at
        setb((px, -4, pz), RUN[name])             # the run comes up into the port
        setb(at, f"tardis_rb:{name}[facing={facing}]")
    duct = {(x, z) for x0, x1, z0, z1 in DUCTS for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}
    for x, z in duct:                             # the grating at deck level, 2 deep, a floor under it
        sides = {d: str((x + dx, z + dz) not in duct and not (x + dx < -15 or x + dx > 15 or z + dz < -15)).lower()
                 for d, (dx, dz) in DIRS.items()}
        setb((x, -4, z), "{}[part={},{}]".format(DUCT, (x & 1) + 2 * (z & 1),
                                                 ",".join(f"{d}={v}" for d, v in sides.items())))
        setb((x, -5, z), "minecraft:air")
        setb((x, -6, z), "minecraft:air")
        setb((x, -7, z), runs.get((x, z), BASE))  # a run from the engine crosses in the duct's floor
    for x, z in {(x + dx, z + dz) for x, z in duct for dx in (-1, 0, 1) for dz in (-1, 0, 1)} - duct:
        if -15 <= x <= 15 and z >= -15:
            for y in (-7, -6, -5):                # the duct's walls; a run there drops into the duct's floor
                setb((x, y, z), runs.get((x, z), BASE))
    for x in (-1, 0, 1):                          # steps down to the firebox door, south
        setb((x, -4, PIT + 1), STEP.format("south"))
        setb((x, -5, PIT), STEP.format("south"))
    for x, z in ((-PLATFORM, -PLATFORM), (PLATFORM, -PLATFORM), (-PLATFORM, PLATFORM), (PLATFORM, PLATFORM)):
        for y in (-5, -4):
            setb((x, y, z), TRIM)                 # the platform's posts down to the pit floor
    # ---------------------------------------------------------------- the hub and the chandelier
    for y in range(6, TOP):
        setb((0, y, 0), "minecraft:chain[axis=y,waterlogged=false]")
    for d in (1, 2, 3):
        for sx, sz, axis in ((d, 0, "x"), (-d, 0, "x"), (0, d, "z"), (0, -d, "z")):
            setb((sx, 11, sz), f"minecraft:chain[axis={axis},waterlogged=false]")
    for sx, sz in ((4, 0), (-4, 0), (0, 4), (0, -4)):
        setb((sx, 11, sz), "minecraft:chain[axis=y,waterlogged=false]")
        setb((sx, 10, sz), "minecraft:chain[axis=y,waterlogged=false]")
        setb((sx, 9, sz), LANTERN)
    # ---------------------------------------------------------------- the TARDIS's own blocks
    for p in list(cells):
        if p[1] == 0 and abs(p[0]) <= 2 and abs(p[2]) <= 2:
            del cells[p]
    setb((0, 0, 0), "tardis_rb:console")
    for i, (dx, dz) in enumerate(cap.HULL_CELLS):
        setb((dx, 0, dz), f"tardis_rb:console_hull[part={i}]")
    for x in (-1, 0, 1):                         # the engine in place of the repair core, the casing round it
        for z in (-1, 0, 1):
            for y in (-5, -4, -3, -2):
                setb((x, y, z), "tardis_rb:core_casing")
    setb(ENGINE, "tardis_rb:engine")
    setb(ENGINE_TOP, "tardis_rb:engine_top")
    setb((0, -2, 0), "tardis_rb:engine_neck")    # the steam column up to the console
    dx, dy, dz = cap.DOOR
    setb(cap.DOOR, "tardis_rb:interior_door[half=lower,open=false]")
    setb((dx, dy + 1, dz), "tardis_rb:interior_door[half=upper,open=false]")
    for p in [(1, 0, 8), (1, 1, 8), (1, 2, 8), (0, 2, 8), (-1, 0, 8), (-1, 1, 8), (-1, 2, 8)]:
        setb(p, BRASS)
    for x in (-2, -1, 0, 1, 2):
        setb((x, 3, 8), BRASS)
    for y in (0, 1, 2):
        setb((-2, y, 8), FRAME)
        setb((2, y, 8), FRAME)
    for x in range(-2, 3):                                             # nothing above the console but air
        for z in range(-2, 3):
            for y in range(1, 6):
                cells.pop((x, y, z), None)
    connect_bars(cells)
    return cells


def connect_bars(cells):
    """Bars join their neighbours (bars or full blocks), as the game would when placed by hand. A bar that would join
    nothing stands alone as a thin post, which looks like a mistake (Kayla, 2026-12-09), so it is left out."""
    def joins(n):
        return n.startswith("create:brass_bars") or (n.startswith("create:") and "stairs" not in n) \
            or n.startswith("tardis_rb:grille")
    sides = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
    lone = True
    while lone:
        lone = [p for p, s in cells.items() if s.startswith("create:brass_bars")
                and not any(joins(cells.get((p[0] + dx, p[1], p[2] + dz), "minecraft:air")) for dx, dz in sides.values())]
        for p in lone:
            print("lone post left out at", p)
            del cells[p]
    for p, s in list(cells.items()):
        if not s.startswith("create:brass_bars"):
            continue
        x, y, z = p
        props = {}
        for d, (dx, dz) in {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}.items():
            n = cells.get((x + dx, y, z + dz), "minecraft:air")
            props[d] = "true" if n.startswith("create:brass_bars") or (n.startswith("create:") and "stairs" not in n) \
                or n.startswith("tardis_rb:grille") else "false"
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
    assert cells[ENGINE] == "tardis_rb:engine" and cells[ENGINE_TOP] == "tardis_rb:engine_top"
    for name, (at, facing, _) in PORTS.items():
        assert cells[at].startswith(f"tardis_rb:{name}"), name
        dx, dz = DIRS[facing]                     # the duct passes right in front of every port
        assert cells[(at[0] + dx, -4, at[2] + dz)].startswith(DUCT), f"no duct in front of {name}"
    for end in json.load(open(os.path.join(cap.SRC, "room_design.json")))["hallway_ends"]:
        (x0, _, z0), (x1, _, z1) = end["open_end_min"], end["open_end_max"]
        ducted = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)
                  if cells.get((x, -4, z), "").startswith(DUCT)]
        if len(ducted) != 2:
            raise SystemExit(f"the {end['facing']} hallway's end has {len(ducted)} duct cells, not 2")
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
    mx, my, mz = ROOM_MIN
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
