# TARDIS thrust and turning, where every part changes the others

> The numbers here are from before the pushers and turners were balanced in `tardis-engine/moves_deep.py`. Running the script now gives different ones.

The ten ways to push and turn from `tardis-moving.md`, given the same treatment as the engines (`tardis-engine-chamber.md`, `tardis-engine-webs.md`). No part gives a bonus. Each machine is bolted to a simple ship and flown in a simulation: pushers start from a standstill, cruise, get little power during a bend, then cruise again. Turners fly a long bend, a second bend the same way, then a zigzag.

Status: design and simulation, 2026-12-29. Nothing is built or played. Every number is invented, so only comparisons count. The parts and names are suggestions. This replaces the three fixed kinds of each in `tardis-moving.md`.

In every table, each row starts again from the spoiled machine and changes only what the row says. Rows in bold are ways out that work.

# Pushing

## Screw: hollows in the vortex
Blades that push against the vortex. They have to turn faster than the ship moves, or they grip nothing.
- Pushed too hard, a blade tears **hollows** in the vortex. A blade in a hollow grips nothing, so it races, so it tears more.
- Steep blades grip at high speed but take hard turning to start. Thin ones bend flat under load and lose their grip.
- Close to the hull the vortex is slow and stirred, and each blade that passes through it shakes the ship. A long shaft gets away from that, but starts to whip.
- A second screw turning the other way uses the twist the first one leaves.

**Follow one:** a five-blade screw. You make the blades half as wide, to save room.

| | Push | Noise | Wear |
|---|---|---|---|
| The good screw | 5.5 | 0.5 | 0.1 |
| Blades half as wide | 1.5 | 2.5 | 1.9 |
| Bigger screw | 1.6 | 2.6 | 1.9 |
| Rubber mount | 1.5 | 1.1 | 1.4 |
| **More blades** | 5.2 | 0.5 | 0.1 |
| **Thicker blades** | 5.0 | 0.5 | 0.2 |
| **Steeper blades** | 4.9 | 0.5 | 0.1 |
| **Second screw** | 4.8 | 0.5 | 0.1 |
| **Give it less power** | 4.2 | 0.5 | 0.1 |

Less power gives nearly three times the push, because the blades stop tearing hollows.

## Vent: pressure pushes back
Power heats fuel, and the hot fuel rushes out through a narrow **throat** and a widening **bell**.
- A narrow throat builds pressure, and pressure pushes harder. It also leans back on the pump, so less fuel gets in.
- Fuel can run round the walls first, which cools them and warms the fuel. If the fuel slows down, the walls burn.
- A bell that's too long for the pressure lets the jet peel off and flap.

**Follow one:** two vents. You narrow the throat to build more pressure.

| | Push | Power and fuel used | Wear |
|---|---|---|---|
| The good vent | 9.0 | 14.2 | 0.4 |
| Much narrower throat | 2.7 | 10.9 | 4.7 |
| More heat | 2.7 | 14.9 | 5.1 |
| Bigger pump | 3.1 | 11.2 | 4.7 |
| **Less heat** | 3.8 | 5.7 | 1.1 |
| **Five vents instead of two** | 7.8 | 12.8 | 1.0 |

## Coil: switch too late and it pulls backwards
Rings pull a slug of vortex along, one after the other. Each has to switch just as the slug passes.
- More windings pull harder but take longer to fill, so they switch late. Late rings pull the slug back, and that power turns into heat.
- Hot rings fill slower still.
- The slug speeds up along the way, so rings evenly spaced are only right for one speed.
- All rings at once can ask for more than the engine has. Cells cover the peaks.

**Follow one:** thirteen rings. You more than double the windings, for more pull.

| | Push | Power used | Wear |
|---|---|---|---|
| The good coil | 2.8 | 2.9 | 0.2 |
| More than twice the windings | -2.2, it pulls backwards | 8.5 | 3.0 |
| More current | -3.0 | 14.0 | 3.5 |
| Chill it | -0.3 | 6.3 | 1.2 |
| Rings that listen for the slug | 0.3 | 7.5 | 2.3 |
| **Narrower rings** | 1.0 | 5.7 | 1.2 |
| **Switch earlier** | 2.5 | 3.6 | 0.4 |

## Sail: the wind moves as you do
Cloth in the vortex current. The faster the ship goes, the further forward the current seems to come from.
- Yesterday's trim is wrong at today's speed. A sail set wrong flaps.
- Soft cloth bellies out. That pulls well when slow, and drags when fast.
- A mast that bends spills the gusts by itself, but gives away pull.
- Sails close together steal each other's wind. A keel stops the ship sliding sideways, but drags.

**Follow one:** two stiff sails. You swap in soft cloth, to save weight.

