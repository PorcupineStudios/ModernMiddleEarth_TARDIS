# TARDIS engine: building each type out of layers

The five ways to make power stay as different as they are. Inside each one, the three fixed kinds are replaced by a machine you build yourself, layer by layer. The same type can become a loud high-output engine, a silent trickle or a slow giant, depending on its size, the order of its layers and how you run it.

**Turned down by the owner on 2026-12-29:** it adds parts, but not interactions. `tardis-engine-chamber.md` replaces its chamber. Kept as a record.

Status: design and simulation, 2026-12-29. Nothing is built or played. Every number is invented, so only comparisons count. The layers and names are suggestions.

## What the owner asked for (2026-12-29)
- The big differences between types are good. Customization inside each type is what's lacking the most.
- Look at the APS cannons in From the Depths: made in different sizes, they behave completely differently depending on how you use them.

## Why APS cannons work
From the [game's wiki](https://fromthedepths.wiki.gg/wiki/APS), an [older wiki page](https://fromthedepths.gamepedia.com/Advanced_cannon) and [players' own](https://steamcommunity.com/app/268650/discussions/0/1471967615877448414) [advice](https://steamcommunity.com/app/268650/discussions/0/1732081482127165277).

| What APS does | What we take from it |
|---|---|
| **Size changes the job, not only the strength.** Players fill the air with 50 mm shells and use 400 to 500 mm for main guns. Small ones cool better | Width pulls several things in different directions |
| **You build the shell yourself**, up to 20 pieces in a row. The front piece decides what it is, and the rest of the space is a trade | You build the machine as a row of layers, and space is limited |
| **One gun or many barrels.** More barrels cool separately, but each is smaller | One wide row, or several narrow ones |
| **Powder, magnets, or both** push the shell | Fuel is a separate choice from the machine |
| **Overclocking** fires faster for a while, but kicks and misses more | How hard you run it, and its beat, are yours to set |
| **The game sells no "autocannon".** Players gave those names to what they built | No layer is named after a finished engine |

Our old kinds failed the last one. "Sealed" and "twin" were finished answers to pick from a list.

## How you build one
- A **layer** is a flat square of one material, 1 to 5 blocks wide.
- A **row** is up to ten layers, one behind the other. Every layer cares about its neighbours or about what the layers before it did.
- **Rows** can stand side by side and share the work. Each needs its own feed, so many small rows cost more space.
- Then you choose the **fuel**, how hard it is **pushed**, and its **beat**: steady, or in thumps.

Any order runs or fails by the same rules, so there's no list of correct shapes. The biggest one tested fits in 200 blocks.

## The layers

| Type | What happens along the row | Layers |
|---|---|---|
| **Chamber** | Gas runs from front to back | **Inlet** lets fuel in, less if the gas is already squeezed. **Squeeze** makes it burn better, but costs spin. **Burn**. **Stir** clears burnt gas, which wide chambers need. **Blades** turn heat into spin. **Return** warms the front with waste heat. **Jacket** cools. **Flywheel** smooths and stores |
| **Plates** | Fuel comes in through the gaps | **Thin sheet** is strong and hates dirt. **Thick sheet** is weaker and tougher. **Gap** feeds the sheets touching it. **Fin** cools the ones touching it. **Filter** cleans the fuel for everything behind it. **Soak** stores charge. **Warmer** makes it quick to respond |
| **Ember** | Ore wakes up the ore near it | **Ore**. **Cover** blocks the rays and quiets it. **Mirror** sends rays back, so ore works harder without being used up faster. **Pipe** carries heat along. **Boiler** makes lots of power, but only when hot. **Wick** makes a little, silently, even when cool. **Shutter** opens and closes. **Hot mass** stores heat |
| **Vortex wheel** | The vortex runs through, and every blade leaves it twisted | **Steep blades** work in slow air. **Flat blades** need speed. **Still vane** straightens the twist for the next blades. **Funnel** speeds the air up at the front. **Rim** stores spin. **Cage** protects and quiets. **Magnet** turns spin into power |
| **Ring** | The last layer touches the first | **Coil** holds the hum. **Cold** helps the coils touching it. **Pusher** adds to the hum, best when spread evenly. **Tap** takes power out: evenly spread for a smooth flow, bunched for a slam. **Damper** calms it. **Knot** holds more, but slows it |

An ember has no fuel, so its choice is which ore it uses. A wheel has neither.

## What width does

| | Narrow | Wide |
|---|---|---|
| **Chamber** | Stays cool and quiet, but the gas leaves before it has burnt | Burns nearly everything, but it's slow, loud and hot in the middle |
| **Plates** | Quick, but leaks fuel round the edges | Leaks little, but the middle starves and the wires run hot |
| **Ember** | The rays escape, so the ore barely wakes | The ore keeps itself awake, hotter and slower |
| **Wheel** | Mostly hub | Lots of power, but it sticks out, gets hit, and uses up the wind in front of it |
| **Ring** | Leaks its hum, but answers fast | Holds its hum, but answers slowly and gives off more stray charge |

## Four chambers from the same eight layers
All found by the simulation. "Power" is compared with the strongest chamber found.

| | Built as | Row, front to back | Fuel and beat | Power | What it's for |
|---|---|---|---|---|---|
| **1** | 2 rows, 3 wide | inlet, inlet, stir, squeeze, squeeze, burn, squeeze, blades, blades, jacket | Bright, some thump, pushed past its limit | 100% | Raw power. One of the loudest |
| **2** | 1 row, 4 wide | squeeze, squeeze, stir, inlet, return, burn, blades, squeeze, blades, blades | Thick, strong thump | 16% | Three times as far on the same raw fuel |
| **3** | 4 rows, 2 wide | flywheel, inlet, burn, flywheel, blades, blades, blades, flywheel, blades, blades | Bright, steady | 8% | Hiding. The first one scores 2% at this |
| **4** | 2 rows, 3 wide | inlet, squeeze, squeeze, inlet, flywheel, flywheel, burn, flywheel, blades, blades | Bright, strong thump | 39% | One big burst, twice the first one's |

## What the simulation found
`layers_test.py` bred each type for nine jobs: most power, most power in a tiny space, little fuel, quiet, following swings, bursts, staying cool, rough rides on bad fuel, and slow flight in still vortex.

- **One type really does become different machines.** Take the best machine for one job, use it for another, and it typically reaches only 15 to 27% of what that type can do there. No single machine averages above 59%.
- **Size changes the job.** The winners use widths from 1 to 5 and between one and six rows. The first chamber above is best for following swings when it's 2 wide, for power at 3, and for little fuel at 4.
- **Order matters.** Shuffle the same layers and half the results fall below about 60% on plates, embers and rings, and 74% on wheels. Most shuffled chambers don't run at all.
- **How you run it matters, for some.** The most powerful plates go from 21% to 86% at saving fuel just by changing the fuel, push and beat. A ring goes from 27% to 72%.
- **No layer is useless, and only the obvious ones are always needed.** Each layer was banned in turn, and every one cost something at some job.
- **The five types stay different and balanced.** Each comes within 5% of the best at two jobs or more, and each is poor at some.

## What is still weak
- **A wheel hardly changes when you run it differently.** Its character is all in how it's built.
- The jacket and the stir layer only matter a little, at most 13%.
- Bright fuel wins most chamber, plate and ring jobs that aren't about saving fuel.
- This looks at each machine alone. It isn't yet joined to whole flights, damage or startups. The startup skills stay, but their numbers would come from your layers instead of from a kind.
- The searches are short, so better machines exist.
- A chamber may be too easy to get wrong for a new player. A small one that runs needs only inlet, burn and blades.

Progression test, scored by the plan's own author: 2 2 2 2 2 2 1 1 = 14.

## The same rules for the other machines
Not simulated yet. The three kinds of each would go the same way.

| | Example layers | What width would do |
|---|---|---|
| **Screw** | Steep and flat blades, still vane, duct, brake | Slow and strong, or fast and slipping |
| **Vent** | Heater, squeeze, throat, flare, fuel spray | Lots of gentle push, or a thin fast jet |
| **Coil** | Coil, iron, cold, gap, shield | Holds the field longer, or switches faster |
| **Sail** | Mast, cloth, spring, fold | More pull, more damage |
| **Kicker** | Soak, coil, spring, weight, catch | One huge kick, or many small ones |
| **Turning** | Vanes from blade, hinge, weight and flap. Gyros from weight, bearing, brake and motor | Turns longer, or answers sooner |
| **Dematerializing** | Soak, coil, focus, catch, damper | Moves more ship, needs more at once |

Shared layers, such as squeeze, soak, cold and still vane, should do the same thing wherever you put them. Then what you learn on one machine helps with the next.

## Running it
In `tardis-engine/`: `layers_test.py breed`, `widths`, `order`, `use`, each with a random start (`0` or `1`), or `without 0 <type>`. Each takes a few seconds to half a minute.
