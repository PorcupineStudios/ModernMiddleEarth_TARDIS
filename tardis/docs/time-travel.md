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
- **Past worlds** (`time/PastWorlds`, `PastChunks`; design and status `docs/plans/past-worlds-and-paradox.md`): a
  TARDIS landing in the past puts its crew in a runtime level per source dimension (`tardis_rb:past/<crew>_<origin>/
  <ns>/<path>`) built from the shared API's block recorder; portals and dimension changes in a past lead to the
  matching past (mixins in `time/mixin`, Immersive Portals in `compat/immportals`), except into the TARDIS, the vortex,
  space and the `timeless` list, and trips home. Tuning `data/tardis_rb/tardis/past/settings.json`.
- **Paradox** (`time/PastActions` prices breaking, placing, taking from containers and kills in a past through the
  API's `Paradox`; `time/ParadoxEffects` runs the stages and the escape: spin-up from unravelling, a rougher vortex, the
  collapse wall from collapse_coming, the collapse at 100). Free changes carry home to the present.
- **Fuel** (`TimeTravel.payFuel`, before take-off): a trip into the past costs time energy of
  `time_travel.fuel_tier` (3, Treelight): `fuel_base` + `fuel_per_day` per day back, at most `fuel_max`
  (`tuning/main.json`). Paid from items holding the API's `time_charge` component (LOTR's charge cells); creative pays
  nothing. TARDIS costs (`cost` files) take `"energy": [{"tier": n, "amount": a}]` the same way (`repair/Repairs.pay`).
  Fuel is paid before the departure is known to succeed and is lost if it fails.
- Not built: entities of the past beyond what the past level spawns, the future, deep time.
- GameTests `TimeTravelTests` (a player goes back and comes home; the history log's segments), `PastWorldTests`,
  `TimeEnergyTests` (a cost paid in time energy, short refused with nothing taken).
