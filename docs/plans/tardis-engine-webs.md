# TARDIS engine: plates, ember, vortex wheel and ring, where every part changes the others

The same treatment as the burning engine (`tardis-engine-chamber.md`): no part gives a bonus. Parts only move or change something real, and the trouble comes out of what they do to each other. Each of the four goes wrong in its own way, so knowing one doesn't teach you the next.

Status: design and simulation, 2026-12-29. Nothing is built or played. Every number is invented, so only comparisons count. The parts and names are suggestions.

In every table, each row starts again from the broken engine and changes only what the row says.

## Plates: drowning and drying out
Thin sheets in a stack. Fuel runs through the gaps between them, and the sheets turn it into power without burning it. That makes heat and **dew**.

- Too much dew fills the gaps, so fuel can't get through. The sheets **drown**.
- Too little dew and the sheets dry, resist, and heat up, which dries them more.
- A sheet that gets no fuel while you still pull power from it eats itself.
- Fuel you didn't use can be pumped back in. That saves fuel, but it also brings back dew and junk. Flushing the junk out throws fuel away and is loud.
- Sheets wired in a line are held back by the weakest one. Wired side by side they aren't, but the wires run hot.

**Follow one:** 18 sheets, running well. Then you pull twice the power from it.

| | Power | Fuel used | Noise | Wear |
|---|---|---|---|---|
| **The good engine** | 2.8 | 4.7 | 1.3 | 0.3 |
| **Pull twice as much** | 0.0 | 4.7 | 1.4 | 1.7 |
| Cool it harder | 0.0 | 4.7 | 1.5 | 1.6 |
| Bigger sheets | 0.0 | 4.7 | 1.6 | 3.0 |
| **Feed twice the fuel** | 5.4 | 9.1 | 1.6 | 0.4 |
| **Pump unused fuel back in** | 5.5 | 7.2 | 1.8 | 0.4 |
| **Bright fuel** | 3.3 | 7.7 | 1.4 | 0.7 |
| **Wire the sheets side by side** | 3.5 | 4.7 | 1.4 | 1.7 |

It gets hot when it dies, so cooling looks like the answer. It isn't. The last sheets are starving, and since they're wired in a line, they stop all the others. Wiring them side by side gets power back without more fuel, but the starving sheets still wear away.

## Ember: ash that comes late
A lump of ore that glows by itself. Its **rays** wake the ore next to it, so more ore close together glows harder. **Coolant** carries the heat to a boiler, and steam turns the dynamo.

- Work leaves **ash**, and ash eats rays. Only strong rays burn ash off again. Ash arrives late, so you always deal with what the engine did a while ago.
- Hot coolant thins out. Thin water-like or molten coolant calms the ore. Thin oily coolant makes it run wilder.
- Coolant that boils away stops carrying heat.
- The pump can run on the ember's own power. Then a stumble slows the pump, which makes the stumble worse. With enough height, hot liquid rises by itself and needs less pump.

**Follow one:** 24 blocks of ore in molten coolant. Nobody touches it, and its power still swings between 3.5 and 10. It glows hard, ash builds up, the glow sinks, the ash slowly clears, and it glows hard again.

| | Power, on average | Lowest to highest | Noise | Wear |
|---|---|---|---|---|
| **The plain ember** | 6.1 | 3.5 to 9.8 | 2.0 | 1.1 |
| More ore | 10.1 | 6.9 to 14.8 | 2.7 | 2.1 |
| Bigger boiler | 6.7 | 3.4 to 11.0 | 2.4 | 1.0 |
| **Fierce ore** | 9.8 | 9.7 to 10.6 | 2.9 | 1.6 |
| **A cover that moves by itself** | 3.3 | 3.3 to 3.7 | 0.9 | 0.6 |
| **Ore further apart** | 2.8 | 2.6 to 3.5 | 0.8 | 0.5 |
| **Water-like coolant** | 3.2 | 2.9 to 3.9 | 1.2 | 1.3 |

Fierce ore stays bright enough to burn its own ash. The cover and the wider spacing do the opposite and never make much ash. The water is steady only because it boils away and holds the ember down, which is why it still wears.

## Vortex wheel: the right angle, at the right speed
Blades out in the vortex. They only pull well if the vortex meets them at the right angle, and that angle changes with how fast the wheel already turns.

