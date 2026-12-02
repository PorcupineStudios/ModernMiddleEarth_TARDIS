# API: block and entity recorders, paradox, echo items, time energy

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

## Entity recorder (`record/EntityLog`)
- `EntityLog.get(server)` (saved data `ringbearer_entities`, sealed files `data/ringbearer_entities/`): where every
  living entity was, sampled every `recorder.entitySampleTicks`, kept when it moved `entityMinMove` or every
  `entityKeepAlive` ticks, with a snapshot of its data every `entitySnapshotTicks`; also when it appeared, left or died.
  Players keep only their name. API config `recorder.recordEntities` and `recorder.entity*`.
- What is recorded: every `LivingEntity`, plus entity types tagged `ringbearer_api:recorded` and anything a
  `RegisterProvidersEvent.recordedEntity(entity -> ...)` predicate accepts; never types tagged
  `ringbearer_api:unrecorded`, and never copies (persistent tag `ringbearer_api:original` = the original's uuid).
- Questions: `at(dim, x, z, radius, tick)` (who was round there then, with where they stood and their snapshot) and
  `livesOn(dim, uuid, x, z, after)`. Past worlds show these creatures (`tardis/time/PastEntities`).

## Paradox (`paradox/`)
- `Paradox.get(server).judge(server, action)` prices a `ParadoxAction` (kinds `BREAK`, `PLACE`, `TAKE`, `DRAIN`,
  `KILL`, `ALIGNMENT`, `CARRY` or your own id) made by a player in a `Past` (`Providers.pastOf(player)`); it adds the
  points to that past's meter and returns an `Outcome` (`refused()` = don't do it).
- Add a rule: `RegisterProvidersEvent.paradoxRule((action, settings) -> Verdict)`; answer `Verdict.FREE` when nothing
  to come depends on it. The built-in `BlockRules` read the recorder. `KILL`'s subject is
  `ParadoxAction.killSubject(entity)` (`type|uuid[|named]`; the entity is still in `action.level()` while judged).
  Example: `lotr/time/LotrParadox`. `ParadoxEvent` lets anything change or refuse the points (the TARDIS's damper
  and safe travel switch: `tardis/time/TimeTools`).
- `EntityRules`: killing a copy whose original the entity recorder shows living on is priced by `kills`
  (`creature`, `someone` for a named or owned one, `past_self` for a player's stand-in, persistent tag
  `ringbearer_api:past_self`).
- Echo items (`Echoes`, component `ringbearer_api:echo`): the mod running a past marks duplicates with
  `Echoes.mark` / `markTaken`. They glint and can't be built with. `Echoes.carryHome(player, past)` (call it as a
  traveller leaves a past) prices them as `CARRY` (their value times `echoes.carry`) and starts their fade
  (`echoes.fade` ticks); faded echoes vanish from inventories, ender chests, opened containers and the ground. If
  `CARRY` is refused they stay behind.
- Points: `data/ringbearer_api/ringbearer/paradox/settings.json` (`/reload`).

## Ages
Named spans of history per timeline, begun by time or story: `api/docs/ages.md`.

## Time energy (`time/TimeCharge`, `ApiComponents.TIME_CHARGE`)
- Any item holding the `ringbearer_api:time_charge` component (tier, energy, capacity) is time energy; also tag it
  `ringbearer_api:time_charged` (and `/tier_<n>`). Spend with `TimeCharge.take(inventory, tier, amount)` after
  checking `total`. Made by LOTR's charge cells; spent by the TARDIS's costs and trip fuel.
