# Chases out of goblin towns (2026-12-02)

Aaron: "while you try to escape the goblin towns the goblins chase you like in the chase scene". The design and every
number: `docs/plans/goblin-town-chase.md` (repo root). Code: `npc/chase/`.

- **Data:** `data/<ns>/chases/<name>.json` (`ChaseDef`, `CodecJsonLoader` "chases", reloads). `goblin_town.json` runs
  in `lotr_port:goblin_town` and `lotr_port:goblin_towns`, zones `town`, `throne`, `landing`, `tunnels`, way out the
  plan's `back_door` doorway.
- **Where:** `ChaseArea` says which zone a block is in (null: out) and where the ways out are. `ChaseArea.of(level,
  def, pos)` finds the delve plan holding a block (THE town only within 3000 blocks of its anchor, as `ThroneKings`
  does, since making its plan takes a while); `ChaseArea.box(...)` is a box for scripts and GameTests.
- **Hooks:** `Chases.start(player, reason)`, `Chases.start(level, def, area, players, reason)`, `Chases.stop`,
  `Chases.of(player)`, `Chases.in(area)`; `ChaseEvent.Start` (cancellable) / `Wave` / `RunnerOut` / `BridgeCut` /
  `End`; `/lotr_chase start|stop|wave|cut|mend|info`. Automatic starts: `BossFightEvent.End` KILLED for a boss in
  `after_boss` (Middle-earth only), and `alarm_kills` kills (`LivingDeathEvent`, Middle-earth only; `Chases.alarmKill`
  is the same count for tests).
- **`Chase`:** runners (each with its own `ServerBossEvent`, progress = how near the nearest way out is), waves of
  pending spawns, hunters tagged `lotr_port:chase` (no drops or XP, no fall damage through `LivingFallEvent`, discarded
  if they load with no chase). Spawn spots: `findSpot` (ahead along the runner's movement, else towards the way out,
  else their look; out of sight preferred), `spawnAt` (style RUN or DROP by height), `climbAt` (up a deck's edge,
  the boss horde's `horde_climb` state, so `ShapedModel` draws the climb). `PursueGoal` (priority 0, not for archers or
  ranged NPCs): slot round the runner, catch-up speed, leap down, pounce. `assign()` every 10 ticks spreads hunters
  over runners (`max_per_target`); `giveUp()` drops ones far behind once nobody sees them.
- **`BridgeCuts`:** `findAhead` scans every other column within `max_distance` for a `deck` block ahead (dot > 0.35)
  and floods it with its `with` blocks (26 neighbours, at most `max_blocks`); `cut` queues it for `warn_ticks`
  (chips, sounds), `part` turns each half into block displays hinged at its end (top of the end's deck block) and
  swings them through `swing`; `mend`/`mendAll` put the blocks back where still air. Saved as `lotr_port_cut_bridges`
  (Codec, `data_version` 1); bridges being hacked at aren't saved (they're still whole).
- **GameTests:** `gametest/ChaseTests` (6, each in its own batch): hooks, run-down, leap and climb, bridge cut and
  mend, escape, alarm.
- Not yet run in the real town (CI's GameTests use a box): the numbers want a play-through there.
