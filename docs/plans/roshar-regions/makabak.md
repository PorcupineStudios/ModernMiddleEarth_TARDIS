# Makabak: Azir, Tashikk and Emul (refinement 2026-12-15)

Biomes: `azir_scrubland` (red Azish stone), `makabak_plains` (sandstone) and `emul_rocklands` (salmon redrock). Before
this pass all three had only Azish scrub. `makabak_plains` is an invented name: it stands for Tashikk, Yezier and Desh,
the lowlands west and south-west of Azir. (In canon, Tashikk lies south and south-west of Azir.)

## Canon (paraphrased)
- **Azir** is dry and warm, with broad plains and few rivers, warmer than Alethkar and cooler than Iri (Coppermind,
  via search). Truthberries are its fruit. The berries are harmless, but the smoke from their burnt stalks and leaves
  intoxicates (Fandom: Truthberries).
- **Tashikk**: in Edgedancer 1, Lift finds northern Tashikk overgrown with brown grass a foot or two high. It has
  drop-deads, tall twisty trees standing apart from one another in small patches. Their trunks look woven from vines,
  and their branches wind together and point up more than out (Fandom: Drop-dead, Tashikk).
- In Yeddaw, people live in trenches cut into the ground and farm rockbuds on the flat between them. Vines cover the
  lee faces of walls (Fandom: Yeddaw).
- **Emul**: Sesemalex Dar is built in great troughs on a stone plain. Lipped edges keep runoff out, and a drainage
  system of cracks carries stormwater away (The Way of Kings 55).

## What's built
- Makabak plains:
  - brushgrass swathes, the brown grass that Marat also has;
  - Azish scrub;
  - drop-deads in small loose clusters, 7 to 12 blocks tall, with a trunk of two strands winding up a two-by-two
    column and steep branches with small tufts of leaves (new `woven_tree` feature).
- Azir: patches of truthberry bushes added among the scrub.
- Emul: narrow drain cracks one or two blocks deep, wandering across the bare rock (new `drain_crack` feature). These
  are canon only for the city, so using them in the open country is a guess.

## Guesses
- Leaf and berry colours.
- Drain cracks in the wild.
- Which lands share the plains biome.

## Not built yet
- Yeddaw's trenches and rockbud farms: built in a second pass below.
- Sesemalex Dar's troughs: built in a second pass below.
- Truthberry smoke: built in a second pass below.
- Drop-dead trunks with more than two strands: built in a second pass below.

## Canon review (2026-12-15)
A separate agent checked this design against the Fandom wiki. It made three points:
- Map position: Tashikk is south and south-west of Azir, not west of it. Rather than move the map, the biome now stands
  for all the lowlands west and south-west of Azir.
- "Makabak plains" is not a canon name. It is now labelled as invented.
- Drop-deads grow in small loose patches. They now grow in clusters instead of as lone trees.

## Second pass (2026-12-15): lee vines and brittles
- **Canon.** In Yeddaw, vines coat the lee side of a wall and give way to brittles on the storm side (Edgedancer;
  Fandom: Yeddaw). Each brittle is a plant shaped like a flat stone, with stems creeping out from its sides toward the
  light (Edgedancer 11, through Fandom: Flora of Roshar).
- **New feature.** `stormlight_archive:faced_crust` (`world/FacedCrustFeature`) puts a multiface block on rock faces
  turned one way only. Now:
  - `lee_vines` cling to west faces in Azir, Tashikk and Emul;
  - `brittles` cling to east faces in Tashikk only, the one place canon names them.
- **Textures.** Recoloured from Pixel Perfection CE: vine for the lee vines, dead tube coral fan for the brittles.
- **Canon review.** A separate agent made two points:
  - Brittles are separate flat-stone plants, not a crust. Ours are a crust for now, and a truer small-plant model is
    still to do.
  - Brittles should be limited to Tashikk. That is done.

## Second pass (2026-12-15): brittles as plants
Following the canon review, brittles are no longer a crust. Each is now a small flat stone of a plant, adapted from
Asset Quest's CC0 `Pebble_2a` model (`MESH_BLOCKS`). They sit on the ground at the storm-side (east) foot of rock in
Tashikk. Tashikk's plains had almost no rock faces, so they now carry low, wind-worn sandstone outcrops (our
`storm_ridge` feature; vanilla boulders won't sit on sandstone). The vines and brittles grow on these. The stems that
creep out round a brittle's sides are not modelled yet.

Devscripts that lift the camera need `/gamemode spectator`, or the player falls before the shot.

- Second pass (claude/roshar-pass2-dropdead-strands): drop-dead trunks with more strands. A tree now gets two to four strands (`max_strands` in the feature JSON). Three or four wind round a three-by-three ring, and these old, thick trees grow a little taller with an extra branch per strand. Checked by the GameTests, with no picture yet.

