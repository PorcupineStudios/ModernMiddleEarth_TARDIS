# TARDIS Engine (`engine/`, mod id `tardis_engine`)

An engine you build from generic parts, simulated part by part. Depends on NeoForge only, so its jar drops into any
profile. Design and decisions: `docs/plans/tardis-one-engine.md`. First playable version: redstone drives it; the
wires, consoles and logic panels of the TARDIS mod are not connected yet.

## Layout
- `sim/`: the physics, without Minecraft (`BatchTest` runs it in a second). `Node` = one space (a whole tank, or one
  pipe block) with one temperature; `Flow` = an opening at a height; `Heat` = touching faces. Heat is only moved.
- `world/EngineWorld`: one per dimension (SavedData). Finds tanks and pipes when a part changes, builds the `Sim`,
  steps it, breaks parts, runs taps and conduits, feeds sensors, saves. `Tank` = a closed space. `FirstEngine` = the
  guide's example (`/engine example`), also what the GameTest runs from empty to lit lamps.
- `block/EnginePipe`: every part that sits in a line (pipes, valve, pump, filter, release). A pipe joins only what it is
  placed against; sneak + empty hand joins or parts a side. `COLLAR` = it plugs a hole in a wall and is drawn as wall.
- `client/`: red-hot metal, sensor numbers, gunk seen through an open hatch.
- Data, reloads live: `data/tardis_engine/engine/` (`fluid/*.json` property sheets, `parts.json` every number,
  `heat_sources.json`, `loads.json` what a hatch takes).
- Textures, models, block states, loot, recipes, tags and lang are all generated: edit `tools/engine_assets.py`, run it
  from `engine/`, never the JSON.

## Rules
- Generic parts only: no part named for one solution, none called "auto". Logic decides, parts do physical things.
- Nothing is destroyed: `Parts.BROKEN` stays in place, leaks and is mended with iron.
- A sensor shows a raw number, never a judgement.
- Multi-block pieces must look like one machine: walls share one seamless texture, trim only on outer edges.

## Pitfalls
- A liquid step moves the layer at the opening and the ones above it. Taking only that layer let a film of waste dam a
  whole pipe.
- `SQUEEZE` (bar per overfull volume) also sets how fast a pump can push through a full pipe. Stiffer = slower.
- Vapour pressure is cut to zero far below boiling, or a little cold water freezes itself.
- `walls` of a tank are the blocks its inside touches. Edges and corners are `frame`: they only glow along.
- Opening a hatch needs an empty tank; loading needs it shut.

## Tests
`./gradlew :engine:test` (physics) and `:engine:runGameTestServer` (8 GameTests, about 40 s; `-Pshow` prints output).
Not connected or provisional: the tap and lamp, raw cells (creative only), mixed grades (averaged), waste (no use).
