# Ring Realms: design interview (Aaron's answers)

Started 2026-12-02. A running record of Aaron's answers about Ring Realms, the colonist and kingdoms mod
(TekTopia-like living colonies plus an RTS layer, across modded dimensions and races). Each round adds his answers
under its topic. The design built from it is `docs/plans/ring-realms.md`; this file is the record of what Aaron said.

## What already exists (start point for the questions)

Most of the 1.7.10 RingRealms has been rebuilt inside `lotr_port` (`colony/`, `society/`, `war/`, `journey/`,
`road/`, `ai/`, `colonist/`): see `lotr/docs/colonies-and-kingdoms.md`, `colonies.md`, `colonists.md` and the plan
`docs/plans/colony-core.md`. In short:

- Colonies: a Charter founds a Hall; immigration by approval on a board; rare races recruited through envoy quests.
- Buildings: player-built rooms registered by a Building Plaque; types by measured contents.
- Work: jobs and recipes in data, mostly simulated (bodies walk about only near players, capped).
- People: traits, one happiness number from mood memories, kin and households, quarrels, grudges, brawls, unity.
- Policies: Hall events (feasts, weddings) and edicts with slots and upkeep.
- Research: tiers of research points, a tech tree in lanes with forks, milestones.
- Economy: colony stock and treasury, a market with prices from stock, caravans with rule trees, delivery hatches.
- Roads: worn by traffic, built up by waymakers (plan `docs/plans/roads.md`).
- Wars: declare, muster, march, siege the Hall, raids, peace terms, vassals, AI rulers with counted armies.
- Scale budget: 50 colonies of 120 colonists inside 2 ms a tick (GameTest).

## Answers

### 1. Vision and scope
Aaron, 2026-12-02:
- **Its own mod**, separate from `lotr_port`, and a **fresh design**: the colony code already in `lotr_port` and the
  1.7.10 RingRealms list are sources of questions and parts, not law ("I don't think that AI understood my vision").
- **Work is visible when you're there, simulated when nobody is looking**, with smart catch-up so a place looks like
  time has passed since you last saw it (crops grown, piles moved, people elsewhere).
- **RTS means armies, Mount and Blade style.** You lead troops in person or from afar, with a partial strategic map.
  The piece taken from RTS games is **bot factions that live and grow**, which a server can switch off when it has
  enough players.
- **Players build.** Colonists help build blueprints through a schematic mod (the modern Schematica equivalent, to
  pick), and use the time-travel record to **repair their city after a destructive siege**.
- **Scale:** at least 5 colonies per player, at least 100 colonists per colony, and a fast server. Performance cheats
  are fine only when they take nothing away from what players see.
- **No fixed endgame; it is a multiplayer sandbox.** Peace, conquering Middle-earth, good against evil, roleplay and
  diplomacy are up to players. Expansion is rewarded: sieges and raids take the enemy's resources, and automation is
  **biome specific** (for mithril you need a foothold in the Misty Mountains and mines there).
- **Forgiving to survive, hard to master and optimise.** Revolts and starvation exist. Difficulty is configurable.
  Offline players' colonies need a rule (multiplayer round).
- **Inspirations:** RimWorld, Bannerlord (Mount and Blade), Dwarf Fortress.

### 2. Races, relations and prejudice
Aaron, 2026-12-02:
- **Three levels: race, subrace, rare species.**
  - Races (Man, Dwarf, Elf, Hobbit, Orc...). Colonists are generalists: most can do most work. A race can be barred
    from a work type or take a skill penalty in it.
  - Subraces (Gondorian, Rohirrim...) inherit almost everything from their race and use LOTR's faction names. **Rolled
    after the race**: a race with 10 subraces still has weight 1 in the first roll, then a second roll picks the
    subrace. A subrace's skill changes are small. **The big difference is alignment.** Until fully acclimated to your
    faction, they keep their home faction's grudges and opinions.
  - Rare species (Trolls, Ents, Beornings...). They have custom behaviour outside the normal jobs, can be heavily
    limited, and get special abilities. Each species has a cap per colony and its own housing rules.
- **Other dimensions:** Narnia-style talking animals and fauns are on the roadmap, not now. Other mods must be able to
  add races easily (hooks). **Colonists must handle changing dimensions.** A colony can live **inside the TARDIS** and
  still detect and work exterior buildings (mines, forestry) outside the door. Oxygen Not Included: Spaced Out is a
  reference.
- **Mixed colonies:** all races can live together, with friction. Fights break out; soldiers keep the peace;
  policies help cohesion.
