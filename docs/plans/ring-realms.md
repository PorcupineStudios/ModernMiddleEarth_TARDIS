# Ring Realms: design

Written 2026-12-02 from Aaron's interview (his answers, word for word in meaning: `docs/plans/ring-realms-interview.md`).
Where this design adds detail he didn't give, it says **proposed**. Nothing is built yet.

## Summary

Ring Realms is a colony and kingdoms mod for the TARDIS: Ring Bearer pack: TekTopia's living villages grown into a
RimWorld and Dwarf Fortress depth of people, with Mount and Blade style warfare on top. Players found colonies, fill
them with colonists of many races, run them through deep policies and Scratch-like rules, trade regional goods by
caravan along roads they build, and fight sieges that really break walls. Bot realms live and grow beside players,
and a server can turn them down or off. It works in any dimension, including inside the TARDIS.

**Pillars** (from the interview):
1. **Living, not faked.** Everything you see is really happening; what you don't see is simulated cheaply and caught
   up so the world looks like time passed. Performance cheats are allowed only when nobody can tell.
2. **Forgiving to survive, hard to master.** Starvation and revolts exist, but a careless player limps on rather than
   dies at once. Difficulty is configurable.
3. **Player-written automation.** One rule-block editor runs governors, caravans, workloads, loadouts and offline
   defence.
4. **A sandbox for multiplayer.** No set endgame. Expansion, raiding and trade are rewarded; diplomacy and roleplay
   decide the rest.
5. **Open to other mods.** Races, goods, needs and maps come in through hooks and data, so LOTR is the first content
   set, not the only one.

## Where it lives

- **A fifth mod in this repo**, folder `ringrealms/`, mod id `ringrealms` (proposed), depending only on
  `ringbearer_api`. Its own design, written fresh; the colony code in `lotr_port` is a source of parts and ideas.
- **The colony code in `lotr_port` is removed once Ring Realms works** (colonies, wars, caravans, research,
  immigration and the screens around them). Borders, AI rulers and roads in `lotr_port` are reviewed at that point:
  the parts Ring Realms replaces go too.
- **LOTR's content reaches Ring Realms through the shared API and data files** (Aaron, 2026-12-02), so neither mod
  depends on the other. The options he weighed:

