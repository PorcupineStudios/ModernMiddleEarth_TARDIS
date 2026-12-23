# The shared API (`ringbearer_api`): package map

What more than one mod needs lives here. Every mod in the repo depends on the API, and it depends on none of them.
Code: `api/src/main/java/com/porcupinestudios/ringbearer/api/`. Client-only code is under `client/` and is never
referenced from common code.

| Package | What it is | How-to |
|---|---|---|
| `history` | The world history log, time shifts and rewinds | root `CLAUDE.md` |
| `time` | The world clock, day models, played time, time layers, time energy | `time-layers.md` |
| `record`, `paradox` | The block and entity recorders; the paradox meter, its rules and echoes | `recorder-and-paradox.md` |
| `age` | Timelines and ages | `ages.md` |
| `weather` | The simulated weather: worlds, the model, storms, storm walls, commands, network | `weather.md` |
| `exposure` | Wind exposure, roofs, rooms and underground, for every world | `exposure.md` |
| `world` | Which world is which, the start world, spawns | `docs/plans/world-structure.md` |
| `map` | The map key's network side (the ink map is coming: open PR "ink map, first slice") | root `CLAUDE.md` |
| `rig`, `navigation` | Big creatures: rigs and large navigation | `rigs.md`, `large-navigation.md` |
| `variant` | Mob variants and runtime skins | `mob-variants.md` |
| `disguise` | Any living thing looking, sounding and hunted like another; how the change is drawn | `disguises.md` |
| `people` | Taking people whose life is data (colonists), wearing their place, giving them back | `people.md` |
| `condition` | One registry of condition types (unlocks, quests, story, research) | root `CLAUDE.md` |
| `provider` | Things a mod answers for the others (wind, temperature, seasons, roads, towns, maps, planets, crash sites, ...) | root `CLAUDE.md` |
| `data` | Loaders: `CodecJsonLoader` (a folder of entries by codec), `MergedJsonLoader` (one settings file every mod adds to) | below |
| `client` | Weather on the client (`ClientWeather`, `WindPush`, `SkyLayers`, `SkyMask`), the map key, quality presets, bug reports, rig and variant rendering | `quality-presets.md` |
| `mixin` | The API's mixins (weather, recorder, variants, respawn) | |

## Moving a system into the API
When something built for one mod turns out to be universal (the weather on 2026-12-10, exposure on 2026-12-18):
1. Give it a package named for what it is (`exposure`, not `survival`), and a how-to in `api/docs/<system>.md`; add
   it to the table above and to the root `CLAUDE.md`'s list.
2. Leave the mod-specific part in the mod and give the API a hook for it, set by the mod at start-up: a provider
   (`provider/Providers`), a registration (`Weathers.register(WeatherWorld)`), or a plain function field when only one
   mod will fill it (`Rooms.heatPower`, `WeatherSim.calendar`).
3. Data goes under `data/<ns>/ringbearer/<system>/` (client resources `assets/<ns>/ringbearer/<system>/`) so it can't
   clash with a mod's own folders. A settings file every mod adds to loads with `MergedJsonLoader`: the API ships the
   numbers and vanilla's blocks, each mod ships only its own blocks.
4. Configs move to an API config (COMMON or CLIENT, own file name) and the mod's old key is named in the comment.
5. Move the GameTests or keep them in the mod that has the world they need; say where in the how-to.
6. Update the mod's docs to point at the API's.