- **Prejudice changes over time.** It starts as the home faction's bias and acclimates toward your colony's
  alignment. Traits raise or lower bigotry. Race hatreds can outlast acclimation (Elves and Orcs), and some pairs
  are more neutral. Making opposed races get along is very hard and needs careful **neighbourhood placement**.
  **Segregated workplaces and community buildings are always an option** (an Orc-only tavern).
- **How dark: all of it.** That includes refusing to work beside a race, segregation, riots, expulsion, lynchings and
  **slavery**. Slaves can't do every job and try to escape when they get a chance. **Slave handler** is a profession.
  RimWorld's prisoners, slaves, executions and social fights are the reference.
- **Race differences: all of them.** Lifespan, birth rate, diet, needs, skills, work speed, combat and day or night
  activity all differ. Build style works through **beauty**: each race's own blocks raise its beauty need (Elves like
  Elvish blocks). Alternative breeding for some races is wanted.
- **Recruitment uses many weights:** the colony's location, who rules that land, your alignment, your race and more.
  Special NPCs in the world offer **recruitment quests** gated by alignment. They join with better skills than
  immigrants.
- **Morality per colonist.** Good and evil mostly comes from players' roleplay, but each colonist has a good/evil value
  that moves. Races have a **natural morality** it is pulled back toward and a **corruption resistance**. Policies
  shift morality, which changes mood reactions to looting, executions, fights and so on.
- **Diplomacy:** alliances, treaties, trade pacts, marriages (to an extent), vassals, tribute, and betrayal with
  limits and warnings. Between players it's the same set, with players accepting or refusing.
- **Mixed offspring:** not for every race. Men and Elves **rarely** have children; it is an event that gives every
  Elf colonist a mood debuff. Subraces of one race interbreed, and their children are native to your kingdom.
- **Bot rulers are generated**, with some canon lords' names among them. They age and die, and **players can take
  their crown**: a multi-step questline lets a player become ruler of a realm they're pledged to (details later).
### 3. Colonies and living cities
Aaron, 2026-12-02:
- **Founding is cheap but gated by Prestige**, and comes mid-game (numbers to set). Settlements have **levels**, but
  every level runs the same systems; a level only unlocks things.
- **Influence holds land, tile by tile.** It grows naturally and by conquest. Colonies give influence to nearby tiles
  by size and level, and patrolling armies give influence near them. Influence is local, not one number for the
  kingdom, but some buffs apply to every tile (+1 to all kingdom tiles). Border tiles make **influence rolls**: the
  higher the neighbour's influence, the likelier it takes the tile. **Overexpansion** is a real danger that can lose
  influence fast.
- **Founding inside a realm's land is allowed**, but you become its major enemy at once and it attacks you wave after
  wave (like settling too close to an enemy in RimWorld). Unclaimed land is the best place.
- **A living city: all of it** (meals together, tavern, children playing, gossip, patrols, markets, festivals,
  courting, funerals). Colonists keep schedules that are cheap or faked but immersive, like Cities: Skylines' people.
- **Homes are rooms you mark** (room fill). **Districts are painted**, like Cities: Skylines districts. Home quality
  comes from quality blocks and size (up to a cap). **Utilities** are special blocks whose bonus only counts when a
  condition is met (a sink needs water piped to it with Create).

### 4. Needs, moods and stats
Aaron, 2026-12-02:
- **Needs:** food, rest, recreation, beauty, comfort, social, safety, temperature, plus hooks for race needs.
- **Food:** nutrition and food quality per race are likely. Custom crops in the style of Pam's HarvestCraft, tied to
  the seasons, make farms seasonal. **Starvation in steps:** mood, then work performance, then sick in bed, then
  death.
- **Mood:** RimWorld-style thoughts with breaks at thresholds, and inspirations when mood is high.
- **Skills and stats:** most jobs have their own skill, and some jobs share one. **Passions come mostly from race**,
  with very rare outliers. **Stats** are separate from skills and also affect work: strength, intelligence, charisma,
  wisdom and dexterity.
- **Life cycle:** one day is one year. Races differ in the age they come of age and in lifespan. Some, like Elves,
  never die of old age but take longer to grow up. **Sailing West** is an event.
- **Health starts basic:** general health, with injuries and sickness per colonist.
- **Revolts typically start a civil war.**
- **Faith:** left out for now.
### 5. Policies and government
Aaron, 2026-12-02:
- **Prestige belongs to the player.** It comes from questlines, kingdom size, sieges won and similar. It is lost by
  losing land and by defeats. It weighs into many biases (recruitment and more), but mainly it is a **requirement**
  for things and for research.
