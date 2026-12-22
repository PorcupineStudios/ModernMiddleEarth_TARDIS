# Jah Keved (first pass 2026-12-15)

Biome: `jah_keved`, the Veden backcountry (the Horneater Peaks have their own page). Before this pass it was bare
andesite with stonegrass and chulls.

## Canon (paraphrased)
- The second-largest state, in eastern Roshar, between the Reshi and Tarat seas; two central ranges, the Horneater
  Peaks and Bavland, a small mining region of mines, villages and wandering miners (Jah Keved; TWoK Interlude 3).
- Temperate with distinct seasons; lush but with few big rivers, woods dense enough to need a machete, highlands often
  overgrown with vines; rockbuds, shalebark, jella and markel trees common; emberblooms, Eyes of Ishi, valaplumes. The
  land just west of the Horneater Peaks lies in their rain shadow and gets almost only highstorm rain (Coppermind via
  search: Jah Keved, Valam princedom).
- Jella leaves are long, thin and needle-like, in yellow, red, pink and orange, and draw in before a storm
  (Coppermind via search: Jella). Markels: stone-coated bark, limbs thick as a man's leg, snarlbrush thick round their
  bases (TWoK 16).
- House Davar's fortune came from marble quarries on its land, later found to be soulcast in secret (TWoK 7).
- Axehounds (six-legged, trumpeting, kept as pets; wild ones bigger, in packs) and chulls are common; horses numerous
  but costly (TWoK Interlude 2; Axehound).

## Guesses (not in canon)
- **Jella trees**: short crem-crusted trunks (the crem crust from a fan page, not the books) under round bursts of
  needle leaves in two mixes, gold-orange and red-pink. Groves where a broad noise is high, one or two per chunk
  elsewhere.
- **Emberblooms**: canon names them, not their look; drawn as ember-red coral-like flowers on rock.
- **Veden marble**: rose-cream (colour a guess), in rare quarry-like patches in the ground, about one every 32 chunks
  (canon shows one house's quarries, partly fake, so it stays rare).
- Grey andesite ground with stonegrass and crem; the markel and snarlbrush blocks are Alethkar's.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `jella_log` | log | Pixel Perfection CE `oak_log` and `oak_log_top`, recoloured |
| `jella_leaves_gold`, `jella_leaves_rose` | leaves | Pixel Perfection CE `birch_leaves`, recoloured |
| `emberbloom` | plant on rock | Pixel Perfection CE `fire_coral`, recoloured |
| `veden_marble` | stone | ambientCG `Marble006` (CC0), recoloured |

No free 3D model was needed (all are crosses, leaves or full blocks).

## Features
Veden marble patches; rockbud fields, shalebark, vinebuds, jella trees, markels with snarlbrush thickets round them,
emberblooms.

## Not built yet
The rain-shadow belt west of the Peaks (needs its own biome); Bavland's mines and ore-rich dusty ground (built: passes 25 and 49); Eyes of Ishi (built in a second pass below)
and valaplumes (built below); jella leaves drawing in (built below); axehounds, cremlings, (prickleshells: built in pass 37 below); Vedenar on the Tarat coast; the Davar (built: pass 56)
estate and its walled gardens.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Jah Keved, House Davar, Horneater Peaks, Axehound, Bavland, Vedenar, Flora and Fauna of
Roshar, WoR 45 and 61 recaps) and Coppermind snippets. Two conflicts, fixed: the land was too bare for a lush country,
so jellas now grow in groves, markels are common with snarlbrush round them, rockbuds and vinebuds are dense and
emberblooms were added; and marble showed everywhere though canon only has one house's quarries, so it is now rare and
the marble boulders are gone. Rain shadow, Bavland and axehounds noted for later.

- Second pass (claude/roshar-pass2-storm-fold): jellas fold their leaves for a highstorm. Each leaf block shuts on a random tick in the minutes before the wall (`fold_lead_ticks` in highstorms.json, 3 min) and stays shut while the storm is strong (`fold_intensity`), then opens again. It is a real block state, so every player sees the same and shader packs work. The folded look keeps the darker inner share of the leaf texture.

- Second pass (claude/roshar-pass2-lavis-farms): lavis farms (`stormlight_archive:lavis_farm`). Canon: lavis is a labour-heavy grain grown in polyp fields that feed towns and armies (Hearthstone, TWoK 16). Each farm is 16-26 blocks east to west and 11-17 north to south: rows of lavis polyps on beds of dried crem (our stand-in for seed paste), bare rock furrows between, a few polyps already picked, and a low cobblestone breakwall along the stormward east side with gaps for carts. The rows run with the storm. About one chunk in 28 in Alethkar, Jah Keved and Herdaz. Sizes, the wall and the crem beds are guesses.

