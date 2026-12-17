# Delves: Moria and Goblin Town

A **delve** is a procedural underground complex, planned once per world and built chunk by chunk. Two layouts share
the engine (spec `layout`): `maze` (Moria, 2026-11-25: levels, corridors, rooms, stairwells and hand-placed set
pieces) and `goblin` (Goblin Town, 2026-11-26: one great cavern hung with wooden scaffolding; see its section below).

Aaron's decisions (2026-11-25): Moria at **full map scale**, gate to gate (the map's West-gate in Eregion to Dimrill
Dale, ~4.6 km under the Misty Mountains); a **grand Third Age ruin** (intact architecture, dark, cracked, rubble,
orc camps; how ruined is one `decay` number so a restored Moria can reuse the plan); rooms are **coded set pieces
plus .nbt rooms** built in game; the way through is a **hidden route in a maze** (one guaranteed route, unmarked,
winding between levels; side passages loop, dead-end or end in collapses).

Aaron 2026-12-02: one hidden route through the whole range is too hard to find without an in-game guide. So the
maze now has **roads** (see "Roads and waymarks" below): the hidden route became the great road, wide and lit,
through halls; every level has an avenue along it; side roads reach the landmarks and strike into the side mines;
in every room off the roads a glowing carved lintel marks the doorway back to the nearest road; and chests hold
**map fragments** of the level they stand on. Floor arrows were tried and turned off the same day (Aaron: "a little
obvious"; `marks` 0, the code stays). The side mines stay a maze.

## Moria in the books (what the layout follows)
Legacy (1.7.10) had no Moria at all: the Misty Mountains were a plain biome, and its only underground complex was the
small random dwarven mine (`LOTRMapGenDwarvenMine`: corridors, crossings and stairs grown 12 steps from an entrance,
within 80 blocks; Iron Hills, Blue Mountains and Erebor, ruined in the Grey Mountains). So the layout follows Tolkien
(*The Fellowship of the Ring*, "A Journey in the Dark" and "The Bridge of Khazad-dum"):
- The **West-gate** (Doors of Durin) faces west over Hollin at the end of the old road up the Sirannon; inside, a
  stair of some two hundred broad steps climbs to a level passage. Gandalf leads east along the main way "that
  seemed to go east", passing arches, side passages and stairs; a narrow fissure crossed by a jump; the guardroom
  with the deep well; at a three-way arch he takes the right-hand way, which climbs.
- The **Twenty-first Hall of the North-end** is "on the seventh level, six above the level of the Gates"; the
  **Chamber of Mazarbul** (Balin's tomb, the Book of Mazarbul) opens off its north side. Halls are numbered by
  district (the North-end has at least twenty-one), which is why the great road passes through halls at intervals.
- From Mazarbul the way goes down long stairs, east and south, to the **Second Hall**, many-pillared, "below the
  level of the Gates", cut across at its east end by a fiery chasm; the **Bridge of Khazad-dum**, a slender arch
  without kerb or rail, crosses it; beyond, the **First Hall** and the broken **Great Gates** open on the
  **Dimrill Dale**, with steps down. (Our `dwarrowdelf` set piece is this Second Hall; "Dwarrowdelf" is Moria's own
  name.)
- Below the Gates are the **Deeps**: the mithril mines, where the Balrog woke. The **Endless Stair** climbs from the
  lowest dungeon to Durin's Tower on the summit of Zirakzigil (Celebdil).
- The dwarves kept roads, halls and stairs in order and the city was easily travelled when lit and peopled; it was
  dark and orc-haunted when the Fellowship crossed, and Gandalf found the way by memory and a feel for direction.
  Hence: a clear dwarven road network (the great road, avenues), with the maze in the side mines and older workings.

## Where things are
- Code: `lotr/src/main/java/com/porcupinestudios/lotrport/world/delve/`. Everything but `DelveFeature` and
  `DelveCommand` is plain Java with no Minecraft classes: the planner and builders can run (and be tested or previewed)
  without the game, given a ground height function.
- Data: `data/lotr_port/worldgen/configured_feature/moria.json` (type `lotr_port:delve`, the whole spec under
  `config.spec`), placed by `worldgen/placed_feature/moria.json` and `neoforge/biome_modifier/delves.json` (every
  `#lotr_port:middle_earth` biome, step `underground_structures`; chunks outside the plan's box return at once).
- Loot: `loot_table/chests/moria_hoard|moria_store|moria_looted.json`.
- Template rooms: `structure/delve/moria/**.nbt` (any namespace; folder is the spec's `templates`).
- Tests: `gametest/DelveTests` (route gate to gate over 3+ levels, the roads and waymarks lead the way, rooms stay under the mountain, the plan is the
  same twice, every palette block and loot table exists, the West-gate doors and the Dwarrowdelf's pillars build).
  The CI world check (`WorldCheck.moriaIsBuilt`) generates the real West-gate chunk and checks the doors stand in
  the doorway with the passage open behind. Screenshot script: `lotr/devscripts/moria.txt`.

## How a plan is made (`DelvePlanner`)
1. **Grid**: `cell`-block cells (48) over a band `half_width` (800) either side of the `axis` (gate to gate). The
   ground over each cell is sampled every `ground_step` (16) blocks from `MiddleEarthMap.heightAt` (a pure function
   of seed and map; ~0.6 s for Moria). A cell is **open** on a level if its lowest ground is at least `cover` (14)
   blocks above the level's tallest room. So upper levels only exist under the high core and nothing breaks the
   mountainside except where a set piece means to.
2. **Set pieces** take their cells first, in list order. `place`: `front` (gates: the doorway goes where the ground
   rises at least `rise` within `look` blocks, the lowest such spot near the data's x/z within `foot_search` and
   `row_search` rows; then cells inward until one is covered, `min_cells`..`max_cells`), `summit` (the Endless
   Stair: the cell with the highest ground within `search` cells), else `cover` (fits within `search` cells of its
   spot; `attach` {to, side} puts it beside another set piece). A piece also reserves the cells of every level its
   height (`height`) or depth (`below`) passes through.
3. **Maze nodes**: every other open cell. Candidate ways: corridors between neighbouring cells of a level (a set
   piece only on its `doors` sides; a gate only from its innermost cell), stairwells between the same cell on two
   levels (each with chance `stairs`), the Endless Stair's landings.
4. **Great road and side roads** (with `roads`; without it, the old hidden route): the great road runs from each set
   piece with a `route` number to the next (gates 0 and 6; other set pieces are avoided), found by a Dijkstra over
   (cell, heading) where a corridor costs 1 and a stair `stair_cost`, both stretched by up to the tier's `wiggle`,
   and every turn costs `turn_cost`, so it runs in long straight legs. Then side roads (see "Roads and waymarks").
   Then Kruskal over the rest (roads first), cells cut off dropped, `prune_passes` passes removing dead ends with
   chance `prune` (never on a road), some dead ends joined back as `loops`, and each node off the roads gets its way
   home (the first step of its fewest-steps way to a road).
5. **What each node becomes**: a stair landing if it has a stair; else a room with chance `room_chance`
   (`dead_end_rooms` for dead ends) of a kind from the level's `rooms` weights, else a junction. Rooms get a size and
   height from the kind, a jitter in their cell, a floor offset of up to `floor_jitter` (corridors climb with stairs).
6. **Pieces**, built in order: corridors (0), rooms/stairwells/templates (1), set pieces (2). Indexed per cell, so
   a chunk finds its few pieces at once. Every random choice while building is a hash of the world position, so it
   doesn't matter which chunk is generated first.

## Roads and waymarks (`roads`, 2026-12-02)
- **The great road** (`roads.great`): the route's corridors in style `style` (`great_road`: 9 wide, 9 high, a rib
  every 4 with lamps) or `hewn_style` on hewn levels; its junctions are as wide; its nodes keep their level's floor
  (no jitter) and get no random rooms. Every `halls.every` nodes (stairs and set pieces don't count) one becomes a
  hall of a kind from `halls.rooms`, centred in its cell so the road runs straight through. Floor arrows (`road_mark`
  chevrons, one every `marks` blocks) can point along it towards the East-gate; Moria has them off (`marks` 0).
- **Side roads** (`roads.side`, `dwarven_wide` on built levels): one from each set piece in `to` to the great road
  (the Endless Stair, the Great Cavern, the Mithril Deeps); with `avenues` [from, to], one along each level from the
  open cell nearest `from` of the way along the axis to the one nearest `to` (kept to that level), joined to the other
  roads by the shortest side road; then `count` spurs, spread evenly over all road nodes (each at least `spread`
  apart), each to a random cell of its level `length` cells away (avoiding the roads), ending in a room. Every side
  road's arrows (when `marks` > 0) point the fewest steps, along roads, to the great road.
- **Waymarks**: in every room, junction and stair landing off the roads, the doorway that leads to the nearest road
  carries a carved lintel (`waymark`: glowing dwarven brick or silver-trimmed brick), with chance `waymarks` (0.9:
  some are lost to ruin). Follow the lintels to a road and the roads (or a map fragment) to the great road. A landing
  whose way home is a stair has no lintel: take the stair.
- **Map fragments** (loot function `lotr_port:delve_map`, `DelveMap`, `DelveMapFunction`): a pool in each Moria chest
  loot table (`moria_store` 0.3, `moria_hoard` 0.5, `moria_looted` 0.2) turns a blank map into a locked vanilla map of
  the level the chest stands on (`DelvePlan.levelAt`), over the vanilla map square at `scale` (2: 512 blocks, 4 a
  pixel) holding it: great road red, halls and set pieces dark red, side roads and passages brown, rooms light
  brown, stairs black, on sand-coloured parchment torn to a ragged piece about `coverage` (0.7) across, between the
  chest and the square's middle. It tracks its holder, so it shows where they stand (on any level: the label names
  its level). Named "Map fragment of Moria" and "Level 7" etc. (language keys `item.lotr_port.delve_map.moria`,
  `item.lotr_port.delve_map.level.<level>`, with those as fallbacks). Nothing is given outside the delve or between
  levels. The first fragment after a server start may wait the ~2 s it takes to plan Moria if no Moria chunk has been
  generated since. GameTest `moriaMapFragmentsDrawTheRoad`.
- Upper levels' side passages are now `dwarven` (5 wide), so the hierarchy reads: great road 9, side roads 7,
  passages 5 (hewn deeps: roads 7, passages 5).
- Measured outside the game (seed 12345, `javac` of the delve and map code with three stand-in Minecraft classes):
  plan 1.9 s; great road 126 nodes, 4 turns in 115 corridors, 18 halls; 3 side roads to set pieces, 14 avenues, 60
  spurs; of 19,500 nodes 2,400 are on a road and half are within 15 steps of one (90% within 51).
  GameTest `moriaRoadsLeadTheWay` checks the great road runs the whole route and turns at most once in
  three corridors, every `to` set piece is on a road, and every node's waymarks lead to a road.
- Tuning: fewer spurs or no `avenues` = more maze; `waymarks` 0 = no lintels; `marks` > 0 = arrows; map fragments'
  chances in the chest loot tables.

## Geometry rules worth knowing
- Room interiors stay `margin` + 2 blocks inside their cell; corridors leave rooms through the middle of a side
  (the lane) and dog-leg along the cell boundary when two lanes differ. That keeps every corridor out of every other
  room. A set piece's doorways are the middle of each of its perimeter cells.
- Level spacing: Moria's upper levels are 24 apart (`level_1` y 74 at the West-gate .. `level_7` y 218), the seven
  deeps 18 apart (`deep_1` y 56 .. `deep_7` y -52). A level's tallest room + floor jitter + 2 must stay under the next
  level's floor - 1.
- Built rooms are fully walled, so caves, aquifers and carvers never leak in; hewn corridors and caverns only seal
  where they meet air, water or lava (`fillOpen`).

## Moria's set pieces
| id | kind | what |
|---|---|---|
| `west_gate` | `west_gate` | The Doors of Durin: ithildin doors (role `door` in palette `west_gate`) in a carved doorway at the foot of a built rock face that slopes back into the mountain, a landing, steps down if the ground falls; inside, broad half-block steps up to `level_2` and a pillared hall. |
| `east_gate` | `east_gate` | The Great Gates, broken; steps down towards Dimrill Dale; inside, the First Hall. |
| `guardroom_well` | `room` | The guardroom with the deep well (route stop 1). |
| `twenty_first_hall` | `great_hall` | The Twenty-first Hall of the North-end on `level_7` (route 2). |
| `mazarbul` | `room` | The Chamber of Mazarbul, Balin's tomb in calcite and quartz (route 3), beside the 21st Hall. |
| `dwarrowdelf` | `great_hall` | The great pillared hall on `level_2`: 7x7 pillars on plinths with flared capitals into a coffered roof 34 high, a clear aisle (route 4). |
| `bridge_of_khazad_dum` | `chasm_bridge` | At the Dwarrowdelf's east end: a chasm 120 blocks deep to lava, a slender railless arch (route 5). |
| `endless_stair` | `endless_stair` | A helix stair from `deep_7` through every level to Durin's Tower under the nearest summit, with a door out on the mountainside. Off the route. |
| `great_cavern`, `mithril_deeps` | `room` | Landmarks in the deeps: a vast natural cavern; mine workings rich in ore and mithril. |

## Tuning (all data, no Java)
- How ruined: `decay` (0..1). Each palette entry's `decay` (-1..1) ties its weight to it (1 = cracked blocks, only
  in ruin; -1 = lit lamps and gilding, only when intact). `ruin` numbers (rubble, rough walls, webs, broken pillars,
  collapsed dead ends) are multiplied by `decay`.
- How much maze: `maze.prune_passes` and each level's `prune` (fewer = denser), `loops` (more = more ways round),
  `stairs` (stairwells per cell), `room_chance`; how much guidance: `roads` (above).
- Room kinds (`rooms`): `size`, `height`, and optional parts: `shape` (`built`, `mine`, `cavern`), `pillars`, `band`,
  `tomb`, `well`, `forge`, `lamps`, `chandelier`, `palette`, `roughness`, `veins`; `variants` with `dressing`
  (role, count, at `wall` | `corner` | `floor` | `center` | `ceiling`).
- Styles (`styles`): corridor width (odd), height, rib spacing, `hewn`, roughness, lamp chance, palette.
- Palettes (`palettes`, may `extends` another): roles `wall`, `ceiling`, `floor`, `floor_alt`, `floor_trim`, `trim`,
  `carved`, `pillar`, `capital`, `chamfer`, `stairs`, `slab`, `rail`, `light`, `chandelier`, `chain`, `rough`,
  `rock`, `support`, `vein`, `rubble`, `rubble_top`, `web`, `tomb`, `tomb_top`, `water`, `lava`, `forge`, `anvil`,
  `door`, `chasm_wall`, `bridge`, `waymark` and `road_mark` (optional: without them no lintels or arrows), plus any
  dressing roles. Blocks are `ns:id[prop=value]`; properties a block doesn't
  have are ignored; `keep` places nothing. A chest or barrel entry may carry `loot`.
- Changes need a new world (or new chunks): the plan is per world seed and fixed while the server runs.

## Template rooms (.nbt) - for Aaron
Build a room in game, save it with a structure block, and drop the `.nbt` in
`data/lotr_port/structure/delve/moria/` (subfolders are fine). It joins the pool for levels whose `rooms` list
`template` (weight in each level's `rooms`).
- Size: at most 37 x 37 footprint (a cell less its margins) and no taller than the level's tallest room + 2 (12-14).
- The template's bottom layer is the floor; its outer layer is the walls (or structure void to keep the rock).
- Mark every doorway with a **jigsaw block** in the doorway's bottom middle, in the wall plane, its front facing out
  of the room, final state `minecraft:air` (the default). The room is used only where it can be turned so it has a
  doorway on every side a corridor arrives from; corridors run to the nearest doorway on each side.
- Doorways should be at least 5 wide and 6 high (corridor size) where the corridor meets them.
- Everything else (chests with loot tables, spawners later) is placed as saved.

## Commands and tools
- `/lotr_delve info lotr_port:moria`: the plan's summary (where each set piece went, node counts).
- `/lotr_delve goto lotr_port:moria <set piece>`: stand on a gate's landing facing its doors, or at the west end of a set piece.
- `/lotr_delve preview lotr_port:moria` (op 3): writes `delve_preview/moria/level_NN_<name>.png` (what each level
  builds at foot height, every 2nd block, over the ground) and `summary.txt`. Takes a few minutes; no world needed.

## Numbers measured (2026-11-25, seed 12345, outside the game)
Plan 1.1-1.4 s; ~49,500 candidate cells, ~20,000 kept, ~39,000 pieces; route ~130 nodes over many levels. Building
every chunk of the plan's box in plain Java (no world writes) took 2.1 ms a chunk on average with the earlier,
sparser maze. Not yet measured in game.

## Who lives there (Aaron 2026-11-25: orcs and trolls by depth, the Balrog very rare in the lowest mines, capped)
`data/lotr_port/delve_spawns/moria.json` (`DelveSpawns`, reloads with /reload; biome spawns stay on the surface).
Every `interval` (200) ticks per player inside a Moria piece, chance `chance` (0.35): up to `tries` spots 16-40
blocks away and 8 up or down, inside the delve, dark, on solid floor with a clear `space` [width, height]; the entry
is picked by weight among those whose `min_y`..`max_y` holds the floor, then rolls its own `chance`; `max_alive`
caps how many of that NPC are loaded in the world; no spawn while `cap` (10) of the table's NPCs are within
`radius` (40).
- Levels (y 64-260): Gundabad orcs, archers, wargs, a few uruks.
- Upper deeps (y 15-63): orcs, uruks and their archers, trolls.
- Lower deeps (below y 15): uruks, trolls, mountain trolls where there is room (3 x 6).
- The Balrog: y -64..-30 only (`deep_6`, `deep_7`), weight 1 of 37 there, its own chance 0.004, `max_alive` 1, room
  3 x 6 (caverns and mines; it can't fit the 5-high tunnels). About one attempt in 9000 in the lowest deeps, roughly
  a 0.3% chance per player-hour spent down there.
- `/lotr_delve spawn lotr_port:moria` forces one attempt near you. GameTest `moriaSpawnsByDepth`.
- The West-gate's doors open like any gate (Aaron 2026-11-25: no password).

## Goblin Town (2026-11-26, `GoblinPlanner`, `GoblinPieces`, `RiftShape`, `content/goblin/`)
Aaron: THE Goblin Town plus smaller generic ones; scrappy wooden scaffolding with new blocks that sit together in
hue and contrast; the Front Porch's floor should literally swing open (Create may drive it); decoy caves that look
exactly like the Front Porch but are safe; the deep falls into Gollum's watery cave; the back door.
- Three configured features, all layout `goblin`, all on the biome modifier `delves.json`:
  - `goblin_town`: THE town, one per world at `anchor` (52544, -4288).
  - `goblin_towns`: generic copies, smaller (`town.length` 70-110, half width 18-26, height 60-80, random axis,
    back door with chance 0.5, no throne or lake). `scatter`: one chance (`chance` 0.35) per `region` (2048) square,
    at a seeded spot `margin` (300) inside it, only if that spot's map biome is in `biomes` (Misty, Grey, Angmar
    mountains) and outside every `exclude` circle (THE town's 2600). `reach` (700): how far a copy can spread from its
    spot (chunks look that far for copies). Copies are planned when a chunk nears them and kept (512 regions).
  - `goblin_porches`: decoys, just the porch (`armed` false, `chute` false), region 768, chance 0.4, foothills too.
  Seed 12345 (measured outside the game): 27 generic towns and 188 decoys between x 44000-60000, z -30000-30000.
- **The cavern** (`town`, `RiftShape`): a tall rift along `axis`, `length` x 2 `half_width`, `height` high, its top
  `cover` under the lowest ground over it (at most `max_top`). Across, it is narrow at the bottom (a pool
  `pool_depth` deep), widest a little under the middle, a dome at the top; ends taper; walls are 3D noise
  (`roughness`). Water falls (`falls`) pour from the walls into the pool.
  **Shape along the length** (`town.shape`, issue #109, 2026-11-29: Aaron found the first town one uniform sideways
  eye with a sharp triangular roof): noise along the axis, features `wave` blocks apart, changes the cross-section as
  you go: `width` (chambers and pinches, times `half_width`), `lumps` (smaller swellings, per wall), `side` (each wall
  on its own, so one bulges while the other runs straight), `knee` (where it is widest, share of the height), `floor`
  (how open the bottom crevasse is), `roof` (the roof dips to this share of the height) and `round` (the vault: 1
  pointed, 2 round, 4 nearly flat). Upper levels end where the roof dips. `RiftShape.reach()` bounds every rift piece.
  Seen outside the game with a throwaway renderer (8 cross-sections + a plan view per seed), not yet in game.
- **Scaffolding**: `levels` (from 0.4 to 0.86 of the height, `gap` apart). Per level: platforms against both walls
  (`platforms`: spacing, length, depth; plank decks to the rock, rails of lashed posts, stilts of single fence posts
  or diagonal beams to the wall below, braziers and lanterns, junk, lean-to huts of planks and straw roofs), walkways
  along the walls between them (`walkway_*`), bridges across (`bridges`: per level, chance, share of rope bridges;
  they sag by up to half a block per few blocks), ladders between levels (plank column + ladder, a hatch), cages
  hung on chains. The Great Goblin's throne (`throne`) on a rock spire rising from the pool at `at` of the length,
  on `level`: deck, dais, the king's throne (see "The Great Goblin on his throne"), skulls, braziers, bridged to both walls.
- **The Front Porch** (`porch`): a small natural-looking cave, `depth` deep, in one of four **variants**
  (`variants`, issue #144, 2026-11-30: the old porch, one cave shape for every spot, stood out of a gentle slope as
  a square box with a plain trap floor). Each is meant for one kind of land, so some variant fits any spot:
  - `cliff` (ground rising `min_rise` 8 within `look`, level to the sides and in front): a tall narrow arched cave
    in the rock face, a level step before its mouth;
  - `hillside` (rising at least 2): a low, wide, rounded hollow at the head of a shallow gully (`run` 2 blocks a
    step, widening by `spread`) cut down into the slope;
  - `crest` (nothing rising behind, falling `min_fall` in front: a ridge or a peak's shoulder): a narrow cleft
    (`half_width`, wandering `wiggle`) cut down into the ridge to a low cave under it;
  - `sinkhole` (anything else, flat ground first: the last variant takes any ground): a round pit (`flat` bottom,
    then a block up a step) with the cave undercut in its back wall, the wall curving round the mouth.

  The planner measures the land at each spot and side and takes the first variant whose terms it meets (a cliff
  before a hillside before a crest; the best one in the search, the most rock behind breaking ties). The cave is
  `width` x `height`, its ceiling dropping toward the walls (`arch`); its floor is sunk until the land over the trap
  floor and the cave behind is `cover` thick, and the way in climbs from it until it meets the land, so it fits any
  ground. The porch is only ever carved: rock goes back only under the land's own surface (sealing caves the land
  has there), and where the land over the cave is too thin for a roof it is open to the sky. GameTest
  `frontPorchFitsEveryLand` builds the decoy spec on a made-up cliff, hillside, ridge and flat ground and checks each
  gets its variant, nothing stands more than a block above the land, and its mouth leads out under the sky and onto
  the porch floor; `goblinTownsAndDecoysAreScattered` logs how many of each the Misty Mountains get (2026-11-30, test
  seed: decoys 203 cliff, 37 sinkhole, 11 crest, 9 hillside; generic towns 13 cliff, 1 hillside).
  With `over_town` (issue #109, 2026-11-29: Aaron wants the fall
  to end in the town, as in the film; at seed 12345 the porch had been 640 blocks south of the town, its landing a
  cave with a tunnel to the cavern's end) it is first looked for on the mountainside over the cavern: trap floor
  centre `offset` blocks behind the wall at a town level at least `min_drop` under it, every `step` blocks along the
  cavern (`end_margin` from its ends), the chute all through rock; the landing cave then breaks into the cavern and
  a deck (`deck_length` x `deck_depth`) replaces that level's platforms in front of it, joined up by the
  scaffolding like the rest; of those spots, the one with the best variant (since the last fits any ground, THE town
  always gets its porch over it; only when the cavern leaves no room does it fall back to `near`/`search`).
  `goblinTownKeepsItsRules` checks THE porch is over the town, that one can walk from the landing to a plank deck
  within 28 blocks, and that every column of the chute is open from under the trap floor down to the straw (issues
  #142 and #145, 2026-11-30: the landing's roof sealed the chute's foot and the fall ended on rock, killing the
  player; under the chute the landing now has neither roof nor ledge). Test server seed (2026-11-30): a cliff porch
  (52578, 385, -4282), landing y 267. The
  heap's rim (`landing_rim`, outside the chute so nobody lands on it) is partly vanilla hay bales. Its floor from `floor_from` to
  `floor_to` in, `floor_half` either side, is **porch floor** (Dusty Cave Floor). THE town's lies over a chute
  (at least `min_drop` 16; 215 blocks at seed 12345) to the **landing**, a low cave on a town level below with a heap of Filthy Straw
  (`straw`; it takes all fall damage, so any drop is safe: vanilla hay only takes 80%, which would still kill from
  50 blocks up) and (when not over the town) a tunnel (`tunnel`: half-block steps, at most `max_slope`) into the town.
  Decoys are built by the same code at their own spot, rock under the floor sealed 6 deep; GameTest
  `goblinTownKeepsItsRules` builds a decoy at THE porch's spot and checks every block from the floor up is the same.
- **The trap** (`GoblinTraps`, numbers in `data/lotr_port/goblin_traps/settings.json`, reloads): a porch floor is
  armed when at least `min_drop` (4) blocks under it are open. Nothing on screen or in F3 tells a trap from a decoy
  (only digging or falling does): its one block state, `look` (dusty when crafted; stone, gravel, andesite, tuff or
  cobblestone), is the rock it passes for, and the porch lays it in the same mix as `porch_rock` round it, in a
  decoy too. Stand on an armed floor for `trigger_ticks`
  (100-240) and grit falls (`dust`) with creaks for the last `warn_ticks` (50); then it springs: every porch floor
  block joined to it (up to `max_blocks`) becomes a block display, the floor splits along its long axis and the
  two leaves swing down on their outer edges in `swing_steps` (6) steps of `step_ticks` (3), and the `ambush`
  (2-4 goblins, 0-2 goblin archers) waits within `ambush_radius` at the bottom. After `reset_ticks` (2400) with no
  player within a few blocks it swings shut and the floor is whole again. Open traps are saved
  (`lotr_port_goblin_traps`; a swing cut short by a restart carries on, and a trap waits while its chunks are
  unloaded). A **redstone signal** beside an armed floor
  springs it too: a lever, or Create (a contraption's redstone link or contact) can work one, and players can
  build their own over a pit (the block has a recipe). GameTests `goblinTrapSwingsOpenAndShuts`,
  `goblinTrapSpringsOnRedstone`, `goblinTrapSpringsUnderfoot`.
- **Gollum's lake** (`lake`): past the cavern's far end at the pool's level (the falls drop into the pool),
  reached by a flooded tunnel:
  a round cave `radius` 28, `height` 14, still water `water_depth` deep, an island (`island_radius`), shores, glow
  lichen. **The back door** (`back_door`): a passage `passage` long from the lake (or the cavern) up to a slope
  within `search` of `near` (zigzag stairs when too steep), a dark oak door in a frame, a ledge outside.
- **Who lives there** (`delve_spawns/goblin_town.json`, `goblin_towns.json`; `DelveSpawns` with zones): each piece
  has a zone (`town`, `throne`, `porch`, `landing`, `tunnels`, `gollum_lake`, `back_door`) and an entry spawns only
  in its `zone` (empty = anywhere in the delve). Goblin Town is lit, so its entries have `dark` false. Goblins and
  goblin archers (faction `lotr_port:goblins`, 2026-11-26, see `lotr/docs/delves-and-goblins.md`, Goblins) in the town, at the landing,
  in the tunnels and at the back door; **Gollum** only by his lake, in the dark, chance 0.2, one at a time. The
  **Great Goblin** isn't in the spawn tables: his throne seats him (below). GameTest `goblinSpawnsByZone`.
- **Blocks** (`converter/goblin_blocks.py` draws every texture from one palette of warm greyed browns, rope tan,
  rust and straw, so they sit together and against Middle-earth's stone; it also writes models, blockstates, loot,
  recipes): Goblin Planks (+ slab, stairs), Lashed Post (thin log lashed with rope, any axis), Goblin Scaffold (open
  frame you see through), Rope Bridge (half-height slats, top or bottom half, either axis), Rope Rail (a rope
  handrail that stops you like a fence; both have `half` and `slope` since issue #110, 2026-11-29: a block whose
  neighbour along its axis is half a block higher, beside it or one up, turns into a ramp up to it (`RopeSlope`, shaped
  on placement and neighbour updates, diagonal ones included), so a sagging bridge is flat, ramp, flat with no gaps and
  its rails stay 8 pixels over the deck; `BridgePiece` writes the same states; GameTest `ropeBridgesRampToTheirNeighbours`;
  screenshots `devscripts/rope_bridges.txt`), Goblin Cage, Goblin Brazier (light 15, burns what steps in), Filthy Straw (no fall
  damage), Dusty Cave Floor (the porch floor). Run `python goblin_blocks.py` in `converter/` after changing them.
- `/lotr_delve goto <delve> front_porch|landing|town|throne|lake|back_door` (scattered delves: the copy nearest the
  player); world check `WorldCheck.goblinTownIsBuilt` (the real porch chunk: porch floor over the chute, straw at
  the landing); screenshot script `lotr/devscripts/goblin_town.txt`.

### The Great Goblin on his throne (2026-12-02)
Aaron: "make him sit on his throne typically, rarely but occasionally getting up and walking around ... the right size
(pretty large) ... all animations smooth (getting in and out of his seat) ... walking paths for him on his throne
platform ... respawn if killed or if he dies after 5 minutes". A boss fight comes later (start/stop hooks to call).
- **The king**: NPC `great_goblin` on rig `goblin_king` (`converter/rig_models.py`, see `api/docs/rigs.md`: sitting), about 4.7
  blocks to the top of his head, hitbox 1.4 x 4.4, health 240, behaviour `throne`.
- **The throne** (`ThronePiece`): a dais at the deck's far end (a step row, then a floor a block up, `daisHalf`
  either side), a seat of slabs a row deep (`throne_seat`, now dark oak slabs) with log arm rests, a back of logs
  5-7 high crowned with skulls, braziers at the dais's front corners. The deck is cleared 9 high; no cage hangs over
  the court (`cageClear`); junk keeps off his walk. Plan doorways: `throne_seat` {x, y, z, facing} and
  `throne_walk_0..7` (a loop 3 in from the deck's edges, starting in front of the dais: `ThronePiece.walk`).
- **Seating** (`ThroneKings`, `data/lotr_port/throne_kings/great_goblin.json`: `delve`, `npc`, `respawn_ticks` 6000,
  `near` 96, `seat_forward` 0.85: he stands on the dais that far in front of the seat block's middle and sits back onto it): once a second, with a player within `near` of the seat and the throne's chunks
  (entities too) loaded, the king on record is looked for (or any `great_goblin` in the court, taken as king); none and
  never seated, or dead `respawn_ticks` ago, seats a new one, already sat down, persistent. Deaths come from the
  behaviour's `died`; saved data `lotr_port_throne_kings` (king's UUID, `died_at` game time) keeps the wait over a
  restart. Only looked at with a player within 3000 blocks of the delve's anchor (making the plan takes a while).
- **Behaviour** (`ThroneBehaviour`, numbers in the NPC type's `behaviour_data`): seated, one tick in
  `throne_rise_chance` (4000: every 3-4 minutes on average) he gets up, walks `throne_walk_min`..`throne_walk_max`
  points of the loop either way (speed `throne_walk_speed`, 0.5; a mob's walking pace goes with the square of its speed, so 0.15 left him rooted to the spot: CI 2026-12-02), pausing `throne_pause_min`..`throne_pause_max` ticks at
  each to look about, comes back to the front of the seat, turns to face out and sits back onto it, his feet staying where they stand. Something
  to fight gets him up and the usual fighting goals take over; then he goes back. His `Home` (seat, yaw, walk) is in
  his persistent data.
- `/lotr_throne seat` (seat the kings now, no wait), `walk` (seated kings within 64 get up for a walk), `info`.
- GameTests `GoblinKingTests` (rigged and big, the court has head room and open walks (`GoblinRules.checkThrone`),
  a king walks his loop and sits back down facing out, a dead king comes back after the respawn time and not before);
  screenshot script `devscripts/goblin_king.txt`.

### Galleries and the scaffolding rules (2026-12-01, issues #156, #157)
- Each level has one **gallery** per wall (`GoblinPlanner.Gallery`) in place of separate platforms and walkways: per
  row, a deck from the rail (`edge`) to the rock (`wall`, the nearest rock at deck, foot or head height), so it
  always meets the rock and never runs under it. Platforms set how deep it is (`walkway_width` between them); the
  rail turns at most `walkway_turn` blocks per row, so the walk winds round bulges.
- Bridges and ladders fit rails that step a block between rows (they used to need 5 to 7 straight rows, which small
  towns' rough walls seldom gave). Where no ladder fits, `widenFor` brings both rails out under the ladder, moving
  them only where nothing is built against them. Mending adds ladders and bridges until every part joins; what can't
  is dropped. Supports keep out of gallery walks, ladder ways, waterfalls (`FallPiece`, drawn after the decks
  through a notch by the wall), the landing's cave and the side tunnel.
- The landing over the town is only put where its deck fits; no hut stands by its mouth. A landing off in the rock
  (no `over_town` spot) gets a tunnel that comes out onto the nearest gallery (`entryTunnel`, doorway `entry`).
- Rules (`GoblinRules.checkScaffold`, GameTests `goblinTownScaffoldingKeepsItsRules`,
  `goblinTownsScaffoldingKeepsItsRules`): no deck under rock, every deck row reaches rock, every support cluster
  touches rock or stands on a deck, every gallery and the throne walkable from the landing. Checked offline on 45
  Goblin Town seeds, 24 towns over the town and 30 with the side tunnel.
- Rope rails join like fences (`RopeRailBlock.connected`: rails, ramps, lashed posts, fences, walls, sturdy faces);
  the feature marks them, stairs, walls and fences for post-processing so they join when the chunk ticks.
  A standing lashed post reaches a rope out to each rail tied on to it, low or high (`LashedPostBlock.roped`, models
  `lashed_post_rope_*`; issue #168: the rail's rope ended at its block's edge, short of the thin post); posts are
  marked for post-processing too.
- The trap floor counts as stood on when any corner of the player's feet is on it, and a step off of up to 30 ticks
  (onto the rock beside it, a jump) doesn't restart the count (`GoblinTraps.armedUnder`). Jade shows a floor of a
  rock look as that rock (`LotrJadePlugin`, `PorchFloorBlock.disguise`), and pick-block gives the rock.

## Not yet
- The Watcher in the Water.
- Windows and light shafts to the mountainside (the 21st Hall's east window), the Dimrill Stair waterfall.
- Goblin Town was seen only in the screenshot workflow's client (2026-11-26, `devscripts/goblin_town.txt`: the
  porch, the floor swinging open, the town from the throne and a low platform, Gollum's lake, the back door, a
  generic town and a decoy), not played. In those shots the blue past the far scaffolding was chunks the client
  hadn't drawn yet (the roof was 29 blocks under the lowest ground). Create's own blocks aren't used (no
  dependency): a contraption drives the trap through redstone. Goblins don't haul prisoners or work the scaffolding's lifts;
  nothing shuts the back door.
