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
Ruins of the old kingdom; New Natanan; (crumbling east coast: built in pass 41 below); live greatshells; (jungle undergrowth: built in a second pass below).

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
