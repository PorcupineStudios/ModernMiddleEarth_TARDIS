# API: block recorder, paradox, time energy

Read when: a mod changes blocks in ways the recorder should know about, adds a paradox rule, or makes or spends time
energy. Design and status: `docs/plans/past-worlds-and-paradox.md`, `docs/plans/half-life-ores.md`.

## Block recorder (`record/`)
- `BlockLog.get(server)` (saved data `ringbearer_blocks`): every block change in a recorded dimension, through a
  `@WrapMethod` on `LevelChunk.setBlockState` (`mixin/LevelChunkRecordMixin`). Nothing to call for ordinary changes.
- Who did it: `BlockActors` claims changes for players and entities on break, place and explosion events. A mod that
  changes a block for a player some other way calls `BlockLog.get(server).claim(level, pos,
  BlockActors.actor(player))` just before the change (as LOTR's charge cell does), or the change counts as natural.
- Questions: `changes(dim, chunk, from, to)`, `firstChangeAfter(dim, pos, tick)`, `firstChangesAfter(...)`.
- Leave a dimension out with `RegisterProvidersEvent.unrecorded(dim -> ...)` (TARDIS interiors and past worlds are).
  Settings: API config `recorder.*`.

## Paradox (`paradox/`)
- `Paradox.get(server).judge(server, action)` prices a `ParadoxAction` (kinds `BREAK`, `PLACE`, `TAKE`, `DRAIN`,
  `KILL`, `ALIGNMENT`, `CARRY` or your own id) made by a player in a `Past` (`Providers.pastOf(player)`); it adds the
  points to that past's meter and returns an `Outcome` (`refused()` = don't do it).
- Add a rule: `RegisterProvidersEvent.paradoxRule((action, settings) -> Verdict)`; answer `Verdict.FREE` when nothing
  to come depends on it. The built-in `BlockRules` read the recorder. `KILL`'s subject is
  `ParadoxAction.killSubject(entity)` (`type|uuid[|named]`; the entity is still in `action.level()` while judged).
  Example: `lotr/time/LotrParadox`. `ParadoxEvent` lets anything change or refuse the points.
- Points: `data/ringbearer_api/ringbearer/paradox/settings.json` (`/reload`).

## Time energy (`time/TimeCharge`, `ApiComponents.TIME_CHARGE`)
- Any item holding the `ringbearer_api:time_charge` component (tier, energy, capacity) is time energy; also tag it
  `ringbearer_api:time_charged` (and `/tier_<n>`). Spend with `TimeCharge.take(inventory, tier, amount)` after
  checking `total`. Made by LOTR's charge cells; spent by the TARDIS's costs and trip fuel.
