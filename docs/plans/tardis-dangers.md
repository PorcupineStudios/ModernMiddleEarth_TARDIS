# TARDIS: vortex dangers, hull, shields and torn rooms

Why the place you fly through hurts the ship, what it does exactly, and what players build against it. Goes with `tardis-engine-parts.md`; how players find the dangers is in `tardis-sensors.md`.
Status: design, 2026-12-27. Nothing is built, and no person has tried any of it. Lines marked **Owner** were decided or asked for by the owner; the rest is a suggestion.
**Still being refined** (2026-12-28): the owner isn't happy yet with the reason why the place you fly through affects the engine, and wants more flavor, more variety and a fresher concept for the dangers. The sections below are the current state, not a final one. A second concept is in `tardis-dangers-flat.md`, not approved yet.

## Why the vortex reaches the engine
**Owner**: there must be a canonical, grounded reason; the heat wave made no sense.

**One rule: the vortex is made of moving time, and the ship is not sealed against it.** A working TARDIS has a force field that
[protects it from the time vortex](https://tardis.wiki/wiki/TARDIS_force_field). This one is a wreck and has none. So wherever the ship touches the vortex, moving time gets in and does what
moving time does: it ages things, twists them, repeats them, or carries heat and charge.

It touches the vortex in five places, like a ship that takes in sea water:

| Way in | Why it has to be open | What closing it costs |
|---|---|---|
| **Drive** | It pushes against the vortex | You drift with the current |
| **Fins** | They get rid of heat into the vortex | The engine heats up |
| **Vents** | They let things out | You can't dump anything |
| **Outer wall** | It is the ship's side | Parts must sit deeper, which takes room and pipe |
| **Fuel** | Artron [comes from the vortex](https://tardis.wiki/wiki/Artron_energy) and still answers to it | Flying with less means less range |

That replaces the heat wave that came from nowhere. Where two currents press together the vortex is thick with energy and hotter than usual, so the fins can't get rid of heat. The
engine makes no more heat than before; it can't lose it. A boat's engine does the same in warm water.

The show backs the pieces: [time winds tear things apart or eat them slowly away, and upset computers](https://tardis.wiki/wiki/Time_wind); raw vortex energy
[causes power surges](https://tardis.wiki/wiki/Vortex_energy); [time loops repeat](https://tardis.wiki/wiki/Time_loop); a [time storm tore a Cyber-ship apart](https://tardis.wiki/wiki/Time_storm);
[creatures live there and scavenge wrecks](https://tardis.wiki/wiki/Vortisaur); and one stolen TARDIS had its outer shell [worn away until the inside showed](https://tardis.wiki/wiki/Time_Vortex).
Putting them together as one rule is this plan's own idea. The Doctor also once said there is nothing to hit in the vortex, so wreckage is a liberty.

## What a danger does
**Owner**: like FTL's map hazards, knowing the danger tells you exactly what will happen and how often, only not which part it hits. Each danger raises the chance of several kinds of
damage, unevenly: one very common, others rare. It must not feel repetitive, so it needs a lot of content. Damage builds up as strain instead of a dice roll.

| Danger | Where | Always happens | Beat | Throws | What can break |
|---|---|---|---|---|---|
| **Time wind** | Fast streams | Whatever faces out wears; harder the faster you fly | 10 s | wear 3, force 1 | very common: cracked pipe; uncommon: torn fin, loose joint; rare: drifting gauge, knocked off heading |
| **Shear** | Seams between two currents | Front and back of the ship age at different speeds | 9 s | force 3, wear 1 | common: loose joint, drive out of step; uncommon: stiff valve; rare: split tank |
| **Hot water** | Currents press together | Fins shed only half their heat | 12 s | heat 3, force 1 | very common: hot spot; common: steam lock; uncommon: burst pipe; rare: flooded chamber |
| **Thin water** | Currents pull apart | Fins chill, and the drive slips | 12 s | cold 3 | very common: crusted fins; common: flame-out; uncommon: clogged pipe; rare: cracked chamber |
| **Still water** | The middle of big loops | Something living takes hold | 15 s | life 3 | common: power leech, clogged pipe; uncommon: nest in the tank, blocked drive |
| **Echo** | Small tight whirls | The last ten seconds of signals play again | 12 s | echo 3 | very common: repeating valve; common: late gauge; uncommon: surging fuel; rare: reversed pump |
| **Storm** | Moves along the currents | A strike after five seconds of warning | 14 s | charge 4, force 1 | common: tripped machine, blind gauge; uncommon: arcing cell; rare: reversed pump, flash |
| **Wreckage** | Where drifting things gather | A knock every few seconds; salvage floats here | 6 s | force 4, wear 1 | common: dented pipe; uncommon: torn fin, jammed vent, blocked drive; rare: hole in the wall |
| **Bloom** | Around rifts | Tanks and cells fill by themselves | 12 s | charge 2, heat 1 | common: flooded chamber, overcharged cell, surging fuel; rare: hot spot |

The first six are read from the currents, so nothing is stored. They use only the two large currents, averaged over 120 blocks each way, which gives fewer, larger places with lanes between them
(**not yet approved by the owner**; the first map is kept as `CROWDED` in `tardis-engine/vortex_places.py`). Storms drift along the currents. Places can overlap, and then both beats run.

1. **The beat is certain.** While the ship is in the place, a hit comes every so many seconds, and it can be heard coming. Calm water lets the beat run back.
2. **The shield takes its share first.** The hull softens the rest, but part of it always gets in.
3. **What is inside strains one part.** Each danger has a deck of 12 cards in the proportions above, some of them blank. A deck is used up before it is shuffled, so a rare card stays rare without luck.
4. **A part breaks when its strain passes its integrity.** It creaks first, so the crew knows which part is next. Calm water lets strain fade.
5. **A shut way lets nothing in, and an empty pipe can't burst.** So the crew shuts what it can spare, drains the spare line, and waits.

## Two layers
**Owner** (2026-12-28, by voice):
- **Static dangers never move.** Players chart them, plan routes around them, and even automate a route.
- **Storms drift.** Players keep looking for them from afar. Once the static ones are charted, they change their filters to hear only storms.
- **Danger is spread evenly**, not worse further from the start. The space is as endless as the Minecraft world.
- **Every danger has a clumsy way to deal with it by hand** from the first flight. Automating it comes later.
- **Every danger can be detected with early gear**, at least crudely, or being caught feels random. A scrappy detector is nearly required for the first takeoff; flying without one is possible at great risk.

For this, storms need a signal of their own, since filters choose by kind and not by place.
**A problem**: in `detector_test.py` the first detector avoids 11% of the danger without filters and 48% with them. Suggestion, **not approved**: a basic danger filter among the first things players can make. It lets every danger through and nothing harmless, and doesn't say which danger it is.

## Nanites
**Owner** (2026-12-28, by voice): a field of nanites, small machines that keep chewing on the hull after the ship has left. They eat only the hull, never the devices inside. At first you patch faster than they chew. The clever answer is to find a hot place and fly into it, which burns them off.

This is a static danger. The rest here is a suggestion:
- Every 6 seconds in the field one nest takes hold. It eats a hull block every 15 seconds, and after four blocks it splits.
- You hear scratching, and see the spot. One person scrapes off a nest in 10 seconds, then puts the blocks back.
- 15 seconds in hot water kills every nest. The fins shed only half their heat there, so the engine has to be cool before you go in.

`tardis-engine/nanite_test.py`, 120 hull blocks:

| Way through the field | Nobody does anything | One person, at once | One person, a minute late | Nobody, but into the heat |
|---|---|---|---|---|
| 160 blocks | Down after 5 min | 0 blocks lost | 5 lost | 2 lost |
| 320 blocks | Down after 4 min | 0 lost | 14 lost | 4 lost |
| 640 blocks | Down after 3 min | 2 lost | **Down** after 5 min | 13 lost |
| 1,280 blocks | Down after 2.5 min | 10 lost | **Down** after 2.5 min | 42 lost |

- One person can keep up, but only when they start at once. That is the lesson the owner wants.
- A hot place is near: half of the time within 360 blocks, 18 seconds away, and nine times in ten within 620. So the heat dive nearly always works, for anyone who knows where the heat is. If that is too easy, make hot places rarer.
- The test leaves out what the heat does to the engine, and other dangers on the way.

## When the hull is gone
**Owner** (2026-12-28, by voice): the ship crash-lands somewhere along its route, not where you wanted, though not somewhere especially dangerous. The TARDIS is never lost and everything can be repaired. Repairs take long and are inconvenient on purpose, for example putting the hull blocks back one by one by hand. It teaches players to have protection ready, and holds for almost every danger. Self-repair is a late upgrade.

**Owner** (2026-12-28): the hull is made of real blocks. Every block the nanites chew out leaves a gap that lets the air out, and the player rebuilds it by hand. The blocks hold no fluid: that was agreed first and turned down later the same day.

## A broken hull lets the air out
**Owner** (2026-12-28): as in FTL, a break in the hull lets the room's oxygen out, so the room has to be sealed off until it is repaired.

`tardis-engine/air_test.py`, eight rooms, two minutes after the hull breaks. How many rooms nobody can breathe in, and how much air the other seven have left:

| Missing blocks | Door shut within 20 s | After a minute | Never |
|---|---|---|---|
| 1 | 1 room, 100% | 1 room, 100% | 0 rooms, 89% |
| 4 | 1 room, 100% | 1 room, 79% | 0 rooms, 41% and falling |
| 12 | 1 room, 98% | 1 room, 54% | 7 rooms, 16% |

- A big hole takes the whole ship's air when nobody shuts the door. A single missing block can be left open, since the ship makes air faster than it leaks. FTL players [use that too](https://ftl.fandom.com/wiki/Door_System).
- The ship makes air slowly by itself in this test. Where air comes from is open; plants would suit.

**Repairing from inside without air** is a suggestion, not approved:

| Stage | How | What it is like |
|---|---|---|
| First | Hold your breath, dash in, dash out | One breath of 15 s is enough for 7 blocks. 12 blocks take two dashes, 30 take five and a minute and a half |
| Then | An airlock players build from two doors | Going in and out costs the ship no air; without one, five dashes cost the other rooms a fifth of theirs |
| Late | A suit | One trip, half the time for a big hole |

- Staying in to finish 12 blocks costs 14 of 20 health, and 30 can't be survived. So a hole has a size at which the plan has to change.
- The air comes back once the last block is in: open the door and let the other rooms fill it, or pump it in.
- **Letting the air out on purpose** is a tool: it puts out a fire, as in FTL, and gets rid of anything that breathes.
- It fits the nanites badly in one way: they keep chewing while you catch your breath. In `nanite_test.py` people don't run out of air, so nanites are harder than its numbers say.

## Only ideas so far
- The vortex becomes a flat, two-dimensional space the ship dematerializes into, with no up or down. It has no name yet.
- Kinds of zone the owner floated: hull damage, heat up, heat down, ion, and quantum or paradox.
- An engine that breathes the vortex like a jet breathes air, so each place is what you feed it. The owner hasn't answered this one.

Turned down: static zones that slowly drift, danger that grows with distance from the start, and creases, shear lines, dense and thin patches, static fields and folds as zone types.

## The damage
31 kinds, each with its own cure. Several look the same on the needles, as the owner liked.

| Needles show | Damage | You see | What stops it | How it grows |
|---|---|---|---|---|
| Hot | Hot spot | One patch glows | Shut the fuel and flood it until it is really cold | Its heat makes more heat |
| Hot | Crusted fins | White crust on the fins | Shut the fins and let it melt | Crust makes the fins colder |
| Hot | Torn fin | A fin is missing | Less throttle, then a new fin | The next one works harder |
| Hot | Cracked pipe | Steam from one pipe | Shut that line, use the other | Flow widens it |
| Hot | Steam lock | The pump screams and nothing moves | Stop the pump and bleed the steam out | No flow, so more boils |
| Hot | Cracked chamber | Light leaks out of the chamber wall | Run below half until it is patched | Each hot and cold swing |
| Hot | Dented pipe | A pipe is pinched | Swap that piece | Pressure builds before the dent |
| Power low | Surging fuel | The flame pulses | Choke the fuel until calm | Each swing is bigger |
| Power low | Clogged pipe | A thin, steady flame | Blow the pipe back | It packs tighter |
| Power low | Power leech | One cable flickers | Cut that machine until it starves | It grows on what it eats |
| Power low | Flame-out | The chamber goes dark | Relight it with a burst from a power cell | Cells empty meanwhile |
| Power low | Flooded chamber | Thick dark smoke | Shut the fuel, open a vent until clear | Unburned fuel can flash |
| Power low | Arcing cell | Sparks from one cell | Cut it off with the divider | Sparks reach the next cell |
| Power low | Tripped machine | One machine is dead | Switch it back on | Others carry its load |
| Fuel dropping | Loose joint | Drips between two pipes | Push the joint together by hand | It shakes wider at high flow |
| Fuel dropping | Split tank | A wet line down the tank | Pump the fuel to another tank | A fuller tank leaks faster |
| Fuel dropping | Nest in the tank | Something moves behind the glass | Drain it out of a vent | It breeds |
| Fuel dropping | Flash | The fuel lights up | Shut every valve on that tank | It travels along open pipes |
| Off course | Drive out of step | One side runs ahead | Throttle that side down until they match | The pull grows |
| Off course | Knocked off heading | The stars swing past | Take a new fix, set the heading again | Every second is distance |
| Off course | Blocked drive | A grinding noise on one side | Run it backwards for a moment | It wears the drive |
| Won't obey | Stiff valve | The wheel turns slowly | Work it back and forth by hand | It slows until it seizes |
| Won't obey | Repeating valve | It moves by itself, as before | Hold it still through one repeat | The repeats get closer |
| Won't obey | Reversed pump | The pump turns the wrong way | Stop it fully, then start again | It empties what it should fill |
| Won't obey | Jammed vent | Something is wedged in it | Blast it out with pressure | Pressure backs up behind it |
| Reads wrong | Drifting gauge | It disagrees with the one beside it | Set it again from a good gauge | The error grows |
| Reads wrong | Late gauge | It shows what was true before | Run by eye until out of the loop | It falls further behind |
| Reads wrong | Blind gauge | The needle spins | Unplug it, then plug it in | Its circuit acts on nonsense |
| About to burst | Overcharged cell | A cell shines white | Spend power, fast | It keeps filling |
| About to burst | Burst pipe | A bulge, then a spray | Open a valve to let pressure out | Only full, hot pipes |
| About to burst | Hole in the wall | The vortex shows through | Patch it, or empty that room | Every beat hits harder there |

## Integrity and stability are two things
**Owner**: keep them apart. Pipes start out not very sturdy and get stronger.

| | Integrity | Stability |
|---|---|---|
| Against | What the vortex does | The machine's own malfunctions |
| When | On a danger's beat | By time alone, anywhere, even in calm water |
| Builds it up | Sturdier pipes and parts, depth inside the ship | Running below the limit, steady throttle, few patched parts |
| Going faster | Fewer beats, but wind, shear and wreckage hit harder | Fewer malfunctions a trip, but running harder makes them come sooner |

Sturdier pipe is heavier. Integrity counts hits, so each step is something new to do: cross a storm you had to go around.
The owner isn't sure whether integrity should also wear down slowly. Suggestion: no, only hits and patches lower it, since time already belongs to stability.

## Shield and hull are opposites
**Owner**: the shield protects against several damage values; the hull handles what gets past. They must be very different. The hull isn't the rooms' outer walls but a system of its own,
something like ballast: pumping something into the walls, keeping the TARDIS stable. Both are made of small parts, and invented sub-systems must be *more* efficient than standard ones.

| | Shield | Hull |
|---|---|---|
| Job | Stop a hit before it lands | Survive the hit that landed |
| Made of | Power, filters and timing | Fluids, pumps, doors and people |
| Works | In an instant, against the kinds it is set for | Slowly, room by room, against everything |
| Run from | The console and logic | Inside the ship, on foot |
| Fails | At once, when it is off or set wrong | Bit by bit, in places you can see |

## Shield
Damage comes in six kinds: wear, force, heat (or cold), charge, life and echo.
- **Emitter**: covers the ship's side near it with a field. In: Strength. Costs power by the second, more to start, none when off.
- **Filter**: a material in front of the emitter. Bare, it stops 1 of everything. Iron: force and wear. Glass: charge and life. Copper: echo. Cork: heat, cold, some force.
- A field over the fins keeps their heat in; a field over the drive stops the drive.

`tardis-engine/shield_test.py`, 30 trips:

| Shield | Gets past, a trip | Power, a trip |
|---|---|---|
| None | 19.3 | 0 |
| Bare emitter, always on (the obvious one) | 10.4 | 194 |
| Bare emitter, on only for each beat | 10.4 | 48 |
| Iron filter, on only for each beat | 9.3 | 48 |
| Four emitters with four filters, logic picks the one that suits the danger, on only for each beat | 2.4 | 48 |

So the invented one stops more for about a quarter of the power. It works because a danger's beat is certain. The right filter stops most dangers of ordinary strength completely, which is too good: stronger places
must get past it.

## Hull
**Shelved by the owner (2026-12-28).** Don't work on the hull until the owner brings it back. Offered last and not answered: general devices in sockets that every prefab room has, or one player-built hull machine that sends strength to each room.

**Turned down by the owner (2026-12-28): the fluid hull.** Nothing is pumped into the hull: no plasm, ribs, drains or spill. The text below is kept for when the hull comes back; don't build from it.
What still holds: the hull is made of real blocks that are rebuilt by hand, a break lets the room's air out, repairs are manual at first, the hull is very dear to upgrade and damage never stops mattering, and hull contraptions need as much freedom as the engine's while a simple hull stays easy.

**Constraint from the owner (2026-12-28)**: hull contraptions have to work with prefab rooms, whose walls the player didn't build. Three ideas were turned down for that: wired panels that slide, swing or let go; panels that carry a charge; and a frame of beams and jacks.

**Why it exists.** A TARDIS's rooms are bubbles of space held open inside the vortex, which presses in on all of them. What holds them open is **plasm** in the walls, a thick fluid named after the show's
[plasmic shell](https://tardis.wiki/wiki/Plasmic_shell). It is a submarine turned around: not water kept out of a steel tube, but a tube that exists only while it is kept pumped up.

What a hit does to the room it lands on: some of it always gets in, plasm is knocked out of the walls, and a soft wall cracks. Then two fluids move at once:
- **Plasm leaks out**, so the wall gets softer and the next hit does more.
- **Spill seeps in.** In the show [time spillage](https://tardis.wiki/wiki/Time_spillage) made engineers age in moments. A room with spill in it wears out everything inside, and it runs on through open doors.

| Part | What it does |
|---|---|
| **Rib** (new) | Joins a pipe to the walls of its room, so plasm can go in or be drawn out |
| **Drain** (new) | A grate in the floor that takes up spill |
| **Door** (new) | Shut, it holds back spill and air. People have to open it |
| Tank, pipe, valve, pump, gauge | The same ones as the engine's |

The crew's jobs at once: feed plasm to the softest room, drain the wet one, patch cracks, and decide which doors to shut and which room to give up.
**Uneven walls pull the ship to one side**, so plasm is also its trim.

What players could make of it, with no part made for it:
- **Emergency blow**: a tank under pressure and one valve that fills one room's walls at once, as a submarine blows its tanks.
- **Trim steering**: moving plasm from side to side turns the ship with the drive off, unseen by anything that listens for a drive.
- **Ripening room**: time runs fast in spill, so a room flooded on purpose grows crops or ages things quickly. The parts in it wear out as well.
- **Spill burner**: feed the spill to a chamber. It is raw vortex energy, so it is free fuel that surges.
- **Hollow room**: an empty room on the side facing the wind, left soft, so that hits spend themselves there.

### Repairs and upgrades
**Owner**: all repairs are manual at first. The hull is one of the most expensive things to upgrade, very hard to upgrade, and never good enough that damage stops or means nothing.

| Stage | What changes for the crew |
|---|---|
| 1 | Hand pump, hand patches, doors by hand. One person runs from room to room |
| 2 | Powered pumps, and valves worked from a panel. Patching is still by hand |
| 3 | Gauges and the player's own logic: feed the softest room, shut the door of a wet one |
| 4, very late | Ribs that close small cracks by themselves, slowly, for a lot of plasm. Holes still need a person |

What keeps it from ever being finished, without a hidden handicap:
1. Even a full wall lets a third of each hit in.
2. Nearly every hit cracks the wall. A fuller wall gets fewer cracks, and only a light hit leaves none.
3. A wall holds only so much; more makes it bulge and crack.
4. Plasm is heavy, so a full hull is slower and meets more beats.
5. Every room needs its share, so a bigger TARDIS is harder to hold.
6. Plasm grows slowly from Artron and is dear. This is the real price of the hull.

Some places are stronger than others, and the best routes and finds should lie past them. So a better hull opens new water; it doesn't make the old danger pointless.

`tardis-engine/hull_test.py`, eight rooms, three trips without landing, one person patching:

| Hull | Damage inside | Cracks patched | Rooms lost | In places twice as strong: damage, patches, rooms |
|---|---|---|---|---|
| 20 plasm | 53.5 | 40 | 0.10 | 138, 59, 1.45 |
| 60 plasm | 44.3 | 34 | 0.15 | 114, 59, 1.20 |
| 160 plasm | 25.5 | 18 | 0.00 | 105, 62, 1.10 |
| 300 plasm | 28.2 | 19 | 0.00 | 112, 69, 1.10 |
| 60 plasm, nobody patches | 121.0 | 0 | 2.75 | |
| 60 plasm, nobody pumps | 159.2 | 36 | 0.15 | |
| 160 plasm, a shield taking 2 off each hit | 11.7 | 0 | 0.00 | 51, 41, 0.15 |

The best hull halves the damage and still leaves 18 cracks to run to; without anyone patching, even it loses rooms (1.9). More than 160 plasm is worse, not better: too heavy.
In the first version a full hull hardly ever cracked, which made damage mean nothing.
**Owner** (2026-12-28): the best hull together with a good shield may leave nothing to patch in ordinary places. That is a fair reward late in the game; strong places still leave about 40 cracks.
Choosing three rooms to hold instead of all eight made almost no difference, so that choice isn't interesting yet.

## Holes, air and torn-off rooms
**Owner**: large damage should hurt the whole TARDIS, even tear a room off, with airlocks against losing the air, and it must be reversible: the room regrows for a lot of energy. The steps are a suggestion.

| Step | What happens | What the crew can do |
|---|---|---|
| Creak | The wall groans and bends | Leave the danger, slow down, shield that side |
| Crack | Plasm and air hiss out, spill seeps in | Pump, drain, patch |
| Hole | Air streams out, loose things and people are pulled at, each beat strikes the parts in that room directly | Shut the door, put on a suit and patch, or lead the pull somewhere harmless |
| Tearing | The room's frame glows; about 30 s of warning, and the Cloister Bell | Get out, shut the pipes to that room, let it go |
| Gone | The doorway opens on the vortex; every pipe and cable into it is cut | Live without what was in it until it regrows |

- One hit never skips a step, and a room can only tear while it has an open hole.
- **Air is a fluid** like fuel, coolant and plasm: tanks, pipes, pumps, valves and gauges carry it. An airlock is two doors, a pump and a little logic, so players build it themselves.
- The console room can crack but never tear off, so nobody is stranded. Someone in a torn room is thrown back to the console room, hurt.
- **Letting go on purpose** is a tool too: it throws off a nest, stops a fuel fire, and pushes the ship. The Fifth Doctor [jettisoned a third of the ship](https://tardis.wiki/wiki/The_Doctor%27s_TARDIS) to change its course.
- **Regrowing**: the TARDIS keeps the room as it was, chests included, as the show's [holding ring](https://tardis.wiki/wiki/The_Doctor%27s_TARDIS) keeps old rooms. It grows back over time while it is fed Artron, dearer for bigger rooms, the walls first and the contents last. Nothing a player built is lost for good.

Already in the mod: the Architect lifts a whole room with its contents and sets it down elsewhere (`interior/Architect`), so tearing off and regrowing is the same step with a wait between. Not in the mod: removing a room, air in rooms.
Risk: copying items by crashing in the middle. The room must be saved before it is cleared, and given back only once.

## Is it varied enough?
`tardis-engine/variety_test.py`, 60 trips in a straight line, nobody getting ready:

| | First version, five groups | This version |
|---|---|---|
| Damage a trip | 4.0 | 4.2 |
| Same damage as one of the last three | 31% | 13% |
| Different kinds after 5 trips, after 15 | 10, 11 | 18, 26 |
| Trips with the same set of damage as an earlier one | 6 | 2 |

The most common damage, a cracked pipe, is 14% of it all. With sturdier parts there is less damage, and so less variety: 15 kinds after 15 trips.
Knowing the danger and shutting its main way in cut damage by 58%; always shutting the fins, by 20%.
With weak parts and a shaky engine a trip has 4.2 hits of damage and 2.9 malfunctions; sturdy parts make that 0.0 and 2.9, a stable engine 4.2 and 0.3. Parts that take three hits are too good.

**Not simulated**: the parts reacting to this damage (the engine tests know only six kinds), tearing, regrowing, the shield's effect on the fins, trim, and any of the hull inventions. Wreckage, rifts and storms were placed by hand in the test.
Progression test, scored by the plan's own author: dangers 2 2 2 2 2 2 2 1 = 15; shield 2 2 2 2 2 2 2 2 = 16; hull 2 2 2 2 2 2 1 2 = 15; torn rooms 2 1 2 2 2 2 1 2 = 14.
