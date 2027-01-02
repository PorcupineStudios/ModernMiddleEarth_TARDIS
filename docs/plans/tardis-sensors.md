# TARDIS: the detector

How players find the dangers of `tardis-dangers.md` before flying into them. It was called the sonar until 2026-12-28. Nothing is built, and no person has tried it.

**Owner** (2026-12-27): no ready-made ports such as "bearing of nearest danger"; players design their sensors from the ground up. The physical blocks matter as much as the wiring: they set strength, accuracy and greatest distance.

## Ports
**Owner** (2026-12-28): these ports, each on the part it belongs to. The last column is a suggestion.

| Part | Port | What it does | Suggested detail |
|---|---|---|---|
| Emitter | **Power** in | Feeds it | More emitters or more power reach further. Turning the power down is useful too |
| Emitter | **Activate** in, on/off | Sends the signal. Depending on the block it can only pulse, or be held on | The pulse emitter comes first |
| Swivel | **Heading** in, 0 to 360 | Which way to ping | A heavy detector turns slowly |
| Scope | none early; **Angle** in on the late one | How wide it looks. Early scopes have one fixed angle and are swapped by hand | The same signal squeezed into a narrower scope reaches further |
| Filter | none early; **Filter** in on the late one | What it may hear. Early filters are blocks placed on the detector | The late block holds several filters and has an on/off wire for each |
| Receiver | **Detection** out | 0, then flashes 1 when the signal comes back | Receiver plates around it hear fainter signals, so reach grows |

- **Owner**: what it hit is unconfirmed. With filters on, players know only that it is one of the allowed signals, not which.
- There is no loudness output any more. The older design, where the receiver gave a level, is dropped.
- **One pulse, one flash**: the first thing that the filters let through sends the signal back, and what is behind it stays hidden. A thing that is filtered out lets the signal pass (suggested).
- **Held on**, Detection stays 1 while anything is within reach. That is instant, but says nothing about how far (suggested).
- **Harmless things flash too** (suggested): drifting wreckage, calm eddies. That is what makes an unfiltered detector jumpy and a filter worth having.
- **Twice the reach** takes four times the emitters or plates, or a quarter of the scope. Machines nearby drown faint signals, so a detector beside the engine reaches less far.

