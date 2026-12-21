# Nature spren (biome refinement loop, pass 21, 2026-12-21)

Roshar's small spren drawn to the world itself, as glowing particles round the player (client only; no entities).

| Spren | Canon (Coppermind, paraphrased) | Here |
|---|---|---|
| Lifespren | tiny glowing green specks drifting round living plants, zigzagging up and falling | green motes over or beside any plant in tag `lifespren_plants` (Roshar's plants and every leaf block), day and night, bobbing and rising |
| Windspren | usually streams or ribbons of light riding the wind; can change shape; gather at a highstorm's front | pale rippling ribbons streaking along the wind under open sky once it blows 6 m/s or more, commoner the stronger it blows |
| Rainspren | glowing blue, candle-like, ankle-high, a single eye near the top; stand still in the rain, often in puddles | blue candles standing on open ground in rain |
| Riverspren | eel-like, common in bodies of water such as rivers and the Purelake (TWoK Interlude 1); can mimic faces and voices | pale translucent eels wriggling just at the surface of any water with open air above (pass 23) |

Warm steam (pass 23, not a spren): soft white puffs rise off the water in the Horneater biomes (tag `warm_water`), whose
crater lakes are warm (horneater.md).

Code: `spren/NatureSpren` (particle types, the pure `pick` rule), `client/NatureSprenFx` (sampling and drawing). Numbers:
`assets/stormlight_archive/spren/nature.json` (client resource pack, so `F3+T` reloads it). GameTest
natureSprenChooseTheirPlaces. Shots: devscripts/nature_spren_shots.txt, water_spren_shots.txt (riverspren show faint; steam not shot yet: needs a
warm pool's coordinates).

Highstorms (pass 22, claude/roshar-pass22-storm-spren): windspren crowd the front, from half a minute before it arrives until the wall has
passed, forty times as often and in any wind (flying west with the storm in still air); lifespren gather on the plants
for two minutes once the storm is over, three times as often (both canon, Coppermind). The client works out the
storm's timing from the front it already draws (client/HighstormSky). Not seen in a shot yet (needs a forced storm).

Not built yet: windspren's trail behind a storm; rainspren's melting look; riverspren mimicking faces; other nature spren (rotspren on wounds and rot, gloryspren, creationspren, painspren, fearspren) belong with combat and crafting.

## Luckspren (pass 26)
Canon (Coppermind, Mandra): luckspren are mandras seen in the Physical Realm. They bond creatures far lighter than
their size suggests (greatshells, chasmfiends, skyeels, larkins), and look like small blue arrowhead fish darting round
the creature the way it moves, vanishing like a puff of smoke. Ours: particles round every living member of the entity
tag `luckspren_hosts` (santhid, larkin, and the fauna branch's chasmfiend and skyeel as optional entries), within 40
blocks of the player, more for bigger bodies, carried along with the host's motion.

## Flamespren and puddles (pass 32)
- Flamespren (canon, Coppermind) are small figures of fire that dance in flames and keep changing shape. Ours are tiny
  flame figures (four poses, switching every few ticks) that dance just over any burning block in the block tag
  `flamespren_fires`: fire, campfires, candles and torches only while lit, and lava. Fires are small, so the client
  samples them separately, close to the player (`flamespren_samples_per_tick`, `flamespren_radius`, `flamespren_chance`
  in nature.json).
- Rainspren gather where water lies. On ground with water at or beside it, their chance is multiplied by
  `rainspren_puddle_boost` (4), and they can stand on the water too.
- GameTest natureSprenChooseTheirPlaces covers both. Shot: devscripts/flamespren_shots.txt.

## Windspren shapes (pass 33)
In canon, windspren show as ribbons of light but also take other forms, such as leaves and small people (Coppermind).
Ours: `windspren_leaf_share` (0.3) of them show as a pale leaf turning over as it tumbles along, and
`windspren_figure_share` (0.1) as a tiny figure with its arms flung out, skipping. The rest are ribbons. Each shape
has four frames. Not shot yet: it needs a strong wind in the devscript world.

## Lifespren in towns (pass 35)
Lifespren gather round wild growth. Where built blocks (block tag `town_blocks`: planks, bricks, stone bricks, slabs,
stairs, paths, crem and the like) lie under or beside a spot, their chance is multiplied by `town_lifespren_factor`
(0.25), so a town's planters draw fewer than the wild. This is our reading of canon, which shows lifespren with healthy
wild plants.
