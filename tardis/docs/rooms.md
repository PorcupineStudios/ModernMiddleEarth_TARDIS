# TARDIS: rooms
Read when: adding rooms to the interior, the room cap, room templates (`interior/Rooms`, data `tardis/room/`).

- A room file (`progression/Room`): `template` (structure id) or `shell` (an empty box of a size), `cost` (inline or a
  cost id), optional `requirements`. Shells, real-size placement, spur corridors and ducts: `docs/shells-and-ducts.md`.
  Templates are 9 x 5 x 9 placeholders written by `tools/rooms.py` (library, workshop) until Aaron's builds replace them.
- `Rooms.add` checks, in order: the room exists, the `tardis_rb:add_room` feature (rooms level 1), the cap, the room's
  requirements; then fires `RoomEvent.Pre` (cancel or change cost), pays (`Repairs.pay`), builds, and records
  `TardisRecord.addRoom` (fires `RoomEvent.Post`) plus a `tardis_rb:room_added` history entry.
- Cap: the `room_cap` stat (subsystem `rooms` levels: 1, 2, 3, 5), counting the console room. Research `stats` can
  raise it too.
- Where rooms go: while the Architect is on (tuning `architect`), on its grid (`docs/architect.md`); otherwise:
- Layout (Aaron 2026-11-04, Capaldi room; rooms saved before 2026-12-10, which have no `layout`): rooms grow from the open ends of the console room's three lower-deck
  hallways (`interior.room_anchors`: min/max cells + facing; north, east, west). Slot n uses anchor (n-1) % 3 at depth
  (n-1) / 3, `room_step` (9) deeper each time. `Rooms.placement` turns the template so local +z runs along the
  hallway (NORTH = 180, WEST = CW 90, EAST = CCW 90) and lines its local x `openX`..+width (centred) up with the
  hallway; an opening the hallway's size (4 x 3) is cut in the front wall (and the previous room's back wall).
  Templates are 9 wide with their floor at local y 0 = the lower deck's floor. Rooms can't be removed yet.
- `/tardis rebuild_interior`: a fresh plot with the console room and recorded rooms built on the current layout
  (for interiors made before 2026-11-04); the old plot is left; players inside are moved.
- The record's codec group is full (16 fields), so `rooms` sits beside them through `Codec.mapPair`; the save stays flat.
- Rooms are built in their TARDIS's room theme (base blocks swapped per slot, or a theme's own room): `docs/themes.md`.
- Built from the Repairs & research screen (kind ROOM, "Build") or `/tardis room <id>`.
- Tests: `gametest/RoomTests` (builds 20 blocks above a test platform), and the CI "TARDIS world" check adds a library
  in the real interior dimension.
- **Create console room** (Kayla 2026-12-09, `tools/create_room.py` -> `structure/interior/console_room_create.nbt`).
  Third version after "nothing blends well. it is VERY repetitive" and "the cartoon art sucks": Create's own
  decorative blocks in one palette (weathered iron walls on an industrial iron base, copper casing trim, railway
  casing, a dome of waxed copper tiles (waxed so the patina stays as built) grading from copper at the rim to verdigris at the crown) and one centrepiece per
  wall: pilasters north, a boiler bay set into the east wall (two copper boilers, fireboxes of iron bars over magma,
  lanterns), the gallery stair west, the door south. The only glass is the windows out: a pair high on each wall
  (y 9-10), drawn as the police box's windows, as the box has two a side ("it needs to make logical sense"). Gallery of
  grille plate round west, south and east (y 4); its bars join round corners (a bar wherever an 8-neighbour is open
  floor). Chandelier of lanterns on chains; a brass boss at the dome's top. Hall 19 x 18, dome apex
  y 17 (31 x 22 x 26). `check()` keeps the frame and fails on a working Create block. Kinetic Port bay at 0,-3,-3.
  Not the default yet: tuning `interior.room` = `tardis_rb:interior/console_room_create`. Judge it from real game
  screenshots: `python3 tardis/tools/room_shots.py` (headless client, places the structure in a test world, shots
  in `tools/create_room/in_game/`); the flat renders of `create_room_preview.py` hid how textures sit together.
  Lessons: Create's brass casing is mostly dark planks (reads as wood stripes); stepped domes can't carry ribs. Brass bars that would join nothing are left out (a lone post looks like a mistake).
- **Unbreakable rooms** (Kayla 2026-12-09: "the Tardis blocks should be unbreakable, to avoid looting"):
  `interior/Protection`. A block in the interior is protected while it is the block the console room's or an added
  room's template put there (templates read once into a position map; added rooms through `Rooms.placement`, turned
  back), so the Create room's Create blocks can't be mined for loot; blocks players place stay theirs. Cancels
  breaking (and the mining progress) for players not in creative, and takes protected blocks out of explosions.
  Tuning `interior.protect_built` (off in code, on in `main.json`). Not covered: Create machines (drills, contraptions)
  that move or break blocks without a player's break event. Test: `RoomTests.theBlocksARoomWasBuiltWithCantBeBroken`.
- **Catwalk** (Kayla 2026-12-09: "make this catwalk be a multi-block texture and have the outermost edges
  (horizontally) have a encasing border"): `block/CatwalkBlock`, the Create room's gallery floor. A grate of staggered
  slots with a riveted beam every 2 blocks (PART 0-3 from x and z parity), and a raised copper-edged frame on each
  side that doesn't meet more catwalk (north/east/south/west, kept by `updateShape`; multipart blockstate, one strip
  model turned). Art: `create_room_blocks.py catwalk()`. The gallery's flying stair has upside-down stairs under each
  step ("floating stairs").
