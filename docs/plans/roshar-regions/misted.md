# The Misted Mountains (first pass 2026-12-15)

Biomes: `misted_mountains` (stone, snow) and `misted_foothills` (andesite, stonegrass).

## Canon (paraphrased)
- The range wraps Shinovar on the north-east, east and south-east and breaks the highstorms, sheltering it (TWoK
  Interlude 4); Iri, Babatharnam, Desh, Yezier and Alm lie beyond (Fandom: Misted Mountains).
- Shinovar's Earth plants and animals can't live outside it, never having adapted to the storms; it alone has soil
  (Coppermind via search; Oathbringer 115). Its trees have straight trunks and leaves that never pull in (TWoK
  Interlude 4).
- In Wind and Truth, Kaladin and Szeth cross by a southern pass, avoiding a northern border where Shin archers shoot at
  anyone who comes near (Wind and Truth 19-20); a Stoneward monastery stands on a cliff at the mountains' foot over the
  Nirovah Valley (Coppermind via search). The Shin hold stone sacred.

## Guesses (not in canon)
- A mist-grey look (from the name), deep snow drifts and mossy boulders on the mountains.
- **Where rock life meets Shin life**: on foothills that have Shinovar within about 1,600 blocks to the west only, pockets
  of real soil with grass and Shinovar's straight-trunked trees among the stonegrass and rockbuds; on the storm side, rock
  life alone.

## New worldgen piece
Placement modifier `stormlight_archive:biome_to_west` (`world/BiomeUpwindPlacement`): keeps a position only if a given
biome lies within a distance to the west (asks the biome source, so it sees past the chunk being built). Its GameTest
only shows it refusing where there is no Shinovar (the test world isn't Roshar); the screenshot shows it working.

## Features
Foothills: soil pockets and Shin trees (Shinovar side only), grass, sparse rockbuds, mossy boulders. Mountains: mossy
boulders, deep snow.

## Not built yet
The passes and the guarded northern border; the Stoneward monastery; the storms' harsher weather on the eastern side.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Misted Mountains, Shinovar, Fauna of Roshar, Szeth) and Coppermind snippets.
Conflict, fixed: Earth life was on every foothill, but canon says it can't survive outside Shinovar, so it now grows
only on the side facing Shinovar (the new placement rule); ferns and spruces, not canon Shin species, were swapped for
Shinovar's own trees. Mist, snow and moss are labelled guesses.
