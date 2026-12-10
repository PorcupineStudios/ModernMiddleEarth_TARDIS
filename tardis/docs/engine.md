# TARDIS: the engine (furnace-boiler) and its ports
Read when: the engine under the Create room's console, its ports, `engine/`, `tools/engine_room.py`.
Plan and phases: `docs/plans/engine-room-and-rooms.md` (Kayla 2026-12-09). Built: phase 1 (look and places).

- **Engine** (`engine/EngineBlock`): two blocks on the console's axis in the Create room, `engine` (the firebox, on
  the pit floor at 0,-5,0) and `engine_top` (the drum, 0,-3,0); invisible `core_casing` fills the rest of 3 x 3 x 4.
  Clicking any of it opens the repairs tree, as the repair core does in the Capaldi room. The models reach a block
  past their own (elements -16..32): a firebox with a coal bed glowing (emissive) and its door swung open south, a
  riveted copper octagonal drum (8 slabs, one per side, and a cap; turning whole squares makes a star), brass bands,
  a gauge, a flue up to the grating. `tools/engine_room.py` draws every face's texture at the face's own size.
- **Pit**: |x|, |z| <= 3 round the engine, floor y -6, steps down from the south; the platform's posts go down to it.
  The Create room is therefore 2 deeper (corner -15,-6,-15). Console rooms are now placed by their console:
  `Interiors.offset(template)` puts the template's console block on `interior.console` (`room_offset` only for a
  template without one), so a room can reach as deep as it likes.
- **Ports** (`engine/EnginePortBlock`, a kind each, FACING = front): fuel hatch, water inlet, steam outlet, drive
  input, drive output, on the lower deck against the walls (`create_room.py PORTS`). Each has its own run (railway
  casing for fuel, copper casing for water and steam, andesite casing for drive) across the pit floor, through the
  pit wall and under a grating to the port. `Engine.find` = the nearest engine within 16. They do nothing yet
  (phases 2-3). Test: `EngineTests.theCreateRoomHasTheEngineAndFivePortsThatFindIt`.
