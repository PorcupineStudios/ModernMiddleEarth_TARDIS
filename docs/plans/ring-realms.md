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

Round 2 (races, relations and prejudice), asked 2026-12-02:

1. Which races and cultures, and is culture separate from race?
2. Races in other dimensions.
3. Mixed colonies: allowed, limited or forbidden?
4. How prejudice works and changes.
5. How dark: riots, expulsions, thralls and slavery.
6. What really differs between races.
7. The player's own race and alignment.
8. Good and evil: per colony, per realm, can it change?
9. Relations between realms and between people.
10. Mixed families.
11. Bot rulers: canon lords or generated?
