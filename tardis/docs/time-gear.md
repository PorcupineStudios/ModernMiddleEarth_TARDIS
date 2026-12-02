# TARDIS: Chrono-Glasses, Time Watch, timeline, time HUD

Read when: touching `time/gear/` (server), `client/time/` (screens, HUD, past overlay, ghosts), `net/TimeNet`, or the
`tardis/time_gear` settings. Moments, trips and fuel come from `docs/time-travel.md`; the recorders from
`api/docs/recorder-and-paradox.md`. Ported from 1.7.10's Chrono-Glasses, TimelineScreen and paradox bar (Kayla,
2026-12-02: "using the 1.7.10 version's ui as inspiration but making it better, cleaner, and visually appealing").

## Settings
`data/tardis_rb/tardis/time_gear/settings.json` (`GearTuning`, reload listener, `/reload`): `glasses` (radius in
chunks, chunks read a tick, playhead step, how often present changes are taken in, the speeds `[`/`]` step through,
ghosts and their radius/interval), `watch` (max distance back, deep time, fuel multiplier over the TARDIS's trip
cost, cooldown, highest paradox stage it can still pull you out of, landing nausea/damage/scatter), `timeline`
(merge gap, days sent, markers per player), `transit` (the passage through time: vortex timings, landing radius,
`rewind` for the timelapse).

## Chrono-Glasses (`ChronoGlassesItem`, helmet; `PastView` server, `PastOverlay` + mixins client)
- Wear them and pick a moment on the timeline (K). The server reads `BlockLog` round the player (nearest chunks
  first) and sends only the blocks that differ from the present (`TimeNet.Overlay`, deltas). The client keeps them
  per section; `RenderChunkRegionMixin` answers the past state while sections compile, `RenderRegionCacheMixin`
  compiles sections that are empty now. Only the look changes: collision, light and the server world stay present.
