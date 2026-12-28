# TARDIS wiring: plan and tutorial

Status, 2026-12-27: everything here except the machines at the far end (engine, dimension circuit, teleporter) and dimension and record strands is built (`tardis/docs/wiring.md`, `api/docs/logic.md`). What is weak about it: `tardis-wiring-review.md`. The circuits are tested by `python3 docs/plans/tardis-wiring/logic.py`.

Wires carry orders from your controls to the ship's machines, and carry readings back. You click where a wire starts and where it ends, and it lays itself.

**Built and tested in the mod (draft):** wires, buses in four sizes, hubs, consoles with controls you choose, display screens, covers, the inspect tool, the splitter, three logic panels, the breadboard with groups, and memory. **Still a plan:** the engine's ports, the dimension circuit, and dimension and record strands. No person has played it yet.

**Decided** marks what the owner has said. Everything else is a suggestion to accept or change.

![Concept art: a console panel joined to an engine by two floor buses](tardis-wiring/overview.jpg)

## How it works

A **control** (lever, dial, button) sends a signal. A **strand** carries it through a **bus**, a slim open casing on the floor or wall. A **port** on the engine receives it. Power is separate: Artron runs in its own chunky conduit.

1. Buses sit on the block grid. No loose, swinging cables. **(Decided)**
2. Pick a start and an end, and the wire finds its own route. No menu on each bus. **(Decided)**
3. You can always follow a wire by eye. **(Decided)** Its colour never changes on the way, and a bus shows every strand it holds: 4, 8, 16 or 32, in layers of 8.
4. A strand may change lanes between buses. **(Decided)** You see a small kink where it does.
5. Every cable is a real 3D cord, exactly 1 pixel wide and 1 pixel tall. **(Decided)**
6. Strands never join by touching. They meet only at a port or a logic gate.
7. An output can feed many wires. An input takes **one**, so there is never a doubt about what drives it.
8. A cut wire is not the same as a zero. The port sees "no signal", shows a dark socket and uses its safe setting.

### Five kinds of strand

| Strand | Looks like | Carries | Use it for |
| --- | --- | --- | --- |
| On/off **(Decided)** | Dark cable with coloured pixels that light when on | True or false, nothing else | Switches, buttons, lamps, logic |
| Level | One plain colour | 0 to 15, like redstone | Levers, dials, heat, throttle |
| Number | Bright all along, with paler pixels | Any exact figure, minus included | Coordinates, speed, distance |
| Dimension **(Decided)** | Suggested: gold and violet pixels | Which world | The dimension circuit |
| Record (later) | Coloured with brass bands | What an item or creature is | Teleporter filters, sensors |

![Close-up of a bus showing all five strands as square one-pixel cables, and a lane change](tardis-wiring/strands.jpg)

In the game today, without the casing:

![Game screenshot: one-pixel cables held to the floor by bronze clips, running up a wall into logic panels](tardis-wiring/wires-in-game.jpg)

A button needs no strand of its own. It sends an on that lasts a moment, called a pulse.

**Which cord fits which port?** The tool refuses a wrong cord and says why.

| Port | On/off | Level | Number |
| --- | --- | --- | --- |
| On/off, such as Brake | Yes | No: use an Above gate to choose the point | No: same |
| Has a top value, such as Throttle | Yes: off is 0, on is full | Yes: 15 is 100% | Yes: the exact percentage |
| No top value, such as Target X | No | No: use a Multiply node | Yes |

### The casing matches the room

Only the casing changes between themes. The strands look the same everywhere, so a wire is read the same way in any ship.

![A bronze standard bus with small roundels beside a dark, riveted Create bus](tardis-wiring/themes.jpg)

## Tutorial: wire a ship you can fly

You need a control panel, an engine fed with Artron, the wiring tool, and some on/off, level and number strands. By lesson 5 the ship flies.

### Try it in the game today

These steps use only what is built. The lessons after them show where it is going.

1. Craft or take a **Wire Spool**, a **Small Logic Panel** and a **Signal Plate**. Put the panel on a wall, a lever on the floor, and the plate beside a redstone lamp.
2. With the spool in hand, click the lever, then the first port under the panel. The wire takes the right kind by itself, and the next one gets a new colour.
3. Click the panel's output port on the right, then the Signal Plate.
4. Open the panel. Pick **Not** on the left and click the board. Drag from In 1 to its A hole, then from its output to Out 1.
5. Pull the lever. The lamp goes out when the lever is on.

