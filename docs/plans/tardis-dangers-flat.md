# TARDIS: why the place you fly through reaches the engine

A second concept for the dangers of `tardis-dangers.md`. **All of it is a suggestion; the owner hasn't seen it yet.** Nothing is built, and no person has tried it.

What the owner has said (2026-12-28, by voice): the reason isn't convincing yet, and the dangers need more flavor, more variety and a fresh concept. Nanites are liked: they stay with you after you leave, and flying into heat gets rid of them. Zones that are properties of space (creases, shear lines, thin patches) don't grab.
The owner floated a flat, two-dimensional space the ship dematerializes into.

## The idea in three sentences
1. **Everything that ever fell out of the world lies here, pressed flat**: stars, seas, forests, battlefields, a lost day.
2. **The ship is flat too while it flies, and a flat thing has no inside.** Only the line of the hull lies between a room and what the ship runs into, so a place comes in on the side that hits it and goes through the rooms one after another.
3. **What comes aboard stays, and goes for what it wants.** The engine is the hottest, loudest, most charged thing aboard, so that is where most of it ends up.

That is why the engine suffers. The place doesn't hurt the engine; it leaves something aboard that wants what the engine has.

The show has a flat universe too: the [Boneless](https://tardis.wiki/wiki/Boneless) came from one with only two dimensions, flattened what they touched, and drained the TARDIS. That everything lost ends up there is this plan's own idea.

**In the game**: the ship keeps its floor plan, and which side is its front matters. Up and down don't: only the way across the floor counts. Players walk around inside as always.

## What lies there
Each is a thing people know, not a kind of space. Every one has a way to deal with it by hand, a clever way, and something it is good for.

| Remains | Leaves aboard | It goes for | By hand | The clever way | Good for |
|---|---|---|---|---|---|
| Nanite swarm (**owner**) | Nanites | Hull blocks only | Scrape them off, rebuild | Fly into a pressed star | In a sealed tank they turn scrap into ingots |
| Pressed star | Heat | The coldest room next to it | Throttle down, open doors to spread it | Flood that room with sea water | Burns off passengers; runs a turbine |
| Drowned sea | Water | The lowest room | Shut the door and pump | Let a star boil it off, with a vent open | Free coolant |
| Long winter | Frost | Pipes that stand still | Chip it off, keep things moving | Send the engine's own heat there | Stops what grows or ticks |
| Battlefield | Ticking mines on the hull | Hull blocks | Pry them off within a minute | Freeze the fuse | A mine to drop behind you |
| Dead power station | Charge | What stores the most power | Touch it with an earthing rod | Keep an empty cell ready to soak it up | Free power |
| Overgrown forest | Vines | Warm, wet pipes | Cut them back | Run that line dry until they wither | Air and food |
| Scrapyard | Iron filings | Running motors, live cables | Switch the machine off and sweep | A live cable to nowhere, as bait | Iron |
| Endless broadcast | A song in the wires | Signal wires | Unplug what obeys it | Feed the wire the opposite of the song | Somebody sent it: it hides a heading |
| Lost yesterday | Ten minutes ago | The room that changed the most | Set everything in there again | Keep the settings in Memory and put them back | What broke since then is whole again |
| Undecided place | Doubt | Machines nobody watches | Go and look | A gauge counts as looking | Two unwatched tanks share fuel without a pipe |
| Gallery | Living pictures on walls and floors | Power | They can't cross a gap: lift a floor block | A jolt of charge turns a painted machine solid | A painted machine weighs nothing |
| Desert of hours | Time sand | Where the air moves | Sweep it up | Wet it, pump out the mud | Ripens crops and ores in minutes |
| Ship graveyard | A stowaway | The kitchen, then the engine room | Find it | Shut doors behind it until it is where you want it | Salvage; sometimes a passenger worth keeping |

- The owner's kinds are in here: hull (nanites, battlefield), heat up (star), heat down (winter), ion (power station), quantum (undecided), paradox (yesterday).
- All 31 kinds of damage in `tardis-dangers.md` stay. They become what a passenger does when nobody deals with it.
- **Storms** are the moving layer: loose things blown along by the currents. A storm carries what it last crossed, so one that came over the forest brings spores.
- **Where things lie**: currents carry them until they settle, heavy things where currents press together, light ones in the middle of loops. So the current map still says where danger is, and the static ones never move.
- The endless broadcast gives the hidden destinations of the detector a reason (`tardis-sensors.md`).

## They meet each other
Nanites and heat were the owner's idea. The same works for the others: 26 pairs do something when they share a room. Some help, some are worse than either alone.

| | |
|---|---|
| Heat + frost | Water |
| Heat + water | Steam: open a vent, or something bursts |
| Heat + vines | They burn, and so may spilled fuel |
| Water + charge | Every machine standing in the water gets the shock |
| Water + frost | Ice: a flooded room is sealed |
| Frost + mines | The fuse stops |
| Charge + mines | They go off at once |
| Charge + filings | The charge runs off along them |
| Sand + vines | A jungle in a minute |
| Song + stowaway | It comes to listen |

Players can find these out, plan with them, and build with them. Breath of the Wild works on [rules this short](https://gamesbeat.com/the-legend-of-zelda-breath-of-the-wild-makes-chemistry-just-as-important-as-physics/): elements change materials and each other. In Pacific Drive too, some of the things that
[cling to the car hurt it and others repair it](https://progameguides.com/pacific-drive/all-anomalies-in-pacific-drive-and-how-to-deal-with-them/).
The full list: `tardis-engine/remains.py`.

## What it changes for building
- **The floor plan is part of the defense**: how many rooms lie between the front and the engine, and which doors are shut.
- **Bait works**: a warm pipe to nowhere draws vines, a live cable draws filings.
- **Being curious pays**: every place has something worth fetching, so sometimes you fly into it on purpose.

## Checked in simulation
`tardis-engine/remains_test.py`, 60 straight trips over the map with lanes:

| | Nine dangers | Fourteen remains |
|---|---|---|
| Places crossed on a trip | 7.5 | 6.7 |
| Same as one of the last three | 24% | 26% |
| Different ones after 5 trips, 15 trips | 8, 9 | 11, 14 |
| Different pairs within a minute, after 5, 15, 60 trips | 28, 36, 36 | 24, 60, 89 |

So one flight doesn't feel more varied by the numbers, but the variety lasts: the nine run out of new combinations after 15 trips, the fourteen don't. Only a person can say whether each one feels different.

How many passengers get to the engine before one person has dealt with them, a trip:

| Floor plan | Doors open, hit from the front | From the side | Doors shut |
|---|---|---|---|
| Engine in front | 5.3 | 5.3 | 2.6 |
| Engine in the middle | 4.5 | 4.5 | 0.8 |
| Engine at the back | 2.3 | 3.8 | 0.2 to 0.7 |
| Engine at the end of a corridor | 0.6 | 1.3 | 0 to 0.1 |

A place that gets rid of a passenger is 400 to 850 blocks away half of the time, so 20 to 40 seconds: near enough to try, too far to be free.

## What is wrong with it
1. **Too much for one person**: nearly seven passengers a trip. A short crossing should leave little or nothing, so only staying long costs you.
2. **A long corridor with shut doors is simply best.** It needs a price. The drive and the fins have to touch the hull, so an engine far inside needs long pipes and cables, and those are what vines, frost and filings go for. Not tested.
3. **Heat gets rid of the most** (4 of 14). It has to cost the engine something, or everyone dives into stars.
4. **It is a lot of work**: 14 things that each move and look different. Start with three that touch each other: nanites, the star and the sea.
5. **"Ten minutes ago" must never copy items.** It only puts back settings, heat and cracks.

Other concepts looked at and dropped: the engine breathes the vortex (everything becomes a kind of bad fuel, so a chore); every place belongs to a creature (repeats the mod's races, and there is nothing to chart).

Progression test, scored by the plan's own author: 2 2 2 2 2 1 2 2 = 15.
