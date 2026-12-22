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
The passes; (the guarded northern border: built in pass 38 below); (the Stoneward monastery: one of the shin monasteries); (the storms' harsher weather on the eastern side: pass 61 below).

## Canon review (2026-12-15)
Checked against the Fandom wiki (Misted Mountains, Shinovar, Fauna of Roshar, Szeth) and Coppermind snippets.
Conflict, fixed: Earth life was on every foothill, but canon says it can't survive outside Shinovar, so it now grows
only on the side facing Shinovar (the new placement rule); ferns and spruces, not canon Shin species, were swapped for
Shinovar's own trees. Mist, snow and moss are labelled guesses.

## Pass 38: the guarded northern border
Shin watch posts (feature `shin_watch_posts`, `WatchPostFeature`). In canon, Shinovar's northern border is guarded and
Shin archers shoot at anyone who comes near (Wind and Truth 19-20); the Shin hold stone sacred. Ours:
- A timber tower 6-9 high on four stripped spruce posts, with a railed platform and a slab roof. A ladder climbs the
  north face on a backing post, and a signal fire burns in one corner. It has no stone in it.
- Towers stand on the foothills facing Shinovar (`biome_to_west` shinovar within 1,600 blocks), near Shinovar's
  northern end (`near_point` at map pixel 1580, 1300, radius 5,000 and fade 2,500), about 1 in 5 chunks before those
  filters.
- GameTest shinWatchPostsStandOnTimber. Shot: devscripts/watch_post_shots.txt, placed by hand away from the border.
- Pass 53 (claude/roshar-pass53-mistcups): mistcup (block `mistcup`, feature `mistcups`). This plant is our invention:
  squat stalks with a stony skin, each topped with a cup that catches the mountains' mist and holds the water. It stays
  low enough to sit out the storms. Its texture is drawn pale blue-grey and it grows in small clumps on the Misted
  foothills and mountains (last in their vegetation). Shot: kr_mistcup_a.jpg (devscripts/mistcup_shots.txt).
- Pass 61 (claude/roshar-pass61-misted-windward): the windward (east) side.
  - Canon: storms are harsher on the range's eastern side.
  - Ours (feature `misted_scour`, a disk; placed where misted_mountains lies within 1280 blocks to the west): the
    eastern foothills' moss and soil are scoured to bare stone, gravel, andesite, cobble and tuff, five patches per
    chunk. The lee foothills by Shinovar stay green.
  - Shots kr_misted_windward_a.jpg and kr_misted_lee_a.jpg (devscripts/misted_windward_shots.txt).

## Mist dells (pass 90, 2026-12-22)
`misted_mist_dells` is the Misted foothills' second sub-biome. The idea is ours, taken from the range's name: damp
hollows where the mist lies. Pale mistcups grow thick there (`mistcups_dells`, count 7), rockbuds grow in fields, rock
moss covers 40% of the ground, and no Shin trees stand. Portrait at (-57328, 7008), added to
devscripts/biome_portraits_7.txt: /mnt/project-files/stormlight/regions/kr_biome_misted_mist_dells_s.jpg.

## Sub-biome: Misted runoff rills (pass 124, 2026-12-22)
- Canon: the Misted Mountains break the highstorms, which drop their rain on the eastern slopes. The rills are our guess.
- `misted_runoff_rills` (weight 18): stony slopes cut by dry runoff rills (`misted_rills`, three drain cracks a chunk),
  no trees or plain grass, mossy boulders kept, cobblestone over 20% of the ground.
  Portrait: regions/kr_biome_misted_runoff_rills_s.jpg. The three sibling portraits had moved out of their biomes;
  all were moved back and re-shot.

## Dewspire (pass 180, ours)
A storm-proof plant for the Misted open slopes: a slim dark core with five little silvery cups stacked up it, smaller toward the top, that drink the mountain mist; before a storm the cups telescope down into each other and leave a hard stub. Patches of 40 tries, two a chunk. Block stormlight_archive:dewspire (RockPlantBlock), drawn texture, GameTest dewspiresRiseOnTheMistedSlopes. Shots: /mnt/project-files/stormlight/regions/kr_dewspire_close_b.jpg, kr_dewspire_field_b.jpg
