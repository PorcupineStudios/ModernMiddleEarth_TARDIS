# Ring Realms: a player's-eye audit (2026-12-04)

Aaron, 2026-12-04: "Now audit the code and gameplay, think through it from a players perspective what kind of
experience the mod is so far and how we can change that experience to be better and more fun and interesting".

This was written by reading the code and data on PR #179 (phases 1 to 4), not by playing a real game. What a player
would see is worked out from the code; nothing here was watched in a client except the colonist screen and the
animations, which were opened headless earlier (see `ringrealms/CLAUDE.md`, "Not verified yet").

## The short version

Ring Realms today is a **deep simulation with a thin game on top**. Underneath it is a lot of real work: crops,
quarries, herds and goods are all real, and so are couriers, markets, caravans, crime and justice. A player would
mostly meet it through menus, though. Little in the world tells them what is happening or why it matters. There is
no danger, no clear goal past "level up", and almost no feedback when something good or bad happens. The colonists
are well modelled and nearly silent.

The biggest gains now come from **showing** the simulation and **giving it stakes**, not from adding more systems.
That means: let a player start without commands, have colonists speak and react, report what happened, and add
threats and wants that pull the player into the world.

## A player's first hours, step by step

1. **Getting a Town Hall.** The Town Hall has no recipe (`data/ringrealms/recipe/` has only the plaque, machine
   post and oil), so a survival player can't found a colony at all without creative or `/give`. Founding is gated by
   prestige, and prestige is a stub that is always 0 (`RRConfig.FOUNDING_PRESTIGE`, `sim/Prestige`).
2. **Founding.** Placing the Hall founds the colony: four settlers arrive (`first_settlers`) with 24 bread and 16
   seeds. Nothing in the world marks the moment: no sound, no arrival walk, no message. The player has to know to
   right-click the Hall.
3. **The first night.** There are no beds and no house, so settlers sleep on the ground by the Hall
   (`Schedules.place`). Nobody asks for anything. Immigration waits for a free bed, so the colony sits at four until
   the player works out that houses need a Building Plaque, a closed room and beds, and that the type must be picked
   on the plaque's screen.
4. **Making it work.** Every building is a plaque, a scan, then a type picked from tabs, and that is clear once
   learned. The work tab shows "jobs nobody can hold yet", but not what to build next or why. Farms need fences and
   a gate (bodies open gates), quarries need bare rock, and so on. All of it shows on the plaque's requirement list,
   which is good, but only once the player has thought to hang a plaque there.
5. **Watching.** Near the colony, bodies farm, fell, dig, haul and sleep, and other jobs stand at their station
   with a tool and an animation. Off work, at "eat" and "leisure", they wander within three blocks of a spot
   (`ActivityGoal`, default branch). They never eat at a table, sit, talk or visit the tavern. A busy colony and an
   idle one look much the same at a glance.
6. **Growing.** Level 2 (Hamlet) needs 8 people, 2 houses and a kitchen. Levels raise policy complexity and points.
   Research, rules, justice, markets and caravans open up from there. Each is deep, but each lives in a tab.
7. **What could go wrong.** Hunger, low mood, quarrels, theft and desertion. Monsters ignore colonists: zombies
   hunt players and villagers, and colonists are neither. Colonists don't drown or suffocate
   (`ColonistEntity.isInvulnerableTo`). Guards keep the peace but never fight. Nothing outside the colony ever
   threatens it.

## What is already good

- **Everything is real.** Crops are reaped, rock is dug, animals are bred and butchered, and goods move in chests
  that the player can open. This is the mod's strongest idea, and it is rare: TekTopia and MineColonies fake much
  more.
- **The plaque.** One block, one screen, clear requirements, and lock icons that say why. It is easy to learn and
  hard to get wrong.
- **People with depth.** Races, traits, prejudice that fades or lasts, morality, crimes and verdicts. This is
  RimWorld material.
- **Rules.** One editor for automation, with named caravans and readings, and JSON import and export.
- **Trade.** Markets, policies on taking and giving, lands with their own goods, caravans that need roads and
  bridges. This gives a reason to found a second colony and to build infrastructure.

## What holds it back

### 1. You can't start in survival
There is no Town Hall recipe, and prestige can't be earned. A new player is stuck before minute one.

### 2. The simulation is invisible
- Events (arrivals, deaths, crimes, verdicts, caravans, levels) go to the history log only (`sim/Events.log`).
  No screen shows them and the player is never told.
- Thoughts (46 kinds) drive mood but only show on one colonist's screen.
- The Overview tab gives numbers (mood, food days, policy budget) but not what is wrong, what is next, or what
  changed since the player last looked.

### 3. Colonists are props more than people
They don't greet the owner, complain, celebrate, gossip or ask for things. Off work they wander. A colonist's
story (an Orc and an Elf in one house, a thief caught by a lying witness, a slave escaping) is rich in the data and
silent in the world.

### 4. No pressure and no goal
There are no raids, wild animals, sickness, fires, winters that bite, or bad harvests. Mood and food are the only
pressures, and a colony with a farm and a kitchen is safe for good. "Next level" is the only goal and it is just a
headcount and some rooms.

### 5. Too much happens in menus
Research, justice, policies, rules, caravans, markets: each is a tab. The world rarely shows any of it. A caravan
leaves the colony as a state change, not as a line of people and mules going out of the gate.

### 6. The economy loops inward
Markets and caravans work, but a lone player has few reasons to trade. Nobody else wants anything, there are no
travelling merchants, and LOTR's factions and NPC towns don't buy from or sell to a colony.

### 7. Rules have nothing to react to
The rule editor is the mod's signature, but today it mostly sets quotas and sends caravans. It is most fun when
rules answer events (a raid seen, a harvest failing, a price spike), and those events don't exist yet.

