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
- Once part of the Silver Kingdom of Rishir; the first target of Alethi wars; conquered by the Fused in Rhythm of War.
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
Peninsulas, beaches and rivers (the map decides them); yu-nerig; shellfood creatures; real lavis farms in rows; ruins
and occupation camps.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Herdaz, Rockbud, Lavis, Silver Kingdoms) and Coppermind snippets (Herdaz, Herdazian,
Yu-nerig). No outright conflict. One soft conflict, fixed: lavis is a crop, not a wild plant, so the wild clusters are
now feral fields from abandoned farms, in broad patches. "Crags" isn't canon (kept as an internal id). Coast,
rivers and yu-nerig noted for later.
