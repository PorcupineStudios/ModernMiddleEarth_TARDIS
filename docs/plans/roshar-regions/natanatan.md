# Natanatan (first pass 2026-12-15)

Biome: `natanatan`, the wild east of the fallen kingdom (the Shattered Plains, Unclaimed Hills and Frostlands that were
once Natanatan have their own biomes). Before this pass it was tuff with sparse rockbuds and shalebark.

## Canon (paraphrased)
- A Silver Kingdom, the Granite Kingdom, fallen centuries ago; once a land of great culture (Oathbringer 67), now mostly
  empty and unexplored, desolate plains and overgrown forests and jungles (Fandom: Natanatan; Coppermind via search).
  Its capital Stormseat (Narak) was shattered in the last Desolation (WoR 60). New Natanan stands on a peninsula.
- Highstorms are fiercest in the east and weaken westward; the easternmost life is the hardiest; the winds leave
  crumbling cliffs and jagged rock (Fandom: Highstorm). Buildings face their doors away from the Origin.
- Natives with pale blue skin traded food for directions to greatshell hunting grounds (TWoK 36). The Unclaimed Hills,
  once Natanatan, have tough retracting grass, spiny plants and scrub (TWoK 2).

## Guesses (not in canon)
- **Stormbent trees**: low thick trunks that step west as they rise, crowns combed out flat to the lee, olive-bronze
  leaves; thick in overgrown stands where a broad noise is high, lone ones elsewhere. No Natanatan tree is named; the
  lean follows the storms, which blow east to west.
- Tuff ground with granite boulders (for the Granite Kingdom), prickletac, rare greatshell skeletons (canon has the
  greatshells alive and hunted).

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `stormbent_log` | log | Pixel Perfection CE `dark_oak_log1` and `dark_oak_log_top`, recoloured |
| `stormbent_leaves` | leaves | Pixel Perfection CE `acacia_leaves1`, recoloured |

New worldgen feature type `stormlight_archive:leaning_tree` (`world/LeaningTreeFeature`): trunk, crown, height range and
lean in the feature's JSON; it always leans west, downwind of the highstorms.

## Features
Granite boulders, greatshell skeletons; rockbuds, shalebark, prickletac, stormbent stands and lone stormbents.

## Not built yet
Ruins of the old kingdom; (New Natanan: built in pass 58 below); (crumbling east coast: built in pass 41 below); live greatshells; (jungle undergrowth: built in a second pass below).

## Canon review (2026-12-15)
Checked against the Fandom wiki (Natanatan, New Natanan, Feverstone Keep, Dalinar's Visions, Highstorm, Shattered
Plains, Unclaimed Hills, Stormseat, Greatshell) and Coppermind snippets. Fixed: boulders are now granite for the
Granite Kingdom, the overgrown stands are bigger, and spiny prickletac was added; the greatshell bones are labelled a
guess. Feverstone Keep is in Iri, so nothing was taken from it.

