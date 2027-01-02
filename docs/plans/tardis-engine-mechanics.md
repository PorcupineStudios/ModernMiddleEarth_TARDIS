# TARDIS engine: deep mechanics from real machines and games

Real machines are hard to design because each part changes what the next part needs. That is what the 20-block kit lacks.
Two rules from real machines beat "copy the pattern" in a layout test: engine stages that must grow, and drive coils in
step with lenses between them. A third, shafts that shake at certain speeds, limits size and rewards care.

Status: research and proposals, 2026-12-27. Nothing is built or approved. Follows `tardis-engine-review.md`.
Readable copy: https://claude.ai/artifact/XHQzbkMd5VUkshnVouhPT7 (change both).

## What makes real machines hard

| Machine | The hard part | What it would feel like to build |
|---|---|---|
| [Particle accelerator](https://cas.web.cern.ch/sites/default/files/lectures/darmstadt-2009/vretenar-la.pdf) | Everything runs on one beat, so sections must get longer as the particle speeds up: 68 mm to 264 mm in one machine at CERN. Pushing also spreads the beam, so magnets must squeeze it back, most often where it is slow | No two sections alike; pushing and focusing fight for space |
| [Coilgun](https://en.wikipedia.org/wiki/Coilgun) | A coil left on too long pulls the shot back, and past a limit more current is mostly waste | Timing beats raw power |
| [Compound steam engine](https://en.wikipedia.org/wiki/Double_expansion) | Steam is used several times. Each cylinder must be bigger than the last, because the steam has less pressure left. Coal use fell from 2 to 2.5 lb per horsepower-hour to about 1.5 | Every stage is sized by the one before |
| [Steam turbine](https://en.wikipedia.org/wiki/Compounding_of_steam_turbines) | One stage would have to spin at about 30,000 rpm, so the drop is split across many | More stages is calmer, but longer |
| [Ship engine shaft](https://hrcak.srce.hr/file/412046) | A long shaft shakes hard at certain speeds. They are marked on the dial and crews pass through them quickly. [Designers move them](https://rotorlab.tamu.edu/me459/NOTES%209%20TPS%20lectures%20on%20torsional%20vibrations/1977%20Turbo%206%20Torsional%20Vibes%20-%20Eshleman.pdf) by changing weight or stiffness | Every build has bad speeds you learn or design out |
| [Four-cylinder balancing](https://en.wikipedia.org/wiki/Double_expansion) | The big last stage is split in two, one at each end, so the engine doesn't shake itself | Where a part sits matters, not only that it is there |
| [Tuned exhaust](https://en.wikipedia.org/wiki/Tuned_pipe) | The pipe's shape sends a pressure wave back at the right moment; the wrong outlet size loses power or overheats the engine | A pipe's length is a tuning choice |

## What the games teach

| Game | What players work out | Lesson for us |
|---|---|---|
| [Barotrauma](https://gist.github.com/w4rum/9add42727114fd335537c1dcb7b55c6e) reactor | Heat is what the fuel makes minus what the turbine takes. It must stay between 30% and 70% while output matches demand, and both needles lag | Two linked controls with a delay make a skill |
| [Children of a Dead Earth](https://childrenofadeadearth.boards.net/thread/3645/effective-reactor-design) reactors | One player's cool design (1000 K) is over 30% efficient but needs bigger radiators and weighs about 50% more. Their hot one (2500 K) is about 16% efficient | Hot and small, or cool and thrifty: a real choice |
| [Oxygen Not Included](https://ahembree.github.io/guidesnotincluded/thermo-aquatuner-steam-turbine-cooling-loop/) steam turbine | It needs steam above 125 °C but stops if it gets above 100 °C itself | A machine can need heat and fear it |
| [Opus Magnum](https://www.pcgamer.com/uk/perfectly-solving-opus-magnums-puzzles-is-impossible-but-thats-ok/) | Speed, size and cost pull apart, so no machine wins all three | Score builds on several things at once |
| [Stormworks](https://steamcommunity.com/app/573090/discussions/0/4411921213486560574) engines | Cooling flow, air and fuel mix, and gearing. Players in one thread advise adding cylinders and running slower | Even good games fall back to "add more" |
| [Automation](https://discourse.automationgame.com/t/engine-design-guide-complete-ish/25112/2) engines | Knock limits compression and boost; stress limits torque; revs are limited by the valves | Several limits, and each fix costs something |
| [RotaryCraft](https://reikakalseki.github.io/minecraft/mods/rotarycraft) | Torque against speed, and shafts that snap. A player there said it would be simple ["if people understood what a moment was"](https://forum.feed-the-beast.com/goto/post?id=674739) | Show it moving; never need a physics lesson |
| [NuclearCraft](https://ftb.fandom.com/wiki/Fission_Reactor) reactors | Every cooler has its own neighbour rule, such as tin only between two lapis coolers | A warning: people use [a generator](https://robak132.github.io/NC-Calculator) to solve it |

## What was tested
`tardis-engine/mechanics_test.py` searched small layouts under simple versions of three rules. The numbers are invented,
so only the comparisons matter.

### Staged engine
Hot Artron passes through several chambers in a row. Each takes some pressure, so the next must be bigger.

| Engine | Chamber sizes, in cells | Power at full | Power at quarter | Power per fuel |
|---|---|---|---|---|
| One chamber | 4 | 61 | 14 | 0.95 |
| Two equal chambers | 4, 4 | 59 | 12 | 0.92 |
| Best with 12 cells | 4, 8 | 105 | 13 | 1.64 |
| Best with 24 cells | 4, 6, 14 | 125 | 6 | 1.95 |
| Best with 36 cells | 4, 8, 19 | 129 | 0 | 2.02 |

- Copying a chamber gains nothing. Growing the next one gives about 70% more power from the same fuel, and a third
  chamber doubles it.
- Going from 24 to 36 cells adds only 3%, and the big engine is useless at low throttle. An engine for steady output and one for bursts differ.
- It only works if a core supplies limited flow; without that, one huge chamber wins. Copying the whole engine with a
  second core still works, so cores must be scarce.

### Drive with coils in step, and lenses
Each coil also spreads the pulse, most when it is slow. A lens squeezes it back but takes a block. `C` coil, `L` lens.

| 12 blocks long | Layout | Speed at full | Speed at quarter throttle |
|---|---|---|---|
| Best repeated pattern | `CLCCLCCLCCLC` | 2.00 | 0 (pulse lost) |
| Best for full | `CL.CCLC.C.C.` | 2.35 | 0 (pulse lost) |
| Best for quarter | `CCL...CCL.CC` | 0 (pulse lost) | 1.43 |
| Best all-round | `CCL.CLCCL..C` | 2.04 | 1.32 |

Lenses crowd the slow end and thin out towards the exit, as in real accelerators. At 6 blocks a repeated pattern still ties
for best, so small first drives stay easy.

### The same drive in whole numbers
**Turned down by the owner on 2026-12-27**, who wants a different style of mechanic. Kept as a record; do not build it.

The owner asked for it to be fun and to make sense from pure logic, so the fractions became counting. The readable copy has
seven puzzles with these rules and a free build:
1. The pulse hops once per beat, and its speed is how many blocks it hops. The throttle sets the first hop: 1, 2 or 3.
2. Land on a coil: 1 faster. Fly over a coil: 1 slower, never below 1.
3. Land on a lens: same speed, squeezed narrow. After three coils the pulse needs a lens before the next, or it is lost.

`tardis-engine/hop_search.c` tried every layout. One drive that leaves at 4 or more on all three throttles, in 15 blocks:
128 of 14,348,907 layouts work, none is a repeated pattern, and the smallest is `C.C.CL.C..CL..C`. Of the seven puzzles,
repeated patterns solve only the first and the fourth. Not yet played by a person.

### Shaft that shakes
- Longer is worse: the widest smooth band shrank from 4 turns a second with 3 cells to 0.75 with 8.
- A flywheel's place matters. With 8 cells, two flywheels gave a band 1.25 wide in the best spots and almost none in the worst.
- The best spots were evenly spread, so this limits size and rewards care, but is not a puzzle by itself.

## What each machine could become

| Machine | Borrowed from | What the player designs | Tested |
|---|---|---|---|
| Engine | Compound steam engine | Chambers that grow in the right steps; hot and small, or cool and thrifty | Stages yes, heat choice no |
| Drive | Particle accelerator | Gaps and lenses for the throttle they fly at | Yes |
| Transmission | Ship shafts, RotaryCraft | A gear ratio and flywheels that keep the shaft out of its shaking speeds | Shaking yes, ratio no |
| Helm | Four-cylinder balancing | Where drives and heavy parts sit; gyros fix only what is left | No |
| Dematerialiser | Barotrauma reactor | No layout puzzle: warm it up and hold it in its band while power swings | No |

**The link that ties them together (not tested):** the engine's shaft turns the drive's beat. Changing the engine moves
the beat, so the gears or the coils must be retuned. A better engine then asks a new question instead of adding a number.

## Keeping it gritty, not tedious
- See it, don't calculate it: coils flash in or out of step, chambers show pressure on a gauge, shafts visibly shake.
- A bad build runs badly. It doesn't explode without a warning first.
- A small first ship works with almost any layout.
- A test stand runs a machine without flying it.

## Progression test
Scored by the plan's own author with `.claude/skills/progression-design` (pull request 300), in its order; 11 passes.
- Staged engine: 2 2 2 2 2 2 1 2 = 15.
- Drive with coils in step and lenses: 2 2 2 2 2 2 1 2 = 15.
- Shaking shaft with gears: 2 1 2 2 2 2 1 2 = 14.
- Balance around the helm: 1 2 2 2 2 1 1 2 = 13.
- Dematerialiser kept in its band: 2 2 1 2 2 1 1 1 = 12.

## Limits
The accelerator and shaft notes come from lectures and engineering papers, the other machines from Wikipedia, and the games
from guides and forum posts, not from playing them. A search shows that layouts differ, not that they are fun.
