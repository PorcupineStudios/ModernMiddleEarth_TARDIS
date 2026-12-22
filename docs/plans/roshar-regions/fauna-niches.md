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
| Small schooling fish | Purelake fish (`entity/PurelakeFish`; rare kolgril and stumpy cort schools, pass 24) | the lake teems with tiny fish (TWoK Interlude 1); schools scatter at footsteps (OB 92) | four school colours; a startled fish alarms its school; sneaking startles none | `claude/roshar-pass8-water-life` |
| River predator | small sarpenthyn (`entity/Sarpenthyn`) | lump of flesh, two bulging eyes, four long tentacles, warm-blooded; commoner in the west, small ones in Jah Keved (WoR 55) | hunts small fish; grips the bed through highstorms (unmoved, quarter damage); which western biomes (Jah Keved, Rira, Babatharnam, Iri; rare in Herdaz and Kharbranth; not Shinovar, whose life is Earth's) | `claude/roshar-pass8-water-life` |
| Sea giant, sailors' luck | santhid (`entity/Santhid`) | rare; shell like a little moving island crusted with weed and crystals, thick blue tendrils trailing deep, mighty fins, two huge eyes; luckspren round it; follows ships, waits off harbours, carried a shipwrecked Shallan to a beach (TWoK 3, WoR 1, 7) | keeps beside a crewed boat, lingers where it left the water, carries a drowning player to the nearest shore; bad luck for its killer | `claude/roshar-pass9-santhids` |
| Rare Stormlight feeder | larkin (`entity/Larkin`) | palm-sized, cremling-like with wings folding from its back, solid silver eyes, axehound snout; feeds on Stormlight, even from people; endangered since Aimia's scouring, worth a fortune dead; the Reshi gave one to Rysn (WoR Int. 3, 9; TWoK Int. 8) | drinks infused spheres (loose or carried) dun one at a time; tamed by handing it an infused sphere; drinks its owner's spheres only when hurt; spawns very rarely in Aimia (canon home: Akinah) | `claude/roshar-pass10-larkins` |
| Ambush predator of cremlings | grasper (`block/GrasperBlock`) | small, tentacled, lives in a hole and eats cremlings (TWoK 57) | a hole decal on any ground; snatches cremlings within reach or walking over it; nips and holds anything else that walks over (sneak past it); tentacles out for a while after; in the chasms, hills, Alethkar, Natanatan and the central highlands | `claude/roshar-pass11-graspers` |
| Livestock | gumfrem (`entity/Gumfrem`) and pigs | gumfrem: chull-like, a less common pasture animal kept for its small gemheart, which can Soulcast meat (OB 10); pigs are among Roshar's earth-like animals (Fandom: Fauna of Roshar) | gumfrem look, herds on the farmland variants (Alethkar farmland, Herdaz lavis terraces) and a few wild in Jah Keved; they eat and breed on the chulls' food; a grown one drops a tiny gemheart; pigs may spawn on Roshar's stone | `claude/roshar-pass13-livestock` |
| Small scavenger | rat (`entity/Rat`) | rats are among Roshar's Earth-like animals, which came with people (Fandom: Fauna of Roshar) | about farms and settled country (Alethkar, Jah Keved, Kharbranth, the Shattered Plains' warcamp country, Thaylenah, Azir); bolt from people; eat food left on the ground | `claude/roshar-pass14-rats` |
| Storm's leavings | cremling swarms (`entity/CremlingSwarms`) | cremlings are called "storm's leavings", keep to cracks and burrows; one comes out after a highstorm (TWoK 2) | in a highstorm's riddens, cremlings come up out of the rock round players in cremling country, up to a cap | `claude/roshar-pass15-cremling-swarms` |

Next (also): rats (canon: Roshar has rats), more livestock; sea greatshells (the API rig, `api/docs/rigs.md`, for big ones), rats, larkin, scavengers,
livestock beyond chulls, ambient cremling swarms.

Canon check 2026-12-21 (Fandom wiki): claims confirmed; fixes applied (scatter cited to OB 92, no sarpenthyn in
Shinovar, rare in the east). Usable later: named Purelake fish kolgril (lucky, eases aching joints) and stumpy cort
(elusive); graspers (small tentacled hole-dwellers that eat cremlings, TWoK 57); in highstorms the lake drains into
holes and Purelakers shelter in crevices.
Santhid canon check 2026-12-21 (Fandom): every canon claim confirmed (rescue is WoR 7); nothing contradicts our
guesses (carrying "on its back", killer's bad luck, spawns, size are ours). Usable later: it notices and watches
people studying it; carcasses only ever wash ashore rotted.
Larkin canon check 2026-12-21: canon claims confirmed; fixes applied (spawn only in Aimia, home Akinah, not the
Reshi Isles; a tame one still drinks its owner's spheres when hurt). Usable later: fed larkins grow (Chiri-Chiri),
perch high, nap, click and mimic words; aluminum shields from them; a dead larkin in crystal as a trophy.

## Pass 83: animals for the cremling-only biomes
Thirteen land biomes (with their sub-biomes) spawned nothing but cremlings. Placements are ours: kurls on Hexi's open
highland, Horneater's warm foothills and the Reshi shore (amphibious); minks in the Misted and Horneater foothills (rain,
prey); rats about Emul's towns and Makabak's roads; chulls on the Makabak plains. Still cremling-only on purpose: the
high peaks (Horneater, Misted), Emul's badlands, Hexi's grove hollows, the Reshi isles and the polar ice. GameTest
sparseBiomesHaveAnimals.

## Pass 104: the warm isles and the jungle
The Reshi isles, the Uncharted isles and Babatharnam's jungle, with all their sub-biomes, had no creatures at all. The
placements are ours. Kurls, amphibious crab-tortoises, now live on all three. Minks hunt the jungle's small prey. The
GameTest sparseBiomesHaveAnimals now covers them. Still creature-free on purpose: the high peaks, the Storm Barrens,
the Plains' Stormseat and chasms (the chasms' big animals belong to the fauna thread) and the Purelake's open waters.
