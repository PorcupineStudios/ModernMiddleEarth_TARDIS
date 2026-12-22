# The central and northern highlands (first pass 2026-12-15)

Biomes: `central_highlands` (andesite) and `northern_highlands` (tuff boulder fields). The books barely describe these
lands, so they carry Roshar's canon plants that no region had yet.

## Where they are (our reading of the map)
- **Central highlands**: the Triax and Tu Fallia uplands east of the Purelake, under mountains to the west. Canon says
  little about them beyond Tu Fallia's nomads (Oathbringer 106), and that storms weaken in the west (The Way of Kings,
  Interlude 1).
- **Northern highlands**: the rocky borderland between northern Jah Keved and Herdaz, in Alethkar's lee.

## Canon plants (paraphrased; Fandom: Flora of Roshar, Knobweed, Blackbane, Firemoss; Coppermind via search)
- **Stumpweight**: knobby and about man-high, with big leaves down the leeward side only, like the rungs of a ladder.
  The leaves fold round the trunk in a storm.
- **Scalespray**: a tall tree with scale-like bark. Its crown of fronds pulls into the trunk in a storm, but the big
  fruit clusters stay outside.
- **Dendrolith**: a tree with gnarled bark of stone. Its fronds are compared to a dalewillow's.
- **Knobweed**: thin, rigid stalks topped with fronds that pull back into the stem. It grows thickest on the west side
  of rocks, and its sap is an antiseptic.
- **Blackbane**: a deadly poison, with a narrow dark green leaf whose tip splits into three prongs.
- **Firemoss**: a red-brown narcotic moss that smoulders when rubbed.
- **Ridgebark**: a cheap, common stimulant, chewed to stay awake.

## Guesses
Which plants grow where. Ridgebark as a scrubby shrub and firemoss as a living ground moss. Scalespray's height, teal
fronds and orange fruit. Dendrolith's forking trunk and pale fronds. The skies and grass tints.

## New worldgen pieces
- Feature `stormlight_archive:lee_tree` (`world/LeeTreeFeature`): a short knobby trunk with leaves down its west side
  only. Stumpweight uses it.
- Knobweed is a random patch that grows only where rock stands to the east (`LEE_OF_ROCK` in export_mod_data.py).
- Scalespray is a vanilla tree with an `attached_to_leaves` decorator that hangs its fruit under the crown.
- New blocks: stumpweight log and leaves, scalespray log, fronds and fruit, dendrolith log (stone-hard) and fronds,
  knobweed, blackbane, firemoss, ridgebark. Textures are recoloured from Pixel Perfection CE and Minetest Game, and
  credited in credits.md.

## Not built yet
- The storm states (built in the second passes below): scalespray pulling in and shortening, stumpweight folding its leaves, knobweed pulling in its
  fronds.
- Uses: knobweed sap as an antiseptic, blackbane as a poison, firemoss and ridgebark as substances.
- A blackbane texture that shows the trefoil leaf tip. It uses a fern texture for now.

## Canon review (2026-12-15)
A separate agent checked the design against the Fandom wiki and Coppermind snippets. It found two conflicts, and the
first is fixed. Stumpweight was too tall and had leaves only at the top: it is now 2-3 blocks with leaves down its whole
west side. Blackbane's leaf should be trefoil-tipped: this is noted above. Everything else is consistent with canon or
labelled as a guess.

- Second pass (claude/roshar-pass2-retract): fingermoss, frillbloom and knobweed pull in when a player walks into them (block state `drawn`, a low tight model) and open again 1.5-3 s later. Canon: Rosharan plants draw in at a touch or a footstep (frillblooms fold shut, fingermoss pulls back; TWoK). Knobweed doing the same is a guess.

- Second pass (claude/roshar-pass2-storm-fold): stumpweight and scalespray fold their leaves for a highstorm. Each leaf block shuts on a random tick in the minutes before the wall (`fold_lead_ticks` in highstorms.json, 3 min) and stays shut while the storm is strong (`fold_intensity`), then opens again. It is a real block state, so every player sees the same and shader packs work. The folded look keeps the darker inner share of the leaf texture.

- Second pass (claude/roshar-pass2-scalespray): scalespray shrinks for a storm (canon, per the canon check: the crown pulls into the trunk and the tree drops to about half its height, the fruit left out and easy to pick). The lowest log does it on a random tick with the same lead as folding leaves: the top half of the trunk goes, and the crown, folded, and its fruit come down onto the rest. After the storm the logs grow back and the crown rises. The lowest log keeps the count (`drawn`).

