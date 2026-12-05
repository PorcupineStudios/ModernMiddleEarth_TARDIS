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
- **Client steering** (`PathSync`, `Steering`): the client walks the body along the path at the speed it sees the mob
  go, turning no faster than `turn`, and pulls it 12% a tick toward where the server says it is (snapping beyond 4
  blocks). Vanilla otherwise slides a remote mob straight to each position update, which makes a big body lurch at
  corners. A mob forwards `lerpTo` (skip vanilla's when `Steering.lerpTo` returns true) and the start of `aiStep`
  (`Steering.step`) on the client.
- Used by: chulls over two blocks tall (`data/stormlight_archive/ringbearer/navigation/chull.json`, tag
  `#stormlight_archive:chull_crushes`).
- Tests: Stormlight's `bigChullCrossesBouldersAndCrushesAHedge` (a 2.1-block chull steps over boulders and crushes a
  hedge of leaves to reach the far side) and `bigChullPathsStayCheap` (100 paths within 2 s).
- Not built yet (later phases of the plan): the coarse height field for huge creatures (over 6 blocks), climbing walls
  (chasmfiends), flight, long trips on a worker thread.
