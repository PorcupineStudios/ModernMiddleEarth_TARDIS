# How to add a time layer

Read when: something new should look or behave differently for a player who is in another moment (a past tick of
the world), for example a faction's standing, a quest's state, a colony's size, the vanilla rain, a shop's prices.

Time travel in Ring Bearer copies nothing of the past. A player "in a moment" is one number (a game tick), and each
kind of state works out what it was at that tick. Each kind of state is a **time layer**: a small class in the mod that
owns the state, registered with the shared API. The time machine (the TARDIS, or anything else) only says who is
where; the layers do the rest. Adding a feature to time travel means adding one layer, and nothing else changes.

## The pieces (all in `api/`, package `com.porcupinestudios.ringbearer.api`)

| Piece | What it is |
|---|---|
| `time/TimeLayer` | The interface you implement: `id`, `order`, `shift`, `rejoin`, `tick`, `describe`. |
| `time/TimeShift` | What `shift` is given: the player, `from` and `to` (empty = the present), the present's tick. Helpers: `leavesPresent()`, `returnsHome()`, `betweenMoments()`, `toPast()`, `toFuture()`. |
| `time/TimeLayers` | Runs every layer, in `order`: on `shift` (called by the time machine), once a second for each traveller (`tick`), and on login, respawn and dimension change (`rejoin`). Then posts `history/TimeShiftEvent`. |
| `provider/TimeProvider`, `Providers.timeOf(player)` | Which moment a player is in (empty = the present). The TARDIS registers it (`tardis/time/TimeTravel`). |
| `history/HistoryLog` | The world's journal of changes. Ask it for a span: `between(from, to, types, filter)`. Old entries live on disk in segments; naming the types keeps the others closed. |
| `time/WorldClock`, `time/Chronology`, `time/DayModel` | The day time, date and season of any tick (`WorldClock.dayTimeAt(server, tick)`), with seasonal day lengths. Never store a date: ask the clock. |
| `history/TimeShiftEvent`, `history/HistoryRewindEvent` | For code that only needs to hear about a shift (no per-player state), and for a world rolled back. |

Layers already registered:

| Id | Order | Mod | What it does |
|---|---|---|---|
| `ringbearer_api:clock` | 0 (clock) | api | Sends the traveller's client the day time of their moment: sun, moon, stars, season, date. |
| `lotr_port:weather` | 100 (world) | lotr | Middle-earth's simulated weather of the moment, rebuilt from the weather runs (`lotr/docs/weather.md`). |
| `lotr_port:alignment` | 200 (player) | lotr | Alignment as it was then; gains made there come home, dated to the moment (`lotr/.../time/AlignmentThroughTime`). |
| (event) | | lotr | The map's borders listen to `TimeShiftEvent` (`border/BorderHistory`). |

## The rules

1. **Work the past out; don't store it.** A layer's state at tick `t` comes from the world seed, the clock and the
   history log's deltas. If your state changes, write each change to the log as it happens (one entry: the old value,
   the new value, who) and read the past back from them. Never save snapshots per tick or per player per moment.
2. **Keep only what a traveller owns, and keep it saved.** While a player is away a layer may need a few values (what
   they had at home, what they arrived with). Put them in a `SavedData` of your own with a `dataVersion`, keyed by
   player UUID, so a crash or logout in the past loses nothing. Drop the entry when they come home.
3. **Changes made in the past come home dated.** When the player leaves a moment, log what they changed there as one
   entry per thing, written now but carrying `from` = the moment, so later questions about that moment include it.
   (`AlignmentThroughTime.leave` is the worked pattern; its `at` method shows how to read it back without counting
   anything twice.)
4. **Don't log the past as the present.** While `Providers.timeOf(player)` is present, your normal "something changed"
   logging must not write entries (they would put the past's values into the present's record). See `Alignment.set`.
5. **Never throw.** A layer that throws is logged and skipped; the others still run. Still, catch your own errors.
6. **Heavy work off the server thread.** Rebuilding something big (the weather) runs on `Util.backgroundExecutor()`
   and is picked up when ready. Anything read off-thread must be thread-safe (`HistoryLog` is; `WorldClock.get` is).
7. **Client classes stay out.** Send the client what it needs with a `CustomPacketPayload` from `shift`, `rejoin` and
   (if it moves with time) `tick`. The client handler lives in a client-only class, as usual.
