# TARDIS whole ship: one engine feeding a pusher and a turner

The engine only makes power. The pusher and the turner only take it. Here the shared engine from `tardis-one-engine.md` is connected to the ten machines from `tardis-moving-webs.md`, and the three fly whole trips together.

Status: design and simulation, 2026-12-30. Nothing is built or played. Every number is invented, so only comparisons count. Every trip here starts with a warm engine. `tardis-cold-start.md` flies them from cold, and other engines win. The searches below were flown before plates had a price (`tardis-plates-price.md` has the newest ones).

## How they are connected
Every moment, the pusher and the turner say how much power they want. The engine gives what it can. If that is less than they asked for, both get weaker. Nothing decides for the player who goes short.

Three things travel back to the engine:
- **Sudden changes.** A machine that starts or stops asking changes how hard the engine has to work, faster than some engines can follow.
- **Shaking.** A rough pusher shakes the frame, and so the engine's bearings.
- **Speed.** A vortex wheel sits in the same vortex the ship flies through. It gets more spin at speed, and slows the ship down.

## Follow one: the engine that is only safe going straight
A small ember with a small vent on its boiler feeds a strong coil. It flies a straight trip without trouble. Then it flies the same kind of trip with stops. When the coil shuts off, the ember keeps glowing, the steam has nowhere to go, and the boiler bursts.

Each row starts again from that ship and changes one thing.

| | Stop and go | Loudest moment |
|---|---|---|
| As it is | **boiler bursts after 56 s** | |
| Boiler half as big again | bursts after 59 s | |
| More cooling | bursts after 55 s | |
| Bigger turbine | bursts after 56 s | |
| Heavier flywheel | bursts after 56 s | |
| Brake on the shaft | bursts after 57 s | |
| Smaller ember | bursts after 65 s | |
| Ring to store power in | bursts after 74 s | |
| Pilot eases off over 15 s | bursts after 61 s | |
| **Bigger vent on the boiler** | arrives in 221 s | 42, everything outside hears it |
| **Screw instead of the coil** | arrives in 215 s, on less than half the fuel | 7 |
| **A coil built to be thrifty** | arrives in 300 s | 3 |

The trouble is steam with nowhere to go. So it can be cured at the engine (let the steam out) or at the pusher (never ask for so much at once). Making other parts bigger only buys seconds.

The same trip and the same coil, with other engines:

| | Arrives in | Fuel | Loudest moment | Wear |
|---|---|---|---|---|
| Burner on a turbine | 223 s | 1529 | 7 | 0.2 |
| Burner with an exhaust boiler | 232 s | 964 | 2 | 0.3 |
| Ember and burner | 222 s | 585 | 15 | 0.5 |
| Big ember, with the bigger vent | 221 s | 251 | 42 | 0.7 |
| Small ember and a ring | 241 s | 237 | 9 | 0.4 |
| Wheel and plates | 402 s | 2,248 | 1 | 0.7 |
| Plates alone | 260 s | 1,485 | 1 | 0.7 |

They nearly all arrive together, apart from the wheel, which holds the ship back. What differs is what the trip costs and who hears it.

## Which ship for which trip
Four searches through ships of at most 130 blocks: six engines in three sizes, with 25 pushers and 20 turners bred for different things. Each search flew 1,255 to 1,560 trips and kept improving the best.

| | Fastest | Least fuel | Quietest to the ear | Lasts longest |
|---|---|---|---|---|
| **Straight** | burner, vent, any turner: 193 s | wheel and plates, screw, hook | ember and ring, coil | burner, kicker |
| **Winding** | burner, vent or screw, gyro: 163 s | ember and ring, coil or screw, hook | ember and ring, coil | burner, coil, gyro |
| **Zigzag** | burner, vent or screw, gyro: 147 s | ember and ring, coil, hook | ember and ring, coil | burner or exhaust boiler, coil, vane |
| **Stop and go** | burner, vent or screw: 201 s | ember and ring, coil or screw, hook or vane | ember and ring, coil | burner or exhaust boiler, coil |
| **Hide and run** (creep, wait, then sprint) | burner, vent, hook: 121 s | ember and ring, screw, hook | wheel and plates, coil, but it takes over 9 minutes | burner or exhaust boiler, coil, hook |

Speed costs a lot. The fastest straight trip burns 4,420 fuel in 193 s. The thriftiest takes 306 s and burns 91.

So **the route mostly decides the pusher and the turner, and what you want from the trip decides the engine**.

## Quiet to whom?
The ember and ring is the quietest to the ear, but the ring can be found with a detector, even while the ship is parked. These are the loudest moments of a typical flight, and ten minutes of waiting.

| | Sound | Heat | Light | Detectors | Fuel burned waiting |
|---|---|---|---|---|---|
| Burner on a turbine | 9 | 2 | 0 | 0 | 3,150 |
| Burner with an exhaust boiler | 4 | 4 | 0 | 0 | 1,326 |
| Big ember | 9 | 4 | 0.4 | 0 | 315, and it keeps venting |
| Small ember and a ring | 5 | 6 | 0.4 | **5** | 117 |
| Wheel and plates | 3 | 1 | 0 | 1 | none |
| Ember and burner | 7 | 7 | 0.4 | 0 | 332 |

Hiding from something with good ears and hiding from something with a detector take different ships.

## What is still weak
- **The small ember and ring is too good when it starts warm.** It wins on fuel and on sound on almost every route, and it was the best all-round ship on four of the five routes in both searches that looked for one. It needs a real price. Detectors are one, and cold starts are the other: counting the start, it wins on fuel once in ten and stays best for long, quiet trips (`tardis-cold-start.md`).
- **The big ember, the exhaust boiler and the ember with a burner rarely win.** They come second at many things. The exhaust boiler lasts almost as long as the plain burner on about half the fuel, so it may still be a favourite.
- **Engines hardly change how fast you arrive.** Apart from wheel and plates, most reach 80% or more of the best speed on most routes.
- **Sails lose on every trip with turns or stops.** They only did well going straight.
- **The searches don't agree on everything.** The same kinds of ship come back, but the fastest straight trip was 193 s in two searches and 201 s and 208 s in the others. There may be better ships nobody found.
- **Nothing breaks halfway through and gets repaired.** There is no danger from outside and no crew.

Progression test, scored by the plan's own author: 2 2 2 1 2 2 1 1 = 13.

# Running it
In `tardis-engine/`:
- `whole_ship.py swap` prints the story above, in seconds.
- `whole_ship.py table` flies every engine with every pusher and turner, about five minutes on four cores.
- `whole_ship.py search 0` looks for the best ships, about ten minutes. Another number gives another random start.
- `whole_ship.py machines` breeds the 25 pushers and 20 turners again into `whole_ship_machines.json`.
