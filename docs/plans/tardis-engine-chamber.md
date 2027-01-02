# TARDIS engine: the burning engine, where every part changes the others

> Replaced by `tardis-one-engine.md`, where all sources share one system. Kept for the behaviour of single parts.

One engine worked out in depth. No part gives a bonus. Parts only move gas, fuel, heat and spin, so changing one changes what all the others have to deal with. Bolt a blower onto a good engine and it nearly stops, until you change something else to suit it.

Status: design and simulation, 2026-12-29. Nothing is built or played. Every number is invented, so only comparisons count. The parts and names are suggestions.

Replaces the chamber in `tardis-engine-layers.md`, which the owner turned down: it added parts, but not interactions.

## What From the Depths does that the last version didn't
In its [fuel engines](https://fromthedepths.wiki.gg/wiki/Fuel_Engines), a part's output is another part's problem or its fuel:
- **Cylinders** make power and exhaust. Without a way out for exhaust, or a radiator, they overheat.
- That exhaust can spin a **turbocharger**, which only helps if it also touches a **carburettor**, which only helps the cylinder it touches.
- A turbo gets better the more exhaust runs through it, so players [gather many cylinders into one pipe and run it past a chain of turbos](https://steamcommunity.com/app/268650/discussions/0/135512291865033272). Now where every pipe goes decides how good the engine is.
- An **injector** gives twice the power, but takes no turbo and runs hot.

So the depth isn't in the number of parts. It's in the loops, and in every part needing the same few free sides.

## How the smallest one works
A **chamber** is a hollow box you size yourself, bolted to one of the four sides of a turning **shaft**. Each turn of the shaft it does four things:
1. It sucks vortex gas in through its **inlet**.
2. It squeezes the gas into a smaller space.
3. A **spark** lights the fuel. The burning gas pushes, and the shaft turns.
4. The hot, used gas leaves through its **outlet**.

The shaft turns a **dynamo**, and that is your power. One chamber, one shaft, one dynamo, an open inlet and an open outlet already run.

## What each part really does

| Part | What it changes | Who has to live with it |
|---|---|---|
| **Width of a chamber** | More gas each turn | The flame takes longer to cross it, so the spark must come earlier. It also needs bigger ports |
| **Squeeze** | More push from the same fuel | Squeezed gas is hot. Too hot and it goes off by itself, before the spark. That's **knocking**: it hammers the shaft and heats the walls |
| **Inlet and outlet ports** | How fast it can breathe | Each takes up wall that fins could have used |
| **Inlet pipe** | A long one keeps pushing gas in at low speed, a short one at high speed | The dynamo's gear, which sets the speed |
| **Outlet pipe** | Quieter when long. At the right speed, one chamber's puff helps pull out the next | Chambers that puff at the same moment choke each other in a shared pipe |
| **Blower** | Crams in more gas. Driven by the used gas it's free but slow to wake. Driven by the shaft it's instant but eats spin | Crammed gas is hotter, so it knocks. It also makes it harder for used gas to get out |
| **Cooler** | Cools the gas between blower and chamber | Slows the gas down, and takes a lot of room |
| **Return valve** | Sends some used gas back in. The fire burns cooler and quieter | Less room for fresh gas, and a slower flame, so the spark must come earlier |
| **Spark** | Early: more push, up to a point, then knocking. Late: weaker | Late fuel is still burning in the outlet, which spins the blower harder |
| **Mix** | More fuel than the gas can burn cools the chamber and wastes fuel. Less saves fuel, but burns slowly | Spark, heat, knocking |
| **Fuel** | Bright burns fast and knocks. Thick is slow and hardly knocks. Cool chills the gas going in | Squeeze, spark, blower |
| **Fins** | Cool the walls | Cold walls steal heat from the fire. Thick fuel needs them warm |
| **Flywheel** | Evens out the pushes, so the spark lands on time | Heavy, so the engine takes longer to answer |
| **Rubber feet** | Soak up shaking | A little leaks at the joints, and a soft-mounted shaft whips at a lower speed |
| **Gear** | Holds the shaft back, or lets it race | Everything tuned to a speed: spark, both pipes, blower, wear |

You see and hear it: walls glow, knocking hammers, a choked pipe coughs, and an early spark kicks.

## The loops
- **Blower loop:** used gas spins the blower, so more gas goes in, so more used gas comes out. It climbs until something stops it: heat, a relief valve, or the pipe.
- **Heat loop:** hot walls warm the gas, warm gas knocks, knocking heats the walls. Left alone, it takes the engine down.
- **Speed loop:** a faster shaft leaves less time to burn. A spark set for low speed is too late at high speed.
- **Slowing down:** if the engine knocks it loses speed, so the same spark is suddenly too early, so it knocks more.

## Follow one engine
Four chambers, two on each side, set up well with plain fuel. Then we bolt on a gas-driven blower, 12 blocks big. All of this is from the simulation.

| | Power | Fuel used | Noise | Time to wake up | Wear |
|---|---|---|---|---|---|
| **The good engine** | 7.5 | 22 | 0.9 | 9 | 0.4 |
| **Blower added, nothing else touched** | 0.5 | 13 | 2.6 | barely runs | 2.3 |

What happened, in order:
1. The blower crams in about half as much gas again, and that gas is hotter.
2. The chambers squeeze it as hard as before, so it goes off by itself.
3. Each knock pushes against the shaft and heats the walls.
4. The shaft slows to half speed. The spark, set for full speed, now comes too early, and that makes the knocking worse.

So the blower isn't bad. This engine wasn't ready for it. There are several ways out, and each leaves you with a different engine:

| Way out, then set up again | Power | Fuel used | Noise | Time to wake up | Wear | The engine you end up with |
|---|---|---|---|---|---|---|
| **Squeeze less, add a cooler** | 9.4 | 31 | 1.1 | 50 | 0.5 | The strongest, but over five times slower to respond and 24 blocks bigger than the first |
| **Squeeze less, no cooler** | 7.1 | 26 | 1.0 | 35 | 0.5 | No better than before. The cooler was the point |
| **Drive it from the shaft** | 6.2 | 22 | 1.1 | 7 | 0.5 | Answers fastest, but the blower eats what it gives |
| **Switch to thick fuel** | 6.1 | 22 | 1.5 | 30 | 0.8 | Runs on cheaper fuel, but still knocks a little |
| **Send used gas back in** | 4.9 | 16 | 0.5 | 13 | 0.6 | Weaker, but the quietest, and uses the least fuel |

## Where you put things matters too
Same first engine, only moved around:

| | Power | Noise | Why |
|---|---|---|---|
| **Two on each side** | 7.5 | 0.9 | Their pushes take turns |
| **All four on one side** | 2.8 | 5.2 | All push at the same moment. The shaking throws the spark off and works the joints loose |
| **One on each of the four sides** | 6.3 | 1.1 | Shortest and evenly balanced, but the corners between them get no air, so it runs hotter |
| **Two on each side, a pipe for each side** | 6.6 | 0.7 | Quieter, but each pair now puffs together, so they no longer pull each other's gas out |

## Is it really tangled?
We took seven engines, each the best the simulation found at one job, and changed one part. Then we checked which of the other 23 choices were now worth changing too, meaning they win back at least 5% of what the engine scored. An engine only counts as good if it still works with its dials slightly off.

- **On a typical engine, about one in four of the other choices mattered (23%).** Counting all seven engines, 66% of all pairs matter somewhere.
- Changing the blower made 21 of the other 23 worth redoing on at least one engine. Squeeze, the return valve and which sides the chambers sit on did it for 20.
- **The flywheel still changes nothing else** on these seven engines, and the rubber feet only 3 others. The flywheel needs a stronger reason to exist, or should go.
- The seven engines are really different. The most powerful one scores 6% at being quiet, and the quiet one 11% at power. They range from two chambers to eight.

## What is still weak
- A blower with a cooler gives 26% more power, for a lot of work and a slow answer.
- Eight chambers, the most allowed, wins at raw power. Bigger is still better there.
- A new player will wreck an engine by adding a blower. That is meant to teach, but only if the game makes the knocking loud and obvious.
- Tested alone: not yet with whole flights, damage or starting from cold.

Progression test, scored by the plan's own author: 2 2 2 2 2 2 1 1 = 14.

## The other engines
Plates, ember, vortex wheel and ring now have loops of their own: `tardis-engine-webs.md`.

## Running it
In `tardis-engine/`: `chamber_test.py breed 0` breeds the seven engines, `follow` prints the story above, and `tied 0` (several minutes, after `breed 0`) counts what depends on what.
