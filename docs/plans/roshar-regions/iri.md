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
Lake Iri, the coast, the northern mountains (map); Rall Elorim (its mountain overhang needs terrain); Cusicesh;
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