Real sonar has the same trade: a narrow beam at a low pitch [needs a large array](https://man.fas.org/dod-101/navy/docs/fun/tass.htm).

## What players make of one flash

| They want | They build |
|---|---|
| Is something there? | A button on Activate and a lamp on Detection |
| Distance | A Stopwatch from Activate to Detection. Half the time, times the signal's speed, which players have to measure first (below). By hand: count, as with thunder |
| Distance without a stopwatch | Hold it on and turn the power down until the light goes out |
| Direction | The heading at the moment of the flash. As exact as the scope is narrow |
| The edge of a danger | Turn until the flash stops |
| Which danger it is | One filter at a time takes up to 8 more pulses for nine dangers. Opening half of the filters, then half of those, takes 4 |
| What is behind it | Take out the filter for the thing in front |
| Movement | The same heading again, and the two times compared in Memory |
| A map | Heading and distance of every flash, kept in a Memory Bank |

Pull request 303 has these nodes. There is no radar node.

**The first one**: an emitter, a receiver, a fixed scope and a swivel, with a dial on Heading, a button on Activate and a lamp. Ping ahead; if it flashes, turn the dial until it doesn't, and fly there. No logic at all.
This replaces the three needles, which compared loudness.

## Speed of the signal
**Owner** (2026-12-28, by voice): the signal always travels at the same speed; currents don't change it. The game never says what it is. Players work it out by timing a ping at something whose distance they know, so a fixed, harmless landmark stands near the start.
1,000 blocks a second is the test number.

The ship moves while the signal is out, so distances come out slightly wrong. **Owner**: leave that in. Simple contraptions hardly notice, and precise ones have to correct for it. Something 1,000 blocks ahead reads 980 at 20 blocks a second and 909 at 100;
by the time of the flash it is really 961 and 818 away.

## The changing scope: homing in
**Owner** (2026-12-28, by voice): its purpose is finding hidden or moving destinations. Look wide, narrow step by step, and end with the exact heading. An exact heading is a fair reward, since the scope is expensive and the search is hard to build. What those destinations are is open.

The search is made by players from Memory and the flash, which works as the clock of the loop. There is no loop node, so nobody can slow a server down with one. If nothing comes back the search stops, and players build their own timeout. That is intended.

1. Memory holds a direction and an angle. Ping one half of that angle.
2. A flash: it is in there. Keep that half and go to 1.
3. No flash before a Delay runs out: ping the other half.
4. Nothing there either: it moved. Widen, and go to 1.

`tardis-engine/homing_test.py`, 200 searches each for something 1,000 blocks away, down to 4°, waiting 3 s for a flash (16 emitters and plates):

| Detector | Standing still | Pings | Moving 5 blocks/s | Moving 15 blocks/s |
|---|---|---|---|---|
| Scope that changes | 39 s | 10 | found 98% | found 51% |
| One fixed scope of 4° | 163 s | 47 | 62% | 20% |
| Two detectors, 60° and 4° | 57 s | 12 | 100% | 40% |
| Three detectors, 60°, 16° and 4° | 47 s | 9 | 100% | 50% |

- **The changing scope has its job now**: four times as quick as sweeping with a narrow one, and one detector does what otherwise takes three.
- **The timeout is part of every search, not a rare case.** Half of the time the half you try first is empty, so without a timeout nearly every search stops within a ping or two. The wiring should teach this early.
- **How long to wait is a real choice**: 10 s instead of 3 takes 64 s instead of 39; 1 s is shorter than the way there and back, and never finds anything.
- **It needs a big detector.** The first look is wide, and a wide scope reaches least: with 4 emitters and plates it never found it. So size, which only hurt when dodging, pays here.
- **It needs a filter** for what it looks for, or it homes in on the first piece of wreckage (not tested).
- Fast things are lost half of the time by this simple search. That leaves room for better ones.

Early on, players look a few ways with wide, basic scopes and simply turn aside. Later they put a short-range set for emergencies next to a long-range one.

**Turned down by the owner** (2026-12-28): pings that attract hunters, because that punishes detecting too much; solid walls in the vortex, because there would be coordinates nobody can land at. Not keen on walls of current or of danger either.
**Only an idea**: ships such as Daleks or Cybermen that move through the vortex and sense the TARDIS.

## Does it work?
`tardis-engine/detector_test.py`, 36 trips against flying straight, on the map with lanes (33% danger). "By hand" looks at the course first and searches to both sides only when that isn't free. "Swinging" is a circuit that sweeps all the time.

| Detector | Blocks | Scope | Reach | Danger met | Trip length | Arrived |
|---|---|---|---|---|---|---|
| By hand, no filters | 5 | 60° | 200 | -11% | 1.65 | 100% |
| By hand, danger filters | 5 | 60° | 200 | -48% | 1.38 | 97% |
| The same, held on | 5 | 60° | 200 | -56% | 1.46 | 100% |
| By hand, stronger | 7 | 120° | 283 | **+17%** | 1.79 | 94% |
| By hand, stronger | 7 | 60° | 400 | -10% | 1.68 | 100% |
| By hand, stronger | 7 | 20° | 693 | -49% | 1.43 | 97% |
| By hand, stronger | 7 | 8° | 1,095 | -56% | 1.32 | 100% |
| By hand, half speed | 7 | 20° | 693 | -68% | 1.47 | 94% |
| By hand, scope that changes | 7 | 60°, then 20° | 693 | -45% | 1.39 | 100% |
| By hand, huge | 19 | 20° | 2,771 | **+42%** | 1.81 | 89% |
| Swinging | 7 | 20° | 693 | -63% | 1.21 | 100% |
| Swinging, no filters | 7 | 20° | 693 | -45% | 1.31 | 97% |
| Swinging, half of the filters | 7 | 20° | 693 | -37% | 1.14 | 100% |
| Three fixed | 18 | 40° | 490 | -71% | 1.45 | 92% |
| Seven fixed | 42 | 30° | 566 | -79% | 1.46 | 92% |

1. **One flash is enough.** The best design here avoids more than the best one that heard loudness did (79% against 64%), because the circuit was rebuilt: it takes the way nearest the goal that is free for 180 blocks, not the freest way. The two tests count a trip lost at different lengths, so compare them loosely.
2. **Filters matter most early.** Without them the starter turns away from harmless things into real danger.
3. **A wide scope with a long reach is worse than none.** It always flashes at something. Long reach needs a narrow scope.
4. **Too much detector hurts**: slow to turn, and it waits for signals from far away. Turning the power down should fix the second part (not tested).
5. **Asking for more free space makes long detours**: at 400 blocks, trips double and up to a third never arrive.
6. **For dodging, the changing scope is no better** than a fixed 20° one. Its job is homing in, above.
7. **Fixed ones buy speed with blocks and power**: seven use four times the power of the swinging one.

On the first map (57% danger, in specks) every hand-turned detector made things worse (+13% to +111%), and seven fixed saved 32%. The detector needs the map with lanes, **which the owner has not approved yet**.

Not tested: several flashes from one pulse, telling dangers apart in flight, moving storms, currents pushing the ship, creatures, a person at the controls. Harmless things filled 8% of the calm water, a guess.

Progression test, scored by the plan's own author: 2 2 2 2 2 2 2 1 = 15.
