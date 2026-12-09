# Which world is which: Middle-earth, Roshar and the Overworld (proposal, 2026-12-08)

Aaron (2026-12-08): "right now i think it replaces the vanilla overworld and a new vanilla overworld is made that can be
travelled to. but that messes things up because now theres no way for the mod to know whether or not you're in roshar
or middle earth. so we need a better structure to base our maps off of."

Status: Aaron chose Option A on 2026-12-08. Built for the API, LOTR and the TARDIS (steps 1-3 below, with per-world
sleep and the nether portal return), PR #241; Roshar and Shadesmar the same way on the Stormlight branch (start world
priority: Middle-earth 10, Roshar 0, so Middle-earth is the default when both are installed). Not built yet: per-world clocks (every
dimension still shares one clock, which runs on the start world's days, as before) and per-world vanilla weather.

## 1. How it works today (checked in the code, `main` and the Stormlight branches)

- **Each mod ships a world type that swaps the Overworld for its own world.** `lotr_port:middle_earth`
  (`lotr/src/generated/.../worldgen/world_preset/middle_earth.json`) puts the Middle-earth generator on
  `minecraft:overworld`. The Stormlight branch does the same with `stormlight_archive:roshar`. Both are added to the
  world type list (`tags/worldgen/world_preset/normal.json`). CI's world checks and screenshots use
  `level-type=lotr_port:middle_earth`.
- **Each mod also always adds its world as an ordinary dimension** (`lotr_port:middle_earth`,
  `stormlight_archive:roshar`, `stormlight_archive:shadesmar`). So a Middle-earth world type has two Middle-earths:
  the Overworld (where everyone plays) and an unused `lotr_port:middle_earth` copy. A Roshar world type has two Roshars.
- **The vanilla Overworld comes back as a LOTR dimension**, `lotr_port:vanilla_overworld`, which the TARDIS can reach
  after `restored_core` and only when the condition `lotr_port:middle_earth_world` holds. Stormlight has no such
  dimension, so a Roshar world type has no vanilla Overworld unless LOTR is installed.
- **How each mod tells where you are:** LOTR asks whether the level's biome source is `MapBiomeSource`
  (`LotrDimensions.isMiddleEarth`, about 70 call sites go through `LotrDimensions`); Stormlight's `Realms.isRoshar`
  does the same for Roshar. So each mod can recognise its own world, but nothing shared can: the API, the TARDIS and
  Ring Realms have no way to ask "is this Middle-earth or Roshar?", and `minecraft:overworld` means a different world
  in each save.

What goes wrong because of that:
1. **Saved data and data files can't name a world.** Anything keyed by dimension (history entries, colonies, the block
   recorder, TARDIS destinations, Ring Realms data) stores `minecraft:overworld` for Middle-earth in one save and
   `lotr_port:middle_earth` in another. A data file (a TARDIS destination, a Ring Realms country) can't point at
   Middle-earth at all.
2. **Two code paths for every system.** "Middle-earth is the Overworld" and "Middle-earth is a dimension" behave
   differently (spawn, respawn, time, weather, nether portals), and only the first is tested by CI.
3. **Duplicate worlds.** The unused copy of the start world still exists and can be travelled to.
4. **The vanilla Overworld belongs to LOTR**, so a pack without LOTR, or a Roshar start, loses it.
5. **Shared things (the map key, time travel, history) default to `Level.OVERWORLD`** (`Providers.startDimension`,
   `AgeLayer`, `AiRulers`), which only means "Middle-earth" by luck of the world type.

## 2. Option A (recommended): every world is its own dimension, the Overworld stays vanilla

This is also how LOTR 1.7.10 did it: Middle-earth was its own dimension, and the Overworld was untouched.

- **Fixed dimension ids, the same in every save.** Middle-earth is always `lotr_port:middle_earth`, Roshar always
  `stormlight_archive:roshar`, the vanilla world always `minecraft:overworld`. "Where am I" is just
  `level.dimension()`, for every mod, and data files can name any world.
