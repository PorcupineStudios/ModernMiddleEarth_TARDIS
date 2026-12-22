# Shinovar (first pass 2026-12-15)

Biome: `shinovar`. Map: Roshar's far west, behind the Misted Mountains (their biomes are a separate region).

## Canon (paraphrased)
- The Misted Mountains on its east break up the highstorms, so Shinovar is the only land on Roshar with soil
  (Fandom wiki, Shinovar).
- The land humans were given when they came to Roshar; the only place their home world's plants grew (Oathbringer
  115, the Stormfather).
- Grass that does not pull in and grows thick; plains dotted with branching, straight-trunked trees full of leaves that
  don't withdraw from the wind (TWoK Interlude I-4, Rysn).
- Earth's animals, strange to the rest of Roshar: horses (Shin thoroughbreds are prized), chickens, pigs, sheep; shorter,
  heavier horse-like beasts pull Shin wagons (TWoK I-4; Rhythm of War I-7 for sheep).
- Strawberries are a rare, expensive treat from Shinovar (TWoK 48).
- The Shin revere those who add (farmers, makers) and despise those who take away (TWoK I-6, I-4); walking on stone is
  profane (TWoK I-6; Szeth in the prologue). The Farmer leads them (Wind and Truth).
- A family keeps its own boulder; Szeth danced his forms round his family's as a boy (Wind and Truth).
- Forest near the mountains, then rolling grassy hills; the grass doesn't move; homes look flimsy beside eastern stone
  (Wind and Truth, Kaladin). Grazing country: Szeth's father trained shepherds, at Clearmount by the sea (Wind and Truth).
- Rysn sees no spren there (TWoK I-4); the Shin revere great spren of mountains and the like (Stone Shamanism).
- Open to the sea north and south, mountains east and west (Fandom wiki).

## Guesses (not in canon)
- **Trees**: Earth's oak and birch (vanilla trees), now and then a big branching oak; about a tree every chunk or two,
  so the plains stay open.
- **Wild strawberries**: a low plant on soil, four growth stages like a berry bush (no thorns); picking a ripe one
  gives strawberries, which also plant it. Patches in the meadows.
- **Family boulders**: a lone stone boulder now and then in the grass (canon has families keeping one; scattered in the
  wild until homesteads are built).
- **Sheep** spawn most, in flocks, for the grazing country.
- **Cows** for the "shorter, heavier horse-like" wagon beasts (the wiki only guesses cattle).
- Meadow grass, tall grass and plains flowers (vanilla).
- Highstorms are already almost nothing here (`shelter` 0.15, from earlier work).

## Blocks
| Block / item | Kind | Look from |
|---|---|---|
| `strawberry_plant` | plant, four ages | Pixel Perfection CE `sweet_berry_bush_stage0-3`, recoloured, drawn low |
| `strawberries` | food (2), plants it | Pixel Perfection CE `sweet_berries` (item), recoloured |

## Features
Boulders (local step); trees, meadow grass, tall grass, flowers, wild strawberries (vegetation). Horses,
chickens, pigs, sheep and cows spawn.

