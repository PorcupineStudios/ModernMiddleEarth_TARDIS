# TARDIS engine: machines built from small blocks

Players build every machine on the ship from one-block parts that work by touching each other. Nothing is placed as a
finished structure; any block can be added, moved or taken out and the machine changes at once.

Status: design, 2026-12-27. Nothing here is built. **Owner's idea** marks what was asked for; the rest is a suggestion.
Builds on `tardis-power.md` (pull request 302) and `tardis-wiring.md` (pull request 303), and replaces the wiring plan's
engine with all its ports on one block. Readable copy: https://claude.ai/artifact/V8HXRPePbm9CP8xFP48oV1 (change both).
**Engine kit replaced:** the owner chose general parts that players make contraptions from, see `tardis-engine-parts.md`.
Don't build the 20 blocks below. Sharing power and finding your way still stand.
**Turned down by the owner:** a placed thruster and a placed steering ring (large structures, not self-made devices).

![A whole ship built from one-block parts and wired to one console](tardis-engine/whole-ship.jpg)

## How building works
**Owner's idea:** From the Depths is the model. Its [fuel engine](https://fromthedepths.wiki.gg/wiki/Fuel_Engines) grows from
a generator (crankshaft, cylinders on it, carburettors, injectors and radiators on those), and its
[custom jets](https://fromthedepths.wiki.gg/wiki/Jet_Engines) are a chain of sections with extras on their sides.
1. Each machine starts from one control block, which holds its wire ports. A wire still goes to what it controls.
2. Other blocks work by touching. No fixed shape and no "structure complete".
3. What a block touches decides what it does. A feed between two cells boosts both, so packing is the puzzle.
4. A block that isn't joined up does nothing and looks dark.
5. Lose a block and you lose what hung off it; lose the control block and the machine stops.

## The blocks

![The 20 blocks](tardis-engine/block-kit.jpg)

| Machine | Block | Goes where | What it does |
|---|---|---|---|
| Engine | **Core** (control) | Start | Artron in, power out. Out: Heat, Power use |
| | Spine | In a line from the core | Carries power along; room for more cells |
| | Cell | Any side of the spine or core | Makes the power, weak alone, two feeds at most |
| | Surge feed | Touching cells | A lot more power for a lot of Artron and heat |
| | Steady feed | Touching cells | Some more power for little Artron |
| | Recycler | Touching a cell | Gives back a quarter of its Artron |
| | Fins | Touching anything hot, one side open | Remove heat, and pass it to more fins |
| Drive | **Drive head** (control) | Start | Power in. In: Throttle. Out: Speed |
| | Coil | Straight line from the head | Adds speed, each one less than the last |
| | Mouth | End of the line, clear space in front | Lets the push out |
| | Booster | Touching a coil | More push for much more power |
| | Focus | Touching a coil | Same push for less power, slower to answer |
| Helm | **Helm** (control) | Start | In: Heading, or Target X and Z; Known X and Z. Out: Over target |
| | Gyro | In pairs, either side of the helm | Turns faster; an odd one pulls to its side |
| Transmission | **Gearbox** (control) | On the conduit from the engine | Takes the raw power |
| | Gear | In a line from the gearbox | Lets more power through at once |
| | Zeiton tank | Touching a gear | Oils it; a dry gear slips and loses power |
| | Divider | End of the line, or on any conduit | Splits the power. In: Share, one for each way out |
| Dematerialiser | **Circuit** (control) | Start | In: Take off, Land, Brake, Clear, Target Y or floor. Out: In flight, Arrived, Start X and Z |
| | Crystal | Touching the circuit or a crystal | Quicker take-off |

- Drive lines side by side with their heads touching are one drive: long is fast, wide is strong.
- A first ship can run conduit straight from the engine to the drive and lose some power.
- Every control block has a Fault output. The dimension circuit stays separate; its Locked output wires to Clear.
- The emergency cooler of the wiring plan is a block that touches fins, with its own On port. Fins alone need no wire.
- Machines can be in any room, together or apart, wherever conduit joins them.
- Code: data-driven block roles (`what it touches`, `what it adds`) so new blocks and themes need no new rules. Work a machine
  out again only when one of its blocks changes, and save only the blocks, never the totals. Joined parts share one port list
  through `SignalPorts.bank` (pull request 303).

## Example engines
`python3 docs/plans/tardis-engine/blocks.py` runs the engine rules above on layouts seen from above. Example numbers.

![Three engines from the same blocks](tardis-engine/three-engines.jpg)

| Engine | Blocks | Power | Power per Artron | Overheats |
|---|---|---|---|---|
| Starter | 9 | 12 | 1.2 | Never |
| Burst | 16 | 72 | 0.69 | In 15 s |
| Long-hauler | 26 | 40 | 1.67 | Never |

Destroying the burst engine's middle spine block cuts it from 72 power to 36.

## If a wire is cut in flight
Both behaviours are decided; which port gets which is a suggestion.

| Port | What happens |
|---|---|
| Heading, Target X/Y/Z, Known X/Z | Keeps its last value |
| Throttle | Drops to 0 |
| Share | Goes back to an even part of what is left |
| Brake, Clear | Goes to off; only matters at the next take-off |

## Sharing power
**Owner's idea:** power leaves the engine by conduit, with splitters on it controlled by input wires. They are called
dividers here, since the wiring already has a Splitter for signals.
- Each way out has a Share port, 0 to 100%. Unwired ways out split what is left evenly.
- It only matters when power is short: the engine has a most it can make at once, and unused power isn't burned.
- Share is the limit; Throttle is how much of it is used. A cut conduit kills everything after the cut.
- Shields charge or you fly, never both. So that an even split doesn't break this, charging needs nearly all of a normal
  engine's power. A second engine could do both.
- Life support and gravity don't hang off this conduit.

## Finding your way
**Owner's idea:** the parts decide the order. A compass dial is easy to get, so players point and go first. Exact
coordinates come from a circuit they build, with dials as multipliers, true or relative as they wire it. A saved home is
only a value in a Memory or Constant node, not a feature of its own.

| Way of steering | Wire | Needs |
|---|---|---|
| By compass | One dial to Heading; 16 steps are the compass points | A dial and one wire |
| By coordinates | Dials through a logic panel to Target X and Z | More dials, a logic panel, number wires |
| Home button | A saved place to Target X and Z | A Memory, or a Constant |

One axis, from nodes the breadboard has (not run yet): three dials x1000, x100 and x10 into Add; Multiply by +1 or -1 (minus
switch); Add Start X or 0 (relative or true); Switch between that and the Memory "Home X"; then Target X.

- Start X and Z are the place the ship stands while parked, and stay there in flight, so they never give its position away.
- The helm aims by adding up speed and time from the start and can't feel the currents. A position fix sends its X and Z to
  Known X and Z, and the sums start again from there.
- Over target turns on when the helm believes it has arrived. Wired to Land, short trips fly themselves.
- Heading wins over Target X and Z while it has a signal.

## How a ship grows

| Ship | Added | What changes |
|---|---|---|
| First flight | A core with a few cells, drive head, one coil, mouth, circuit | Pushes only the way it was built to face |
| More drives | A second drive facing another way | A lever each; half north and half east goes north-east |
| Helm | A helm and a pair of gyros | A compass dial turns all the push to one heading |
| Transmission | Gearbox, gears, Zeiton, divider | Room for a bigger engine and more machines |
| Two engines | A second core | Run one while the other cools |

## Progression test
Scored with `.claude/skills/progression-design` (pull request 300), in its order:
- Building from blocks: 2 2 2 2 2 2 1 2 = 15.
- Drives that push the way they face, then the helm: 2 2 2 2 2 1 1 2 = 14.
- Compass, then coordinates: 2 2 2 2 2 1 1 2 = 14.

## Open questions
1. Is this the right amount of parts? Suggested: build the engine's 7 blocks first and see if it is fun.
2. Does a drive push the way it faces until there is a helm? Suggested: yes.
3. Does the ship always know where it is while parked? Suggested: yes; home and relative coordinates need it.
4. Is a bad layout only weaker, or dangerous? Suggested: only weaker, with overheating as the one danger.
