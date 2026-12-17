# Large creature navigation (plan, 2026-12-05; phase 1 built the same day, `api/docs/large-navigation.md`)

Pathfinding and movement for creatures from about 2 to 30 blocks: chulls up to 3 blocks, chasmfiends (Stormlight),
dragons, stone giants and big ents (LOTR). Shared by every mod, so it lives in `api` (`navigation` package), like the
other shared systems. LOTR's rigs (`api/docs/rigs.md`: IK legs on the real ground, body tilt, multipart hitboxes) stay
the look and the hitboxes; this plan is where the creature goes and how its body moves there.

## Why vanilla fails
- Vanilla's `WalkNodeEvaluator` paths on the one-block grid and checks the creature's whole box at every node
  (ceil(width)^2 x height columns). For a 6-wide creature that is slow, and the strict fit rejects almost every
  forest, village and broken slope, so the path fails or hugs open ground.
- One-block steps: a giant stops at a two-block ledge it should walk over, and a fence stops a dragon.
- The collision box: one huge AABB snags on every block corner; vanilla can't climb out of it.
- Search cost grows with the area, and paths run on the server thread.

## The design

### 1. Size profiles (data)
`data/<ns>/ringbearer/navigation/<entity>.json`, reloadable: `width`, `height`, `step` (blocks it walks up),
`drop` (blocks it will step down), `climb` (walls: none, rough, any; chasmfiends and spiders climb), `swim` (max water
depth it wades; deeper it swims or avoids), `fly` (none, hover, glide), `turn` (degrees per tick), `crush` (a block
tag it walks through and breaks under `mobGriefing`, e.g. leaves, plants, fences, glass panes; its own tag per
creature so ents don't crush trees), `avoid` (tags it won't enter: lava, Roshar's beads). A creature that grows (the
chull's molting) scales its profile by its size.

### 2. Three tiers, by size
- **Small (under 2 wide):** vanilla navigation, unchanged.
- **Large (2 to 6):** a clearance grid. A path on blocks, but each cell knows its free space (how wide and tall a
  creature fits there, from the surface up), so the check is one lookup, not a box scan. Crushable blocks count as
  free; steps up to `step` are fine.
- **Huge (over 6) and flyers:** a coarse 2.5D height field: cells of 2 to 8 blocks (a quarter of the width), each with
  ground height, headroom and water depth. A* over cells with costs for slope, water and crushing. The creature
  ignores detail below its step size (walks over boulders, trees it may crush) and only routes around cliffs, deep
  water, chasms and real walls. Flyers path in 3D over the field at an altitude band above the ground, with raycasts
  for spires and cliffs, and pick landing cells by flatness and size.

### 3. The terrain cache
- Per level, per chunk: the surface from the chunk's `MOTION_BLOCKING` heightmap, plus a short scan for overhangs and
  headroom only where needed (the Shattered Plains' lips, caves, forests). Built on demand, kept while the chunk is
  loaded, dirtied by block changes (`BlockEvent`, `ChunkEvent.Load/Unload`) and rebuilt lazily.
- Paths are worked out on a worker thread from an immutable snapshot of the cells they touch, and handed back to the
  server thread. Requests are rate limited per creature, and a budget per tick caps how many are worked out.
- Long trips are hierarchical: a chunk-to-chunk route first (portals between chunk regions, like the colony's
  cross-dimension pathing in `docs/plans/ring-realms.md`), then the fine path chunk by chunk as it goes.

### 4. Moving the body
- **Steering instead of node hopping:** follow the path with a look-ahead point (pure pursuit), accelerate and brake,
  turn no faster than `turn`. Big creatures swing wide, not snap.
- **A core collision box:** the torso's footprint, smaller than the full creature, plus the rig's part hitboxes for
  being hit and stood on. The core's height follows the ground under the feet (the rig's IK already plants them), so
  it doesn't snag on block corners.
- **Crushing:** blocks of its `crush` tag in its way break (drops and sound) when `mobGriefing` is on; otherwise they
  count as solid in the path.
- **Climbing (chasmfiends):** wall cells are a separate layer: a chasmfiend paths up a chasm wall as nodes on the face,
  with the body turned to the wall. The rig's feet grip the wall the way they grip the ground.
- **Stuck recovery:** no progress for a while and it re-paths, then backs off and turns, then (huge creatures with
  `mobGriefing`) breaks through.

### 5. API
- `api/navigation`: `SizeProfile` (from data), `TerrainField` (the cache, per level), `LargeNavigation`
  (a `PathNavigation` a mob returns from `createNavigation`), `SteeringMoveControl`, `NavigationDebug` (draws paths
  and cells for operators).
- A mod uses it by giving its entity a profile file and returning `LargeNavigation` and `SteeringMoveControl`, so no
  mod depends on another.

## Phases (each with its GameTest)
1. Profiles, the clearance grid and `LargeNavigation` for large creatures. Test: a 3-block chull crosses a field of
   1-block boulders and gets round a wall; 100 path requests within a time budget.
2. The height field and huge tier, steering, core box, crushing. Test: a 10-wide test creature walks through a forest
   (crushing leaves with mobGriefing on, routing round trunks with it off) and down a staircase of 3-block ledges.
3. Climbing. Test: a chasmfiend climbs out of a 40-deep Shattered Plains chasm onto the plateau.
4. Flight (dragons, skyeels). Test: a dragon flies to a target over a mountain and lands on a flat cell.
5. Hierarchical long trips and the worker thread. Test: a path across 2,000 blocks without a server-thread spike.

## Open questions
- How much a huge creature may break, beyond `mobGriefing` (a separate gamerule or config for giants)?
- Should ridden creatures (a howdah on a chull or mûmak) use the same steering, with the rider giving the target?