To guide a wire, click bare blocks on the way. Sneak-click a port to take its wires off.

**See where a wire goes:** hold the spool and look at a wire. All of it lights up, through walls and covers, with its value at both ends.

![Game screenshot: one strand of a bus lit from the hub to the screen, labelled Target Z, Number: -8812, 7 blocks long](tardis-wiring/inspect-in-game.jpg)

### Lesson 1: your first wire

1. Hold a red level strand and click the **throttle lever**. It lights up as the start.
2. Click the engine's **Throttle** port. A see-through bus shows the route.
3. Click again to build it. Buses are placed for you, and the strand appears inside.
4. Push the lever. The needle beside the port moves with it.

![The wiring tool: the throttle and its port are outlined, with a see-through bus between them](tardis-wiring/first-wire.jpg)

Don't like the route? Before step 3, click any block or bus on the way and the wire goes through there.

### Lesson 2: start and stop

Wire three **on/off** strands the same way:

1. **Brake** switch to **Brake**. While it is on, the engine can't take off.
2. **Go** button to **Take off**. One press sends one pulse, and one pulse is one take-off.
3. **Land** button to **Land**.

All of them share the first bus. You have used 4 of its 8 lanes.

### Lesson 3: tell it where to go

1. Switch to a **number** strand. Coordinates don't fit in 0 to 15.
2. Wire the **X** drum to **Target X**, then **Y** and **Z**.
3. Click a digit on a drum to change it. Sneak-click turns it back.

Try it with a level strand once. The port turns red and says "Target X needs a number strand".

### Lesson 4: read the ship

Readings go the other way, from the engine to the panel. Click the engine's port first.

1. **Speed** to the speed gauge, with a number strand.
2. **Heat** to the heat gauge, with a level strand.
3. **In flight** to the lamp, with an on/off strand.

That is 10 wires, so the tool starts a second bus. Keep orders in one and readings in the other, and the ship stays easy to follow.

### Lesson 5: fly

1. Set X, Y and Z. Take the brake off.
2. Set the throttle to about half and press **Go**. The lamp lights.
3. Watch the heat. Full throttle is faster, but the engine heats up more quickly than it cools.
4. Press **Land** when you think you are there.

### Lesson 6: let the ship watch the heat

1. Place a small **logic panel** near the bus.
2. Wire the engine's **Heat** to it with a level strand, and wire it to a lamp with an on/off strand.
3. Open the panel. Drag an **Above** gate onto the breadboard and set its dials to "on at 12, off at 9".
4. Drag from Heat to the gate, and from the gate to the lamp.

The lamp now warns you at 80% heat and goes out near 60%.

### Lesson 7: find a broken wire

A dark socket means no signal. Look at the wire with the tool in your hand:

1. The whole strand lights up from start to end, through every bus and hub.
2. Its name, value and both ends appear: "Throttle, 9 of 15, lever to engine".
3. A cut shows as sparks at the damaged block. Click it with a strand of the same kind to splice it.

## Logic panels

Logic is optional. A solo pilot can fly with levers and gauges alone. When you want more, place a **logic panel**, wire it like any other machine, and open it to find a **breadboard**. **(Decided)**

### The breadboard screen

1. Wires you ran to the panel appear on the left. Wires leaving it are on the right.
2. Drag a node from the tray onto the board. Or press Space on the board and type its name.
3. Drag from hole to hole to join them. The screen refuses a mismatch, just as the tool does.
4. Everything is live. On/off wires light up when they are on, and every socket shows its value.

### Reading a node

- **Its face says what it does.** Under the name is its formula, such as A - B. **(Decided)** It follows your wires and settings: with three wires Add reads A + B + C, and a Timer reads "on for 3 s".
- **A brass plug** marks each end of a wire, with a stripe in the wire's colour. Wires come to it straight wherever there is space.
- **A knot** marks where one output splits. A wire that only crosses another passes over it with a dark edge.

![Game screenshot: Switch reads A, or B if Pick; Smaller reads lowest of A, B; Timer reads on for 3 s](tardis-wiring/node-faces.png)

### Nodes that grow

And, Or, Add, Multiply, Splitter and every other node with a list of sockets always keeps one empty. **(Decided)** Fill the last one and another appears, up to 16. Unplug it and the spare goes away. Nodes underneath move down to make space.

