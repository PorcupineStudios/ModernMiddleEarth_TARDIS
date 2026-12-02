# Ring Realms: design interview

Started 2026-12-02. A running record of Aaron's answers about Ring Realms, the colonist and kingdoms mod
(TekTopia-like living colonies plus an RTS layer, across modded dimensions and races). Each round adds his answers
under its topic; open questions sit at the bottom. No code yet.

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
### 4. Needs, moods and stats
### 5. Policies and government
### 6. Automation and work
### 7. Research and the tech tree
### 8. Caravans, roads and the economy
### 9. Conquest, sieges and RTS controls
### 10. Dimensions and other mods
### 11. Multiplayer
### 12. Where it lives in the code

## Open questions

Round 1 answered 2026-12-02. Carried to later rounds: which schematic mod (integration), offline colonies
(multiplayer), biome resources and footholds (economy).

Round 2 answered 2026-12-02. Carried: the crown questline (conquest round); the TARDIS colony with
exterior work sites (dimensions round); slavery, prisoners and executions as policies (policies round).

Round 3 (colonies, living cities, needs, moods, stats), asked 2026-12-02:

1. Founding and colony tiers.
2. Claims and borders.
3. What makes a city feel alive.
4. Homes, districts and segregation zones.
5. The needs list.
6. Food and famine.
7. Mood, breaks and inspirations.
8. Skills and stats.
9. Life cycle and education.
10. Health, injury and disease.
11. Revolts.
12. Faith.
