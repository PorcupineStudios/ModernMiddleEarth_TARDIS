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
the Valley of Truth, a forest
belt by the Misted Mountains, the western range.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Shinovar, Stone Shamanism, Fauna of Roshar, Szeth, Misted Mountains, Wind and
Truth) and search summaries of Coppermind's Wind and Truth pages. No conflicts. Fixed for it: "stone is holy" became
"walking on stone is profane" (holy is used of gemstones); "no spren" is only Rysn's observation; the guessed
standing stones became boulders (canon: family boulders); sheep weighted up for the grazing country; Wind and Truth's
landscape (forest by the mountains, rolling grassy hills, timber homes, monasteries) noted for later.
- Second pass (claude/roshar-pass2-shin-farmsteads): Shin farmsteads (feature `shin_farmsteads`, `ShinFarmsteadFeature`, about 1 in 40 Shinovar chunks). Canon: the Shin revere those who make food (TWoK Interlude 6); they keep horses, chickens and pigs (TWoK Interlude 4) and sheep (RoW Interlude 7); and they hold stone holy and will not walk on it (Szeth's chapters; the wiki pins it to no one chapter). So the farmstead is all timber and earth: a dark-oak-framed farmhouse with spruce walls and a pitched roof on an earth footing, a 9x9 wheat field with a water furrow, a fenced pasture with three sheep, hay bales and an earth path to the door. The GameTest checks there is no stone in it. Layout and materials are our guesses. Still not built: villages, wagons and their draught beasts, the monasteries, the Valley of Truth. Shot: pass2_shin_farmstead.jpg.
- Second pass (claude/roshar-pass2-shin-monasteries): the ten Monasteries of Truth (feature `shin_monasteries`, `ShinMonasteryFeature`), one per Herald at fixed places along Shinovar's side of the Misted Mountains (`SHIN_MONASTERIES` in the export). Canon (Coppermind's monastery pages, via search summaries; Wind and Truth): ten monasteries, one per Herald, seats of Shin government where the Honorbearers keep the Honorblades; tall stone buildings made to be defended; a great hall whose stone floor carries a mural of its Herald; most have a town. Placed by canon where known: the Windrunners' in the north on the leeward slopes, the Dustbringers' and Skybreakers' in the east at the mountains' foot, the Elsecallers' in the south (in the city of Mokdown, so a bigger town). Per canon: the Dustbringers' by a pond (canon: on a hill, and the pond freezes over; ours is flat and unfrozen), slit windows and gem light in the walls; the Skybreakers' with a broken roof and fallen chimney; the Lightweavers' cut down into the ground, lit from above, no town. Ours (guesses): tuff walls with chiseled bands, battlements and a corner tower, sphere lamps set in the walls, pillars, a dais for the Honorblade, the Herald as a figure with raised arms in a ring on a calcite floor, in the order's gem colour; the way to the door and the towns are earth and timber (the Shin will not walk on stone; the stone of the holy place itself is canon). The Stonewards' place near Clearmount is not on our map yet, so its site is a guess. GameTest `shinMonasteriesHoldTheHonorblades`; shots: pass2_shin_monastery*.jpg (devscripts/shin_monastery_shots.txt). Still not built: the Valley of Truth, wagons, Mokdown as a real city.
