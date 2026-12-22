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

## Redesign (2026-12-17)
Rebuilt to Aaron's brief (too uniform, winding streets, varied docks with platforms, book-style houses, rounded from
every side, no ships), following `kharbranth-redesign.md`. Its section 6 has what was measured and the canon fixes.

## Not built yet
The city's crack, harbour and cliffs and the mountain that shelters it (built in a second pass below); skyeels and santhids; snails and
cremlings on shalebark.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Kharbranth, Shalebark, Skyeel, Santhid, Cremlings, Rockbud, Conclave, Shallan's
Sketchbook) and Coppermind snippets (Kharbranth, Frostlands). Conflicts, fixed: the mild storms belong to the sheltered
city, while the land round it is cold Frostlands with stunted growth, so the biome got colder, thinner grass, and
shalebark only in small pockets on boulders; bellblooms made rare. Skyeels, santhids and snails noted for later.

- Second pass (claude/roshar-pass2-shalebark-snails): snails on the shalebark. Snails and cremlings crawling over shalebark is our reading of Shallan's sketches (no chapter found; the wiki only lists snails among Roshar's animals), so treat it as a guess. `shalebark_snails` puts the snail shells only right beside a shalebark crust, in Kharbranth. Cremlings are creatures and still to do.
- Cremlings (claude/roshar-pass2-cremlings): the entity `cremling`, an ambient crustacean on vanilla endermite boxes in a reddish recolour of Pixel Perfection CE's endermite skin. It flees players and climbs walls, and spawns all over Roshar where crem falls, thickest by the Purelake, in the chasms and in the jungles. None spawn on the ice or at sea, and none in Shinovar, which is our guess: canon only says cremlings grow stranger toward the west (Edgedancer 4). Canon colour: translucent reddish (TWoK 27). Not built: their purple blood, red-clawed poisonous kinds (OB 18), eating them steamed (OB 68), the flying kinds near mountains (Edgedancer 4).
- Skyeels: a simple first version went on claude/roshar-pass2-skyeels and was taken out again in claude/roshar-pass2-unkalaki. The real skyeel, on an API rig, is the fauna thread's branch claude/roshar-fauna (`entity/fauna/Skyeel`, `tools/fauna.py`). Cremlings and lurgs should join its `skyeel_prey` tag when the branches merge.

- Second pass (claude/roshar-pass2-kharbranth): the City of Bells (feature `kharbranth`, `KharbranthFeature`). Canon (TWoK 3, 5, 7, 33; Oathbringer 58; paraphrased): a city on a natural harbour with free docks open to every ship, built up the sides of a wide, wedge-shaped crack in a steep slope that opens onto the sea; blocky daub houses, mostly painted red and orange, now and then blue or yellow; bells great and small everywhere; a mountain to the east takes the highstorms, and the city faces a little south, which spared it the Everstorm (OB 58); the Conclave at the top of the slope in the rock (TWoK 5); the Palanaeum beneath it, an upside-down pyramid cut into the rock with balcony walkways sloping down round its four walls, and lifts (TWoK 7, 33), entered through the Veil, a tall hall of rented balconies; hospitals paid for by its fees (TWoK 7); palace gardens of shalebark (chapter unverified). Ours (guesses): the map puts its label on an isle of the Kharbranth coast. The city faces the shore south of its label (canon), or failing that the nearest shore, snapped to a compass direction; the mountain closes round it on the east, north and west. The mountain is a massif of andesite with tuff bands and snow on its highest rock, built up from the flat land as a feature (the land itself stays flat). The crack is 140 wide at the mouth and closes 150 inland. Its floor rises in terraces curved back like seats round a stage, with a stair street up the middle. The terraces carry packed daub houses of terracotta, one to three storeys with flat roofs; two in five hang a bell under a beam over the door, and about one in twelve has an open belfry on its roof. A quay sits at the mouth, a road runs down to the water, and piers start from the real shore. The Conclave has a columned stone front in the cliff at the crack's narrow end, with a great hall behind it lit by sphere lamps and shalebark gardens on the terrace in front. Under the hall is the Palanaeum: a square pit narrowing downward, its walkway sloping down round the walls and stepping one band in each turn, shelves and lamps along the back, a rail at the lip, a lift's chain down the middle (the great hall, 18 high, is the Veil, with two rows of balconies cut into its side walls; no steel door yet). A hospital of pale stone stands on the lowest terrace beside the stair street. Checked by the GameTest `kharbranthRingsWithBells`. Shots: `devscripts/kharbranth_shots.txt` (needs `renderDistance:18`).
- Canon check (2026-12-16) fixes: the city now faces south (OB 58; it had faced west, straight into the Everstorm). The Palanaeum is now sloping balcony walkways, not flat ledges. A hospital is added (TWoK 7). Citations corrected. Still open: the Palanaeum's steel door. (The Veil's balconies were added afterwards; shots: `devscripts/kharbranth_veil_shots.txt`.)
- Rework (2026-12-16, Aaron: too uniform; streets should wind; the docks were all alike with no harbour platforms; houses were plain cubes; it was cut off at the sides; no boats). Canon used: the Ralinsa, the main road, switchbacks across the lait from the port to the Conclave (TWoK 29, 36), and there is also a direct route (TWoK 3). Now:
  - The crack's middle line wanders, and each side bulges and pinches on its own.
  - The Ralinsa zigzags up in switchbacks (a smoothed ramp with steps). A narrow direct stair meanders up the middle.
  - The terraces are uneven: each has its own depth and height, and their edges are wavy.
  - Houses are packed off a grid, four to six blocks a side, with a lane before every door. Five styles: plain block; stepped with roof terraces; balconies; arcaded porch; narrow tower with a loggia. Windows are glazed, open or shuttered; some houses have lintels or a stone plinth, and roofs carry odds and ends.
  - The harbour has a stone wharf with a ragged edge, bollards and cargo, and piers of mixed widths, lengths and kinds (on posts, T-head, L-head, stone mole). No boats.
  - The mountain has a lobed outline with foothills that swell into uneven ridges, so it rounds off from every side.

## Sub-biome: Kharbranth laits (pass 105, 2026-12-22)
- Canon: a lait is a place the rock shelters from the highstorms, where life grows thick; Kharbranth itself stands in
  one (TWoK 3). Smaller laits along the city's coast are our guess.
- `kharbranth_laits` (weight 20 in Kharbranth's cliffs): sheltered hollows cut into the andesite (the Frostlands'
  `lait_hollow` feature with Kharbranth rock), floors full of shalebark fans, bellblooms, rockbuds and stonegrass, a
  pool in some and a stone-brick hut in about half. Portrait: regions/kr_biome_kharbranth_laits_s.jpg.
