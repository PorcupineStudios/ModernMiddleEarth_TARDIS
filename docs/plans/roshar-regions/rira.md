# Rira (first pass 2026-12-15)

Biome: `rira_woods`. Before this pass it was bare stone with stonegrass.

## Canon (paraphrased)
- A kingdom in warm north-western Roshar, once part of Iri; the Reshi Sea wraps its north, east and south, a large lake
  shared (and fished, and argued over) with Iri lies west, mountains rise in the north-east; farming, fishing and mining
  (Fandom: Rira; Coppermind via search).
- Evi Kholin, a Riran, regrets she will never see its sunken forests again (Oathbringer 66). Nothing describes them.
- Next door, Iri is warm enough for waist wraps (TWoK Interlude 5); the Reshi Sea is warm, with tropical islands.

## Guesses (not in canon)
- **Sunken groves**: our reading of "sunken forests": broad shallow flooded hollows, two blocks deep, mud floored,
  10-20 blocks across, with trees standing in the water and lily pads between. "Sunken" could mean something else.
- **Sinkwood**: invented tree, 7-11 blocks, pale water-stained grey-green trunk, wide crown trailing hanging leaves; in
  the groves and here and there on dry ground.
- Warm lush green look, teal water; sparse rockbuds, vinebuds.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `sinkwood_log` | log | Pixel Perfection CE `birch_log` and `birch_log_top`, recoloured, contrast lowered |
| `sinkwood_leaves` | leaves | Pixel Perfection CE `dark_oak_leaves`, recoloured |

## Features
Sunken groves (a waterlogged patch whose vegetation is the sinkwood); dry sinkwoods; lily pads; rockbuds, vinebuds.

## Not built yet
The sea coasts and the great lake, the north-eastern mountains (map and terrain); (mines: pass 66 below); Kurth; Babatharnam's
hinged trees that lie down for storms (TWoK 46), for that region.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Rira, Iri, Evi Kholin, Toh, Reshi Isles, Babatharnam) and Coppermind snippets. No
conflict: the sunken forests are never described, so the flooded groves are a fair guess, labelled as such. Coast,
lake, mountains and mines are map work for later; Tidereaders belong to Iri, not Rira.
- Squat sinkwood (claude/roshar-pass19-squat-trees, 2026-12-21; Aaron: no tall trees outside Shinovar, sturdy short wood). Sinkwood is now a `storm_tree`: a thick pale bole two or three high on a splay of prop roots, with low wide limbs ending in flat dark crowns that lean to the lee. It stands in the flooded hollows again (storm_tree may now start in shallow water). The hollows are 4 to 7 across so a tree at the edge stays in its chunks. The same pass lowered dendrolith (central highlands), lakefruit (Horneater pools) and scalespray, which grew 7 to 9 high. Shots: devscripts/squat_tree_shots.txt.

- Pass 66 (claude/roshar-pass66-rira-mines): mines (feature `rira_mines`, Bavland's `mine_head` type).
  - Canon (Fandom/Coppermind: Rira): the country farms, fishes and mines, with mountains in the north-east.
  - Ours: dark-oak mine heads, about 1 woods chunk in 14, round the centre of Rira's north-eastern land
    (-41800, -10400), radius 2400, fading out over 1400. Their spoil is cobbled deepslate, gravel, tuff and mud, with
    copper, gold and iron ore in it.
  - Shot kr_rira_mine_c.jpg (devscripts/rira_mines_shots.txt; the one placed by hand landed in a sunken grove).
  - The GameTest bigChullCrossesBouldersAndCrushesAHedge is flaky: it failed once and passed on the rerun.

- Pass 89 (2026-12-22): Rira's lavis fields, a second sub-biome (`rira_lavis_fields`). Canon says Rira farms; where the
  fields lie and how they look are ours. The flooded hollows are drained and no sinkwood stands on the dry ground. Lavis
  fields walled in cobble (`lavis_farms_rira`, at Alethkar's farmland density) sit on coarse soil. Pigs, gumfrem and rats
  live there, as on the other farm variants. Portrait at (-48496, -12984), added to devscripts/biome_portraits_7.txt:
  /mnt/project-files/stormlight/regions/kr_biome_rira_lavis_fields_s.jpg.

## Sub-biome: Rira ore hills (pass 113, 2026-12-22)
- Canon: Rira farms, fishes and mines, with mountains in the north-east (Fandom/Coppermind: Rira). Ore showing at the
  surface and the tors are our guesses.
- `rira_ore_hills` (weight 18): no sunken hollows, dry sinkwood or lilies; seams of tuff with copper and some iron ore
  breaking the ground (`rira_ore_seams`, placed on the solid-ground heightmap so plants don't block them), two tuff
  tors a chunk (`rira_tuff_tors`), tuff over 25% of the ground. Seams alone didn't show from above, so the tors were
  added. Portrait: regions/kr_biome_rira_ore_hills_s.jpg; close-up kr_rira_ore_close_s.jpg.

## Sub-biome: Rira mine country (pass 140, 2026-12-22)
- Canon: Rira farms, fishes and mines (Fandom/Coppermind: Rira). A belt of mine heads close together is ours.
- `rira_mine_country` (weight 16): mine heads in about one chunk in six (`rira_mines_often`, which drops the base
  mines' tie to the mining district near -41800, -10400 so the sub-biome has mines wherever it lies), gravel over
  30%, no flooded hollows or lilies. Portrait: regions/kr_biome_rira_mine_country_s.jpg (first try at one chunk in
  three crowded the ground).
- All four other Rira portraits (the parent's included) had moved out of their biomes; all moved and re-shot.

## Gritwort (pass 163, ours)
A storm-proof plant for Rira's mine country: a low grey-green cushion rooted in the gravel round the mines, flecked with caught grit, its leaves pulled down under the loose grit when a storm comes. Patches of 40 tries, four a chunk. Block stormlight_archive:gritwort (RockPlantBlock), drawn texture, GameTest gritwortsCushionTheMineGravel. Shots: /mnt/project-files/stormlight/regions/kr_gritwort_close_b.jpg, kr_gritwort_field_b.jpg
