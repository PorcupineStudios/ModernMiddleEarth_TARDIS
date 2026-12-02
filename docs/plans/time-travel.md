# Time travel on 1.21.1: review of the 1.7.10 addon and the new design (2026-12-02)

Kayla's brief: review TardisTimeTravelAddon (1.7.10) for inaccuracies, bloat and memory use, and write a better
version for 1.21.1 that ties in everything: alignment, deterministic weather, time of day, seasons, with day lengths
that change with the seasons. Memory first: work state out from algorithms (seeded functions of time), not raw data.
Everything must be expandable and easy to refactor.

How to add a new kind of state to time travel: `api/docs/time-layers.md`.

## 1. Review of the 1.7.10 addon

Read from its docs (`docs/time-travel/*.md` in TardisTimeTravelAddon) and code. The addon is ambitious and largely
works, but it is built on recording everything and replaying it, which is where its cost and most of its errors come
from.

### Inaccuracies

- **Time is counted on the day clock in places.** Commands and the timeline take minutes of "overworld world time"
  (1.7.10's `getWorldTime`, which is the day time). Sleeping, `/time set` and the daylight rule move it, so "10 minutes
  ago" is not ten minutes of play, and two moments can share a day time. The new design keys every moment on game time
  (never jumps) and works the day time out from it (`WorldClock`).
- **Alignment was sampled, not recorded.** It was polled every second and compared with the last record, so changes
  inside a second that cancel out were lost, and a change's time is up to a second off. Before a player's first record
  their alignment was taken to be the first record's value. The new layer logs every change as it happens with its old
  and new value, so the value before the first change is exact.
- **Deep time zeroed alignment** for every faction, which no rule of LOTR gives.
- **A day was assumed to be 24000 ticks** for trip costs and "days before creation". LOTR's day is 48000 ticks, and
  with seasons the days differ: the new console counts days on the world's clock, so "3 days ago" is three dawns back
  whatever the days' lengths.
- **Season and date in the past** came from the present (the trip copied the present's world and only replayed block
  records). The new clock layer sends the traveller their moment's day time, so sun, moon, date and season match.
- **Weather in the past** was a list of vanilla weather jumps, not the weather that was there. Middle-earth's weather is
  simulated now and is rebuilt exactly (below).

### Bloat

- **A trip is a whole temporary dimension**: the present's chunks copied, turned back record by record, replayed one
  history tick per server tick, kept loaded, then deleted. That needs the block recorder (an ASM hook on every block
  change, 1.3 million records an hour in a stress test), mob and player tracks, tile entity snapshots, rewind points,
  journals and crash recovery, plus ghosts, detours, live mobs, container locks, causality amendments, item ripples and
  a ledger of every craft and container move. Around 48 KB of design notes for time travel alone; each piece is
  sensible, together they make the mod hard to change.
- **Separate stores for each concern**: alignment files per player, a timeline file, trip marks, ripples, causality,
  containers, a ledger per hour, each with its own format. The new design has one history log that every system writes
  deltas to, and one way to read the past (`HistoryLog.between`).
- **Hard-wired features**: time travel knew about alignment, AE2, Waystones and the TARDIS console by name. The new
  design inverts that: time travel knows only "a player is in a moment"; each feature registers a layer.

### Memory

- **Trips kept chunks loaded** (`keepLoaded`), a second world in memory per crew.
- **Hot tails and journals**: about 40 bytes per record in memory, capped per region, plus full tile entity NBT
  snapshots on every container close.
- **On the 1.21.1 side before this change**: the history log held every entry ever written in memory and rewrote all
  of them on each save; the weather kept a ~500 KB half-precision keyframe every 2 game days, thinned but never
  dropped; the weather's day clock kept its own list of marks in the log.

## 2. The new design

### What is stored (all of it, for any length of play)

| State | Stored | Size |
|---|---|---|
| Who is in which moment (`tardis/time/TimeTravel`) | per traveller: moment, when they left, their TARDIS | ~50 bytes |
| The clock (`api/time/WorldClock`) | an anchor per clock jump (`/time set`, sleep, rule change, new day model) | 24 bytes each |
| Weather (`lotr/weather/WeatherRuns`) | a run start every 2 days: tick, storms alive, counters, carried commands | a few hundred bytes |
| Alignment (`lotr/time/AlignmentThroughTime`) | log entries as alignment changes; per traveller their home values | ~100 bytes a change |
| History log (`api/history/HistoryLog`) | newest entries in memory; older ones in compressed segment files read on demand | memory flat |

### How each layer works its state out

- **Time of day, date, season** (`api/time`): `DayModel` is a pure function of the day time: day length in ticks
  (LOTR 48000), optional longer days in summer (`day_swing`), the year (the Shire Reckoning's), and the sun's share of
  the day from a latitude and the season (Hobbiton at 52 degrees north: about 16 hours of sun at midsummer, 8 at
  midwinter), with noon and midnight kept in place. `Chronology` turns game time into day time between anchors with
  exact integer maths (per-day lengths summed once per model into a year table, a binary search per question), so a
  day of any length never drifts. The server drives the overworld's day time from it each tick and tells the client
  the rate, so the sky moves smoothly. Sleepers wake at the season's sunrise.
- **Weather** (`lotr/weather`): the model is deterministic (each step's random numbers come from the seed and the step's
  tick). It is played in runs: every `run_days` a fresh run takes over, having spun up for `spinup_days` beside the
  old one from the model's own fresh air plus only the storms alive and the counters. So the weather of any past tick
  is that run, restarted fresh, given the logged commands, stepped forward: the same steps that were played, bit for
  bit (GameTest `weatherReplaysExactlyFromItsRuns`). A rebuild costs at most 4 days of steps, off the server thread.
  Cost: at a switch the air is the fresh run's, which differs a little from the old run's (the test logs how much).
- **Alignment** (`lotr/time`): the value at a moment is the `old` of the first change after it, plus changes made
  on visits to earlier moments that were carried home later. Arriving swaps in those values (the pledge is set aside if
  the past standing can't hold it); leaving carries the net change home, logged once and dated to the moment.
- **Borders** (existing): the map shows a visitor the borders of their tick (`border/BorderHistory`).

### Architecture

- `api/time/TimeLayer` is the one extension point. Layers run in order (clock, world, player) on shift, rejoin and once
  a second. A time machine needs only a `TimeProvider` and a call to `TimeLayers.shift`.
- `tardis` never names a LOTR system and `lotr` never names the TARDIS (the dependency rule). A layer in `lotr` is
  tested by calling its `shift` directly.
- Each saved file has a `dataVersion`; the day model and weather numbers are data (`season/settings.json`,
  `weather/settings.json`, `tuning/main.json`).

## 3. What "everything" includes, and what is left out

Included now:

- Time of day, date, seasons, seasonal daylight, day lengths that change with the season or the config, sleeping,
  `/time set` and the daylight rule, all for any past tick.
- Middle-earth's weather, exactly as it was, including storms put in by command and the Darkness.
- Alignment and pledges through time, with gains in the past carried home.
- Map borders of the moment.
- The TARDIS console's time controls (counting days on the clock), the `time_travel` feature unlock, `/tardis time`
  (go, home, where).

Left out for now (each can be a layer later, see the guide):

- **Blocks and entities of the past.** The world a traveller stands in is the present's. The 1.7.10 trip dimension,
  block recorder, ghosts and mobs are not ported. Kayla's next request (portals in the past lead to the past of the
  other dimension) builds on the moment, not on copied chunks.
- **Paradox, item ripples, the ledger, container locks.** Paradox is the next task; ripples and the ledger depend on
  a block-level past.
- **The future.** A moment later than now is the present (there is no future to rebuild weather or alignment from).
- **Vanilla rain and thunder** outside Middle-earth's simulated weather (could be logged as anchors like the clock).
- **The sky by latitude.** The whole world sees Hobbiton's daylight; the far north and south of the map don't get
  longer or shorter days of their own.
- **Fuel and costs of time travel** (artron, chronons), the bank's interest, deep time before world creation, the
  half-life ores (to be reviewed as asked).
