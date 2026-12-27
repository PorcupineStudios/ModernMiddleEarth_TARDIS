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

| Sonar | Blocks | Beam | Hears | Danger, map as it is | Danger, map without specks |
|---|---|---|---|---|---|
| One small dish ahead, turn away when it hears something | 3 | 120° | 170 | **+34%** | -3% |
| Three small fixed dishes | 15 | 40° | 270 | -32% | -41% |
| Ring of seven | 35 | 40° | 270 | -37% | -48% |
| The same ring beside the engine | 35 | 40° | 110 | -28% | -26% |
| Wide dish on a turntable, 5 by 1 | 9 | 24° | 430 | -31% | -39% |
| The same, flying at half speed | 9 | 24° | 430 | -39% | -57% |
| Tall dish on a turntable, 1 by 5 | 9 | 120° | 430 | +4% | -9% |
| Big dish, 5 by 3 | 19 | 24° | 640 | -21% | -44% |
| Huge dish, 9 by 5 | 53 | 13° | 1,200 | -9% | -17% |
| Knowing everything within 500 blocks | | | | -42% | -66% |

What it shows:
1. **It works**, and none of them wins at everything. The ring reacts fastest but uses about seven times the pulse power of the wide dish, which is a quarter of the blocks.
2. **The huge dish is one of the worst.** It hears furthest and turns too slowly. Bigger isn't better.
3. **One dish and a warning light doesn't help.** Swerving blindly leads into the next danger. The smallest useful sonar compares two or three directions, which a person can do from three needles without any logic.
4. **Slowing down to listen pays.**
5. **Steering for the first echo fails**: it dodges well but wanders, and three trips in four never arrive. Adding up the whole echo works.
6. **The map is too crowded.** 57% of it is dangerous in some way, in specks no ship can thread. Without specks it is 43% and the same sonars do better. The map should have fewer, larger dangers.

At first pulses went 400 blocks a second, and turning dishes were useless: the ship had flown past before the sweep was done.
Not tested: pitch as a way to tell dangers apart, moving storms, currents pushing the ship, creatures, a person at the controls.

A round radar picture needs a new kind of screen. Until then, a row of lamps or needles, one a direction, shows the same.
Progression test, scored by the plan's own author: 2 2 2 2 2 2 2 1 = 15.