- **Influence tiles are LOTR map pixels** (the map's resolution may be raised). Influence decays with distance from
  the capital, colonies, soldier patrols and so on.
- **Policies: Stellaris-style, with great depth and a lot of content.** Colony level gives **complexity**, the budget
  of how many policies you hold (each policy has its own complexity). Policies also have a **point cost that can be
  positive or negative**, so taking bad policies pays for good ones. Stellaris is the reference for the sheer number.
- **Government is per colony (more like mayors than rulers)** and is itself policy: democracy, tribal, monarchy,
  socialism, capitalism, communism and so on. **Corruption** exists, including rigged elections.
- **Crime and justice:** most real crimes, including theft, assault, murder, desertion and escaped slaves. Crimes are
  caught by you, by witnesses (some false) and by guards. Policies decide how cases are judged, including trial by
  court. Witnesses, guards and judges can all be corrupt.

### 6. Automation and work
Aaron, 2026-12-02:
- **Governors, stewards or mayors run colonies by player rules.** The rule system is almost programming, built from
  **Scratch-style blocks** so non-technical players can use it. The same system drives governors, caravan trips,
  workloads and more: everything is customisable and set by the player. **Default loadouts**, with **import and
  export**. Corruption makes governors sometimes stray from the rules.
- **Most things are automatic**, changed by policies and rule sets.
- **Create gets a patch that changes its progression.** Precision mechanisms are made by hand by colonists; machines
  need colonists to man them and regular fixing and oil. Machines replace some jobs, but late-game jobs keep
  colonists relevant.
- **Hauling is physical.** Colony chests are not locked to players; policies set how players can take and give items
  (including automated imports). **Trade caravans are crucial**, since no colony has every regional item. Caravans
  use carts; Create trains or physics wagons are roadmap.
- **Work sites are fenced areas.** A room fill over fences that ignores height and only checks floor and fences. A
  fenced field can be a farm, orchard, ranch and so on. A new marker block replaces the plaque for these.

### 7. Research and the tech tree
Aaron, 2026-12-02:
- **Graveyard Keeper style** in what it unlocks. Points come from colonists' labour, time and consumed items (paper
  and books for tier 1).
- **Race-specific research** can only be worked by researchers of that race.
- Unlocks advanced buildings, new colony recipes, perk upgrades and policy options.
- **Looting a library** gives research points, a very small share of what it held (most is lost in the raid).
  **Allies can trade research points.**
### 8. Caravans, roads and the economy
Aaron, 2026-12-02:
- **Currencies with exchange.** Bad policies can cause **hyperinflation**. **Barter is a policy.** Whether the
  treasury is per colony or per kingdom is set by kingdom policy.
- **Regional goods are exclusive**, many of them down to the biome, so players spread out, run caravans and trade
  across kingdoms. Other mods must be able to add them easily (hooks).
- **Supply and demand market per colony.**
- **Wages, spending and wealth classes:** yes to all.
- **Caravans:** you choose how many merchants, animals and guards go in a group. A caravan shows on the Middle-earth
  map to its owner and optionally to allies; **watchtowers see enemy caravans**. **Raiding caravans is intended.**
  Carrying progresses: merchants carry goods by hand, then pack animals, then carts, then Create vehicles. Mounts make
  merchants faster.
- **Road danger:** neutral threats (easier) and coordinated attacks (harder), so guards patrol and travel with
  caravans.
- **Roads: the existing roads plan stands.** A route walked often enough wears a low-tier path. Caravan routes and
  roads are **drawn in a special menu**. Waymakers raise a road's quality, making it faster to travel for everyone,
  players included.
- **Roads as strategy:** they carry influence (less decay along them) and speed. **Bridges are especially good to
  blockade.** Blockades are a valid strategy, alongside **open borders and tolls**.
- **Bot realms trade too**, by smart rules with difficulty levels.
- **Inflation yes; loans between players yes.**
- **Rule blocks:** many readable variables and manual variables, maths, if/then and logic gates. **Blocks are
  unlocked by colony level and research.** They can read everything listed (stock, season, time, threats, mood,
  prices, war state, caravans out) and do almost anything a player can (send a named caravan group, set production
  targets, draft and so on). Import and export are JSON. One universal editor, split into categories.
- **Armies must be fed.** Most Art of War principles should hold (supply lines, foraging, starving a siege).
### 9. Conquest, sieges and RTS controls
Aaron, 2026-12-02:
- **Soldiers fight; villagers stand their ground only under the right policy.** A Bannerlord-style promotion system
  comes later. At first, **stats and equipment** set attack, health and so on. Equipment is standardised by
  **loadouts** that hook into the rule blocks (for example a rule that fires on "soldier trained").
- **Large battles.** At least 25 against 25, more if possible. (Research on how Bannerlord manages it: below.)
- **Armies move on the map.** You set patrols and targets there. Far battles auto-resolve. You can be there in person;
  **watching from afar takes a palantír**.
