# Breadboard logic (`api/logic`)

Read when a block should give or take signals, when adding a breadboard part, or when changing how boards run. The
panels, their screen and the wires in the world are the TARDIS mod's: `tardis/docs/wiring.md`.

## Signals
`Signal`: `SWITCH` (on/off), `LEVEL` (0-15, whole), `NUMBER` (any), `ANY` (a socket that takes on what it is given). A
value is a double; `Signal.NONE` (NaN) means "no signal", which is not 0. Compare with `Signal.same`, never `==`.
- Into a level or number socket, on counts as 15 or 1. Nothing but on/off goes into an on/off socket: the player picks
  a compare part, so it is always visible when a number counts as on.

## Giving a block ports
Register the block capability `SignalPorts.BLOCK` for your block entity. `ports()` lists them (`Port`: id, name, kind,
output or not, where it is, the way a wire leaves, and `row`, the axis its neighbours stand along). The wiring calls
`read(id)` on outputs each tick and `write(id, value)` on inputs only when a value changed; a port whose wire is gone
is written `NONE`, which it treats as 0 or off, unless it is a "set" port (`keeps`), which holds its last value until a
new one comes (the owner, 2026-12-26: "some ports are set, constant inputs go to 0 at once"). A machine of several blocks answers `home(clicked)` with the block that has the ports.

## Boards
- `Circuit` (immutable, codec): parts, wires, the panel's named terminals. Every change returns a new one that is
  already legal; `fit(inputs, outputs)` and `sound()` drop what can't stand. Terminals are nodes -1, -2, ...
- `Board` runs one: `input(i, v)`, `tick()`, `output(i)`, `save()`/`load()`. Every part takes 1 tick and reads last
  tick's values, so loops are safe and the order of parts never matters. A board where nothing changes sleeps.
- `BoardRoutes.lay` puts the wires on the holes; the screen and the wall draw the same routes.
- A socket with no wire reads its own resting value (`Part.rests`), which the player sets.

## Parts
`PartTypes` holds the 45 built in, by drawer: logic (And, Or, Not, Xor, Nand, Nor, Xnor, At Least), compare (Above,
Compare, Between), route (Splitter, Split/Join Bits, Split/Join Digits, Switch, Selector, Router, Valve), maths
(Constant, Add, Subtract, Scale, Divide, Remainder, Smaller, Larger, Limit, Remap, Round, Absolute, Distance, Heading,
Change, Dice), time (Hold, Toggle, Pulse, Timer, Wait, Delay, Clock, Counter, Stopwatch), memory (Memory, Memory Bank,
Memory Vault, Recall).

Add one from any mod with `PartTypes.register` during mod construction. It then needs texts (`logic.<ns>.<path>`,
`.desc`, new sockets and settings; see `PartType`) and nothing else: tray, screen, saving and wall drawing follow.
A part's `run` returns true to be run again next tick although nothing changed (timers).

**Memory** remembers as many values as its tier has slots. Write saves on each press, or all the while it is on (a
setting). `Recall` reads a memory on the same board by picking it, with no wire: that is what makes it a variable.
Taking the panel down keeps the board and what it remembers.

## Numbers
`data/<ns>/ringbearer/logic/logic.json` (`LogicTuning`, merged over all mods, live with `/reload`): `part_sizes` (room a
part takes, 1 when not listed), `memory` (slots per memory part), `panels` (inputs, outputs, gates = room, board size
in holes), `wire_reach`.

## Tests
`api/src/test/.../logic/LogicTest` (every part, memory, loops, saving, routes, texts):
`./gradlew :api:test --tests "*LogicTest*"`, about 12 seconds.