- Second pass (claude/roshar-pass2-herbs): uses for two plants. Knobweed sap (canon: a surgeon's antiseptic): breaking knobweed sometimes gives sap, and drinking it clears poison and gives a few seconds of regeneration. Blackbane leaf (canon: a deadly poison): blackbane drops a leaf or two, and eating one poisons and withers you. The plants themselves still need shears or silk touch. The numbers are in `stormlight/plants.json`. Firemoss: canon, rubbed between the fingers it smoulders into a vapour that washes pain away and steadies resolve, and it is addictive. A pinch (firemoss drops one or two) gives resistance and strength with a puff of smoke, and a second pinch while still under it adds nausea, our stand-in for its hold. Ridgebark: a strip (sometimes dropped) chewed to stay awake gives speed and haste.
- Pass 52 (claude/roshar-pass52-leetails): leetail (block `leetail`, feature `leetails`). It's our plant: pale plumed
  grass that grows only where rock stands 1 to 3 blocks to its east. So it trails west, in the lee of storms from the
  east, behind every boulder and terrain step. Its drawn blades all bow one way.
  - Found in Hexi, the Horneater and northern foothills, the Unclaimed Hills, the central highlands and the Urithiru
    foothills, last in their vegetation lists.
  - GameTest leetailTrailsWestOfRock (a wall: leetail only in its 3-block lee). Shots kr_leetail_a.jpg and
    kr_leetail_close_a.jpg (devscripts/leetail_shots.txt).
- Pass 55 (claude/roshar-pass55-cornerwort): nookwort (block `nookwort`, feature `nookworts`). This is our invention:
  a squat red rosette that only takes hold in a nook, where rock shelters it on two sides that meet. Storms from any
  quarter pass over it, so it lines the notches of every terrain step.
  - Found in the northern highlands, the Horneater foothills, the Herdaz crags and the Kharbranth cliffs.
  - GameTest nookwortHidesInCorners (an L wall: nookwort only in its corners).
  - Shots kr_nookwort_a.jpg and kr_nookwort_close_a.jpg (devscripts/nookwort_shots.txt).
- Pass 62 (claude/roshar-pass62-stormlichen): stormlichen (block `stormlichen`, a carpet; feature `stormlichen`).
  - Our invention: a crust of rust and gold rosettes pressed flat to the ground, with nothing for the wind to catch.
  - It brings colour to the grey highlands: central, Unclaimed Hills, northern, Urithiru foothills and Hexi, three
    patches a chunk, last in their vegetation.
  - The texture is drawn: overlapping rosettes, dark at the heart and bright at the rim, and it tiles.
  - GameTest stormlichenCrustsTheGround. Shot kr_stormlichen_a.jpg (devscripts/stormlichen_shots.txt).
- Pass 68 (claude/roshar-pass68-leetail-thinning): leetails were too thick on terraced ground, where every step gives
  them rock to the east. They now grow in two patches a chunk (was five) with 40 tries (was 64).
  Shot kr_urithiru_scree_b.jpg (compare _a).

Pass 69 (2026-12-22): re-shot the grey highland portraits after passes 52-68. Stormlichen's orange had covered all five
lichen biomes alike, so it now carpets only the north, Urithiru and Hexi; on the central and Unclaimed hills it is a
stray patch in about one chunk in three (`stormlichen_sparse`), and the stumpweight groves, the brushland and the
firemoss flats have none. Sheet: /mnt/project-files/stormlight/biomes/_stormlichen_thinning.jpg.

Pass 72 (2026-12-22): portraits of the remaining biomes re-shot (tag _q). Marat's tor fields had grey andesite on grey
tuff, which never showed; they now have weathered granite. Hexi's open ripples have dark wind-scoured troughs (brown
terracotta) where they had tan dripstone. The ripple stripes still dominate both Hexi biomes from above. The Plains'
rockbud fields and shalebark also look like their parent, because the crem tiles hide any ground patch: left as is,
since canon's Plains are one even crem waste. Sheet: /mnt/project-files/stormlight/biomes/_marat_hexi_variants.jpg.

Pass 75 (2026-12-22): Hexi's ripple rows now differ by sub-biome. The open ripples get close rows with hardly a gap
(spacing 2, gaps 5%, `hexi_ripples_open`). Among the trees of the rest of Hexi the rows lie wider and broken (spacing 3,
gaps 35%). The ripple feature only lays rows in the one biome it names, so the open ripples had none of their own
before. Their old portrait stood in plain Hexi; it now sits at (-35716, 18662), and the real sub-biome is treeless,
close-rippled, with dark troughs. Sheet: /mnt/project-files/stormlight/regions/kr_hexi_find_a_r.jpg.

Pass 88 (2026-12-22): Hexi's grove hollows are shaded and sheltered. The orange stormlichen there is now the sparse
kind, so the thick carpet stays on Hexi's open rock. A few vinebuds grow under the trees (`vinebuds_hollows`, its own id
so it can follow the leetails). The ripple rows that never formed there are dropped from the list on purpose. Shot:
/mnt/project-files/stormlight/regions/kr_biome_hexi_grove_hollows_t.jpg.

