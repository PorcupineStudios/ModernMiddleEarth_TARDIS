# Herdaz (first pass 2026-12-15)

Biome: `herdaz_crags` (its id is older than this pass; canon doesn't call Herdaz craggy). Before this pass it was bare
granite with a little stonegrass.

## Canon (paraphrased)
- A coastal land in north-eastern Roshar, mostly long narrow peninsulas into the warm Reshi Sea, with a little coast on
  the Steamwater Ocean and the Bay of Elibath; a fairly flat interior split by one great river, with short coastal
  rivers; two rivers mark the border with Jah Keved (Coppermind via search: Herdaz).
- Humid and temperate, greener than its neighbours though less than Shinovar; an agrarian land; lying north of
  Alethkar, in its lee, so the storms come a little gentler (Coppermind via search; Fandom: Herdaz).
- Herdazian food is mostly shellfood and flatbread (Coppermind via search). Yu-nerig, sea greatshells, come ashore at
  the peninsula tips to pupate (Coppermind via search: Yu-nerig).
- Once part of the Silver Kingdom of Rishir; the first target of Alethi wars; still fighting in Rhythm of War 1, when the Fused had decided to crush it.
- Lavis polyps are a cultivated grainbud, rock-like closed shells (Fandom: Rockbud).

## Guesses (not in canon)
- **Granite** ground (red-pink), granite boulders, moss on bare rock for the damp, thick stonegrass with a fresh green
  tint, a faintly green fog.
- **Feral lavis**: broad patches of lavis polyps from fields gone wild since the farms were abandoned under the Fused
  (canon has lavis only as a crop). Drawn as rounded tan knobs.
- Dense rockbuds and vinebuds (they grow all over Roshar).

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `lavis_polyp` | small block on rock, can be waterlogged | 3D model `Pebble_3b_Moss` from Asset Quest's Free Lowpoly Pond Kit (CC0), voxelized and recoloured by `tools/mesh_to_block.py` |

## Features
Granite boulders; rockbud fields, vinebuds, feral lavis patches, moss on granite.

## Not built yet
Peninsulas, beaches and rivers (the map decides them); (yu-nerig: built in pass 34 below); (shellfood: built in pass 36 below); (lavis farms in rows: built in a second pass below); (ruins: built in a second pass below)
and occupation camps (built in a second pass below).

## Canon review (2026-12-15)
Checked against the Fandom wiki (Herdaz, Rockbud, Lavis, Silver Kingdoms) and Coppermind snippets (Herdaz, Herdazian,
Yu-nerig). No outright conflict. One soft conflict, fixed: lavis is a crop, not a wild plant, so the wild clusters are
now feral fields from abandoned farms, in broad patches. "Crags" isn't canon (kept as an internal id). Coast,
rivers and yu-nerig noted for later.

- Second pass (claude/roshar-pass2-lavis-farms): lavis farms (`stormlight_archive:lavis_farm`). Canon: lavis is a labour-heavy grain grown in polyp fields that feed towns and armies (Hearthstone, TWoK 16). Each farm is 16-26 blocks east to west and 11-17 north to south: rows of lavis polyps on beds of dried crem (our stand-in for seed paste), bare rock furrows between, a few polyps already picked, and a low cobblestone breakwall along the stormward east side with gaps for carts. The rows run with the storm. About one chunk in 28 in Alethkar, Jah Keved and Herdaz. Sizes, the wall and the crem beds are guesses.
- Canon check (2026-12-16): Herdaz farms are a guess; Hearthstone in Alethkar is the canon lavis farm.
- Second pass (claude/roshar-pass2-herdaz-ruins): abandoned farmsteads (feature `herdaz_ruins`, `HerdazRuinFeature`, about 1 in 30 chunks). Canon: Herdaz was fought over for years, and the Fused had decided to crush it (RoW 1). That it is farming country is our guess, as is the rest, in keeping with the feral lavis: two or three roofless houses of polished granite with walls broken down to stumps and rubble fallen beside them. Moss, wild lavis and rockbuds grow inside, and a knee-high broken field wall runs off from them. Not built: the occupiers' camps, yu-nerig, the coasts. Shot: pass2_herdaz_ruin.jpg (the broken walls on the right and left).
- Second pass (claude/roshar-pass2-occupation-camps): occupiers' camps (feature `occupation_camps`, `OccupationCampFeature`, about 1 in 90 Herdaz chunks). Canon (Rhythm of War; Coppermind summaries via search): Herdaz held out against Odium's armies after Alethkar fell and the Fused set out to crush it (RoW 1); singer soldiers and Fused garrison what they hold (Hearthstone, in Alethkar, under Abiajan), and Herdazian refugees fled west into Alethkar. No canon describes a camp in Herdaz, so all of it is our guess, made square and orderly to differ from Hexi's low round nomad camps: a one-block ditch with a line of dark stakes inside it, open to the west; two rows of three grey canvas tents facing a lane with two cookfires; a red officers' pavilion on the east with banners on poles (no canon colour for singer armies: red echoes their eyes); a fenced pen with two chulls for the supply carts (singers using chulls is a guess); stacked barrels, hay and planks; a lookout pole with a platform. GameTest `occupationCampsHoldHerdaz`; shots: pass2_occupation_camp.jpg, pass2_occupation_camp_lane.jpg (devscripts/occupation_camp_shots.txt). Not built: Alethi/Herdazian refugee camps by Hearthstone, yu-nerig, the coasts. Canon check 2026-12-16: nothing contradicts canon; wording fixed (Hearthstone is in Alethkar; Herdaz's fall softened; red and chulls marked as guesses).

- Pass 34 (claude/roshar-pass34-yu-nerig): yu-nerig pupae (feature `yu_nerig_pupae`, `YuNerigPupaFeature`, about 1 in 2
  Herdaz chunks tried, kept only within 10 blocks of the sea). Canon (Coppermind, via search): yu-nerig are sea
  greatshells that come ashore at the tips of Herdaz's peninsulas to pupate.
  - Ours: a long low shell, 7-12 blocks long, lying on the shore with its length pointing at the sea. It is ringed in
    greatshell carapace and broken carapace, with crem on its back.
  - About a third have split along the back and stand hollow, the creature gone.
  - GameTest yuNerigPupateByTheSea checks it forms on a shore and never inland.
  - Shot (pass 35, devscripts/yu_nerig_shots.txt): a line of tries across the shore near (-11040, -15900). Only the
    spots by the sea took a shell.
- Pass 36 (claude/roshar-pass36-shellfood): shellfood beds (`shellfood_bed`). Canon (Coppermind) says Herdazian food
  is mostly shellfood; what the shellfish are and where they grow is ours.
  - A bed is a knot of small ridged fan shells on rock under shallow water. Beds grow on the shallow sea floor
    everywhere, and in Herdaz's own waters.
  - Breaking a bed gives 1-3 shellfood (silk touch keeps the bed). Shellfood is food 2, or 6 once cooked in a furnace,
    smoker or campfire.
  - The seas GameTest checks beds grow under water.

Pass 77 (2026-12-22): the boulder fields' granite boulders stood on granite ground and never showed in the true
portraits. The boulders are now grey andesite carried in by the storms, two to a chunk (`herdaz_field_boulders`;
our guess). Sheet (crags | boulder fields before | after): /mnt/project-files/stormlight/biomes/_herdaz_boulders.jpg.

Pass 80 (2026-12-22): the lavis terraces' packed-mud ground matched the red granite in the true portrait. Between the
lavis rows the soil is now dark, wet, worked mud (35%; ours). Sheet (crags | terraces before | after):
/mnt/project-files/stormlight/biomes/_herdaz_lavis.jpg.

## Broken fields (pass 101, 2026-12-22)
`herdaz_broken_fields` is Herdaz's third sub-biome. Canon: Herdaz is farm country, overrun by the Alethi and later by
the Fused (RoW 1). The look is ours. The farms are gone. Ruined steadings stand close together (`herdaz_ruins_thick`,
one chunk in 8), and feral lavis grows thick where the fields were (`lavis_clusters_wild`). Coarse soil covers 35% of
the ground. Portrait at (-12432, -496), added to devscripts/biome_portraits_7.txt:
/mnt/project-files/stormlight/regions/kr_biome_herdaz_broken_fields_s.jpg.

## Sub-biome: Herdaz moss crags (pass 136, 2026-12-22)
- Ours. Canon: Herdaz is rocky, crag-cut country; moss growing thick where storm water runs off the rock is our guess.
- `herdaz_moss_crags` (weight 16): granite moss in every chunk (`granite_moss_thick`, count 3), granite over 35% of
  the ground, no lavis farms or clusters. Portrait: regions/kr_biome_herdaz_moss_crags_s.jpg.
- The crags' and lavis terraces' portraits had moved out of their biomes; both moved and re-shot.

## Crestwort (pass 166, ours)
A storm-proof plant for the Herdaz boulder fields: a low foot with a rust-red comb of rounded scales stood on edge; before a storm the scales fold down over each other into a flat, hard pile. Patches of 40 tries, two a chunk (four crowded the fields). Block stormlight_archive:crestwort (RockPlantBlock), drawn texture, GameTest crestwortsCombTheHerdazGranite. Shots: /mnt/project-files/stormlight/regions/kr_crestwort_close_b.jpg, kr_crestwort_field_b.jpg

## Spearwort (pass 179, ours)
A storm-proof plant for the broken fields: a straight green stem with two low leaves, crowned by a pale pointed head of overlapping bracts; before a storm the bracts clamp into a hard point and the stem lies flat downwind. Patches of 40 tries, two a chunk. Block stormlight_archive:spearwort (RockPlantBlock), drawn texture, GameTest spearwortsStandInTheBrokenFields. Shots: /mnt/project-files/stormlight/regions/kr_spearwort_close_b.jpg, kr_spearwort_field_b.jpg
