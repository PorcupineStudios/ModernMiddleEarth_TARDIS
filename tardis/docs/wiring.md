# Wiring and logic panels

Read when the task touches wires, the Wire Spool, Splitter, Signal Plate, logic panels or their screen. The logic itself
(signals, parts, boards) is in the API: `api/docs/logic.md`. Design, tutorial and what comes next:
`docs/plans/tardis-wiring.md`. What is wrong with it and what to do about that: `docs/plans/tardis-wiring-review.md`.

## Blocks and items (`wiring/`)
- **Wire Spool** (`WireSpoolItem`): click a port, then the port it goes to (either end first). A click on a bare block
  between them makes the wire go past there. Sneak-click a port takes its wires off. Use in the air: next colour. A new
  wire takes the next colour by itself, and its kind from the output it starts at.
- **Logic panels**, small 1x1, medium 2x1, large 3x2: one block entity, at the bottom left, holds the board. Clicking
  opens the breadboard. A broken panel drops with its board in it.
- **Splitter**: one strand in, four copies out. Clicked, it splits a level into its 4 bits instead.
- **Signal Plate**: a wire's level to redstone, or clicked over, redstone to a wire. Any block that gives redstone
  power (lever, button, detector) is also an output by itself (`Ports.Redstone`).

## Buses, consoles, screens, covers (2026-12-27)
- **Buses** (`Bus`, `BusItem`), 4, 8, 16 or 32 lines (`lines` in `logic.json`): click a machine, then the other. It
  joins every port of the two with the same name, and says how many lines are missing if it is too small. A bigger bus
  on the same two takes the old one's place. A strand in a bus is a `Wire` with `runs` (bus, lane, direction).
- **Matching** (`WireNet.Trunk.plan`): same names first; then "Throttle" also goes to "Throttle 1", "Throttle 2"; then
  ports with no name yet (panel, screen) take the name of what is left. It runs again when a port is renamed or added.
  A bus with no matches is laid too and says which lines aren't connected. The player picks where a line goes
  (`WireNet.choices`, `choose`); such a line (`Spot.chosen`) no longer follows names.
- **Hub** (`HubBlock`): buses that meet in it are one trunk, so one console bus goes on as small ones to several
  machines. A line that goes several ways is one line in the shared bus.
- **Consoles** (`DeskBlock`: desk, table, wall; oak, iron, bronze): 4 x 2 slots, each its own line, so one block is never
  more than 8. Blocks side by side are one bank: a bus on any of them takes all, up to `joined` blocks, which is never
  more than the biggest bus. Controls (`Control`) are items that take 1 to 4 slots.
- **Console editor** (`ConsoleScreen`, from a bare slot or a sneak-clicked control): the whole row, controls dragged from the
  tray, free labels (`DeskBlockEntity.Label`), where each line comes out (`Fitted.outlet`, a `Side` and a place on it), and
  "Goes to". Controls have no names, only their lines do (the owner, 2026-12-27); gauges, lamps and readouts have a label.
- **Screens** (`DisplayBlock`): blocks in one plane join to a rectangle. Every wire or line into any of them is a value,
  shown as number, bar, dial or lamp (sneak-click it).
- **Many screens** (the owner, 2026-12-28: players will have a lot of them, performance is a big deal): `DisplayNews` sends
  only changed values, all screens in one packet, ten times a second within 48 blocks and once a second to everyone else
  who has the chunk (so nobody walks up to an old value); the whole block entity only when its setup changes.
  `DisplayRenderer` keeps each value's drawing (`Mesh`) until it changes (`DisplayBlockEntity.looks`), draws only sides
  facing the reader, thin edges within 4 blocks, no writing under about 3 pixels, and nothing from the back. 60 screens
  with 4 dials (`ConsolePreview`, processor time in the cloud): 7.9 ms and 196,800 corners a frame before, 0.55 ms and
  32,640 after. Everything on a screen must glow, or `Mesh` would have to depend on the light.
- **Covers** (`CoverBlock`, up to six plates in a block, 5 or 8 pixels deep): look like the block behind them or one that was
  sneak-clicked. They have no outline while a wiring tool is in the hand, so wires can be reached through them, and
  wires can be laid under them.
- **Inspect** (`client/wiring/Inspector`): with the spool in the hand, look at a strand, port or control: all of its run
  lights up, through walls and covers, with its name, value, length and what it reaches.
- A machine made of several blocks answers `SignalPorts.bank`; what a machine can say about itself is in
  `api/docs/logic.md`.

## In step
- One order each tick for a whole level: buses are checked, all boards run on last tick's values, then all wires are read,
  then all are written. So the order of blocks, chunks or wires never matters. Each node takes one tick, a wire none, a
  Splitter block one.
- Nothing is timed by the clock on the wall: a slow server makes everything slower, together.
- Machines joined by wires are one ship (`WireNet.resting`): while a chunk of any of them isn't running, all wait.
- Boards and wires are in different files. A normal stop saves both at one moment; after a crash they can be from
  different autosaves, as everything in the game, and set themselves right as values come in; what a memory
  took in between is lost.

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
- **Custom nodes** (the owner, 2026-12-27: saved groups must be nodes with nodes inside): `LogicScreen.pack` makes the picked
  nodes one node; `enter`/`leave` open and close it. The screen keeps the panel's whole circuit (`root`) and the ids of the
  open nodes; `circuit()` is what is shown, and `commit` puts a change back into the definition (`Circuit.redefined`), so
  every copy has it. Undo keeps whole circuits. A copy that grew over a neighbour moves (`settled`).
- Saved nodes (`LogicGroups`, "My nodes"): files in the game folder, `ringbearer/logic_groups/*.json`, each a `Circuit` with one
  custom node on it (`Circuit.holding`). A saved node that is changed on a board is written again when the player leaves it.
  Other panels keep their version until the player clicks "Use the saved one". Files from before (a frame with loose
  nodes) are read as one node.
- `WiringNet.Edit` sends the circuit as compressed NBT: a client may send only 32 KB at once.
- `Delays` (API) gives each output its delay in ticks; amber when ways of different length meet there.
- `LogicExamples`: ready-made boards from `assets/<ns>/logic_examples/*.json`; any resource pack can add one.

## Tools and tests
- `tools/wiring_art.py` makes all textures, models, block states, recipes and the example boards. Change it, not them.
- GameTests, `WiringTests` and `ConsoleTests` (lag, restart, half-loaded ship):
  `CI_GAME_JVM="-Dringbearer.gametest.only=wiring.*|consoles" ./ci.sh tardis`.
- `TARDIS_RB_WIRING_PREVIEW=1` with a quick-play save (`docs/headless-client.md`): builds a wired room, uses the screen
  with real mouse events, checks each step (`[wiring preview]` in the log) and takes screenshots
  (`run/screenshots/wiring_*.png`). About a minute. `=consoles` does the same for buses, consoles, screens and covers.
- Pitfall: text over the world needs its dark backing drawn first in its own batch, or it covers the letters.
