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
- Loops (Kayla 2026-12-02: "detect create and redstone loops"; `record/LoopFinder`, `BlockLoop`): a block that
  changes in a cycle (redstone clocks, Create machines, deployer farms) is kept as one loop: its cycle of states, a
  period (fractions allowed), each step's offset, the actor and block entity data per step, and the beats seen.
  - As changes come in: each block's changes are settled once per tick (a wire flickering through powers in one
    tick is one change). A block that changed recently is watched (`loopTrackers` at most); once the same cycle of
    up to `loopMaxSteps` states repeats `loopConfirmCycles` times, every change continuing the previous one, same
    actor and data each time round, and every change within `loopJitter` ticks (or `loopJitterShare` of the period)
    of a steady rhythm, its changes become a loop. The loop then takes each change that keeps time and ends at the
    first that doesn't (a player stepping in, the machine stopping, a new speed); that change is recorded normally
    and the block is watched afresh.
  - At quiet times (average tick under `loopSweepBusyMs`, `loopSweepMicros` a tick): loops that missed a beat are
    closed, idle watchers dropped, and loops the watchers missed are folded out of the changes in memory and then
    out of every sealed file not yet looked over (rewritten with its loops; the index marks it `swept`).
  - Reading: `changes(dim, chunk, from, to)` lists a loop's beats as ordinary changes, at most `loopExpandMax` per
    loop (past that the first and last in the stretch, which is enough for the block at any moment), so ask about
    "up to the moment" and "after the moment" separately, as `PastChunks.fill` does. Replayed beats may be a tick or
    two off (within the tolerance); the states and their order are exact.
  - `/recorder stats` and `/recorder sweep` (operators). Tests: JUnit `LoopFinderTest`, GameTests
    `RecorderLoopTests` (a real observer clock; a 13 1/3-tick machine cycle by a fake player, ended by a player; the
    sweep finding a loop with no room to watch).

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

## Player sessions
`HistoryRecorder` logs `ringbearer_api:joined` and `left` (data: player UUID, name) for every login and logout, so a
timeline can show who was on when (the TARDIS's timeline screen).

## Ages
Named spans of history per timeline, begun by time or story: `api/docs/ages.md`.

## Time energy (`time/TimeCharge`, `ApiComponents.TIME_CHARGE`)
- Any item holding the `ringbearer_api:time_charge` component (tier, energy, capacity) is time energy; also tag it
  `ringbearer_api:time_charged` (and `/tier_<n>`). Spend with `TimeCharge.take(inventory, tier, amount)` after
  checking `total`. Made by LOTR's charge cells; spent by the TARDIS's costs and trip fuel.
