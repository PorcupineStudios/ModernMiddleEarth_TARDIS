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

- Second pass (claude/roshar-pass2-shalebark-snails): snails on the shalebark. Canon (Shallan's sketches): snails and cremlings crawl over shalebark. `shalebark_snails` puts the snail shells only right beside a shalebark crust, in Kharbranth. Cremlings are creatures and still to do.
- Cremlings (claude/roshar-pass2-cremlings): the entity `cremling`, an ambient crustacean on vanilla endermite boxes in a reddish recolour of Pixel Perfection CE's endermite skin. It flees players and climbs walls, and spawns all over Roshar where crem falls (thickest by the Purelake, in the chasms and the jungles; none in Shinovar, on the ice or at sea).
- Skyeels (claude/roshar-pass2-skyeels): the entity `skyeel` on its own model (head and four segments swimming through the air, broad wing fins over the gas pouches, dorsal and tail fins). Canon (TWoK 1, 3): common on coasts, unafraid of people, they fly on gas pouches under the wings, dive on fish, crabs and rats, let the gas out and roll on their prey, then wiggle off to fill up again, with tiny blue arrow-like spren round them. Ours cruise 6-16 blocks above the ground, dive on the prey tag `skyeel_prey` (cremlings, fish, silverfish), then crawl deflated for `regas_ticks` (2 minutes, shortened from canon's hour or two) before rising, and trail blue luckspren specks. They spawn on the coast and island biomes. Numbers: `creature/skyeel.json`. Skin from Pixel Perfection CE's cod, shuffled and recoloured. Shot: pass2_small_creatures.jpg.
