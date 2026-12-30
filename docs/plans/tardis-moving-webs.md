# TARDIS thrust and turning, where every part changes the others

The ten ways to push and turn from `tardis-moving.md`, given the same treatment as the engines (`tardis-engine-chamber.md`, `tardis-engine-webs.md`). No part gives a bonus. Each machine is bolted to a simple ship and flown in a simulation: pushers start from a standstill, cruise, get little power during a bend, then cruise again. Turners fly a long bend, a second bend the same way, then a zigzag.

Status: design and simulation, numbers redone after balancing on 2026-12-30. For the same machines fed by a real engine through whole flights, see `tardis-whole-ship.md`. Nothing is built or played. Every number is invented, so only comparisons count. The parts and names are suggestions. This replaces the three fixed kinds of each in `tardis-moving.md`.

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
| The good screw | 5.5 | 0.5 | 0.2 |
| Blades half as wide | 1.5 | 2.5 | 0.9 |
| Bigger screw | 1.6 | 2.6 | 0.9 |
| Rubber mount | 1.5 | 1.1 | 0.7 |
| **More blades** | 5.2 | 0.5 | 0.2 |
| **Thicker blades** | 5.0 | 0.5 | 0.3 |
| **Steeper blades** | 4.9 | 0.5 | 0.1 |
| **Second screw** | 4.8 | 0.5 | 0.2 |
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
| The good vent | 8.0 | 14.2 | 0.6 |
| Much narrower throat | 2.4 | 10.9 | 4.3 |
| More heat | 2.4 | 14.9 | 4.7 |
| Bigger pump | 2.7 | 11.2 | 4.3 |
| **Less heat** | 3.5 | 5.7 | 0.9 |
| **Five vents instead of two** | 6.9 | 12.8 | 1.0 |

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
| More than twice the windings | -2.2, it pulls backwards | 8.5 | 2.4 |
| More current | -3.0 | 14.0 | 3.2 |
| Chill it | -0.3 | 6.3 | 0.9 |
| Rings that listen for the slug | 0.3 | 7.5 | 1.1 |
| **Narrower rings** | 1.0 | 5.7 | 0.6 |
| **Switch earlier** | 2.5 | 3.6 | 0.2 |

## Sail: the wind moves as you do
Cloth in the vortex current. The faster the ship goes, the further forward the current seems to come from.
- Yesterday's trim is wrong at today's speed. A sail set wrong flaps.
- Soft cloth bellies out. That pulls well when slow, and drags when fast.
- A mast that bends spills the gusts by itself, but gives away pull.
- Sails close together steal each other's wind. A keel stops the ship sliding sideways, but drags.

**Follow one:** three deep sails of stiff cloth. You cut them flat, so they drag less.

| | Push | Noise | Wear |
|---|---|---|---|
| The good sail | 3.5 | 0.3 | 0.3 |
| Cut flat | 1.3 | 0.9 | 0.4 |
| More cloth | 1.6 | 0.9 | 0.4 |
| Taller mast | 1.2 | 1.0 | 0.4 |
| More power through the cloth | 1.4 | 1.0 | 0.4 |
| One more sail | 1.3 | 1.0 | 0.4 |
| **Softer cloth** | 3.5 | 0.3 | 0.4 |
| **Let it out a little** | 3.1 | 0.3 | 0.2 |
| **Trims itself** | 3.0 | 0.3 | 0.3 |

A flat sail only works at exactly the right angle, so it flaps. Soft cloth bellies out by itself and forgives a wrong angle.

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
| The good kickers | 4.1 | 0.3 | 0.2 |
| Heavy weights | 1.5 | 0.2 | 0.2 |
| Wind harder | 1.7 | 0.2 | 0.2 |
| More damping | 1.6 | 0.2 | 0.2 |
| Keep only one kicker | 1.1 | 0.1 | 0.1 |
| **Stronger springs** | 3.5 | 0.3 | 0.2 |
| **Longer throw** | 2.9, but slower to get going | 0.3 | 0.2 |
| **One more kicker** | 2.2 | 0.2 | 0.2 |
| **Let go only when full** | 2.1 | 0.2 | 0.2 |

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
| The good gyro | 0.2 | 0.1 | 1.5 | 0.05 | 0.1 |
| Never stands up | 0.2 | 0.0 | 1.5 | 0.00 | 0.1 |
| Heavier wheels | 0.4 | 0.0 | 2.3 | 0.00 | 0.2 |
| Faster wheels | 0.4 | 0.0 | 1.7 | 0.00 | 1.2 |
| **Stand up fast** | 0.2 | 0.4 | 1.5 | 0.17 | 0.1 |