- Playback: `[` rewind, `\` pause/play, `]` fast-forward (speeds from data). Reaching the present ends the view, as do
  taking the glasses off, travelling, logging out.
- Ghosts: living things from `EntityLog.at` near the player, client-only copies (never in the level) drawn pale and
  full-bright after entities (`Ghosts`). One the camera stands inside (your own past self) is skipped.
- What it shows is what the recorder kept: natural changes to one block within `recorder.mergeTicks` (1200) merge,
  so code that places and removes a block with no actor inside that window leaves nothing to see. Tests and
  `UiPreview` claim their changes for a player (`BlockLog.claim`) first.
- Refused in a past, in a timeless dimension and while travelling (`PastView.refused`).

## Time Watch (`TimeWatchItem`, `WatchTravel`, `WatchScreen`)
- A Vortex Manipulator-style time machine for one (Kayla's "handheld time-watch"; if she meant the fob watch, revisit).
  Wind the bezel (scroll or drag) by minutes, hours or days, Jump; Home returns to the present. Uses
  `TimeTravel.send/home`, so every layer shifts as for a TARDIS trip.
- Costs `TimeNet.Watch.cost` (the TARDIS trip fuel times `fuel_multiplier`) from charged cells carried; creative is
  free. Refused past `escape_stage` (the past holds on: only a TARDIS gets you out), during the cooldown, in
  timeless dimensions; deep time only if `deep_time`.
- The face: brass bezel that turns as you wind, paradox ring (outer), energy ring (inner, cyan when the cells cover
  the jump), violet hands for the target, the seconds hand runs backwards in a past, date window at three. The side
  panel holds the clock, the amount wound, the cost and a legend for the rings.

## The passage through time (`TimeTransit` server, `client/time/TransitFx`)
- Kayla 2026-12-02: a transition as the watch takes you back, so nobody waits at a loading screen while the past is
  made. A jump or Home starts at once: the past is opened (`PastWorlds.open`, kept by `PastWorlds.hold` while nobody
  is in it yet, or `closeUnused` throws it away) and a region ticket (`transit.radius` chunks) makes its chunks in
  the background. The traveller lands when they are made and the passage's shortest time has run
  (`GearTuning.Transit.ticks`), or at `max_ticks` whatever. The fare is checked at the start and paid on landing; a
  refusal then calls it off. The past's clock starts at the expected landing (`since` = now +
  `TimeTransit.shortest`), so the traveller arrives at the moment chosen, not that moment plus the passage.
- On the way: no damage (`LivingIncomingDamageEvent` cancelled), no walking (the client zeroes movement input).
- **The timelapse** (Kayla 2026-12-02: "playing the deltas in reverse in a timelapse with the time overlay on top";
  `transit.rewind`), used when `TimeTransit.timelapse` holds (on, not deep time, the world keeps a record):
  - The server runs a scripted Chrono-Glasses view (`PastView.script`, `steer`, `end`: no glasses, keys, present
    refresh or readout; told against the level the traveller stands in, so it works from a past going home too) and
    steers its playhead with `TimeTransit.playhead`: smoothstep in time, over a curve `span * expm1(k u) / expm1(k)`
    with `k = ln(1 + span / scale)`, so recent changes get room as well as old ones (short spans are near linear).
  - The client gets the playhead in `Transit` PROGRESS: the glasses' readout (`TimeHud.readout`) on top, the sky's day
    time set each frame (`RenderFrameEvent.Pre`; the playhead's own over spans up to `sun_cycles` days, else
    `sun_cycles` turns ending on the moment's hour, so day and night never flicker), fog closing to
    `radius * 16 + 8` blocks (the edge of what is shown), a sepia wash and fog tint, rolling tracking lines, clock
    ticks speeding with the playhead. Ghosts walk as with the glasses.
  - When it is due to land the server sends LAND, waits `flash_ticks` while the client's flash rises, then moves the
    traveller, ends the view and sends ARRIVE; the flash fades onto the past, which looks as the timelapse left it.
- **The vortex** (deep time, a world with no record, or `rewind.enabled` false; `min_ticks`, `home_ticks`): the world
  dims, a clock face swells with its hands spinning backwards (forwards going home), ticking; the vortex tunnel
  swallows it, its date counter running from the moment left to the one reached no faster than the landing place is
  made; once the chunks round the traveller have come and the one underfoot is drawn, a flash and the tunnel opens
  from the middle onto the past. Field of view and roll swell and settle.
- Both draw the game's own loading screen as part of themselves (`ScreenEvent.Render.Pre`) and animate in real time.
  Screenshots: `UiPreview` (`ui_lapse_*.png`, `ui_transit_*.png`).
- Anything else that moves a player through time without a TARDIS can use `TimeTransit.begin(player, level, moment,
  go)`.

## Timeline (`TimelineBuilder`, `TimelineScreen`) and markers (`TimeMarks`)
- One lane per player from the history log's `ringbearer_api:joined`/`left` entries, trips (violet hatching with an
  arc from where they left), markers (red pins, `TimeMarks` saved data `tardis_rb_time_marks`, dataVersion 1; owner
  or op deletes), ages as bands, days on the axis. Idle stretches are squeezed into zig-zag breaks.
- Opened with K (glasses: "View this moment") or from the watch ("Jump here").

## HUD (`TimeHud`, layer `tardis_rb:time_hud`)
- In a past: a chip with the moment's clock, how long ago, and the paradox meter in stage-coloured bands (glitching
  from Fraying on); "SAFE TRAVEL" under it when the safe travel switch is on.
- With the glasses: transport icons, the playhead clock, speed, a log-scale scrubber, key hints.
- Hidden while the timeline or watch screen is open. Shared look: `TimeUi` (palette, rounded panels, arcs, icons).

## Checking the look
`TARDIS_RB_UI_PREVIEW=1` with the headless client (`docs/headless-client.md`) runs `UiPreview`: builds a wall,
removes it, views the past, opens each screen and saves `run/screenshots/ui_*.png`, then quits.

## Tests
`gametest/TimeGearTests`: the glasses show the past and follow the playhead; the watch jumps for its fuel (the
timelapse shows a new block gone on the way back and back again on the way home), the cooldown and paradox hold it,
it comes home; the timeline holds sessions, trips and markers.
