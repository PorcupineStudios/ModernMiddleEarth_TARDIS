# Highstorm shelter: the storm shadow map (2026-12-17)

Aaron asked (2026-12-16) to go deep on highstorm protection, the core of Roshar: strong performance and new gameplay.
His idea: a map of how protected each place is, made with the terrain and updated when blocks change, with walls'
protection worked out and storms able to destroy weak builds, as in the books. The full design, with canon sources,
is the Claude Doc "Highstorm shelter: the storm shadow map" (https://claude.ai/artifact/CuRnehHSj4cpKxKg8fXLpS);
this is its summary, Aaron's answers and what is built. How the storm plays otherwise: `highstorm-gameplay.md`.

## The idea
Each column holds one height, its **lee line**: the storm is a sun low in the east, and the lee line is the slope of
the shadow behind anything solid. A point under it is sheltered, a point above it exposed. One height answers every
level of the column (cellar, ground floor, roof), comes out of one east-to-west pass like light propagation, and
every system (players, mobs, plants, crem, debris, destruction) reads it with one lookup.

## The sweep (built)
- **Top** of a column: one above the highest block that stops the wind. A block stops it if its collision shape
  covers half its east face, or it is in `#stormlight_archive:storm_blocking`; never leaves or
  `#stormlight_archive:storm_passes` (fences, panes, bars, scaffolding, barriers).
- **Slope lee** from the east: `S(x) = max(T(x+1), min(S(x+1) - k, max(S(x+1, z±1)) + wrap))`. k 0.25 (four blocks
  of lee a block of height). The wind wraps round thin things: a lone pillar's lee fades within ~3 blocks, a wide
  wall keeps its whole lee.
- **Basins** (the skim rule): `E` and `W` are the high ground east and west, each fading `2 * skim_ratio` a block;
  between two rims the wind skims over, so the lee is at least `min(E, W) - 1`. With `skim_ratio` 0.1 a 100-wide
  crater needs rims ~13 high to shelter its middle, a 300-wide one ~33.
- **Lee line** = `max(S, min(E, W) - 1)`. Exposure of a point = 1 at or above it, 0 `full_depth` (1 block) under it,
  measured at the middle of a body, so crouching hides more.
- **Under cover** (something that stops the wind over the head), short rays east at feet, body and head
  (`doorway_blocks` 6): a ray that reaches the open lets in as much storm as is out there. An east doorway is a
  draught, a west door and a back room are calm.
- **Height**: above the lee line the wind's push grows by 1 for every 32 blocks, up to 1.5x.
- Numbers: `data/stormlight_archive/stormlight/shelter.json` (placeholders to tune against the world, Aaron).

| Shape (default tuning) | Measured (JUnit `LeeFieldTest`) |
|---|---|
| 4-high wide wall, standing player | full shelter 9 blocks behind, some to 13 |
| 8-high lone pillar | lee only right behind it; under 1 block 3 behind |
| 100-wide crater, rims 13 / 8 | lee line at its middle 2.2 (sheltered) / 0 (open) |

## Performance (built, measured)
- Rebuilt from the blocks when a chunk loads, never saved: reading it is cheaper than storing it. ~3.5 KB a loaded
  chunk (top as shorts; S, E, W as floats).
- Block changes: a mixin at the end of `LevelChunk.setBlockState` (`mixin/LevelChunkShelterMixin`) checks whether the
  block's "stops the wind" flag changed and the column's top moved; only then the chunk is marked dirty. Dirty
  chunks are recomputed at the end of the world's tick (`chunks_per_tick` 64), and a chunk whose edges changed marks
  the neighbours that read them. S and E only depend on columns east, W on columns west: no cycles.
- An audit re-reads 1 random column per chunk a second (edits that skip setBlockState); `/stormlight lee rebuild`.
- Measured 2026-12-17 on a dedicated server, Roshar round Kholinar, 1,296 chunks force-loaded: reading 28 us a chunk
  (36.6 ms for all), recomputes ~19 us each (2,625 to settle on load, 50 ms in all, spread over the ticks). A stone
  wall 31 high and 101 wide filled in at once: 383 recomputes, about 2 ms over a few ticks; removing it the same.
  JUnit: 1,024 chunks built and settled in 34 ms.

## Aaron's answers (2026-12-16)
1. **Storms break builds:** yes, on by default, with a game rule to turn it off.
2. **Lee length:** k = 0.25 as a placeholder, tuned later. Concern: craters would have to be very deep. Answer: the
   skim rule above.
3. **Crem:** endless build-up is impractical, and a height cap would just be reached everywhere. Design now: natural
   ground holds at most 2 layers, which set into the block under them (colour, not height); banks against a face
   self-limit as a ramp (steeper than 1:1 is scoured) and harden into a buttress; only traps on builds (doorways,
   gutters, roofs) keep collecting.
4. **Roof collapse from crem drips:** yes, with the same sturdiness tiers as destruction (timber 4 drips, masonry 8,
   storm-proof 12).
5. **Chests:** not destroyed; exposed containers get crem-logged and must be scraped or broken, on the player's terms.
6. **Claims:** never protect from storms, no option.
7. **Everstorm:** reserve it, don't build yet; reserve the clash of the Everstorm with a highstorm too (a second
   direction swept from the west).

## Not built yet (from the design, in order)
Sleep refused under the storm, sphere cages by exposure, fires out, wind sound by exposure; destruction (tiers,
bracing, per-chunk pass as the wall crosses, wreckage downwind, game rule); crem (layers, scouring, sealing, drips,
crem-logged containers, catch-up); fauna seeking cover and plants by lee depth; worldgen `in_lee` placement and lait
variants (the terrain layer from `RosharMap.surfaceAt` is already the fallback for unloaded neighbours); the
Everstorm's west sweep. The open-ground death time (~28 s) was not re-timed: open ground still reads exposure 1, and
only the push grows (~5% at head height).
