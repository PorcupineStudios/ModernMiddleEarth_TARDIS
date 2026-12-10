# TARDIS: empty shells, real-size rooms, service ducts
Read when: shells (`tardis/room/shell_*.json`), where rooms are placed (`Rooms.layout`, `Placement`), spur corridors,
the service ducts or the duct grating, room protection of shells. Plan: `docs/plans/engine-room-and-rooms.md` (3, 4).

- Kayla 2026-12-09: hand-built rooms are EMPTY SHELLS bought like any room, "in varieties with some being quite large
  to allow real bases and megastructures"; nothing moves between rooms except along real lines ("uninterrupted
  lines", no teleporting). No free building in the void.
- Shell data: `{"shell": {"width", "height", "depth", "hull"?}, "cost", "requirements"}`; outer size, hull 1 thick.
  Shipped: closet 9x5x9, hall 17x9x17, hangar 33x17x33 (rooms level 2), cavern 65x33x65 and megastructure
  129x65x129 (rooms level 3). Rooms levels 2 and 3 are repairs `rooms_2`/`rooms_3` (need power 2/3; the milestones
  `restored_core` and `void_anchor` lift the rooms cap to 2 and 3). Charge cap is 1000, so no cost may exceed it.
- What bare structure is made of: `progression/Hull` (tuning `interior.hull`, a shell may override): wall, floor,
  ceiling, light every `light_spacing` (ceiling grid and walls from y 3), duct wall, grating. Block ids, resolved
  when used (tuning loads before blocks register).
- Placement: with the Architect on, rooms go on its grid instead (`docs/architect.md`). Without it, `Rooms.layout`: slot n tries hallway (n-1) % anchors first, then the others. On a hallway the next room
  starts where the last ended (`along` = its front wall's distance past the hallway's open end), centred on it. If it
  would overlap the console room or another room/corridor, it is pushed out 1 block at a time with a spur corridor
  (opening-sized, walls/floor/ceiling, duct under it); a corridor that hits something rules out that hallway. Stays
  inside the plot (plot_spacing / 2 - 2) and build height. Saved in `PlacedRoom.layout` (anchor, along, spur, size);
  without it the old slot layout applies.
- Duct (`Rooms.duct`): local x `ductX()` and +1 (the hallway's middle 2), local y 0 grating, -1/-2 open, -3 floor,
  walls either side; from the corridor's start to the room's back wall, so it runs on into the next room. Templates
  get it too (their floor row along it becomes grating). The Create room has its own (`create_room.DUCTS`): across
  the north wall and down both sides in front of all five ports, and out along each hallway's middle; ROOM_MIN y -7.
  Engine runs that cross a duct sit in its floor.
- `tardis_rb:duct_grating`: the catwalk's look (same models) but breakable (pickaxe, drops itself); block tag
  `tardis_rb:unprotected` keeps Protection off it.
- Protection: a shell's outer faces, corridors' walls/floor/ceiling and duct walls/floor are protected when the block
  is one of the hull's (`Placement.hullCell`); everything inside is the players'.
- `/tardis room_preview <pos> <room>`: builds rooms round a console at pos with no TARDIS, cost or cap (chains per pos,
  not saved). `tools/room_shots.py <structure> <out> rooms` uses it for in-game shots of the ducts and shells.
- Tests: `gametest/ShellTests` (duct unbroken from the ports to a library; two hangars, a library and a closet placed
  without overlap, the east hangar on a spur; shell inside breakable, hull not).
