# TARDIS calm stretches: a suggestion

**This is a suggestion from the plan's author. The owner hasn't seen or approved it.** Design and simulation, 2026-12-30. Nothing is built or played. Every number is invented, so only comparisons count.

It was meant to give the wheel with plates a price, because counting the cold start it was the best at everything together on 9 of 10 routes (`tardis-cold-start.md`). **It helps only a little: 7 of 10.** The test did show what is really too good: the plates.

## What a calm is
A place between currents, where the vortex hardly moves. Currents are fixed and can be charted, so a calm is on the map and never comes as a surprise twice. It isn't weather.

Nothing special happens there. The vortex blows at a third of its strength, and everything that touches it reacts:
- **The wheel** turns weakly. Its power falls with the square of the flow.
- **Every pusher** has less to push against. The vent minds least.
- **The wheel's grip on the ship** loosens too. A wheel takes its power from the ship's way through the vortex, so it holds the ship back. In a calm it doesn't.

## Follow one: the free ship that gets stranded
A ship with only a wheel burns no fuel at all. It crosses a straight trip in 369 s. Then a calm lies across the middle of the trip. The wheel slows, so the screw slows, so the wheel slows more, until the ship lies still.

| Change one thing | |
|---|---|
| As it is, wide calm (6 tenths of the way) | **stranded** |
| Bigger wheel | stranded |
| Flywheel four times as heavy | stranded, a little further on |
| Ring to store power in | stranded, further on |
| Narrower calm (3 tenths) | arrives in 422 s, no fuel |
| **Go round**, a third longer | arrives in 440 s, no fuel |
| **A few plates** | arrives in 363 s, fuel 266 |
| **Small ember with a boiler** | arrives in 399 s, fuel 245, much louder |
| **Small burner** | arrives in 327 s, fuel 1,290 |

So there are four ways to live with it: go round, bring a second source, stay in narrow calms, or build another engine. Each ship has a widest calm it can cross, and players can find theirs by trying. For the wheel alone that is 40% of this trip. With a ring it is 50%. With a ring twice as big it is only 15%, because its chiller eats what little power there is.

## Does it give the wheel with plates a price?
Two searches from a cold start, five routes each.

| Best at everything together | No calm | One calm |
|---|---|---|
| **Wheel and plates** | 9 of 10 | 7 of 10 |
| **Big ember** | none | 2 of 10 |
| **Small ember and a ring** | 1 of 10 | 1 of 10 |

A calm makes it burn 1.3 to 3 times as much fuel. But the plates simply take over, so it never strands. Even a tenth of the plates is enough to cross any calm tried.

## What is really too good
Take the wheel off the same ships, and start warm:

| No calm | Wheel and plates | Plates alone |
|---|---|---|
| Straight | 277 s, fuel 200 | 231 s, fuel 738 |
| Winding | 275 s, fuel 119 | 219 s, fuel 427 |
| Zigzag | 197 s, fuel 161 | 157 s, fuel 446 |
| Stop and go | 274 s, fuel 157 | 210 s, fuel 249 |
| Hide and run | 171 s, fuel 111 | 132 s, fuel 250 |

The plates alone are quicker, just as quiet, and burn a small part of what a burner of the same speed does. The wheel only saves fuel. So the price belongs on the plates, and calm stretches should stay for what they do to other ships, if the owner likes them.

A suggestion for that, not tested: plates wear when their load swings, and are fussy about clean fuel.

## What is still weak
- **A wheel holds the ship back by its size, even when its power isn't used.** That is why a big wheel is slower than a small one, and why a ship with only a wheel gets nowhere with five of the six pushers tried, calm or not.
- **A little backup is too cheap a cure.** A tenth of the plates removes the danger.
- **Calms are the same strength and in the same place on every trip here.** They aren't read from the real current map yet.
- **Nobody chooses to go round in the searches.** Only the followed ship does.

Progression test, scored by the plan's own author: 2 2 1 2 2 1 2 1 = 13.

## Running it
In `tardis-engine/`: `calm_test.py one` strands the ship and tries to save it, `width` measures the widest calm, `split` takes the wheel off. `whole_ship.py search 0 cold "one calm"` is the full search, about eight minutes.
