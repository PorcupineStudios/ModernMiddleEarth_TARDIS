# Ring Realms: a virtual playthrough (2026-12-11)

Aaron, 2026-12-11, after the whole-pack playthrough (`virtual-playthrough-2026-12-11.md`): "it was specifically for
ring realms i wanted you to check". This is the Ring Realms **mod** (`ringrealms/`), not the older colony built into
`lotr_port`.

**How this was done.** Read from `main` at `97321acc`, not played. The survival path was followed through the code
(Town Hall, `Founding`, `ColonySim`, `Recruit`, plaques and `BuildingTypes`, `Research`), and every data file was
checked by script: each room and site's required blocks, each job's place, inputs and outputs, each research's
unlocks and gates, each policy's level, each level's rooms. The Create schematic hookup was checked against Create
6.0.10's jar. The 2026-12-04 audit (`ring-realms-player-audit.md`) is built on, not repeated.

## Two colony games ship at once

The pack has two colony systems:
- **The LOTR mod's colony** (`lotr_port`, built 2026-11-11): the Colony Charter, plaque books, the Town Hall Ledger,
  the immigration board, `/lotr colony`.
- **Ring Realms** (its own mod, from 2026-12-02): the Town Hall block, the Steward's Ledger, plaque screens with
  tabs, colonists with bodies, `/ringrealms`.

`docs/plans/ring-realms.md` says the `lotr_port` colony code "is removed once Ring Realms works"; that removal is in
the plan's last phase and hasn't been done. Both have an item called **Building Plaque**, with different recipes. Ring
Realms can't be founded in survival (below), so a survival player who wants a colony finds only the old one. That is
what was being playtested on 2026-12-11.

## Ordered by how badly it blocks a player

### Blocks the whole mod

| # | What | Why | Fix size |
|---|---|---|---|
| 1 | **No way to get a Town Hall** | `ringrealms:town_hall` has no recipe, shop or loot; only creative and `/ringrealms` give one. Founding happens only by placing it (`TownHallBlock` -> `Founding.found`). Still open from 2026-12-04. | S: a recipe |

### Can't be reached once playing

| # | What | Why | Fix size |
|---|---|---|---|
| 2 | **Royal Charter can never be researched** | It needs 50 prestige (`research/royal_charter.json`), and nothing earns prestige: `Prestige.add` is called only by `/ringrealms prestige`. | S: earn prestige from levels and research, or drop the gate |
| 3 | **Middle-earth's furniture doesn't count** | The rooms' tags list vanilla blocks only. A Hobbit oven doesn't make a Kitchen, and an alloy, dwarven, elven or orc forge doesn't make a Smithy. LOTR's stone chest, keg and torches don't count as storage, barrels or lights either (`#ringrealms:cooking`, `forges`, `storage`, `lights`). A player building in a faction's style sees red lines they can't fix with what they built. | S: `lotr_port` adds them as data under `data/ringrealms/tags/block/` (it already does this for `water` biomes) |
| 4 | **Anyone can arrive anywhere** | `Recruit.roll` picks a race by weight alone (Men 4, Hobbits 2, Dwarves 2, Orcs 2, Elves 1), and no mod registers a `Recruit.addBias`. Nearly one newcomer in five is an Orc, in the Shire as much as in Mordor. Hobbits hold a lasting -60 against Orcs (`relation/hobbit_to_orc.json`), so quarrels and crime follow, and the player can't choose or refuse anyone. The country-based founding Aaron set out on 2026-12-07 (`ring-realms-founding.md`) isn't built. | S for a region bias from the subraces' `home_faction`; M for the founding plan |
| 5 | **Some lands are always too hot or cold** | The temperature need compares the Hall's vanilla biome temperature with the race's range (`ColonySim.supply`). Mordor's biomes are 2.0, above Men (1.5), Hobbits and Dwarves (1.2). They are "too cold or hot" there forever, whatever the player builds. LOTR's own body temperature, seasons and weather aren't read. | S: read LOTR's temperature through the API |

### Confusing or slow, but possible

| # | What | Why | Fix size |
|---|---|---|---|
| 6 | **The first steps suggest a locked building** | "Grow food" offers "a Pasture with animals", but the Pasture needs the Animal Husbandry research. | S: reword, or show the lock |
| 7 | **Everyone is bored until there's a tavern** | Recreation only holds up with a `common` room, and the Tavern is the only one, behind Brewing research. Until then every colonist drifts down to "bored". | S: count the Hall or a seat as a weaker common place |
| 8 | **Nothing threatens a colony** | Still as on 2026-12-04: monsters and LOTR's orcs don't target colonists, colonists can't drown, fall or suffocate (`ColonistEntity.isInvulnerableTo`), and guards keep only the peace. Seasons don't touch the crops either (only a rule block reads the day of the year). | L: the audit's C1 and C2 |
| 9 | **Breaking the Town Hall ends the colony at once** | The owner's break disbands it with no question (`RRContent.onBreak`). The journal logs it as a "founded" event with the text "disbanded" (`Founding.disband`). | S: confirm first; its own event |
| 10 | **No paper inside the colony** | The Tanner's book recipe needs paper, and sugar cane isn't a Ring Realms crop, so the player must bring paper. | S: a sugar cane crop |

## What worked when traced

- **Founding** (given a Town Hall): prestige 0 is enough (config `founding_prestige` 0), up to 5 colonies, 160
  blocks apart. Four settlers arrive with 24 bread and 16 seeds, and the founder gets a Steward's Ledger.
- **Growth**: one newcomer a day while mood is at least 40, two days of food are stored and a bed is free. Levels 1
  to 4 (Camp, Hamlet, Village, Town) ask only for people and rooms that can be built.
- **Buildings**: every room and site requirement is a vanilla block a survival player can make in Middle-earth.
  Every research that a room, site, job or policy waits on exists, and nothing waits on a missing one. Bee nests,
  sheep, cows and rabbits generate in Middle-earth, so apiaries and pastures can be stocked.
- **Jobs and goods**: every job's place exists. Every input is made by another job or comes out of a site: crops,
  logs, stone and ore. The Quarry counts LOTR's rocks, because `lotr_port` adds Gondor, Rohan and Mordor rock, chalk,
  cargon and luigon to `#minecraft:base_stone_overworld`. Iron and copper ore in Middle-earth are vanilla's, so they
  drop raw ore for the Blacksmith. Tools are only shown, never used up, so a missing tool stops nothing.
- **Create schematics**: the data component names `Schematics` reads (`create:schematic_file`, `_owner`,
  `_anchor`, `_deployed`, `_rotation`) are in Create 6.0.10's `AllDataComponents` (checked in the jar on
  2026-12-11). An order still hasn't been placed in a running game.
- **Currency in Middle-earth**: `lotr_port` ships a silver-coin currency for markets.

## Suggested order

1. A Town Hall recipe (1), and a decision on the old `lotr_port` colony: at least take its Charter and plaque out of
   survival so there is one colony game.
2. Data-only fixes: LOTR furniture in the room tags (3), the first-steps wording (6), a sugar cane crop (10), and a
   way to earn prestige or no prestige gate on Royal Charter (2).
3. A region bias for newcomers (4), then the country founding plan.
4. LOTR temperature (5) and a weak common place (7).
5. Threats and winters (8), as the 2026-12-04 audit proposed.