![Game screenshot: Add has three wires and a free fourth socket, inside an orange frame named Total thrust](tardis-wiring/growing.png)

### Working faster

| Do this | What happens |
| --- | --- |
| Pull a wire out and let go over bare board | A list opens with only the nodes that wire fits. Pick one and it is placed and wired |
| Let go of a wire over a node | It plugs into the first free socket that fits |
| Drop a node on a wire | It goes in between. Hold Alt to stop that |
| Press S on a node | Swap it for another kind. Its wires stay |
| Shift+Delete | Removes a node and joins its wire up again |
| Pick several and press C | A coloured frame with a name. It moves with everything in it |
| Alt+click a socket | Takes its wires off |

![Game screenshot: a wire pulled out of Add opens a list of nodes that fit it](tardis-wiring/finder.png)

![Game screenshot: the breadboard of a medium logic panel, with a memory named Top speed picked](tardis-wiring/breadboard.png)

The board on the wall shows the same layout, so a good circuit is worth looking at.

In this picture the engine is hot at 15, so the throttle is held at 6. The memory called Top speed saved that 6 when the timer fired. The Examples button loads 10 ready-made boards, including most of the ones below.

### Your own nodes

Pick some nodes and press **Make one node** (Ctrl+S). They become **one node with its own sockets**, and the nodes you picked are inside it. **(Decided)**

![Game screenshot: four nodes made into one called Total thrust, with four inputs and two outputs](tardis-wiring/custom-node.png)

1. **Double-click it** to open it. You see the nodes inside and can change them like any board. Esc goes back.
2. **Every copy changes with it.** Fix a mistake once and it is fixed in all of them on that panel.
3. In there you can name the node and its sockets, and add or remove sockets.
4. It is kept in **My nodes**, for any board in any world. The Copy button there gives it as text, to send to a friend.
5. **Take apart** puts the nodes back on the board.

![Game screenshot: the Total thrust node opened, showing Add, Round, Multiply and Not inside](tardis-wiring/custom-node-open.png)

- **It counts as all the nodes inside it.** Four nodes in one still take 4 of the panel's 64, so packing keeps a board tidy but makes no extra space.
- It runs exactly as the loose nodes did, tick for tick. A memory inside keeps its value, and each copy has its own.
- A node can hold other nodes you made, up to 8 deep, but never itself.
- Other panels are not changed behind your back. When a panel has an older version of a node, it says so, and one button brings it up to date.

Only want a box round some nodes? Press **C** for a named, coloured group. It moves and copies as one, and has the same Make one node button.

### How long it takes

Every node takes one tick, a twentieth of a second. Under each output the board says how far behind its inputs it is. If it shows two figures in amber, such as 1-3 t, parts of the answer arrive at different times, and for a moment it can be wrong. A Delay node on the short way evens it out. Lag never changes this: the whole ship slows down together.

### Three sizes

Each size has its own limit on inputs, outputs and nodes. **(Decided)** The numbers are examples and would live in a data file.

| Logic panel | Inputs | Outputs | Nodes | Buses | Enough for |
| --- | --- | --- | --- | --- | --- |
| Small | 4 | 2 | 4 | 1 | One job: examples 1 to 4 |
| Medium | 8 | 4 | 12 | 2 | A ship's safety systems, or examples 5 and 6 |
| Large | 16 | 8 | 64 | 3 | A full crew ship |

![Game screenshot: small, medium and large logic panels on a wall, joined by one-pixel wires](tardis-wiring/logic-panels.jpg)

The counter at the top, such as **Nodes: 3/12**, turns amber when the panel is full. Two small panels can be wired together, but that costs wires and space, so a bigger panel is worth earning.

### The gates

| Gate | What comes out |
| --- | --- |
| And | On when A and B are both on |
| Or | On when A or B is on, or both |
| Xor | On when exactly one of A and B is on |
| Not | On when A is off, and the reverse |
| Above | On when A reaches the first dial, off when it falls to the second |
| Switch | A normally, B while its Pick socket is on |
| Hold | Stays on after a pulse on Set, until a pulse on Clear |
| Timer | On for the set time after each press |
| Smaller | The lowest of its inputs |
| Add | All inputs added up |
| Multiply | All inputs multiplied. Turns a level into a number |
| Match (later) | On when a record fits the filter |

### All 49 nodes

These are built, and each has its own test. Hover over one in the game to read what it does.

