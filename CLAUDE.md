# Ring Bearer (Minecraft 1.21.1 NeoForge)

One public repo for the TARDIS: Ring Bearer modpack's own mods (public since 2026-11-11; what must never be committed:
`lotr/CLAUDE.md`, top). Six Gradle subprojects, each its own NeoForge mod:

| Folder | Mod id | Package | Read first |
|---|---|---|---|
| `api/` | `ringbearer_api` | `com.porcupinestudios.ringbearer.api` | this file |
| `tardis/` | `tardis_rb` | `com.porcupinestudios.tardisrb` | `tardis/CLAUDE.md` |
| `lotr/` | `lotr_port` | `com.porcupinestudios.lotrport` | `lotr/CLAUDE.md` |
| `harness/` | `ringbearer_harness` | `com.porcupinestudios.ringbearer.harness` | `harness/docs/harness.md` |
| `ringrealms/` | `ringrealms` | `com.porcupinestudios.ringrealms` | `ringrealms/CLAUDE.md` |
| `stormlight_archive/` | `stormlight_archive` | `com.porcupinestudios.stormlight` | `stormlight_archive/CLAUDE.md` |

Plans and roadmaps live in the repo, in `docs/plans/` (index: `docs/plans/README.md`; Aaron 2026-11-20: "all roadmaps
and plans should be put in the repo"). Write new plans there, never only in a claude.ai doc. Not copied in yet (this
session couldn't open them; the index says how to bring them in):
- Shared roadmap, both mods in one order: https://claude.ai/artifact/H9foA8JKxCZEc4ArAyaXjZ
- Plan review that shaped it: https://claude.ai/artifact/1BciPgPdz8FbnnamU9E2Rs

## Dependency rule
`tardis` and `lotr` both depend on `api`, and never on each other. Anything they share goes in `api`:
- **history**: the world history log, recording from day one; the TARDIS recorder, colonies, AI rulers and time travel
  all use it. Systems keep their changes there as deltas so any past tick can be rebuilt (the LOTR borders:
  `border_layer`). Time travel (`tardis/time/TimeTravel`) registers a `TimeProvider` (which tick each player is in)
  and calls `TimeLayers.shift` when a player arrives in another moment or comes back (which posts `TimeShiftEvent`);
  whatever rolls the world back posts `HistoryRewindEvent`. Systems that show or keep state register a time layer.
- **time**: the world's clock (`WorldClock`: day time of any tick from a few anchors, `DayModel` for day lengths that
  change with the seasons and the seasonal sun) and time layers (`TimeLayer`: what a time traveller gets of each
  system). How to add a layer: `api/docs/time-layers.md`.
- **record** and **paradox**: the block recorder (every block change, so past worlds are the present turned back), the
  entity recorder (where every living thing was) and the paradox meter with its rules and echo items; **time energy**
  (`time/TimeCharge` component) that LOTR's ores make and the TARDIS spends. How to use them:
  `api/docs/recorder-and-paradox.md`.
- **age**: ages, named spans of a timeline's history begun by time or story (data `ringbearer/timelines`,
  `ringbearer/ages`; no mod ships an age yet). How: `api/docs/ages.md`.
- **variant**: mob variants, a version of every mob (Cyber first): a mark on any living entity that changes its
  look (skin painted at runtime from its own model and texture), name and behaviour. How: `api/docs/mob-variants.md`.
- **rig** and **navigation**: big creatures for every mod. Rigs (`rig/RigDriver`, `RigHost`, `client/rig/RigRenderer`,
  data `<ns>/rig/*.json`): procedural bodies with IK legs on the real ground, springy chains, keyframed actions, part
  hitboxes, hiding as blocks, sitting (`api/docs/rigs.md`). Navigation (`navigation/LargeNavigation`, data
  `<ns>/ringbearer/navigation/*.json`): crushing plants, steps that grow with size, and the client steering the body along
  its path between position updates (`api/docs/large-navigation.md`). LOTR's spiders, mûmak, dragon, stone giant and
  Great Goblin and Stormlight's big chulls use them.
- **weather**: the simulated weather model (moved from the LOTR port 2026-12-10): a world registers a `WeatherWorld`
  (its map, settings file, save name) and gets storms, wind, rain shadows, local weather, time-travel replays and
  storm walls (Roshar's highstorms). How: `api/docs/weather.md`.
- **condition**: one registry of condition types used by TARDIS unlocks, quests, the story engine and colony research.
- **world**: which world is which (`world/Worlds`). Every world is its own dimension with a fixed id (vanilla
  `minecraft:overworld`, `lotr_port:middle_earth`, `stormlight_archive:roshar`); no mod replaces the Overworld, so
  "where is this player" is `level.dimension()`. The start world (config `worlds.startWorld`, else the highest-priority
  `StartWorld` a mod registers) is saved per world; new players start there and bedless respawns go there. Use
  `Worlds.spawn(level)`, never `getSharedSpawnPos` (other dimensions share the Overworld's). Plan:
  `docs/plans/world-structure.md`.
- **provider**: crash sites and start dimension, researchers, destinations, power sources, the wind at a place (for
  sails and windmills: `Providers.wind`), roads near a place and their wear (`Providers.road`/`travelled`, for Ring
  Realms' caravans; LOTR answers with `road/CaravanRoads`), world maps (`MapProvider`: the one map key, M,
  `client/MapKey`, opens the map of where the player is: Middle-earth's, Roshar's, Shadesmar's, any mod's that
  registers one); registered on the mod bus.
`ringrealms` (Ring Realms, the colony and kingdoms mod) depends on `api` only; LOTR content reaches it as data
(`data/lotr_port/ringrealms/...`), and `lotr` never depends on it. `api` depends on nothing in either mod. `harness` (animals in harness pulling Create: Aeronautics vehicles) requires Curios, Aeronautics
and Sable and depends on none of the others; which animals pull is data (`draught/*.json` by entity type id).
`stormlight_archive` (Roshar, the Stormlight Archive mod) depends on `api` only, like `ringrealms`.

## Build
JDK 21. `./gradlew build` builds all six (jars in `*/build/libs/`); `./gradlew :tardis:runClient` etc. for one mod.
ModDevGradle 2, NeoForge 21.1.x, Parchment. Shared Gradle setup: `gradle/mod.gradle`; versions in `gradle.properties`,
per-mod values in each folder's `gradle.properties`. CI builds every branch. The cloud sandbox used to be unable to
reach maven.neoforged.net (builds verified only by CI); on 2026-11-24 it could, and builds and GameTests ran there.

## Rules for every task
- Tuning data (repairs, costs, research, quests, trades) loads through reload listeners so `/reload` and KubeJS apply
  it live; datapack registries only for what world generation needs (dimensions, biomes, planets).
- Every number and list a pack maker might tune goes in data files, never Java constants.
- Configs are COMMON or CLIENT (never SERVER) and each mod registers NeoForge's `ConfigurationScreen` in its client entry, so
  every setting is editable from the main menu's Mods > Config (Aaron 2026-11-16).
- Saved data uses Codecs with a `dataVersion` and migrations; formats stay readable. New worlds only: 1.7.10 saves are
  not converted.
- Network payloads: `CustomPacketPayload` + `StreamCodec`. Client classes are never referenced from common code.
- Each phase's done-when gets a GameTest (`runGameTestServer`).
- Prefer scripts that do repetitive work (converter, ID tables, validators) over porting by hand.
- Don't call something verified unless you ran it; say how.