| Option | Pros | Cons |
|---|---|---|
| **Shared API plus data files** (chosen) | Matches the repo's rule (mods share only through `api`). LOTR answers questions (alignment, faction of a place, map pixel, a race's look) through API providers, and ships Ring Realms data files (races, subraces, goods, recruit quests) that sit unused when Ring Realms is absent. Any other mod (Narnia later) adds races the same way. Each mod builds and tests alone. | The API grows and needs care so it stays general. Content that needs code (a rare species' custom behaviour) needs an API interface first. |
| **LOTR plugs into Ring Realms** | Strong typing: LOTR registers races and quests in Java against Ring Realms' own classes. | `lotr_port` carries Ring Realms code paths behind an optional dependency, and must be built against it. Other content mods would have to do the same. |
| **Ring Realms has a LOTR part** | Quickest to start: Ring Realms reads LOTR's classes directly. | Ring Realms knows LOTR's internals; a change in `lotr_port` can break it. Hardest to keep clean as both grow. |

The TARDIS joins the same way: an API provider for "an interior and its door" (proposed), so
colonists can live inside without Ring Realms depending on `tardis`.

Rules carried from the repo (`CLAUDE.md`): tuning data loads through reload listeners so `/reload` and KubeJS apply
it live; every number a pack maker might tune is in data; configs are COMMON or CLIENT, readable and polished, and
editable from Mods > Config; saved data uses Codecs with a `dataVersion`; payloads are `CustomPacketPayload` +
`StreamCodec`; each phase's done-when gets a GameTest; the history log records colony events from day one.

## Simulation: seen and unseen

- **Seen** (a player near, or watching through a palantír): colonists are real entities that walk, carry, build and
  fight.
- **Unseen:** a colony runs as data on a slower step (proposed: a colony day split into a few work periods). Needs
  are stored as a value plus the tick it was set and worked out when read, so idle colonists cost nothing per tick.
- **Catch-up when you return** (proposed): before bodies appear, the colony applies what happened while unseen.
  Crops advance by their growth model, items move between stores as the hauling record says, buildings in
  progress gain the blocks the builders' hours paid for, and each colonist is placed where their schedule puts them
  now (in the field, at the tavern, asleep). The aim is Cities: Skylines' trick: schedules are cheap and mostly
  faked, but always consistent with what you then see.
- **Turning simulation into bodies mid-event:** a battle, a caravan or a fire that is being simulated becomes bodies
  in its current state when a player arrives.
- **Budget** (proposed, to measure): 5 colonies per player of 100+ colonists each; on a 10-player server that is 50
  colonies and 5,000 people, the same target as the existing colony core's 50 x 120 GameTest (2 ms a tick average).

## People

### Races, subraces and rare species
- **Race** (Man, Dwarf, Elf, Hobbit, Orc...): needs, lifespan, coming-of-age age, birth rate, diet, passions, base
  stats, natural morality and corruption resistance, day or night activity, beauty blocks, jobs barred or penalised.
- **Subrace** (Gondorian, Rohirrim...): inherits from its race; small skill changes; LOTR's faction names; a **home
  alignment** with its home faction's grudges and opinions, held until acclimated to your realm.
- **Rolls:** first the race (each race weight 1 times the recruitment biases), then the subrace in a second roll. A
  race with ten subraces is not ten times as likely.
- **Rare species** (Trolls, Ents, Beornings...): a cap per colony, own housing rules, special abilities, and custom
  behaviour that may follow no job at all.
- **All of it is data plus hooks**, so other mods add races (Narnia's talking animals and fauns are on the roadmap).
- **Mixed offspring:** subraces of one race interbreed and their children are natives of your realm. Men and Elves
  rarely have a child, as an event that saddens every Elf colonist. Some races breed in other ways (data says how).

### Stats, skills and passions
- **Stats:** strength, intelligence, charisma, wisdom, dexterity. They affect work and combat.
- **Skills:** one per job, some shared between jobs, rising with use.
- **Passions:** mostly from race, with very rare outliers.

### Needs and mood
- **Needs:** food, rest, recreation, beauty, comfort, social, safety, temperature (the pack already has body
  temperature), plus race needs added by hook.
- **Mood:** RimWorld-style thoughts with values, durations and stacking. Breaks at low thresholds (sulking, binges,
  brawls, desertion and worse); inspirations at high mood.
- **Food:** nutrition and quality per race; seasonal crops in the style of Pam's HarvestCraft tied to the seasons.
  **Starvation in steps:** mood, then work speed, then sick in bed, then death.
- **Health starts simple:** a health value, injuries and sickness per colonist.

### Morality and prejudice
- **Morality** is a good/evil value per colonist, pulled back toward the race's natural morality, resisted by its
  corruption resistance, and pushed by policies. It changes how colonists feel about looting, executions, fights and
  wars.
- **Prejudice** starts as the home faction's bias and **acclimates** toward your realm over time. Traits raise or
  lower bigotry. Some race hatreds outlast acclimation (Elves and Orcs). Opposed races living near each other quarrel
  and fight; soldiers keep the peace; cohesion policies help.
- **Segregation is a tool:** districts and segregated workplaces or community buildings (an Orc-only tavern) are
  always options.

### Life cycle
One day is one year. Races come of age and die at their own ages; some (Elves) never die of age but grow up slowly.
**Sailing West** is an event. Death is mostly permanent (later: resurrection, wraiths and Nazgûl through rare
species or items like the One Ring, and a time-travel rescue that snatches a colonist from just before death at a
large paradox cost, never duplicating them).

### Recruitment
- **Immigrants** are weighted by many biases: the colony's place, who rules that land, your alignment, your race,
  your prestige.
- **Recruitment quests:** special NPCs in the world, gated by alignment, who join with better skills than
  immigrants.
- **Captives and slaves** (below) are a third way in.

### Crime, justice, prisoners and slavery
- **Crimes:** theft, assault, murder, desertion, escape and more. Caught by you, by guards, or by witnesses (who may
  lie).
- **Judgement is set by policy,** including trial by court. Witnesses, guards and judges can be corrupt.
- **Punishments:** fines, prison, labour, exile, enslavement, execution.
- **Slavery:** slaves can't do every job and try to escape when they can. Slave handler is a profession.
  RimWorld's prisoners, slaves and executions are the model.

## Colonies

- **Founding:** cheap, but gated by **prestige**, around mid-game. Best on unclaimed land; founding inside a realm's
  land makes it your major enemy, and it attacks in waves.
- **Levels:** every level runs the same systems; levels unlock things and give **complexity** for policies.
- **Rooms you mark:** a Building Plaque's room fill measures the building, and the player chooses its type on the
  plaque's screen (Aaron, 2026-12-03: "an actual room selection screen, not an automatic detection"): tabs by
  category, each type's requirements ticked against the building, a lock on types research, a policy or the colony's
  level keeps out. Houses (one household, up to 4 beds) and dormitories (many beds, disliked) are different types;
  colonists move to a house when one has room. Home quality comes from quality blocks and size (to a cap), and from
  race beauty blocks.
- **Utilities:** blocks whose bonus counts only when a condition holds (a sink needs water piped by Create).
- **Work sites are fenced areas:** a room fill over fences, floor only, no height. A fenced field becomes a farm,
  orchard, ranch and so on, as the player chooses. The same Building Plaque, hung on its fence, names it (Aaron, 2026-12-03:
  "we use Plaques").
- **Professions have buildings** (Aaron, 2026-12-04: "flesh out the professions and add their buildings"): smithy,
  carpentry, masonry, weavery, tannery and infirmary rooms; quarry, fishery, pasture and apiary sites; each job holds
  its tool and plays a work animation at its station. Animations are Blockbench files in a resource pack, so new ones
  need no code (`ringrealms/docs/data.md`).
- **Districts are painted** on a map, like Cities: Skylines.
- **Players build.** Colonists help build from **Create schematics**, and after a siege they **repair the city from
  the time record** (the block recorder in `api` already keeps every change).
- **A living city:** schedules for work, meals together, the tavern, children playing, gossip, patrols, market days,
  festivals, courting, funerals.
- **Hauling is physical:** goods are carried, first by hand, then by pack animals, then carts. Colony chests are not
  locked to players; **policies** decide how players take and give items, including automated imports.
- **Revolts** usually start a civil war.

## Government and policies

- **Stellaris-style depth with a lot of content.** Each policy has a **complexity** (colony level sets how much you
  can hold) and a **point cost that can be negative**, so bad policies pay for good ones.
- **Government is a policy, per colony**, closer to mayors than kings: monarchy, democracy, tribal, capitalism,
  socialism, communism and more. **Corruption** reaches elections, guards, witnesses, judges and governors.
- **Categories** (proposed, to fill with many policies each): government, economy (currency, barter, taxes, wages,
  treasury per colony or kingdom), labour (hours, rations, villagers defending), society (race laws, segregation,
  expulsion, festivals), justice (trials, punishments, slavery), military (conscription, loot, executions of
  captives), items (how players use colony stores).
- **Morality and culture react:** a policy pleases some colonists and angers others by their morality and race.

## Rule blocks

One universal editor, split by category, used for governors, caravans, workloads, loadouts, and later offline wars.
- **Scratch-style blocks** for non-programmers: readable variables (stock, season, time, threats, mood, prices, war
  state, caravans out and everything else a player can see), manual variables, maths, if/then and logic gates.
- **Actions:** almost anything a player can do: send a named caravan group, set production targets, draft soldiers,
  change policy, post work orders, equip a loadout.
- **Triggers** (proposed): on a timer, on an event (soldier trained, raid sighted, stock below), on demand.
- **Unlocked by colony level and research.**
- **Default loadouts** shipped, and **import/export as JSON**.
- **Corruption** makes a governor sometimes stray from the rules.
- **Proposed tech note:** blocks compile to the shared condition registry in `api` where they are conditions, so
  quests and the story engine can reuse them.

## Research

- **Graveyard Keeper style unlocks:** advanced buildings, colony recipes, perk upgrades, policy options, rule
  blocks.
- **Points come from colonists' labour, time and consumed items** (paper and books for tier 1).
- **Race research** can only be worked by researchers of that race.
- **Prestige gates** some research.
- **Looting a library** gives a small share of its points; **allies can trade points**.

## Machines (Create)

A Create patch changes its progression (planned by Aaron): precision mechanisms are made by hand by colonists;
machines need colonists to man them and regular fixing and oil. Machines replace some jobs; late-game jobs keep
colonists relevant.

## Economy

- **Currencies with exchange rates**; bad policies cause hyperinflation; barter is a policy. **Loans between
  players.**
- **Supply and demand market per colony.** Wages, spending and **wealth classes** with their own needs.
- **Regional goods are exclusive**, many by biome (mithril only from a Misty Mountains foothold), so players spread
  out, run caravans and trade across kingdoms. Added through data and hooks.
- **Supplying armies** follows Art of War principles: armies must be fed, by supply lines, carried stores or
  foraging.

## Caravans and roads

- **Caravan groups:** you choose how many merchants, pack animals and guards go. Carrying improves over time
  (hands, pack animals, carts, Create vehicles later); mounts speed merchants up.
- **Seen on the map** by the owner and, optionally, allies; **watchtowers** see enemy caravans. **Raiding caravans is
  intended.**
- **Threats:** neutral (bandits, beasts; easier) and coordinated attacks (harder). Guards patrol and escort.
- **Roads** follow `docs/plans/roads.md`: a route walked often wears a low path; caravan routes and roads are drawn
  in a special menu; waymakers raise road tiers, which are faster for everyone.
- **Roads are strategy:** they carry influence (less decay along them) and speed. **Bridges blockade well.**
  Blockades, open borders and tolls are tools.
- **Bot realms trade too**, by rules with difficulty levels.

## Territory: influence and prestige

- **Influence per tile; a tile is a LOTR map pixel** (resolution may rise). Colonies give influence by size and
  level, patrols near them, roads carry it; it decays with distance from the capital, colonies and patrols. Some
  buffs add to every tile of the kingdom.
- **Border rolls:** each border tile rolls; the higher the neighbour's influence, the likelier it changes hands.
  **Overexpansion** loses influence fast.
- **Other dimensions** will get maps and influence too (later); until then they need a stand-in grid (proposed:
  tiles of a few chunks).
- **Prestige belongs to the player:** earned by questlines, kingdom size, sieges won; lost with land and defeats.
  Mostly a requirement (founding, research), and a weight in many biases.

## War

- **Soldiers fight;** villagers stand their ground only under the right policy. At first stats and equipment decide
  strength; a Bannerlord promotion tree comes later. **Loadouts** (armour and weapon presets) equip soldiers, and
  rule blocks fire on events like "soldier trained". Race gear and quality matter.
- **Armies move on the map;** you set patrols and targets. Far battles auto-resolve; you can be there in person;
  watching from afar takes a **palantír**.
- **Battles:** at least 25 against 25, more if possible. Proposed approach (from Bannerlord, unverified: see the
  interview file): a squad brain per formation with one shared path, light soldiers steering to formation slots,
  fewer updates far from players, and **reinforcement waves** under a server cap while the rest of the army stays
  simulated. A simulated battle becomes bodies in its current state when a player arrives.
- **Sieges, fully destructive with no limits:** rams, ladders, towers, trebuchets, sappers, fire, starving out,
  sallies, manned walls. **Won by surrender or holding the Town Hall.** Construction colonists rebuild afterwards.
- **Morale and fear** are strategy (Art of War): banners, captains, war horns, terrifying units.
- **Reasons for war:** depending on culture, colonists resent frivolous wars or demand them; **war claims** remove
  the penalty.
- **Occupation:** conquered colonists hate you for a while, unless they hated their old ruler, in which case
  changing the policies they hated wins them fast.
- **Raids** take resources; sieges and raids are how expansion pays.
- **Ships and naval war:** roadmap.

## Diplomacy and bot realms

- **Tools:** alliances, war pacts, peace treaties, trade pacts, marriages (to an extent), vassals, tribute, open
  borders, tolls, and betrayal with limits and warnings. The same set works between players (who accept or refuse)
  and bot realms.
- **Bot realms** have generated rulers (some with canon names) who age and die. They grow, trade and fight by smart
  rules; difficulty and every setting are in readable configs, and servers can turn them down or off.
- **Taking a crown:** a player pledged to a realm with high alignment can take its throne through a pledge-only
  questline that differs by realm (Gondor: prove your heritage by finding the sword that was broken, and take the
  throne from the Steward).

## Multiplayer

- **Several players in one kingdom**, with an **in-depth permission system** (proposed: per kingdom and per colony,
  over treasury, war, diplomacy, policies, rules, stores, building and justice).
- **Offline colonies:** a config; by default, raid protection while offline. Later, offline wars run on the
  defender's rule blocks.
- **Protecting newcomers:** to be decided later.

## Dimensions, portals and the TARDIS

- **Colonists, caravans and armies cross dimensions**, and pathfinding plans through portals, including
  **Immersive Portals** and the TARDIS door (which colonists can open and close).
- **A colony inside the TARDIS:** a **recall** sends every colonist inside, a view shows who is still out, and
  exterior work sites (mines, forestry) go inactive while the TARDIS is away, keeping all their rules and settings.
  Oxygen Not Included: Spaced Out is the reference for colonies spread over places.
- **Time travel:** not decided. Present and past colonies can't both be simulated, so either a very simple past or
  Doctor Who's **fixed moments in time**: a recording to watch, not change.

## Other mods

Create (schematics for building, machines, later vehicles), JEI, Jade, map mods (Xaero's, JourneyMap; the custom
maps later use the same hooks), Immersive Portals, Curios, KubeJS through reload listeners; the harness mod for draught
animals eventually.

## Build order

**Phase 1: one colony's survival** (Aaron: the first piece). Built 2026-12-03 in `ringrealms/` (see
`ringrealms/CLAUDE.md`, including what is not verified yet); its GameTests pass. Contents:
1. The `ringrealms` mod skeleton, saved data, config screen, history events.
2. Races and subraces from data (two-step roll), stats, skills, passions; a few rare-species hooks with no species
   yet.
3. Founding (prestige gate stubbed by config), the Town Hall, room fill for homes and workplaces, fenced work sites.
4. Needs, thoughts and mood, with breaks and inspirations; starvation steps; basic health.
5. Jobs with visible work near players (farm, gather, haul, cook, build from a Create schematic) and the unseen
   simulation with catch-up.
6. Schedules for a living day.
7. The rule-block editor with a first set of blocks (workloads and production targets), JSON import and export.
8. Colony levels, complexity and the first policies.

Done when (GameTests): a colony of 20 colonists of two races feeds itself through a season with nobody watching and
looks caught up when a player arrives; starving colonists go through the four steps; a rule set changes production
when stock falls; the colony stays inside its tick budget at 100 colonists.

**Phase 2: research and machines** (Aaron, 2026-12-03: "work on phase 2"). Built 2026-12-03 in `ringrealms/`; its
GameTests pass with and without Create. Contents:
1. Research projects as data (`ringrealms/research/*.json`): a lane, a tier, a cost in points, prerequisites,
   forks (taking one closes its rivals), a race (only researchers of that race work it), a prestige gate, a colony
   level gate and an optional milestone condition (the shared `ringbearer_api` conditions, with new colony
   condition types).
2. Points from labour, time and consumed items: scholars work in a library room; each tier's points cost items
   (`ringrealms/research_tier/*.json`: paper for tier 1, books for tier 2...). A hook adds points from elsewhere
   (looted libraries and traded points arrive with war and diplomacy).
3. Unlocks, Graveyard Keeper style: whatever a project names in its unlocks (jobs, rooms, sites, policies, rule
   blocks) stays locked until it is done; perks add colony modifiers like policies do.
4. A Research tab in the colony screen (queue projects), `/ringrealms research ...` commands, rule-block readings.
5. The Create patch, only when Create is installed: precision mechanisms are made by hand by colonists (the
   sequenced assembly recipe is removed; a tinker job makes them in a workshop), and machines need colonists: a
   machine post block, wired to a Create clutch, lets a machine run only while an operator is posted and its wear is
   below the limit; mechanics fix wear with oil from the stores.

Done when (GameTests): scholars in a library research a tier 1 project unseen, consuming paper, and it unlocks a job
the colony then fills; race research gets no points from other races; a fork closes its rival; a prestige-gated
project waits for prestige; a machine post stops its machine with no operator and when worn out, and runs again once
manned and oiled.

**Phase 3: prejudice, morality, crime and justice** (Aaron, 2026-12-03: "do phase 3"). Contents:
1. Morality moves: each day it is pulled back toward the race's natural morality, and policies (and traits) push it,
   resisted by the race's corruption resistance.
2. Prejudice from data (`ringrealms/relation/*.json`, race or subrace to race or subrace): a home bias that fades as
   a colonist **acclimates** to the colony, and a **lasting** part that never fades (Elves and Orcs). **Traits**
   (`ringrealms/trait/*.json`, rolled at arrival) raise or lower bigotry, acclimation, crime and corruptibility.
3. Friction: colonists hold thoughts about hated housemates and workmates and quarrel; quarrels turn into assaults
   and, rarely, murder. Guards keep the peace; cohesion policies help. Segregation is the plaque's race filter.
4. Crimes: theft, assault, murder, desertion and escape. They are caught by guards, by witnesses (some lie and
   accuse the innocent) or not at all. Guards, witnesses and judges can be corrupt.
5. Judgement by policy: the owner judges by hand (the Justice tab), a magistrate convicts on evidence, a court with a
   judge in a courthouse weighs it (a corrupt judge acquits), or a mob lynches. Punishments by policy per crime:
   fines, prison (cells), forced labour, exile, enslavement, execution.
6. Prisoners and slaves: prisoners sit in cells and don't work; slaves can't do every job (`free_only` jobs), try to
   escape, and slave handlers stop them. Executions please the evil and grieve the good.
7. A Justice tab, `/ringrealms justice ...` commands, rule readings and history events.

Done when (GameTests): an Elf and an Orc sharing a house hate it and quarrel while the lasting hatred outlives
acclimation; morality drifts back to the race's and a policy pushes it; guards catch a thief whom a magistrate
imprisons off work for the sentence; an honest judge convicts and a corrupt one acquits; slaves keep off free-only
jobs and escape without handlers but not with them; an execution grieves the good and pleases the evil.

**Later phases** (order proposed): caravans, roads
and markets; territory, influence and prestige; diplomacy and bot realms; war and sieges; multiplayer permissions
and offline rules; dimensions and the TARDIS colony; remove the old colony code from `lotr_port`.

## Still open

- Influence outside Middle-earth until real maps exist.
- Colonies and time travel (simple past or fixed moments).
- Protecting new players from big empires.
- All numbers: prestige costs, complexity per level, battle caps, budgets.