- Pull too hard on it and it slows, so the angle gets worse, so it slows more. That's a **stall**, and it can't get out alone.
- **Magnets** and gear turn spin into power, but they also hold the wheel still when it tries to start.
- The tips move faster than the roots, so a blade needs a **twist**. A soft blade bends in the wind, which changes its angle.
- A second wheel behind the first gets used wind. Turning the other way it can use the twist left in it.
- Wide blades block the vortex they need. Heavy, bent blades squeeze the grease out of the bearing.
- Everything it takes slows the ship, and a slower ship means less wind.

**Follow one:** a small four-blade wheel. Then you fit a gear twice as strong, to get more from it.

| | Power | Ship's speed | Wear |
|---|---|---|---|
| **The good wheel** | 0.6 | 98% | 0.6 |
| **Gear twice as strong** | 0.0, it never starts | 98% | 0.5 |
| More blades | 0.0 | 98% | 0.5 |
| Half the magnets | 0.0 | 98% | 0.5 |
| Second wheel, turning the other way | 0.0 | 96% | 0.5 |
| **Steepest blades** | 0.2 | 98% | 0.5 |
| **Longer blades** | 0.8 | 96% | 0.8 |
| **Longer blades and a second wheel** | 1.4 | 92% | 0.8 |

The second wheel does nothing until the first one can start. After that, it adds more than half again.

## Ring: in tune, and cold
A hum runs round and round a ring of coils. **Pushers** feed it, **taps** take power out.

- A push only helps if it lands in time with the hum. The hum's note drops as the ring fills and as you take from it, so pushers that were in tune drift out. Pushes out of time turn into heat.
- The coils only hold the hum while they're **cold**. If one gets warm it holds less, the hum spills out as heat, and that warms it more. Then it lets go all at once.
- A chiller can run on the ring's own power. If the ring stumbles, the chiller dies with it.
- Taps on one side pull the hum lopsided, and a lopsided hum heats the coils.

**Follow one:** eight coils, three pushers. Then you push twice as hard.

| | Power | Fuel used | Noise | Wear |
|---|---|---|---|---|
| **The good ring** | 3.3 | 3.3 | 0.5 | 0.2 |
| **Push twice as hard** | 3.3, but lurches between 2.3 and 4.0 | 6.2 | 0.7 | 0.6 |
| More windings on each coil | 0.0 | 6.2 | 1.5 | 2.3 |
| Run the chiller from the ring | 0.0 | 6.2 | 1.5 | 2.7 |
| **Stronger chiller** | 5.5 | 6.6 | 0.9 | 0.3 |
| **Thicker jacket** | 5.0 | 6.2 | 0.7 | 0.3 |
| **Take more out** | 7.2 | 6.2 | 0.5 | 0.3 |

More windings should hold more hum, but they also make more to keep cold, and this chiller can't. The best way out costs no parts at all: the ring was too full, so take more from it.

## Is it really tangled?
Same test as the burning engine: take the best engine found at each of seven jobs (power, small, thrifty, quiet, quick to answer, long-lasting, rough flying), change one part, and check which other choices are now worth redoing, meaning at least 5% better. Two separate searches.

| | Pairs that matter somewhere | On a typical engine |
|---|---|---|
| **Burning engine** | 60% | 18% |
| **Ember** | 60% and 54% | 15% and 12% |
| **Plates** | 45% and 45% | 11% and 10% |
| **Ring** | 36% and 38% | 10% and 9% |
| **Vortex wheel** | 34% and 35% | 10% and 9% |

So the burning engine is still the most tangled, and the ring and the wheel need more.

## What is still weak
- **One ring is close to best at three jobs.** The quickest ring also scores 98% at power and 91% at saving fuel. That breaks the rule that nothing is best at everything, so the ring needs a real cost for being big and full.
- **These parts change nothing else yet:** the ember's heat store, the wheel's twist, mast, cage, brake and the space between two wheels, and the ring's shield and listening pushers. Each needs a reason to exist, or should go.
- **Bigger usually wins.** Most winning embers use all the ore allowed, and most winning plates the widest sheets.
- The second search never found a small ring that works. The first did, so small rings are possible but hard to hit on.
- The ember's swings are slow. A player needs a gauge with a history to understand them.
- Tested alone: not yet with whole flights, damage or starting from cold.

Progression test, scored by the plan's own author: 2 2 2 2 2 2 1 1 = 14.

## Running it
In `tardis-engine/`: `engines_deep.py follow <plates|ember|wheel|ring>` prints a story above. `breed <engine> 0` finds the seven best, and `tied <engine> 0`, after it, counts what depends on what.