- Second pass (claude/roshar-pass2-steen-azir-herbs): truthberry smoke. Truthberry bushes drop berries (harmless food, canon) and sometimes a sprig of stalk and leaves. Using a sprig on a lit campfire burns it into a cloud of smoke that makes anyone in it reel (nausea), after canon's intoxicating smoke. The size and length of the cloud are in plants.json.
- Second pass (claude/roshar-pass2-yeddaw): Yeddaw, the trench city (feature `yeddaw`, `YeddawFeature`, at the map label, world about -49395, 15584, in the Azir scrubland that covers Tashikk on our map; radius 150). Canon (Edgedancer 2, 4, 8, 11, 12, 15):
  - the city was cut into the ground by hired Shardblades;
  - its trenches of many widths interconnect like a maze in a rough spiral toward the Grand Indicium, a mound rising over the ground in the middle;
  - the city slopes down from the Indicium so storm water drains out;
  - homes are bored into the trench walls, painted bright colours in columns, one building from the next;
  - doors stand up steps against the runoff;
  - farms sit on the ground between the trenches, and vines grow on the lee side of walls.

  Ours: a spiral trench 4-8 wide, a plaza ring round the Indicium, and seven spokes, each starting and stopping at its own rings. It is worked out per column, so every chunk builds its own part. Floors are 7 deep at the middle and 10 at the edge, and the Indicium is a dome of Azish stone bricks. The trench walls are painted terracotta in colour columns, with windows and with doors bored in two blocks up and reached by sandstone steps. Canon says three or four steps, and on our 1-block scale two steps and a sill come close. Brittles sit on the storm (east) side of the wall tops. Canon check (2026-12-16): no conflicts. Following it, the Indicium is now a smooth mound of plain Azish stone rather than bricks (canon: a huge rounded mass of stone, Edgedancer 11-12), and the doors are higher. Lee vines hang on the west-facing walls, and rockbud rows grow on the flats. Not built: the Indicium's inside and the storm shelter under it (Edgedancer 15), the Tashi mural, the immigrant quarter's shanties on stilts. Shots: pass2_yeddaw_*.jpg.

- Second pass (claude/roshar-pass2-sesemalex-dar): Sesemalex Dar, Emul's trough city (feature `sesemalex_dar`, `SesemalexDarFeature`, at its map label, world about -50234, 18925, on the Azir-Emul border, so it is listed in both biomes; 288 blocks across). Canon (The Way of Kings 46, 54, 55; Fandom: Sesemalex Dar): Emul's capital and one of Roshar's oldest cities, which Au-nak believes is a Dawncity (only his belief: no Dawncity is confirmed, and canon gives the city no Oathgate; Makabakam's was at Azimir), built in giant troughs on a stone plain in a pattern that shields it from highstorms and is sacred to the Emuli; a lip on each trough's edge keeps the plain's runoff out and cracks drain the rest; the city is the prize of the long Emul-Tukar war. Our guesses: the pattern is a square glyph of straight troughs 13 wide and 10 deep on a 48-block grid crossed by two diagonals; a sunken plaza in the middle with a stepped dais of glyph redrock ringed by ten lanterns, a shrine to the sacred pattern; a cut-redrock kerb along every trough edge (the lip); a drain crack down each trough's middle with water at its bottom; flat-roofed cut-redrock houses set against the trough walls in rows with alleys between, roofs well below the plain so storms pass over; spruce log barricades with a three-wide gate across the troughs' outer ends, for the war. Different from Yeddaw on purpose: straight, wide and built-in rather than a winding, painted spiral cut into the walls. Shots: `devscripts/sesemalex_shots.txt`.

