# TARDIS wiring: review of what is built

2026-12-27. It reviews the build in pull request 303. How it works: `tardis-wiring.md`.

The wiring does what was asked, and lag can't put it out of step. Its two biggest weaknesses are that **no person has played it** and that **it has nothing to control yet**: today a signal can only end in a logic panel, a screen, a lamp on a console or redstone.

## What was asked, and what is there

| Asked for | State | How it was checked |
| --- | --- | --- |
| See how far a wire goes, with the wire tool | Built. The whole run lights up through walls and covers, with values at both ends | Screenshots |
| Save groups, move them as a whole | Built. My groups works in every world, and a group can be sent as text | Test and screenshots |
| Mix and match controls, slots apart, never overlapping | Built. 8 slots a block, 8 kinds of control | Test: 40 consoles filled at random |
| Never more outputs than a bus carries | Built. 8 lines a block, and a row of 4 blocks is 32, the biggest bus | Same test |
| Consoles side by side | Built. A row shares one bus | Test |
| Bus tiers | Built: 4, 8, 16, 32. A 64 is easy to add | Test |
| Hide the wires | Built. Covers take the look of any block and vanish while you hold a wiring tool | Test and screenshots |
| Screens | Built. Number, bar, dial, warning light; blocks join into a bigger one | Test and screenshots |
| Never out of step | Holds under all three tests below | Tests |

**The three tests for staying in step.** The same machine ran three times: normally, with the server frozen at random for up to 3 ticks at a time, and with its wires laid in the opposite order. Every tick was identical. It was saved and loaded in the middle of a run and went on tick for tick. With one block of the ship in a part of the world that wasn't running, the whole ship waited, then went on together.

**One limit:** if the server crashes instead of stopping, panels and wires can come back from slightly different moments, like chests and players in the normal game. Values correct themselves as they arrive. What a memory took in just before the crash is lost.

**Found and fixed during the review:** putting a bigger bus in place of a smaller one was refused, because the old one's lines still counted as taken.

## The criticisms from the call, checked

| Criticism | True? |
| --- | --- |
| The engine isn't connected | True. It has its own plan now |
| Nobody has played it | True |
| 32 nodes on a panel forces you to chain panels | True. See problem 1 |
| Groups can't be packaged or reused | Was true, fixed. See problem 2 for what is left |
| You can't debug without live values | Was partly true, fixed: values show on the board, on wires and on screens. See problem 3 |
| One node takes one tick, so long paths lag | True, on purpose: it is what keeps the order from mattering. Ten nodes are half a second. The board now shows each output's delay and warns when parts of it arrive at different times |
| Upgrading a bus means tearing it out | Not true: lay the bigger one on the same two machines |

## Problems left, worst first

| # | What will annoy players | Suggested fix | Size |
| --- | --- | --- | --- |
| 1 | A big behaviour doesn't fit in 32 nodes, and a second panel means more wires and names to keep track of | Raise the large panel to 64, one number in a data file. Decide after playing | Tiny |
| 2 | A saved group is a copy. Fix a mistake in one and the others keep it, and the board stays crowded | Let a group fold into **one node** with its own sockets, that opens with a double-click | Large |
| 3 | A fault that lasts one tick can't be seen | **Pause** and **Step** buttons on the board | Medium |
| 4 | Names must match exactly. "Thrust" never finds "Throttle", and the line just stays unwired | Offer the free names of the machines on the bus as a list when you name a control | Small |
| 5 | Two players in one panel at the same moment: the later change wins and the other's is lost | Send each change by itself, not the whole board | Medium |
| 6 | Anyone who can build there can rewire your ship | A lock, see below | Small |
| 7 | Number wires were meant to be hard to get early. Now they cost copper, redstone and paper | A dearer recipe for the number drums, tied to the first repairs | Small |
| 8 | No undo for wires in the world, only on the board | Undo for the last bus or wire laid or cut | Medium |

**Not measured:** how a very large ship, with hundreds of wires and dozens of panels, affects the server. Panels where nothing changes sleep, and values are only sent when they change, so it should be light, but no one has counted.

## Proposal A: several wires into one input

Today the second wire is refused: "already has a wire". **Suggestion: keep that rule on machines, and add one node, Priority.**

- Each row of the node has a value and a **Take over** socket. The highest row that is on wins, and the last row is what happens otherwise. It grows a row when you need one.
- Example: autopilot, pilot and emergency stop all want the throttle. Emergency stop is row 1, the pilot row 2, the autopilot row 3.
- The board then always shows who is in charge, and why.

Why not let wires simply merge? With a lever at 0 and another at 9, "highest wins", "last one wins" and "add them up" are all reasonable, and each is wrong for somebody. A hidden rule is hard to debug. Or, Smaller, Larger and Add already do each of these openly.

## Proposal B: packed values

Today X, Y, Z and the world are four lines. **Suggestion: one new kind of wire, Place, holding all four, with a Pack and an Unpack node. Build it together with the dimension circuit.**

- One line instead of four, and the parts can never arrive at different times.
- A memory slot holds a whole place, so a Memory Vault becomes a book of 64 waypoints.
- Throttle, brake and the other controls stay separate wires.
- The cost: a wire carries one number now, so boards, saves, screens and the inspect tool all have to learn the new kind. That is why it should be one fixed kind and not "pack anything".

## Raised on the call, not decided

| Idea | Suggestion |
| --- | --- |
| Lock and permissions | The TARDIS's owner chooses: anyone, crew, or only me. One setting for the whole ship |
| Damage behind covers | The inspect tool already shows wires behind covers. A cut wire would also spark through its cover, so you know where to look |
| Crafting costs as progression | Buses already go copper, bronze, brass, steel. Problem 7 is the gap |
| Whole-console blueprints | Wait until consoles have been used in play. Saving a row with its controls and names is the useful part |

## Suggested order

1. Play it for an hour on a test world: a console, a bus, a panel, a screen.
2. Connect the first engine part, so there is something to fly.
3. Priority node, name list and the lock: small, and they remove the most confusion.
4. Pause and Step, then groups that fold into one node.
5. Place wires, with the dimension circuit.
