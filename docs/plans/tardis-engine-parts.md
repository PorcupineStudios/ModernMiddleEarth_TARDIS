# TARDIS engine: general parts for player-made contraptions

A simple engine is a tank, a valve, a chamber and fins. Everything clever is something players make themselves from the same
few parts and the logic panels. No part is named for one solution, so there is no "emergency coolant system" to craft.

Status: design, 2026-12-27. Nothing is built. **The owner decided** the style (a mix of building a machine and watching it
run, and working it like a submarine crew) and the principle above. The parts and numbers are suggestions.
Meant to replace the 20-block engine kit in `tardis-engine.md` and the drive puzzles in `tardis-engine-mechanics.md`, which were
turned down. A wire still goes to the part it controls. Readable copy: https://claude.ai/artifact/Xtq3avkMUQH4AF4rUo8R9u (change both).

## The parts

| Job | Part | What it does | Wires |
|---|---|---|---|
| Hold | **Tank** | Holds Artron or coolant. The fuller it is, the harder it pushes | |
| Hold | **Power cell** | Holds power | Out: Charge |
| Move | **Pipe** | Joins parts. Fluid flows from fuller to emptier by itself. An open end on the outer wall is a vent | |
| Move | **Valve** | Lets fluid through, from shut to fully open. Has a hand wheel | In: Open |
| Move | **Pump** | Pushes fluid even uphill, for power | In: Speed |
| Change | **Chamber** | Burns whatever Artron reaches it into power and heat. It has no throttle: the valve before it is the throttle | |
| Change | **Fins** | Lose heat from whatever they touch | |
| Change | **Turbine** | Turns heat in hot coolant into power | |
| Sense | **Gauge** | Clips on any part, with a needle to read | Out: Temperature, Fill, Flow |
| Share | **Divider** | Shares power between machines (as in `tardis-engine.md`) | In: Share |

Rules a player can see: parts that touch share heat, hot things glow, pipes show what moves in them, and a chamber at 100
degrees stops until it is repaired. Valves and pumps also work by hand, so a crew can run a ship with no wiring at all.

## What came out of them
`tardis-engine/parts_test.py` simulates each one. It uses only the parts above and nodes the logic panels already have (pull request 303).

| Contraption | Made from | Result |
|---|---|---|
| Simple engine | Fuel tank, valve, chamber, two fins | 80% throttle for good, at 67 degrees |
| Emergency coolant dump | Full coolant tank, two valves, a vent, a gauge into Above | Full throttle for 192 s instead of 122 s, then the tank is empty |
| Cooling loop | Tank with fins, a pump whose speed follows the gauge | Full throttle for good; the pump takes 11% of the power |
| Boost bottle | Small second fuel tank, a valve on a button | 2.6 times the power for 10 s |
| Silent running | Big coolant tank, a pump, every vent shut | 697 s without letting out heat, instead of 225 s |
| Waste heat turbine | Turbine in the cooling loop | 16% more power after paying for the pump |
| Steam thruster | Hot coolant let out of one vent | Pushes the ship with no drive |
| Two chambers taking turns | Two chambers, a gauge into Above and Not | Full power for good; one alone lasts 122 s |

The same valve is a throttle, a boost button, an emergency dump and a thruster, depending on what it joins. The thruster
needs one more rule: a vent pushes the ship the other way. All of these were thought up while designing; whether players
find others is what a real test has to show.

**Trouble also comes from the rules.** Stop the pump of the cooling loop in a fight and the crew has 83 seconds to fix it
or shut the fuel valve by hand.

## Why engineer more than a self-sufficient engine
Because the flight keeps changing what it asks of the engine, and the engine can't change as fast. Short trips
need no attention; longer trips show the player what the engine lacks.

