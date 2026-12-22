# The Frostlands (first pass 2026-12-15)

Biome: `frostlands` (south-eastern Roshar). Already had pale Frostland shale for rock, shale boulders and sparse
rockbuds; this pass adds laits, rime and snow, and a colder look.

## Canon (paraphrased)
- A large landmass making up Roshar's south-east (Fandom wiki, Frostlands; Isaac Stewart's map of the southern
  Frostlands, labelled in Thaylen glyphs).
- Shallan crosses the southern Frostlands with Tvlakv's caravan: little grows, though more than on the Shattered Plains
  (WoR 13); the plants are fewer than in the west but much hardier, shed leaves easily that root as new shoots, and the
  land is much flatter than Jah Keved (WoR 17). Rockbuds stay small; grass grows in sparse patches in the shelter of
  rocks (Coppermind, via search; chapter unconfirmed). The Frostlands are unusually cold, and their highstorms among
  the strongest (Coppermind, via search).
- Laits: places sheltered from highstorms by rock outcrops, abundant with life (TWoK 3; Kharbranth sits in one);
  Shallan sketches a lait's plants and small wild creatures, titled as Unclaimed Hills lait flora (WoR 30). The
  Unclaimed Hills are part of the Frostlands by Alethkar: monotonous rocky hills, tough retracting grass, spiny plants
  and scrub (Fandom wiki).
- Cities sit mostly on the coast (Kharbranth, Amydlatn, New Natanan); Longbrow's Straits part it from Thaylenah.

## Guesses (not in canon)
- **Cold**: as the name says. Snow can fall (temperature 0.1), thin dustings of snow lie on the ground in patches, and
  the sky and fog are a colder, paler blue; stonegrass is a frosted grey-green.
- **Whitespines** (horse-sized, white-spined predators; canon places a den near Hearthstone in Alethkar, TWoK 31) could
  roam here too.
- **Laits** as patches: where a broad noise is high, shale outcrops cluster and, among them, dense colourful growth
  (shalebark fans of every colour, rockbuds, vinebuds); elsewhere the land stays bare. (Real hollows behind outcrops need
  terrain, which stays flat for now.)
- **Rimefrost**: white rime crystals clinging to the sides of shale and boulders, a lichen-like layer.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `crustspine` | stalk segment, pulls in its tips (second pass) | Pixel Perfection CE `dead_bush`, recoloured sandstone, green tips added |
| `rimefrost` | wall layer (like glow lichen, no light) | Pixel Perfection CE `frosted_ice_0`: its brightest specks kept, recoloured white-blue |

## Features
Shale boulders, lait outcrops (local); rockbuds, lait growth, rimefrost, snow dustings (vegetation).

## Not built yet
Real laits (hollows in the lee of outcrops: built in a second pass below), whitespines, the creatures of the laits, leaves that drift and root (built in a second pass below),
stonegrass gathered in the lee of rocks (built in a second pass below), coastal cities in laits and coves (Kharbranth, Amydlatn, New Natanan).

## Canon review (2026-12-15)
Checked against the Fandom wiki (Frostlands, Lait, Whitespine, Unclaimed Hills, Amydlatn, Shallan's sketchbook, the
WoR 11-35 chapter summaries) and search snippets of Coppermind. No conflicts: canon calls the Frostlands unusually
cold (snow falling is still a guess) and "rimefrost" is not a canon name. Fixed for it: WoR 17's hardy, leaf-rooting
plants and flatness added; the sketched lait is the Unclaimed Hills'; whitespines are canon only near Hearthstone, so
moved to guesses; coastal cities noted.

- Second pass (claude/roshar-pass2-frost-lee): stonegrass gathers in the lee of rocks. Canon (WoR 17): in the Frostlands it grows thick only where rock breaks the storm. The open shale now has only a trace of stonegrass (share 0.03, down from 0.1), and `frost_lee_stonegrass` puts tufts only where shale stands within three blocks to the east. Checked by a GameTest.
- Canon check (2026-12-16): grass on the sheltered side of rocks is canon (Coppermind, Frostlands). "Stonegrass" is our name, not canon.

- Second pass (claude/roshar-pass2-lait-hollows): real laits (feature `lait_hollows`, `LaitHollowFeature`, about 1 in 14 Frostland chunks). Canon (TWoK 3; WoR 30; Fandom: Lait): a lait is a place sheltered from the highstorms by rock outcroppings and abundant with life; Kharbranth sits in one, and Bornwater is another settlement in a lait. Ours: a crescent of Frostland shale, five to seven high in its middle and lower toward its tips, cupped round the east like a hand against the storms, with rime on its storm face; in its lee a bowl sunk one block, two in its heart, with a small pool at the bottom and colourful growth over most of its floor (shalebark fans of every colour, rockbuds, stonegrass); one lait in three has a hamlet of one or two low shale-brick huts with their doors west. The land is otherwise kept flat: the hollow is a feature dug a block or two down, not terrain. Shots: `devscripts/lait_hollow_shots.txt`.

