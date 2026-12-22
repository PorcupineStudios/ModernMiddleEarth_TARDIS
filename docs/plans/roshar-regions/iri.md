# Iri (first pass 2026-12-15)

Biome: `iri_plains`. Before this pass it was pale sandstone with stonegrass.

## Canon (paraphrased)
- One of the Silver Kingdoms, on Roshar's north-western rim, between the Reshi Sea, Rira, Babatharnam and the Misted
  Mountains; ruled by three monarchs (Fandom: Iri; Oathbringer 16).
- Warm and lush, more than most of Roshar, warm enough for waist wraps; known for its plains; the Reshi coast is hot
  and humid (TWoK Interlude 5; Coppermind via search: Iri, Reshi Sea). Lake Iri, on the Rira border, is harvested for
  fatty fish and dripgrass (Coppermind via search: Lake Iri).
- Rall Elorim, the City of Shadows, lies under a mountain overhang, misted by waterfalls and grown with vines; Kasitor,
  the brick port on a bay, where the great spren Cusicesh rises each morning (TWoK Interlude 5, 16).

## Guesses (not in canon)
- **Goldgrass**: tall golden grass in waving swathes over the plains, named for the Iriali's golden hair.
- **Ponds with dripgrass**: dripgrass is canon (from Lake Iri), its look and these small ponds are ours.
- Pale sandstone ground and boulders, frillbloom and fingermoss on the rock, a warm hazy look.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `goldgrass` | plant | Pixel Perfection CE `grass`, recoloured |
| `dripgrass` | underwater plant | Pixel Perfection CE `seagrass`, recoloured |

## Features
Dripgrass ponds; sandstone boulders; goldgrass swathes (thick where a broad noise is high); fingermoss, frillbloom,
sparse rockbuds.

## Not built yet
Lake Iri, the northern mountains (map); (the coast: strands, pass 81 below); Rall Elorim (its mountain overhang needs terrain); Cusicesh (built in passes 46-47, then removed: see below);
(Kasitor: second pass below).

## Canon review (2026-12-15)
Checked against the Fandom wiki (Iri, Iriali, Rall Elorim, Kasitor, Axies the Collector, Cusicesh, Eila Stele, Misted
Mountains, Zu) and Coppermind snippets. No hard conflict. Fixed: the look was bright and dry, canon leans warm and
humid, so the sky and fog are hazier; and dripgrass, the one plant canon names for Iri, was added in ponds.

The export now refuses a feature order that would cycle between biomes (Minecraft only finds it when a world loads;
a screenshot run caught one here).

## Second pass (claude/roshar-pass2-kasitor)
Kasitor as one city-scale feature (`stormlight_archive:kasitor`, `world/KasitorFeature`), on the shore of the bay
north-west of its map label (the generated map puts the label inland), listed in `iri_plains` and `shallow_sea`.
- Canon (paraphrased; TWoK Interlude 5, Coppermind via search): Iri's second city, a port on a bay near a small range
  of mountains, where the great spren Cusicesh rises each morning and crowds watch from a viewing platform by the
  docks; the Iriali have golden skin and hair and paint colours and patterns on it. Brick is unconfirmed (canon check
  2026-12-16), kept as our guess.
