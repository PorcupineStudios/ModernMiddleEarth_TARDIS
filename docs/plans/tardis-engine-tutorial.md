# TARDIS engine: build tutorial

How a player builds the shared engine (`tardis-one-engine.md`) block by block, Doctor Who version. The picture version is a private page the owner has.

Status: design and simulation, 2026-12-31. Nothing is built or played. The numbers are invented, so only comparisons count.

## Proposed, not decided
- The loop runs on **mercury**, not water. The boiler becomes the **fluid link** and the dynamo the **dynamorphic generator**. The numbers are still the ones used for steam. The steam boiler stays with the Create version.
- Block sizes, part looks, and the six joining rules below. The simulation knows sizes and what is connected, not where blocks stand.
- Damp is mercury mist. Erosion is fast wear from quick vapour, corrosion is slow rot from dirty mercury.

## Joining rules
1. **Heat**: the glowing face touches the link's copper plate.
2. **Vapour**: from the lid of the link to the top of the first rotor stage.
3. **Shaft**: one straight line, a bearing at each end of the rotor.
4. **Return**: the loop closes, cooler to the bottom of the link.
5. **Width**: the narrowest block counts for the whole pipe.
6. **Power**: thick power wire only. Signal wires carry readings and levers.

## Build order, with a run after each part
| Step | Run | Result |
|---|---|---|
| Ember, then link | sealed, shutters open | bursts after 28 s |
| Shaft, generator, vapour pipe | no cooler | melts after 11 s |
| Cooler | 1 panel, 4 panels | melts after 67 s, steady at 1.6 power |
| Vent | nobody wants the power | without: bursts 8 s later. With: holds, 15 times louder |
| Desk, crank | | can be started from cold |
| Filter, mounts, dryer | dirty ember; bent shaft | clogs after 27 s without, 54 s with; shakes loose after 54 s without, never with |
| Ring, coupler, chiller | 12 s pull at 3.8 | 3.7 instead of 2.2, but **one wire burns through in 6 s**; two are fine |

## What the size tests show
- The weak point moves: a ring makes the engine stronger and its wire the first thing to burn.
- Two cooler panels break nothing. The engine chokes and gives no power.
- A half-width pipe survives a pull and wears through after it. A ring a fifth of the size lets go after it too.
- Doubling the ember changes almost nothing at this power, because the shutters close further.
- Pressure, spin and thermal shock break a part within 8 seconds, too fast for a crew that needs 3 seconds after the red gauge. A circuit that reacts at once saves all three. The other seven can be saved by hand.

`tardis-engine/tutorial_runs.py OUT.json` prints every run and writes the traces the page draws (about 15 seconds).
