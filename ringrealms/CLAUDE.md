# Ring Realms (Minecraft 1.21.1 NeoForge)

Mod id `ringrealms`, package `com.porcupinestudios.ringrealms`, main class `RingRealms`. Aaron's colony and kingdoms
mod (TekTopia + RimWorld + Bannerlord). Design: `docs/plans/ring-realms.md`; his interview answers:
`docs/plans/ring-realms-interview.md`. Read the design before changing anything here.

Depends on `ringbearer_api` only. It never depends on `lotr_port`, and `lotr_port` never on it (Aaron's choice,
2026-12-02): LOTR content reaches Ring Realms as data under `data/lotr_port/ringrealms/...` (its subraces today).

## Where things are
| Package | What |
|---|---|
| `def/` | Data definitions (codecs) and `Defs`, the reload listeners for `data/<ns>/ringrealms/<kind>/*.json` |
| `rules/` | Pure logic with unit tests: `WeightedRoll`, `Mood`, `Starvation`, `PolicyBudget`, `WorkMath`; `rules/block/` the rule blocks (`Expr`, `Stmt`, `RuleProgram` with JSON import and export, `RuleTreeEdit` the editor's drag-and-drop edits) |
| `state/` | Saved state: `Colonies` (SavedData `ringrealms_colonies`, `dataVersion` 1), `Colony`, `Colonist` (traits, acclimation, status: free, prisoner, labour, slave), `Room`, `Site`, `Stock`, `BuildOrder`, `JusticeState` and `Case` |
| `sim/` | The simulation: `ColonySim` (one step: needs, eating, starvation, mood, breaks, work, immigration, rules, levels), `Assign` (homes and jobs), `CatchUp`, `Bodies`, `Schedules`, `Building`, `Places`, `Founding`, `Recruit`, `Policies`, `ColonyTicker`; phase 2: `Research` (points, unlocks, perks), `Machines` (machine posts), `ColonyConditions` (shared condition types), `CreateCompat`; phase 3: `Society` (opinions, morality drift, quarrels, crime, guards, cases, judging, punishments; `rules/Prejudice` its pure maths) |
| `world/` | Town Hall, Building Plaque (its screen: `client/PlaqueScreen`, `net/Plaques`; settings in `state/PlaceControl`; the player chooses the building's type there, `sim/BuildingTypes` checks locks and requirements, nothing is detected automatically; `RoomQuality` scores a room for a type, with its breakdown) and machine post blocks, `RoomScan` (room fill), `SiteScan` (fence fill) and `BridgeScan` (a bridge's deck) |
| `body/` | `ColonistEntity` (right-click: card, or the market for a merchant at work) and `ActivityGoal` (visible work: farm, chop, build, sleep; other jobs stand at their job's `station` holding its `tool`), `WorkAnimation` (Blockbench work animations, played by `client/ColonistModel`, loaded by `client/ColonistAnimations` from `assets/*/colonist_animations`) |
| `net/`, `client/` | `ColonyView` sent to the screen, `RRNet` payloads; `ColonyScreen` (with the Justice tab: cases, verdicts by hand, freeing), `RuleEditorScreen`, `ColonistRenderer`; `ColonistScreen` with `menu/ColonistMenu` and `net/ColonistView` (right-click a colonist: Overview, Needs, Skills, Social, Inventory) |
| `command/` | `/ringrealms colony ...`, `build ...`, `prestige ...`, `justice cases` |
| `gametest/` | `ColonyTests`: phase 1's done-when; `ResearchTests`: phase 2's; `PlaqueTests`: the plaque's controls; `JusticeTests`: phase 3's; `BuildingTypeTests`: choosing types, houses and dormitories; `ProfessionTests`: each profession's building makes its goods, healers mend, quarries, farms, forestries and pastures worked unseen take real ground and animals, a body works at its station with its tool and animation; `BodyTests`: bodies reap, fell, sleep, a stuck body gets free, trunks are shared and dropped when cut, the path budget holds, a quarryman digs and climbs out by the stair, a butcher slaughters, a beekeeper empties a full hive (their own batches: they set the hour); `LogisticsTests`: couriers fetch and return on one trip, fill straight across, a full chest stops work, chests mirror their depot, a courier body carries; `ColonistScreenTests`: a right-click opens the colonist's screen, gear is worn and saved, only the owner moves items, pack food is eaten first, a killed body drops its gear; `MarketTests`: buying and selling with coin and prices following supply, policies ruling taking and giving (Lord's due, No gifts, Tithe), barter credit and a debased coin; `RegionTests`: a land's crop sown only at home, a land's recipe run only there, its good cheap at home and dear away; `CaravanTests`: a caravan formed from chosen colonists is sent by a rule, sells and buys at another colony, and comes home with goods and profit; `CaravanTests.caravanGathersAndIsSeenOnItsRoute`: gathering at the Hall, a viewer on the route sees its members, times unchanged; `ProfessionTests.quarryOwesTheSameWatchedOrNot`; `AccessTests`: the Ledger and key find the colony stood in or the owner's own, a broken wall puts a house out of use by itself and mending it brings it back, with the label showing it; `RouteTests`: a route takes a road, a river blocks it, a Bridge plaque lets it cross, a broken deck blocks it again; `UxTests`: fix lines find a wall gap and a roof hole and say how many beds to add, a planned plaque waits and registers itself when the wall is mended, the Buildings list puts the broken first, the first steps tick themselves; `MarketTests.clickMerchantToTrade`; `NewcomerTests`: applicants turned away, welcomed and joining by themselves, the home-distance factor, the temperature need, creative research; `LifeTests`: the journal keeps events in words and is saved, a colonist sits in the tavern, colonists speak and greet the owner, a watched day's free hours change nothing |

## How it runs
- A colony is simulated in steps of `period_ticks` (600) game ticks. Needs are a value, the tick it was set and a
  rate, worked out when read, so a step costs the same however long it covers. Unseen colonies are advanced by
  `ColonyTicker`; when a player comes within `observe_radius` of the Hall, `CatchUp.arrive` runs the missed steps and
  places the blocks builders owed, and `Bodies.sync` spawns bodies.
- Farms and forestries (`sim/Fields`) give only what comes out of the ground. Seen, bodies reap, sow, fell and plant;
  unseen, each step grows the site's crops and saplings by its `cycle_days` and then does the owed cells' work in the
  world (`_owed:<site>`), loading the chunks if `work_unloaded_land` is on. Nothing is given by the numbers.
- Quarries (`sim/Quarry`) are dug for real: layer by layer with a stair cut into the walls from the gate (solid rock under each step; the pit goes no deeper than the stair), every block's own drops; bodies
  mine while seen, otherwise the work is owed (`_dig:<site>` in the colony's vars) and dug whenever the ground is
  loaded.
- Pastures (`sim/Herds`) give what the penned animals give: herders shear, milk (with buckets from the stores) and
  breed on the stores' food, butchers slaughter adults over the site's `keep` for their own loot. A pasture with no
  animals gives nothing. Unwatched, the work is owed (`_herd:<work>:<site>`) and done at the step, and the pasture's
  chunks are kept loaded by a ticket so the animals live.
- Fisheries and apiaries (`sim/Gather`): a catch is a roll of the fishing loot table at the site's real water (none
  below `min_water`); honey comes only from hives the bees filled, which are emptied. No site yields by the numbers
  any more; `yields` is unused by the shipped sites.
- Goods (`sim/Logistics`, `sim/Chests`, plan `docs/plans/ring-realms-logistics.md`): every workplace has a depot
  (`Colony.depots`, keyed `room:<id>` / `site:<id>`); workers take inputs from it and put outputs in it, and a full one
  stops the work. The stores (`colony.stock`) are the storehouse: chests in Storehouse rooms and within `hall_radius` of
  the Hall. Couriers (job `courier`, work `haul`) fill requests (recipe inputs for a few batches, seed, saplings, feed,
  buckets; only for jobs someone holds) from the stores, else straight from another workplace, take the place's output
  back on the same trip, and move output-only loads once worth a walk. Unwatched, trips are made within the couriers'
  working time (`_haul_time` carries over); watched, courier bodies claim trips and walk them. Real chests mirror
  their depot both ways (`Chests.sync`, from `ColonyTicker` while seen); items with components are the player's.
  Count goods with `Logistics.total`, not `colony.stock`.
- A colonist's inventory (`Colonist.inventory`: armour, tool hand, off hand, a 9-slot pack) is real items, saved with
  registry-aware ops (`Colonies` saves through `createSerializationContext`). The body wears the armour and off hand
  (`ColonistEntity.dress`), works with a tool given in the tool hand instead of its job's, and drops it all when
  killed; food in the pack is eaten before the stores'. Only the owner (or an operator) moves items on the screen.
- Markets (`sim/Market`, plan `docs/plans/ring-realms-trade.md`): a room whose job works `trade` (the Market, its
  merchant) lets players trade at its plaque (Trade button, `client/MarketScreen`, `net/MarketView`). Prices are an
  item's value (`value/*.json`) times a supply factor; coin is the highest-priority loaded `currency`; the treasury is
  the coins in the stores. Anyone buys and sells; giving and the lord's taking follow the policies' `market` rules
  (`Market.rules`). Coin worth, barter credit and tithe counts are colony vars (`_coin_worth`, `_barter_credit`,
  `_tithe:*`). Only plain items (no components) trade.
- Lands (`sim/Regions`): a colony is in the land (`region/*.json`) whose biomes hold its Town Hall (`Colony.biome`,
  found once, not saved). Crops naming `regions` are sown only there (`Fields.seedFor`), a land adds recipes to jobs
  (`Regions.recipes`, use it instead of `JobDef.recipes`), its goods are cheap at home and dear away, and it may give
  fisheries its own loot table.
- Caravans (`sim/Caravans`, `state/Caravan`): prefabs formed on the colony screen's Caravans tab (members with roles,
  pack animals near the Hall), read and sent by rule blocks `caravan` and `send_caravan` (or by hand on the tab).
  A trip's times and route are fixed when it is sent: members gather at the Hall for `gather_hours`, walk out, trade
  at the far colony's market prices (coin exchanged by value), walk back and unload into the stores. Members are in
  state `away` (no work). Where the caravan is at any tick follows from the trip alone (`CaravanBodies.at`); a player
  within `observe_radius` of that place sees its members and pack animals there for real (`sim/CaravanBodies`,
  `ActivityGoal.caravan`), walking `lead_blocks` ahead and put back on schedule past `catch_up`; unwatched, the
  animals are saved in the trip. Leg time: the route's length at `blocks_per_day`.
- **Watching changes nothing** (Aaron, 2026-12-04, a core rule; plan `docs/plans/ring-realms-watch-parity.md`): a
  site's owed work (`sim/WorkLedger`) is filled by the step at one rate watched or not; bodies only do owed work, and
  past `seen_backlog_days` the step does the rest. Builders place only owed placements. Colony farms and forestries
  grow by their site's clock only (`Fields.growSites`; `sim/FieldClock` stops the game's random growth there). Any
  new seen/unseen system follows this, with a GameTest comparing the two.
- Caravan routes (`sim/TradeRoutes`): A* between Town Halls over a grid of `routes.cell` blocks. Roads are cheap: the API's
  road providers (Middle-earth's map roads and road works, through `Providers.road`) or a loaded column topped with
  `#ringrealms:road_surface`. Water (a loaded column's real water, else `#ringrealms:water` biomes) is crossed only
  on a road or a Bridge: a site type whose plaque finds a deck over water joining land to land
  (`world/BridgeScan`); a broken deck gives the bridge a problem and it stops counting. A caravan home again calls
  `Providers.travelled`, which wears LOTR's road works. The Caravans tab shows each destination's days and road
  share, or why there is no way.
- Taken colonists (`sim/Taken`, API `people`, `api/docs/people.md`): another mod may hold a colonist
  (`Colonist.held`): alive, but no body, needs, work or part in the simulation. Use `present()` where a system needs
  someone who is there, `alive` where it counts who belongs (beds, population). A secret hold shows as normal
  (`shownState()`), keeps the job, and housemates and workmates say odd things (event `colonist_odd`); a known one is
  "missing" and frees the job. `Taken.recheck` brings home whoever no holder has. Tests: `TakenTests`.
- Reaching screens (plan `docs/plans/ring-realms-ux.md`, slice 1 built 2026-12-07): the Steward's Ledger (`world/LedgerItem`,
  given to every founder, recipe book + feather) and the colony key (`client/ColonyKey`, default H; K and B are the
  pack's other mods') open the colony the player stands in, else their own nearest (`sim/ColonyAccess`). The Town
  Hall still opens it. Buildings measure themselves: a block changed in or one block around a registered room or
  site (`BlockEvent.NeighborNotifyEvent`) has it measured again `buildings.remeasure_ticks` later (`sim/Remeasure`,
  `Places.recheck(level, colony, id)`); the plaque screen has no Measure button and refreshes itself every two
  seconds. Plaque labels (`net/PlaqueLabels`, drawn by `client/PlaqueLabelRenderer`): looking at a plaque shows its
  name, type, who is there and any problem; a plaque with a problem shows a red "!" from `problem_marks` blocks
  (CLIENT config).
- A colony's life, shown (audit B, `docs/plans/ring-realms-player-audit.md`, built 2026-12-08). Nothing here changes
  what the colony makes or when (`LifeTests.freeHoursChangeNothing` compares a watched day with an unwatched one
  whole), and **nothing goes in chat** (Aaron, 2026-12-08; no "since you were last here" line either).
  - Journal (`state/Journal`, saved in the colony; `sim/ColonyJournal`): every `Events.log` also writes it, in words
    (ids become names), the same event about the same colonist once per `life.journal_repeat_ticks`, the last
    `life.journal_keep` kept. `ColonyView.journal` carries the latest 40, drawn by `client/JournalPanel` on the colony
    screen's Journal tab. Entries are dated by colony year (one day = one year).
  - Barks (`sim/Barks`, data `ringrealms/bark/*.json`, lines are lang keys `ringrealms.bark.*`): bodies near a player
    say a line picked from their thoughts, traits, race, job, state, activity and mood; colonists greet the owner;
    bodies near a fresh event react to it (`event`, `self`). Shown over the head by `client/BarkBubbles` and
    `ColonistRenderer` (CLIENT config `barks`). They use the body's random, never the simulation's.
  - Off work (`body/OffWork`, from `ActivityGoal.offWork`): meals at a seat (`#ringrealms:seats`) in the kitchen or
    tavern with the best food in hand, free hours in the tavern or talking in pairs, feast days at the Hall with the
    Festivals policy every `life.feast_every_days`, sulkers at home, wanderers roam; seats are claimed so two never
    share one. A sitting body (`ColonistEntity.sitting`) is drawn with legs forward. Sad colonists walk at
    `life.sad_speed`, happy ones at `life.happy_speed`, off work only. A worker with nothing owed waits at their
    station (`ActivityGoal.idle`). Tuning: `life` in `settings/colony.json`.
- Slices 2 to 5 (built 2026-12-08, `UxTests`): every unmet requirement carries a `fix` (`BuildingTypes.Req`: how to
  meet it, in the lang file's `ringrealms.fix.*`) and, for an open room or fence, `at`: where the gap is
  (`RoomScan`/`SiteScan` `leakAt`, found by walking the fill back to the cell held between two walls); the plaque
  screen prints the fix under each line and a broken building's controls list what to mend; the owner sees red sparks
  there (`RRNet.sparks`). Plan-first plaques: the plaque item (`world/PlaqueItem`, data component
  `ringrealms:planned_type`) right-clicked in the air opens the type list measured where the player stands (Plan
  button); while held, `sim/Planning` sends the live requirements every second (`client/PlanHud`); hung, it registers
  at once if it fits, else waits in `Colony.planned` (saved in `Progress`) and registers itself when a block nearby
  changes or at the slow recheck. An unregistered plaque's screen can "Plan as" a type too. A plain right-click on a
  colonist opens their card; on a merchant at an open market (within 12 blocks of its plaque), the market
  (`ColonistEntity.clickTarget`); shift always opens the card. The colony screen has a sidebar (Overview with the
  first-steps list, People with Card and Find, Buildings, Work, Goods, Laws with the rule editor, Research, Justice,
  Caravans); the Buildings page lists every building broken first with Open plaque (the owner may open a plaque's
  screen from anywhere in the colony's world) and Show me. First steps are data (`first_step/*.json`).
- Colonists open fence gates (`body/ColonistNavigation` counts a shut gate as a door; `ActivityGoal.gates` opens and
  shuts it), so a fenced site needs a gate for bodies to walk in and out.
- Bodies are never saved (`shouldBeSaved` false); they are made again from the colony. A body that makes no
  headway for `stuck_ticks`, or strays `lost_distance` past the colony, is put down where it was going
  (`ActivityGoal.rescue`): the simulation, not the pathfinder, decides where colonists are.
- Routes (`body/Routes`, `body/PathBudget`): the first body to walk into a room or site from outside leaves its path
  to the place's way in as a trunk; later bodies plan a short leg onto it and search in full only inside the place.
  A trunk that lets a body down is dropped and learned again. Searches are capped at `path_budget` a tick.
- Society (`Society.step`, after work each step): sentences end, morality drifts, colonists who hate each other's
  people quarrel where they live and work, the miserable steal and desert, prisoners and unwatched slaves escape,
  guards and witnesses report, cases are judged (by the owner, a magistrate, a court's judge or a mob, set by
  policy), and sentences are carried out. A colonist who deserts, escapes or is exiled is kept as not alive with that
  `cause`.
- Newcomers (`ColonySim.immigration`, built 2026-12-11): on the immigration timer a content, fed colony with a
  free bed gets an applicant (`Colony.applicants`, saved in `Progress`), not a colonist; up to `max_waiting` wait at
  the Hall. They head the People page with Welcome and Turn away (`RRNet` actions `welcome`/`reject`,
  `ColonySim.decide`); one nobody answers joins by themselves after `decide_days` if there is room (0 = at once).
  Races and subraces are weighed by distance from their homes (`SubraceDef.homes`, LOTR's in its subrace files;
  `rules/HomeDistance`, tuning `home_near`/`home_half`/`home_floor`); a race is as near as its nearest people.
- Temperature need: the air at the Hall from `Providers.temperature` (LOTR's seasons and weather in Middle-earth,
  else the biome), pulled toward `climate.shelter_temp` for colonists with a home, against the race's
  `comfort_min`/`comfort_max` in degrees C.
- Furniture: rooms ask for tags (`#ringrealms:crafting_tables`, `barrels`, `bookshelves`, `cooking`, `forges`,
  `storage`, `lights`), which LOTR fills with its ovens, forges, chests, kegs, chandeliers, torches and tables
  (`lotr/.../data/ringrealms/tags/block`). Use a tag, not a single block, in new room requirements.
- Creative: a creative player's click on a research finishes it and its prerequisites at once (`Research.finishNow`),
  ignoring points, items, level, prestige and milestones.
- Research: anything a project names in `unlocks` (`job:`, `room:`, `site:`, `policy:`, `rule_block:`) is locked for
  a colony until it finishes that project (`Research.unlocked`). Perks multiply into `Policies.modifier`.
- The Create patch is the built-in data pack `src/main/resources/compat/create`, added only when Create is loaded;
  Ring Realms has no Create classes on its classpath. Machine posts work with anything a redstone signal stops.
- All tuning is data (see `docs/data.md`); `ringrealms:colony` settings hold the simulation numbers. Configs:
  COMMON `ringrealms-common.toml` (founding, difficulty, colonies), CLIENT (names over heads).

## Tests
`./gradlew :ringrealms:test` (unit tests for `rules/`) and `./gradlew :ringrealms:runGameTestServer` (80 GameTests,
under a minute; add `-PwithCreate` to load Create and test its patch). CI runs them with Create in the `ringrealms`
matrix entry. Tests set `Defs.overrideSettings` (hall gap
0, no desertion) and build their own rooms and farms so the real scans run.

## Looking at the screens
`client/DevScript` drives a client from a script (`-Dringrealms.devscript=<file in run/>`), like LOTR's: make a flat
world with `:ringrealms:runServer`, copy it to `run/saves/ui` with cheats on, add a data pack with fast immigration if
wanted, then `xvfb-run ./gradlew :ringrealms:runClient -PquickPlay=ui -PwindowSize=1280x720` (GUI scale 3, the
tightest common layout). `devscripts/ui_shots.txt` founds a colony, builds a house and shoots every colony screen
page, the plaque and plan screens and the colonist card. First run 2026-12-11 (12 layout bugs found and fixed).

## Not verified yet
- The Create schematic hookup (`sim/Schematics`): its component ids were checked against Create 6.0.10's jar
  (2026-12-03), but no schematic has been ordered in a game. Blueprints from `structure:<id>` and `file:<path>` are
  tested.
- A machine post wired to a real Create clutch: the post's signal is tested, the clutch is Create's own behaviour.
- Barks over heads, sitting (its render offset) and the Journal tab have not been seen in a client: what is said,
  the seat claims and the journal are GameTested, the drawing is not.
- Seen in a headless client at 1280x720 on 2026-12-11 (`devscripts/ui_shots.txt`): every colony screen page, the
  People page's applicants with Welcome / Turn away, the plaque screen (types and a registered House), the plan
  screen and the colonist card's tabs. Not yet seen: the plan panel over the game (`PlanHud`) and the red sparks. A fence gap's position is found by the same walk as a room's but has no GameTest (the test field
  has no bounded ground for the fill to give up on).
- The plaque labels, problem marks and colony key have not been seen in a client: the labels' content and auto-measure are GameTested, the drawing is not.
- The colonist screen was opened and every tab screenshotted in a headless client (2026-12-04). The other screens (colony, plaque, drag-and-drop rule editor) and the renderer have not been opened in a client; the
  editor's tree edits are unit-tested (`RuleTreeEditTest`), the plaque's controls GameTested (`PlaqueTests`).
- Known debt from the 2026-12-03 audit: need supply numbers in `ColonySim.supply`, newcomer rolls in `Recruit`
  (passion and skill odds) and the rule reading `season_day` (96-day year) are still Java constants, not data.
- Bodies' visible work: reaping, felling, sleeping, a blacksmith at its anvil and a stuck body's rescue are
  GameTested; building by bodies is not. The animations were looked at in a headless client (2026-12-04), not played in a real game.
