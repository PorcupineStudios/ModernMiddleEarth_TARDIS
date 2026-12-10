# TARDIS: the dead TARDIS (wreck room, gutted console, interior sky)
Read when: the wreck console room, torn hull and breach barriers, the wreck console style, the interior dimension's
sky. Plan and Kayla's words: `docs/plans/dead-tardis.md` (phases 1-2 built 2026-12-10; consciousness and pieces next).

- Wreck room `structure/interior/console_room_wreck.nbt` from `tools/wreck_room.py`: the Create room's frame
  (`create_room.build()`, so hallways, ports, engine pit, ducts and the core all line up) mapped to the plain hull
  (wall panel, floor plate, frame, grille, iron bars) and wrecked: three dome holes, three wall holes, three deck gaps
  over the ducts, broken railings, a few bare chains, light blocks (level 9) just inside each hole. Not the default
  room yet (tuning `interior.room`); it becomes the start once pieces can rebuild it.
- `torn_hull` / `torn_floor` (`block/TornHullBlock`): FACING + up/right/down/left (sides toward the hole, as seen
  against the facing). 16 models per block from `wreck_room.torn_model` (chunky bites, 3-6 px runs: "finer details
  are not suitable for minecraft"); blockstate rotations x then y on a north-facing model (x 270 = up, 90 = down).
- `breach_barrier`: an invisible full-cube collision block IN each hole cell, so the hole looks open but nobody walks
  or falls out. Deck gaps only where a floor is within 4 blocks below (`wreck_room.below`, checked).
- Interior sky: `client/InteriorSky` (dimension type effects `tardis_rb:interior`; was the End's): navy dome with a
  teal horizon band, three slow blue/amber spiral arms round the zenith, 700 faint stars; position-colour shader.
- Base basement: no engine. `heart_cradle` (pit floor) + `heart_cradle_top` (`block/HeartCradleBlock`, art
  `tools/heart_cradle.py`, plain hull steel + dark frame): plinth, pedestal, an empty cup with four open claws, a
  crown ring and a dead conduit up to the grating; clicking opens the repair tree. Kayla 2026-12-10: the boiler is
  "create's basement", base parts must stay neutral (chose "Empty heart cradle"). The wreck drops the 5 engine
  ports; the duct grating is plain steel in every room (`create_room_blocks.STEEL`). Phase 3 puts the
  consciousness in this cradle; the Create style's consciousness brings the boiler.
- Wreck console: `tools/wreck_console.py` writes `console/wreck.json` (struts, a snapped rim beam, ribs with one
  broken, two panel scraps, socket with glass stumps, slack cables; reuses `create_console`'s frames so sockets match)
  and the style `console/style/wreck.json` (every kind -> `controls/wreck/stub`).
- A console outside a TARDIS (placed rooms, shots) now takes the tuning's `console.style`.
- Shots: `python3 tardis/tools/room_shots.py tardis_rb:interior/console_room_wreck <out> interior style=tardis_rb:wreck`
  (places the room in the interior dimension for its sky; adds `WRECK_VIEWS`).
