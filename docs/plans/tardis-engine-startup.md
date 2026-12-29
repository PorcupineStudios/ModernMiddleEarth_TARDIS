# TARDIS engine: starting it, feeding it, fuels and spreading heat

A cold engine is hard to start, and every engine is started with its own numbers. The first engines are fed by gravity, so what matters is how much you
pour. Fuels differ, and heat spreads to whatever is near, pipes included.

Status: design and simulation, 2026-12-29. Nothing is built or played. Numbers are invented, so only comparisons count. Continues `tardis-engine-loop.md`.
Readable copy: the "Starting, fuel and heat" tab of https://claude.ai/artifact/Xtq3avkMUQH4AF4rUo8R9u (change both).

## What the owner asked for (2026-12-29)
- **A complicated startup, like Barotrauma's reactor.** A practised player starts it faster by hand than plain automation does. The logic is
  complicated because everything that happens has to be taken into account. The best circuit can be on a wiki, but players must put in their own engine's numbers:
  timings and thresholds differ, like the green, yellow, red and danger zones.
- **Gravity first.** Early on only gravity and pressure feed the engine, so the amount you put in matters. Later pumps and valves raise or lower the pressure, or push fuel uphill.
- **Different fuel types**, as a way to balance.
- **Closeness matters.** The chamber needs cooling most, but hot liquid wears pipes faster than cool liquid. Either cool it before sending it on, with thermal
  sensors as in Oxygen Not Included, or cool the pipes too.

How each works below is a suggestion.

## Why starting is hard
In Barotrauma, [the sliders set a target and the needles follow at a limited speed](https://gist.github.com/w4rum/9add42727114fd335537c1dcb7b55c6e), and heat is what the fuel makes minus what the turbine takes.
A player-made controller there needs [two numbers set for each submarine](https://gameplay.tips/guides/barotrauma-better-vanilla-reactor-automation.html).

Ours comes from one rule: **a cold chamber burns badly.** Fuel it can't burn yet piles up, and when the chamber warms, all of it goes at once.
1. Close the fins and let in a little fuel.
2. Light it. Early on that is a hand crank; later a power cell can do it.
3. Feed more as the glow grows. Too much and the flame drowns; too fast and the walls crack.
4. Open the fins as it nears green, before it runs past yellow.
5. Hold it in green for a few seconds. Now it can carry a load.

A drowned chamber is drained and tried again. A cracked one is patched. A failed start never destroys the engine.

`startup_test.py`, from cold and half warm, with a full and a nearly empty tank:

| Engine | New player, valve | Practised, valve | One safe circuit for all engines | Simple circuit, own numbers | Full circuit, own numbers |
|---|---|---|---|---|---|
| Pocket | 66 s | 45 s | 76 s | 43 s | 30 s |
| Racer | 71 s | 48 s | 54 s | 34 s | 31 s |
| Steady | 127 s | 84 s | 93 s | 60 s | 53 s |
| Miser | 219 s, works 57% of the time | 250 s | 160 s | 227 s | 158 s |

- A practised person beats the circuit with safe numbers for every engine, except on the slow miser. Finding your own numbers beats both.
- **Another engine's numbers often fail.** The pocket's circuit drowns the racer, the miser and the steady engine. The miser's careful numbers work everywhere, but take
  up to two and a half times as long.
- Nothing is slowed on purpose: people and circuits read the same needles. The safe circuit is slow because it has to suit the weakest engine.
- A simple circuit of about six nodes is nearly as good as the full one of about twenty, except on the pocket and the miser. So the best circuit is not yet complicated enough to be worth its size.

## Gravity first, then valves, then pumps

| Stage | How fuel gets in | What the player watches | What it allows |
|---|---|---|---|
| 1. Hopper | Pour scoops into a hopper above the chamber. No valve | How much, and when. Fuel can't be taken back | Small engines only |
| 2. Raised tank and valve | The tank stands higher than the chamber. The higher and fuller, the harder it pushes | The valve, more open as the tank runs low | Bigger engines, if the room is high enough |
| 3. Pump | Pushes at any height, for power | A pump that stops, and pipes under pressure | Tank anywhere, even below |
| 4. Press | Pushes harder than any height could | Heat and wear | The racer and the sprinter |

With scoops, a practised player started the pocket in 65 s, the steady engine in 136 s and the miser in 338 s. New players could only start the pocket, and nobody could start the racer.
So **the first engine is a tank or hopper, a pipe, a chamber and fins. The valve is no longer needed**, only better.

## Fuels
All are Artron, treated differently, so angels and rifts still give the same Artron (decided in `tardis-power.md`).

| Fuel | How it behaves | Best for |
|---|---|---|
| **Plain** | Forgiving, never the best, always close | The first engines |
| **Bright** | Lights at once and burns fast and hot. A tank of it doesn't last, and it pits the chamber | Racer, fort, pocket, sprinter |
| **Thick** | A tank of it lasts, but it burns slowly and leaves slag. Hard to light | Miser |
| **Cool** | Weak and gentle | Steady |

`fuel_test.py` bred the six engines again on each fuel. Share of the best result for that job:

| Job | Plain | Bright | Thick | Cool |
|---|---|---|---|---|
| Fast | 90% | **100%** | 96% | 83% |
| Fuel | 75% | 60% | **100%** | 56% |
| Calm | 96% | 83% | 73% | **100%** |
| Tough | 97% | **100%** | 91% | 93% |
| Small | 93% | **100%** | 90% | 89% |
| Burst | 93% | **100%** | 71% | 86% |

In the startup test bright was quickest for every engine, and the miser couldn't be started on thick fuel at all, although thick fuel suits it best once it runs. That makes a real
two-tank trick: **start on bright, then switch to thick.** Bright wins four jobs, so it should be the hard one to make.

## Heat spreads
Blocks that touch share heat. Liquid carries it further, and the hotter the liquid, the faster the pipe wears. `heat_test.py`, one engine, 22 to 24 pipes, four blocks of fins each time:

| Where the fins are | Chamber | Hottest liquid | Wear on all pipes | Fuel tank nearby |
|---|---|---|---|---|
| At the far end | 84 | 71 | 159 | 50 |
| Right at the chamber: cool it before it leaves | 54 | 43 | 7 | 36 |
| Spread along the pipes: cool the pipes too | 74 | 62 | 52 | 48 |
| Far end, tank and detector against the chamber | 83 | 71 | 152 | 80 |

Both of the owner's answers work. Cooling before it leaves is much better here, but it needs room beside the chamber, where everything wants to be.

**A valve that holds hot liquid back makes it worse by itself.** The liquid stops, and the chamber cooks: 407 degrees instead of 145 during a burst of power. Sending it round again past the
nearest fins gave 220. It did keep the far fuel tank cooler, 49 instead of 75. So a thermal sensor is only worth it together with somewhere for the heat to go, such as a side loop with its own fins or a store of cold liquid.
That is a contraption, not a part, which fits. A side loop with fins of its own has not been simulated.

## Still open
- How a hopper is filled in flight, and whether room height is enough of a limit in prefab rooms.
- Who makes bright, thick and cool fuel, and from what.
- The startup, the fuels and the heat plan are three separate simulations. They have not run together, and the winners in `tardis-engine-loop.md` had no floor plan.

Progression test, scored by the plan's own author: startup and gravity 2 2 2 1 2 2 1 2 = 14; fuels 1 2 2 2 2 2 2 2 = 15; spreading heat 2 2 2 2 2 2 1 1 = 14.
