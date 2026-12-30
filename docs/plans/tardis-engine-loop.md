# TARDIS engine: different engines that are each best at something

The engine was refined in ten simulated rounds: breed engines for a job, fly them through trouble that hits every system, look for one
that wins everything, change the rules. At the end six jobs have different winners, and the best single engine reaches 58% to 70% of each record.

Status: design and simulation, 2026-12-29. Nothing is built and nobody has played it. Every number is invented, so only comparisons count.
Builds on `tardis-engine-parts.md`, whose tank, pipe, valve, pump, chamber, fins, turbine, gauge and divider stay.
Readable copy: the "Engine designs" tab of https://claude.ai/artifact/Xtq3avkMUQH4AF4rUo8R9u (change both).

## What the owner decided (2026-12-29)
- Flight events damage **every system**, not only the engine, and each system is weaker to some events than to others.
- Lots of variety; severe events are rarer than mild ones. Wear and malfunctions are normal on every middle or long flight. Danger tiles raise the
  risk of their own events.
- Crew size changes nothing. How you fly and how the systems are built decide how many repairs and emergencies there are.
- Automation is for late game and pays in convenience: click a button, fly anywhere, do something else without worry.
- Very good engines are fine, but there must be several best ones. No engine is best at everything.
- Parts are gritty and unique, some 1x1 and some multi-block, in tiers: cheap parts break more and are slower and less efficient.

The parts, rules and numbers below are suggestions.

## What other games do with it

