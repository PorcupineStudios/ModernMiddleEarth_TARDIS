# TARDIS cold starts: waking the shared engine

Starting is slow because of what cold does to each part. There is no timer. The starts here use the shared engine from `tardis-one-engine.md`, so what goes wrong shows on the same gauges.

Status: design and simulation, 2026-12-30. Nothing is built or played. Every number is invented, so only comparisons count. This carries the owner's startup rules from `tardis-engine-startup.md` over to the new engine: complicated like Barotrauma's reactor, faster by a skilled hand than by plain safe automation, and every engine needs its own numbers.

## What cold does

| Part | Cold, it... | If you hurry | What helps |
|---|---|---|---|
| **Burner** | burns badly, and unburnt fuel pools | the pool goes off at once when the walls warm up | get air moving first, then fuel |
| **Ember** | sleeps, and wakes by doubling | it can't be held back afterwards, because its cover is slow | open the cover a little and wait |
| **Boiler** | has thick metal that warms slower than its water | the difference cracks it. Bigger boilers are thicker | heat gently, and let the metal catch up |
| **Steam pipe** | turns the first steam back to water | the water hammers the pipe loose | open the steam valve a crack first |
| **Shaft** | stands still | steam on one side bends it, and it shakes later | keep it turning by crank |
| **Plates** | give very little, and their damp stays | they can drown | pull gently until they warm up |
| **Ring** | can't hold charge until its chiller has worked | it lets go | get power from somewhere else first |
| **Vortex wheel** | hardly turns, because a parked ship feels little vortex | | start on another source |

