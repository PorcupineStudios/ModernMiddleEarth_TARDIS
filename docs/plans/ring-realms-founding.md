# Ring Realms: founding colonies, with countries in mind (proposal)

Aaron, 2026-12-06: "Lets change how founding a colony works too, especially with countries in mind".

This is a proposal, not yet built. "Country" here means what the design calls a realm or kingdom: a named state
that holds land, has colonies (one is its capital), a ruler, and dealings with other countries. In Middle-earth the
countries already on the map (Gondor, Rohan, the Shire, Mordor...) are countries too.

## How it works today (from the code)

- **Ring Realms** (`sim/Founding`): placing a Town Hall founds a colony on the spot, if the player's prestige is at
  least `founding_prestige` (config, 0, since nothing earns prestige yet), they own fewer than `max_colonies` (5),
  and no Hall is within `hall_gap` (160 blocks). Four random settlers appear with bread and seeds. There is no Town
  Hall recipe, no country, no land, and nothing checks whose land it is.
- **LOTR** (`lotr_port`'s older colony code, which the design says Ring Realms replaces): a Colony Charter makes a
  Hall for the founder's pledged faction; `/lotr_kingdom found` makes a player kingdom with a colour and a capital;
  `Borders` holds who owns each 128-block map pixel in three layers (conquest marks, colony claims, the original
  map); diplomacy, conquest and AI realms are built on top. See `lotr/docs/borders.md` and
  `lotr/docs/colonies-and-kingdoms.md`.

So there are two half-systems: Ring Realms has deep colonies with no countries, and LOTR has countries and borders
whose colonies are meant to go away. The founding rework is the place to join them.

## The proposal

### 1. Every colony belongs to a country
- A **country** is Ring Realms state (`state/Realm`, saved with codecs): id, name, banner colours, ruler (a player
  or a generated ruler), members with ranks, capital colony, colonies, laws (country-wide policies, later),
  treasury rule (per colony or shared, as the design says), and its relations.
- Countries come from three places:
  1. **Founded by a player** with their first colony (below).
  2. **Countries from data** (`ringrealms/realm/*.json`): a name, colours, races, a home land, and how it treats
     newcomers. LOTR ships Middle-earth's as data (`data/lotr_port/ringrealms/realm/gondor.json`...), so Ring Realms
     still never depends on `lotr_port`. Without LOTR (another dimension, a vanilla world) there are none, or
     whatever a pack adds.
  3. **Bot realms** founded by the simulation later (design: diplomacy and bot realms).
- A colony with no country exists only as a **free town** (see choice B below).

### 2. Founding with a Charter
- **A Charter item** (recipe and cost in data; the first one is cheap, later ones need prestige) replaces placing
  a bare Town Hall. This also gives survival players a way to start (audit A1). The Town Hall block is then made by
  the Charter, not crafted.
- **Using the Charter opens a founding screen** that shows the place before you commit:
  - **Whose land it is:** unclaimed, your country's, a friend's, or a country that will be angry. "This is Rohan's
    land. Rohan will see you as an enemy and send riders." (Design: founding inside a realm's land is allowed but
    makes it your enemy.)
  - **What the land gives:** the land (region), its home goods and crops, water, rock and trees near, the nearest
    road and colony, and the days a caravan would take to reach them.
  - **What you would claim:** the tiles your new colony would hold, shown on a small map.
  - **For which country:** found a new one (name, banner) or settle for one you belong to.
- **Confirm, and the colony starts:** the Hall stands, the bell rings, the name shows as a title, and the settlers
  walk in (audit A2).

### 3. Later colonies are settled by people you send
- A second colony is founded by an **expedition** from an existing colony: pick colonists (who agree to go), goods
  and animals on the Charter screen, much like a caravan. They gather at the home Hall, walk the route (roads and
  bridges matter), and the colony is founded when they arrive. Watched or not, it takes the same time (core rule):
  it runs on the caravan schedule (`CaravanBodies`).
- The new colony's first settlers are your own people, with their races, skills and moods, not four random rolls.
  Random newcomers still arrive later.
- The first colony of a new country has no home to come from, so its settlers arrive from the land around it (the
  land's races, as now).

### 4. Land and borders through the API
- A new **territory provider** in `api` (`Providers.territory`): the grid of tiles in a dimension (LOTR: map pixels
  of 128 blocks; elsewhere a stand-in grid of a few chunks, as the design proposes), and who held each tile
  originally. LOTR answers from its original map (`BorderData.base`).
- **Ring Realms keeps the layers play changes**: claims from colonies (size and level, roads carrying influence,
  the design's border rolls) and conquest. It posts them back through the API so LOTR's map layer (key B) and its
  spawning hooks keep working without knowing about Ring Realms.
- The founding screen, caravans, diplomacy and war all read the same layers.
- LOTR's own kingdom, border-claim and charter code is retired once this works (as the design already plans for
  its colony code).

### 5. Joining someone else's country
- A player can **pledge** a colony to another country (a player's, or one from data). A pledged colony keeps its
  own policies but pays tribute and follows the country's wars, as the design's vassals. Pledging to a
  Middle-earth country may need alignment (from LOTR through the API) and is the start of the design's "taking a
  crown" questline.
- Several players in one country, with ranks and permissions, as the design says.

## The choice for Aaron: what does a first colony make?
- **A. Your first colony always founds your own country.** Simple; every player is a ruler from day one.
- **B. At founding, choose: found a new country or settle for an existing one** (a player's, or Gondor, Rohan...).
  Unpledged colonies can also stay free towns. Most flexible; fits pledging and taking a crown.
- **C. Start as a free town; found a country later** with a Royal Charter once you have enough colonies or
  prestige. A country becomes a mid-game goal.

## Rough order (each a slice with its own GameTests)
1. Countries as state (players' and data), every colony in one; the Charter, its recipe and its founding screen
   (whose land, what it gives, which country).
2. The API territory provider; claims and the founding screen's map; LOTR's map layer reads Ring Realms' claims.
3. Expeditions for later colonies, on the caravan schedule.
4. Pledging, ranks and permissions; then diplomacy, which builds on all of it.

## Settings (data)
`founding.json`: Charter costs per colony count, prestige per colony count, `hall_gap`, first settlers and goods
for a new country, expedition minimum people and goods, claim radius by level, how countries react to founding in
their land.
