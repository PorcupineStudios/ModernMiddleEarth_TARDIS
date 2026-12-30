# TARDIS engine: one system, not five engines

There are no engine types. There are sources, machines and stores, and every one of them shares the same eight values. What kind of engine you have is decided by what you connect to what.

Status: design and simulation, 2026-12-29. Nothing is built or played. The numbers are invented, so only comparisons count. This replaces the five separate engines in `tardis-engine-chamber.md` and `tardis-engine-webs.md`; their details (soot, ash, blade angle, tuning) can come back as behaviour of single parts.

The engine only makes power. Pushing and turning are other systems that use it (`tardis-moving.md`).

## What you connect
| | Parts |
|---|---|
| **Make something** | burner (heat), ember (heat), plates (charge), vortex wheel (spin) |
| **Turn one thing into another** | boiler (heat to pressure), turbine (pressure to spin), dynamo (spin to charge) |
| **Hold something back** | boiler room (pressure), flywheel (spin), ring (charge) |
| **Get rid of it** | cooler, vent outside, vent into the hull, dummy load |

## Eight values
| Value | Too much of it | What it does to the others |
|---|---|---|
| **Heat** | melts the cooler, seizes bearings | weakens metal, so it bursts at lower pressure |
| **Pressure** | bursts boilers and pipes | makes steam hotter, drives more flow |
| **Spin** | the turbine throws its blades | brings the burner more air, shakes more |
| **Charge** | burns wires, makes the ring let go | warms the bearings |
| **Flow** | wears pipes thin | tears off metal, which becomes grit |
| **Grit** | clogs coolers and filters | coats the cooler, so heat climbs |
| **Shaking** | loosens bearings and seals | loose seals leak steam, bearings warm up |
| **Sudden temperature change** | cracks the boiler | comes from cold water on hot metal |

Pressure and heat are tied as they are in a real boiler: the higher the pressure, the hotter the steam. Hotter steam gives more power from the same fuel, so running close to the limit is tempting.

## The same parts, six different engines
| Connected like this | Most power it can hold | Fuel per power | Biggest 10-second jump from half power | Load suddenly gone |
|---|---|---|---|---|
| **Burner on a turbine** | 3.6 | 4.7 | to 3.0 | shrugs it off |
| **Smaller burner, exhaust boils steam for a second turbine** | 2.8 | 3.3 | to 2.9 | shrugs it off |
| **Big ember, big boiler, small vent** | 5.2 | 0.7 | to 4.1 | **boiler bursts in 10 seconds** |
| **Small ember and a ring** | 2.8 | 0.8 | to 4.4, far past what it can hold | vents, 15 times louder |
| **Vortex wheel, plates and a dummy load** | 4.1 | 1.1 | to 2.7 | the dummy load takes it: silent, a little heat |
| **Small ember, burner for the peaks** | 4.3 | 2.2 (1.4 when cruising) | to 4.0 | vents, 4 times louder |

