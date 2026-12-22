# The Great Library (`creature/vashta/library`)
Read when: the task touches the Library structure, its rooms, lights, nodes, vault, core or reader's ticket.
Design and reasons: `docs/plans/great-library.md`. The creatures: `vashta-nerada.md`.

## Map
- `LibraryContent.register` is its one call from `TardisRB`. The creatures' package doesn't refer to it; it plugs in
  through `Hives.PLACES` (a place that says what hive it holds) and `SwarmSuit.expedition`.
- `LibraryPlan` (layout, no Minecraft) -> `Library` (a plan at a place: where every lamp, shelf and desk is) ->
  `LibraryStructure`/`LibraryPiece`/`LibraryRooms` (building it) and `Libraries` (playing it).
- `LibraryTalk` is what nodes and the core say; `LibraryNet` pages go to `client/PageScreen`.
- Everything under `assets` and `data` but `settings.json` is written by `tools/library_art.py`, names too: it reads
  each line's English fallback out of the Java. Run it after changing a line.
- `/great_library build [seed] | info | lights | talk | wake | reset` (op).
- Tests: `LibraryTests` (batch `great_library`; builds whole libraries and walks them), JUnit `LibraryPlanTest`.
- `tools/library_world.py` finds and generates one in a normal world; `tools/library_shots.py` takes pictures of it.

## Pitfalls
- While the world is being made, block entities have no level: `SignBlockEntity.setText` crashed generation. Load them
  from a tag. `/great_library build` and the tests don't show this, only `library_world.py` does.
- Check the biome before measuring the ground in `findGenerationPoint`: without it one search took over a minute.
- The hall's piece is added last and builds the stairs down into the atrium's rooms, so it must stay last.
- Changing how `LibraryPlan` draws its random numbers changes libraries already in worlds: their desks and shelves would
  be looked for in the wrong rooms. Add draws at the end, or give the piece a layout version.