- Built: about 240 lots of brick houses on mud-brick corners with hipped acacia "tile" roofs, a painted band of colour
  (six terracotta colours) under the eaves, windows each side and doors toward the middle; houses step gently with the
  land (each lot's floor from the map); a packed-mud quay along every bit of shore; moles of brick running out into the
  bay on the diagonal with bollards, round the harbour; on the shore nearest the city's middle, a half ring of brick
  steps facing the bay (our form of the canon viewing platform), where the city gathers to watch Cusicesh rise; two packed-mud streets through the middle.
- Guesses: all of it past "brick port on a bay": the painted bands (from the Iriali's painted skin), roofs, quay,
  moles, the watching steps. Not built: Cusicesh itself (a spren), Rall Elorim.
- Test: `RegionTests.kasitorIsABrickPortOnABay` (a 60-block copy on a test shore).

## Pass 46: Cusicesh (claude/roshar-pass46-cusicesh)
Cusicesh rises in Kasitor's bay, at (-55080, -11740) north-west of the city.
- Canon (TWoK Interlude 5; Coppermind via search; paraphrased): it rises from the bay at the same hour every morning,
  and the city sets its clocks by it. It's a translucent column of water, deep blue at the core and paler at the skin,
  with four long arms whose hands rest on the water. Its face looks east toward the Origin and flickers through human
  faces. After a while it sinks back into the bay.
- Built:
  - Timing and shape live in `spren/Cusicesh` (common, so they can be tested). It's drawn in `client/CusiceshFx`, with
    particles forced visible from up to 512 blocks away, so the waterfront sees it.
  - It's made of soft blue blobs, and its face particle changes every 4 ticks among six drawn faces.
  - It starts rising at day time 1767 (7:46 in the morning, taking day time 0 as 6:00) and stays up for 600 ticks. The
    in-world ten minutes would be under 10 seconds of play, so this is longer.
  - All numbers are in `assets/stormlight_archive/spren/cusicesh.json`.
- GameTest `cusiceshRisesEachMorning`. Shots kr_cusicesh_b.jpg (devscripts/cusicesh_shots.txt).
- Not built: the viewing platform, and the drained feeling it leaves on witnesses. (Golden pedestals: pass 47.)
- Pass 47 (claude/roshar-pass47-cusicesh-pedestals): the golden pedestals where its hands rest (feature
  `cusicesh_pedestals`, `world/CusiceshPedestalsFeature`). They're four round columns of gold out of the bay, each
  capped one block over the water, at the arms' reach. The export takes the spren's place and reach from one
  `CUSICESH` table for both the pedestals and spren/cusicesh.json, so the hands always land on them. GameTest
  `cusiceshPedestalsWaitInTheBay`. Shot kr_cusicesh_close_c.jpg.
- Removed 2026-12-22 (claude/roshar-pass48-barrens-cliffs): Aaron saw the Cusicesh shot and said "It looks ugly
  remove it". The spren, its particles and textures, the golden pedestals, their tests and the devscript are gone. The
  code is on branches claude/roshar-pass46-cusicesh and claude/roshar-pass47-cusicesh-pedestals, to restore or redo
  if a better look comes up.

## Pass 81: strands (2026-12-22)
Where Iri's golden ground meets water, sea or pond, it breaks down into strands of sand and shingle (`iri_strands`:
random patches within 3 blocks of water, mostly gravel and sand). They read at the water's edge up close, not from
portrait height. GameTest `iriStrandsLineTheWater`. Close shot:
/mnt/project-files/stormlight/regions/kr_iri_strand_close_t.jpg.

## Frill gardens (pass 102, 2026-12-22)
`iri_frill_gardens` is Iri's third sub-biome. Frillbloom and fingermoss are canon Rosharan plants (TWoK 49, 57); growing
them as gardens in Iri is ours, for a warm land. There is no goldgrass. Orange frillbloom fans and violet fingermoss
grow thick (`frillbloom_thick`, `fingermoss_thick`, shared with the Thaylen moss downs). Pale smooth sandstone covers
35% of the ground. Portrait at (-58000, -8176), added to devscripts/biome_portraits_7.txt:
/mnt/project-files/stormlight/regions/kr_biome_iri_frill_gardens_s.jpg.

## Sub-biome: Iri hasper pools (pass 135, 2026-12-22)
- Canon: haspers are two-shelled creatures eaten steamed (TWoK). Iri as a warm, wet land with pools is our reading.
- `iri_hasper_pools` (weight 16): rain pools three times as often (`iri_ponds_often`, chance 2), hasper clusters in
  every chunk (`hasper_clusters_thick`, count 3), no goldgrass swathes or frillbloom, mud over 25%.
  Portrait: regions/kr_biome_iri_hasper_pools_s.jpg.
- The plains', goldgrass prairie's and dripgrass fens' portraits had moved out of their biomes; all moved and re-shot.

## Spoolwort (pass 172, ours)
A storm-proof plant for the goldgrass prairie: a short dark stem with four copper-red ribbon leaves curling loosely out and down; before a storm the ribbons wind round the stem into a tight, hard spool. Red against the gold grass. Patches of 40 tries, three a chunk. Block stormlight_archive:spoolwort (RockPlantBlock), drawn texture, GameTest spoolwortsRibbonThePrairie. Shots: /mnt/project-files/stormlight/regions/kr_spoolwort_close_b.jpg, kr_spoolwort_field_b.jpg

## Sandstone tors (pass 191, fifth Iri sub-biome)
Ours: Iri's inland is barely described past its warmth and gold. Squat smooth-sandstone tors two a chunk (iri_boulders_tors, a short storm_ridge: forest_rock will not sit on Iri's sandstone ground, so the parent's boulders seldom show), fingermoss and frillbloom kept, no goldgrass swathes or ponds, smooth sandstone patches. Weight 14. Portrait: /mnt/project-files/stormlight/biomes/iri_sandstone_tors.jpg (spot checked in-game); Iri sibling portraits re-centred.