Pass 103 (2026-12-22): Marat's brush flats (`marat_brush_flats`) are Marat's third sub-biome. They are ours; canon says
little of Marat. This is open country thick with brushgrass (`brushgrass_sea`, shared with Makabak), with no tors.
Grain grows only in a few patches (`grain_fields_sparse`, one chunk in 9) for the discs. Packed mud covers 30% of the
ground. Portrait at (-40080, 19984), added to devscripts/biome_portraits_7.txt:
/mnt/project-files/stormlight/regions/kr_biome_marat_brush_flats_s.jpg.

## Sub-biome: Tu Fallia nomad steppe (pass 118, 2026-12-22)
- Canon: Tu Fallia has nomads (Oathbringer 106). Open upland where they camp is our guess.
- `central_nomad_steppe` (weight 18 in the central highlands): no stumpweights, dendroliths or scalespray; Hexi's
  nomad camps (stone windbreak, hide tents) about 1 chunk in 24 (`nomad_camps_tufallia`), coarse dirt over 30% of the
  ground. Portrait: regions/kr_biome_central_nomad_steppe_s.jpg.

## Sub-biome: northern herb hollows (pass 120, 2026-12-22)
- Canon: knobweed sap cleans wounds and blackbane is a poison; surgeons know both (TWoK). An upland thick with them is
  our guess.
- `northern_herb_hollows` (weight 18 in the northern highlands): knobweed in every lee (`knobweed_lee_thick`, 12 a
  chunk), blackbane in every chunk (`blackbane_thick`), no ridgebark, firemoss or stormlichen (the lichen's orange
  hid the herbs), rooted dirt over 25% of the ground. Portrait: regions/kr_biome_northern_herb_hollows_s.jpg.

## Sub-biome: Marat crem pans (pass 133, 2026-12-22)
- Ours. Canon: highstorm rainwater carries crem, which settles and hardens where the water stands.
- `marat_crem_pans` (weight 16): shallow hollows where storm water dries off, crusted with crem (`crem_drifts_marat`,
  ten drifts a chunk) over clay (35% of the ground); no grain, tors or brushgrass swathes.
  Portrait: regions/kr_biome_marat_crem_pans_s.jpg.
- The grain sea's, tor fields' and brush flats' portraits had moved out of their biomes; all moved back and re-shot.

## Cremwort (pass 161, ours)
A storm-proof plant for the Marat crem pans: a squat knob of thick leaves that lets the crem the storms drop set over it into a pale shell, with only green slits open on top to breathe. Patches of 40 tries, five a chunk, on clay. Block stormlight_archive:cremwort (RockPlantBlock), drawn texture, GameTest cremwortsCrustOnCremPans. Close-up: /mnt/project-files/stormlight/regions/kr_cremwort_close_b.jpg

## Tufthorn (pass 174, ours)
A storm-proof plant for the Marat tor fields: a squat dark knob with a spray of stiff cream bristles from its crown; before a storm the bristles pull back inside and the knob sits like a pebble among the tors. Patches of 40 tries, two a chunk. Block stormlight_archive:tufthorn (RockPlantBlock), drawn texture, GameTest tufthornsBristleAmongTheTors. Shots: /mnt/project-files/stormlight/regions/kr_tufthorn_close_b.jpg, kr_tufthorn_field_b.jpg

## Beadwort (pass 176, ours)
A storm-proof plant for the Hexi open ripples: a spray of thin dark stalks each ending in a round coral bead-pod; before a storm the stalks pull in and the beads press together into one hard knot. Patches of 40 tries, two a chunk. Block stormlight_archive:beadwort (RockPlantBlock), drawn texture, GameTest beadwortsBeadTheRipples. Shots: /mnt/project-files/stormlight/regions/kr_beadwort_close_b.jpg, kr_beadwort_field_b.jpg

## Vinebud downs (pass 189, fifth central highlands sub-biome)
Vinebuds are a canon Rosharan plant; open downs carpeted with them are ours. Vinebud patches three a chunk (vinebuds_downs, against one in three chunks in the parent), no stumpweights or scalespray, moss patches. Weight 14. Portrait: /mnt/project-files/stormlight/biomes/central_vinebud_downs.jpg (spot checked in-game); central highlands sibling portraits re-centred.

## Boulder fells (pass 190, fifth northern highlands sub-biome)
Ours: canon barely describes the border uplands between Jah Keved and Herdaz. Tuff boulders six a chunk (north_boulders_fells, against two in the parent) on bare fell, knobweed and blackbane kept in their lee, no ridgebark scrub or firemoss, tuff patches. Weight 14. Portrait: /mnt/project-files/stormlight/biomes/northern_boulder_fells.jpg (spot checked in-game); northern highlands sibling portraits re-centred.