| Game | What is tangled together | What we take |
|---|---|---|
| [From the Depths, fuel engines](https://fromthedepths.wiki.gg/wiki/Fuel_Engines) | Injectors give power and waste fuel, carburettors the reverse; turbochargers like high speed, superchargers low | Parts that suit one way of running |
| [From the Depths, steam](https://fromthedepths.wiki.gg/wiki/Steam_Engines) | Steam used in 2 to 4 stages saves fuel but makes the engine bigger | Chambers one after another |
| [Stormworks](https://gameplay.tips/guides/3151-stormworks-build-and-rescue.html) | Running faster gives more torque, heat and fuel use | Throttle wears the engine |
| [Automation](https://discourse.automationgame.com/t/engine-design-guide-complete-ish/25112/10) | Crank, rods and pistons each have their own limits for force and speed | Different parts limit different engines |
| [IndustrialCraft reactors](https://wiki.industrial-craft.net/index.php/Nuclear_Reactor) | Neighbours raise efficiency and heat together; players named classes, from "runs forever" to "must be shut down partway" | Classes of engine that players name |
| [Children of a Dead Earth](https://childrenofadeadearth.boards.net/thread/3645/effective-reactor-design) | Hot reactors are small and wasteful, cool ones big and thrifty | Room against fuel |
| [Factorio's thrusters](https://wiki.factorio.com/Thruster) | Full throttle has about half the efficiency; better quality raises thrust, not efficiency | Grades don't replace design |
| [Pacific Drive](https://gamersdecide.com/articles/pacific-drive-best-engines) | The fastest engine has the worst mileage; [parts wear with distance](https://gameplay.tips/guides/pacific-drive-wearing-out-guide-predicting-and-planning-for-parts-to-wear-out.html) | Wear on every trip |

## An engine leaks three things
Every engine gives off **heat**, **shaking** and **stray charge**, and they land on whatever is near. Shaking loosens pipes and blurs the detector, stray charge
upsets wiring, heat wears everything close by. So the engine's design and where it stands decide what breaks elsewhere in the ship.

## The parts
**Grow by joining** (place more of the same block; the shape matters, no fixed structure):

| Part | What its shape does |
|---|---|
| **Chamber** | Wider: more power, less heat lost through the walls. Longer: burns its fuel more completely, but shakes more. Many small ones run smoother and one can fail; one big one saves room |
| **Chambers in a row** | A second and third chamber burn what the first left over. Much less fuel, less power for the room, and one failure stops them all |
| **Echo pipe** | A closed pipe whose length sends each pulse back. The right length for your usual throttle adds power for free; away from that throttle it does harm |
| **Flywheel** | A disc of any size. Smooths the shaking, carries the ship through a short stop, gives a burst. Heavy |
| **Warming coil** | Pipe wound round a hot chamber. The fuel arrives warm, so less is needed, but the chamber runs hotter |
| **Turbine** | Rows of blades. Power from waste heat, only in a hot engine; makes stray charge |
| **Fins**, **Tank** | More fins, more cooling. A bigger tank, more range and more weight |

**One block each:** the **press** (squeezes the fuel: more power, but heat, wear and strain on the pipes), the **rubber foot** (eats shaking), the **weak disc** (breaks before
the machine does: turns one severe failure into a mild one, then needs replacing), valve, pump, gauge and divider.

**Two dials to set:** throttle, and the mix. Thin fuel goes further but pits the chamber; rich fuel runs cool but leaves slag in the pipes.

## The six winners
Bred in the middle grade in a room for 70 blocks, `engine_loop.py 9 1 24`. Each cell is a share of the record for that job.

| Engine | Fast | Thrifty | Calm | Tough | Small | Burst | What it is |
|---|---|---|---|---|---|---|---|
| High output | 100% | 29% | 1% | 52% | 48% | 55% | Six long chambers, full throttle, hard press, 18 fins, a turbine |
| Miser | 29% | 100% | 1% | 48% | 21% | 18% | Three thin chambers in a row, thin fuel, warming coil, echo pipe, almost no fins |
| Steady | 55% | 46% | 100% | 79% | 43% | 51% | Six long chambers at 60% throttle, two valved coolant lines, weak discs, big tank |
| Fort | 87% | 37% | 5% | 100% | 57% | 60% | Six chambers far from the other systems, two rubber feet, some power to the shield |
| Pocket | 54% | 39% | 1% | 45% | 100% | 31% | Four short chambers, full throttle, 33 blocks in all |
| Burst | 62% | 30% | 1% | 66% | 54% | 100% | Big flywheel, stored coolant, hardest press |
| All-rounder | 67% | 58% | 61% | 70% | 60% | 59% | A bit of everything, second at most jobs |

"Calm" is few repairs on a trip of 24,000 blocks, which only the steady engine and the all-rounder can finish with their tanks. "Tough" is a trip that is 75% danger.

**Better parts make every engine better, but don't change what it is good at** (9,000 blocks):

| Engine | Scrap: speed, repairs, arrives | Middle | Fine |
|---|---|---|---|
| High output | 28 blocks/s, 20, 71% | 37, 7, 96% | 40, 2, 100% |
| Miser | 9, 37, 33% | 11, 12, 100% | 12, 3, 100% |
| Steady | 15, 13, 92% | 17, 2, 100% | 19, 0, 100% |
| Fort | 22, 12, 92% | 27, 2, 100% | 29, 1, 100% |

A miser in scrap parts still uses less fuel (83 for 1,000 blocks) than a high-output engine in fine ones (154). In scrap, short hops of 2,400 blocks worked for 92% to 100%
of flights. About two thirds of all failures were mild, three in ten bad and one in twenty-five severe.
What breaks follows the danger: storms hit wiring, power, detector and shield; echoes the helm; wreckage pipes and tanks; still places the air.
The chamber and the pipes break most everywhere, from ordinary wear.

## The rounds
`engine_loop.py rounds`, middle grade. The early rounds let one engine nearly win three jobs; the final rules (9) let each win only its own.

| Round | Rule change | Jobs one engine nearly won (90%), of 6 | One engine for everything: worst job, average |
|---|---|---|---|
| 1 | First rules | 3 | 47%, 64% |
| 2 | Heat bites: bare chambers cool badly, squeezing and warming cost heat, stages share one flow | 3 | 64%, 75% |
| 3 | A chamber that is far too hot stops; squeezing needs room and power and strains the pipes; long chambers shake, thin ones lose more heat | 3 | 44%, 54% |
| 4 | Better fins and less strain, so that ordinary engines get through | 3 | 60%, 80% |
| 5 | A simple engine is worth building: more from plain burning, less just to stay lit | 3 | 49%, 65% |
| 6 | Trouble spreads from system to system, so backups pay; wheels, jackets, shields and spare coolant do more; grades closer together | 2 | 46%, 60% |
| 7 | Pipes are the weak spot, two share the load; stored coolant and spin give a real burst; shields worth their power | 2 | 53%, 62% |
| 8 | Dangers hit twice as hard and a jacket is thinner, so armour, shields and quiet running have a job | 2 | 43%, 61% |
| 9 | The jacket never earned its place in any winner, so it is gone | 1 | 58%, 63% |
| 10 | The same rules in a room twice as big | 2 | 32%, 48% |

## Trying to break it
- **Two jobs at once.** Engines bred for a pair of jobs reached 61% to 87% of both records. In a second run with other random numbers one engine was the best at high output
  **and** the best at bursts, and fast with tough reached 92%, calm with tough 94%. So high output and bursts are the weakest split.
- **A room twice as big** (round 10) did not produce one engine for everything: the best reached 36% to 79%.
- **Scrap and fine parts** (tried in round 8) gave the same kinds of winner. In scrap the differences are smaller: one engine reached 44% to 106%.
- **Dropped:** an armour jacket round the engine. No winner used it in any version.
- **Thin:** the turbine and the rubber foot help only a few engines, and only slightly.

## What this can't say
Whether it is fun, or readable, or whether players would find these engines. The search isn't proven to find the best ones. The model has no layout of blocks, no wiring, no hand control in an emergency
and no second engine; a ship that "doesn't arrive" is one that ran dry, lost its air or had five serious failures at once. The hull is left out because it is shelved.
Progression test, scored by the plan's own author: 2 2 2 1 2 2 1 2 = 14.

## Choices for the owner
1. **How often things break.** A high-output engine in middle parts now needs about 7 repairs on a four-minute flight, a steady engine about 2 on a nine-minute one. Every number moves together, so more or less is easy.
2. **What the best grade is.** One line from scrap to fine, or a last step that splits into kinds, such as light, tough and cool-running. Tested: one line only.
3. **A rough version to play**, which is the only way to learn whether it is fun.