8. **Tuning in data.** Any number a pack maker might change (how far back, how often) goes in a data file or a COMMON
   config, never a Java constant.

## Writing one, step by step

The example: a colony's population as it was then, so a time traveller sees the old, smaller town (in `lotr`).

### 1. Log the changes as they happen

```java
public static final ResourceLocation POPULATION = LotrPort.id("colony_population");

void setPopulation(ServerLevel level, UUID colony, int old, int now) {
    CompoundTag d = new CompoundTag();
    d.putUUID("colony", colony);
    d.putInt("old", old);
    d.putInt("new", now);
    if (Providers.timeOf(...).isEmpty()) { // rule 4, when a player caused it
        HistoryLog.get(level.getServer()).append(new HistoryEntry(level.getServer().overworld().getGameTime(),
                POPULATION, level.dimension(), Optional.of(centre), d));
    }
}
```

Use the overworld's game time for every entry: it never jumps (day time does, with `/time set` and sleeping).

### 2. Work out a moment from the log

The value at tick `t` is the `old` of the first change after `t`, or the present value if nothing changed since:

```java
static int populationAt(MinecraftServer server, UUID colony, long t, int present) {
    long now = server.overworld().getGameTime();
    for (HistoryEntry e : HistoryLog.get(server).between(t + 1, now, Set.of(POPULATION),
            e -> e.data().getUUID("colony").equals(colony))) {
        return e.data().getInt("old"); // entries come oldest first
    }
    return present;
}
```

Write this as a pure function of the entries where you can (`AlignmentThroughTime.at(List, long, Map)`), so a GameTest
can check it with made-up entries.

### 3. The layer

```java
public final class PopulationLayer implements TimeLayer {
    public static final PopulationLayer INSTANCE = new PopulationLayer();

    @Override public ResourceLocation id() { return LotrPort.id("colony_population"); }

    @Override public int order() { return ORDER_WORLD; } // after the clock, before player layers

    @Override public void shift(TimeShift shift) {
        // tell the client which population to draw for each colony near them (a payload), or forget a cache
        PopulationNet.send(shift.player(), shift.to());
    }

    @Override public void rejoin(ServerPlayer player, long moment) {
        PopulationNet.send(player, OptionalLong.of(moment)); // the client lost it on login / dimension change
    }

    @Override public Optional<Component> describe(MinecraftServer server, long moment, @Nullable ServerPlayer player) {
        return Optional.of(Component.literal("Colonies: as they were then"));
    }
}
```

`tick` runs once a second per traveller; use it only for state that moves on while they stay (the clock does, since
the past runs on as the present does: a traveller's moment is `arrival moment + time since arrival`).

### 4. Register it

On the mod bus, in the mod's shared-API hooks (`lotr/.../shared/SharedApiHooks`, or the TARDIS's equivalent):

```java
modBus.addListener((RegisterProvidersEvent e) -> e.timeLayer(PopulationLayer.INSTANCE));
```

Layers run in `order`, then in the order they were registered. `TimeLayer.ORDER_CLOCK` (0), `ORDER_WORLD` (100) and
`ORDER_PLAYER` (200) are the bands; use any number between them to go before or after a neighbour.

### 5. Test it

A GameTest (each done-when gets one):

- the pure rule with made-up history entries (`lotr/.../gametest/TimeTravelTests.alignmentAtAMomentComesFromTheLog`);
- a mock player shifted through the layer and back (`shift(new TimeShift(player, empty, of(moment), now))`, then the
  reverse), checking what they have there and what came home (`alignmentGoesBackAndComesHome`).

Calling the layer's `shift` directly needs no time machine, so a lotr test runs without the TARDIS.

### 6. Write it down

A line in the table above, and a note in your mod's docs for the feature.

## Things a layer never has to do

- Know about the TARDIS. Any time machine calls `TimeLayers.shift`; layers don't care which.
- Handle the date or the sky. The clock layer does; ask `WorldClock` for the day time of a tick.
- Keep a list of travellers. `Providers.timeOf(player)` answers; `TimeLayers` calls `tick` and `rejoin` for you.

## Changing the system itself

- A new hook every layer needs (for example "the player died in the past"): add a `default` method to `TimeLayer` and
  call it from `TimeLayers`. Existing layers keep compiling.
- A second time machine: register another `TimeProvider`; `Providers.timeOf` asks each in turn.
- The order bands are only conventions; renumbering one layer changes nothing else.
