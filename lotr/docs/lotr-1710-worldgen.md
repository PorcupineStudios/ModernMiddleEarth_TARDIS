# LOTR Legacy (1.7.10) terrain and biome generation, in 1.21.1 terms

_Written 2026-11-30 (Nora: "deep dive into its terrain and biome generation ... relate it into modern 1.21.1 terms,
most of it breaks in modern minecraft"). Sources: the class layout of LOTR 36.15's jar (`lotr/common/world/...`), the
port's own notes (which record what earlier work measured or read from LOTR with the converter), and how 1.7.10 and
1.21.1 generate worlds. LOTR's code itself was not decompiled for this note (the session's permission check refused
it); where a detail rests on reading LOTR's classes it says so, and the open questions at the end are what a reading of
the jar (the converter's `classfile.py`, with permission) would settle._

## The two pipelines side by side

| Stage | LOTR 1.7.10 | 1.21.1 | The port |
|---|---|---|---|
| Which biome where | `LOTRWorldChunkManager` runs a **GenLayer stack**: `LOTRGenLayerWorld` reads the map image (one biome byte per pixel), then zoom layers (`LOTRGenLayerZoom`, `ZoomVoronoi`) blur and jitter borders, and further layers add what the map doesn't paint (below) | A `BiomeSource` answers `getNoiseBiome(x, y, z)` per 4x4x4 quart; vanilla's is multi-noise climate. No layers, no zoom; every answer is a pure function of the position | `world/map/MapBiomeSource` asks `MiddleEarthMap.biomeIndexAt`: the map pixel under a **wobbled** position (stands in for the zoom fuzz), then rivers, beaches, riverbanks, lairs and patches as rules |
| Layers that add biomes | `LOTRGenLayerBeach`, `LOTRGenLayerBiomeSubtypes(Init)` (a biome's sub-types in random spots), `LOTRGenLayerNearHaradOasis` + `LOTRGenLayerOasisLake`, `LOTRGenLayerNearHaradRiverbanks`, `LOTRGenLayerBiomeVariants(Lake)` (variant patches), the river layers | none | Until 2026-11-30 none were ported, so nine biomes never generated. Now `Coasts` (beach layer, riverbanks), `Patches` (oases, Taurethrim clearings), the region layer (Forodwaith's glaciers as painted patches), `Variants` (variant patches) |
| Rivers | Rivers painted on the map (`ExtractMapRivers` / `IncludeMapRivers` / `RemoveMapRivers`, `MapRiverZoom`) and a generated network (`RiverInit`, `River`, `NarrowRivers`) of river-biome lines | Rivers are biomes plus terrain; carving is a density or carver job | Painted river pixels stay biome pixels; the generated network is `MiddleEarthMap.Rivers` (a noise's zero line) cut into the terrain density; canyons in places (2026-11-30) |
| Terrain shape | `LOTRChunkProvider`: 1.7.10's ChunkProviderGenerate scheme. A coarse 3D noise grid (4 x 8 x 4 blocks), each biome's base height and variation averaged over a window of biomes round the column, density = height - y plus noise, trilinear between grid points | `NoiseChunkGenerator` with a `NoiseRouter`: a `final_density` **density function** sampled on a cell grid; heights are data (density functions, noise settings) | `lotr_port:map_terrain` density function reads `MiddleEarthMap.heightAt` / `variationAt` (map heights smoothed between pixels instead of LOTR's biome window); hills are a 2D offset (no floating rock); mountains, ranges, enclosures, gorges, coasts, walls shape the height |
| Surface blocks | `LOTRBiome.generateBiomeTerrain` per column: top and filler blocks, podzol, rocky patches, snow on mountains, by noises | **Surface rules** (`SurfaceRules`): conditions (biome, depth, y, noise threshold, steepness, water) to block | One surface rule per top/filler group, LOTR's patches as noise thresholds (`converter/world.py surface_rule`, `grounds.py`) |
| Decoration | `populate()` decorated a chunk at an offset of +8, +8 (so each pass spilled into three neighbours and could trigger their generation: "cascading worldgen"); `LOTRBiomeDecorator.decorate`: trees per chunk (times the variant's tree factor), flowers at a random y 0-127, grass, ores, lakes, then the biome's structure list rolled with a random seeded from the chunk alone | Features in 11 ordered **generation steps**; each biome lists placed features (a configured feature plus placement modifiers: count, rarity, in_square, heightmap, biome filter); a feature may only touch the 3 x 3 chunks round its own; heightmaps `*_WG` only during noise | One placed feature per LOTR decorator rule (`converter/world.py`, `trees.py`); LOTR's rates measured with a census of LOTR's own chunks (`PlantCensus`) and recalibrated, because 1.7.10's flowers at a random y left far fewer than modern patches; big trees overflow kept per chunk (`tree/TreeOverflow`) |
| Variants | `LOTRBiomeVariant` patches (a biome-variant layer): each changes the terrain (hills, flats, dunes) and the decorator (tree factor, flowers, orchards and vineyards that turn structures off) | No equivalent; a sub-biome would be a separate biome | `map/Variants` (patch grid per biome), the `lotr_port:in_variant` placement filter, terrain factors blended into the height; 2026-11-30: 146 biomes (`converter/variety.py`), the rest with `world.py VARIANTS` |
| Structures | Generated in `populate` by `LOTRWorldGen*` classes (`structure`, `structure2`, `village`), each with its own ground test, LOTR's per-biome list rolled in order | **Structures** with **structure sets** (placement), pieces placed during `surface_structures`, terrain adaptation (the beardifier) | `world/structure/LotrStructure`: LOTR's rolls replayed bit for bit, the share LOTR's ground tests let stand measured in LOTR and kept by a hash, templates exported from LOTR's own builders; 21 of the old `structure` builders not yet exported (#36) |
| World height, sea | 0-256, sea at 63 (LOTR's surface ~62) | -64-320 by default; dimension types set it | Middle-earth to y 640 (`world.py TOP_Y`), sea level 62 |
| Caves | Carvers (`MapGenCaves`, `MapGenRavine`) | Carvers plus noise caves (cheese, spaghetti, noodles) and aquifers | Both, with a per-biome config (`config/lotr_port-biomes.toml`) |

## What breaks when 1.7.10 logic is copied into 1.21.1, and the port's answer

| LOTR 1.7.10 did | Why it breaks in 1.21.1 | The port |
|---|---|---|
| Biome layers that look at neighbours (beach next to ocean, riverbank next to river, oasis in desert) | There is no layer pass: a biome source answers one position at a time, possibly before neighbouring chunks exist, on many threads | Each layer becomes a rule over precomputed data: a bitset of pixels within reach of the sea, the river noise's distance, seeded patch grids (`Coasts`, `Patches`). Pure functions of position and seed |
| Zoom layers fuzzing biome borders | No zoom stack | Border wobble (two octaves of value noise, 40 blocks) on the position before the pixel lookup |
| Biome height and variation averaged over neighbouring biomes on the coarse grid | Density functions sample per cell; neighbour biomes aren't known to the density | Heights smoothed between the four nearest map pixels (bilinear with smoothstep), so terrain and biome borders line up; one cost per column |
| 3D noise for hills | At 640-block mountains LOTR's 3D noise made overhangs and floating islands | 3D noise sampled at y 0 only: a 2D offset; every column crosses zero once |
| Decorating at +8, +8 into four chunks | Features may only write in the 3 x 3 region; anything further is dropped or crashes | Features stay in the chunk and its ring; trees that reach further are kept per chunk and placed when that chunk loads |
| Flowers at a random y 0-127 that rarely found ground | Modern patches start on the heightmap: a literal copy gives ~8x the flowers | Rates measured in LOTR's own chunks and matched |
| Structures in populate, ground tests on LOTR's terrain | Structures plan before terrain exists for decoration; a second ground test on different terrain halves the rates | LOTR's rolls replayed, LOTR's measured success kept, one fit test on this terrain, overlap resolved by a fixed order |
| Byte biome ids | Registries use resource keys | One data biome per LOTR biome; the map stays a byte per pixel (255 biomes) |
| Metadata blocks | The flattening | Separate block ids, an id table (`converter/idtable.json`) |
| Chunk-seeded randoms with no world seed | Every world had the same rolls | Rolls kept (LOTR's layouts); the port's own patches (variants, enclosures, lairs, patches, cliffs, walls' wiggles) are seeded by the world |

## How the 2026-11-30 work maps LOTR's layers

- **Beach layer** -> `Coasts`: land within 2 map pixels of the sea whose smoothed ground lies within 8 under to 4 over sea
  level is its land's beach (sand, white sand, gravel, Lindon's and Forodwaith's coasts; none for cliffs and marshes);
  the hills are calmed there. New: occasional **sea cliffs** (a seeded noise, about a sixth of the coast) where the
  land keeps its height to a wandering shore line and drops as a sheer face, dressed by
  `world/feature/CliffFaceFeature` (rock bands by region, ledges, vines, falls, rocks in the surf, sea stacks).
- **Near Harad riverbank layer** -> `Coasts.riverbanks`: the desert rivers' green banks.
- **Oasis and oasis-lake layers** -> `Patches` (seeded per world), with a hollow and a pool: the port can't nest a lake
  biome in the oasis without its own height, so the oasis lowers the ground itself.
- **Biome sub-types** (Forodwaith's glacier) -> the region layer paints glacier patches over Forodwaith; the glacier's
  own height makes ice plateaus.
- **Taurethrim clearings** -> `Patches` in the jungle, calmed for villages: Taurethrim villages roll only there.
- **Variant layer** -> `Variants` for 151 biomes (five by hand in `world.py`, the rest by family in `variety.py`).

## Open questions a reading of LOTR's classes would settle

- LOTR's exact per-biome variant lists and each variant's tree factor (variety.py uses families as stand-ins).
- Which beach each biome got in `LOTRGenLayerBeach`, and how wide LOTR's beaches were.
- The oasis rate and size, the clearing rate and size, the glacier sub-type's share of Forodwaith.
- `LOTRBiomeDecorator`'s tree clusters, if any, and other tree settings the converter doesn't read (it reads only
  `treesPerChunk`).
