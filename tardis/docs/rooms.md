# TARDIS: rooms
Read when: adding rooms to the interior, the room cap, room templates (`interior/Rooms`, data `tardis/room/`).

- A room file (`progression/Room`): `template` (structure id), `cost` (inline or a cost id), optional `requirements`.
  Templates are 9 x 5 x 9 placeholders written by `tools/rooms.py` (library, workshop) until Aaron's builds replace them.
- `Rooms.add` checks, in order: the room exists, the `tardis_rb:add_room` feature (rooms level 1), the cap, the room's
  requirements; then fires `RoomEvent.Pre` (cancel or change cost), pays (`Repairs.pay`), builds, and records
  `TardisRecord.addRoom` (fires `RoomEvent.Post`) plus a `tardis_rb:room_added` history entry.
- Cap: the `room_cap` stat (subsystem `rooms` levels: 1, 2, 3, 5), counting the console room. Research `stats` can
  raise it too.
- Layout (Aaron 2026-11-04, Capaldi room): rooms grow from the open ends of the console room's three lower-deck
  hallways (`interior.room_anchors`: min/max cells + facing; north, east, west). Slot n uses anchor (n-1) % 3 at depth
  (n-1) / 3, `room_step` (9) deeper each time. `Rooms.placement` turns the template so local +z runs along the
  hallway (NORTH = 180, WEST = CW 90, EAST = CCW 90) and lines its local x `openX`..+width (centred) up with the
  hallway; an opening the hallway's size (4 x 3) is cut in the front wall (and the previous room's back wall).
  Templates are 9 wide with their floor at local y 0 = the lower deck's floor. Rooms can't be removed yet.
- `/tardis rebuild_interior`: a fresh plot with the console room and recorded rooms built on the current layout
  (for interiors made before 2026-11-04); the old plot is left; players inside are moved.
- The record's codec group is full (16 fields), so `rooms` sits beside them through `Codec.mapPair`; the save stays flat.
- Built from the Repairs & research screen (kind ROOM, "Build") or `/tardis room <id>`.
- Tests: `gametest/RoomTests` (builds 20 blocks above a test platform), and the CI "TARDIS world" check adds a library
  in the real interior dimension.
- **Create console room** (Kayla 2026-12-09, `tools/create_room.py` -> `structure/interior/console_room_create.nbt`;
  rebuilt the same day to the targets in `docs/plans/console-room-research.md` and her "very loose inspiration"
  (portholes, a ribbed dome, a stoked boiler, gratings), then with flat walls after "i dont like the blocks. maybe
  they should be multi-block textures"). A hall 19 x 18 (|x| <= 9, z -10..7) under a dome (apex y 17; structure
  31 x 22 x 26, same corner and anchors as the Capaldi room). 11 bays between brass pilasters (brackets under the
  gallery), each with 3 x 3 pictures: a cog medallion on the deck (not in front of a hallway), an `exterior_window`
  at eye height on the platform, portholes on the gallery and above the catwalk. Levels: deck (-4), platform (-1),
  gallery (4, 2 deep, flying stair off the platform's north-west corner), catwalk (8, brass ladder on the east wall).
  Copper boiler towers in three corners; the north-east corner opens into the engineer's nook (boiler, 3 x 2
  firebox, pipes). Eight dome ribs, a 3 x 3 porthole oculus facing down, the tube's lead on a hub hung by a chain;
  four lit cogs in the deck floor. Pictures: `block/PanelBlock` (FACING, PART row by row from the top left as you
  look at it), art and models from `tools/create_room_blocks.py`. `check()` keeps the frame (console, hull, grating,
  core, door, spawn, hallway ends) and fails on a working Create block. Kinetic Port bay at 0,-3,-3. Not the default
  yet: tuning `interior.room` = `tardis_rb:interior/console_room_create` with `interior.console_shell` false.
  Pictures of the room: `tools/create_room_preview.py` (flat-shaded, panel textures sampled; not the game).
  Measured with `tools/room_feel.py` (gratings and stairs count as floor).