- Second pass (claude/roshar-pass2-valaplumes): valaplumes and Eyes of Ishi. Coppermind (from the world guide's picture of a Vedeny garden) gives a valaplume as a tree with thin red leaves, and Eyes of Ishi as a spiky bush with large yellow flowers. Valaplumes are narrow, tiered trees of muted red needles, scattered through Jah Keved (spruce-style crown; Pixel Perfection CE birch log and spruce leaves, recoloured). Eyes of Ishi grow in loose clumps on open rock (sweet berry bush, its hue shifted so the berries read as yellow flowers). Where they grow and their shapes are guesses. The picture was taken before the red was muted.
- Second pass (claude/roshar-pass2-veden-estates): lighteyes' estates with walled gardens (feature `veden_estates`, `VedenEstateFeature`, about 1 in 120 Jah Keved chunks). Canon: House Davar, a minor rural house only recently risen, grew rich on marble, though Lin Davar faked the new deposits with a Soulcaster (TWoK 7), so the marble walls are our guess for Veden estates generally and the manor is kept modest; Shallan grew up drawing in her family estate's gardens, the world guide's Vedeny garden holds valaplumes and Eyes of Ishi, and garden shalebark comes in bright kinds. Ours:
  - a square garden wall of Veden marble, capped, with a gate on the west;
  - a two-storey marble manor with glass windows, a flat roof and a parapet in the east half (flat and low against the storms is our guess);
  - in the west half, a paved walk to a pool between beds of bright shalebark fans, Eyes of Ishi and rockbuds.

  Not built: the Davar estate itself (Vedenar: below). Shot: pass2_veden_estate.jpg.

- Second pass (claude/roshar-pass2-vedenar): Vedenar, Jah Keved's capital, as it stands after the war of succession (feature `vedenar`, `VedenarFeature`, at its map label on the south coast, world about -14874, 15987; 280 blocks across). Canon (Words of Radiance Interlude 14; Fandom: Vedenar): on the southern coast over the Tarat Sea; the city had enormous terraced formations like plates or shelves of shalebark; every highprince converged on it in the war of succession, it caught fire and was mostly destroyed, and now it is black, its buildings and palace gone, a heap of rubble and ash. Ours: 26 rounded plates of Veden marble stacked in terraces one to four steps (two blocks each) high, lower outward, the biggest and highest in the middle for the palace (the land stays flat); soot (blackstone) over them in broad patches with the pale marble showing through in streaks; the stumps of burned houses in their outlines (cracked blackstone bricks, broken to uneven heights), ash (grey carpet), rubble and charred beams inside them. The city stops at the shore. Not built: its Oathgate (Oathgates aren't built in the mod yet), the river from the Horneater Peaks, the city before the fire. Shots: `devscripts/vedenar_shots.txt`.

- Bavland's mines (pass 25, claude/roshar-pass25-bavland-mines). Canon (Fandom: Bavland; TWoK Interlude 3): a small land bordering Jah Keved south-west of the Horneater Peaks, nominally part of the princedom, with many small mines and villages and transient miners (Ironsway, Bornwater, Staplind, Kneespike). Ours: mine heads (feature `bavland_mines`, world/MineHeadFeature, about 1 in 4 chunks within 2.2 km of world -15300, 9400, fading over 1.5 km; the spot is Jah Keved ground 4-6 km south-west of the Peaks' centre, found with RosharMap). Each is a timber-lined shaft 8-14 deep with a ladder, a short timbered drift at the foot, a headframe with a windlass log, a fence round the mouth, and a spoil heap of gravel, tuff and rubble with iron, copper and coal ore in it. Not built: the towns themselves. GameTest bavlandMinesSinkShafts. Shot: devscripts/bavland_shots.txt.

- Pass 37 (claude/roshar-pass37-prickleshells): prickleshells (entity `prickleshell`, client/PrickleshellModel). Canon
  (Coppermind, from a picture of a Veden garden) gives a six-legged, turtle-shaped animal with a spiked shell.
  - Ours is a slow grazer: a low domed shell with a crown and three rows of spines, a small head and three legs a side.
  - It pulls in under its spines when a person comes within 3 blocks, when a highstorm is due, or when struck.
  - Whoever strikes it from close by is pricked for 1.5 damage. Arrows don't trigger the spines.
  - It spawns in Jah Keved in ones to threes (weight 4). Its numbers are in `creature/prickleshell.json`.
  - GameTest prickleshellsPrickTheirAttackers. Shot: devscripts/prickleshell_shots.txt.