## Proposals, from quick to big

Each comes with what the player would feel. Numbers go in data, as always.

### A. Start and first hour (small, do first)
1. **A Town Hall recipe**, and a **Charter** item from LOTR or vanilla play (a village's bell, a waystone, an
   alignment milestone) until prestige is real. *Feel: "I can start."*
2. **A founding moment**: settlers walk in from the edge of view with their packs, the bell rings, and the colony's
   name shows as a title. *Feel: "this is mine now."*
3. **A first-steps guide** on the Overview tab, built from the colony's own state: "Your settlers have no beds.
   Build a room with a door and beds, hang a Building Plaque inside and choose House." Each step ticks itself off.
   *Feel: never lost, never reading a wiki.*
4. **Wants on the Hall.** A small speech bubble or banner over the Hall or a colonist when something is badly needed
   (no beds, no food in 2 days, a broken bridge). *Feel: the colony asks, the player answers.*

### B. Make the life visible (medium)
1. **A colony journal**: a feed on the Overview tab and in chat (owner only, with a CLIENT config to quiet it) of
   arrivals, deaths, crimes and verdicts, caravans back with profit, levels, research done and quarrels. It is
   already written to the history log. *Feel: stories, not stats.*
2. **Barks**: short lines colonists say near the owner, picked from their top thoughts and traits ("The Orc snores
   again", "Fresh bread today!"), as text over the head and a sound. Lines in lang files per race. *Feel: people.*
3. **Real off-work life**: eat at the kitchen's tables, sit on seats in the tavern, gather at the Hall for festivals,
   children play, and a body that is sad walks slowly. The rooms and blocks are already tagged (`seats`, `cooking`).
   *Feel: a living town.*
4. **Caravans you can see**: when a caravan leaves or comes home while a player is near, bodies and pack animals
   walk the first and last stretch of the route out of the gate. *Feel: "there they go."*
5. **Moodlets on hover** on the People tab, and a colony-wide "biggest worries" list. *Feel: knowing what to fix.*

### C. Stakes and wants (bigger)
1. **Threats in waves, scaled to wealth**: wolves and bandits on any map, orcs and wargs in LOTR through data
   (`data/lotr_port/ringrealms/...`). Guards and militia (the `militia` policy exists) fight as bodies, unwatched as
   a quick battle roll. Walls and gates matter. Colonists can be hurt and mourned. *Feel: tension, and a reason to
   build walls and train guards.*
2. **Seasons that bite**: winter stops crops (LOTR's seasons and the api's `Providers.season` already exist), so
   granaries, firewood and the temperature need start to matter. *Feel: planning.*
3. **Requests from colonists**: a colonist asks for a good ("I'd love some pipe-weed"), a room or a policy, with a
   mood reward and a time limit. Requests can name other lands' goods, which gives caravans a reason. *Feel: small
   goals every day.*
4. **Visitors**: travelling merchants, pilgrims and refugees arrive at the market and the Hall. In LOTR, faction NPC
   traders come by. Refugees bring rare races. *Feel: the world comes to you.*
5. **Disasters, rarely**: fire in a thatched house, blight in a field, a flood in a riverside farm. Each has a
   counter (a well, crop rotation research, a raised bank). *Feel: "glad I built that".*

### D. Goals and the long game (biggest)
1. **Levels with a feast**: reaching a level is an event with a festival and a new title, and each level asks for
   something distinct (a market at Village, walls at Town, a court at City), not only more houses.
2. **Prestige you earn**: from levels, trade, defending, famous colonists and finished research. It unlocks the
   second colony, as designed.
3. **Legacies**: named colonists who did something (a hero guard, a master smith) get a plaque or statue, and the
   history log keeps their story for the TARDIS to visit.
4. **Rules that answer events**: triggers "on raid seen", "on caravan home", "on season start" and "on a want",
   so the player's automations meet real problems.

## Code findings from the same pass

These are not about fun but would bite a player:
- **No Town Hall recipe** (above). Same for any way to earn prestige.
- **Colonists are immune to drowning and suffocation** and ignored by monsters, so bodies can never be in danger. That
  is fine for now, but threats will need it changed with care (bodies are put down when stuck by `rescue`).
- **Caravans are unwatched only**: a caravan's members just vanish from a watched colony.
- **The courier body test** (`LogisticsTests.courierBodyCarries`) failed on CI once with "job -, target -"; it
  passed on later runs and here. Its cause is not found yet; `ActivityGoal.debug()` now says why a body had no trip.
- **Known debt** already in `ringrealms/CLAUDE.md`: need supply numbers in `ColonySim.supply`, newcomer rolls in
  `Recruit` and the 96-day year in the rule reading `season_day` are still Java constants, not data.
- **Screens not seen in a client**: colony, plaque, rule editor and market screens. A playtest pass (headless
  screenshots of each tab) would catch layout problems before players do.

## Built so far

- **B1, B2, B3** (2026-12-08): the journal (colony screen Journal tab; Aaron: nothing in chat, no "since you were last
  here" line), barks and reactions from data, and off-work life (seats, talk, feast days, mood in the walk), with
  idle workers waiting at their station. Details in `ringrealms/CLAUDE.md`, "A colony's life, shown".

## Suggested order

1. **A** (start and first hour): small, and without it nobody plays at all.
2. **B1, B2, B3** (journal, barks, real off-work life): most of the "alive" feeling for the effort.
3. **C1 with C2** (threats and winters): the stakes that make A and B matter.
4. **C3, C4** (requests and visitors): daily goals and a reason to trade.
5. **D**, then the design's own later phases (territory, diplomacy, war), which C1 starts.
