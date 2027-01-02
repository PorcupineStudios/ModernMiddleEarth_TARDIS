# TARDIS: thrust and turning

The engine only makes power. Thrust and turning are two machines of their own that ask for it, each with five principles, three kinds of every part, and methods you can mix. Rudders eat power, so a winding route needs an engine that can take the swings.

Nothing is built or played. Every number is invented, so only comparisons count. The parts and names are suggestions.

The ten machines are worked out in depth in `tardis-moving-webs.md`, which replaces the three fixed kinds here.

Builds on `tardis-engine-families.md`. Readable copy: the "Thrust and turning" tab of https://claude.ai/artifact/Xtq3avkMUQH4AF4rUo8R9u (change both).

## What the owner asked for (2026-12-29)
- The engine is the power, not the thrust or the direction.
- A separate navigation system works like rudders and uses power to turn. How much power an engine makes, and how efficiently, may depend on how much is used.
- Some engines can handle swings in use, for sharp turns, and others can't.
- Thrust and turning get the same complexity and customization as making power, with several variants to mix.

Placed, ready-made thrusters and steering rings were turned down earlier, so everything here is built from blocks.

## Five ways to push

| | How it pushes | Wants | Good at | Bad at |
|---|---|---|---|---|
| **Screw** | Pushes against the vortex, like a propeller | Spin | Slow and heavy ships | Slips when pushed too hard, weaker the faster you go |
| **Vent** | Throws hot Artron out behind | Heat, and extra fuel | Works at any speed, anywhere | Thirsty and loud |
| **Coil** | Pulls on the vortex with a field | Charge | Fast ships, almost silent | Weak when slow, gives off stray charge |
| **Sail** | Catches the vortex current | Nothing | Free | Slow, needs current, sticks out and gets hit |
| **Kicker** | Loads up, then lets go in one kick | Steady charge | Keeps loading in a bend, so the engine's use stays level | Shakes the whole ship |

As in real life, [electric thrusters push gently but get far more out of their fuel than rockets](https://spacepropulsion.mit.edu/electric-propulsion).

## Five ways to turn

| | How it turns | Power | Good at | Bad at |
|---|---|---|---|---|
| **Vane** | A rudder in the vortex running past | Very little | Cheap, simple | Useless when slow, drags a little always |
| **Gyro** | Heavy wheels inside the ship | Steady | Works standing still, nothing sticks out | Fills up in long bends and has to unwind on the straights |
| **Side vent** | A sideways push at the end of the ship | A big burst | Strong when slow | Weak when fast, uses fuel |
| **Swivel** | Tilts the screw, vent or coil itself | Little, but the push has to keep running | No second machine | Strains the mount, can't tilt a sail or a kicker |
| **Hook** | Grabs the vortex and swings round it | None | Very sharp bends | Tears at the ship, worse the faster you go |

Real ships and spacecraft split the same way: [a rudder needs water flowing past it, side thrusters work best when slow](https://www.marineinsight.com/naval-architecture/bow-thrusters-and-types-of-bow-thrusters/), and [spinning wheels fill up and then need another way to push back](https://en.wikipedia.org/wiki/Control_moment_gyroscope).

## Three kinds of each

| | Kinds |
|---|---|
| Screw | **Wide**: strong when slow, slips early. **Narrow**: better when fast. **Ducted**: hard to make slip, quiet, weaker |
| Vent | **Plain**: strongest. **Hot**: gets better the hotter the engine runs. **Fine**: weaker, sips fuel |
| Coil | **Short**: gets going sooner. **Long**: best at high speed. **Chilled**: strongest, but only while it's cold |
| Sail | **Broad**: most pull. **Folding**: keeps pulling in a bend. **Stiff**: works at higher speed |
| Kicker | **Heavy**: biggest kicks. **Quick**: small and often. **Soft**: gentle on the ship |
| Vane | **Broad**: strongest, most drag. **Balanced**: easiest to move. **Split**: works at lower speed |
| Gyro | **Heavy**: turns longest before it's full. **Light**: fills fast. **Tilting**: a lot of turn for little power, but wears |
| Side vent | **Plain**. **Tunnel**: still works at speed. **Twin**: more push, more power |
| Swivel | **Quick**, **strong**, or **sprung**, which spares the mount |
| Hook | **Chain**: hardest grip. **Sprung**: gives some energy back to your cells. **Brake**: gentler |

You can put several on one ship. In the tests the fastest ship pushed with screw, vent and coil together.

## Getting the power there, and holding it

| | Methods |
|---|---|
| **Feed** | **Shaft**: loses nothing to a screw or gyro, but shakes and has to be short. **Belt**: smooth, loses a little. **Wire**: goes any distance and is best for charge, but leaks stray charge. **Hot pipe**: feeds vents straight from a hot engine, bad for everything else |
| **Mount** | **Bolted**: simple, passes on all the shaking. **Rubber**: quiet, but gives and wears. **Braced**: takes the most strain, heavy |
| **Placing** | Far from the middle gives more leverage for vanes, side vents and swivels, but needs more frame and strains it |

So the engine you built decides what is easy to push with. An engine that makes spin suits a screw on a shaft. One that makes charge suits coils on wires. Crossing them works, with a loss.

## Which engines can take the swings
The same average use, once steady and once jumping between low and full every ten seconds. The number is how much of what was asked arrived.

| | Steady | Swinging | Swinging, with six power cells |
|---|---|---|---|
| Pot chamber | 72% | 58% | 75% |
| Sealed chamber | 71% | 53% | 69% |
| Twin chamber | 66% | 60% | 72% |
| Plates | 94 to 100% | 64 to 68% | 95 to 100% |
| Ember, wheel | 100% | 100%, but two thirds more is made and wasted | 100% |
| Even ring | 100% | 14% | 17% |
| Tight ring | 100% | 87% | 93% |

- A **twin chamber** loses the least of the three chambers. A **sealed** one is for long straight runs.
- **Plates** follow slowly, but a few cells cover the gap completely.
- An **ember** and a **wheel** never fall short. What nobody uses turns into heat and wear.
- An **even ring** loses its tune with every swing. A **tight** one gets it back quickly.
- Efficiency depends on use too: a chamber burns fuel while it idles, and an engine far too big for what you use runs cold and badly.

## What the simulation found
- **Fast and winding are pulled apart.** The best fast ships used to reach about 73% of the record on winding routes. Now it's about 62%, and the best winding ships fell from about 86% to 62% at being fast.
- **Mixes work.** All 25 pairs of one way to push and one way to turn were tried on ships built around them. 23 reached at least 70% of some record. The other two are a swivel with a sail (34%) and with a kicker (64%), because it has nothing to tilt.
- **Every kind is good for something**: 66% to 136% of an earlier record.
- **Two early versions broke.** Sails alone beat every engine, and hooks turned everything for free. Both are weaker now.

## What is still wrong
- In one of two runs, a ship with only sails and hooks and no engine was still the best in rough places.
- A battery ship with a kicker and hooks won the short winding route and could do nothing else. That may be fun, or a loophole.
- Calm and rough places still suit nearly the same ship.
- The searches are short, so better ships than these exist.

Progression test, scored by the plan's own author: 2 2 2 2 2 1 1 2 = 14.

## Running it
`tardis-engine/moves.py` holds the parts. `families_test.py` uses them from round 9: `overlap fast winding 7 9`, `swings`, `mix moves`, `mix movekinds` (each under two minutes, after one plain run).
