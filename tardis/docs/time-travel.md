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
- **Commands** (`/tardis time`, ops): `ago <ticks>`, `days <n>`, `at <tick>` (negative = deep time), `age <age>` (the
  moment an age of `api/age` first began), `home`, `where` (lists each layer's line about the moment,
  `TimeLayers.describe`), `safe [on|off]` (safe travel on the TARDIS you travel with or fly).
- **Past worlds** (`time/PastWorlds`, `PastChunks`; design and status `docs/plans/past-worlds-and-paradox.md`): a
  TARDIS landing in the past puts its crew in a runtime level per source dimension (`tardis_rb:past/<crew>_<origin>/
  <ns>/<path>`) built from the shared API's block recorder; portals and dimension changes in a past lead to the
  matching past (mixins in `time/mixin`, Immersive Portals in `compat/immportals`), except into the TARDIS, the vortex,
  space and the `timeless` list, and trips home. Tuning `data/tardis_rb/tardis/past/settings.json`.
- **Paradox** (`time/PastActions` prices breaking, placing, taking from containers and kills in a past through the
  API's `Paradox`; `time/ParadoxEffects` runs the stages and the escape: spin-up from unravelling, a rougher vortex, the
  collapse wall from collapse_coming, the collapse at 100). Free changes carry home to the present: blocks, and container
  contents slot by slot (a slot the present still holds as the past did gets the past's new contents). A paradoxical
  take or break makes echo items (the API's `Echoes`); leaving a past carries them out, priced, and they fade.
- **Help against paradox** (`time/TimeTools`, numbers `past/settings.json` `tools`): safe travel (console action
  `safe_travel`, no control file binds it yet; `/tardis time safe`) refuses every paradoxical action of the crew (a
  refused take is put back, a refused kill leaves the creature at 1 health); the Paradox Damper item takes
  `damper_share` of the points and wears `damper_wear` durability per point taken; the Escape Capacitor item, carried
  by the pilot, skips the spin-up out of an unstable past for `capacitor_energy` of tier `capacitor_tier`.
- **Creatures of the past** (`time/PastEntities`, `past/settings.json` `creatures`): round each player in a past,
  copies of what the API's entity recorder saw there at the moment (mobs keep the original's uuid and walk its track;
  a player's past self is an armour stand with their head). A copy the crew hurts is let go, one they kill stays dead
  (priced by the API's `EntityRules`). The past's own spawning is off for the `blocked_spawns` reasons; eggs, breeding
  and commands still spawn.
- **Deep time** (feature `tardis_rb:deep_time`: the vortex_drive milestone and hull level 3, repair `hull_3`): moments
  before the world's first tick, down to `time_travel.deep_time.limit`. Without it a negative target lands at tick 0.
- **Fuel** (`TimeTravel.payFuel`, before take-off): a trip into the past costs time energy of
  `time_travel.fuel_tier` (3, Treelight): `fuel_base` + `fuel_per_day` per day back, at most `fuel_max`
  (`tuning/main.json`). Paid from items holding the API's `time_charge` component (LOTR's charge cells); creative pays
  nothing. TARDIS costs (`cost` files) take `"energy": [{"tier": n, "amount": a}]` the same way (`repair/Repairs.pay`).
  The part of a trip before tick 0 costs `deep_time` fuel instead (tier 4, Song: `base` + `per_day`, at most `max`).
  What was paid is kept in module data `tardis_rb:time_fuel` and given back if the departure fails
  (`TimeTravel.refundFuel`, from `ConsoleControls`' fly step).
- Not built: the future.
- GameTests `TimeTravelTests` (a player goes back and comes home; the history log's segments), `PastWorldTests`,
  `TimeEnergyTests` (a cost paid in time energy, short refused with nothing taken), `PastCreatureTests` (the recorder
  follows creatures; a past shows them and spawns none of its own; deep time), `PastToolsTests` (containers carry
  forward, takes make echoes that fade; carrying is priced; safe travel, damper, capacitor).
- **Clients learn of new pasts** (`PastWorlds.announce`, `TimeNet.Levels`): a client's list of levels is the one it got
  when it joined, and Immersive Portals drops chunks of a level not on it, so a past opened later arrived with no
  terrain. Every open and close now sends the list (found 2026-12-02 in the headless client).
