# Biome variants and the refinement loop

Aaron, 2026-12-21: refine Roshar's biomes in a loop until they have the Overworld's and the LOTR map's variety, with
canon, in-theme content. Animals are mostly arthropods (shelled, many-legged), and plants survive highstorms
(pulling in, folding, rooting in crem, growing in the lee). Flesh out the biomes and add new ones that fit. The land
stays flat (memory: no terrain height variation for now).

## Where Roshar stood (2026-12-21)
- 45 painted biomes plus 5 Shattered Plains kinds. The Overworld has about 50 surface biomes, but many come in
  families (forest, birch forest, flower forest, old growth), and a family's members sit side by side inside one
  climate. Roshar had one biome per region, so a 3000-block walk across Alethkar looked the same all the way.
- The painted map decides borders at 64 blocks a pixel. Repainting it to add biomes would move borders that the
  regions' features, cities and Shadesmar's cartogram rely on.

## The variant layer (pass 1)
- The export writes `roshar.variants` into `map/roshar_map.json`: a cell size (320 blocks), a warp (96 blocks) and,
  per parent biome, the weighted biomes that may stand in for it (the parent included).
- `RosharMap.biomeIndexAt` keeps the painted biome's borders. Inside a parent it warps the position, takes the nearest
  jittered cell of a grid and picks a biome for that cell by weight. So variants come as rounded patches about
  300 blocks across, never outside their parent. They wrap with the world (x is unwrapped first).
- A variant keeps its parent's climate, sky, settlements and cities. It changes the ground (stonegrass and crem
  shares), swaps or drops features (in place, so every biome keeps one feature order) and tints its colour.
  `RosharMap.parentOf` maps a variant back, and `biome_to_west` placements match a parent's variants too.
- Tuning: `VARIANTS` in `tools/export_mod_data.py`.
- GameTest `biomeVariantsMakePatchesInsideTheirParent`: variants stay inside their parent, all of Alethkar's show
  within 12000 blocks of Kholinar, and over 90% of neighbours 16 blocks apart agree.

| Variant | Parent | What changes | Canon basis |
|---|---|---|---|
| Alethkar Farmland | Alethkar | lavis farms close together, crem-rich ground, few markel | lavis polyp fields feed Hearthstone and the army (TWoK 16); the town, not the fields, has a breakwall (TWoK 37) |
| Alethkar Stonegrass Downs | Alethkar | thick stonegrass, no thickets or prickletac | Roshar's grass pulls in when touched (Flora of Roshar); "stonegrass" is our name |
| Alethkar Markel Groves | Alethkar | close stands of markel in snarlbrush, no farms | stone-barked markel (TWoK 16) with snarlbrush clustered round them; groves are our guess |
| Unclaimed Hills Brushland | Unclaimed Hills | thick snarlbrush scrub and prickletac | rocky hills of retracting grass, spiny plants and scrub (TWoK 2); density is our guess |
| Frostlands Rime Flats | Frostlands | bare shale, thick rime, snow drifts, no frostleaf | cold, barren land; flats, rime and frostleaf are ours; snow kept light |
| Frostlands Crustspine Brakes | Frostlands | crustspine in brakes | crustspine on the Frostlands caravan route (WoR 15); brakes are our guess |
| Natanatan Stormbent Thickets | Natanatan | close stormbent stands, thick undergrowth | desolate plains and overgrown forests (TWoK 58); "stormbent" is our name |

