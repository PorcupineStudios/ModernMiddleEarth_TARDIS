# TARDIS engine: one system, not five engines

There are no engine types. There are sources, machines and stores, and every one of them shares the same ten values. What kind of engine you have is decided by what you connect to what.

Status: design and simulation, 2026-12-29. The five engines on this page are not built; the generic parts are (next section). The numbers are invented, so only comparisons count. This replaces the five separate engines in `tardis-engine-chamber.md` and `tardis-engine-webs.md`. What made each of them special is now in here.

The engine only makes power. Pushing and turning are other systems that use it (`tardis-moving.md`). `tardis-whole-ship.md` connects them.

## First playable version (2027-01-02)

The mod `engine/` (`tardis_engine`) builds the direction below: tanks of any shape, three pipes, valve, pump, filter, release, insulation, sensors with swappable heads, and Artron from raw fluid to plasma to cold liquid. Its GameTest runs a whole batch in the game. High-grade Artron costs both ways, as decided: it spoils at a lower temperature, and it leaves the tap harder.

Provisional: the Artron Tap and Lamp, raw cells (creative only), averaging mixed grades, waste without a use, and redstone in place of the wires and logic panels. Next: connect valves, pumps and sensors to those. How the code works: `engine/CLAUDE.md`.

## Where this is heading (2026-12-31, still being discussed)
The owner's direction for the next version. It changes the model below, which is not rewritten yet.

- **Simulate each part, not the whole engine.** Today `one_system.py` keeps one gunk, one corrosion, one damp and one shaking value for the whole engine. Each part should hold its own.
- **The liquid carries things.** The liquid in each pipe has its own heat and gunk, and swaps them with whatever it is in. No full fluid dynamics; Oxygen Not Included is the example.
- **Heat is never deleted, only moved.** It leaves only with material thrown out into the void. Today the cooler simply removes heat, so it has to change.
- **Cooling coils are ordinary pipes** laid around a part. The more faces they touch, the faster it cools.
- **The filter is changed by hand** at first, like an air filter.
- **A boiler's shape matters** the way it does in real life, through the ten values.
- **Multi-blocks mesh into one machine**, in both texture and model.
- **Later, not now:** what venting leaves behind (a trail, hazards), and rooms that warm the engine and are warmed by it.
- It has to stay cheap to run.

**Fluids are data, and every part is generic** (agreed in principle)
- **Every fluid is a property sheet**: density, boiling point, heat capacity, volatility, and what it becomes when heated or cooled. All fluids use the same pipes and tanks; they feel different because their numbers differ.
- **A boiler is just a tank with heat going into it.** A tank holds a mix of fluids with one shared temperature and its gunk. Whatever is past its boiling point turns to vapour and raises the pressure. The mix sorts by density, so a high pipe draws vapour and a low one draws liquid. The simulation decides where that line is, so liquid can come out of the top.
- **Machines are generic parts plus requirements**, such as a turbine that wants gas above some pressure.
- **Build in any order**, with no fixed first block. Any pipe joins any outside face. Only joins that make no sense are refused; a poor match connects and then fails.
- **Inside a tank** you can build tubes (they heat or cool depending on what runs through them) and thicker walls. No baffles. A tube that bursts inside mixes the two fluids.
- **Gunk** is scraped out by hand through a hatch, or flushed with more plumbing. Most engines still need scraping.
- **Some failures show before they happen** (extreme heat tints the part red); others are only seen when the part breaks.

**Artron**
- It starts as a fluid. Extreme heat and pressure turn it into plasma, and flash freezing that primes it, in batches. Any way of freezing it fast enough works.
- The result is a very cold liquid that **must be kept cold**. Warming it ruins it for good and leaves waste, so it is never warmed up to make power.
- Freezing too slowly gives a weaker **grade**.
- **Open:** how the cold liquid gives up its energy, what the waste does, what else a grade changes, what happens when grades mix, and whether there is a piston part.
- **Not the boiler's partner.** The boiler suits the Create style and does ordinary mechanical work; Artron is what the TARDIS itself runs on. They share the pipe and fluid rules. A boiler that runs a chiller for the Artron was turned down.
- **Starting the engine can't cost Artron**, because the engine is how you get it.

