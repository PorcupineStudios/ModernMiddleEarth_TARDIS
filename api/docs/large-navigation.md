# Large creature navigation

Read when touching the API's `navigation/` (`SizeProfile`, `LargeNavigation`, `PathSync`, `Steering`) or a
`data/<ns>/ringbearer/navigation/*.json` file. The plan: `docs/plans/large-creature-navigation.md` (phase 1 built
2026-12-05).

- **Profile** (`SizeProfile`): `data/<ns>/ringbearer/navigation/<entity>.json`, named after the entity type, reloads
  with /reload: `min_height` (blocks tall from which it applies, so small ones walk like any mob), `step` (blocks it
  steps up at its type's size; grows with its scale, as a modifier on its step height), `crush` (a block tag it walks
  through and breaks), `turn` (degrees a tick), `sync_path`.
- **Navigation** (`LargeNavigation`, returned from the mob's `createNavigation`): vanilla's ground navigation, plus while
  the profile applies: crushable blocks are open in its paths and it breaks those in its way (at most 6 a tick, only
  under `mobGriefing`; with the rule off they stay solid in its paths), and its path goes to watching clients.
- **Fixes to vanilla for wide mobs** (2026-12-18, `LargeNavigation`): vanilla plans a wide mob's path for a footprint
  whose corner is under the mob (half its width off toward +x +z), so paths began with a diagonal lurch and ended
  beside the goal; the start and goal nodes are now the footprint centred on the body (`Evaluator.getStart`,
  `getTarget`). A node counts as reached when the body's middle is within half its width of the spot it walks to, or
  once the body is past it on the way to the next (vanilla measured from the node's corner block, so a wide mob going
  -x or -z hovered at the far edge). Stuck (under 0.75 blocks in 60 ticks): re-path, then back off and re-path, then
  give up the path. `PathSync` sends the spots the body walks to (it sent block centres, up to 1.5 blocks off for a
  three-wide mob, so the client steered beside where the server walked it).
- **Steering** (`SteeringMoveControl`, the mob's `moveControl`): pure pursuit (Coulter, "Implementation of the Pure
  Pursuit Path Tracking Algorithm", CMU-RI-TR-92-01, 1992). It heads for a point about its width along the path
  (not cutting across drops or climbs), turns at most `turn` a tick, slows from full speed at 30 degrees off to a
  shuffle past 100 (it turns on the spot), and eases in at the end. Vanilla's turned 90 degrees a tick at each node and
  walked at full speed sideways, which the rig's feet couldn't follow.
- **Profiles by name** (`SizeProfile.Named`): a mob whose entity type is many creatures names its own profile; LOTR's
  rigged NPCs use their NPC type (`data/lotr_port/ringbearer/navigation/mumak.json` etc., crushing
  `#lotr_port:large_creature_crushes`). `applies` uses the mob's real height (rig and scale state included).
- **Client steering** (`PathSync`, `Steering`): the client walks the body along the path at the speed it sees the mob
  go, turning no faster than `turn`, and pulls it 12% a tick toward where the server says it is (snapping beyond 4
  blocks). Vanilla otherwise slides a remote mob straight to each position update, which makes a big body lurch at
  corners. A mob forwards `lerpTo` (skip vanilla's when `Steering.lerpTo` returns true) and the start of `aiStep`
  (`Steering.step`) on the client.
- Used by: LOTR's mûmak, stone giant, dragon, Great Goblin and spiders over 1.5 blocks; chulls over two blocks tall (`data/stormlight_archive/ringbearer/navigation/chull.json`, tag
  `#stormlight_archive:chull_crushes`).
- Tests: Stormlight's `bigChullCrossesBouldersAndCrushesAHedge` (a 2.1-block chull steps over boulders and crushes a
  hedge of leaves to reach the far side) and `bigChullPathsStayCheap` (100 paths within 2 s).
- **Routes that climb** (`RoutePlanner`, `LevelVoxels`): for climbers, when the walking path can't get there. A* over
  the spots its body fits (footprint `width`, `height`), with three kinds of move: walk (8 ways, steps up to `step`,
  drops up to `drop`), climb up a face head first (to the first top within `climb` with room to come over: `landing`
  blocks of floor, and the face clear of overhangs a body's height out, leaning out up to 3 blocks over ledges), and
  go down a cliff head first (to a floor within `climb`, with room straight ahead to level out). Costs per block of
  climb (`climbCost`, `downCost`) make it walk round when a ramp is near. If the goal can't be reached it returns the
  nearest spot. Pure Java (`Voxels` is any solid-block lookup), so the same code runs in the game, in
  `api/tools/rig_course/Roam.java` (random trips on real Shattered Plains terrain, each scored for reaching, getting
  stuck, knee snaps and head-in-rock) and in `RoutePlannerTest`. The chasmfiend follows one with
  `ChasmfiendRoute` (tuning `route_*` in `fauna/chasmfiend.json`; GameTest `aChasmfiendRoutesUpACliffToItsPrey`).
- **Crawling on any rock** (`SurfaceWalker`, 2026-12-18): a surface follower for climbers (after PhilS94's
  wall-walking spider and Sumo Digital's Spyder): each tick it casts a spread of rays round its belly (voxel DDA on
  `Voxels`), turns its up toward the weighted mean of the faces it hits (at most `tiltRate` a tick) and holds
  `height` off the plane through the hits. A face rising less than `step` with no rock a step up is read as a bump
  and walked over flat. With no rock under its belly or just ahead (an edge, a roof's lip) it pivots round the edge.
  Out comes Minecraft yaw, pitch and roll, continuous tick to tick, for `RigHost.rigTilt`. The chasmfiend's wall
  crawl uses it (`crawl_step`, `crawl_tilt_rate`, `crawl_turn_rate`): to the wall, up it head first, along it toward
  the goal (sideways, over bumps, up steps, under an overhang upside down), then down head first.
  `SurfaceWalkerTest` (flat, up a wall and over, onto a ceiling, big steps, sideways) and
  `api/tools/rig_course/Surface.java` (a made-up rough course: boulders, a rough cliff, ledges, big steps, a cave
  roof) film it with the real rig. The route planner doesn't plan ceiling moves yet.
- **Flat things on block faces** (`FaceWalk`, 2026-12-23): for what has no body (Stormlight's Cryptics): a point and a
  heading go straight on over the faces of blocks, up at a wall and over at an edge; `nearest` finds the face to take hold
  of. The client lays a drawing's lines with the same walk, so it bends round corners. `FaceWalkTest`.
- Not built yet (later phases of the plan): the coarse height field for huge creatures (over 6 blocks), flight, long
  trips on a worker thread.