- Second pass (claude/roshar-pass2-natan-undergrowth): jungle undergrowth in the overgrown stormbent stands (canon: overgrown forests and jungles; what grows under them is our guess). The floor gets thick snarlbrush, knobweed and fingermoss, and lee vines climb the trunks' west sides. Both follow the stands' noise, so the open land stays bare.
- Second pass (claude/roshar-pass2-natan-ruins): ruins of old Natanatan (feature `natan_ruins`, about 1 in 45 chunks). Canon: the fallen Granite Kingdom's land is mostly uninhabited and overgrown, though native Natan still live there and trade directions for food (TWoK 36); its ruins aren't described, so their look is our guess. They reuse the Herdaz ruin layout (`HerdazRuinFeature`) in rough granite, after the old name, with mossy cobblestone rubble (Herdaz's are polished granite): broken house walls among moss, knobweed and snarlbrush. Not built: anything bigger, such as Stormseat, the old kingdom's city (Dalinar's vision in TWoK 19 is set in Natanatan and could serve as a model).
- Pass 41 (claude/roshar-pass41-crumbling-coast): the crumbling east coast (feature type
  `stormlight_archive:crumbling_coast`, `world/CrumblingCoastFeature`, feature `crumbling_coast` in the local step of
  every Natanatan biome). Canon (Fandom: Highstorm): the storms are fiercest in the east and leave crumbling cliffs and
  jagged rock there.
  - The land stays flat, so the coast that faces the storms is broken into what's left of it. That means 1 to 4 tuff
    stacks, 4 to 11 blocks high, in the shallows, banded with granite and notched where the waves bit them. A broken
    shelf of fallen slabs runs along the waterline, with deepslate rubble thrown up on the shore behind it.
  - It only forms where the sea lies to the east of the spot (`storm_side`). All numbers are in the feature JSON.
  - GameTest natanatanCoastCrumblesToStacks (it clears its plot after, because the stacks reach a neighbour's).
  - Shots kr_crumbling_coast_a.jpg and kr_crumbling_coast_side_a.jpg (devscripts/crumbling_coast_shots.txt, at about
    22800, 10000).

- Pass 58 (claude/roshar-pass58-new-natanan): New Natanan (feature `new_natanan`, Rossen Dar's city plan).
  - Canon (Fandom: New Natanan, WoR 87) says only that it is a city on Roshar's eastern edge, by the Ocean of Origins,
    likely named for the Silver Kingdom.
  - Ours: the city stands at its map label, (18899, 7846), radius 90. On our globe that spot is inland, about 4000
    blocks from the sea, so it has no piers; the map and the globe disagree, as at Kharbranth.
  - It is built in the Granite Kingdom's stone: polished-granite houses (towered style, stagger 5), granite parapets,
    diorite villas, gravel streets, rockbud gardens, and blue and white canopies.
  - Also fixed: greatshell remains could write past a chunk's neighbours ("setBlock in a far chunk"); blocks now stay
    within 22 of the chunk's middle.
  - Shots kr_new_natanan_a.jpg and kr_new_natanan_street_a.jpg (devscripts/new_natanan_shots.txt).

Pass 79 (2026-12-22): the hunting grounds lose their lone stormbent trees as well as the forest. They are open ground,
where a hunter sees a greatshell coming, with bleached carcasses and granite boulders. In the true portraits they now
read apart from wooded Natanatan. Sheet: /mnt/project-files/stormlight/biomes/_natan_hunting.jpg.

## Desolate plains (pass 96, 2026-12-22)
`natanatan_desolate_plains` is Natanatan's third sub-biome. Canon (TWoK 58) gives Natanatan desolate plains as well as
overgrown forests. The crem and the look are ours. There is no stormbent, undergrowth, shalebark or greatshell. Hardened
crem covers 35% of the bare tuff, with crem drifts on top (`crem_drifts_natan`). The old Natan ruins still stand there.
Portrait at (16912, 7008), added to devscripts/biome_portraits_7.txt:
/mnt/project-files/stormlight/regions/kr_biome_natanatan_desolate_plains_s.jpg.

## Sub-biome: Natanatan prickletac scrub (pass 131, 2026-12-22)
- Canon: Natanatan has both desolate plains and overgrown forest (TWoK 58); prickletac is a spiny Rosharan shrub. The
  scrub between plains and forest is ours.
- `natanatan_prickletac_scrub` (weight 18): squat prickletac three to a chunk (`prickletac_scrub`) on bare tuff (35%
  of the ground), no stormbent stands, undergrowth or creepers; lone stormbents, ruins and greatshells kept.
  Portrait: regions/kr_biome_natanatan_prickletac_scrub_s.jpg.
- The other three sub-biomes' portraits had moved out of their biomes; all moved back and re-shot.

## Ruin country (pass 188, fifth Natanatan sub-biome)
Canon: the fallen Granite Kingdom's land is mostly uninhabited and overgrown (TWoK 36). Ours: a stretch where its old towns crowd together. Granite ruins about every 9 chunks (natan_ruins_often, against 45 in the parent), dense stormbent stands and prickletac dropped, lone stormbents kept, mossy cobblestone patches. Weight 14. Portrait: /mnt/project-files/stormlight/biomes/natanatan_ruin_country.jpg (spot checked in-game); Natanatan sibling portraits re-centred.
