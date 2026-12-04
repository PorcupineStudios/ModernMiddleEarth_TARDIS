# Ring Realms phase 4: markets, regional goods, caravans and roads

Aaron, 2026-12-04, on the design's next phase (`ring-realms.md`, "Economy" and "Caravans and roads"):

> Markets should be useable by the player owning the colony too, some policies allow you to take as much as you want,
> some policies disable you donating items to colonists, etc
> Try to add at least one regional good per country of middle earth
> Make sure its a caravan prefab system where you can select the caravan members and form them into a group which
> can be called in a variable in the rulesets
> Roads should hook into the middle earth roads, bridges (roads across rivers and lakes) are required to pass water.

Ring Realms still never depends on `lotr_port`: Middle-earth's lands and goods arrive as data
(`data/lotr_port/ringrealms/...`), its roads through a new `ringbearer_api` provider.

## 1. Markets

Status (2026-12-04): done. `sim/Market`, the Trade button on a market's plaque, `MarketTests` (done-when 1 and 2,
plus barter and debasement). Rule readings `price` and `treasury` are not added yet.

- **Prices.** Every item has a base value (`ringrealms/value/*.json`: item or item tag -> value; unlisted items are
  worth `default_value`). A colony's price for an item is its base value times a supply factor: what the stores hold
  against what the colony uses in `target_days` (food eaten, recipe inputs, building materials), clamped between
  `min_factor` and `max_factor`. Scarce goods cost more; a glut is cheap. Sell price is the buy price times
  `sell_share`.