Real plants split the same way. A gas turbine alone is about [30 to 35% efficient and starts in minutes; with a steam turbine on its exhaust it reaches 55 to 60% but is slower](https://uta.pressbooks.pub/poweringlargeloads/chapter/5-natural-gas-generators/). [Warships pair diesels for cruising with a gas turbine for speed](https://en.wikipedia.org/wiki/Combined_diesel_and_gas). In From the Depths, [more piston stages save fuel but make the engine bigger](https://fromthedepths.wiki.gg/wiki/Steam_Engines).

A part can also make an engine worse. A much bigger burner on the same small turbine gave **less** power (2.0 instead of 2.2) and burned 27% more fuel per power: the turbine can't swallow the extra heat, but its blower still has to feed the burner. Fit a cooler that is too small to the exhaust boiler and it melts before the engine is up to speed.

## Follow one: the load suddenly goes
The big ember runs near its best. Then the ship stops asking for power. Each row starts again from the same engine.

| What you did | What happens | Loud how |
|---|---|---|
| The steam valve sticks open | the turbine throws its blades in 3 seconds | |
| Shut the steam off | the turbine is safe, the boiler bursts in 10 | |
| Bigger boiler | bursts in 15: only more time | |
| Stronger boiler | the **pipe** bursts instead, in 12 | |
| Ring to soak it up | bursts in 11: the ring can only take what the turbine makes, not heat | |
| **Big vent, outside** | safe | 15 times the noise |
| **Big vent, into the cooler** | safe | 2.5 times the noise, a little more heat |
| **Big vent, into the hull** | safe | 2.5 times the noise and heat, and the ship glows |

The ember is why. Its cover moves slowly and the ore keeps glowing, so it can't be told to stop. Real reactors have the same trouble: [about 6.5% of full power still comes out as heat right after shutdown](https://en.wikipedia.org/wiki/Decay_heat). Real plants also [dump steam past the turbine, to the condenser first and to the open air if that fails](https://www.nrc.gov/docs/ML1410/ML14104B454.pdf).

Even idling, a big ember needs a small vent. That makes it a noisy engine, and also the one that can heat the hull whenever something is crawling on it.

## Four kinds of loud
| | Comes from | Example of who notices |
|---|---|---|
| **Heat** | coolers, a hot hull | things that hunt by warmth |
| **Noise** | vents, burner exhaust | things that listen |
| **Light** | a glowing hull | things that see |
| **Trace** | rings, plates, strong charge | detectors |

Every way to get rid of leftover power makes you loud in a different way, so the right answer depends on who is near.

## Limits, and the same cure for the same trouble
Every part has its own limit for each value that can hurt it. How long it lasts above that limit differs too.

| Part | Its limits |
|---|---|
| **Boiler** | pressure (1 second over), sudden temperature change (2) |
| **Pipe** | pressure (1), flow (15) |
| **Turbine** | spin (1) |
| **Cooler** | heat (10), grit (10) |
| **Bearing** | heat (10), shaking (8) |
| **Seal** | shaking (8) |
| **Wire** | charge (6) |
| **Ring** | charge (half a second) |
| **Filter** | grit (10) |

This was tested on 160 random engines. Each got eight kinds of trouble, one at a time:

| Trouble | What broke, when something broke | The cure that belongs to it |
|---|---|---|
| **Dirty fuel** | cooler clogs, 100% | flush the grit |
| **Bent shaft** | bearing shakes loose, 100% | stiffen the mounts |
| **Cold water in a hot boiler** | boiler cracks, 100% | warm the water first |
| **Cooler fins torn off** | cooler melts, 99% | spare cooler |
| **Squashed pipe** | pipe wears through, 97% | second pipe |
| **Short circuit** | wire burns through, 94% | cut the wire |
| **Load gone** | boiler bursts, 79%; ring or turbine otherwise | big vent |
| **Load gone, valve stuck** | turbine throws its blades, 70%; ring otherwise | dummy load |

- **The gauge tells you.** In about 94% of the breakages, the part that broke was the one whose gauge went red first.
- **One rule is enough.** Answering each red gauge with its own cure, whatever caused it, saved 995 of 996 engines that would have broken. Most needed one cure, some needed two or more because the first trouble had already started another.
- **Another value's cure hardly ever helps**, with one exception: a pipe wearing thin is often an overheating cooler. A hot cooler makes the turbine weaker, so it swallows more steam. That one takes a second look.
- **Speed matters.** With a crew that needs 5 seconds, most engines with dirty fuel, torn fins, a bent shaft, a short or a squashed pipe still live. After the load goes, only about 4 in 10 do, and 2 in 10 if the valve sticks. A cracked boiler gives no time at all.

So slow trouble is for hands, and fast trouble is for valves and circuits you set up beforehand.

## More than one engine
A small ember for cruising and a burner for sharp changes already works as one engine above. Later, a node circuit can choose between whole engines by distance and by how winding the route is. That isn't simulated yet.

## What is still weak
- The cures in the test were strong and worked at once. Weaker or slower cures will save fewer engines.
- The causes and cures were made to match. The test shows that they stay matched when everything affects everything, not that players will find it fun.
- Heavier flywheels did almost nothing in this test, so they need a reason to exist.
- The five sources are simpler here than in the older pages. Ash, blade angle, dew and tuning are not in it yet.
- Starting from cold is a fixed slow climb, and fuel kinds aren't in it.

Progression test, scored by the plan's own author: 2 2 2 2 2 2 2 1 = 15.

## Running it
In `tardis-engine/`: `one_system.py engines`, `drop` and `build` print the tables (about a minute each at most). `one_system.py doctor 80 0` and `doctor 80 1` run the cause and cure test (a few minutes each).
