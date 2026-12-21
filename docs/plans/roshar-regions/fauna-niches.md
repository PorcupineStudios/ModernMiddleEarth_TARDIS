# Roshar fauna by niche (biome refinement loop, 2026-12-21)

Aaron's roles: chulls are the cattle and horses, chasmfiends the apex predators, cremlings the krill-like fodder,
skyeels the birds. Axehounds, chasmfiends and skyeels belong to the fauna branch (`claude/roshar-fauna`); santhids and
sea greatshells are free for this loop (agreed with that thread 2026-12-21). Numbers for each creature are in
`data/stormlight_archive/creature/<name>.json`.

| Niche | Creature | Canon | Our guesses | Branch |
|---|---|---|---|---|
| Armoured small grazer | kurl (`entity/Kurl`, `block/KurlEggsBlock`) | crab-tortoise crustacean, small-axehound size (WoR 41) | tucks into its shell, fathers guard clutches, where they live | `claude/roshar-pass3-kurls` |
| Stationary food | hasper clusters, songlings (`block/HasperBlock`, `SonglingBlock`) | two-shelled haspers eaten steamed; songlings sing | spread in rain, thin in the dry; each songling its own rhythm | `claude/roshar-pass5-haspers-songlings` |
| Small fast hunter | mink (`entity/Mink`) | one of the few mammals that took hold | hunts cremlings and lurgs, dens for storms | `claude/roshar-pass6-minks` |
| Pack mid-predator | whitespine (`entity/Whitespine`) | tusked, a den near Hearthstone (TWoK 31) | hunts by smell, hunkers for storms | `claude/roshar-pass7-whitespines` |
| Small schooling fish | Purelake fish (`entity/PurelakeFish`) | the lake teems with tiny fish (TWoK Interlude 1); schools scatter at footsteps (OB 92) | four school colours; a startled fish alarms its school; sneaking startles none | `claude/roshar-pass8-water-life` |
| River predator | small sarpenthyn (`entity/Sarpenthyn`) | lump of flesh, two bulging eyes, four long tentacles, warm-blooded; commoner in the west, small ones in Jah Keved (WoR 55) | hunts small fish; grips the bed through highstorms (unmoved, quarter damage); which western biomes (Jah Keved, Rira, Babatharnam, Iri; rare in Herdaz and Kharbranth; not Shinovar, whose life is Earth's) | `claude/roshar-pass8-water-life` |

Next: santhids and sea greatshells (the API rig, `api/docs/rigs.md`, for big ones), rats, larkin, scavengers,
livestock beyond chulls, ambient cremling swarms.

Canon check 2026-12-21 (Fandom wiki): claims confirmed; fixes applied (scatter cited to OB 92, no sarpenthyn in
Shinovar, rare in the east). Usable later: named Purelake fish kolgril (lucky, eases aching joints) and stumpy cort
(elusive); graspers (small tentacled hole-dwellers that eat cremlings, TWoK 57); in highstorms the lake drains into
holes and Purelakers shelter in crevices.