- Pass 49 (claude/roshar-pass49-bavland-dust): Bavland's dusty ground (feature `bavland_dust`, a disk in the local
  step). Round the mines, 3 patches a chunk of coarse dirt, gravel, tuff and packed mud, with iron and copper ore
  showing at the surface in some. They thin out with the same `near_point` fade as the mines. The dust and surface ore
  are our guess; canon only says Bavland is a land of many small mines. Shot kr_bavland_mines_d.jpg.

- Pass 56 (claude/roshar-pass56-davar-quarries): House Davar's lands.
  - Canon (Fandom: House Davar, TWoK 7): a minor house grew rich on new marble deposits. Each time a quarry was worked
    out the lord "found" another; in fact he had Soulcast it.
  - Ours: the Davar estate (feature `davar_estate`, the Veden estate plan) stands at one fixed chunk in Jah Keved, at
    DAVAR (-20296, 8008). Where it stands is our guess.
  - Stepped marble quarries surround it: feature `davar_quarries`, `MarbleQuarryFeature`, about 1 in 20 chunks within
    200 blocks and not within 40. Each is three 2-block steps of Veden marble, with a ladder down the north face.
    Half are worked out (rubble, moss); the rest have cut blocks stacked on the rim.
  - GameTest davarQuarriesCutSteppedMarblePits. Shots kr_davar_estate_*.jpg and kr_davar_quarries_top_b/_d.jpg
    (devscripts/davar_shots.txt).

## Vine highlands (pass 95, 2026-12-22)
`jah_keved_vine_highlands` is Jah Keved's third sub-biome. Canon (Coppermind: Jah Keved) says the Veden highlands are
often overgrown with vines. Here vinebuds grow in tangles (`vinebuds_tangle`, shared with Babatharnam's vine tangles)
over rock moss covering 35% of the ground. The markels keep their snarlbrush. There are no jella, lavis fields or
emberblooms. Portrait at (-25584, 11616), added to devscripts/biome_portraits_7.txt:
/mnt/project-files/stormlight/regions/kr_biome_jah_keved_vine_highlands_s.jpg.

## Sub-biome: Jah Keved quarry hills (pass 132, 2026-12-22)
- Canon: the Davar estate's wealth came from its marble quarries (TWoK). Quarries clustering in hills of good stone
  is ours.
- `jah_keved_quarry_hills` (weight 16): quarries five times as often (`davar_quarries_often`, chance 4), quarried
  stone in every chunk (`veden_quarry_stone_thick`), no jella, markels, snarlbrush or lavis farms; calcite over 20%.
  Portrait: regions/kr_biome_jah_keved_quarry_hills_s.jpg.
- All four other Jah Keved portraits (the parent's included) had moved out of their biomes; all moved and re-shot.

## Shellcoil (pass 169, ours)
A storm-proof plant for the jella woods: one olive frond arched over the wood floor from a short dark stalk, its tip still half curled; before a storm it rolls up from the tip into a hard spiral like a snail's shell. Patches of 40 tries, three a chunk. Block stormlight_archive:shellcoil (RockPlantBlock), drawn texture, GameTest shellcoilsUncurlInTheJellaWoods. Shots: /mnt/project-files/stormlight/regions/kr_shellcoil_close_b.jpg, kr_shellcoil_field_b.jpg (the fronds sit low under the tall growth there)

## Dustplume (pass 170, ours)
A storm-proof plant for the quarry hills: three thin stems from one low tuft, each tipped with a soft ochre plume; before a storm the plumes fold down and seal under a chalky crust, so a patch looks like spilled quarry dust. Patches of 40 tries, three a chunk. Block stormlight_archive:dustplume (RockPlantBlock), drawn texture, GameTest dustplumesFeatherTheQuarryHills. Shots: /mnt/project-files/stormlight/regions/kr_dustplume_close_b.jpg, kr_dustplume_field_b.jpg (the devscript checks the spot is quarry hills before the shot)

## Estate country (pass 186, fifth Jah Keved sub-biome)
Canon: Veden lighteyes hold estates on the wealth of their lands and quarries, House Davar's among them (TWoK 7). Ours: a stretch where the estates crowd together. Marble-walled estates about every 24 chunks (veden_estates_often, against 120 in the parent), dense lavis fields, jella and snarlbrush cleared, polished andesite patches. Weight 14. Portrait: /mnt/project-files/stormlight/biomes/jah_keved_estate_country.jpg (spot checked in-game); Jah Keved sibling portraits re-centred.