These come from real machines. A cold boiler that is fired too fast [heats unevenly, warps and cracks](https://forbesmarshall.com/Knowledge/Energy-Conservation-Tips/Steam-Generation/Tip-Reliable-Life-Cycle-Cold-starting-the-boiler). Real steam pipes need [their water drained and their valve opened gradually](https://www.plantengineering.com/water-hammer-in-steam-systems-cause-and-effect). A turbine is [kept turning slowly so its shaft doesn't bend](https://control.com/technical-articles/turbine-maintenance-understanding-ratcheting-and-turning-gears/). A power station without any power uses [a small generator to start a larger one, which starts the station](https://en.wikipedia.org/wiki/Black_start).

That last one gives combinations a new use: **a quick source can carry the ship while a slow one wakes.** The burner in the ember and burner gives power after 36 s, and the ember joins after three minutes.

## What you have to start with
A hand crank keeps the shaft turning. A start cell is stronger, but small. The first engine only needs those two and a burner.

## Seven engines from cold
Two times each: when it first carries a small ship's power, and when everything runs. A practised person is a second late and a little off with every lever. A new person has a rough idea of the numbers, is slower, and is further off. Percentages are the tries that work.

| Engine | Practised person | New person | Circuit with gauges, own numbers | Circuit without gauges, own numbers | One safe setting for all engines |
|---|---|---|---|---|---|
| **Burner on a turbine** | 17 s | 20 s, 95% | 16 s | 16 s | 29 s |
| **Wheel and plates** | 33 s | 33 s, 68% | 33 s | 33 s | 87 s |
| **Plates alone** | 28 s | 28 s, 68% | 28 s | 28 s | 82 s |
| **Burner with an exhaust boiler** | 26 s, all 112 s | 27 s, all 152 s, 35% | 34 s, all 121 s | fails | fails |
| **Ember and burner** | 46 s, all 185 s, 96% | 38 s, all 426 s, 42% | 36 s, all 184 s | 153 s, all 178 s | 34 s, all 236 s |
| **Big ember** | 231 s, 79% | 431 s, 45% | 228 s | 228 s | 238 s |
| **Small ember and a ring** | 257 s, all 297 s | 316 s, all 344 s, 10% | 230 s, all 321 s | 352 s | 286 s, all 311 s |

- **A practised hand gets everything running before the safe setting does, on every engine.** On the big ember and the ember and ring it is only just faster, because their own cold takes the time. On the ember and burner the safe setting has first power sooner.
- **The big ember is the exception to skill.** By hand 1 try in 5 fails, and a plain circuit doesn't.
- **The exhaust boiler needs gauges.** A circuit that only follows a clock cracks the boiler.
- **Another engine's numbers often fail.** The burner's numbers fail on all four engines with a boiler. No clock setting at all starts the exhaust boiler.
- **New people mostly crack the boiler.** It is the same red gauge every time, and the same answer: heat it slower.
- A failed start costs a repair and another try. It never destroys the engine.

## Stay warm, or go cold?
This is the choice after every landing.

| Practised person | Off for 1 minute | 5 minutes | 20 minutes | Fuel to start | Fuel to keep it running for 10 minutes |
|---|---|---|---|---|---|
| **Burner** | 15 s | 17 s | 17 s | 244 | 3,150 |
| **Wheel and plates** | 17 s | 26 s | 33 s | 414 | none |
| **Plates alone** | 16 s | 18 s | 28 s | 435 | 272 |
| **Exhaust boiler** | 21 s | 80 s, 83% | 115 s | 766 | 1,326 |
| **Ember and burner** | 35 s | 103 s | 184 s | 1,080 | 332 |
| **Big ember** | fails with the cold numbers | 135 s | 228 s | 61 | 315, venting all the time |
| **Small ember and a ring** | 82 s | 190 s, 8% | 298 s | about 200 | 117, and a detector can find it |

A half-warm engine is a trap of its own. The pipe cools before the boiler does. So someone who follows the cold steps opens the valve on a boiler already full of steam, with a cold pipe behind it. With numbers for a warm start, the big ember is back in 19 s.

## Does this give the ember and ring a price?
Yes, on short trips. `tardis-whole-ship.md` flew every trip with a warm engine. Here every trip starts cold, so the time and fuel of the start count too.

These searches were flown before plates had a price. `tardis-plates-price.md` has newer ones, where the wheel and plates no longer wins. Two searches, each from another random start, five routes each. So every line is out of 10.

| | Best on fuel | Quietest to the ear | Best at everything together |
|---|---|---|---|
| **Small ember and a ring, warm** | almost every route | almost every route | 4 of 5 routes, both times |
| **Small ember and a ring, from cold** | 1 of 10 | 5 of 10 | 1 of 10 |
| **Who wins instead** | big ember, 8 of 10 | wheel and plates, 5 of 10 | wheel and plates, 9 of 10 |

The ember and ring keeps something it is best at: a long, quiet trip. For these trips its start counted as 300 s and 200 fuel. That is a little kinder than the 321 s and 219 of the circuit in the table above.

### What makes it start sooner
One part changed at a time, each with new numbers. Everything running, unless it says otherwise.

| | Time | Fuel | Loudest sound |
|---|---|---|---|
| As it is | 321 s | 219 | 10 |
| **Stronger chiller** | 281 s | 161 | 2 |
| **Smaller ring** | 241 s | 102 | 13 |
| **No ring** | 198 s | 40 | 1 |
| Plates beside it | first power after 202 s instead of 230, all 302 s | 530 | 1 |
| Wider steam pipe | 307 s | 147 | 11 |
| Small burner beside it | 325 s | 1,449 | 4 |
| Bigger boiler | 320 s | 164 | 11 |
| Smaller boiler | 327 s | 195 | 11 |

The ring's chiller is what holds it up, so changing the boiler hardly helps. A helper source gives early power at best, because the ring still has to get cold.

## What is still weak
- **The crown moved instead of vanishing.** Counting the start, the wheel and plates is now the best at everything together on nearly every route. Its start is quick, it burns nothing while parked, and nothing here makes the vortex calm. It needs its own price. `tardis-calm.md` tries calm stretches, which help only a little, and finds that the plates are what is too good. `tardis-plates-price.md` gives those a price.
- **The burner is still fastest and longest lasting on every route.** Cold starts help it further.
- **On long trips the price fades.** Five minutes of starting matters on a five-minute trip, and hardly on an hour. That may be right: slow engines for long journeys.
- **Knowing the numbers does nearly everything.** With good numbers a circuit without gauges is as fast as one with them on four engines. So starting is hard to learn, but maybe too easy to automate once learned.
- **The new person here never learns between tries.** Real players would.
- **The numbers were searched for, not proven best.** The practised person is sometimes faster than the best circuit found, which only means the search missed something.
- **Not in it yet**: gravity feed, thick and bright fuel at the start, a second engine that wakes the first, and trouble during a start.

Progression test, scored by the plan's own author: 2 2 2 2 2 1 2 1 = 14.

## Running it
In `tardis-engine/`: `cold_start.py table` starts every engine every way in about a minute. `cold_start.py trace "big ember"` follows one second by second. `cold_start.py learn` looks for all the numbers again (about 15 minutes), and `swap` changes one part of the ember and ring. `whole_ship.py search 0 cold` flies the trips from cold.
