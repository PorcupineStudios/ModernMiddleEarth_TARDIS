# TARDIS: time travel

Read when: touching `time/TimeTravel`, `time/TimeCommand`, the console's time controls
(`ConsoleControls.targetTick`) or the `time_travel` feature. Design and review: `docs/plans/time-travel.md`; adding
state that changes in the past: `api/docs/time-layers.md`.

- **Who is where** (`time/TimeTravel`, saved `tardis_rb_time`, `dataVersion` 1): per traveller a `Visit` (the moment
  arrived in, the present's tick then, their TARDIS). The past runs on as the present does: their moment is
  `moment + (now - since)`. Registered as the shared API's `TimeProvider`; every trip is logged (`tardis_rb:time_shift`).
- **Going** (`TimeTravel.send` / `home`): records the visit, then `TimeLayers.shift` runs every layer (the clock, and
  whatever other mods registered: LOTR's weather and alignment). A moment within `time_travel.present_within` (100)
  ticks of now, or later than now, is the present.
- **By TARDIS** (`JumpEvent.Arrived`): everyone aboard, and everyone travelling with that TARDIS, goes to the moment
  the console's time controls aim at, if the `tardis_rb:time_travel` feature (data `feature/time_travel.json`,
  milestone `vortex_drive`) is unlocked; otherwise to the present with a message.
- **Aiming** (`ConsoleControls.targetTick(server, console)`): time units with `"clock": true` in `tuning/main.json`
  (days, hours) count back on the world's clock (`WorldClock.gameTimeAt`), so "3 days ago" is three dawns back
  whatever the days' lengths (LOTR's 48000-tick, seasonal days); other units count game ticks.
- **Commands** (`/tardis time`, ops): `ago <ticks>`, `days <n>`, `at <tick>`, `home`, `where` (lists each layer's line
  about the moment, `TimeLayers.describe`).
- Not built: blocks and entities of the past (the world is the present's), paradox, fuel costs, the future.
- GameTests `TimeTravelTests`: a player goes back and comes home (provider, layers, log); the history log's segments.