| | Push | Wear |
|---|---|---|
| The good sail | 4.2 | 0.1 |
| Soft cloth | 2.2 | 0.1 |
| Taller mast | 2.3 | 0.1 |
| More power through the cloth | 2.3 | 0.1 |
| Trims itself | 2.4 | 0.2 |
| **Three times the cloth** | 3.0 | 0.7 |
| **Cut the same soft cloth flat** | 4.2 | 0.1 |

## Kicker: the kick comes back
Wind up a spring, let go, and throw a weight at the vortex.
- Heavy, slow weights push harder for the same energy, until the ship outruns them.
- Every kick throws the mount back. The next kick helps if it lands as the mount swings forward, and is wasted if it lands swinging back. Shaking also makes the winding slip.
- A thrown weight has to come home before its spring can be wound again. Heavy weights and long throws take longer.
- A spring only holds so much. If none is ready, the winding grinds away as heat. More kickers, taking turns, always leave one ready.
- Working springs get hot, and hot springs go soft.

**Follow one:** five kickers with light weights. You fit weights more than six times as heavy.

| | Push | Noise | Wear |
|---|---|---|---|
| The good kickers | 3.3 | 0.3 | 0.2 |
| Heavy weights | 1.4 | 0.2 | 0.1 |
| Wind harder | 1.6 | 0.2 | 0.2 |
| More damping | 1.5 | 0.2 | 0.1 |
| Keep only one kicker | 1.0 | 0.1 | 0.1 |
| **Longer throw** | 3.1, but slower to get going | 0.3 | 0.2 |
| **Stronger springs** | 3.0 | 0.3 | 0.2 |
| **One more kicker** | 2.1 | 0.2 | 0.2 |
| **Let go only when full** | 2.0 | 0.2 | 0.2 |

# Turning

## Vane: the vortex pushes back
A rudder. The faster the ship goes, the harder the vortex pushes it straight again.
- Hinged at the front, it takes a strong motor to hold. Hinged further back, the vortex helps you turn it. Too far back and it snatches and shakes.
- Turned too far, the vortex lets go of it, and takes a while to grip again.
- As the ship swings, the tail swings out, so the vane bites less than you think. Turning also slows the ship, which weakens it again.

**Follow one:** three vanes. You move the hinge to the front.

| | Turning | Power used | Ship's speed kept | Noise |
|---|---|---|---|---|
| The good vanes | 1.0 | 0.3 | 96% | 0.0 |
| Hinge at the front | 0.4 | 0.2 | 98% | 0.0 |
| Bigger vanes | 0.4 | 0.2 | 97% | 0.0 |
| **Smaller vanes** | 0.6 | 0.3 | 98% | 0.0 |
| **Much bigger motor** | 0.6 | 3.4 | 86% | 0.2 |
| **Hinge far back** | 0.6, but useless in a zigzag | 0.3 | 83% | 0.2 |

Smaller vanes turn the ship better than bigger ones, because this motor can hold them.

## Gyro: it fills up
Tilt a heavy spinning wheel and the ship turns the other way.
- Once the wheel lies flat, there's nothing left to tilt. A long bend uses it up, while a zigzag never does.
- It has to be stood up again on the straight, and that pushes the ship back the way it came.
- Heavier or faster wheels last longer, but fast ones get hot, and at one speed the whole frame rings.
- Wheels in pairs cancel each other's sideways shove. Oil works best warm.

**Follow one:** five wheels that stand themselves up between bends. You switch that off.

| | First bend | Second bend, same way | Zigzag | Drifting when it should fly straight | Wear |
|---|---|---|---|---|---|
| The good gyro | 0.2 | 0.1 | 1.5 | 0.07 | 0.1 |
| Never stands up | 0.2 | 0.0 | 1.5 | 0.01 | 0.1 |
| Heavier wheels | 0.4 | 0.0 | 2.3 | 0.02 | 0.2 |
| Faster wheels | 0.4 | 0.0 | 1.7 | 0.01 | 1.2 |
| **Stand up fast** | 0.2 | 0.4 | 1.5 | 0.23 | 0.1 |

## Side vent: the tank goes cold
A tank of pressed gas, and a valve. Open it and the ship is shoved sideways.
- Letting gas out chills what's left, so the pressure falls faster than the gas does. A heater helps.
- The fuller the tank, the harder it is to press more in.
- Slamming the valve hammers the pipes. At speed, the vortex rushing past bends the jet flat.

**Follow one:** two vents with a big, heated tank. You fit a tiny cold one.

| | Turning | Power used |
|---|---|---|
| The good side vents | 1.3 | 12.1 |
| Tiny cold tank | 1.1 | 7.1 |
| Wider throat | 0.8 | 7.4 |
| More vents | 1.0 | 8.5 |
| **Heat it again** | 1.2 | 10.1 |
| **Big tank, still cold** | 1.2 | 9.2 |