- Second pass (claude/roshar-pass2-frostleaf): leaves that drift and root. Canon (WoR 17, as the 2026-12-15 review read it; the rooting detail is not confirmed by any source reachable here, so treat it as inspired by canon): Frostland plants are hardy and shed their leaves easily, and the fallen leaves take root as new shoots. Ours: `frostleaf`, a low silver-green bush (texture from Pixel Perfection CE's sweet berry bush, recoloured), and `frostleaf_fallen`, a loose leaf on the ground. On random ticks a bush sheds a leaf two to six blocks downwind (more often in strong wind, `frostleafShedChance`/`frostleafFullWind` in `stormlight/plants.json`); a fallen leaf roots as a new bush unless bushes already crowd it (`frostleafCrowd` within three blocks), withers by chance, or creeps on downwind. So stands slowly walk west with the storms. Worldgen: `frostleaf_stands` and `frostleaf_litter` patches in the Frostlands. "Frostleaf" is our name, not canon. Checked by the GameTest `frostleafLeavesRootAsNewShoots`.
- Canon check (2026-12-16): drifting and rooting do not conflict with canon (grass grows in the lee of rocks, rockbuds stay small, storms blow west). The rooting claim is unverified. Crustspine is a canon Frostland plant, but it does not fit here: it grows tall, with brittle twisted branches and retracting green tips. Keep it for its own block.

- Second pass (claude/roshar-pass2-crustspine): crustspine, a canon Frostland plant. Canon (Words of Radiance ch. 13, also 15 and 20 per Coppermind: Shallan sees it from Tvlakv's wagon on the way to the Shattered Plains): common in the southern Frostlands; brittle, twisted, tubular branches that look like sandstone, each tipped with tiny green leaves that pull back into the stalk; tall enough to reach from a wagon seat. Ours: `crustspine` (CrustspineBlock), a stalk two to four blocks high (the height in blocks is ours), one block per segment, built from Pixel Perfection CE's dead bush recoloured to sandstone with green pixels added at the branch ends. The tips draw in when someone comes near (canon gives no trigger; ours is a guess), like the other plants that pull in (a bare model, set only on the client). Our guesses: since it is brittle (canon), anything running or riding through it (faster than `crustspine_snap_speed` in `stormlight/plants.json`, set just above walking pace) snaps the segment it touches, and the stalk above crumbles with no drop; it grows in loose thickets (feature `crustspine`), densest in the Frostlands' southern third and thinning to the north. Checked by the GameTest `crustspineSnapsWhenRunThrough`. Shots: `devscripts/crustspine_shots.txt`.
- Canon check (2026-12-16): placement, look, brittleness and height fit Coppermind. Fixed: the chapter citation (Fandom has no page for it), the trigger for drawing in marked as a guess, and brittleness marked as canon. Open: canon calls the branches tubular, and ours read as twigs.

## Ice pans (pass 93, 2026-12-22)
`frostlands_ice_pans` is the Frostlands' third sub-biome. The idea is ours. Canon says the land is flat, unusually cold,
and has some of the strongest storms. Storm water left in the flat hollows freezes into pans of packed ice covering 30%
of the ground. There are no frostleaf stands or crustspine. Portrait at (-1008, 18272), added to
devscripts/biome_portraits_7.txt: /mnt/project-files/stormlight/regions/kr_biome_frostlands_ice_pans_s.jpg. Open
issue fixed in pass 94: there the rockbuds keep off the ice (`rockbuds_off_ice`, GameTest rockbudsKeepOffTheIce).

## Sub-biome: Frostlands frostleaf drifts (pass 130, 2026-12-22)
- Canon, as read above: Frostland plants shed their leaves easily and the fallen leaves take root. The drifts are ours:
  where the storms pile the shed leaves, they root into wide beds.
- `frostlands_frostleaf_drifts` (weight 18): frostleaf in wide beds (`frostleaf_drift_beds`, 64 tries over 7 blocks,
  3 a chunk) and fallen leaves in every chunk (`frostleaf_litter_thick`); no crustspine or rime; coarse dirt over 20%.
  Portrait: regions/kr_biome_frostlands_frostleaf_drifts_s.jpg.
- The other three sub-biomes' portraits had moved out of their biomes; all moved back and re-shot.
- Bug found here: `retuned(..., count=N)` on a feature whose first step is a rarity filter only added an ignored
  "count" key, so the "thick" copy was no thicker. Only pass 129's `ribbonfrond_meadow` was affected besides this one;
  fixed, and the export now refuses it (pass `type="minecraft:count"`).

## Lait country (pass 187, fifth Frostlands sub-biome)
Canon: a lait is a sheltered pocket out of the storms where plants and people can live, and the Frostlands hold a few, Defiance among them (RoW). Ours: a stretch where laits cluster. Lait hollows about every 4 chunks (lait_hollows_often, against 14 in the parent), no snow or rime features between them, rock moss patches. Weight 12. Portrait: /mnt/project-files/stormlight/biomes/frostlands_lait_country.jpg (spot checked in-game); Frostlands sibling portraits re-centred.