- **Currencies** (`ringrealms/currency/*.json`): coin items and what each is worth (LOTR's silver coins 1, 10, 100;
  without LOTR, Ring Realms' fallback is emeralds). A colony's treasury is the coins in its stores. Exchange between
  two colonies' currencies goes by value. A colony that **debases its coin** (policy) pays more coins for the same
  value: its coin's worth falls a little each day it is in force (inflation), and recovers slowly once repealed.
- **The Market** is a room type (a stall: a barrel and a lectern or sign) with a **merchant** job. Without a staffed
  market there is no trading, for the owner or for caravans.
- **The owner trades at the market** (its plaque screen, a Market tab): buy from the stores with coins, sell to the
  colony for its coins, **donate** goods (colonists get a thought), and **take** goods. What the owner may do is set by
  policy:
  - *Free market* (default): buy and sell at the colony's prices; donating allowed; taking not allowed.
  - *Lord's due*: the owner takes whatever they want for nothing (colonists resent it: a thought, morality pull).
  - *Tithe*: the owner takes up to `tithe_share` of each good a week for nothing; more must be bought.
  - *No gifts*: donating is disabled (proud or closed peoples).
  - *Barter*: no coins; buying and selling are swaps of goods of equal value.
  - *Debased coin*: see Currencies.
  Each policy's numbers are in its file.
- Rule readings `price`, `treasury`; command `set_price_floor` is left for later.

## 2. Regional goods

Status (2026-12-04): done. `sim/Regions`, 33 land files in `lotr/src/main/resources/data/lotr_port/ringrealms/region/`
(generated once from a table; biomes and items checked by `RingRealmsDataTests` in the LOTR port), `RegionTests`. Changes
from the table below, to keep every good real: Eriador's good is leeks (sown), not athelas (no gathering job yet);
Lindon's pearls and the Gulf's coral come from a land's own fishing loot table (`fishing_loot`); swan feathers come
from swans kept in a pasture (their loot); cocoa is made by cooks from cocoa beans; Gondor's good is lebethron wood.

`data/lotr_port/ringrealms/region/<land>.json`: a land's name, its biomes, its goods, and how its goods are made.
A colony is in a land when the biome at its Town Hall is one of the land's. A land's goods are:
- **dug or grown there** (mithril in the Misty Mountains, gulduril in Dol Guldur, salt by the Sea of Nurnen): the
  quarry and mines already give only what is really in the ground, so these need nothing more;
- **sown there**: a crop file may name `regions`, and a farm sows it only in one of them (pipe-weed in the Shire);
- **made there**: a land may add recipes to a job (lembas by Lórien's cooks, mead by Rohan's brewers), made only by
  colonies in that land.
A land's goods are cheap at home (`home_factor`) and dear elsewhere (`away_factor`), so caravans carrying them earn.

The first set, one or more per land (all items checked to exist in `lotr_port`):

| Land | Good | How |
|---|---|---|
| The Shire | pipe-weed leaf | sown |
| Bree-land | ale | made (brewer) |
| Eriador and the Lone-lands | athelas | gathered (forager) |
| Lindon | pearls | caught (fishery loot) |
| Eregion and Swanfleet | swan feathers | gathered |
| Rivendell | miruvor | made (cook) |
| Blue Mountains | blue dwarven steel | made (smith) |
| Angmar | orc steel | made (smith) |
| Forodwaith | fur | made (tanner) |
| Misty Mountains | mithril | dug |
| Grey Mountains | opals | dug |
| Erebor | sapphires | dug |
| Iron Hills | dwarven steel | made (smith) |
| Dale | pears | grown (orchard) |
| Woodland Realm | elven steel | made (smith) |
| Dol Guldur | gulduril | dug |
| Lothlórien | lembas | made (cook) |
| Fangorn | ent-draught | made (brewer) |
| Vales of Anduin | honey | apiary (already real) |
| Rohan | mead | made (brewer) |
| Dunland | flax | sown |
| Isengard | uruk steel | made (smith) |
| Gondor | lebethron wood | felled (forestry) |
| Mordor | morgul steel | made (smith) |
| Nurn | salt | made (salt pans by the Sea of Nurnen) |
| Dorwinion | red wine | made (brewer) |
| Rhûn | plum kvass | made (brewer) |
| Near Harad | dates | grown |
| Umbar | pomegranate wine | made (brewer) |
| Gulf of Harad | coral | caught |
| Far Harad savanna (Morwaith) | lion fur | made (tanner) |
| Far Harad jungle (Taurethrim) | cocoa | grown |
| Half-troll lands | torog draught | made (brewer) |

"Made" goods are recipes that only run in that land, with inputs from ordinary goods (lembas from wheat and honey).
Where a land's good is dug, felled or caught, LOTR's world generation already keeps it there.

## 3. Caravan prefabs

Status (2026-12-04): done, unwatched. `sim/Caravans`, the Caravans tab, rule blocks `caravan` (level 2) and
`send_caravan` (level 2), `CaravanTests`. Members don't walk as bodies yet (a later step, as planned).

- A **caravan prefab** is a named group the owner forms on the colony screen's **Caravans** tab: pick colonists as
  merchants, guards and drovers, and pack animals from a pasture. Members stay in their jobs at home and are taken
  from them while the caravan is out. A prefab saves who is in it; members who die or leave drop out.
- A caravan is **sent** with orders: where to (another colony with a market), what to sell (items and amounts or
  "everything over N"), what to buy, and when to come back. It carries what its members and animals can carry
  (`carry_per_member`, `carry_per_animal`).
- **In rules**, a prefab is a variable: the value block `caravan` reads a prefab by name (`home`, `away`, `members`,
  `cargo`, `days_out`, `last_profit`), and the command `send_caravan` sends it (`to`, `sell`, `buy`). So a rule can say
  "if pipe-weed > 200 and caravan Bywater Traders is home, send it to Bree selling pipe-weed over 100".
- At the destination the caravan sells and buys at that colony's market prices (in its currency, by exchange), then
  walks home. Profit is kept per trip.
- Unwatched, a caravan moves along its route at its members' walking speed (slower with loaded animals). Watched,
  its members walk as bodies near players (a later step; first they are shown on the plaque and colony screens).

## 4. Roads and bridges

Status (2026-12-04): done. `ringbearer_api` `RoadProvider` (`road(level, x, z, radius)`: the best road within
`radius`, since a route cell is wider than a road; `travelled(level, route, radius)`), LOTR's `road/CaravanRoads`
(`caravan_wear` in `road_works/settings.json`), `sim/TradeRoutes` (settings `trade.routes`), the Bridge site type
(`world/BridgeScan`), `RouteTests` and `RoadWorksTests.caravansSeeAndWearRoadWorks`. Besides the provider, a loaded
column topped with a road block (`#ringrealms:road_surface`) is a road, and a loaded column's real water counts as
water whatever its biome. The colony screen's Caravans tab shows each destination's days and road share, or why
there is no way.

- New `ringbearer_api` provider **`RoadProvider`**: `road(level, x, z)` (is this column on a road, and its tier),
  and `travelled(level, route)` (a caravan walked this way). The LOTR port answers from Middle-earth's map roads
  (`world/map/Roads`) and its road works (`road/RoadWorks`), and `travelled` adds wear to the road works stretches the
  route follows, so caravans wear in trails (step 2 of `docs/plans/roads.md`).
- **Routes** are planned on a grid of `route_cell` blocks (16) between colonies with A*: road cells are cheap
  (`road_cost`), open land costs 1, hills and mountains more (biome tags), and **water cells (rivers, lakes, the sea:
  biome tag `ringrealms:water`) cannot be crossed except on a road or a bridge**. Middle-earth's map roads already
  bridge the rivers they cross. A route is cached per colony pair and planned again when roads or bridges change.
- **Bridges** are built by players and registered with a Building Plaque as the site type **Bridge**: a deck of
  solid blocks with water under it, joining land to land. The plaque finds the deck and both ends, and the route grid
  lets caravans cross there. A bridge that is broken (the deck gone over water) stops counting.
- No route, no caravan: the Caravans tab says why (water in the way with no bridge).

## Done when (GameTests)

1. The owner buys at a colony's market with coins and sells to it; prices rise when a good is scarce and fall when
   it piles up.
2. Under *Lord's due* the owner takes goods for nothing; under *No gifts* a donation is refused; without either,
   taking is refused and donating works.
3. Regional goods: a crop limited to a land is sown in that land and refused outside; a land's recipe runs only in a
   colony of that land; a land's good is cheap at home and dear away. (Ring Realms tests use a test land over vanilla
   biomes; a LOTR GameTest checks every shipped land file's biomes and items exist.)
4. A caravan prefab formed from chosen colonists is sent by a rule naming it, travels, sells at another colony,
   buys, comes home with the goods and its profit, and its members are back at work.
5. Routes: a caravan's route follows a road where one runs; a river with no bridge blocks it; a bridge registered on
   its plaque lets it cross; breaking the deck blocks it again. `travelled` adds wear to a LOTR road works stretch
   (LOTR GameTest).

## Order of work

1. Markets and the owner's trading, with the policies.
2. Regional goods (lands, region-limited crops and recipes, the LOTR land files).
3. Caravan prefabs, the Caravans tab, rule blocks, unwatched travel and trade.
4. Roads: the API provider, the LOTR side, route planning, bridges on plaques.
Later: caravans walking as bodies, caravans on the LOTR map, raids and escorts (with war), loans between players,
wealth classes.