Letting out more gas at once turns the ship less, because the pressure drops away.

## Swivel: a spinning screw won't be tilted
Tilts the pusher you already have.
- Push that goes sideways no longer goes forward, so hard turns slow the ship.
- A screw fights being tilted, the harder the more it pushes. A coil hardly does.
- A soft mount swings, and a swinging pusher swings the ship.
- Whatever feeds it has to bend along, and leaks when it bends far.

**Follow one:** a swivel under a coil. You swap the coil for a screw.

| | Turning | Zigzag | Noise | Wear |
|---|---|---|---|---|
| On a coil | 1.1 | 0.8 | 0.1 | 0.2 |
| On a screw | 0.7 | 0.4 | 0.2 | 0.2 |
| Push harder | 0.6 | 0.4 | 0.3 | 0.2 |
| **Bigger motor** | 0.8 | 0.6 | 0.2 | 0.2 |
| **Take the damper off** | 0.8 | 0.7, but it keeps swinging afterwards | 0.4 | 0.3 |
| **Mount it further back** | 0.9 | 0.6 | 0.2 | 0.3 |

## Hook: slipping makes it slip
Throw a line into the vortex and swing round it.
- A shorter line or a faster ship pulls harder.
- Claws that slip get hot, and hot claws slip more.
- Reeling in tightens the turn, but shortens the line, so it pulls harder still.
- A stretchy line is kind to the ship but bounces, and snaps back when you let go. Deep claws are slow to let go.

**Follow one:** four hooks with five claws each. You cut them to one claw.

| | Turning | Noise | Wear |
|---|---|---|---|
| The good hooks | 1.6 | 0.1 | 0.3 |
| One claw each | 0.1 | 0.5 | 1.2 |
| Another hook | 0.2 | 0.5 | 1.2 |
| Thicker line | 0.1 | 0.5 | 1.2 |
| Deeper claws | 0.3 | 0.5 | 1.7 |
| **Longer line** | 0.4 | 0.2 | 0.6 |
| **Stop reeling in** | 0.8 | 0.1 | 0.2 |

# Is it really tangled?
Take the best machine found at each of eight jobs and change one part. Then check which other choices are now worth changing too, meaning they win back at least 5% of its score. A machine only counts as good if it still works with its dials slightly off.

| | Pairs that matter somewhere | On a typical machine |
|---|---|---|
| **Screw** | 75% | 34% |
| **Vent** | 90% | 34% |
| **Kicker** | 100% | 61% |
| **Sail** | 52% | 17% |
| **Coil** | 46% | 16% |
| **Vane** | 94% | 50% |
| **Hook** | 50% | 22% |
| **Gyro** | 56% | 18% |
| **Side vent** | 56% | 16% |
| **Swivel** | 54% | 14% |

This is one search per machine. An earlier kicker let one weak spring take any amount of winding, so a single one won at speed, size and weak vortex. That was a hole in the simulation. In two new searches, each of the eight jobs has a different kicker, though the quickest one comes within 5% of the fastest at speed. The burning engine, by the same test, is at 66% and 23%.

The pushing jobs were fast, heavy ship, small, thrifty, quiet, quick to answer, long-lasting and a weak vortex. The turning jobs were sharp bends, a slow ship, a fast ship, small, thrifty, quiet, steady and long-lasting.

# What is still weak
- **Vents and sails beat the other pushers too often.** Side by side, the vent is best at four of the eight jobs (fast, small, quick, weak vortex) and the sail at three (heavy ship, thrifty, quiet). The kicker is best only at lasting, and the screw and coil at nothing, though both come within 7% at lasting.
- **Some jobs want the same machine.** The fast, quick and weak-vortex coils are nearly identical, and so are the thrifty and quiet sails.
- **Coil, sail, gyro, side vent and swivel are the least tangled.** They need another feedback each.
- **These changed nothing else:** the coil's listening rings and power cells, the sail that trims itself, the gyro's standing up, and the hook's damper. The gyro's standing up still matters by itself, as its table shows.
- **Hooks made for fast ships fail on slow ones.** That may be good, but a slow ship needs a hook built only for it.
- Tested alone, on one simple ship each: not yet with an engine feeding them, whole flights, damage or starting from cold.

Progression test, scored by the plan's own author: 2 2 2 2 2 2 1 1 = 14.

# Running it
In `tardis-engine/`: `moves_deep.py follow <screw|vent|coil|sail|kicker|vane|gyro|sidevent|swivel|hook>` prints a story above. `breed <machine> 0` finds the eight best, and `tied <machine> 0`, after it, counts what depends on what.
