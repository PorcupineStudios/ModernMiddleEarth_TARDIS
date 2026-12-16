# Kharbranth (first pass 2026-12-15)

Biome: `kharbranth_cliffs`, the Frostlands coast round the City of Bells. Before this pass it was bare andesite.

## Canon (paraphrased)
- A city-state in the Frostlands, on a natural harbour of the Tarat Sea, built into a wide wedge-shaped crack in a
  steep slope, open to the ocean; blocky daub houses painted red, orange, sometimes blue or yellow; bells great and small
  everywhere (TWoK 3).
- The city is sheltered: a mountain behind it takes the storms, so people joke you need a bell to know a highstorm came
  (Oathbringer 58), while the open Frostlands round it are cold and storm-beaten, with stunted plants: small rockbuds
  that never fully open, short spiky grass in clumps in the lee of rocks (Coppermind via search: Frostlands, Kharbranth).
- The palace gardens grow shalebark of many kinds, kept clean by snails; shalebark comes in pinks, greens, blues,
  oranges, reds and yellows (TWoK 24, 37, 39). Skyeels hunt over the harbour; santhids are rare, lucky sights at sea
  (TWoK 3). Kharbranth has little land and buys almost everything (TWoK 3).

## Guesses (not in canon)
- Andesite ground and many boulders; thin stonegrass and a little crem; cold (temperature 0.15).
- **Shalebark pockets** on the lee faces of boulders, in the garden colours: wild cousins of the palace kinds, only where
  the rock gives shelter.
- **Bellbloom**: invented, pale lilac-white bell-shaped flowers in rare clumps on rock, named for the City of Bells.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `bellbloom` | plant on rock | Pixel Perfection CE `lily_of_the_valley`, recoloured |

## Features
Andesite boulders; shalebark on their sides; sparse rockbuds and vinebuds; rare bellblooms.

## Not built yet
The city's crack, harbour and cliffs (map and terrain); the mountain that shelters it; skyeels and santhids; snails and
cremlings on shalebark.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Kharbranth, Shalebark, Skyeel, Santhid, Cremlings, Rockbud, Conclave, Shallan's
Sketchbook) and Coppermind snippets (Kharbranth, Frostlands). Conflicts, fixed: the mild storms belong to the sheltered
city, while the land round it is cold Frostlands with stunted growth, so the biome got colder, thinner grass, and
shalebark only in small pockets on boulders; bellblooms made rare. Skyeels, santhids and snails noted for later.

- Second pass (claude/roshar-pass2-shalebark-snails): snails on the shalebark. Snails and cremlings crawling over shalebark is our reading of Shallan's sketches (no chapter found; the wiki only lists snails among Roshar's animals), so treat it as a guess. `shalebark_snails` puts the snail shells only right beside a shalebark crust, in Kharbranth. Cremlings are creatures and still to do.
- Cremlings (claude/roshar-pass2-cremlings): the entity `cremling`, an ambient crustacean on vanilla endermite boxes in a reddish recolour of Pixel Perfection CE's endermite skin. It flees players and climbs walls, and spawns all over Roshar where crem falls, thickest by the Purelake, in the chasms and in the jungles. None spawn on the ice or at sea, and none in Shinovar, which is our guess: canon only says cremlings grow stranger toward the west (Edgedancer 4). Canon colour: translucent reddish (TWoK 27). Not built: their purple blood, red-clawed poisonous kinds (OB 18), eating them steamed (OB 68), the flying kinds near mountains (Edgedancer 4).
- Skyeels: a simple first version went on claude/roshar-pass2-skyeels and was taken out again in claude/roshar-pass2-unkalaki. The real skyeel, on an API rig, is the fauna thread's branch claude/roshar-fauna (`entity/fauna/Skyeel`, `tools/fauna.py`). Cremlings and lurgs should join its `skyeel_prey` tag when the branches merge.
