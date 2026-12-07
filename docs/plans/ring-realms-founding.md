# Ring Realms: founding colonies, with countries in mind (proposal)

Aaron, 2026-12-06: "Lets change how founding a colony works too, especially with countries in mind".

Aaron chose 2026-12-07 (option B below, with rules): "B, but there's rules for joining a country (have to be
pledged to join and then you can't change that kingdom's policies (colony polices are different than kingdom since
you aren't a king just a governer) and you can't settle your colony within the borders of a different one without a
massive alignment hit". Not yet built. "Country" here means what the design calls a realm or kingdom: a named state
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
  - **Whose land it is:** unclaimed, your country's, or another country's. Founding inside another country's
    borders is allowed but costs a **massive alignment hit** with that country (Aaron, 2026-12-07), shown before
    you confirm: "This is Rohan's land. Founding here costs 500 alignment with Rohan (you have 120)." Enough of a
    drop makes it hostile (the design: it attacks you in waves).
  - **What the land gives:** the land (region), its home goods and crops, water, rock and trees near, the nearest
    road and colony, and the days a caravan would take to reach them.
  - **What you would claim:** the tiles your new colony would hold, shown on a small map.
  - **For which country:** found a new country (name, banner; you are its king), settle for a country you are
    pledged to (you are its governor), or stay a free town.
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

### 5. Joining someone else's country (Aaron's rules, 2026-12-07)
- **You must be pledged to a country to join it.** A pledge is the player's (as LOTR's pledge is); its terms (the
  alignment needed, the ruler's approval for a player's country) are data and the country's own setting. Only then
  can you found a colony for it or bring an existing colony into it.
- **Two levels of policy.** A country has **kingdom policies** (laws, war, diplomacy, tax and tribute, race laws
  across the realm) that only its king sets. Each colony has its **colony policies** (the ones built today: work,
  rations, justice, markets...) that its owner sets. A pledged player is a **governor**: they run their colony's
  policies but can't change the kingdom's, and a kingdom policy can forbid or require some colony policies.
- The country's other rules reach a governor's colony: it pays tribute, follows the country's wars and treaties,
  and its land counts as the country's.
- Pledging to a Middle-earth country uses LOTR's alignment through the API, and it is the start of the design's
  "taking a crown" questline. For player countries, Ring Realms keeps its own alignment (standing) per player and
  country, so the founding hit works everywhere.
- Several players in one country, with ranks and permissions, as the design says.

## What a first colony makes (Aaron chose B)
- **A. Your first colony always founds your own country.** Simple; every player is a ruler from day one.
- **B (chosen). At founding, choose: found a new country or settle for an existing one** (a player's, or Gondor, Rohan...).
  Unpledged colonies can also stay free towns. Most flexible; fits pledging and taking a crown.
- **C. Start as a free town; found a country later** with a Royal Charter once you have enough colonies or
  prestige. A country becomes a mid-game goal.

## Rough order (each a slice with its own GameTests)
1. Countries as state (players' and data), pledges, kingdom and colony policies apart, alignment per player and
   country (an API provider, LOTR answering for its factions); the Charter, its recipe and its founding screen
   (whose land and the alignment hit, what it gives, which country).
2. The API territory provider; claims and the founding screen's map; LOTR's map layer reads Ring Realms' claims.
3. Expeditions for later colonies, on the caravan schedule.
4. Ranks and permissions for several players in one country; then diplomacy, which builds on all of it.

## Settings (data)
`founding.json`: Charter costs per colony count, prestige per colony count, `hall_gap`, first settlers and goods
for a new country, expedition minimum people and goods, claim radius by level, the alignment hit for founding in another
country's land and how far it must drop to make the country hostile.