## Not built yet
Shin farmsteads and villages of timber (no stone roads or buildings: walking on stone is profane), pastures, wagons,
the Valley of Truth, (a forest
belt by the Misted Mountains: built in a second pass below), the western range.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Shinovar, Stone Shamanism, Fauna of Roshar, Szeth, Misted Mountains, Wind and
Truth) and search summaries of Coppermind's Wind and Truth pages. No conflicts. Fixed for it: "stone is holy" became
"walking on stone is profane" (holy is used of gemstones); "no spren" is only Rysn's observation; the guessed
standing stones became boulders (canon: family boulders); sheep weighted up for the grazing country; Wind and Truth's
landscape (forest by the mountains, rolling grassy hills, timber homes, monasteries) noted for later.
- Second pass (claude/roshar-pass2-shin-farmsteads): Shin farmsteads (feature `shin_farmsteads`, `ShinFarmsteadFeature`, about 1 in 40 Shinovar chunks). Canon: the Shin revere those who make food (TWoK Interlude 6); they keep horses, chickens and pigs (TWoK Interlude 4) and sheep (RoW Interlude 7); and they hold stone holy and will not walk on it (Szeth's chapters; the wiki pins it to no one chapter). So the farmstead is all timber and earth: a dark-oak-framed farmhouse with spruce walls and a pitched roof on an earth footing, a 9x9 wheat field with a water furrow, a fenced pasture with three sheep, hay bales and an earth path to the door. The GameTest checks there is no stone in it. Layout and materials are our guesses. Still not built: villages, wagons and their draught beasts, the monasteries, the Valley of Truth. Shot: pass2_shin_farmstead.jpg.
- Second pass (claude/roshar-pass2-shin-monasteries): the ten Monasteries of Truth (feature `shin_monasteries`, `ShinMonasteryFeature`), one per Herald at fixed places (`SHIN_MONASTERIES` in the export). Canon (Coppermind's monastery pages, via search summaries; Wind and Truth): ten monasteries, one per Herald, seats of Shin government and Stone Shamanism where the Honorbearers keep the Honorblades; tall stone buildings made to be defended; a great hall whose stone floor carries a mural of its Herald; most have a town or garrison. Stone holy places are canon, so they don't break the taboo on walking on stone; our approaches and towns are earth and timber. Places, by canon where known: the Windrunners' in the north on the leeward slopes south of Ayabiza; the Bondsmiths' in the northern highlands half a day east of Ayabiza, a natural rock formation (ours: the hall walled in rough tuff, no tower); the Lightweavers' in the west by the western mountains (not on our map yet: ours sits inland of the west coast), cut into a ravine with one skylight high above and only a few keepers' houses (ours: sunk in a cut, a glass skylight, no town); the Dustbringers' in the east at the Misted Mountains' foot, on a hill by a pond that freezes over (ours is flat and unfrozen), slit windows and gem light in the walls; the Skybreakers' in the east at the mountains' foot, its town on a ridge (ours flat; the broken roof and fallen chimney were not confirmed by the canon check); the Willshapers' in the south by the coast near Koring, a fortress and watchtower against raiders (ours: a tower twice as tall); the Stonewards' on a cliff in the south, nearest Clearmount (ours flat; its mural of Taln in chains, from Wind and Truth, is a later option); the Elsecallers' in the middle of Mokdown, on an island between two rivers (ours: a bigger town; "south" is our inference; the river island is not built). The Truthwatchers' and Edgedancers' places are guesses. Ours (guesses): tuff walls with chiseled bands, battlements and a corner tower, sphere lamps set in the walls, pillars, a dais for the Honorblade, the Herald as a figure with raised arms in a ring on a calcite floor, in the order's gem colour (all ten colours checked). GameTest `shinMonasteriesHoldTheHonorblades`; shots: pass2_shin_monastery*.jpg (devscripts/shin_monastery_shots.txt). Still not built: the Valley of Truth, wagons, Mokdown as a real city on its river island, Koring, Ayabiza, Clearmount. Canon check 2026-12-16 moved the Bondsmiths', Willshapers' and Lightweavers' sites.
- Second pass (claude/roshar-pass2-shin-forest): the forest belt at the Misted Mountains' foot (features `shin_forest`, 7 trees a chunk, and `shin_forest_ferns`), kept to Shinovar within 640 blocks west of `misted_foothills` by the placement `biome_to_west`, which gained `"east": true` to look east. Canon: Shinovar's trees are branched and straight-trunked and don't pull in their leaves (TWoK Interlude 4), and much of its life came with the refugees from Ashyn; forest by the mountains (Wind and Truth, per the earlier canon review) could not be confirmed by the canon check, so treat the belt as our guess. Ours: Earth's mountain trees, spruce mostly, with pine, some dark oak and oak, and ferns under them, a darker belt that ends sharply against the meadows (a fade would be better later). No GameTest: the placement asks the real biome source, which the test world doesn't have; checked by shots pass2_shin_forest.jpg and pass2_shin_forest_inside.jpg (devscripts/shin_forest_shots.txt).

- Pass 60 (claude/roshar-pass60-shin-pastures): pastures (feature `shin_pastures`, `ShinPastureFeature`, about 1 in 30
  Shinovar chunks).
  - Canon (TWoK I-4, RoW I-7): the Shin keep horses and sheep, heavier horse-like beasts pull their wagons, and they
    build nothing of stone.
  - Ours: a timber-fenced paddock 17-25 blocks across with a gate on the west, a log-rimmed trough and hay bales.
    Three to six horses, sheep and cows graze inside. Half the time a wagon (a plank bed on four log wheels, a barrel
    aboard) stands by the gate.
  - The pasture is skipped wherever water lies under any part of it.
  - GameTest shinPastureFencesItsHerd. Shot kr_shin_pasture_b.jpg (devscripts/shin_pasture_shots.txt).

## Sub-biome: Shin sheepwalk (pass 110, 2026-12-22)
- Canon: Shinovar is grazing country; Szeth's father trained shepherds (Wind and Truth). Strawberries are a rare Shin
  treat (TWoK 48). Downs grazed short with paddocks close together are our guess.
- `shinovar_sheepwalk` (weight 20): no trees or forest, the tall grass cropped away, pastures about 1 chunk in 8
  (`shin_pastures_downs`, against 1 in 30) and wild strawberries 1 in 3 (`wild_strawberries_thick`).
  Portrait: regions/kr_biome_shinovar_sheepwalk_s.jpg.

## Sub-biome: Shinovar farm vales (pass 143, 2026-12-22)
- Canon: the Shin honour farmers above all other work. Vales of farmstead after farmstead are ours.
- `shinovar_farm_vales` (weight 16): farmsteads in about one chunk in eight (`shin_farmsteads_often`, chance 8), the
  forest and its ferns gone, a few lone Shin trees kept. Portrait: regions/kr_biome_shinovar_farm_vales_s.jpg.
- All four other Shinovar portraits (the parent's included) had moved out of their biomes; all moved and re-shot.
