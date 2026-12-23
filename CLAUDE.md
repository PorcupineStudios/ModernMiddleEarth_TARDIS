# Ring Bearer (Minecraft 1.21.1 NeoForge)

> The `CLAUDE.md` files are working notes for the AI coding assistant that helps build these mods. Players and new
> contributors: start with `README.md` and `CONTRIBUTING.md`.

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
- **race**: player races for every mod (moved from the LOTR port 2026-12-22): data `<ns>/ringbearer/races/*.json` (size,
  attributes, body, skins), bodies registered on the client (`client/race/RaceBodies`), disguises that lay another
  race's look and size over the real one, and which races a player has discovered. LOTR keeps the picker and what a race
  means to its factions (`player/LotrRaces`). How: `api/docs/races.md`.
- **scry**: seeing far places and people, vague or clear, and battles of wills (moved from the palantíri 2026-12-22).
  Each way of seeing is a `ScryArt` (LOTR's `palantir/PalantirArt`). How: `api/docs/scrying.md`.
- **weather**: the simulated weather model (moved from the LOTR port 2026-12-10): a world registers a `WeatherWorld`
  (its map, settings file, save name) and gets storms, wind, rain shadows, local weather, time-travel replays and
  storm walls (Roshar's highstorms). How: `api/docs/weather.md`.
- **exposure**: how open to the weather a body or a place is, in every world (moved from the LOTR port 2026-12-18):
  wind exposure by rays upwind, roofs, rooms by flood fill (data `<ns>/ringbearer/exposure/rooms.json`, merged
  across mods), underground; and the gale's push on the client (`client/WindPush`). How: `api/docs/exposure.md`.
- **condition**: one registry of condition types used by TARDIS unlocks, quests, the story engine and colony research.
- **world**: which world is which (`world/Worlds`). Every world is its own dimension with a fixed id (vanilla
  `minecraft:overworld`, `lotr_port:middle_earth`, `stormlight_archive:roshar`); no mod replaces the Overworld, so
  "where is this player" is `level.dimension()`. The start world (config `worlds.startWorld`, else the highest-priority
  `StartWorld` a mod registers) is saved per world; new players start there and bedless respawns go there. Use
  `Worlds.spawn(level)`, never `getSharedSpawnPos` (other dimensions share the Overworld's). Plan:
  `docs/plans/world-structure.md`.
- **provider**: crash sites and start dimension, researchers, destinations, power sources, the wind at a place (for
  sails and windmills: `Providers.wind`), the air temperature in degrees C (`Providers.temperature`; LOTR's seasons),
  roads near a place and their wear (`Providers.road`/`travelled`, for Ring Realms' caravans; LOTR answers with
  `road/CaravanRoads`), world maps (`MapProvider`: the one map key, M, `client/MapKey`, opens the map of where the
  player is: Middle-earth's, Roshar's, Shadesmar's, any mod's that registers one); registered on the mod bus.
- **map**: the ink map, the pack's one world map (replaces JourneyMap and Xaero's): explored chunks drawn block by
  block over each dimension's painted map (`client/map/MapAtlas`), styles (`assets/<ns>/map_styles/*.json` with
  parents), layers and ink markings any mod adds, fog of war and hidden layers from the server (`map/MapRules`,
  `MapAccess`), waypoints and death points, planets as globes, star systems as tilted orreries and galaxies as flat
  charts (`MapSystems`, `MapGalaxies`, data `assets/<ns>/map_{systems,galaxies}/*.json`; the TARDIS mod feeds its own). How: `api/docs/ink-map.md`.
- **client/quality**: graphics quality presets for every mod in the pack (vanilla, NeoForge configs, Distant Horizons,
  Sodium, Iris, Immersive Portals), asked on the first launch with a Recommended button from the hardware; presets and
  detection rules are client resources (`assets/<ns>/quality/`). How: `api/docs/quality-presets.md`.
`ringrealms` (Ring Realms, the colony and kingdoms mod) depends on `api` only; LOTR content reaches it as data
(`data/lotr_port/ringrealms/...`), and `lotr` never depends on it. `api` depends on nothing in either mod. The API's package map and how to move a system into it: `api/docs/README.md`. `harness` (animals in harness pulling Create: Aeronautics vehicles) requires Curios, Aeronautics
and Sable and depends on none of the others; which animals pull is data (`draught/*.json` by entity type id).
`stormlight_archive` (Roshar, the Stormlight Archive mod) depends on `api` only, like `ringrealms`.

## Build
JDK 21. `./gradlew build` builds all six (jars in `*/build/libs/`); `./gradlew :tardis:runClient` etc. for one mod.
ModDevGradle 2, NeoForge 21.1.x, Parchment. Shared Gradle setup: `gradle/mod.gradle`; versions in `gradle.properties`,
per-mod values in each folder's `gradle.properties`. CI builds every branch. The cloud sandbox used to be unable to
reach maven.neoforged.net (builds verified only by CI); on 2026-11-24 it could, and builds and GameTests ran there.

**Before pushing code from a cloud session, run `./ci.sh`**: the same build and tests as GitHub's, only for the mods the
branch changed. Run it in the background (a `lotr` or `api` change takes longer than a 10-minute command limit) and push
once its last line says `CI PASSED`. On `CI FAILED`, the logs are in `build/ci/`; fix it, then rerun just that step
(`./ci.sh tardis`). If the sandbox can't run it (a download is blocked, out of memory), push and say so in the handoff.

## Handoffs (several people's Claudes work here)
Each person uses their own Claude account and can't see the others' sessions, so open pull requests are the shared
record of who is doing what.
- **Before starting**: list the open pull requests and the recent branches. If one covers the request, read its
  `## Handoff` section and continue it instead of starting over. If it looks active (pushed in the last few hours),
  tell the user before changing anything.
- **Starting something new**: push a branch and open a draft pull request with the first commit, so the others see it.
- **Before ending a turn that changed something**: push, then update the pull request's `## Handoff` section: who it's
  for (first name), what is done, what is not done or not tested, and the next step. Replace the old text, don't append.
- The repo is public: no private details, keys or account emails in a handoff.

## Branches and releases (2026-12-17)
**Branches**: `<type>/<mod>-<topic>`, lowercase words with hyphens, branched from `main` and merged back by pull request.
- `type`: `feature`, `fix`, `docs`, `chore` (build, CI, dependencies), `art` (textures, models, sounds).
- `mod`: `tardis`, `lotr`, `ringrealms`, `harness`, `api`, or `pack` for the whole repo.
- Examples: `feature/tardis-vortex-arcs`, `fix/lotr-river-gaps`, `docs/pack-readme`, `chore/pack-neoforge-bump`.
- Claude cloud sessions keep the `claude/...` branch the app gives them; name the PR title in the same shape
  (`fix(lotr): river gaps`).

**Releases**: each mod is versioned and released on its own, with semantic versions (`MAJOR.MINOR.PATCH`) in the
mod's `gradle.properties` (`mod_version`).
- Tag: `<mod>-v<version>`, e.g. `tardis-v0.2.0`, `lotr-v0.3.1`, `ringrealms-v0.1.0`; `<mod>` is the folder name.
- Pre-releases add `-alpha.N` (incomplete, saves may break) or `-beta.N` (feature-complete, testing):
  `lotr-v0.3.1-beta.2`. Published as GitHub pre-releases.
- Release title: `<Mod name> <version>` (`TARDIS: Ring Bearer 0.2.0`). Jar name: `<mod_id>-1.21.1-<version>.jar`
  (`tardis_rb-1.21.1-0.2.0.jar`; the build still names jars `<mod_id>-<version>.jar` until `gradle/mod.gradle` is
  changed).
- Bump PATCH for fixes, MINOR for features, MAJOR for changes that break saves or data packs. A release that needs a
  newer `api` says so in its notes.
- Each release adds its entry to the mod's `CHANGELOG.md` (move the `[Unreleased]` items under the new version).
- CI's rolling `test-build` pre-release and the `merged-*` pre-releases stay as they are; they are not versioned
  releases.

## Rules for every task
- Shared systems go in `api` (nor 2026-12-21): any system that more than one mod or feature can build on (scrying, the
  Radiants' Surges, weather, maps, rigs...) lives in `api` once, and each mod adds a tier or modifier layer on top in
  its own data, never a second copy. When a system built inside one mod turns out to be useful to another, move its
  core into `api` first (how: `api/docs/README.md`).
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