**Heating, cooling and pipes**
- Three pipes for now: **standard**, **thermal reactive** (passes heat fast) and **insulated**.
- Early cooling is a tank of very cold water kept cold with **ice**. How fast heat moves matters as much as how cold it gets. The better something is insulated, the less it cools by itself.
- Set aside for now: what the thermal reactive pipe costs you, and what heats the first batch.

**Automation and sensors**
- **Everything is automated through the player's logic, never by a special part.** Parts only do physical things. Valves and pumps can take a signal, but there is no "auto" block.
- **One sensor body with swappable heads**; the head decides what it reads. It gives a raw number, never a verdict such as "danger".
- **Proposed, not decided:** heads for temperature, pressure, flow, level and contamination; a head reads only the block it touches; sensors foul, drift and overheat; cheap ones cover a narrow range. Open: whether these heads and the detector's filters are one shared set.

## What you connect
| | Parts |
|---|---|
| **Make something** | burner (heat), ember (heat), plates (charge), vortex wheel (spin) |
| **Turn one thing into another** | boiler (heat to pressure), turbine (pressure to spin), dynamo (spin to charge) |
| **Hold something back** | boiler room (pressure), flywheel (spin), ring (charge) |
| **Get rid of it** | cooler, vent outside, vent into the hull, dummy load |

## Ten values

| Value | Too much of it | What it does to the others |
|---|---|---|
| **Heat** | melts the cooler, warms the ring until it lets go | weakens metal, so it bursts at lower pressure |
| **Pressure** | bursts boilers and pipes | makes steam hotter, drives it faster |
| **Spin** | the turbine throws its blades | brings the burner more air, shakes more |
| **Charge** | burns wires, overfills the ring | warms the bearings and the ring |
| **Erosion** | fast steam, with gunk in it, wears pipes thin from the inside | torn-off metal becomes gunk, and bare metal rots faster |
| **Corrosion** | slowly rots coolers and boilers through | weak metal bursts at lower pressure, and flakes become gunk; damp, heat and bad water feed it |
| **Gunk** | clogs coolers and filters | coats the cooler, so heat climbs; scrapes the pipes |
| **Shaking** | loosens bearings and seals | loose seals leak steam, bearings warm up |
| **Damp** | drowns plates, shorts wires | comes from leaking steam and from plates; heat dries it |
| **Thermal shock** | cracks the boiler | comes from cold water on hot metal |

The names thermal shock and gunk, and having both erosion and corrosion, are the owner's choice. **Proposed, not decided:** how the two differ. Erosion is quick wear from speed and gunk, and a second pipe cures it. Corrosion is slow rot from damp, heat and bad water, and treating the water cures it.

Pressure and heat are tied as they are in a real boiler: the higher the pressure, the hotter the steam. Hotter steam gives more power from the same fuel, so running close to the limit is tempting.

## The same parts, six different engines
| Connected like this | Most power it can hold | Fuel per power | Biggest 10-second jump from half power | Load suddenly gone |
|---|---|---|---|---|
| **Burner on a turbine** | 3.4 | 5.0 | to 2.9 | shrugs it off |
| **Smaller burner, exhaust boils steam for a second turbine** | 2.2 | 3.8 | to 2.3 | shrugs it off |
| **Big ember, big boiler, small vent** | 5.3 | 0.7 | to 4.1 | **boiler bursts in 7 seconds** |
| **Small ember and a ring** | 2.4 | 0.8 | to 4.2, far past what it can hold | vents, 15 times louder |
| **Vortex wheel, plates and a dummy load** | 3.4 | 1.9 | to 2.0 | the dummy load takes it: silent, a little heat |
| **Small ember, burner for the peaks** | 3.5 | 2.6 (1.3 when cruising) | to 3.2 | vents, 3 times louder |