| Drawer | Nodes |
| --- | --- |
| Logic | And, Or, Not, Xor, Nand, Nor, Xnor, At Least |
| Compare | Above, Compare, Between |
| Route | Splitter, Split Bits, Join Bits, Split Digits, Join Digits, Switch, Selector, Router, Valve |
| Maths | Constant, Add, Subtract, Multiply, Divide, Remainder, Smaller, Larger, Average, Limit, Remap, Round, Absolute, Distance, Change, Dice |
| Time | Hold, Toggle, Pulse, Timer, Wait, Delay, Clock, Counter, Stopwatch |
| Memory | Memory, Memory Bank, Memory Vault, Recall |

No node works out a compass heading for you. Finding the angle is your job as the pilot. **(Decided)**

### Memory and variables

A memory keeps a value until you write a new one. **(Decided)** Value goes in, a press on **Write** saves it, and **Read** gives it back. Give it a name and it is a variable: a **Recall** part anywhere on the same board reads it with no wire.

| Tier | Values | Counts as nodes |
| --- | --- | --- |
| Memory | 1 | 1 |
| Memory Bank | 8 | 2 |
| Memory Vault | 64 | 4 |

The bigger two have numbered slots, with one input for the slot to write and one for the slot to read. Values survive leaving the game, and breaking and moving the panel.

### Splitters

One strand can become several in both places. **(Decided)** The **Splitter block** turns one wire into four copies. Click it and it splits a level into its four bits instead. On the board, the **Splitter node** makes as many copies as you wire, up to 16, and doesn't count toward the limit.

![Game screenshot: one yellow wire enters a splitter, and four coloured ones can leave it](tardis-wiring/splitter.jpg)

### When a wire is cut

A plain input drops to 0 or off at once. An input marked as set keeps its last value until a new one comes. **(Decided)** On a logic panel, click an input's name to choose. Each port on the engine will be one or the other.

Two things to know:

- **A socket with no wire uses the small dial beside it.** That is how you give a gate a fixed value.
- **Each gate takes one game tick.** Loops are allowed and can't freeze the ship.

### Example 1: warning lamp

The smallest useful circuit: one gate.

![Heat goes into Above, which lights a lamp](tardis-wiring/lamp.png)

### Example 2: launch check

The ship can't leave with the doors open or no dimension locked.

