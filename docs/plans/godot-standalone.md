# The Nerdverse as a standalone Godot game (2026-12-18, proposal)

nor asked how the project would be made in Godot. The frame: Tolkien and Stormlight can't be sold, so the game is a
**paid original game with strong mod support**, and fans bring Middle-earth, Roshar and the rest as mods. The
Minecraft modpack keeps going meanwhile; nothing here replaces it until the game can stand on its own.

Nothing in this plan is built or tested. Engine facts were checked on 2026-12-18 (Godot 4.7.2 is the current stable).

## 1. What changes, honestly
Minecraft gives the modpack a great deal for free, and every bit of it has to be built:

| Free in Minecraft | In Godot |
|---|---|
| Editable block world, chunks, lighting, saving | Voxel terrain module + our own chunk saves |
| Player, inventory, crafting, items, tools | Write them (the biggest hidden cost) |
| Mobs, AI, spawning, combat | Write them; rigs and navigation carry over as designs |
| Multiplayer, server, sync | Godot's multiplayer API, server-authoritative from day one |
| Create, Distant Horizons, Iris, FTB Quests | Our own machines, LOD terrain, shaders, quest book |
| A modding ecosystem and launcher | Our mod loader, SDK and Steam Workshop |

What carries over is the part that took the most thought: the **designs and simulations** in `api/` and the plans in
this folder. Most of `api/` is plain logic over grids, ticks and data files, and ports almost line for line.

## 2. Engine choices (recommended)
- **Godot 4.7, C# for the game core.** The team writes Java; C# is closest, so `weather/`, `history/`, `record/`,
  `time/` and the shelter sweep port nearly class by class. Hot loops (weather grid, shelter sweep, recorder
  compaction) move to compute shaders or a C++ GDExtension only when a profiler says so.
