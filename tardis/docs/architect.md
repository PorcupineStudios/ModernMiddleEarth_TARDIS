# TARDIS: the Architect (rooms on a grid)
Read when: the Architect screen, grid placement of rooms, corridor tiles, moving rooms (`interior/Grid`,
`interior/Architect`, `net/ArchitectNet`, `client/ArchitectScreen`). Plan: `docs/plans/tardis-architect.md`.

- Kayla 2026-12-09: "a Tardis-Architect UI that allows you to rearrange rooms using a grid-based system".
  Tuning `architect` (`progression/ArchitectTuning`; off in code, on in `main.json`): `cell` 8, `grid_x`/`grid_z`
  -3/-5 (grid origin from the console, so the hallways run down the middle of a lane), `lane` 2, `move_charge` (per
  moved room per footprint cell), `corridor_charge` (per new tile), `reach` (cells from the console). Feature
  `tardis_rb:architect` (rooms level 1).
- Cells share their walls: a room k cells across is 8k+1 blocks (9, 17, 33, 65, 129 all fit). Deck floor
  `floorY` = console origin y + anchor min y - 1; one deck for now.
- Saved: `PlacedRoom.grid` = `GridSpot(x, z, turns)`; `TardisRecord` extra `corridors` = list of `Cell(x, z)`. Change
  both only through `TardisRecord.rearrange` / `addCorridors`. Rooms without `grid` (legacy hallway layout + spur)
  stay where they are as obstacles until moved; moving one takes down its spur.
- Ports (`Grid.ports`): each console hallway runs to the first cell past the console room's cells; a stub carries it
  to that cell's edge. A room never takes a port's cell (it becomes a tile).
- Corridor plan (`Grid.plan`): per tile a centre square plus an arm to each neighbour that is a tile, a room cell or
  (for a port cell) the console; a duct under the middle 2 columns of each arm, carried across rooms (`roomDuct`,
  only the room's own floor turns to grating); walls on 8-neighbours outside solid boxes; doorways where a passage
  meets a room wall. Duct walls are skipped next to a CatwalkBlock floor (the Create room's own hallway duct).
- Apply (`Architect.apply`): `problems` (outside reach / on the console, overlap, tile in a room, room not joined to
  a port by tiles, loose tile, a removed tile that still holds player blocks) -> pay charge -> lift every moved room
  (`StructureTemplate.fillFromWorld` with entities, `Clearable.tryClear`, flags 2|16) -> take down removed corridor
  blocks (old plan minus new) -> set rooms down turned by the delta, players moved along -> build the new plan
  incrementally (standing corridors keep what players put in them) -> wall up lane openings no longer used.
- New rooms (`Rooms.add` while the Architect is on): `Architect.autoPlace` BFS from the ports and tiles to the nearest
  free spot, with the tiles to reach it; `Architect.join` builds them. Off: the old hallway layout.
- Screen: Workshop "Architect" button, `/tardis architect`. Drag rooms, R turns, Corridors mode paints (left) and
  takes up (right) tiles, drag/WASD pans, scroll zooms; side list buys rooms. The client checks overlap and joins
  too, the server decides. Payloads in `ArchitectNet` (View S2C; Open, Apply, Buy C2S).
- Protection: grid rooms' hull and duct, corridor hull in tile cells, blocks beside the port stubs.
- Screenshots: `TARDIS_RB_ARCHITECT_PREVIEW=1` runs `client/ArchitectPreview` (adds library, closet, hangar, moves
  the library out west on new tiles, shots `architect_*.png` in `run/screenshots`); start it like
  `docs/headless-client.md`. Tests: `gametest/ArchitectTests`, grid checks in `ShellTests`.

## Door walls (2026-12-10)
Kayla: "rooms don't show which faces have doors and hallways try to connect to rooms even dead-ending into walls".
A room's door faces come from `doors` in its room file, else shells get all four and templates are detected (an
opening at y 1-2 behind the lane; library and workshop are N/S only), turned with the room (`Rooms.doors`). Grid
plans, the Architect's join check (server and screen), ports and auto-placing only connect through a door face. The
screen draws an amber notch on each door face (`RoomView.doors`, bits 0 N 1 E 2 S 3 W in the room's own turn).
