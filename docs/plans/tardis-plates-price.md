# TARDIS plates: what they cost

Plates make power straight from fuel, without fire. `tardis-calm.md` found they were too good: as quick as a burner, silent, and thrifty. This gives them a price inside the way they work.

Status: design and simulation, 2026-12-30. Nothing is built or played, and the owner hasn't approved the details. Every number is invented, so only comparisons count.

## Three things plates now do
- **They starve.** Fuel seeps into the gaps slowly. A sudden pull asks for more than has arrived, so the plates burn themselves, and those patches stay dead. Dead patches leave more work for the rest, so the next pull hurts more. Dirt from ash or bad fuel kills patches too.
- **They get thirsty when pushed.** Close to all they can give, more of the fuel turns to heat. So a bigger stack is thriftier than a small one pushed hard, but it takes room and weight.
- **They only take refined fuel.** One measure of it takes 2.2 of raw fuel to make. A burner takes anything.

The first two come from real fuel cells: [voltage falls as they work harder, steeply once fuel can't arrive fast enough](https://www.fuelcellstore.com/blog-section/polarization-curves), and [running short of fuel at starts and stops eats away the layer that does the work](https://research.chalmers.se/publication/541287/file/541287_Fulltext.pdf).

Dead patches don't stop an engine. They make it weaker and thirstier until someone replaces plates.

## Follow one: plates with a hungry pusher
Plates alone feed a strong coil on a trip with six stops. Every start is a sudden pull. Each row changes one thing.

| | Arrives in | Fuel | Plates dead at the end |
|---|---|---|---|
| **As it is** | 244 s | 1,216 | **46%** |
| Fly straight, no stops | 255 s | 3,817 | 17% |
| Flywheel four times as heavy | 246 s | 1,252 | 50% |
| Small wheel beside them | 271 s | 1,459 | 47% |
| Stronger dryer | 241 s | 1,448 | 44% |
| Kicker instead of the coil | 275 s | 1,894 | 49% |
| Pilot opens up over 40 s | 251 s | 1,119 | 36% |
| Half as many plates again | 229 s | 1,333 | 37% |
| Twice the plates | 222 s | 1,147 | 29% |
| Small burner beside them | 215 s | 1,566, and it is heard | 31% |
| **Small ring** | 220 s | 1,338 | 21% |
| **Big ring** | 220 s | 1,473 | 17% |
| **Screw instead of the coil** | 211 s | 442 | 25% |
| **A coil built to be thrifty** | 290 s | 363 | **4%** |

The trouble is sudden pulls. So the cures are something that lends power quickly (a ring), more plates to share the pull, or a pusher that asks gently. A flywheel seems right and does nothing: a coil pulls for longer than a flywheel can cover.

## Are there now several really good engines?
That was the point to stop at: some designs may be better than others, as long as several very different ones are really good. Seven engines, five routes, two searches from different random starts, every trip from cold. Ten in each row.

| Best at | Plates without a price | Plates with a price |
|---|---|---|
| **Speed** | burner 10 | burner 10 |
| **Fuel** | big ember 5, plates alone 3, wheel and plates 2 | big ember 7, small ember and a ring 3 |
| **Quiet to the ear** | plates alone 10 | plates alone 10 |
| **Lasting** | burner 9, plates alone 1 | burner 10 |
| **Everything together** | **plates alone 10** | plates alone 7, small ember and a ring 3 |

Four very different engines now each win something in both searches, so the balancing stops here. The best ship with an ember and a ring now averages 73% of the best all-round ship, where it was 48%.

The "without" column flew the same ships with the old plates. They weren't bred again, so it may be a little unfair to the old plates.

What each is good for now:
- **Burner**: fast, lasts long, takes any fuel. Loud and very thirsty.
- **Big ember**: the least fuel. Takes nearly four minutes to start, and is dangerous when it stops.
- **Small ember and a ring**: gentle on fuel and quiet. Takes five minutes to start, and a detector finds it.
- **Plates**: silent, quick to start, good all round. Refined fuel, and they hate sudden pulls. A detector finds them too.

## What is still weak
- **Plates are still the best all-round engine**, on 7 of 10. That fits the rule above, but it is the first thing to watch.
- **Three engines win nothing**: the exhaust boiler, the ember with a burner, and the wheel with plates. Their best ships average 42 to 45% of the best all-round ship. The wheel with plates went from too good to unneeded, so its wheel holding the ship back is worth another look.
- **Being found by a detector counts for nothing in these searches.** It would hurt plates and rings most.
- **2.2 for refined fuel is a guess.** It decides how the plates do on fuel.

Progression test, scored by the plan's own author: 2 2 2 2 2 1 2 1 = 14.

## Running it
In `tardis-engine/`: `plates_test.py story` prints the first table. `whole_ship.py search 0 cold keep a.json` (eight minutes) saves a search, `plates_test.py good a.json` counts the winners, and `plates_test.py before a.json` does so without the price.