## Side vent: the tank goes cold
A tank of pressed gas, and a valve. Open it and the ship is shoved sideways.
- Letting gas out chills what's left, so the pressure falls faster than the gas does. A heater helps.
- The fuller the tank, the harder it is to press more in.
- Slamming the valve hammers the pipes. At speed, the vortex rushing past bends the jet flat.

**Follow one:** two vents with a big, heated tank. You fit a tiny cold one.

| | Turning | Power used |
|---|---|---|
| The good side vents | 1.1 | 12.2 |
| Tiny cold tank | 0.9 | 7.3 |
| Wider throat | 0.7 | 8.0 |
| More vents | 0.8 | 9.3 |
| **Heat it again** | 1.0 | 10.0 |
| **Big tank, still cold** | 1.0 | 9.2 |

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
| On a coil | 1.4 | 1.0 | 0.1 | 0.3 |
| On a screw | 0.8 | 0.5 | 0.2 | 0.2 |
| Push harder | 0.8 | 0.4 | 0.3 | 0.2 |
| **Bigger motor** | 0.9 | 0.8 | 0.2 | 0.2 |
| **Take the damper off** | 0.9 | 0.9, but it keeps swinging afterwards | 0.3 | 0.3 |
| **Mount it further back** | 1.1 | 0.7 | 0.2 | 0.3 |

## Hook: slipping makes it slip
Throw a line into the vortex and swing round it.
- A shorter line or a faster ship pulls harder.
- Claws that slip get hot, and hot claws slip more.
- Reeling in tightens the turn, but shortens the line, so it pulls harder still.
- A stretchy line is kind to the ship but bounces, and snaps back when you let go. Deep claws are slow to let go.

**Follow one:** four hooks with five claws each. You cut them to one claw.

| | Turning | Noise | Wear |
|---|---|---|---|
| The good hooks | 1.4 | 0.1 | 0.3 |
| One claw each | 0.1 | 0.5 | 1.2 |
| Another hook | 0.2 | 0.5 | 1.2 |
| Thicker line | 0.1 | 0.5 | 1.2 |
| Deeper claws | 0.2 | 0.5 | 1.7 |
| **Longer line** | 0.3 | 0.2 | 0.6 |
| **Stop reeling in** | 0.7 | 0.1 | 0.2 |

# Is it really tangled?
Take the best machine found at each of eight jobs and change one part. Then check which other choices are now worth changing too, meaning they win back at least 5% of its score. A machine only counts as good if it still works with its dials slightly off.

| | Pairs that matter somewhere | On a typical machine |
|---|---|---|
| **Kicker** | 100% | 58% |
| **Vent** | 94% | 36% |
| **Screw** | 67% | 31% |
| **Sail** | 64% | 19% |
| **Coil** | 35% | 14% |
| **Vane** | 94% | 50% |
| **Hook** | 52% | 21% |
| **Swivel** | 58% | 15% |
| **Gyro** | 48% | 16% |
| **Side vent** | 45% | 15% |

This is one search per machine. The burning engine, by the same test, is at 66% and 23%.

**Which is best at what**, the same in two searches. No pusher and no turner is best at everything.

| | Best at |
|---|---|
| **Screw** | being small |
| **Vent** | speed, and pushing in a weak vortex. The hungriest |
| **Coil** | answering quickly |
| **Sail** | using little power, and being quiet |
| **Kicker** | heavy ships, and lasting long |
| **Vane** | using little power, being quiet, lasting long |
| **Gyro** | holding steady |
| **Side vent** | slow ships |
| **Swivel** | sharp bends |
| **Hook** | fast ships, and being small |

The pushing jobs were fast, heavy ship, small, thrifty, quiet, quick to answer, long-lasting and a weak vortex. The turning jobs were sharp bends, a slow ship, a fast ship, small, thrifty, quiet, steady and long-lasting.

# What is still weak
- **Coil, gyro, side vent, swivel and sail are the least tangled.** They need another feedback each.
- **Side vents only go a little wrong.** Even the spoiled one keeps 80% of its turning.
- **Hooks made for fast ships fail on slow ones.** That may be good, but a slow ship needs a hook built only for it.
- These are tests of one machine alone. Whole flights with an engine are in `tardis-whole-ship.md`. Damage and starting from cold are not in either.

Progression test, scored by the plan's own author: 2 2 2 2 2 2 1 1 = 14.

# Running it
In `tardis-engine/`: `moves_deep.py follow <screw|vent|coil|sail|kicker|vane|gyro|sidevent|swivel|hook>` prints a story above. `breed <machine> 0` finds the eight best, and `tied <machine> 0`, after it, counts what depends on what.
