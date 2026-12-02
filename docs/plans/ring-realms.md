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
_(round 1, waiting)_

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

Round 1 (vision and scope), asked 2026-12-02:

1. Separate mod, or stays in `lotr_port`?
2. What happens to the colony code already built?
3. How physical should work be (TekTopia bodies vs simulation)?
4. What does "RTS" mean in play?
5. Who builds the buildings?
6. Scale: colonies, colonists, players.
7. What is the goal or endgame?
8. Tone: cozy or hardcore?
9. Games and mods to borrow from or avoid.
10. Does the 1.7.10 RingRealms feature list still stand?