- Second pass (claude/roshar-pass2-yeddaw-gardens): Yeddaw's wall-top gardens and bridges. Canon (Edgedancer 8 and 11; Fandom: Yeddaw): the gardens are on the wall tops (8), bowl-like hollows in the stone with exits down different roads (11), and a few bridges between them cross the trenches, too few to go round the city by. Ours: where a wall top is wide enough (no trench within six blocks), a bowl nine blocks across and one or two deep, planted with truthberries, rockbuds, scrub and Eyes of Ishi (the plants are our guess); about a third of neighbouring garden pairs get a straight spruce-plank bridge across the trenches between them, level with the wall tops. The plan is worked out per column like the trenches, and once per chunk for speed (`YeddawFeature.Plan`). Shots: `devscripts/yeddaw_garden_shots.txt`. Still not built: stairs from the bowls down to the roads.
- Second pass (claude/roshar-pass2-azimir): Azimir, Azir's capital, as one city-scale feature (`azimir`, `AzimirFeature`, at its map label, world about -46899, 15232, 360 blocks across). Canon (WoR Interlude 9, Oathbringer; Fandom: Bronze Palace; Coppermind: Azimir, Grand Market; paraphrased): bigger than Kholinar and one of the safest cities; the Bronze Palace, the Prime's compound, all bronze by Soulcasting down to the trees in its gardens, a cluster of rounded, bulbous buildings often topped with spires, ringed completely by a wall; the Oathgate platform covered by a great bronze dome, the Grand Market, an indoor market whose control building is kept as a religious monument of some kind (later emptied and fortified against the Alethi); a people who love patterns. Built: the Grand Market as a bronze dome 60 across with four arched entrances and an oculus, its floor the Oathgate's inlaid ring, stalls on a grid under canopies of many colours, the control building in the middle with a spire; west of it across the main avenue the palace compound in a round crenellated wall with a gate toward the market: seven onion-shaped bronze bulbs (a big one in the middle) with spires, and ten bronze trees of copper grate; round them a grid of flat-roofed, pale plastered houses with parapets and a band of glazed patterned tile in one of six colours, some two storeys, doors toward the city's middle; paved avenues on the two axes. Guesses: copper standing in for bronze (waxed so it stays bright), the oculus, the control building's square shape and spire (canon's control buildings are round, with a curved wall and a keyhole), every size and the layout, the houses' look (canon says only that the city is dense). Not built: the market as a fort, the viziers' offices, the city's districts. Shots: `devscripts/azimir_shots.txt`. Test: `RegionTests.azimirKeepsItsOathgateUnderADome`.

## Rustcup (pass 84)
Emul's red rock country had the fewest plants of any Makabak land. Rustcup (ours; canon names no Emuli plants we could
use) is a squat cup of thick rust-red leaves splayed from one stubby base: it catches storm water in the cup and shuts
into a hard knot while the storm passes. Patches of it grow in all three Emul biomes (feature `rustcups`, appended last).
GameTest rustcupsGrowOnRedRock.

## Sub-biome: Makabak rockbud farmland (pass 112, 2026-12-22)
- Canon: round Yeddaw, the Tashikki farm rockbuds on the flat between the trenches (Fandom: Yeddaw). Walled rockbud
  fields out on the open plain are our guess.
- `makabak_rockbud_farmland` (weight 18): `rockbud_farms_makabak` (the lavis farm feature with rockbuds on crem beds
  inside low sandstone walls, about 1 chunk in 4, a quarter of the rows harvested), no drop-deads or scrub, coarse dirt
  over 30% of the ground. Portrait: regions/kr_biome_makabak_rockbud_farmland_s.jpg.

## Sub-biome: Emul war marches (pass 114, 2026-12-22)
- Canon: Emul and Tukar have fought for years over Sesemalex Dar; Tukar's armies follow the god-priest Tezim (TWoK 46,
  55). Army camps on the open plain, and Tukar's colours, are our guesses.
- `emul_war_marches` (weight 16 in Emul): Tukari war camps (`tukari_war_camps`, the Herdaz occupation camp layout with
  white tents, an orange officers' pavilion and orange banners, about 1 chunk in 14), scrub trampled away, coarse dirt
  over 25% of the ground. Portrait: regions/kr_biome_emul_war_marches_s.jpg.

## Fancomb (pass 165, ours)
A storm-proof plant for the Makabak ridge lanes: a squat knob with a stiff open fan of grey-green blades; before a storm the fan snaps shut and lies flat along the rock, pointing downwind. Patches of 40 tries, four a chunk. Block stormlight_archive:fancomb (RockPlantBlock), drawn texture, GameTest fancombsFanOnRidgeSandstone. Shots: /mnt/project-files/stormlight/regions/kr_fancomb_close_b.jpg, kr_fancomb_field_b.jpg

## Funnelwort (pass 175, ours)
A storm-proof plant for Emul's runoff flats: a low open funnel of broad grooved mustard-green leaves round a dark heart, running the storm water down to it; before a storm the leaves fold up round the heart into a hard cone. Patches of 40 tries, two a chunk. Block stormlight_archive:funnelwort (RockPlantBlock), drawn texture, GameTest funnelwortsDrinkTheRunoff. Shots: /mnt/project-files/stormlight/regions/kr_funnelwort_close_b.jpg, kr_funnelwort_field_b.jpg

## Azir sand flats (pass 192, fifth Azir sub-biome)
Ours: canon gives Azir a dry west where the storms are weaker, but not its open country. Wind-sorted sand over a third of the pale ground, no Azish scrub or boulders, truthberries and lee vines kept. Weight 14. Portrait: /mnt/project-files/stormlight/biomes/azir_sand_flats.jpg (spot checked in-game); Azir sibling portraits re-centred.