| Game | What runs itself | What still goes wrong |
|---|---|---|
| Barotrauma | The reactor has automatic control from the start | It [can't keep up with big, sudden changes](https://steamcommunity.com/app/602960/discussions/0/2659872073614727320/): too little power and devices stop, too much and [junction boxes burn](https://gist.github.com/ignomen/0f5ff086b87a57600a1d64e7b3549b3f). Players add batteries |
| Elite Dangerous | Cooling, in normal flight | Hiding [shuts the radiators](https://forums.frontier.co.uk/goto/post?id=9581495), so the ship heats up; heat sinks throw it out |
| FTL | Power stays where it is set | The reactor usually [can't run everything](https://vigaroeentertainment.blogspot.com/2022/08/ftl-analysis-subsystems.html); that critic found late power juggling "boring optimization" |
| Space Station 13 | A basic setup [almost always lasts the round](https://wiki.beestation13.com/view/Engine) | Broken pipes, wrong settings, sabotage |
| Oxygen Not Included | A [cooling loop](https://ahembree.github.io/guidesnotincluded/thermo-aquatuner-steam-turbine-cooling-loop/) switched by a sensor | Building the self-running machine is the achievement |

Rules to add: the ship asks for changing amounts of power; a chamber takes about 10 s from idle to full; unused power becomes
heat once the cells are full; a lit chamber burns a little Artron to stay lit (our own rule, against "just build it bigger");
fins can be shut to hide, and do nothing in a hot current.

`tardis-engine/trips_test.py` flies engines through four trips:

| Engine | Short hop | Gusts | Hot current | Hunted |
|---|---|---|---|---|
| Simple, fixed throttle | works | overheats | overheats | overheats |
| Looks after itself (Charge sets the throttle) | works | 22% short | overheats | overheats |
| The same + big power cell | works | works | overheats | overheats |
| The same + coolant store | works | 22% short | works | works |
| Both | works | works | works | works |
| Eight chambers, nothing else | works | works | works | overheats |

Without the staying-lit rule four chambers won every trip. With it, eight still win three, for 32% to 69% more Artron than the
engine with both. A simple model only: it doesn't show that this is fun.
Progression test of these rules, scored by the plan's own author: 2 2 2 2 2 2 1 1 = 14.

## Flight events hit your machines
**Owner's idea** (2026-12-27): flight events act on the player's devices, in place of a reaction mini-game with glowing controls. They vary, start
small, escalate quickly, never just fade, and take a fairly complex circuit to automate. The events and numbers are suggestions.

**Owner likes:** the same result from different problems with different solutions, obvious to a player, hard to put into nodes; possibly gated
by sensors, as progression, that can detect integrity.

| Symptom | Cause | A person notices | What stops it |
|---|---|---|---|
| Engine hot | Hot spot: its heat makes more heat | One patch of the chamber glows | Fuel shut, flood until really cold |
| Engine hot | Cracked pipe: flow widens it | Steam from one pipe | Shut that pipe, use the other; a dump runs out of the crack |
| Engine hot | Crusted fins: crust builds on cold fins | White crust on the fins | Shut the fins, let it melt; a dump makes it grow faster |
| Power low | Surging fuel: each swing makes the next bigger | The flame pulses | Choke the fuel until calm |
| Power low | Clogged fuel pipe: packs tighter | A thin, steady flame | Blow the pipe back |
| Power low | Power leech: grows on what it eats | One cable flickers | Cut that machine until it starves |

Sensors, in order: **basic gauges** (temperature, charge: the symptom only); **flow sensors** (in and out of a pipe or cable: finds cracks, clogs, leeches,
surges, but a hot spot and crust still look alike); **integrity sensors** (one per part: where and how bad, never what; surging damages nothing).

`tardis-engine/events_test.py 40 1000`, flights that got through:

| Who deals with it | Hot spot | Crack | Crust | Surging | Clog | Leech | Three random |
|---|---|---|---|---|---|---|---|
| Simple automatic (2 nodes) | 0% | 0% | 0% | 0% | 0% | 0% | 0% |
| Basic gauges, each cure in turn (13) | 0% | 22% | 0% | 0% | 100% | 0% | 5% |
| Flow sensors (32) | 78% | 100% | 0% | 100% | 100% | 100% | 38% |
| Integrity sensors (16) | 100% | 100% | 100% | 0% | 100% | 100% | 60% |
| Integrity and flow (21) | 100% | 100% | 100% | 100% | 100% | 100% | 100% |
| A person, 8 s to react | 100% | 100% | 100% | 100% | 100% | 100% | 98% |
| A person, 20 s to react | 25% | 62% | 100% | 98% | 100% | 100% | 55% |

Integrity sensors make the circuit too easy: fewer nodes than flow alone. Either they are expensive, one per part, or the same part can fail in two ways, so
the circuit knows where but must still work out what. The simulated person always picks the right cure once they notice; a new player won't.
Progression test, scored by the plan's own author: 2 2 2 2 2 2 1 1 = 14.
Open: symptoms for the drive, shields and helm; few or no events on short hops; losing strands or damages the ship, never destroys it; how to switch the old mini-game off.

## The numbers a player juggles
The aim (owner): no single best build. Every number has an upside and a downside, with enough depth that players choose what matters to them.

**Decided by the owner** (2026-12-27):
- **Speed**: more blocks a second. Events that come with time are fewer when fast; others hit harder the faster you go. Some tiles of the vortex chart are
  dangerous; they are hidden, and radar can detect them eventually.
- **Fuel capacity**: how much fuel is on board. More to lose when a line bursts, and more damage if too much floods the engine.
- **Thermal tolerance**: where green, yellow, red and danger begin. The steps are not always in the same proportions and the game never shows them.
  Players test their engine, then mark the zones on their own gauges.
- **Several engines**: different kinds on one ship, with power sent to the one you want, or several at once. Less efficient than one bigger
  engine, but more reliable: lose one and limp home on the other.

Suggested, not decided: range (thin mix, waste heat), stability (how slowly trouble grows, how close you land), burst (cells, boost tank), quietness (fins shut).
Weight is the price behind most of them.

`tardis-engine/engines_test.py 24`, one engine or two of half the power (which weigh 20% more in parts), one person who reacts in 8 s:

| Ship | Long trip | Very long trip | Time for the long trip |
|---|---|---|---|
| Racer, one engine | 54% | 17% | 375 s |
| Racer, two small engines | 92% | 58% | 464 s |
| Balanced, one engine | 71% | 29% | 725 s |
| Balanced, two small engines | 100% | 92% | 787 s |

Two engines may be too good: the price in speed is small here. They should also burn more fuel, which is not modelled.

## Flight events come from the vortex map
**Owner's idea** (2026-12-27): flight events have a lot to do with the vortex map, which already drives the vortex wind. They are a mixture:
1. **Danger tiles** that stay where they are, hidden until scanned.
2. **Moving ones**, such as storms.
3. **Random events** that can't be predicted but might be softened: spare lines, coolant in store, a lower speed.

The scanner can look for danger zones, so players can steer around them. How it works is a suggestion: danger tiles follow from the current itself, so no
second map is stored. A storm's place is computed from the seed and the time and drifts along the current, so someone who reads the current can guess where it goes.
The currents themselves stay fixed, as decided before. Random events are the engine troubles above, more likely the longer the flight.

![Trouble read from the currents, with a straight and a careful route](tardis-engine/vortex-places.jpg)

**Owner's idea** (2026-12-27): dangers come in categories, like FTL's map hazards. Even when the category is known, it doesn't say exactly what it will damage;
each category has a group of damages. The groups and rules below are a suggestion.

| Danger | Where (share of the map) | What it might do | Works on the ship |
|---|---|---|---|
| Heat | Currents press together (9%) | Hot spot, a full coolant line bursts, a valve seizes | By the second |
| Rough water | Fast streams, seams (29%) | A pipe cracks, the fuel surges, the ship is knocked off its heading | By the block, harder at speed |
| Cold | Currents pull apart (9%) | Fins crust over, fuel thickens into a clog, a hot pipe cracks | By the second |
| Growths | Still water inside loops (5%) | Power leech, clogged pipe, crusted fins | By the second |
| Static | Storms, which move | Gauges read wrong, a power cell drains, a switch flips by itself | By the second |

The same damage sits in more than one group, so the category is a clue and not an answer. It also helps to tell look-alike problems apart: an engine running hot in cold
water is more likely crusted than burning.

**When.** Not a dice roll each second. Each second (or block) in a zone adds strain; calm water takes it away; when it is full, something gives. How much it takes varies
a little each time and is never shown, but the ship creaks first. In `tardis-engine/danger_test.py`: 8 s in a zone never hurts and 20 s always does, where dice with a similar average
hurt 42% and 75% of the time. Three dips of 8 s with 16 s of calm between never hurt; without the calm they always do.
**How bad.** The zone's strength decides how strong the trouble starts, and it grows from there. Rough water also counts speed.
**Which part.** The most strained part is likeliest: how full it is, how hot, and whether it is near the outer wall. An empty pipe can't burst, so draining a spare line protects it.
Rough water can still crack an empty pipe near the outer wall; it leaks only once something flows. In the test, draining one of two coolant lines took it from 31% to 0%, and moving
both away from the wall took each from 31% to 22%.
**Random events** use the same groups, start weaker, and can come anywhere.
**Scanner**: first "something is there", then the category, never the exact damage.

FTL's hazards also work as themes: a [sun starts fires, asteroids hit random rooms, a pulsar knocks out systems, a storm halves the power](https://ftl.fandom.com/wiki/Plasma_Storm), and flares give a 5 s warning.

Players see the currents, never the colours: they learn to read them. Radar later shows what is ahead, and single hidden tiles worse than their surroundings.

`tardis-engine/vortex_places.py` uses blind flight's current maths (pull request 300) with its own noise shuffle. Over 36 trips, straight lines were
4,002 blocks with 2,075 in trouble; careful routes were 5,090 with 136. That is 27% longer for 93% less trouble, for someone who sees every place.
Specks of a few blocks should be smoothed away. Not tried together with the engine simulation.
`danger_test.py` is not tied to the engine simulation yet, and static isn't simulated.
Progression test, scored by the plan's own author: 2 2 2 2 2 2 2 1 = 15.

## Steering: a heading and the player's own maths
**Owner's idea** (2026-12-27): players may never fly by exact coordinates. Their logic works out the heading from where they are to where they want to be. A detour
button lets them steer around danger mid-flight and then hand back to their autopilot. There is **no autopilot block and no autopilot node**: only maths
players come up with from the variables they have. This would replace Target X and Z on the helm (`tardis-engine.md`), so the ship takes a heading and a throttle.

The nodes of pull request 303 already do it: two Constants (target), two Subtracts, Heading, Distance, Above, Not, Toggle and Switch (the detour): ten nodes.
Heading only turns two differences into compass degrees. `tardis-engine/autopilot_test.py`, 25 trips of about 2,900 blocks through the currents:

| How often the ship knows its position | Lands off by (typical) | Worst |
|---|---|---|
| Once, before leaving | 131 blocks | 362 |
| Every 30 s | 44 | 110 |
| Every 10 s | 24 | 82 |
| Always | 10 | 18 |
| Always, with a 25 s detour | 12 | 20 |
| Once, with a 25 s detour | 796 | 1,054 |

So the position fix already decided for blind flight (one a flight, then for power per use, then always on) is what makes an autopilot better, and a detour needs a
fresh fix after it. Not simulated: storms, and the autopilot together with engine trouble.
Progression test, scored by the plan's own author: 2 2 2 2 2 2 2 1 = 15.

## Safe or fast, and backups
**Owner's idea** (2026-12-27): some designs safer but slower, some faster but fragile, with redundancy such as two coolant lines that valves can shut off.
No engine is labelled fast or safe. Every part has weight; an engine run harder is hotter and trouble grows faster in it; and a slower ship is
longer in the vortex, so it meets more events, which stops "ever safer" from paying forever.

`tardis-engine/designs_test.py 60`, a person who reacts in 8 s, flights that got through:

| Design | One cracked pipe | Medium trip | Long trip | Time for the long trip |
|---|---|---|---|---|
| Racer: one coolant line, no valves | 0% | 73% | 43% | 330 s |
| Racer: two lines, no valves | 0% | 72% | 33% | 360 s |
| Racer: two lines with valves | 100% | 82% | 52% | 375 s |
| The same with spare coolant | 100% | 83% | 53% | 435 s |
| Middle: two valved lines, spare coolant | 100% | 100% | 78% | 725 s |
| Tank: three valved lines, lots of coolant | 100% | 100% | 83% | 1183 s |

Every design got through every short trip. The valves make the second line a backup: without them both lines share the leak. Any backup needs a way to
cut the broken part off. Spare coolant hardly helped the racer. Weights and distances are test numbers, not a balance proposal.
Progression test, scored by the plan's own author: 2 2 2 2 2 1 2 1 = 14.

## Layers you can run by hand
**Owner's idea** (2026-12-27): a more complex system with levels of complexity that manual inputs let you skip. The layers are a suggestion, not simulated.
Each layer is one job. A player leaves it out, does it by hand, or builds a circuit for it. By hand gives the full benefit for one lever.

| Layer | What it adds | By hand | Built and wired |
|---|---|---|---|
| Fuel | The engine runs | Lever on the fuel valve | Charge sets the valve |
| Cooling | Run harder for longer | Open the coolant valve when the chamber glows | A temperature gauge opens it |
| Boost | A burst for gusts and takeoff | Hold a button on a second fuel valve | Logic that sees demand rise |
| Mix | Coolant let into the fuel: thin saves Artron but runs hot, rich runs cool but thirsty | A dial, watching the flame's colour | Flow and temperature gauges with maths |
| Sharing | Which machine gets power first | Switches in a crisis | Divider logic with priorities |

The limit is the player's hands: two or three layers each, so all five need a crew or some automation. Nobody has to be handicapped.
Aircraft engines went this way: separate levers, until the [BMW 801's command device](https://en.wikipedia.org/wiki/BMW_801) ran them from one. War Thunder says manual
gives [more speed, better fuel use and cooling](https://wiki.warthunder.com/mechanics/245-guide-to-manual-engine-controls-mec); IL-2 players call automatic ["safe" power](https://forum.il2sturmovik.com/topic/68721-auto-engine-management-v-manual-any-advantages-in-speedpower), some with only a small gap.
Progression test, scored by the plan's own author: 2 2 2 2 2 2 1 1 = 14.

## By hand first, automatic last
**The owner decided** (2026-12-27): full self-sufficiency is meant for late game. Early on, a button or switch the player works
must be far more effective than automation, and players who engineer their own sub-systems are rewarded.

| Stage | How the engine is run | What the player gets |
|---|---|---|
| 1 | By hand: levers, buttons, needles read by eye | One switch handles many situations, because the player decides when |
| 2 | Their own sub-systems, each on a switch | A new thing the ship can do: boost, dump heat, hide, push with steam |
| 3 | Gauges and logic on some of those switches | One job at a time taken off the player's hands |
| 4 | Every job covered, with stores of power and coolant | An engine that runs itself |

Nothing is made worse on purpose to get there. A switch is cheap and covers everything, because the player's judgement does the work;
automation needs its own gauge, logic and tuning for each situation. Acting early also wins: chambers are slow and a person sees a gust
coming, while a gauge only knows what has already happened.
**Turned down by the owner:** early gauges that send a reading only every 10 s, a handicap on automation (still in the test, for the record).

`tardis-engine/hands_test.py`, one small engine with a boost valve, ten gusts in ten minutes: nobody on the boost, 43% short of power; gauges
on boost and throttle at the best of 55 settings, 4%; a person on one switch, up to 2 s off, 0.4% (up to 3 s off overheated once in 20 flights).
Not tested: how large the early advantage is in parts and effort. A sub-system pays by adding an action, never a percentage bonus.

## What didn't work at first
- The two chambers overheated when the first one was left to cool to 45 degrees. Switching at 85 and 80 fixed it. That is
  the tuning a player would do, and the gauge shows why.
- With a slow pump the turbine engine overheats; with a fast one and many fins it gains little. The best builds run hot, close to the limit.
- 300 random machines were checked for free energy, and none made any.

## Holes still open
- Two engines still give twice the power. Vents need outer wall, and that may not be enough of a limit.
- Pipes with real flow can be slow for the server. Joined pipes should count as one body of fluid, not one per block.
- The flight events have only been simulated, never tried by a person.
- The wiring plan has a ready-made "Emergency cooler" machine. That goes against the decision, and its example should be rebuilt from these parts.

## Progression test
Scored by the plan's own author with `.claude/skills/progression-design` (pull request 300), in its order: 2 2 2 2 2 2 1 2 = 15; 11 passes.

## Next step
Once the owner says so, build the parts in the mod as a rough test,
plain shapes, on the wiring of pull request 303, and see whether people invent things that are not in the tables above.
