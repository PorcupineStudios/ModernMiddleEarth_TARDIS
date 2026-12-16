# Herdaz (first pass 2026-12-15)

Biome: `herdaz_crags` (its id is older than this pass; canon doesn't call Herdaz craggy). Before this pass it was bare
granite with a little stonegrass.

## Canon (paraphrased)
- A coastal land in north-eastern Roshar, mostly long narrow peninsulas into the warm Reshi Sea, with a little coast on
  the Steamwater Ocean and the Bay of Elibath; a fairly flat interior split by one great river, with short coastal
  rivers; two rivers mark the border with Jah Keved (Coppermind via search: Herdaz).
- Humid and temperate, greener than its neighbours though less than Shinovar; an agrarian land; lying north of
  Alethkar, in its lee, so the storms come a little gentler (Coppermind via search; Fandom: Herdaz).
- Herdazian food is mostly shellfood and flatbread (Coppermind via search). Yu-nerig, sea greatshells, come ashore at
  the peninsula tips to pupate (Coppermind via search: Yu-nerig).
- Once part of the Silver Kingdom of Rishir; the first target of Alethi wars; still fighting in Rhythm of War 1, when the Fused had decided to crush it.
- Lavis polyps are a cultivated grainbud, rock-like closed shells (Fandom: Rockbud).

## Guesses (not in canon)
- **Granite** ground (red-pink), granite boulders, moss on bare rock for the damp, thick stonegrass with a fresh green
  tint, a faintly green fog.
- **Feral lavis**: broad patches of lavis polyps from fields gone wild since the farms were abandoned under the Fused
  (canon has lavis only as a crop). Drawn as rounded tan knobs.
- Dense rockbuds and vinebuds (they grow all over Roshar).

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `lavis_polyp` | small block on rock, can be waterlogged | 3D model `Pebble_3b_Moss` from Asset Quest's Free Lowpoly Pond Kit (CC0), voxelized and recoloured by `tools/mesh_to_block.py` |

## Features
Granite boulders; rockbud fields, vinebuds, feral lavis patches, moss on granite.

## Not built yet
Peninsulas, beaches and rivers (the map decides them); yu-nerig; shellfood creatures; (lavis farms in rows: built in a second pass below); ruins
and occupation camps.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Herdaz, Rockbud, Lavis, Silver Kingdoms) and Coppermind snippets (Herdaz, Herdazian,
Yu-nerig). No outright conflict. One soft conflict, fixed: lavis is a crop, not a wild plant, so the wild clusters are
now feral fields from abandoned farms, in broad patches. "Crags" isn't canon (kept as an internal id). Coast,
rivers and yu-nerig noted for later.

- Second pass (claude/roshar-pass2-lavis-farms): lavis farms (`stormlight_archive:lavis_farm`). Canon: lavis is a labour-heavy grain grown in polyp fields that feed towns and armies (Hearthstone, TWoK 16). Each farm is 16-26 blocks east to west and 11-17 north to south: rows of lavis polyps on beds of dried crem (our stand-in for seed paste), bare rock furrows between, a few polyps already picked, and a low cobblestone breakwall along the stormward east side with gaps for carts. The rows run with the storm. About one chunk in 28 in Alethkar, Jah Keved and Herdaz. Sizes, the wall and the crem beds are guesses.
- Canon check (2026-12-16): Herdaz farms are a guess; Hearthstone in Alethkar is the canon lavis farm.
- Second pass (claude/roshar-pass2-herdaz-ruins): abandoned farmsteads (feature `herdaz_ruins`, `HerdazRuinFeature`, about 1 in 30 chunks). Canon: Herdaz was fought over for years, and the Fused had decided to crush it (RoW 1). That it is farming country is our guess, as is the rest, in keeping with the feral lavis: two or three roofless houses of polished granite with walls broken down to stumps and rubble fallen beside them. Moss, wild lavis and rockbuds grow inside, and a knee-high broken field wall runs off from them. Not built: the occupiers' camps, yu-nerig, the coasts. Shot: pass2_herdaz_ruin.jpg (the broken walls on the right and left).
