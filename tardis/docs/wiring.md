# Wiring and logic panels

Read when the task touches wires, the Wire Spool, Splitter, Signal Plate, logic panels or their screen. The logic itself
(signals, parts, boards) is in the API: `api/docs/logic.md`. Design, tutorial and what comes next (bus casings, engine
ports, control panel plugs): `docs/plans/tardis-wiring.md`.

## Blocks and items (`wiring/`)
- **Wire Spool** (`WireSpoolItem`): click a port, then the port it goes to (either end first). A click on a bare block
  between them makes the wire go past there. Sneak-click a port takes its wires off. Use in the air: next colour. A new
  wire takes the next colour by itself, and its kind from the output it starts at.
- **Logic panels**, small 1x1, medium 2x1, large 3x2: one block entity, at the bottom left, holds the board. Clicking
  opens the breadboard. A broken panel drops with its board in it.
- **Splitter**: one strand in, four copies out. Clicked, it splits a level into its 4 bits instead.
- **Signal Plate**: a wire's level to redstone, or clicked over, redstone to a wire. Any block that gives redstone
  power (lever, button, detector) is also an output by itself (`Ports.Redstone`).

## Wires (`WireNet`, one per level, saved data `tardis_rb_wires`)
- A wire is a path of surfaces (block and face), a lane (0-7) and two ends; its exact line is worked out from those
  (`WirePath.line`), the same on server and client, and never saved.
- Every cable is **1 x 1 pixel** (decided 2026-12-26). Lanes are 2 pixels apart, so 8 fit side by side with gaps. Wires
  along one axis lie on the surface and those along the other pass over them, so crossings never touch.
- At a machine strands fan out (`WirePath.fan`): straight out, along the row of ports at their own lane's distance, then
  off. The lane with the least overlap with the machine's other wires wins.
- Every tie in the search is settled by position, never by hash order: enum hashes differ in each run, which made routes
  (and a test) differ between runs. If every lane would touch another wire, up to 5 ways round are tried (`TRIES`).
- Built over: it finds a new way. No way, or an end gone: it is cut and its input is told "no signal"
  (0 or off), unless the input is "set": then it keeps its last value. A panel's inputs have a button for that.
- Values are carried each tick, only when changed, and sent to players every 2 ticks.

## Client (`client/wiring/`)
- `WireClient`: cables are baked into chunk meshes (`AddSectionGeometryEvent`), so they cost nothing per frame; only the
  lit pixels of on/off strands that are on are drawn each frame. Also the spool's preview and port labels.
- `PanelRenderer`: the real board in small on the wall. `LogicScreen`: the breadboard. `WireLook`: how strands look,
  shared by all three.
- `LogicScreen` says "node" to the player for what the code calls a part (the owner, 2026-12-27: "nodes: x/y", not
  room). Every edit goes through `commit`, which also grows parts (`Circuit.grown`). `Finder` is the list at the mouse:
  Space, double or right click on bare board, a wire let go over it, or S to swap a part.
- Taken from other node editors (2026-12-27): sockets that grow (ComfyUI autogrow, Grasshopper Merge), the list when a
  wire is let go and Alt+click to unplug and C to frame (Unreal Blueprints), dropping on a wire and removing with the
  wire kept (Blender). Blender's users complain that dropping on a wire joins by accident, so only a part with no wires
  does it, the wire lights up first, and Alt stops it.
- `LogicExamples`: ready-made boards from `assets/<ns>/logic_examples/*.json`; any resource pack can add one.

## Tools and tests
- `tools/wiring_art.py` makes all textures, models, block states, recipes and the example boards. Change it, not them.
- GameTests, batch `wiring`: `CI_GAME_JVM="-Dringbearer.gametest.only=wiring" ./ci.sh tardis`.
- `TARDIS_RB_WIRING_PREVIEW=1` with a quick-play save (`docs/headless-client.md`): builds a wired room, uses the screen
  with real mouse events, checks each step (`[wiring preview]` in the log) and takes screenshots
  (`run/screenshots/wiring_*.png`). About a minute.
- Pitfall: text over the world needs its dark backing drawn first in its own batch, or it covers the letters.
