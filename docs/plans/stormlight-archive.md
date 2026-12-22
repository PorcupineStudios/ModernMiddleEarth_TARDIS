# Stormlight Archive: roadmap and design (2026-12-04)

A sixth mod in this repo, `stormlight_archive/` (mod id `stormlight_archive`): Roshar from Brandon Sanderson's
Stormlight Archive. Depends only on `ringbearer_api`. Phase 1 is built; the rest is the plan.

Sources for the setting (all opened 2026-12-04): Coppermind's Roshar page (only Shinovar has soil; grass retracts;
crem builds up on the windward side), Tor.com's *The Ecology of The Way of Kings*, Reactor's *The Ecology of Roshar*
and *Everything We Know About Shadesmar* (Sanderson: empty space is compressed in the Cognitive Realm). Place
positions: jofwu/roshar-map's `locations.json` (MIT, The 17th Shard), read by the map generator, not committed.

## Decisions so far
- **The world loops.** A globe players can walk and sail round. Equidistant cylindrical map with its standard
  parallel at 28.8 S (the atlas's centre), so blocks are square at Roshar's latitudes. Terrain repeats every
  circumference; players crossing the seam are moved round (`WorldWrap`). Seam in open sea opposite Kholinar.
- **Poles.** Pack ice, then a walkable ice sheet. Over a pole, as on a real globe, you come out on the far side at
  x + W/2, heading away from the pole (Aaron 2026-12-20 chose this over a barrier, decided the day before). Built:
  `WorldWrap`, at `poles.flip_margin_pixels` (0.5) inside the map's edges. A cube-sphere world was raised as the other
  way and is not built.
- **Shadesmar is flat** (Aaron 2026-12-19; Sanderson: the Cognitive Realm is flat but distorted, you can walk from
  planet to planet). It doesn't wrap: one patch cut at its map x 0, in Roshar's far ocean. Past its four edges the
  Expanses (a band of the edge's land, no beads), then the dark obsidian plain between worlds, forever; Braize, Ashyn
  and other systems go on it later, in the same dimension. One mapping function crosses between the realms
  (`ShadesmarMap.toShadesmar`/`toRoshar`); everything uses it. Design notes: the Shadesmar notes doc
  (https://claude.ai/artifact/DuWUyCeK41hZFpUJDvpXy9).
- **Ground is stone, not soil.** Only Shinovar has soil. Elsewhere: bare biome rock, crem, and stonegrass. Design
  targets (field guide, not canon): bare stone never under 20% of a biome; stonegrass 0% (Kharbranth, Storm Barrens)
  to 50% (Marat), average 20%.
- **Stonegrass** is a tuft that grows from rock or crem, tinted by the biome's grass colour like vanilla grass (Aaron
  2026-12-08: one block for every biome, not a pinhole stone block per ground). It pulls in near movement through a
  client-only block state: `client/StonegrassMotion` stamps the tufts round the feet of living things near the camera
  (nearest 256) and sets `pull` 1 (down) on the client's own copy of the block, never sent to the server; after 2-4 s
  the tuft eases up through `pull` 2-8 back to 0, 0.12 s a step (Aaron: 4 states looked choppy). Each state is an ordinary baked model, so Sodium, Iris
  and shader packs draw it like any plant (chosen 2026-12-09 over a custom renderer for shader safety; cost: a section
  rebuild per change). Client config `stonegrass_motion` off keeps every tuft up. Checked headless with
  `devscripts/stonegrass_shots.txt`; not yet checked under a real shader pack.
- **Crem works like snow**: 1-8 layers and a full block. Highstorms lay it through the random tick vanilla uses for
  snow, more on east faces and in hollows, capped per column. Wet after a storm, dry a day later, banded terracotta
  after many storms. Walls and roofs collect it on their east side.
- **Shadesmar is a cartogram of attention**, not 1:1. Attention = cities (capitals more), rivers, coasts and shipping
  lanes, low for wilds, lowest for open sea and poles. Settled country ~1:1, Frostlands ~2.7x shrunk, far ocean ~8x,
  poles ~16x; about 23% as far round. Fixed at world generation (player colonies growing it would need chunk regen).
- **Shadesmar heights** are logarithmic above sea level (`hv` 24): +10 stays +8, +64 becomes +31, the tallest peaks
  +79. Shadesmar is a short dimension (-32 to 160). Bead depth under the beads follows the compressed height of the
  land above it (design, not canon).
- **Bead ripples** (client): a damped wave field (two-buffer wave equation, 128x128 round the camera), entities push
  dents and rims; heavy damping and quantised jitter so beads shuffle, not flow; beads drawn procedurally on a custom
  surface whose normals tilt with the ripple; far beads blend to their average colour.

## Phases
| Phase | What | Done when | Status |
|---|---|---|---|
| 1 | The world: map pipeline, Roshar and Shadesmar dimensions (world type removed 2026-12-08: always dimensions), the loop, stone ground, crem layers, rockbuds, beads, `/stormlight realm` | GameTests `WorldTests` (biomes registered, Kholinar at 0, 0, exact repeat and seam moves (Roshar), walking over the poles, Shadesmar flat with the plain between worlds past its edges, heights and places cross and come back, empty lands shrink more, real chunks in both dimensions, crem stacks, rockbuds need rock) | Built 2026-12-04 |
| 2 | Stonegrass tufts and their retraction renderer; crem deposition and drying; navigable rivers (built 2026-12-10: see Rivers below). (Shattered Plains chasms are built: see below) | A highstorm adds layers on east faces; tufts retract client-side with no block updates; rivers are still deep water at their reaches' levels (GameTest `riversAreStillDeepWater`) | Rivers built; rest planned |
| 3 | Highstorms: the storm wall from the east, Stormlight charging spheres, shelter, the Weeping | A storm crosses Roshar east to west and charges spheres left out | Slice 1 built 2026-12-10 (on the API's weather model, moved there from the LOTR port; GameTests `HighstormTests`; the wall as seen reworked 2026-12-10 after Aaron found it blurry: towering hard-edged cloud, blue lightning, works under shader packs and Distant Horizons); the Weeping and crem from storms to come; how it all should play: `docs/plans/highstorm-gameplay.md` |
| 4 | Flora and fauna from the field guide: rockbuds that close, vinebud, shalebark, markel and stumpweight trees, chulls, axehounds, cremlings, skyeels, whitespines, chasmfiends | Each biome spawns its field-guide creatures | Planned |
| 5 | Shadesmar travel: perpendicularities and Oathgates using the warp tables, bead ripples, ships on beads, spren cities | Crossing at Urithiru lands at Nohadon's Stairways; ripples cost under 0.2 ms at 200 entities | Planned |
| 6 | Spren and Surgebinding (pole crossing built early, 2026-12-20); links to the TARDIS through the API's providers; orders, Ideals and oaths: `docs/plans/radiant-ideals.md` | | Intelligent spren built 2026-12-22 (`roshar-spren.md`), and oaths for five orders; the rest later |

## Field guide
Biomes by country with block palettes and wildlife, and the ground-mix chart:
https://claude.ai/artifact/DjegpzawZ4PKkWmrhphFvn (claude.ai doc; its numbers are in
`stormlight_archive/tools/export_mod_data.py` `GROUND`). Map viewer with the Physical/Shadesmar toggle:
https://claude.ai/artifact/KCaeGLPLYU1HtL6XbUwrLh.

## Creatures (started 2026-12-05)
The chull is the first: rig, skin and sounds made by `tools/chull.py` (no third-party art), animated in
`client/ChullModel` (tripod walking gait, idle life, the head and eyestalks looking, a keyframed claw clack). No usable
chull or skyeel models were found online (only official minis and concept art), so creatures are built here. Next:
skyeels, axehounds, cremlings, chasmfiends.

### Chull growth (built 2026-12-05)
Aaron: six stages, molting, gemhearts worth more the bigger the chull; slow enough that farming them doesn't pay;
not every chull can grow old, with rare large outliers; early stages close together and each later one much longer;
some ways to speed it up a little, never fully. Built in `entity/ChullGrowth` from `growth` in `creature/chull.json`
(the table is `CHULL_GROWTH` in `tools/export_mod_data.py`; every number below is data):

| Stage | Height | Health | Armour | Growth to the next molt |
|---|---|---|---|---|
| 1 cremling | 0.35 | 6 | 1 | 12,000 ticks (half a day) |
| 2 juvenile | 0.8 | 14 | 3 | 1.5 days |
| 3 young | 1.3 | 26 | 5 | 4.5 days |
| 4 adult | 1.8 | 40 | 8 | 13.5 days |
| 5 great | 2.5 | 70 | 10 | 40.5 days |
| 6 elder | 3.2 | 110 | 12 | last stage |

- Each stage takes three times the last, about 60 in-game days of growth from larva to elder. Growth only happens
  while the chull is loaded (near a player).
- Speed: fed (a rockbud) in the last day, x1.5; crowded (6 more chulls within 12 blocks), x0.5; never above x2 however
  the bonuses stack (the cap leaves room for later ones).
- Potential: rolled at birth and hidden, the last stage it can reach: 70% adult, 25% great, 5% elder. Calves take a
  parent's potential 60% of the time. On the Shattered Plains the two biggest are 4x likelier.
- Wild spawns take a stage up to their potential: mostly young and adults; about 1 in 2,000 an elder (about 1 in 300 on
  the Shattered Plains).
- Molting: 10 seconds standing still, clacking and shedding grit; drops chull molt shells; then soft for a minute
  (armour -6). Breeding from adult up; a calf hatches at stage 1 (vanilla's baby flag is not used).
- Gemhearts on death: adults 35% a tiny gemheart, great chulls a tiny gemheart, elders a small gemheart. Chulls never
  carry bigger, however old (Aaron 2026-12-05: they go from very small to small, never medium); the big gemhearts are
  for greatshells such as chasmfiends.
- Over 2 blocks (great, elder) the chull uses the API rig and large navigation.
- GameTest `chullsMoltThroughStagesUpToTheirPotential`; film: `devscripts/growth_shots.txt`.

### Gemhearts and gem cutting (planned, Aaron 2026-12-05)
- A gemheart drops raw and uncut, its size set by the species and the creature's stage. In the books chasmfiend
  gemhearts are emeralds (greatshells use them to bear their own weight); the stone of other species is ours to pick,
  one or a few per species.
- Raw gemhearts can't be made into spheres by players. Cutting is a colonist job: a gem cutter at a lapidary workshop
  in a colony (Ring Realms, through data like LOTR's content) slowly cuts raw gemhearts into gems, losing some of the
  stone. Better tools or a more skilled cutter make it faster, within a hard cap per workshop, so how many cutters and
  workshops a colony can keep is the limit on gems, not how many creatures a player kills.
- Players sort and set cut gems into spheres (chips, marks, broams) themselves; a bigger heart gives far more.
- Against farms: the slow, capped chull growth above, crowding, chulls only carrying tiny and small hearts, and gems
  being used up (fabrials, Soulcasting) so they leave the economy.

### Soulcasting (planned, Aaron 2026-12-05)
Each gem is tied to one Essence, and Soulcasting turns a block into that Essence:

| Gem | Essence | In the mod |
|---|---|---|
| Sapphire | clear gas (air) | turns blocks to air |
| Smokestone | opaque gas (smoke, fog) | smoke or fog |
| Ruby | fire | fire |
| Diamond | quartz, glass, crystal | glass and quartz |
| Emerald | wood and plants (grain for food) | wood and food |
| Garnet | blood and most liquids | liquids |
| Zircon | oil and tallow | oil and tallow |
| Amethyst | metal | metal (costs far more) |
| Topaz | rock and stone | stone |
| Heliodor | meat and flesh | meat |

- At first players don't Soulcast themselves. They use a Soulcaster fabrial, which is rare and is found or earned,
  loaded with gems. The player picks a target block and the gem decides what it becomes.
- Each cast burns Stormlight from the gem, and big casts slowly crack or drain it, so gemhearts get used up (the
  economy sink).
- Limits: Stormlight per block, a small radius, valuable results (metal) costing far more than stone, recharging in
  highstorms, and an overused Soulcaster can fail or crack, so it can't run nonstop. Every number is data.
- Later: Elsecallers and Lightweavers Soulcast directly with their spren's help, as late-game Surgebinding.
- Colonies: a Soulcaster ardent makes food for the settlement, using up emeralds over time.

## Rivers (built, 2026-12-10)
Aaron 2026-12-09: rivers refined for travel and transport, with Create in the pack and its boats and ships usable,
then carved. So rivers are for boats first:
- **The network** (`tools/roshar_globe_gen.py`): D8 flow on the globe as before, but it routes round the Shattered
  Plains (with a margin, so the chasms and rim stay dry), every inland city adds flow so a river runs through it to
  the sea (24 cities; Varikev is too near the coast to need one), and a tributary ends exactly on its river's line so
  boats can turn into it. 70 rivers, about 409,000 blocks. Widths in blocks from the flow: 16 at the smallest, up to 96
  (about 88 at the widest mouths). `roshar_rivers.json` carries them to the mod; the map screen and the parchment draw
  them; Shadesmar's causeways follow them as before.
- **Reaches and weirs** (`world/RosharRivers`): water can't flow uphill in Minecraft and flowing water pushes boats, so
  each river is a chain of reaches of still water, each level end to end. From the mouth (sea level, or the level of
  the river it joins) the water stays level until the land beside it stands `max_cut` (24) above it; then a weir lifts
  it to `step_cut` (4) below the land, never above land further upstream (where a river crosses a ridge it cuts a gorge
  instead). Most cities are 2-3 weirs from the sea (Kholinar 3, Urithiru 6, Eila 7); 101 weirs in all. A weir is rock
  a block under the upper water across the river and 4 past each bank, the gorge below as much wider
  (Aaron: the fall is the river's full width; any narrower and the game's corner smoothing rounds its ends off), and the water falls
  over it into the reach below
  (`RiverSpillFeature` wakes it): a lock site for players, a portage otherwise.
- **The channel**: full depth (width x 0.2, 4 to 10 blocks) over all but the side ramps, a shore shelf a block above
  the water, valley sides rising about 2 out per 1 up to the land (at most 64 wide), levees where the land beside is
  lower. Aaron 2026-12-09: uniform slopes looked unnatural, so each bank's steepness (0.35-1.9x), profile (bowed out or
  in) and an occasional ledge wander along the river separately, the slope's foot wanders up to 7 blocks and the sides
  are lumpy; below a weir the valley floor eases down over 4 blocks per block of fall, a gorge below the fall.
  Numbers: `rivers` in `roshar_map.json` (`RIVERS` in the export).
- **Water above sea level**: Roshar's chunk generator gets its fluids from `RiverFluidPicker` (a mixin on
  `NoiseBasedChunkGenerator`, Roshar's noise settings only), so reaches fill as the land is made, like the sea, and lie
  still. `RiversTest` builds the rock as the game does round every weir, source, mouth and some banks and checks that
  no water stands against air except in the spillways.
- Not yet: rapids or locks built in, river biomes or plants along the banks, crem silting the channels after storms.

## Map screen (built, 2026-12-04)
The LOTR port's map, rebuilt for Roshar (`client/MapScreen`, `net/MapNet`): the shared map key M (the API's `client/MapKey`
and `MapProvider`: M opens Middle-earth's map in Middle-earth, Roshar's on Roshar, Shadesmar's in Shadesmar), T teleports operators and creative players to the cursor (`map_teleport_level`),
coordinates and biome under the map. Roshar's loops with the world (Shadesmar's stops at its edges), switches between Roshar and Shadesmar, and draws the
world's own Shattered Plains (`world/PlainsOverlay`). Checked headless with `devscripts/map_shots.txt`: the map opens,
zooms, shows the plains' chasms, T moved the player to the block under the cursor (`/stormlight where` agreed),
fullscreen and the Shadesmar view draw. The same run found and fixed a crash: the chasm pools used `minecraft:lake`,
which reaches two chunks out ("Requested chunk unavailable during world generation"); they are vanilla's contained
`waterlogged_vegetation_patch` now.

## Shattered Plains (built, 2026-12-04)
`world/ShatteredPlains`, seeded by the world seed, so every world shatters differently; all its numbers are in
`roshar_map.json` under `shattered_plains` (written by `tools/export_mod_data.py`).
- Cracks: spokes out from Narak, major chasms on a log-polar Voronoi (rings of cells that grow outward), minor chasms on
  a Cartesian Voronoi; a share of major cells stay whole as great plateaus. The cracks fade out at the rim.
- Each plateau has its own height (5 tiers of 3 blocks above the plain; was 9 of 5 before the 2026-12-08 rework) and kind (biome): rockbud fields, crem crust,
  shalebark, plain; the chasm floors are their own biome; Narak's core plateau is Stormseat.
- 3D shape (`world/RosharDensity`, the Roshar router's final density): walls with an overhanging lip, an undercut and
  a foot; strata bands that step the walls in and out; narrow chasms sway as slot canyons, with rock bridges; a share
  of plateaus are tilted slabs rising in steps; a few carry spires. Rock bridges span the slot canyons (see the
  2026-12-08 rework below).
- Features per biome (datapack JSON): rockbuds, crem drifts and spires, boulders, shalebark, moss, vines and lichen and
  pools in the chasms.
- Tests: `ShatteredPlainsTest` (JUnit, `:stormlight_archive:test`) checks shares, tiers, kinds, seed variety and
  overhangs, and writes top-down previews and a block patch to `build/plains-preview/`; the GameTest
  `shatteredPlainsAreChasmsBetweenPlateaus` checks a real generator's chasm depth and biomes.
- **Rework, 2026-12-08 (Aaron):** "slight overhangs are fine, but minimize if not eliminate any and all floating
  islands", and "chasms 30-45 blocks deep in most places, except the paths into them on the borders (like Kaladin
  climbing in from the war camps)".
  - Depth: every crack's floor is 32 below the plain and plateaus stand 0 to 12 above it (5 tiers of 3; tilted slabs
    rise at most 9 more), so a chasm is 32 to 44 deep from the plateau beside it (93% of floors 30 to 45 in the test;
    tilted prows and the noise make the rest).
  - Paths in: the rim fade is now the outer 0.97 to 1.05 of the radius, about 240 blocks, so the chasms keep their
    full depth almost to the edge and then their floors climb to the land round the plains, never more than a block up
    at a step; the chasms keep most of their width there (half-width x (0.4 + 0.6 x fade)) instead of pinching shut.
  - No floating rock. Three causes were found by flood-filling sampled windows (4,396 loose pieces in 180 windows
    before): rock bridges were 3D noise blobs, most never touching a wall; swaying slot canyons carried the far wall's
    rock across the middle, where it hung over a lower plateau; and strata, undercuts and crack junctions now and then
    cut a lump free. Bridges are now spans across slot canyons at a place along the crack (the same from both walls),
    their tops 4 to 14 below the plain so both ends sit in rock (`shape.bridges`); each wall keeps only its own rock as
    it sways; spire tips are less rough. What still comes loose (about 70 small pieces in 150 windows) is taken away
    by the density function `stormlight_archive:plains_support` (`world/PlainsSupport`, `LooseRock`): per 32-block
    tile it rebuilds the rock as the game interpolates it, floods from the ground through block faces over the tile
    and 16 blocks round, and clears what the flood never reached. Roshar's final density is
    `min(interpolated(roshar_density), plains_support)`. Tests: `FloatingRockTest` (JUnit, 0 loose blocks) and the
    GameTest `noRockFloatsOnTheShatteredPlains` (a real generator's rock round slot canyons).
