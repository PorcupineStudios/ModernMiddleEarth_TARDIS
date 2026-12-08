# World generation: terrain, map, ranges, rivers and roads

_Part of the LOTR port's notes, moved here from `lotr/CLAUDE.md` on 2026-11-27 (its index says which file covers what). Add new notes here, not there._

## Terrain, map, ranges, rivers and roads (World generation, phase 3)
- `world/map/MiddleEarthMap` reads the generated map; `MapBiomeSource` (`lotr_port:middle_earth`) gives one biome
  per map pixel with wobbled borders; density function `lotr_port:map_terrain` gives ground height or hilliness,
  and the noise settings JSON shapes terrain from them. Tune heights in `converter/world.py` (or the JSON), not Java.
- Terrain shape (2026-11-04, from LOTR's LOTRChunkProvider): density = map height - y (4x steeper below it, LOTR's
  offset) + hilliness x (2 x 1.7's blended 3D noise, `old_blended_noise` xz factor 400; hilliness capped at 8 for
  the 3D part so mountains don't float islands) + hilliness x a 2D hill noise. Hilliness fades to 1/4 within 32
  blocks of a road (LOTR's roadNear). Stronger 3D noise broke `terrainIsSmoothAcrossBiomeBorders` (overhangs at rivers).
- Heights measured from LOTR (2026-11-05): the exporter's shot runner (`converter/.../ShotRunner.java`,
  `-Dlotrexport.shots=<script>`: `goto`, `wait`, `shot`, `survey`) generates LOTR's real terrain every 48 chunks over
  the whole map (~20 min) into `converter/export/terrain_survey.json`: per biome mean/std ground, and each LOTRMountains
  peak's ground. `world.py` uses the mean as the biome height (minus `SURVEY_OFFSET`) and std as hilliness, except in
  biomes holding a peak (their mean includes the mountain); peaks are cones up to the measured peak over LOTR's range
  (`map.json` `mountains`, `MiddleEarthMap.heightAt`). Mount Doom's crater and LOTR's generateMountainTerrain aren't ported.
- Ground rules (2026-11-05, `world.py` surface rule + `converter/grounds.py`): LOTR's podzol patches (35% podzol, 15%
  coarse "barren" dirt; moss in wet forests), rock and gravel breaking through above y 90, sandstone under sand, each
  biome's own patches (the 31 generateBiomeTerrain overrides as a table: Brown Lands coarse dirt, Harad dirt/sand,
  Gorgoroth soils...), marsh pools at sea level in the swamp-variant biomes (the Dead Marshes, #97: ground at 61,
  and water at y 61-62 everywhere but thin banks where the marsh noise is within `DEAD_MARSH_BANK` of zero, a
  maze), quagmire + mud disks where LOTR had quagmires (a head under quagmire suffocates and sees mud fog:
  `Hazards`, `client/QuagmireView`, behaviors.json `quagmire_feel`, #96). LOTR's thresholds are scaled by
  `NOISE_SCALE` for 1.18 noise. Biome grass/foliage/sky/fog colours are LOTR's.
  Underground: deepslate under y 0 (ores get deepslate targets), granite/diorite/andesite/tuff blobs, pointed
  dripstone hung from cave roofs in place of LOTR's stalactites.
- Mountains (2026-11-05): LOTR's generateMountainTerrain per biome (`grounds.MOUNTAINS`: snow block tops above snow
  height - rockDepth, the biome's stone above stone height; foothills none; Mordor's stone all Mordor rock), rock
  breaking through keeps rising above y 150 (LOTR's threshold keeps falling), 3D noise up to `MAX_3D` 20 and crags
  (vanilla's jagged noise) for hilliness over `JAGGED_FROM` 12. Peaks flatten hills by 1 + LOTR's height boost; Mount
  Doom has a flat crater floor and lava to y 198 (`CraterLavaFeature`, `MiddleEarthMap.lavaAt`). Peak biomes with
  1000+ surveyed columns (Misty Mountains) keep the survey.
- Roughness measured against LOTR (2026-11-05): GameTest `terrainRoughness` and the exporter's `rough X Z R` step log
  mean, spread, mean 4-block step and share of 45-degree steps over the same squares. Tuned: `HILL_2D` 2.5 (Shire
  spread 4.0 vs LOTR 4.8), `HILL_BIAS` 0.4 (the 4x-steeper ground below lifted means), crags `JAGGED` 2 and ridges
  `RIDGES` 1.2 over hilliness 10. Mountains now match LOTR's slopes (step ~3.8, 30% steep vs 3.1-3.7, 28-38%) and
  means, but their spread over 384 blocks is ~23 vs LOTR's 32-40 (wider ridges only shifted whole areas).
- Rivers (2026-11-14): `RIVERS` scale 1700 (about half as dense as LOTR-like 900), width 0.01324 (noise units: same
  width in blocks), banks 5 widths. `Rivers.carve`: only the channel (half a width) is cut to the bed; the banks come
  down to a block over sea level at a width, then up to the land (cutting the whole valley towards the bed flooded low
  ground 60-80 blocks wide). A mask that faded part of the network out squeezed banks into cliffs and was dropped
  (`mask_scale` still read, 0 = off).
- Shire downs (2026-11-14, Aaron: steep round hills that stay grassy): 30 blocks (moors 20, woodlands 18) on a
  112-block grid, steepest ~0.7 blocks per block (0.9 in "hills" patches), so steps are grass edges; no rock breaking
  through in biomes with downs (`ground_style`).
- Mountain ranges (2026-11-15, Aaron: overhangs and floating rock; then "gigantic mountain ranges with basically no
  passes ... change depending on seed ... huge variety", no needle spires): `map/Ranges`, set in `converter/world.py
  RANGES` -> map.json `ranges` (range biome -> height scale; Misty 1). The range biomes lose their noise hilliness
  (`variationAt` x (1 - range share): no 3D noise, so no overhangs) and get a seeded height field: depth in from the
  range's edge on the map (exact distance transform per 64-pixel tile), valley floors climbing with depth (the wall:
  no low passes; roads cross over the top), ridges in seeded 2600-block regions of four kinds (sawtooth aretes, spurs
  down the depth's slope, glacial U-valleys, giant summits), cliff bands on steep ground, summits eased under y 610.
  `MiddleEarthMap.setSeed` (ServerAboutToStartEvent) salts all its noise. Prototype: numpy + a voxel-space perspective
  renderer; `Ranges` reproduces it exactly. Misty Mountains: valleys ~200-300, ridges 400-600, lowest crossing of any
  6 km stretch y 340-490.
- Build limit (2026-11-15): Middle-earth goes up to y 640 (`world.py TOP_Y`; its own dimension type, also for the
  world preset's overworld). Worlds made before keep vanilla's 320, and their mountains get cut flat at the top.
- Cheap terrain (2026-11-15, Aaron: LOTR's fast travel needs fast chunk loading): the hills' noise only within a
  band of the ground (`range_choice` on (level - y) / (hilliness + 2), `world.py NOISE_BAND_*`, map_terrain value
  `band`); mixin `NoiseGeneratorMixin` cuts Middle-earth's noise height to the band's top per chunk and per column
  (`map/NoiseTop`, never under the sea) for filling, the noise chunk and ground scans; `MapBiomeSource` caches the
  last 16 quart columns per thread (biomes don't vary with height; a chunk asks all 44 sections). GameTests
  `NoiseBandTests`: the band covers the sampled noise for every hilliness (needs 8.4 above, 4 below), and 3000
  columns with the cuts match the full formula exactly. Benchmark (one runner, 512x512 squares, seed 12345):
  Shire 44 s before -> 31 s, the same as the world at y 320; Misty Mountains 84 s (y 320 flattens them: 57 s).
  The world check's leaf failure on seed 7866868388345729068 (Gondor woodlands, 64928 74 59930) predates the cuts.
- No floating terrain (2026-11-26, Aaron: floating islands in playtests; "stable through set rules rather than pure 3d
  randomization"): LOTR's blended noise is sampled at y 0 only (`flat_cache` round `old_blended_noise`, world.py), so
  hills are a 2D height offset and every column's density falls with y and crosses zero once (the 4x-steeper ground,
  the band and the interpolation all keep that). No overhangs either. Noodle caves only in deep rock (terrain density
  >= 1.5625, as cheese and spaghetti; noisecaves.py): near the ground they left thin crusts. Cave entrances and the
  ranges' carvers still open the ground. GameTest `terrainHasNoFloatingRock` (ground scans, caves off, round the
  roughness spots).
- Mountain ores, caves, Heart of the Mountain (2026-11-17, Aaron: mountains had lost ores and caves): LOTR's ores sit
  under y 48 and vanilla caves under 180, so the 640-high ranges were bare stone. Biome modifiers
  (`data/lotr_port/neoforge/biome_modifier/`, biome tag `lotr_port:middle_earth`) add `world/feature/MountainOresFeature`
  (the biome's own `ore/*` features re-run once per 112 blocks of ground over y 48, lifted into the rock keeping depth
  rank) and carvers `mountain_cave` (y 100-560) / `mountain_canyon`. `HeartOfTheMountainFeature`: one
  `heart_of_the_mountain` block (`content/HeartOfTheMountain`, hand-registered; its tags/lang are patched into the
  generated files by `generate.py write_tags` and `colonies.py UI_EN`) per mountain = per 640-block seeded cell whose
  highest sampled ground reaches 200, plus one per LOTR single peak (not volcanoes); jittered, 25-60% up from y 62.
  Issue #108 (coal piled at y 376): ores the biome placed above y 48 now spread through the rock instead of clamping
  onto the top skin, and ores under `thin_prefix` (coal) are kept with a chance falling from 1 at `thin_above` to
  `thin_keep` at `thin_full`. Numbers in the configured feature JSONs. Not checked in game (new chunks only).
- `Roads` registers each segment in every 256-block cell within `Roads.FLATTEN` (32): the terrain flattens hills by
  road distance, and a segment missing from a cell made it jump at the cell edge (straight 10+ block cliffs).
- Terrain preview (dev tool): `-Dlotr_port.terrainpreview=<x>,<z>,<size>` on a Middle-earth server writes
  `run/terrain_preview/` (relief.png, variants.png, overhangs.png, blocks.png: each column's top block in its map
  colour; enclosures.txt: each enclosure's top blocks and each lair's core as letters; stats.txt: water share,
  slopes, overhangs, columns
  with webs, what the ground is made of) and stops
  (`.save=true`: saves the world for a client, e.g. DevScript aerial shots; `-Dlotr_port.landmarks=true` logs
  `[landmark]` spots of the seed: plots, Eriador patches, a spider nest, the Enchanted River; DevScript `floor x z yaw
  pitch [up]` stands on the ground under any canopy, `noscreen` closes the race picker; first-person script
  `lotr/devscripts/biome_shots.txt`; don't set `chatVisibility` hidden in
  options.txt, it blocks the script's commands).
  Roads are 6-7 wide (`ROAD_HALF_WIDTH` 3.1, Aaron 2026-11-25; was 2.1, LOTR's were narrower); bridges
  `RoadFeature.BRIDGE_EXTRA` 1 wider each side so 6-7 blocks of deck lie between the fences.
- No world type (since 2026-12-08, `docs/plans/world-structure.md`): every world has the `lotr_port:middle_earth`
  dimension and a vanilla Overworld. Middle-earth is the default start world (API `world/Worlds`, registered in
  `shared/SharedApiHooks`): new players are placed at its spawn (`LotrWorldgen.findSpawn`, dry land near the map's
  centre, found once and saved) and bedless respawns go there. `/lotr travel` goes there and back.
  `LotrDimensions.isMiddleEarth` is a dimension check.
- Rivers and peaks (2026-11-16, Aaron: rivers too wide, green banks in Mordor, Erebor a round cone): small rivers
  narrowed (width 0.013, river biome only 0.7 widths out); `keep_biome` biomes (Mordor, deserts, wastes) keep their own
  ground instead of the river biome. Peaks use `map.json mountain_shape` (`MiddleEarthMap.MountainShape`: warped
  distance, concave flanks, ridged crests/gullies, hills flattened by only 0.25 x boost; volcanoes untouched).
  JAGGED 3, RIDGES 2 for steeper, less rounded mountains. Not yet checked in game.
- Rivers: `MiddleEarthMap.Rivers` (noise, cut into ground under `max_height`); roads: `map/Roads` +
  `world/feature/RoadFeature`. Road blocks are LOTR's per biome (2026-11-04, `converter/roads.py`, a table read from the
  decompiled LOTRRoadType and biome getRoadBlock/getBridgeBlock; 22 road types, weights = LOTR's random branches,
  repair = share of blocks laid on old roads), written into `roads.json` (`types`, `bridges`, `biomes`). Slabs where a
  road column is a block below the next (LOTR's exact slab rule not copied). Bridges are LOTR's LOTRRoadGenerator rules:
  the deck rises half a block per block of water depth under it (cap 5 above the water, slabs on half steps), so it
  arches over the deep middle; edge columns (a non-road block among 8 neighbours) are beam + fence with a beam below
  and a hanging fence brace; every 8th diagonal edge column is a pillar from the bed to 4 above the deck. Planks/slab/
  beam/fence per biome (oak, Mirkwood dark oak, Mordor charred). Trees and ores per biome are generated data (`converter/trees.py`,
  `world.py`); tree shapes are vanilla stand-ins for LOTR's hand-made ones.
- Broken road chains (issue #115, 2026-11-29, Nora): each road in `roads.json` is pieces from one control point to
  the next (each ends a block or two short of the next). Past Bree the export is missing two sections, both ending at
  (13760, 768) where the East Road's next piece starts: from the end of Bree's 63-block stub, and from the end of a
  21-point piece north of Bree. The map drew the road cut off, and worldgen laid it cut off. `converter/road_gaps.py`
  (run by `generate.py` after the waypoints; also standalone on `roads.json`) gives each loose start every loose end
  of the same road within 512 blocks, and runs a loose end far from any waypoint on into its own road ahead of it.
  The joins are Hermite curves along the pieces' headings, not LOTR's own curves; with today's data it adds exactly
  those two. GameTest `eastRoadRunsOnFromBree`. Not touched: the 63-block stubs out of Bree, Staddle, Combe and
  Archet (they end at a waypoint), and other loose ends, which are road ends at places. Waypoint dots on the roads:
  fixed earlier, in PR #127.
- The crash-site provider answers the overworld in a Middle-earth world (the wreck lands at the Shire spawn).
- CI "Middle-earth world" step makes a new Middle-earth world on a dedicated server (`WorldCheck`): spawn, crash
  site, one chunk in every biome on the map, road blocks on a road.

## Server pregeneration (2026-11-16, `world/Pregen`)
- `/lotr_pregen start <all|roads|waypoints|spawn|players> [radius]`, `pause|resume|cancel|status`, `speed <n>`,
  `follow on [radius]|off` (op level 3). Default radii (chunks): spawn 32, waypoints 12, roads 4, players 24. Queue is
  SavedData `lotr_port_pregen` (resumes after restart); a region ticket per chunk, FULL status, fewer at a time over
  35/45 mspt. Distant Horizons (3.3.3) is installed on the server too, so it sends LODs to clients.

## Coasts, sea cliffs, walls and canyons (2026-11-30)
- Beaches (worldgen audit: nine LOTR biomes were never placed; grass ran into the sea on every coast): LOTR put
  beaches by its `LOTRGenLayerBeach`, not on the map. `map/Coasts` (map.json `coasts`, written by
  `converter/edges.py`): a column whose map pixel is within `reach` (2) pixels of the sea (a bitset made at load) and
  whose smoothed ground is 8 under to 4 over sea level is its land's beach (`biomes`, else `default` beach; `none`:
  marshes, ranges, coast biomes); the hills' noise is calmed there (`flatten`), so the shore is a beach.
  `riverbanks`: Near Harad's desert rivers (small ones within 3 river widths, painted ones within 40 blocks) get
  `near_harad_riverbank`.
- Sea cliffs (Nora: "cliff-side coasts as a special generation, just occasionally and intentionally done well", with
  Ted Nasmith's Dol Amroth for the coast): `coasts.cliffs`. A world-seeded noise at 2.4 km picks about a sixth of the
  coast (GameTest: 9% of 1,165 shore points); there the land keeps its height to a shore line wandering at ~90 blocks
  and drops as a face ~1.5 blocks wide, top 12-28 over the sea broken by +-4; distances are blocks from the line by
  the smoothed height's slope (in height units an inlet made 8-block slopes). Rivers break through (coves). Biome: the
  land on top, `beach_gravel` at a dry foot, no beach on top. Sea stacks offshore (seeded per 40-block cell).
- Walls (`map/Walls`, map.json `walls`; Nora: "cliffs surrounding Rivendell", rivers between walls "in certain
  areas", the Argonath): where the four pixels the smoothing reads hold a kind's `low` and `high` biome, the ground
  steps at `cut` of the rise, lifted to the high biome's height (+ `rise`, at most `max_wall`) on the high side,
  the floor pulled down on the low side. Kinds: `bruinen_gorge`, `anduin_gorge` (the Anduin through the Emyn Muil,
  Sarn Gebir to the Argonath and past Rauros: rims + 18 for 25-30 block walls). GameTest `riversRunInGorges`. (A
  `rivendell` kind walled LOTR's lowland until Rivendell became a landmark, below.)
- Canyon rivers (map.json `rivers.canyons`): in rocky hill country (Emyn Muil, Ettenmoors, Trollshaws, the
  foothills...) a seeded half of the small rivers run between walls (~1.6 blocks wide at the water's edge), rims lifted
  10-24 and easing back over 3.5 river widths.
- Faces are dressed by `world/feature/CliffFaceFeature` (`lotr_port:cliff_face`, every Middle-earth biome, local
  modifications step, before structures and plants): only where `MiddleEarthMap.steepAt` says the slope is one of
  these (natural slopes stay): rock in 3-block bands from a palette by region (configured feature JSON: grey,
  warm tan/ochre for Belfalas and Gondor's coast, elven for Rivendell and Lindon, dark for the Emyn Muil...), green
  ledges, vines in temperate palettes, waterfalls at the kind's rate (a source set into the face, held on three
  sides), rocks in the surf under sea cliffs.
- Oases and clearings: `map/Patches` (map.json `patches`, seeded per world): Near Harad's oases (LOTR's oasis and
  oasis-lake layers) sink to a pool under sea level in a hollow; the Taurethrim clearings in the jungle calm its hills
  for the villages that roll only there (`village_tauredain` had no biome it could start in).
- `variantFactor` reads the four smoothed pixels instead of smoothing every variant biome's mask per column (with 151
  biomes with variants that was too slow); the same result while the map's `blur` is 0.
- Dev: `-Dlotr_port.landmarks=true` also logs a sea cliff, a beach, an oasis, a clearing, each wall and a canyon.

## Rivendell, a designed valley (2026-11-30, `map/Landmarks`; plan `docs/plans/rivendell.md`)
Nora: "rivendell should be a valley surrounded by mountains and waterfalls ... i want YOU to decide", then "cliff
ridges inside the valley so even if the whole valley cant be hidden it adds more hidden nooks and crannies".
- A **landmark** (map.json `landmarks`, written by `converter/landmarks.py`) is terrain shaped by hand: a spine (points
  every ~24 blocks, smoothed from 13 control points in map pixels, each with the floor's half-width and height);
  columns are placed by their nearest spine point (`s` along, side, `u` blocks past the floor's edge, a 64-block grid
  of segments for speed, a per-thread cache of the last column). `MiddleEarthMap.plainHeightAt` cuts the valley into
  the map's ground (`mapHeightAt`, used to plan it), `variationAt` calms the hills to none inside and back over 40
  blocks past the rim, `landIndexAt` gives its biomes, `steepAt` its faces, `variantAt` its floor's plants.
- LOTR's lowland (3.7 x 1.4 km, y 70) and the Bruinen's southern fork through it are painted `rivendell_hills` (region
  `imladris`, the last overlay, regions.py), so the fork is pine upland at ~135 cut by the Bruinen's gorges.
- The valley (after Lauterbrunnen, Tolkien's model): 4.2 km along the southern fork, from a 60-wide gorge at the
  joined Bruinen (LOTR's Bruinen path, kept, runs up its floor) to 240 wide round the house and a gorge again at the
  head. Cross-section: floor y 64-70 (+-1.2), scree 12 wide rising 9, a face 9 across (~7 high per block) up to the
  upland, its line wiggled +-10 into bays (seeded). Inner cliff bands (`wall.tiers`, seeded): ledges at 30-45% and
  62-78% of the wall's height up to 14 and 10 wide, along about half the valley. The Bruinen: 12 wide at sea level,
  south of the middle, meandering; it bends round the spurs' tips and cuts through where it must.
- The terrace (north wall, under LOTR's Rivendell spot): 270 long, a shelf 64 deep 28 over the floor between a lower
  face 7 and an upper 8 across; its stream crosses it and falls off its front in three strands. Paths (`paths`):
  ledges 3 wide where the face is at a leg's height (the faces widen 3.5x round them), three legs from the rim (135)
  to the shelf, two from the shelf to the floor; at a switchback a column goes to the leg whose middle is nearer.
- Inner ridges (`inner`, seeded; why: a space stops feeling enclosed at ~4x as wide as its walls are high, so the
  floor is broken into rooms 2-3x): interlocking spurs from alternate walls every 260-380 blocks, 38-62% across,
  crests 35-65% of the wall's height, sides 3 high per block; roches moutonnees (gentle upstream, sheer downstream)
  on the wide floor away from the stream; coves stepping the wall back 22-42 blocks, a fall at each one's back. None on
  the terrace, the paths, within 160 of the house or near the ends; cut back 6-14 from a road. Seed 12345: 7 spurs,
  3 knolls, 12 coves; 64 of 93 views 500 long along the floor at eye height blocked.
- Biomes: floor and scree `rivendell`, `imladris_autumn_woods` in 22% (noise); faces, ledges, terrace `rivendell`;
  the upland `rivendell_hills`. The floor's plants: `meadow` with `light_forest` groves in 30% (not the map's forest
  variants: it was a forest).
- Falls (`world/feature/LandmarkFallsFeature`, top layer step): off both rims every 130-220 blocks where the wall is
  40+ high, 1-3 wide, plus one per cove, the one onto the terrace and its three strands (seed 12345: 47 off the rims).
  Placed whole while the chunk generates: the lip found as a 4+ drop near the planned one, the face under it cut sheer
  (an alcove), the stream run back 8-16 blocks from a spring, falling water to a plunge pool; on a ledge the water
  runs across in a channel and falls again (up to four drops). Only natural ground is cut. Paths are paved by
  `LandmarkPathsFeature` (local modifications, before plants): high-elven paving, some mossy, stairs where it climbs,
  a parapet where the face drops 3+.
- GameTests `RivendellTests` (old lowland is upland; deep and sheer: 56/56 sections 45+ deep, 55 sheer; floor flat;
  terrace; paths unbroken; falls; ridges break the views; structures keep to the floor); the world check builds the
  Last Homely House's bridge, its stream and a fall in real chunks.
- Dev: a perspective render of a saved preview world helped tune it (scratch tool, not in the repo): the
  voxel-space method over each column's top block.

## Terrain rules without buildings (2026-11-30, plan `docs/plans/atmosphere-and-terrain.md`)
- Treeline (`map/Treeline`, map.json `treeline`, `converter/terrain_rules.py`): falls with latitude (z -90000: 72,
  -30000: 135, 0: 165, 40000: 185, 100000+: 205-215), wandering +-7. Every tree (`TemplateTreeFeature`) thins out over
  the 18 blocks under it, a stunted wind-bent spruce shrub grows for 14 over it (krummholz), nothing higher. Filter
  `lotr_port:treeline_band`: alpine flowers 0-45 over it, scree (gravel, andesite) 30-160 over it, on the ranges, the
  foothills and the high moors.
- Shapes on the seeded patches (`map/Patches`, a kind without a `biome` keeps the land's): `dome` lone hills on Rohan's
  plains (24 high, Edoras' kind), `mesa` mesas (28, three stepped cliffs) and buttes (34) in the Harad deserts, `pit`
  craters on Gorgoroth (10 deep) and Dagorlad (6), never under sea level + 2.
- The Emyn Muil's labyrinth (`map/Wilds` maze, map.json `wilds.maze`, `converter/wilds.py`): two seeded sets of winding
  cracks crossing everywhere in its biomes, about 60 blocks apart (`scale` 70), 12 wide, 18 deep, flat floors and
  sheer walls, cut into hills first raised by `lift` (14: the Emyn Muil stand only ~10 over the sea, and a crack stops
  at sea level + 3). Checked: 13% of the hills on a crack floor, all 12+ deep (scale 300 had given 1%, none deep).
- Land forms (`world/feature/LandFormFeature`): barrow mounds on the Barrow-downs (5-9 across, a standing stone on one
  in four), stone rings (Barrow-downs, Ettenmoors, the downs), cairns on hilltops across the open lands, fuming vents
  on Gorgoroth and in Udun (magma, which the client's steam sensor finds).
- GameTests `TerrainRuleTests` (the treeline falls northward; each shape rises or sinks as written and keeps the biome;
  the labyrinth's share and depth; the land forms are in their biomes), in batch `terrain_rules`: their map sampling
  stalls the server, and run before the thrown batch they made `npcsThrowSpears` fail (its entities never ticked).
