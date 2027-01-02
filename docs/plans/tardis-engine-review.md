# TARDIS engine: holes in the block kit

Verdict: the 20-block kit in `tardis-engine.md` copies From the Depths' parts, not what makes its machines worth
designing. The engine is close to "expand the pattern for a better engine", and the other four machines are mostly counts.

Status: review with proposals, 2026-12-27. Nothing is built and no fix is approved. Readable copy: https://claude.ai/artifact/7CPCF43HJwxZakQJwW4m5L
(change both).

## The engine: does one pattern win?
A program (`tardis-engine/engine_search.c`) looked for the most powerful engine that never overheats. Rooms are one
block deep, runs were 8 to 14 seconds, and results are the best found, not proven best.

| Room | Kit: power | Kit: power per block of room | Trial rules: power | Trial rules: per block of room |
|---|---|---|---|---|
| 5x5 | 60 | 2.4 | 72 | 2.9 |
| 10x10 | 244 | 2.4 | 160 | 1.6 |
| 14x14 | 484 | 2.5 | 160 | 0.8 |
| 25x4 | 246 | 2.5 | 108 | 1.1 |

- **Size and shape don't matter in the kit.** Every block of room gives about 2.5 power, whatever the room.
- **The recipe never changes.** Surge feeds on nearly every cell, and about half of all blocks are fins.
- **Repeating works.** One 5x10 half, copied twice, gave 238 power against 244 for a free layout. A 7x7 tile did worse:
  394 against 484. So neat packing earns something, but it is polish, not a different engine.
- **Fuel has one answer too.** Steady feeds plus a recycler on each cell reach the best possible 1.67 power per Artron,
  even in a messy layout.

## Compared with From the Depths

| What makes design matter there | In the kit |
|---|---|
| Exhaust and pipes need a path out and take space from other parts ([fuel engines](https://fromthedepths.wiki.gg/wiki/Fuel_Engines)) | Missing. Fins work anywhere in a chain |
| Parts suit different speeds: superchargers low, turbochargers high | Missing. Every part is equally good at any throttle |
| What one part does changes what the next gets ([steam stages](https://fromthedepths.wiki.gg/wiki/Steam_Engines)) | Missing. Everything just adds up |
| The machine must fit a hull, and a smaller gun [fits a ship more easily](https://fromthedepths.wiki.gg/wiki/APS) | Missing. A TARDIS can always add a room |
| Enemies shoot at it | Mostly missing. Little attacks the inside of a TARDIS |

From the Depths is not free of this either: its wiki says a fuel engine can be extended by copying a slice along the
crankshaft. The difference is that something outside the engine pushes back. One player's answer to which engine
is best was ["No such thing as 'best overall'"](https://steamcommunity.com/app/268650/discussions/0/1473095331495933099).

## Machine by machine

| Machine | Holes | Is it a design puzzle? |
|---|---|---|
| Engine | Endless fin chains; a one-block spine carries any amount of power; two recipes | A little |
| Drive | Coils go in a straight line; boosters and focus just stick on; long is fast, wide is strong | No |
| Helm | More gyro pairs, more turning | No |
| Transmission | Bigger engine, more gears: a tax, not a choice | No, except the divider |
| Dematerialiser | More crystals, more lift | No |

Two holes cover the whole ship: machines only meet through one conduit, so none gets in another's way; and nothing gives
a reason to rebuild for a different trip.

## Fixes

### Drive: coils fire on a beat (tested, works best)
All coils pulse together. A pulse only gains speed if it reaches the next coil in step; out of step, the coil slows it.
The pulse gets faster as it goes, so the right gaps keep changing. `tardis-engine/drive_timing.py` tried every layout up
to 20 blocks long:

| 20 blocks long | Exit speed at full throttle | At quarter throttle |
|---|---|---|
| A coil in every block | 0.50 | 1.18 |
| Best even spacing for full throttle | 1.98 | 1.00 |
| Best for full throttle: `C..CC.C.C.C.CC.C.CC.` | 2.80 | 1.03 |
| Best for quarter throttle: `CCC...CC..CC.CC.CC.C` | 1.75 | 1.67 |

- Adding coils blindly makes it worse, copying a gap loses, and a sprint drive differs from a gentle one.
- Short drives stay simple: at 8 blocks, an even gap is still the best at full throttle. The puzzle grows with length.
- Players must see it: each coil flashes green in step and red out of step.
- Weak spot: the best layout for a given length can be looked up online. Different throttles soften that, not remove it.

### Engine: heat needs a way out, and spines fill up (tested, helps only partly)
Each spine carries 40 power at most, heat runs through ducts to the outer wall, and fins cool only the cell they touch.
- Growing one engine stops paying at 160 power, and room shape matters.
- Small rooms favour surge feeds; larger ones do as well with steady feeds, at 1.1 power per Artron instead of 0.8.
- A repeated tile still matched the best free layout found in the larger rooms. This fixes endless growth, not creativity.

### Whole ship: outer wall is scarce (not tested)
Drive mouths and heat vents both need outer wall, so machines compete for it. This fails if extra rooms are free, so a
room has to cost something.

### Helm: where drives sit matters (not tested)
A drive off to one side twists the ship. Players balance drives around the helm, and gyros only correct what is left.

### Cut the padding
Remove gears, Zeiton tank, booster, focus and crystals until each has a real choice behind it. Fewer blocks, each with
a decision, beat 20 with none. Zeiton can stay as the oil a gearbox uses.

## Progression test
Scored by the plan's own author with `.claude/skills/progression-design` (pull request 300), in its order; 11 passes.
- Coils on a beat: 2 2 2 2 2 1 1 2 = 14.
- Heat ducts and spine limits: 2 2 1 2 1 1 1 2 = 12.
- Scarce outer wall: 1 2 2 2 2 1 1 2 = 13.
- Drive balance: 1 2 2 2 2 1 1 2 = 13.

## Next step
Suggested: try the beat drive first, as the smallest thing that can prove or sink the idea in play. A search can show that
layouts differ; only playing shows that finding them is fun.