- **Bodies near players, simulation otherwise**, and a simulated battle turns into bodies on the spot when a player
  arrives.
- **Sieges: everything** (rams, ladders, towers, trebuchets and catapults, sappers, fire, starving out, sallies,
  manned walls). **Fully destructive, no limits**; construction colonists rebuild. **Won by surrender or by holding
  the Town Hall.**
- **Occupation:** conquered colonists hate your people for a while, as immigrants keep their home alignment. The
  exception: people who hated their old king are quickly won over by changing the policies they hated.
- **Death is mostly permanent.** Later: resurrection, or turning the dead into wraiths or Nazgûl through rare-species
  colonists or special items such as the One Ring. Also a **rescue mission through time**: at a large paradox cost,
  snatch a colonist from the moment before death. If they weren't going to die then, no copy is made; there is only
  ever one of each colonist.
- **War reasons:** depending on culture, colonists resent frivolous wars or demand wars. **War claims** remove the
  penalty.
- **The crown questline:** high alignment, a pledge, then a pledge-only quest that differs by kingdom. Gondor: prove
  your heritage to take the throne from the Steward, which means finding the sword that was broken.
- **Gear:** soldiers wear what the colony makes, quality matters, and race gear matters. Armour and weapon presets,
  plus rule blocks that fire when a soldier finishes training.
- **Fear and morale are combat strategy** (Art of War principles).
- **Ships and naval warfare:** wanted, roadmap.

**How Bannerlord keeps big battles cheap.** Web search was blocked in this session, so this is from general knowledge
and should be checked before it is relied on:
- A hard cap on live agents (the battle size setting, a few hundred up to about 1,000 soldiers), with the rest of
  each army arriving as **reinforcement waves** when troops die or flee.
- **Formation-level AI.** Team tactics pick a behaviour for each formation, and each soldier only keeps its slot in
  the formation and fights whoever is next to it. The expensive thinking happens a few times per formation, not per
  soldier.
- **Level of detail.** Far agents animate and update less often. Corpses and dropped items are cleared.
- What it suggests for Minecraft: a squad brain per formation that plans movement once (one path or flow field shared
  by the squad), soldiers as light entities steering to slots; reduced tick rate for soldiers far from any player;
  waves to keep live bodies under a server cap while the rest stay in the simulation; simulated fighting between
  squads that no player can see, even inside a battle with bodies.
### 10. Dimensions and other mods
Aaron, 2026-12-02:
- **TARDIS colony:** a way to **recall every colonist inside**; they start pathfinding into the TARDIS and can open
  and close its door, and you can see whether all are inside. **Exterior buildings go inactive but keep all their
  rules and settings.**
- **Influence outside Middle-earth:** later, but eventually every area gets a map and influence.
- **Through portals:** yes, intentionally. **Pathfinding must understand travel between dimensions.**
- **Time travel:** not decided. Simulating present and past colonies together is too much compute, so either a very
  simple past or Doctor Who's **fixed moments in time**: a recording that can be watched but not changed.
- **Other mods:** Create's schematics are enough for building. JEI and Jade yes. Map mods yes (custom maps later use
  the same hooks). **Immersive Portals yes: colonists must understand it to enter and leave the TARDIS.** Curios yes.
  The harness mod eventually (a large task).

### 11. Multiplayer
Aaron, 2026-12-02:
- **Offline colonies:** a config. By default, raid protection while offline; later the rule blocks handle offline
  wars.
- **Several players in one kingdom:** yes, with an in-depth permission system.
- **Newcomers against old empires:** to be decided later.
- **Bot factions:** everything in readable, polished configs.

### 12. Where it lives in the code
Aaron, 2026-12-02:
- The colony code in `lotr_port` (colonies, wars, caravans and the rest) is **removed once Ring Realms works**.
- How Ring Realms and `lotr_port` connect: after the pros and cons, Aaron chose **shared API plus data files**
  (2026-12-02): neither mod depends on the other.
- **First playable slice: one colony's survival.**

## Open questions

Round 1 answered 2026-12-02. Carried to later rounds: which schematic mod (integration), offline colonies
(multiplayer), biome resources and footholds (economy).

Round 2 answered 2026-12-02. Carried: the crown questline (conquest round); the TARDIS colony with
exterior work sites (dimensions round); slavery, prisoners and executions as policies (policies round).

Round 3 answered 2026-12-02.

Round 4 answered 2026-12-02. Carried: what exactly the rule blocks can do (economy round asks; the
whole system is detailed in the write-up).

Round 5 answered 2026-12-02.

Round 6 answered 2026-12-02.

Round 7 answered 2026-12-02. Interview finished.
