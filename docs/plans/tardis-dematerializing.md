# TARDIS: dematerializing, and low power

Getting in and out of the vortex is its own system, with five ways to do it. And every part in the ship has its own reaction to low power: it copes, it shuts off, or it gets damaged.

Nothing is built or played. Every number is invented, so only comparisons count. The parts and names are suggestions.

Continues `tardis-moving.md`. Readable copy: the "Dematerializing and low power" tab of https://claude.ai/artifact/Xtq3avkMUQH4AF4rUo8R9u (change both).

## What the owner decided (2026-12-29)
- Dematerializing is its own system.
- Some systems can handle low power, some may shut off, and some may be damaged by it.

The parts, names and numbers below are suggestions.

## Five ways to dematerialize

| | How it works | Wants | With too little power | Lands | Trouble |
|---|---|---|---|---|---|
| **Slam** | Everything at once, gone in a blink | One huge burst | **Shuts off.** A breaker lets go and nothing happens | Close | Loud. Needs a ring or a lot of cells |
| **Fade** | Slides across bit by bit, in and out | Steady power for about 20 s | Slower at first, then **damaged**: the ship is half here and half there | Near | You're stuck in place while it runs |
| **Line** | Throws a line to the ground and reels the ship in | A little, for about 40 s | **Copes.** Slower, and it drifts off its spot | Closest | Slow. Needs something to hold on to |
| **Cut** | Burns a hole and goes through | A lot, and the hole must stay open | Can't open it, or **damaged** if it closes on you | Near | Hot and very loud |
| **Drop** | Slows down until the vortex lets go of you | Nothing | Doesn't care | Far off, and hard | Breaks things every time. Can't take off |

Taking off is the same machine run the other way, except for the drop. A ship can carry two, such as a slam for getting away and a line for landing neatly.

## Three kinds of each

| | Kinds |
|---|---|
| Slam | **Single**: smallest. **Split**: several small ones, so one can fail. **Loose**: goes off with less power, but lands further away |
| Fade | **Slow**: uses less, takes longer. **Quick**: the other way round. **Gripping**: holds on at lower power before it gets hurt |
| Line | **Long**: reaches from further away. **Twin**: drifts less. **Elastic**: gentle, but swings |
| Cut | **Hot**: uses the engine's own heat. **Charged**: runs on power alone. **Wide**: easier to get through, and louder |
| Drop | **Skim**: lands far away but softer. **Brake**: uses your sails or vanes to slow down. **Cushion**: takes one hard landing, then has to be replaced |

Two more choices go with any of them:
- **What feeds it:** straight from the engine, from power cells, or from a ring's burst.
- **How you aim:** a detector ping, a landmark you know, or your own worked-out position. Better aim means a smaller miss.

## What each part does on low power
Unless you wire it otherwise, a shortage is shared evenly. What happens next depends on the parts.

| | Copes, only weaker | Shuts off until you restart it | Gets damaged |
|---|---|---|---|
| **Making power** | Piston pump | Screw pump | Ring, which loses its cold. An ember's cooling pump, because the ember stays hot |
| **Pushing** | Screw, vent. A kicker just loads more slowly | Coil, whose field collapses | Chilled coil |
| **Turning** | Vane | Side vent. A swivel stays tilted the way it was | Gyro, which slows down and twists the ship |
| **Dematerializing** | Line | Slam | Fade, cut |
| **Other** | Lights | Detector | Shield, which cracks when it collapses |

Wicks, sails, hooks and the drop use no power, so a shortage doesn't touch them.

Each part has three numbers of its own: what it wants, the least it runs on, and where harm starts. They aren't shown. You find them by testing, like an engine's heat zones. The parts that cope are a bit weaker on a good day, and the ones that get hurt are the strongest.

## What the simulation found
**Landing**, with every kind of engine at full, worn and nearly dead power:
- **The engine decides what's easy.** Without power cells, only a ring can slam. A ring can do it even when worn.
- **The line got every ship down except one**, a nearly dead vortex wheel, which stops spinning when you slow down to land. Other nearly dead ships took up to twice as long or a little more, and missed by up to 17 blocks instead of 1.
- **The fade damages a nearly dead ship** with a pot or sealed chamber or plates. A twin chamber, an ember and a ring just managed.
- **Six power cells fix all of them except the slam.** Twelve let every engine slam.

**A shortage of 40 seconds**, with half the power left. The number is how much thrust you kept:

| Every part... | Nobody acts | New player | Practised player | Wired to switch things off |
|---|---|---|---|---|
| Copes | 42% | 62% | 68% | 71% |
| Shuts off | 7%, all stopped | 7%, all stopped | 80% | 83% |
| Gets hurt | 38%, all broken | 88% | 96% | 100% |

- **Coping parts are safe and weak**, whoever is flying.
- **Parts that get hurt are the strongest** if someone reacts in time.
- **Parts that shut off flicker for five seconds first.** A practised player saves them, a new one is too late. Wiring always makes it. With only two seconds of flickering, no person could.
- With only a quarter of the power left, only the coping parts keep the ship moving.
- So the best ship mixes them: coping parts for what keeps you alive, and stronger ones where you can afford to switch them off.

## What is still wrong
- Landing and the shortage were tested on their own, not as part of a whole flight.
- The kinds of each way to dematerialize are only designed, not tested.

Progression test, scored by the plan's own author: 2 2 2 1 2 2 1 2 = 14.

Run: `python3 tardis-engine/lowpower_test.py` (a second).
