# TARDIS: the Regenerator (rebuilding an interior in place)
Read when: regenerating interiors, players' blocks in the way, the red outlines, `interior/Regenerator`, `net/RegenNet`,
`client/RegenScreen` / `RegenHighlights`, `/tardis regenerate`.

Kayla 2026-12-10: "a way to regenerate interiors without deleting player placed blocks. If a player block blocks a
regeneration attempt it should be highlighted red so players know which block to move. force-regenerate should be
allowed, deleting items replaced."

- How: a job builds the interior afresh in the scratch plot (`interior.regenerator.scratch_plot`, default -4096, no
  TARDIS has it) with the code that built it (`Interiors.build` with the tuning's console room, `Rooms.rebuild`,
  corridors), then compares it with the real plot over the box all of it fills (`Regenerator.box`: console room +
  one grid cell round it for the hallway stubs, every room's `Grid.box`, every corridor cell), `blocks_per_tick`
  cells a tick (phases CLEAN scratch, BUILD, COMPARE, PAY, APPLY, TIDY). One job at a time, queued.
- A real cell takes the fresh block if it is air, replaceable, the same block in another state (not with a block entity
  or an `open` state: consoles, doors keep theirs), or the interior's own (tag `tardis_rb:regenerates` + the hull's
  blocks). Otherwise it is a player's: kept where the fresh build has air, IN THE WAY where it has a block.
  Create blocks in the Create room are not in the tag, so a player's andesite casing is never taken for the room's.
- Modes: Check (counts, names blockers), Regenerate (does nothing while anything is in the way; names them),
  Force (replaces blockers; a container's items are cleared and its block entity removed first, so nothing drops).
  Cost: `per_block` of `energy` per changed block (main.json: 0.05 artron), paid before applying. Players left inside a
  new block go to the spawn point.
- Client: Repairs screen "Regenerator" button or `/tardis regenerate [check|force]` (crew inside, feature
  `tardis_rb:regenerator`: rooms level 1). Blockers come back in `RegenNet.State`; `RegenHighlights` outlines them red
  with a faint red fill (vanilla `lines` / `debugFilledBox`, depth-tested) for `highlight_seconds`.
- Known: the scratch build and its clearing go through the block recorder like any block change.
- Tests: `gametest/RegenTests` (rebuilds a lost wall, keeps planks in open floor, a second check finds 0; a chest in the
  wall blocks, is named, force replaces it and no diamonds drop). Shots: `TARDIS_RB_REGEN_PREVIEW=1` runs
  `client/RegenPreview` (`regen_*.png` in `run/screenshots`).

## Versions (2026-12-10)
Kayla: "the whole point is to be able to select between each version (original, broken, create)". Tuning
`interior.versions` lists them (`progression/InteriorVersion`: id, name, room, console_style, console_shell; defaults
original = Capaldi room, broken = wreck, create = Create). Each TARDIS keeps its version in module `tardis_rb:interior`
(`Interiors.version/setVersion`); `Interiors.room(t)` and `consoleShell(t)` replace the global tuning room wherever a
TARDIS is known. The screen has a row of version buttons; `/tardis regenerate <version> [check|force]`. A run builds
the chosen version's room in the scratch plot; cells the old version's template placed count as ours, so swapping
rooms never needs force unless players built there. GameTest `regeneratingIntoAnotherVersionSwapsTheConsoleRoom`.
