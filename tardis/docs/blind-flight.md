# TARDIS: blind flight (first rough version)
Read when: `flight/blind/`, `net/BlindNet`, `client/BlindFlightScreen`, data `tardis/blind_flight/`, `tardis/currents/`.

Kayla 2026-12-26 ("we have to have a product before we can have a finished product"): plan on a chart of the vortex's
currents, then fly blind by compass, throttle and clock. Plain shapes, no art, surface only. Design and reasons:
`docs/plans/progression-design.md`.

- **Open it**: sneak-click the console's monitor, or `/tardis chart` aboard. It has no controls of its own yet.
- **Flight** (`BlindFlight`): `launch` lifts the box and empties the record's location; the flight is module data
  `tardis_rb:blind_flight`, a point moving over the world it left. No chunk loads until it lands. It works from the
  present of any world with sky and ground (not the Nether, the End, space, a past). No range limit. The old lever, hops
  and vortex tunnel are unchanged.
- **Blind**: the server never sends the ship's position, only fixes. The chart stays open without the ship on it.
- **Position fix** by the `position_fix` stat: 0 = `fixes` a flight, 1 = any number for charge, 2 = always on for charge
  by the second (Kayla's three steps). Nothing gives the stat yet, so every ship is at 0; levels 1 and 2 are untested.
- **Failure**: out of charge the engine stops and the ship drifts, but it can always land or go back to its start.
  Over water it stays up.
- **After landing** the real track is drawn over the plan, with how far it missed.
- **Currents** (`Currents`, `CurrentTuning`): a pure function of seed, dimension, position and
  `tardis/currents/vortex.json`. Curl of simplex noise in three sizes, so streams close into loops, a way out and a way
  back; "broken" patches turn the flow so loops there don't close (not every base should have one). Not weather, not
  tied to time. `wander` is the little luck left. A planned outside tuning tool copies this maths and exports that file:
  **change the maths and the tool's spec together**. What else bends currents is undecided: `Currents.addSource`.
- **Charting**: a landing charts everything within `chart_radius` of the track, kept per TARDIS and dimension
  (`tardis_rb:vortex_chart`). Uncharted parts show only the biggest streams. It waits for the landing, since
  charting live would show where the ship is.
- **Floors** (`Floors`): `find` lists a column's floors from the top (0 the surface, 1 the first cave...); the
  `floor_reach` stat (none yet) lets `land` go deeper. Not built: steering between floors, blocks pushing the ship.
- **Cyberman Mod**: `CybermanVortex` holds their machine in flight while ours flies blind, as in the vortex.
- Unlock: feature `blind_flight` has no requirements yet, so it can be tried at once.
- **Tests**: `BlindFlightTests` (4). Screenshots: `TARDIS_RB_BLIND_PREVIEW=1` with `docs/headless-client.md`'s steps plans,
  flies and lands a trip by itself (`run/screenshots/blind_*.png`).
