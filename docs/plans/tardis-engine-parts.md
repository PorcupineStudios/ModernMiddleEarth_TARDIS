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

## By hand first, automatic last
**The owner decided** (2026-12-27): full self-sufficiency is meant for late game. Early on, a button or switch the player works
must be far more effective than automation, and players who engineer their own sub-systems are rewarded.

| Stage | How the engine is run | What the player gets |
|---|---|---|
| 1 | By hand: levers, buttons, needles read by eye | The best results, for someone who pays attention |
| 2 | Their own sub-systems, each on a switch | A new thing the ship can do: boost, dump heat, hide, push with steam |
| 3 | Rough gauges on wires | Alarms and simple safety cut-offs, too slow to fly well |
| 4 | Precise gauges and logic | An engine that runs itself |

Two rules make this true. A person sees trouble coming, while a gauge only knows what has already happened, and chambers are slow, so acting early
wins. Early gauges send a reading down the wire only every 10 s (the needle on the part is always live). Barotrauma did the
same: a patch made [reactor signals slower](https://steamcommunity.com/app/602960/discussions/0/3764479392881339300/), and players found working it by hand more worthwhile.

`tardis-engine/hands_test.py`, one small engine with a boost valve, ten gusts in ten minutes:

| Who works the boost | Short of power |
|---|---|
| Nobody | 43% |
| Rough gauge, a reading every 10 s, best of 55 settings | 25% |
| Instant gauge that also sets the throttle, best of 55 settings | 4% |
| A person, up to 2 s off | 0.4% |

A person up to 3 s off overheated once in 20 flights. Without the slow gauges, hands were only a little better, so that rule is needed.
Sub-systems pay by adding an action, never a percentage bonus. Late automation needs precise gauges plus stores of power and coolant.
Progression test, scored by the plan's own author: 2 2 2 2 2 1 1 1 = 13 (flipping a switch every gust could become a chore).

## What didn't work at first
- The two chambers overheated when the first one was left to cool to 45 degrees. Switching at 85 and 80 fixed it. That is
  the tuning a player would do, and the gauge shows why.
- With a slow pump the turbine engine overheats; with a fast one and many fins it gains little. The best builds run hot, close to the limit.
- 300 random machines were checked for free energy, and none made any.

## Holes still open
- Two engines still give twice the power. Vents need outer wall, and that may not be enough of a limit.
- Pipes with real flow can be slow for the server. Joined pipes should count as one body of fluid, not one per block.
- Nothing yet attacks or damages the inside of a ship, so the crew side has little to react to except heat.
- The wiring plan has a ready-made "Emergency cooler" machine. That goes against the decision, and its example should be rebuilt from these parts.

## Progression test
Scored by the plan's own author with `.claude/skills/progression-design` (pull request 300), in its order: 2 2 2 2 2 2 1 2 = 15; 11 passes.

## Next step
Once the owner says so, build the parts in the mod as a rough test,
plain shapes, on the wiring of pull request 303, and see whether people invent things that are not in the tables above.