- **No more world types that replace the Overworld.** Remove both world presets and `lotr_port:vanilla_overworld`
  (and the `middle_earth_world` condition); TARDIS destinations name `minecraft:overworld` directly.
- **Where you start is a setting, not a world type.** A new API piece, `ringbearer_api` **worlds**:
  - a data file per world (`data/<mod>/ringbearer/worlds/*.json`): its dimension, its name, whether players may start
    there, its map (the shared M key then picks the map by dimension, no `Fit` guessing);
  - a COMMON config `startWorld` (default `lotr_port:middle_earth` when LOTR is installed, else the Overworld), saved
    into the world when it is created so changing the config later never moves an existing save;
  - new players are placed in the start world on first join, and respawn there when they have no bed or anchor
    (the TARDIS crash site already asks `Providers.startDimension`, which would read this).
- **What the Overworld used to give for free, and we add:**
  - **Respawn:** vanilla sends bedless players to the Overworld; a respawn hook sends them to the start world (or the
    world they died in, a config). Beds work in Middle-earth and Roshar (`bed_works: true` in their dimension types).
  - **Time:** every non-Overworld dimension shares the Overworld's day time. Middle-earth and Roshar keep their own
    days through the API clock (`WorldClock`, which seasons and time travel already use), so this is mostly wiring.
  - **Weather:** vanilla dimensions share the Overworld's rain. Middle-earth's moving weather (`docs/plans/weather.md`)
    and Roshar's highstorms are their own systems, so each world gets its own weather state.
  - **Sleeping** skips the night in the world you sleep in.
  - **Nether portals** lead back to the world you came from, not always the Overworld.
  - **Spawn chunks:** the start world's spawn area is kept loaded instead of the Overworld's.
- **CI:** the world check and screenshots run on a normal world with `startWorld=lotr_port:middle_earth` and check the
  spawn is in Middle-earth's dimension; a GameTest covers first join, respawn, sleeping and the portal return.
- **Old saves:** worlds made with the Middle-earth world type keep working as they are (the preset id stays
  registered, hidden from the list, for a while) but aren't converted; per the repo rule, new worlds only.

Cost: about a week of work across api, lotr, tardis and stormlight. Most of the ~70 `isMiddleEarth` call sites become
a dimension check; the respawn, time and weather hooks are the new work.

## 3. Option B: keep the world types, add a "which world" lookup to the API

- Keep replacing the Overworld. The API gets `Worlds.of(level)`, returning a world id (`lotr_port:middle_earth`,
  `stormlight_archive:roshar`, `minecraft:overworld`) whether that world is the Overworld or a dimension, and
  `Worlds.level(server, id)` the other way round. Each mod registers a test (its biome source).
- Stop adding the duplicate dimension when the world type already made it the Overworld, and move the vanilla
  Overworld dimension into the API so every world type gets one.
- Data files and saved data store world ids, not dimension keys, and translate when loaded.

Cheaper (two or three days) and keeps vanilla's spawn, time and weather for the start world. But every system still
has two ways of being, the start world behaves differently from the others, and every saved key needs translating;
this is where the next bugs come from.

## 4. Recommendation

Option A. It gives one answer to "where am I" that every mod can use without asking anyone, it lets data files name
worlds, it matches LOTR 1.7.10, and it treats Middle-earth and Roshar the same way whichever you start in. Option B
fixes the symptom Aaron saw but keeps the two code paths.

## 5. Order of work (Option A)

1. API: worlds data and `Worlds` lookup, `startWorld` config saved per world, first-join placement and respawn hook,
   per-world sleep and portal return; GameTests.
2. LOTR: drop the world preset, `vanilla_overworld` and `middle_earth_world`; `isMiddleEarth` becomes a dimension
   check; Middle-earth dimension type gets beds; register Middle-earth's world file and map; CI world check and
   screenshots on the new setup.
3. TARDIS: destinations and crash site by world id; the Overworld destination needs no LOTR condition.
4. Stormlight (once its branch merges): the same as LOTR for Roshar and Shadesmar.
5. Time and weather per world through `WorldClock` and each world's weather system.
