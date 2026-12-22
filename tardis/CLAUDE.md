# TARDIS: Ring Bearer (Minecraft 1.21.1 NeoForge)

Mod id `tardis_rb` (Aaron's name TARDIS_RB; NeoForge needs lowercase), main class `TardisRB`, package
`com.porcupinestudios.tardisrb`. A clean rewrite of the TARDIS Mod + TardisTimeTravelAddon for a progression modpack:
a wrecked TARDIS crash-landed in Middle-earth, repaired stage by stage. DarkholmeTenk/TardisMod is reference only;
copy no code or textures (Aaron makes the art).

## Read first
- Port plan (decisions, progression, phases): https://claude.ai/artifact/DD8D3rShdupt1xVSpx16XZ
- Code architecture and hooks: https://claude.ai/artifact/ELT5R1mp3XythfpsNpyKJE
Read both with the Claude Docs tools, not a web fetch. Add notes in `docs/<area>.md` as systems get built, and a row here.

| Read when the task touches | File |
|---|---|
| TARDIS record, data folders + validator, unlocks, conditions, repairs, damage, stages, `/tardis` | `docs/progression.md` |
| Police box, interior dimension and plots, crash site, salvage, short hops, Create winder | `docs/wreck-flight.md` |
| Repair Station, the repair core under the console (`block/RepairCoreBlock`, `client/RepairCoreRenderer`, `core/layout.json`), the basement floor grating, the repair/upgrade tree screen, timed research and stat bonuses, exterior looks, explosion damage | `docs/repair-loop.md` |
| Adding rooms, the room cap, room templates and layout | `docs/rooms.md` |
| Empty shells, real-size room placement, spur corridors, service ducts, duct grating | `docs/shells-and-ducts.md` |
| The Regenerator: rebuilding an interior in place round players' blocks, red outlines, force (`interior/Regenerator`) | `docs/regenerator.md` |
| Room and corridor themes per interior version: block slots swapped 1 for 1, custom room/hull overrides, restyling (`interior/Themes`, data `tardis/theme/`) | `docs/themes.md` |
| The Architect: rooms on a grid, corridor tiles, moving rooms with their contents, the Architect screen | `docs/architect.md` |
| The dead TARDIS: wreck room, torn hull and breach barriers, the wreck console style, the interior sky (`tools/wreck_room.py`, `tools/wreck_console.py`, `client/InteriorSky`) | `docs/dead-tardis.md` |
| Dimension travel: destination files, jumps, the console's destination picker | `docs/destinations.md` |
| The see-through door (Immersive Portals, required), portals for space | `docs/door.md` |
| Create: Aeronautics / Sable ships beside Immersive Portals and turned gravity (`compat/sable`) | `docs/sable.md` |
| Space: full-size planets, orbit layers, going up/down, wrapping + seam portals, the globe (`space/`, `SkyLink`, `client/Globe*`) | `docs/space.md` |
| Solar system zone: planets as balls, every body pulls, the sun, layer <-> system, free tilt while floating (`gravity/Tilt`) (`space/StarSystem`, `Systems`, `client/SystemRenderer`) | `docs/solar-system.md` |
| Gravity and orbits in space, no drag, thrust, the `/gravity` command, gravity direction (Gravity Changer port, `gravity/gc`) (`space/Orbits`, `gravity/`) | `docs/gravity.md` |
| The 39 small console controls (flight, 1.7.10-style classic and coordinate sets): models, animations, generator (`tools/flight_controls.py`) | `docs/flight-controls.md` |
| **Built (slices 2-4) + plan**: free flight: loose box entity, thrusters, phase, piloting (`flight/FreeFlight`, `Piloting`, `entity/TardisBody`, `client/PilotClient`), space | `docs/free-flight-plan.md` |
| The time vortex: dematerialising flies the box through a tunnel, dodging lightning arcs, to the destination; TARDIS health, inaccuracy and crash landing; wormholes, their exit weights (`tardis/wormhole`), scanner and stabilizers (`progression/Health`, `vortex/Vortex`, `vortex/Wormholes`, `entity/Wormhole`, `entity/VortexArc`, `client/VortexRenderer`, `client/WormholeRenderer`, `client/ArcRenderer`, `tools/vortex_texture.py`) | `docs/vortex.md` |
| Running the game client headless in the cloud sandbox (Xvfb, screenshots, quick play into a save) | `docs/headless-client.md` |
| Time travel: who is in which moment, the console's time controls, `/tardis time`, the `time_travel` feature (`time/`) | `docs/time-travel.md` |
| Chrono-Glasses, the Time Watch, the timeline and markers, the time HUD and its look (`time/gear/`, `client/time/`, `net/TimeNet`) | `docs/time-gear.md` |
| The engine (furnace-boiler under the Create room's console) and its ports (`engine/`, `tools/engine_room.py`) | `docs/engine.md` |
| The console room, the console, its stations, sockets, tiers and interior styles (data `tardis/station/`, `tardis/control/`, `tools/console_stations.py`, `tools/console_kinds.py`), clicking controls, the monitor per side, Jade | `docs/console.md` |
| Vashta Nerada: swarms, hives, the extra shadow, suits, parley, their gear (`creature/vashta`, data `tardis/vashta/`, `tools/vashta_art.py`, `tools/vashta_sounds.py`) | `docs/vashta-nerada.md` |
| The Great Library: the structure, its layout, lights, nodes, vault, core, ticket (`creature/vashta/library`, data `tardis/great_library/`, `tools/library_*.py`) | `docs/great-library.md` |
| The Cyberman Mod (required, private dependency; its jar brings Immersive Portals): the addon plan, `compat/cyberman`, faction bridge | `../docs/plans/cyberman-addon.md` |

## Build
From the repo root: `./gradlew :tardis:build` (jar in `tardis/build/libs/`), `:tardis:runClient`, `:tardis:runServer`,
`:tardis:runGameTestServer`, `:tardis:runData`. Dev runs load the shared API too. Shared rules are in the root `CLAUDE.md`.

## Rules for every task
- No feature is on by default in code: it exists only if a data file defines it and `Unlocks` allows it.
- Numbers (ranges, costs, caps, stage repair lists) live in datapack JSON, never Java constants.
- State changes go only through `TardisRecord` methods, which fire events and sync.
- Other mods only inside `compat/<modid>`, loaded when `ModList.isLoaded`. Create is the only hard dependency.
- Never depend on the LOTR port (`lotr/`). Anything the two mods share goes in the shared API (`api/`).
