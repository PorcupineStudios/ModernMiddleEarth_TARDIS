# TARDIS: a sonar players build from the ground up

How players find the dangers of `tardis-dangers.md` before flying into them. Nothing is built, and no person has tried it. Lines marked **Owner** were decided or asked for by the owner.

**Owner** (2026-12-27): no ready-made ports such as "bearing of nearest danger"; the sensors should be gritty and designed from the ground up. The owner likes parts that only give raw signals,
and wants the physical blocks to matter as much as the wiring: they set the strength, accuracy and greatest distance.

## The blocks

| Block | What it does | What more of it costs |
|---|---|---|
| **Emitter** | Sends a pulse. More of them make it louder | Power for every pulse, and living things hear it |
| **Dish plate** | Part of the dish. The dish's **width** narrows the beam; its **area** hears fainter echoes | Weight: a heavy dish turns slowly |
| **Receiver** | In the middle of the dish. Out: Level, how loud it is right now. Nothing else | One a dish |
| **Turntable** | Turns what stands on it. In: Angle | Speed falls with the dish's weight |

- **Strength** is emitters. **Accuracy** is width. **Greatest distance** is emitters times area, and twice the distance takes four times the blocks.
- **Shape matters**: a wide, low dish is exact; a tall, narrow one hears as far but can't tell where. A bigger dish isn't simply better, since it is slow to turn and hears one narrow slice at a time.
- **Noise**: pumps, chambers and the drive are loud. A dish beside the engine hears less than half as far. Cork behind it, or a place at the far end of the ship, helps.
- **Pitch** is a number wired into the emitters. Low pitch goes far but blurs; high pitch is exact but fades. Each danger answers differently, so comparing pitches tells what it is.

Real sonar has the same trades: a narrow beam at a low pitch [needs a large array, and low pitch carries much further](https://man.fas.org/dod-101/navy/docs/fun/tass.htm). In Barotrauma [active sonar draws creatures, listening doesn't](https://www.barotraumagame.com/wiki/Sonar).

## What players make of a raw level

| They want | They wire |
|---|---|
| Distance | A Stopwatch started by the pulse, stopped when the level goes Above a number. Pulses go 1,000 blocks a second, so 500 blocks away answers after a second |
| How bad it is that way | Turn the level up as the echo gets older (times the time squared) and add it all up |
| Direction | The turntable's angle when the level was highest, or which of several dishes hears most |
| Kind | Two or three pitches, compared |
| Movement | This sweep against the last, in a Memory Bank |
| When a danger's beat falls | A dish that only listens. It can time the shield |
| A lure | An emitter far from the engine, shouting at whatever lives there |

All of these use nodes that exist in pull request 303. There is no radar node.

## Does it work?
`tardis-engine/sonar_test.py`, 36 trips with a circuit steering by the quietest direction, against flying straight:

| Sonar | Blocks | Beam | Hears | Danger, map with lanes | Danger, first map |
|---|---|---|---|---|---|
| One small dish ahead, turn away when it hears something | 3 | 120° | 170 | -4% | **+34%** |
| Three small fixed dishes | 15 | 40° | 270 | -51% | -32% |
| Ring of seven | 35 | 40° | 270 | -64% | -37% |
| The same ring beside the engine | 35 | 40° | 110 | -35% | -28% |
| Wide dish on a turntable, 5 by 1 | 9 | 24° | 430 | -62% | -31% |
| The same at a high pitch | 9 | 12° | 320 | -69% | -38% |
| The same at the middle pitch, flying at half speed | 9 | 24° | 430 | -71% | -39% |
| Tall dish on a turntable, 1 by 5 | 9 | 120° | 430 | -5% | +4% |
| Big dish, 5 by 3 | 19 | 24° | 640 | -53% | -21% |
| Huge dish, 9 by 5 | 53 | 13° | 1,200 | -27% | -9% |
| Knowing everything within 500 blocks | | | | -77% | -42% |

**The map with lanes is not yet approved by the owner.** The first one was 57% danger, in specks no ship can thread; this one is 33%, in fewer and larger places.

What it shows:
1. **It works**, and better on a map with lanes.
2. **The huge dish is one of the worst.** It hears furthest and turns too slowly. Bigger isn't better.
3. **The wide dish may be too good**: with 9 blocks it does as well as a ring of 35 that uses eight times the pulse power. The ring should have something of its own, such as catching storms that move.
4. **One dish and a warning light hardly helps.** Swerving blindly leads into the next danger. The smallest useful sonar compares two or three directions, which a person can do from three needles without any logic.
5. **Slowing down to listen pays.**
6. **Steering for the first echo fails**: it dodges well but wanders, and seven trips in ten never arrive. Adding up the whole echo works. The ring still lost its way on 3 trips of 36.

At first pulses went 400 blocks a second, and turning dishes were useless: the ship had flown past before the sweep was done.
Not tested: pitch as a way to tell dangers apart, moving storms, currents pushing the ship, creatures, a person at the controls.

A round radar picture needs a new kind of screen. Until then, a row of lamps or needles, one a direction, shows the same.
Progression test, scored by the plan's own author: 2 2 2 2 2 2 2 1 = 15.