![Doors shut and dimension locked go through And to the engine's Clear input](tardis-wiring/clear.png)

### Example 3: emergency coolant, built by a player

There is no emergency coolant machine to craft. A simple engine is easy to build, and advanced features like this one come from general parts and your own wiring. **(Decided)** Here a gauge opens two valves when the engine is hot: one lets cold coolant in, the other lets the hot coolant out. A button does the same for 3 seconds whenever you want.

![A gauge through Above, and a button through a 3-second Timer, both feed Or, which opens a coolant valve and a vent valve](tardis-wiring/coolant.png)

The gauge and valves are suggested parts and are not built yet. The logic in the middle works today: load **Emergency coolant** from the panel's examples.

### Example 4: heat governor

This one protects the engine without coolant. You lose speed instead of power. In the test engine, full throttle overloads after about 25 seconds. With the governor, heat never passes about 80%, and the throttle averages 9 of 15.

![Heat picks a limit of 15 or 6, and Smaller applies it to the throttle](tardis-wiring/governor.png)

### Example 5: one pilot or a crew

The same ship can suit 1 player or 8, switched by logic. **(Decided)** Each job gets one Switch gate, and one mode switch drives them all. Off, the pilot's own controls count and cooling is automatic. On, the engineer's station takes over.

![One mode switch drives two Switch gates, for throttle and cooling](tardis-wiring/crew.png)

### Example 6: coordinates from dials

A number drum does this in one control. Three 8-position dials do it by hand, for players who like more switches.

![Three dials scaled by 64, 8 and 1 are added to make 420](tardis-wiring/coord.png)

### Example 7: teleporter filter

The same wires run the teleporter room. **(Decided)** Record strands come after the flight parts work.

![A scanner's record goes through Match to allow only food](tardis-wiring/tele.png)

The circuits were run in a small simulator before being drawn. Its heat figures are for testing, not a proposed balance.

## Consoles, buses and screens

### Build your own console

A console block has **8 slots**, four across and two down, with a clear gap round each. You choose what goes in them.

![Game screenshot: a row of consoles with levers, switches, buttons, number drums, a dial and lamps](tardis-wiring/consoles-in-game.jpg)

| Control | Slots | Gives or shows |
| --- | --- | --- |
| Switch, button | 1 | On/off; the button gives a pulse |
| Lever | 1 wide, 2 high | Level, 0 to 15 |
| Dial | 2 | Level, 0 to 15 |
| Number drums | 4 | Number |
| Lamp | 1 | Shows on/off |
| Gauge | 2 | Shows a level |
| Readout | 4 | Shows a number |

- Consoles come as a desk, a table and a wall panel, in oak, iron and bronze.
- Click a slot with a control in your hand to fit it, or do it all in the console's own screen, below.
- **One block never needs more than 8 lines**, one for each slot, so it always fits a bus.
- **Side by side they act as one**, up to 4 blocks. A bus on any of them takes them all, so a row has one bus behind it.

### Set it up like a logic panel

Click an empty slot, or sneak-click a control, and the whole row of consoles opens. **(Decided)**

![Game screenshot: the console editor, with controls on the left, the console in the middle, wire places round its edge and the picked lever's line on the right](tardis-wiring/console-editor.png)

- **Controls:** drag them from the left onto the console, and drag them about on it.
- **Labels:** put your own text anywhere on the console, in any colour. Scroll over it to size it.
- **Where wires come out:** the squares round the edge are the places. Drag a line's square to the back, front, left, right or below, or above on a wall console. **Wires out** and **Bus out** move them all at once.
- **Controls have no names, only their lines do.** Lamps, gauges and readouts can have a label, because it tells you what they show.

![Game screenshot: a bronze desk with the labels Engines, Hull and Where to?](tardis-wiring/console-labels.jpg)

### Wire a whole console at once

1. With a bus in hand, click the console, then the machine.
2. Lines and ports with the same name join up by themselves. For the rest it tells you which are not connected yet.
3. Pick a control in the console's screen. **Goes to** lists every input the bus reaches. Click one and it is connected, and the line takes that name.
4. If the bus is too small, it says how many lines you need, and nothing changes.
5. A bigger bus on the same two takes the old one's place.

| Bus | Lines |
| --- | --- |
| Copper | 4 |
| Bronze | 8 |
| Brass | 16 |
| Steel | 32 |

"Throttle" also goes to "Throttle 1" and "Throttle 2" when a machine has several of the same.

### When it doesn't fit

- **One control, several machines:** end the bus in a hub and go on from there with smaller ones.
- **Two controls, one port:** the port refuses the second wire. Use a Switch, Or or Smaller node to say which one wins.
- **Rename a line** and it finds the port of the new name, unless you picked where it goes yourself.

### Hubs

Where buses branch, put a **hub**: a closed box with a lid. **(Decided)** Click it to lift the lid and see the strands cross. They pass over each other and never mix.

![Game screenshot: a wide bus from the console goes into a hub, and two smaller ones go on](tardis-wiring/hub-in-game.jpg)

### Hide the wires

A **cover** is a thin plate over a wire. It takes the look of the block behind it, or of any block you sneak-click with it. Hold the spool or a bus and the covers vanish, so you can see and reach what is behind.

![Game screenshot: the same hub with its buses hidden under covers that look like the floor and wall](tardis-wiring/covers-in-game.jpg)

### Screens

Put **screen** blocks together and they join into one. Every line you wire in shows under its own name, as a number, a bar, a dial or a warning light. Sneak-click a value to change how it shows and when it warns. Screens only show; they control nothing.

![Game screenshot: a screen of 3 by 2 blocks with dials, lamps and coordinates, fed by one bus](tardis-wiring/screens-in-game.jpg)

## Engine inputs and outputs

> **Out of date.** The owner wants each input to go to the part it controls, not to one block. The engine now has its own plan: https://claude.ai/artifact/V8HXRPePbm9CP8xFP48oV1 . What follows is the first sketch, kept until that plan is agreed.

The engine has 10 inputs and 6 outputs. Only **Throttle** and **Take off** are needed to leave the ground.

![The engine's front, with ten input ports on the left and six output ports on the right](tardis-wiring/engine-ports.jpg)

### Inputs

| Input | Strand | What it does | With no wire |
| --- | --- | --- | --- |
| Throttle | Level or number | Share of full thrust, 0 to 100% | 0% |
| Brake | On/off | On: can't take off | Off |
| Take off | On/off (pulse) | Starts the flight | Never |
| Land | On/off (pulse) | Comes down where the ship is | The ship's own emergency landing still works |
| Target X | Number | East and west, in blocks | Where you took off |
| Target Y | Number | Height, or floor (open question 2) | The surface |
| Target Z | Number | North and south, in blocks | Where you took off |
| Heading | Number | Steers by compass, 0 to 359. Overrides X and Z while it has a signal | Steers for X and Z |
| Clear | On/off | Must be on to take off, for launch checks | Ignored |
| Cooling | Level or number | How hard the heat sinks pump. Costs power | Slow, free cooling |

### Outputs

| Output | Strand | What it tells you |
| --- | --- | --- |
| Speed | Level or number | Blocks per second **through the vortex** |
| Heat | Level or number | 0 to 100%. At 100% the engine overloads |
| Power use | Number | Artron per second |
| In flight | On/off | On while flying |
| Arrived | On/off (pulse) | One pulse on landing |
| Fault | Level | How many engine parts are damaged |

**Speed doesn't give your position away.** Currents push the ship, and the reading leaves that push out. Flying blind still matters, and a position fix corrects your sums.

Overload is the danger you can't ignore, and heat sinks are what you can skimp on for short trips. **(Decided)** The wires don't change that. They let you see it coming.

### Dimension is a separate machine

The engine moves the ship, and a **dimension circuit** decides which world it arrives in. **(Decided: separate)** The engine has no dimension input. A ship without the circuit still flies in its own world.

| Dimension circuit | Strand | What it does |
| --- | --- | --- |
| In: Select | Dimension wire, or number with the Dimension coordinates (must be found using a special device in the dimension you're finding the coordinates for) | Selects a dimension, incorrect guesses would cause problems and possibly danger |
| In: Lock in | On/off (pulse) | Commits to it and starts drawing power |
| Out: Locked | On/off | On when it is ready. Wire it to the engine's Clear |
| Out: World | Number | The number of the locked world, for a display |

### Other machines use the same ports

| Machine | Inputs | Outputs |
| --- | --- | --- |
| Position fix | Take a fix (pulse) | X, Z, Ready |
| Scanner | On, Range | Bearing, Contact |
| Teleporter (later) | Send, Allow | Scan (record), Busy |

## Build plan

1. **Wires, buses, hubs, consoles, screens, covers and logic.** Built.
2. **Somebody plays it.** Before anything else is added.
3. **The engine's ports**, when its own plan is agreed.
4. **Damage.** Cut strands, sparks and splicing, behind covers too.
5. **Later.** Graphs on screens, and item and creature strands for the teleporter.

### How it is built

- **Shared by every mod.** Strand kinds, ports, gates and logic panel sizes are registered in the shared `api`, so new machines plug in without changing the wiring.
- **Nothing runs when nothing changes.** The network is worked out again only when a wire or block changes. Values move only when they differ.
- **Small saves.** A wire stores its kind, colour, name, two ends and the turns you forced. Values are recalculated on load, except Hold and Timer.
- **Cheap to draw.** Buses and strands are part of the world's normal block mesh, with no moving parts. Only gauges, lamps and the stripe on an on/off strand change.

## Open questions

1. **How does this fit the console you already have?** The current one has a fixed layout with named controls. Suggested: keep it as a ready-wired console for beginners, built from the same controls, which you can rewire or replace. (The owner will build a prefab example eventually.)
2. **Is Target Y a height or a floor?** The flight design uses floors: surface, first cave, second cave. Suggested: a floor number, since the ship isn't meant to hover between them. (Undecided: allow either setting.)
3. **Do X, Y and Z work from the first ship?** Early flight is by compass and clock. Suggested: start with Heading and Throttle, and make X, Y and Z an upgrade that steers for you. (Number wires are hard to get early; the compass is easy to use with 16 levels.)
4. **What should a cut throttle wire do in flight?** Suggested: the engine falls to 0% and you can still land. Holding the last speed is more dramatic and more dangerous. **(Decided:** some ports are "set" and keep their value until a new one is set; "constant input" ports go to 0 or false at once if the connection fails.**)**
5. **Does logic use power?** Suggested: no. The ship already asks you to choose what to power, and a safety circuit shouldn't be the first thing you switch off. **(Decided: logic uses no power.)**
6. **How do you reach a new world the first time?** Its coordinates can only be found with a device in that world. Suggested: the first trip is a dangerous guess, or you go on foot through a portal and bring the coordinates back.
