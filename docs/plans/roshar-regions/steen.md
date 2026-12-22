# Steen (first pass 2026-12-15)

Biome: `steen_coast` (pale diorite, stonegrass).

## Canon (paraphrased)
- Steen is a small kingdom at the tip of a peninsula in south-west Roshar. Liafor is its only land neighbour, and the
  Aimian Sea and the Southern Depths surround it on three sides. Sources: Fandom: Steen; Coppermind, through search.
- It is probably ruled by merchant lords (Coppermind).
- The Everstorm reached Steen early, faster and more violent than expected (Edgedancer 14).
- Its land is not described anywhere.
- **Canon plants used here** (Coppermind, through search):
  - Longroot is a long tuber with sticky sap that grows in rock cracks where stormwater collects. It is cheap, bland and
    goes in stews.
  - Breachtree cotton is spun into scratchy cloth for coats and robes. It is grown as a crop in Jah Keved.
  - Fourleaf sap is an antiseptic and scares rotspren away.
  - Winterwort, crushed into oil, is a surgeon's sedative.

## Guesses
- Highstorms are mild here. Roshar's highstorms weaken toward the west, and Steen lies in the lee of almost the whole
  continent. This does not apply to the Everstorm, which is violent here as everywhere.
- A pale chalky coast of diorite.
- Small stormwater cracks, one per chunk, filled with water and longroot.
- Scattered breachtree groves with pale, cotton-flecked foliage.
- Patches of fourleaf and winterwort, which make this a land of herbs.
- A mild, cool sea look.

## Not built yet
- Steen's harbours: built in a second pass below. Merchant towns: built in pass 59 below.
- Breachtree cotton as an item: built in a second pass below.
- The herbs' uses as medicines: built in a second pass below.

## Canon review (2026-12-15)
A separate agent checked this design against the Fandom wiki and Coppermind snippets. It found no conflicts, and it
added the Everstorm caveat noted above. One look fix came from the screenshots rather than the review: the first
version had too many pools and too dense groves, which read as snowy ponds, so both were thinned.

- Second pass (claude/roshar-pass2-herbs): breachtree cotton. Breaking or decaying breachtree leaves sometimes gives cotton (one in ten when not using shears), and four make a block of white wool (canon: spun into scratchy cloth). The texture is Pixel Perfection CE string, recoloured.

- Second pass (claude/roshar-pass2-steen-azir-herbs): the herbs' uses. Fourleaf sometimes drops sap, an antiseptic that clears poison like knobweed sap. Winterwort sometimes drops oil, a sedative that slows you and helps you heal. Numbers are in `stormlight/plants.json`.

- Second pass (claude/roshar-pass2-steen-harbours): merchant harbours (feature `steen_harbours`, rarity 25 on steen_coast). Canon says only that Steen is a small country between Liafor and the Aimian Sea that saw the Everstorm (Edgedancer 14), so the harbours are a guess: a three-wide spruce pier on breachtree posts running out to sea from the nearest shore, railed, with barrels waiting on it and a lantern at the end, and two or three warehouses of pale polished diorite inland with flat roofs and doors to the sea. The pier is shortened when the shore is far from the chunk centre so the feature never writes outside its chunks. Shots: `devscripts/steen_harbour_shots.txt`.

- Pass 59 (claude/roshar-pass59-steen-towns): merchant towns (feature `steen_towns`, the Alethi town plan, about 1 in
  70 Steen chunks).
  - Canon: Steen is probably ruled by merchant lords (Coppermind).
  - Ours: pale polished-diorite houses with breachtree-log corners, spruce wedge roofs and doors. The breakwall is low
    (2, lee 1), since storms are mild this far west. Few houses stand empty or ruined.
  - Shot kr_steen_town_a.jpg (devscripts/steen_town_shots.txt places one by hand).

Pass 71 (2026-12-22): the Steen coast and its breachtree woods looked alike in the portraits. The coast's own breachtrees
are thinned to a lone tree where the noise peaks (`breachtree_scattered`), so the coast reads as open downs. The woods'
floor is dark with shed husks and rotted cotton (rooted dirt, our guess). The old coast portrait stood on the woods'
edge, so it now sits at (-64346, 15927).

## Sub-biome: Steen longroot flats (pass 106, 2026-12-22)
- Canon: longroot grows in rock cracks where stormwater collects (TWoK 37). A stretch of chalk cut by many such cracks
  is our guess.
- `steen_longroot_flats` (weight 18 in the Steen coast): stormwater cracks three per chunk instead of one, each with
  longroot, no breachtrees, thicker fourleaf, and dark mud where the water soaks in (ground patch, 20%). Seven per chunk
  read as a snowy marsh, so it was thinned. Portrait: regions/kr_biome_steen_longroot_flats_s.jpg.

## Sub-biome: Steen town country (pass 139, 2026-12-22)
- Ours. Canon: Steen lies beside Shinovar on the far western coast, where the storms are weakest; open land thick with
  towns is our guess for what that allows.
- `steen_town_country` (weight 16): towns five times as often (`steen_towns_often`, chance 14), no breachtrees,
  trodden dirt paths over 12% of the ground. Portrait: regions/kr_biome_steen_town_country_s.jpg.
- The breachtree woods', winterwort downs' and longroot flats' portraits had moved out of their biomes; all moved
  and re-shot.

## Foldbell (pass 164, ours)
A storm-proof plant for Steen's town country: a short stem bowed under one hanging bell of soft pink petals; before a storm the petals fold up round the stem into a hard pale husk. Patches of 40 tries, four a chunk. Block stormlight_archive:foldbell (RockPlantBlock), drawn texture, GameTest foldbellsNodOnSteenRock. Shots: /mnt/project-files/stormlight/regions/kr_foldbell_close_b.jpg, kr_foldbell_field_b.jpg

## Rollpad (pass 178, ours)
A storm-proof plant for the longroot flats: broad leathery bronze-green pads held up on short stalks over the wet ground; before a storm each pad rolls its edges in into a tight hard tube. Patches of 40 tries, two a chunk. Block stormlight_archive:rollpad (RockPlantBlock), drawn texture, GameTest rollpadsSpreadOnTheLongrootFlats. Shots: /mnt/project-files/stormlight/regions/kr_rollpad_close_b.jpg, kr_rollpad_field_b.jpg. Open: on the cross model the pads, seen edge-on, read as crossed blades; a real model with flat pads would show them better.
