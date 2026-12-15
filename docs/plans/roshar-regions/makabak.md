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
- Yeddaw's trenches and rockbud farms.
- Vines on lee walls.
- Sesemalex Dar's troughs.
- Truthberry smoke.
- Drop-dead trunks with more than two strands.

## Canon review (2026-12-15)
A separate agent checked this design against the Fandom wiki. It made three points:
- Map position: Tashikk is south and south-west of Azir, not west of it. Rather than move the map, the biome now stands
  for all the lowlands west and south-west of Azir.
- "Makabak plains" is not a canon name. It is now labelled as invented.
- Drop-deads grow in small loose patches. They now grow in clusters instead of as lone trees.