- **Voxel world: Zylann's Voxel Tools** (blocky mesher, LOD terrain, streaming, editing; MIT). Blocks stay, because
  building, the block recorder, paradox, colonies and highstorm shelter all assume an editable world. Voxel Tools is
  mainly an engine module (a custom Godot build, which we'd ship anyway) with a GDExtension build too. The first spike
  must prove it holds our view distances.
- **Data stays data.** Every tunable number keeps living in JSON (today's rule), loaded by a registry with hot reload
  (the `/reload` of the game). This is also the mod format.
- **Multiplayer**: one authoritative server (a headless Godot export), clients predict movement only. Single player
  runs a local server, as Minecraft does, so there is one code path.
- **Not chosen**: GDScript for the core (too slow for the sims, weak typing for a codebase this size); Unreal or
  Unity (licence costs, heavier, worse for mods).

## 3. Mods: the business model rests on this
- A mod is a folder or `.pck`: JSON data (blocks, items, biomes, mobs, rigs, weather settings, ages, quests),
  assets (models, textures, sounds) and optional **GDScript** for behaviour. Godot loads packs at runtime
  (`ProjectSettings.load_resource_pack`).
- The core exposes the same seams the `api/` mod has now: registries for conditions, providers (wind, temperature,
  roads, maps), time layers, world registration (`Worlds`), rig and navigation profiles, weather worlds. A mod that
  adds "Middle-earth" registers a world, its map, its weather settings and its content, exactly as `lotr/` does today.
- Script mods run with a restricted API (no file or network access outside their folder); data-only mods need no
  trust at all. Steam Workshop for distribution.
- **We ship the first big mods ourselves as open examples** (a Middle-earth-like and a storm-world one would be the
  obvious tests), but the fan IP versions are free, unofficial, and not ours to sell. The paid game ships only
  original worlds and names.

## 4. What the paid game is
An original setting built from the systems that are ours: a damaged time ship found as a wreck and repaired (the
TARDIS stages, original name and look), worlds reached through it, each with simulated weather and seasons, storm
worlds where shelter matters, big procedurally animated creatures, colonies that grow into realms, and time travel
over a world that remembers every change. Names, lore and art are new; any resemblance to the source IP stays in
mechanics only.

## 5. How the existing systems carry over

| Today (`api/` and mods) | In Godot | Effort |
|---|---|---|
| `weather/` simulated atmosphere, storms, rain shadows, storm walls | Same model in C#, one grid per world; clouds and rain from its output; compute shader later | Port, M |
| Highstorm shelter (lee-line sweep per column) | Same sweep over the voxel column tops, updated on block edits | Port, S |
| Wind exposure, body temperature (`Providers.wind/temperature`) | Same providers in the core registry | Port, S |
| `time/` world clock, seasonal days, time layers | Port; drives Godot's sun, sky and environment | Port, S |
| `history/`, `record/` block and entity recorder, `paradox/` | Port; chunk deltas saved beside chunks; rebuild a past tick by applying deltas backwards | Port, M |
| `rig/` IK legs, springy chains, keyframed actions, part hitboxes | Rig JSON kept; Godot's `Skeleton3D` with its IK and spring-bone modifiers do the bones, our driver does gait and foot placement on voxel ground | Rewrite, L |
| `navigation/` size profiles, clearance grid, crushing, steering | Keep our clearance grid (a baked navmesh on editable voxels is too slow to rebake); `NavigationServer3D` only for small mobs | Port, M |
| `variant/` mob variants painted at runtime | A shader pass over the mob's own texture, cheaper than today | Rewrite, S |
| Maps (`MapProvider`, the M key) | A texture built from world data per world, with the same provider seam | Rewrite, S |
| `condition/`, ages, quests | Port the registries; quest book is our own UI | Port, M |
| Colonies (`ringrealms`) | Logic ports; colonist bodies, jobs and UI are new | Port + new, XL |
| TARDIS console, interior rooms, Architect | New: a separate scene per interior (no dimension trick needed), stations as interactable nodes | Rewrite, L |
| Quality presets | Godot project settings presets, simpler than today | New, S |
| Content data (`lotr/` 25k JSON, Roshar data) | Stays in mods; converter scripts in `converter/` adapted to output the new formats | Script, M |

## 6. Milestones (small team, honest pace)
1. **Spike (6-8 weeks)**: Voxel Tools world with LOD at our view distance, a walking player, edit and save blocks,
   one rigged creature walking on the voxels, a headless server with two clients. Decides go or no-go.
2. **Survival core (3-4 months)**: inventory, items, crafting, tools, simple mobs and combat, day and night from the
   world clock, settings and quality presets. Data-driven from the start.
3. **Living world (2-3 months)**: weather sim and seasons, wind and temperature, storm world with shelter sweep,
   world map. First playable vertical slice.
4. **The ship and time (3-4 months)**: wreck and repair stages, travel between worlds, block and entity recorder,
   time travel, paradox. This is the game's hook.
5. **Mod SDK (2 months, overlapping)**: mod loader, documented registries, an example mod built only through the SDK,
   Workshop upload. Port a slice of the existing mods as the test.
6. **Colonies (4-6 months)**: Ring Realms' founding, needs, jobs and logistics in the new engine.
7. **Early Access**: Steam page, demo from the vertical slice, then Early Access once 1-4 and the SDK hold together.

Roughly 18-24 months to Early Access for two or three people working steadily; the spike is the honest test of that.

## 7. Where it would live
A new repository (the game is paid and closed, or source-available, while this repo is public). Shared design docs
can stay here and be linked. This repo's `converter/` and tools are the bridge for fan mods.

## 8. Open questions for nor
- Go ahead with the spike, and in a new private repo?
- C# core (recommended) or GDScript-first?
- Keep blocks (recommended, the systems need them) or a smoother non-blocky look on the same voxel engine?
- Who besides nor (and Aaron) works on it, and how much time a week? That sets the milestone dates.
