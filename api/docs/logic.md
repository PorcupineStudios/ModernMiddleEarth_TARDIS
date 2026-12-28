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

For buses, all optional: `bank(pos)`, every block that counts as one machine with this one (a row of consoles, or engine
parts joined by conduit), so a bus on one of them takes the ports of all; `hub()`, buses go on through it; `blank(id)`, a port
with no name of its own yet, and `adopt(...)`, which gives it the name of what it was joined to; `pointed(...)`, the port the
player looks at; `onward(id)`, what an input feeds inside, for the inspect tool; `color(id)`, the colour its strand should
have. Buses join ports by name, and an output "Throttle" also feeds "Throttle 1", "Throttle 2" and so on: number equal inputs.

## Boards
- `Circuit` (immutable, codec): parts, wires, the panel's named terminals. Every change returns a new one that is
  already legal; `fit(inputs, outputs)` and `sound()` drop what can't stand. Terminals are nodes -1, -2, ...
- `Board` runs one: `input(i, v)`, `tick()`, `output(i)`, `save()`/`load()`. Every part takes 1 tick and reads last
  tick's values, so loops are safe and the order of parts never matters. A board where nothing changes sleeps.
- `BoardRoutes.lay` puts the wires on the holes; the screen and the wall draw the same routes. Bends keep a hole away from
  parts where they can. `BoardRoutes.marks` says where one output's wires part (knots) and where wires cross (hops).
- A part covers a title row, a row that says what it does (`Circuit.does`: "A - B", from the text `.does` with its settings
  filled in; growing parts list their wired inputs with `.with` between) and its sockets, from row `BoardRoutes.FACE`.
- `Circuit.grown(width, height)` keeps one free socket at the end of every growing part and takes spare ones away. In use
  means wired, or given its own resting value. Gaps stay, so wires never change sockets; parts below are pushed down; with
  no space it stays full (`cramped`). Only the editor calls it: the size is saved in the part, so running and saving never
  depend on it. Also there for editors: `free`, `inserted`, `bypassed`, `swapped`, `nearest`.
- `Frame`: a coloured, named box behind the parts, a "group" to the player. It has no effect. `Circuit.group(i)` takes one
  out with its parts and wires, to be saved or pasted.
- **Custom nodes** (`Customs`): nodes a player made of other nodes. A circuit carries the definitions its parts need, each a
  circuit inside whose terminals are the sockets; a part of kind `custom:<number>` is a copy. `packed` makes one,
  `unpacked` takes one apart, `redefined` changes it for every copy, `pasted`/`knowing` bring some in (the higher `rev`
  wins; two that were changed apart become two kinds). They may lie 8 deep in each other, never in themselves.
  `Board` runs the nodes inside as cells of its own, by path ("4/2"), so a custom node takes no tick of its own and does just
  what its nodes did loose; `value(path, ...)` reads inside. `cost()` counts all that is inside.
- `Delays`: the shortest and longest way from the inputs to any node or output, in ticks, and whether a loop is on it.
- A socket with no wire reads its own resting value (`Part.rests`), which the player sets.

## Parts
`PartTypes` holds the 49 built in, by drawer: logic (And, Or, Not, Xor, Nand, Nor, Xnor, At Least), compare (Above,
Compare, Between), route (Splitter, Split/Join Bits, Split/Join Digits, Switch, Selector, Router, Valve), maths
(Constant, Add, Subtract, Multiply (id `scale`), Divide, Remainder, Smaller, Larger, Average, Limit, Remap, Round, Absolute, Distance,
Change, Dice), time (Hold, Toggle, Pulse, Timer, Wait, Delay, Clock, Counter, Stopwatch), memory (Memory, Memory Bank,
Memory Vault, Recall).

There is no Heading node, on purpose: working out the angle is the player's job (owner, 2026-12-28).

Add one from any mod with `PartTypes.register` during mod construction. It then needs texts (`logic.<ns>.<path>`,
`.desc`, `.does` for its face, new sockets and settings; see `PartType`) and nothing else: tray, screen, saving and wall drawing follow.
A part with a list of sockets grows by itself: put `Setting.grows("inputs", 2)` (or "outputs") first in its settings, make
that many sockets from it, last on their side, and let an unwired one change nothing.
A part's `run` returns true to be run again next tick although nothing changed (timers).

**Memory** remembers as many values as its tier has slots. Write saves on each press, or all the while it is on (a
setting). `Recall` reads a memory on the same board by picking it, with no wire: that is what makes it a variable.
Taking the panel down keeps the board and what it remembers.

## Numbers
`data/<ns>/ringbearer/logic/logic.json` (`LogicTuning`, merged over all mods, live with `/reload`): `part_sizes` (nodes a
part counts as, 1 when not listed), `memory` (slots per memory part), `custom_nodes` (sockets a player
can add to one, size of the board inside), `panels` (inputs, outputs, gates = nodes it holds, board
size in holes), `wire_reach`, `lines` (bus
sizes), `joined` (consoles in a row that share a bus), `sockets` (the most a part grows to, 16).

## Tests
`api/src/test/.../logic/LogicTest` (every part, memory, loops, saving, routes, texts, and 60 random boards that must run
the same with their parts in any order and through saving):
`./gradlew :api:test --tests "*LogicTest*"`, about 12 seconds.