## Pass 2 (2026-12-21, branch claude/roshar-pass3-variants-2)
| Variant | Parent | What changes | Canon basis |
|---|---|---|---|
| Shinovar Meadows | Shinovar | grass and meadow flowers, almost no trees | abundant grass that doesn't pull in (TWoK Interlude 4); open meadows ours |
| Shinovar Woodland | Shinovar | stands of Shin trees | Shin trees keep their leaves out (TWoK Interlude 4) |
| Purelake Gnarled Shallows | Purelake | gnarlroot trees close together | gnarled trees in the shallows, roots in the bed (OB 92) |
| Iri Goldgrass Prairie | Iri | wide goldgrass, no ponds | goldgrass is ours |
| Iri Dripgrass Fens | Iri | pond after pond of dripgrass | dripgrass from Lake Iri (RPG sourcebook); fens ours |
| Marat Grain Sea | Marat | grain field after grain field | ours (canon says little of Marat) |
| Marat Tor Fields | Marat | tuff tors, short brushgrass, no grain | ours |
| Thaylen Mastwood Forest | Thaylen highlands | mastwood woods | ours |
| Jah Keved Jella Woods | Jah Keved | closed jella woods | jella native to Jah Keved, dense on sheltered basin slopes (Coppermind) |
| Azir Brittle Flats | Azir | brittles over the scrub, few truthberries | brittles (Edgedancer 11, Tashikk); in Azir ours |
| Herdaz Boulder Fields | Herdaz | granite boulders thick, no farms | ours (canon says little of Herdaz's land) |
| Herdaz Lavis Terraces | Herdaz | lavis farm after farm | lavis a common grain crop (canon); Herdazian farms ours |
| Steen Breachtree Woods | Steen | squat breachtrees close together | breachtree canon; woods here ours |
| Steen Winterwort Downs | Steen | open, winterwort and fourleaf thick | ours |
| Horneater Snowfields | Horneater foothills | drifted snow over the slate, no boulders | slopes away from the warm lakes are freezing, with ice fields (canon) |
| Reshi Tidecup Flats | Reshi Isles | tidecups thick, no frondtrees | tidecups ours |
| Babatharnam Hinge Thickets | Babatharnam | hinge trees close together | Babatharnam's trees lie down on hinges in storms (canon); name and thickets ours |
| Aimia Spire Fields | Aimia | dark spires thick on the crem | ours |
| Hexi Open Ripples | Hexi highlands | ripple country, no trees | ours |
| Central Stumpweight Groves | central highlands | squat stumpweights close together | stumpweights canon (knobby, man-high, leaves only on the lee side, TWOK 37); region ours |
| Central Dendrolith Fields | central highlands | dendroliths thick | dendrolith canon (gnarled, sturdy bark, WoR 63); fields ours |
| Northern Ridgebark Scrub | Jah Keved/Herdaz border | ridgebark thick | ridgebark canon only as a chewed stimulant (WoR I-2); form and place ours |
| Northern Firemoss Flats | Jah Keved/Herdaz border | firemoss thick | firemoss canon as a narcotic moss; wild growth ours |
| Emul Redrock Badlands | Emul | red boulders thick | ours |
| Makabak Dropdead Stands | Makabak | small loose drop-dead patches, no brushgrass | drop-deads canon in Tashikk, small patches with each plant apart (Edgedancer 1) |
| Storm Barrens Pillar Fields | Storm Barrens | scoured pillars thick | storms strip the east coast to rough rock (canon); name ours |
| Purelake Stagm Beds | Purelake shores | stagm thick, no gnarlroot | stagm a tuber that grows in puddles (TWOK 54); Purelake placement ours |
| Alethkar Vivim Vale | Alethkar | vivim hedge after hedge, few markel, no farms | a vivim forest fills a valley by Hearthstone (Coppermind); kept low as hedges, other vales ours |
| Rira Lily Fens | Rira | flooded hollows, lily pads thick, no dry-ground sinkwood | Rira's "sunken forests" canon (OB 66); fens ours |
| Kharbranth Bellbloom Ledges | Kharbranth coast | bellblooms and garden shalebark thick | bellblooms ours |
| Reshi Coast Tidecup Strand | Reshi coast | tidecups thick, no frondtrees | tidecups ours |
| Misted Open Slopes | Misted foothills | grass, soil pockets and mossy boulders, no trees | the Misted Mountains shelter Shinovar (canon); slopes ours |
| Uncharted Ochre Reefs | Uncharted isles | ochre spirebuds thick | no one has come back from the Origin's ocean (canon, TWoK 12); reefs ours |
| Urithiru Scree | Urithiru foothills | bare rock and rockbuds, snow in patches | the tower stands high in the mountains of Ur (canon); scree ours |
| Jah Keved Emberbloom Meadows | Jah Keved | open, emberblooms thick, no jella or markel | emberblooms ours |
| Aimia Shell Graveyard | Aimia | greatshell bones and shards close together, no spires | Aimia was Scoured (canon); bones ours |
| Azir Truthberry Scrub | Azir | truthberries and scrub thick | truthberries canon (TWoK 42); thick here ours |
| Emul Runoff Flats | Emul | drain cracks close together, little scrub | after Sesemalex Dar's drainage cracks (canon, TWoK 55); flats ours |
| Makabak Brushgrass Sea | Makabak | brushgrass thick, no drop-deads | ours |
| Natanatan Hunting Grounds | Natanatan | more greatshell bones, no closed stormbent forest | greatshell hunting grounds in Natanatan (canon, TWoK 36) |
| Hexi Grove Hollows | Hexi highlands | Hexi trees close together | ours |
| Horneater Slate Ridges | Horneater foothills | slate boulders thick | ours |
| Storm Barrens Ridge Fields | Storm Barrens | storm ridge after ridge, no pillars | ours |
| Thaylen Moss Downs | Thaylenah | no mastwood groves, fingermoss and frillbloom thick | both canon rockbud kinds; downs ours |

Pass 3 (branch `claude/roshar-pass12-variants-3`, 2026-12-21) also made hinge trees squat (3-5 long, Aaron's
short-and-stubby rule) and fixed kurl fathers laying clutches during chunk generation (the spawn step can't write
blocks: "setBlock in a far chunk"); the clutch is laid on the father's first tick now.

## Next passes (the loop)
1. Variants for the rest: Jah Keved (vineyards? canon: Veden wine and hills), Azir (scrub vs. rockland), Iri
   (goldgrass vs. pond meadows), Marat (grain vs. tor steppe), Herdaz, Thaylen highlands, Steen, Shinovar (canon: soil
   and grass, so meadows, orchards, Shin farm valleys), Purelake shores (crem marsh), Reshi coast.
2. New storm-surviving plants for the variants that need their own look (each with a highstorm strategy).
3. Arthropod creatures per region (the fauna thread owns axehounds, chasmfiends and skyeels; santhids are unassigned).
4. New biomes where canon names a place the map paints over (to be listed per region doc).
Canon-check ideas (2026-12-21) for later passes: Purelake shallows with gnarled trees gripping lakebed holes
(OB 92); Reshi greatshell isles (WoR Interlude 3); Shinovar meadows and orchards; brittle-stone scrub in Azir/Tashikk
(Edgedancer 11); frillbloom lee gardens; longroot in storm-water cracks (TWoK 37); kurls and haspers as fauna.
Each pass: canon check by a separate agent, GameTests, shots, own branch.

Canon check of pass 3 (2026-12-21, Fandom): no contradictions; moss meadows replaced by snowfields (the foothills
away from the warm lakes are freezing); claims about Herdaz's land and lavis as "the staple" relabelled as ours.

## Pass 42: ground colour (claude/roshar-pass42-ground-contrast)
The screenshot of every biome (devscripts/biome_portraits_0..7, shots in /mnt/project-files/stormlight/biomes/) showed
most of Roshar as the same grey from above. `GROUND_PATCH` in the export now gives 16 regions a second ground rock,
laid by the patch noise over a share of the floor (variants take their parent's, or name their own `patch`). Canon
behind some picks: Natanatan is granite, after the Granite Kingdom; Thaylenah is marble; Urithiru is pale stone. The
rest are guesses, chosen so each region is a different colour: brown earth in Alethkar, moss in Babatharnam and the
Misted foothills, tan in the central highlands and the Unclaimed Hills, rust in Jah Keved, white in Hexi, slate in the
Horneater foothills, yellow in Marat, teal-grey on the Uncharted Isles. Before and after:
/mnt/project-files/stormlight/biomes/_ground_before_after.jpg.

## Pass 43: sub-biome ground (claude/roshar-pass43-variant-ground)
`VARIANT_PATCH` gives 27 sub-biomes a second ground of their own, chosen to fit what grows there and to differ from
the parent's colour. Some examples: moss in Marat's grain sea, red terracotta on the firemoss flats, mud in Iri's
dripgrass fens, blackstone among the storm pillars, dark red in Emul's badlands. Before and after for 8 of them:
/mnt/project-files/stormlight/biomes/_variant_ground_before_after.jpg. The Plains shalebark patches (light grey) and
the Marat tors (granite) were too faint; I changed them to grey terracotta and andesite, but haven't retaken those shots.

## Pass 50: three more sub-biomes (claude/roshar-pass50-variants-7)
Second variants for parents that had only one:
- `unclaimed_hills_rockbud_slopes`: rockbuds thick with little scrub (canon, TWoK 2), on a mossy patch ground.
- `babatharnam_vine_tangles`: vinebuds everywhere over mud, with few hinge trees.
- `reshi_shell_ridges`: carapace spines close set on dead shell, with no frondtrees.

Shots kr_<name>_a.jpg (devscripts/variants_7_shots.txt).

## Pass 51: five more sub-biomes (claude/roshar-pass51-variants-8)
`purelake_gnarl_banks`, `kharbranth_shalebark_terraces`, `reshi_coast_frond_groves`, `uncharted_spirebud_thickets` and
`urithiru_snow_shoulders`. Every land parent now has at least two variants. Shots kr_<name>_a.jpg
(devscripts/variants_8_shots.txt).

Open: in their shots, the Kharbranth terraces' shalebark and the Purelake banks' gnarlroots read thinner than
intended (the camera spot may be at the variant's edge).
- Pass 54 (claude/roshar-pass54-thicker-variants): thickened the two variants that read thin in pass 51.
  - purelake_gnarl_banks: gnarlroots at 3 per chunk, up from 1 in 2.
  - kharbranth_shalebark_terraces: 4 andesite boulders per chunk, so the shalebark has rock to hang on. It also uses
    the Plains' shalebark_clusters, plus shalebark_terraces at 20.
  - Shots kr_*_b/_c.jpg (devscripts/thicker_variants_shots.txt); the before-and-after sheet is
    _thicker_variants_before_after.jpg.

Pass 76 (2026-12-22): the biome portraits (devscripts/biome_portraits_0..7) were checked against RosharMap. 53 of 91
looked partly or wholly into a neighbouring biome or sub-biome, so earlier "variant looks like its parent" findings
partly came from the camera. Each moved to a spot where 97-100% of its view (yaw 35, about 160 x 190 blocks to the SW)
is its own biome; the Shattered Plains chasm's best spot is 68%. All 91 were re-shot:
/mnt/project-files/stormlight/biomes/_all_biomes.jpg. Of the features, only the Hexi ripple field named a single biome
(fixed in pass 75).

Pass 78 (2026-12-22): the Unclaimed Hills brushland read as its parent in the true portrait. Its floor is now dun where
dust and dead stems gather among the brush (coarse dirt, 35%; ours). The Uncharted ochre reefs portrait moved onto
land, at (-161353, -60871). Sheet: /mnt/project-files/stormlight/biomes/_brushland_reefs.jpg.

## Pass 87: rockbuds back on the Plains' variants
Aaron's rule for the Shattered Plains is little grass and lots of rockbuds. The Stormseat (the Plains' core) had no
rockbuds at all, and the shalebark variant had only the sparse kind. Both now carry the Plains' own `rockbuds_plains`.
The crem crust keeps its sparse ones, because the thick crem buries them.

## Pass 92: Azir's wind pavement
`azir_wind_pavement` is Azir's third sub-biome. The idea is ours. Canon has the highstorms weakening westward, so here
it is the wind, not the storm, that sweeps the rock. Pale wind-polished sandstone covers 30% of the Azish rock. There is
no scrub and there are no truthberries. Boulders are thick (`azish_boulders_thick`), with stonefists (pass 86) and lee
vines in their lee. Portrait at (-52208, 14176), added to devscripts/biome_portraits_7.txt:
/mnt/project-files/stormlight/regions/kr_biome_azir_wind_pavement_s.jpg.

## Pass 100: portraits fixed
The rebuilt contact sheet (/mnt/project-files/stormlight/biomes/_all_biomes.jpg, 100 portraits) showed four weak
portraits. Thaylen peaks had been shot at night, which is fixed: the portrait devscripts now stop the day cycle. The
hinge thickets had been shot in dark rain and are now fixed too. The ochre reefs view had sat at the map's edge; it now
stands at (-209040, -23024). The Rira lily fens still show rain, because Rira's local weather model is wet there and
`/weather clear` doesn't stop it.

## Pass 116 (2026-12-22): floodwrack on the chasm floors
- Canon: the Shattered Plains' chasms flood in every highstorm, and their floors are thick with growth the floods feed
  (TWoK, the bridge crews' chasm duty). The plant itself is ours.
- `floodwrack`: a low mat of strap leaves combed one way, hooked into the rock by dark roots, so a flood lays it flat
  instead of tearing it out. On the chasm floors only (`floodwrack`, 4 patches a chunk, `FLOODWRACK_BIOMES`).
- Texture drawn by the export (`_draw_floodwrack`), recoloured over Pixel Perfection CE grass (CC BY-SA).
- GameTest `floodwrackMatsTheChasmFloor`. Close-up: regions/kr_floodwrack_close_b.jpg (devscripts/floodwrack_shots.txt).

## Sub-biome: Azir walled farms (pass 134, 2026-12-22)
- Canon: lavis is Roshar's common grain, Azir is a land of officials and records, and the storms weaken westward.
  Walled lavis plots between the cities are ours.
- `azir_walled_farms` (weight 16): lavis farms in most chunks (`lavis_farms_azir`, chance 3) walled in Azish stone;
  no scrub or truthberries; coarse dirt over 20%. Portrait: regions/kr_biome_azir_walled_farms_s.jpg.
- The scrubland's, brittle flats' and wind pavement's portraits had moved out of their biomes; all moved and re-shot.

## Rustcup fields (pass 144, ours)
A fourth Emul sub-biome: wide fields of rustcups (our red-rock storm plant) where the red rock holds a little soil; no Azish scrub, no boulders, red sand patches. All ours: canon Emul is rocky war country with no named plant fields.

## Ridge lanes (pass 145, ours)
A fourth Makabak sub-biome: the Tashikki sandstone ridges crowd together (four a chunk), lined up with the storm, lee vines thick behind them, the brushgrass scoured off between; smooth sandstone ground patches.

## Open glades (pass 146, ours)
A fourth Babatharnam sub-biome: clearings where no hinge tree has taken root, filled with the lush stonegrass and rockbuds (nine patches a chunk); rooted dirt ground patches.

## Boulder downs (pass 147)
A fourth Unclaimed Hills sub-biome. Canon: the hills are rocky (TWoK 2). Ours: downs strewn with grey andesite boulders (three a chunk) against the tuff, shalebark crusting their sides, no scrub; rock moss patches.

## Fabrial wastes (pass 148)
A fourth Aimia sub-biome. Canon: Aimian fabrials kept the land mild until the Scouring broke them (Coppermind: Scouring of Aimia). Ours: a stretch thick with the broken devices, one about every six chunks with its green ring, thinner crem, no shells; cyan terracotta patches.

## Hamlet slopes (pass 149)
A fourth Horneater foothills sub-biome. Canon: Unkalaki villages cluster round vents and warm pools (TWoK 46). Ours: small warm pools on the lower slopes (one about every ten chunks), an Unkalaki hamlet of slate huts round each, few boulders, slate patches. The hamlet feature only builds beside pool water, so the pools come first in the same step; at pools 1 in 3 and towns every chunk it made one endless town.

## Village isles (pass 150)
A fourth Reshi Isles sub-biome. Canon: the Reshi live on the isles, some of them living greatshells (WoR). Ours: isles crowded with Reshi villages (about one in ten chunks; one in five covered the ground in huts), no frond trees, packed mud patches.

## Scalespray stands (pass 151)
A fourth central highlands sub-biome. Canon: scalespray grows in the highlands. Ours: stands of squat scalespray (four a chunk), no stumpweights, mud patches.

## Lichen moors (pass 152, ours)
A fourth northern highlands sub-biome: high open moor where stormlichen (ours, pass 62) crusts nearly every rock (nine patches a chunk against three), no ridgebark scrub or boulders; gravel patches. Reads as an orange moor from above; thin it if it looks too loud.

## Hasper crags (pass 153)
A fourth Kharbranth cliffs sub-biome. Canon: haspers are shellfish that cling to rock. Ours: broken andesite crags on the wet coast, crusted with haspers (three clusters a chunk), no bellblooms; tuff patches. No ships.

## Ridge waters (pass 154)
A fourth Purelake sub-biome. Canon: rock breaks the surface more near the shores, and stone ridges with crevices shelter rafts in a storm, with holy grottos among them (TWoK Interlude 1). Ours: a stretch thick with them, outcrops in half the chunks, grottos about one in twelve, no stagm.

## Lee gardens (pass 155, ours)
A fourth Storm Barrens sub-biome: where the basalt ridges crowd close their lee sides shelter all the life the Barrens have; stonefists (ten a chunk) and stonebiters (two patches a chunk) thick in every lee, no pillars; coarse dirt patches where a little soil gathers.

## Nomad backwaters (pass 156)
A fourth Hexi sub-biome. Canon: nomads live in Hexi's backwaters (Oathbringer 106). Ours: a stretch where their camps lie close (about one in twelve chunks against one in sixty), no Hexi trees, coarse dirt patches where the ground is grazed and trodden.

## Rock shore (pass 157)
A fourth Purelake shores sub-biome. Canon: rock breaks the surface more often near the shores (TWoK Interlude 1). Ours: a shore strewn with lakebed boulders (two a chunk) with haspers thick on them, no stagm; diorite patches.

## Border watch (pass 158)
A fourth Misted foothills sub-biome. Canon: Shin archers shoot at anyone who comes near the border (Wind and Truth 19-20). Ours: timber watch posts along the whole Shin-facing side (about one in sixteen chunks; one in four made a forest of towers), not only the northern end, the slopes clear of trees; coarse dirt patches. Only shows within 1600 blocks east of Shinovar, so its portrait sits at -60000 6000.

## Rimeknot fells (pass 159, ours)
A fourth Urithiru foothills sub-biome: wind-bared fells below the snowline where rimeknots (the peaks' storm plant, pass 82) creep down, no snow or stormlichen; tuff patches.

## Vine isles (pass 160, ours)
A fourth Uncharted Isles sub-biome (canon says nothing of these isles): low isles smothered in vinebuds (four a chunk) and rockbuds (nine) where the sea spray keeps them wet, the pale spirebuds kept, no ochre ones; rock moss patches. With this every land parent has at least four sub-biomes.

## Pikeleaf (pass 162, ours)
A storm-proof plant for Emul's war marches: a tight sheaf of stiff red-brown blades, every one turned edge-on to the storms so the wind slides past. Patches of 40 tries, four a chunk. Block stormlight_archive:pikeleaf (RockPlantBlock), drawn texture, GameTest pikeleavesStandOnRedRock. Close-up: /mnt/project-files/stormlight/regions/kr_pikeleaf_close_b.jpg

## Ground colours retuned (2026-12-24)
Many of the second grounds named in the passes above have changed: the mixes are now scored against the rules in
[colours.md](colours.md). The current blocks are in `GROUND_PATCH`, `VARIANT_PATCH` and `CREM_KIND` in the export.
