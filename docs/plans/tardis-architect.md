# TARDIS Architect: rearranging rooms on a grid

Kayla, 2026-12-09: "can you make a Tardis-Architect UI that allows you to rearrange rooms using a grid-based system".
Builds on `docs/plans/engine-room-and-rooms.md` (shells, ducts, rooms placed by real size).

## The grid
- The interior is a top-down grid of square cells, `cell` blocks a side (tuning `architect.cell`, 8). Walls sit on the
  cell lines and are shared, so a room k cells across is 8k + 1 blocks: every room size we ship fits exactly
  (library and closet 9 = 1 cell, hall 17 = 2, hangar 33 = 4, cavern 65 = 8, megastructure 129 = 16).
- The grid is placed so the console room's hallways come out in the middle of a column or row of cells
  (`architect.grid_origin`, -3 / -5 from the console: the north hallway's lane x -1..2 and the east and west
  hallways' z -3..0 are cell lanes). The console room covers the cells under it; each hallway is carried out to the
  first free cell beyond (its port).
- One deck for now: every room's floor is the lower deck's. More decks later (a layer selector).

## What the player does
- The Architect screen (opened from the Repairs screen and `/tardis architect`) shows the grid from above: the console
  room, the rooms, the corridors and the three hallway ports. Rooms are drawn to scale with their names.
- Drag a room to move it (it snaps to cells), R or right-click turns it. Paint corridors: corridor tiles are one cell
  each and join to their neighbours. A room gets a doorway wherever a corridor (or a hallway port) touches it.
- New rooms are bought on the same screen (the side list, with costs), dropped onto the grid where they fit.
- Nothing changes until Apply. The screen shows what the changes cost and what is wrong (red: overlapping; orange: not
  joined to the console room). Apply is refused while anything is wrong.

## What Apply does
- Moving a room moves everything in it: every block, block entity and entity is lifted (with the duct under it) and set
  down at its new place, turned if it was turned; players inside go with it. All moved rooms are lifted first, then
  set down, so rooms can swap places.
- Corridors are built from the tiles: a 4-wide, 3-high passage along the middle of each tile, arms to each joined
  neighbour, a service duct under every arm (so lines still run unbroken from the engine room to every room), walls,
  floor and ceiling of the hull. Removed tiles are taken down. Doorways are cut where corridors touch rooms, and
  walled up again where they no longer do.
- Costs in tuning (`architect`): charge per moved room per cell of its footprint, charge per new corridor tile.
- Rooms saved before the grid (along hallways, with spurs) stay where they are and show as fixed blocks on the grid;
  moving one puts it on the grid and takes down its spur corridor.

## New rooms
Rooms bought anywhere (the tree, the console, `/tardis room`) go onto the grid on their own: the free spot nearest the
console that fits, joined by the shortest run of new corridor tiles to a port or corridor. The Architect can move them
after.

## Done when (GameTests)
- A room moved on the grid keeps a chest and its items, and the old place is empty.
- A corridor joins a room to a hallway port with a doorway; the duct runs unbroken from the console room into it.
- An overlapping or unjoined layout is refused.

## Built (2026-12-10, PR #242)
All of the above, with these choices: grid origin -3/-5, ports are the first cell past the console room (never taken
by a room), moved rooms cost `move_charge` per footprint cell, new tiles `corridor_charge`. A tile that still holds
player blocks can't be taken away. Rooms bought while the Architect is on are placed on the grid automatically.
Notes: `tardis/docs/architect.md`. Tests: `gametest/ArchitectTests` (move keeps a chest, corridor + duct into a room,
bad layouts refused). In-game shots: `/mnt/project-files/console-redesign/architect/`.
Not yet: more than one deck, removing rooms.