Real plants split the same way. A gas turbine alone is about [30 to 35% efficient and starts in minutes; with a steam turbine on its exhaust it reaches 55 to 60% but is slower](https://uta.pressbooks.pub/poweringlargeloads/chapter/5-natural-gas-generators/). [Warships pair diesels for cruising with a gas turbine for speed](https://en.wikipedia.org/wiki/Combined_diesel_and_gas). In From the Depths, [more piston stages save fuel but make the engine bigger](https://fromthedepths.wiki.gg/wiki/Steam_Engines).

A part can also make an engine worse. A much bigger burner on the same small turbine gave **less** power (1.9 instead of 2.1) and burned 29% more fuel per power: the turbine can't swallow the extra heat, but its blower still has to feed the burner. Fit a cooler that is too small to the exhaust boiler and it melts before the engine is up to speed.

## What each source is picky about
Each source has one habit of its own. It always shows up in the shared values, so the rest of the engine can cause it or cure it.

### Ember: ash
Glowing leaves ash, but late. Ash chokes the glow, and only a strong glow burns it off. So an ember you turn down is hard to wake: this one ran at 3.4, was turned right down, and was then asked for 3.4 again.

| | Short of power for | Lowest it fell to |
|---|---|---|
| Down for 20 seconds | 34 seconds | 2.7 |
| **Down for 90 seconds** | **55 seconds** | **1.1** |
| Down for 10 minutes | 41 seconds | 1.7 |
| Down for 90 seconds, but more ore | 19 seconds | 1.9 |
| Spread-out ore, which makes less ash | 23 seconds | 1.6 |
| Bigger boiler | 10 seconds | 2.9 |
| **Cover kept a third open** | never | 3.4, but it vents the whole time |
| **Small burner beside it** | never | 3.2, with almost half more fuel |

A medium pause is worse than a long one. Real reactors do this too: after a fast power cut, [a poison keeps building up for about 11 hours and can block a restart for a day or two](https://en.wikipedia.org/wiki/Iodine_pit). So with something hunting you, you choose: stay loud, or go quiet and be slow to run.

### Vortex wheel: blade angle
Blades pull well only at the right speed. Slow the shaft too far and the wheel stalls, which slows it more. This one makes 3.6. Something pulls 5.6 from it for five seconds.

| | Power afterwards |
|---|---|
| **As built** | 0.2, stalled for good |
| Small burner beside it | 0.6, too weak to drag it out |
| Steeper blades | 3.2: no stall, but less power |
| **Bigger wheel** | 3.6 |
| **Faster gear** | 3.6 |
| **Heavy flywheel** | 3.6 |
| **Big ring** | 3.6 |
| Small ring | 0: a wheel can't be turned down, so the ring overfilled and let go |

### Plates: damp
Working plates make damp, and too much of it fills the gaps. Pushed from 2.5 to 5, they reach 4.1 and use 69% more fuel for each bit of power. More plates fix it. A stronger dryer brings the power back, but they stay thirsty. So does a warm ember next door, which dries the room, or a wheel sharing the work. Drying too hard makes the sheets resist, so they use more fuel still. Sudden pulls also kill patches of the plates, and they need refined fuel: see `tardis-plates-price.md`.

### Ring: in time, and cold
Pushes only land in time at one level of fullness, and warm coils hold less. A burner that can't make 4.3 alone was asked for it every other half minute.

| | Power at the end of a pull |
|---|---|
| No ring | 1.6 |
| Ring | 3.7 |
| **Thicker link to the shaft** | 4.2 |
| Tuned for a full ring | 1.3: most pushes miss and turn into heat |
| Weak chiller | 0: goes warm and lets go |
| Weak chiller, twice the ring | 0: size doesn't help |

### Burner: squeeze and fuel
Squeezing the air first gets more from the same fuel, until the fuel goes off by itself. That is **knocking**, and it shakes the shaft.

| | Fuel cost per power | |
|---|---|---|
| **Plain** | 5.1 | |
| Plain, squeezed | 4.7 | |
| Plain, squeezed too hard | | knocks, the bearing shakes loose |
| Bright | 5.5 | strong and clean, but knocks early |
| Thick | | too weak: 1.5 of the 2.6 asked |
| **Thick, squeezed hard** | 3.9 | never knocks, but sooty |
| **Thick, squeezed hard, big filter** | 3.7 | |

Thick fuel looks useless until you squeeze it. Then it is the cheapest.

## Follow one: the load suddenly goes
The big ember runs near its best. Then the ship stops asking for power. Each row starts again from the same engine.

| What you did | What happens | Loud how |
|---|---|---|
| The steam valve sticks open | the turbine throws its blades in 3 seconds | |
| Shut the steam off | the turbine is safe, the boiler bursts in 7 | |
| Heavier flywheel | bursts in 8 | |
| Stronger boiler | the **pipe** bursts instead, in 8 | |
| Ring to soak it up | bursts in 14: the ring can only take what the turbine makes, not heat | |
| **Much bigger boiler** | safe: the small vent has time to keep up | 11 times the noise |
| **Big vent, outside** | safe | 20 times the noise |
| **Big vent, into the cooler** | safe | 3 times the noise, half more heat |
| **Big vent, into the hull** | safe | 3 times the noise, nearly 4 times the heat, and the ship glows |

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

| Part | Its limits, with seconds it lasts above them |
|---|---|
| **Boiler** | pressure (1), thermal shock (2), corrosion (20) |
| **Pipe** | pressure (1), erosion (15) |
| **Turbine** | spin (1) |
| **Cooler** | heat (10), gunk (10), corrosion (20) |
| **Bearing** | heat (10), shaking (8) |
| **Seal** | shaking (8) |
| **Wire** | charge (6), damp (8) |
| **Ring** | charge (half a second), heat (4) |
| **Plates** | damp (10) |
| **Filter** | gunk (10) |

This was tested on 160 random engines. Each got twelve kinds of trouble, one at a time:

| Trouble | What broke, when something broke | The cure that belongs to it |
|---|---|---|
| **Dirty fuel** | cooler clogs, 100% | flush the gunk |
| **Bent shaft** | bearing shakes loose, 100% | stiffen the mounts |
| **Wrong fuel, it knocks** | bearing shakes loose, 95% | stiffen the mounts |
| **Cold water in a hot boiler** | boiler cracks, 100% | warm the water first |
| **Cooler fins torn off** | cooler melts, 100% | spare cooler |
| **Bad water in the boiler** (proposed) | cooler rusts through, 100% | treat the water |
| **Squashed pipe** | pipe wears through, 98% | second pipe |
| **Short circuit** | wire burns through, 97% | cut the wire |
| **Room full of steam** | wire shorts out, 60%; plates drown, 35%; cooler rusts through, 5% | dry the room |
| **Ring's chiller dies** | ring goes warm, 96% | spare chiller |
| **Load gone** | boiler bursts, 87%; ring or turbine otherwise | big vent |
| **Load gone, valve stuck** | turbine throws its blades, 72%; ring otherwise | dummy load |

- **The gauge tells you.** In about 95% of the breakages, the part that broke was the one whose gauge went red first.
- **One rule is enough.** Answering each red gauge with its own cure, whatever caused it, saved 1,439 of 1,442 engines that would have broken. Most needed one cure. Some needed two or three, because the first trouble had already started another.
- **Two causes can share a cure.** A bent shaft and the wrong fuel both show up as shaking, and stiffer mounts save both. The cure buys time; the bad fuel is still in the tank.
- **Another value's cure rarely helps**, with one clear exception: a pipe wearing thin is often an overheating cooler. A hot cooler makes the turbine weaker, so it swallows more steam. A cooler clogged with gunk does the same. That one takes a second look.
- **Corrosion is the slow one.** A crew that needs 20 seconds still saves nearly every engine from it.
- **Speed matters.** With a crew that needs 5 seconds, about 9 in 10 or more survive most troubles. After the load goes, only 4 in 10 do, and 2 in 10 if the valve sticks. A cracked boiler gives no time at all.

So slow trouble is for hands, and fast trouble is for valves and circuits you set up beforehand.

## More than one engine
A small ember for cruising and a burner for sharp changes already works as one engine above. Later, a node circuit can choose between whole engines by distance and by how winding the route is. That isn't simulated yet.

## What is still weak
- The cures in the test were strong and worked at once. Weaker or slower cures will save fewer engines.
- The causes and cures were made to match. The test shows that they stay matched when everything affects everything, not that players will find it fun.
- An ember run close to its best swings up and down by itself. A player needs a gauge that shows the last few minutes to understand it.
- A stalled wheel or a choked ember makes an engine weak without turning a gauge red. Players need another way to spot them.
- Starting from cold is on its own page, `tardis-cold-start.md`. The fourth fuel (cool) isn't in it.

Progression test, scored by the plan's own author: 2 2 2 2 2 2 2 1 = 15.

## Running it
In `tardis-engine/`: `one_system.py engines`, `quirks`, `drop` and `build` print the tables (about a minute each at most). `one_system.py doctor 80 0` and `doctor 80 1` run the cause and cure test (about ten minutes each).
