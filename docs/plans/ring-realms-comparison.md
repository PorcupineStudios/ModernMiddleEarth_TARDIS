# Ring Realms next to other colony mods and colony games (2026-12-18)

Aaron, 2026-12-18: "do extensive research on minecraft colony mods to see how ours compares and some gameplay
features we lack. also do research on the UI and gamerules of real colony games to see what needs reworking."

**How this was done.** Ring Realms was read from `main` at `92664ec9` (code, data under
`ringrealms/src/main/resources/data/ringrealms/ringrealms/`, the 2026-12-11 screenshots), with the earlier audits
(`ring-realms-player-audit.md`, `ring-realms-playthrough-2026-12-11.md`) built on, not repeated. Web search was off
for this session, so everything about the other mods and games is from memory of them up to mid-2026. Features I am
less sure of are marked *(unsure)*; check those before copying a detail. Nothing was played or built.

Rules kept throughout (Aaron's): watching or not must not change outcomes; nothing goes in Minecraft chat and no
"since you were last here" summary; buildings are registered with Plaques and their type is chosen, never detected;
one day is one year.

## The short version

Ring Realms is already deeper than any Minecraft colony mod in **simulation** (real digging and farming, unseen
colonies that keep the same pace, races with prejudice, crime and courts, caravans over real roads, a rule-block
editor). Where it falls behind, mods and games alike, is in four places:

1. **A colony has no life cycle.** There are no births, children or families, and colonists die of old age within
   one to three real days of play (numbers below). Every colony game with ageing pairs it with births.
2. **Nothing pushes back.** No raids, no winter, no disease, no demands. The 2026-12-04 audit said this; every game
   here shows how much of the fun lives there.
3. **The player can't direct people.** There is no way to make Thrain the blacksmith or to say "farming first";
   jobs fill by data priority. Every colony game, simple or deep, gives a work panel.
4. **The screens list numbers without causes or actions.** Mood 50 doesn't say why; the Work tab shows one job; the
   Laws and Research tabs are flat lists of jargon (`cx 1 +1 pts`) with no effects shown; every tab has a Refresh
   button.

## Part 1: Minecraft colony mods

### What each does well

**MineColonies** (the biggest; 1.21 versions exist).
- *Start*: a Supply Camp or Supply Ship item, craftable or found, places a pre-built start with a chest of goods;
  then the Town Hall. A survival player can always begin.
- *Buildings*: every building is a hut block from a style pack (medieval, Nordic, Asian, and more), placed with a
  Build Tool that shows a ghost preview and rotates it, then built by a Builder colonist who asks for the materials.
  Each hut has levels 1 to 5; upgrading a hut is a work order and raises what it does and how skilled its worker
  can get.
- *Requests*: the heart of its loop. A colonist who needs something (a tool, food, a material) shows a "!" over
  their head and posts a request; requests go to the Warehouse and Couriers, and anything nobody can make goes to
  the player, listed on a Clipboard item. Colonists also have interactions: they speak up about a missing bed or no
  food, with answers to pick *(details of the answers unsure)*.
- *Happiness*: from housing, food saturation and variety, guards nearby, unemployment, damage taken; shown as a
  breakdown in the Town Hall.
- *Threats*: raids by barbarians, pirates (who arrive by ship), Norsemen, Amazons and Egyptians, sized by the colony;
  guards from guard towers and barracks (knights, archers, druids) with patrol and follow orders. Raids can be
  turned off.
- *Life*: citizens have children (when housing is free), who grow up and go to school. Sickness needs a Hospital
  and a cure item. A Graveyard and Undertaker can bring back the dead *(unsure of the exact rule)*.
- *Research*: a University with a branched tree (civil, combat, technology), costs in items.
- *Town Hall screen*: citizens, permissions (ranks for multiplayer: officers, friends, hostile), statistics,
  settings (raids, auto-hiring), alliances and feuds with other colonies.
- *Visitors*: a Tavern brings visitors who can be recruited for an item they ask for.
- *Weak spots*: it needs its chunks loaded (an unloaded colony stops *(it has a config to keep them loaded)*); huts
  are its own schematics, not the player's building; little society (no races, no crime).

**Millénaire** (older, 1.12 and before *(1.21 status unsure)*).
- Villages of real cultures (Norman, Byzantine, Indian, Japanese, Mayan, Inuit, Seljuk) grow by themselves, one
  building project at a time, and **show it in the world**: signs in the town hall list the village's people,
  resources and current project.
- Villagers marry, have children who grow up and take jobs; families live in houses.
- Reputation per village and per culture; shops buy and sell; cultures give quests, including long ones.
- A player can found and lead a village of a culture, choosing its next projects.
- Lesson: a colony that builds and grows by its own culture is fun to watch; in-world signs beat menus.

**TekTopia** (1.12; one of Aaron's inspirations).
- Buildings are marked by a structure token in an item frame and checked for their blocks (Ring Realms' Plaque does
  this better, with chosen types).
- Villagers level up by profession; a Town Hall shows the village.
- Night threats: undead raids and a necromancer *(exact rules unsure)*; nomads and merchants visit.

**Minecraft Comes Alive (MCA Reborn).**
- Talking to villagers (chat, joke, flirt, gift), moods and personalities, **marriage, children and a family tree**,
  and villagers ageing up from babies.
- Village management: ranks for the player (from peasant to monarch), taxes, a building list of what the village
  has and needs *(unsure how deep the village screen is now)*.
- Lesson: relationships and family make players care about one colonist.

**Recruits (and its Workers add-on)** (talhanation; 1.20/1.21 *(1.21 unsure)*).
- Hired soldiers paid in coin and food upkeep; a **command screen** with groups, formations (line, square), follow,
  hold, patrol, attack; mounts; morale from hunger and pay.
- Workers add miners, lumberjacks, farmers, fishers and merchants on trade routes *(unsure which)*.
- Lesson for the War phase: a small command screen with groups is enough for most players.

**Custom NPCs.** A map-maker's tool: dialogue trees, quests, factions, roles (trader, follower, bank, transporter).
Lesson: Ring Realms' recruitment quests and requests could use data-driven dialogue.

**LOTR Legacy 1.7.10 itself** (the mod this pack ports). Hired units bought from captains with coin and alignment
(farmers who work a farm, guards, warriors who follow, with commands); faction invasions announced by horns; a
conquest grid on the map *(Legacy's later versions)*. `lotr_port` already has `npc/InvasionSpawner` and
`season/Seasons`, which Ring Realms can use through the API.

### Feature table

✓ has it, ~ partly, ✗ no. Ring Realms' column is from the code; the others from memory.

| Feature | Ring Realms | MineColonies | Millénaire | MCA | TekTopia |
|---|---|---|---|---|---|
| Start in survival | ✗ (no Town Hall recipe) | ✓ supply camp/ship | ✓ | ✓ | ✓ |
| Player-built buildings count | ✓ Plaques, chosen type | ✗ own schematics | ✗ | ~ | ✓ |
| Ship-with-mod building designs | ✗ (Create schematics only) | ✓ style packs | ✓ per culture | ✗ | ✗ |
| Building upgrades/levels | ✗ (room quality only) | ✓ 1 to 5 | ✓ | ✗ | ~ |
| Works while unwatched, same pace | ✓ (core rule) | ✗ | ✗ | ✗ | ✗ |
| Real digging, farming, herding | ✓ | ✓ | ~ | ✗ | ✓ |
| Couriers and warehouse | ✓ depots, couriers | ✓ | ~ | ✗ | ✓ |
| Colonist requests to the player | ✗ | ✓ core loop | ~ quests | ~ | ✗ |
| Choose who does which job | ✗ | ✓ (hire per hut) | ✗ | ~ | ~ |
| Births, children, families | ✗ | ✓ | ✓ | ✓ | ✗ *(unsure)* |
| Raids and defence | ✗ | ✓ | ~ | ✗ | ✓ |
| Sickness needing care | ~ (sick state, healers) | ✓ | ✗ | ✗ | ~ |
| Races, prejudice | ✓ | ✗ | ✓ cultures | ✗ | ✗ |
| Crime and justice | ✓ | ✗ | ✗ | ✗ | ✗ |
| Research tree | ~ (list) | ✓ tree | ✗ | ✗ | ✗ |
| Laws/policies | ✓ | ~ settings | ✗ | ~ taxes | ✗ |
| Trade between colonies | ✓ caravans | ~ | ✓ | ✗ | ~ |
| Visitors and recruiting | ~ applicants | ✓ tavern | ✓ | ✗ | ✓ |
| Multiplayer ranks | ✗ (planned) | ✓ | ~ | ✗ | ✗ |
| Diegetic (in-world) info | ✓ plaque labels, barks | ~ | ✓ signs | ✓ | ✗ |

Ring Realms leads on simulation and society. It trails on the things that make a survival player's first hours and
long game work: a way in, requests, building designs, upgrades, children, threats, and directing people.

## Part 2: colony games, their rules

### RimWorld
- **Storyteller**: threats are paced by a storyteller and sized by colony wealth and population, with quiet
  stretches after a hard event. Raids, sieges, mad animals, disease, blight, cold snaps, heat waves, solar flares,
  plus good events (wanderers, cargo pods, traders).
- **Mood is explained**: every thought is a line with a number (+5 "ate a fine meal", -10 "slept in the cold"), and
  mental-break thresholds are drawn on the bar. Ring Realms has thoughts already; they aren't shown that way.
- **Health by body part**, injuries that bleed and get infected, doctors, surgery, prosthetics.
- **Relationships**: friends, rivals, lovers, spouses, children, family ties that affect grief.
- **Ideology** (its DLC): precepts like Ring Realms' policies, with roles (leader, priest) and rituals.
- **Prisoners** can be recruited, ransomed or released for goodwill.
- **Visitors and traders** from factions; faction goodwill.

### Banished
- No hero, no tech tree: **people are the resource**. Births need free houses; children take years to work;
  everyone ages and dies. Badly run towns get **population waves**: many arrive or are born at once, and decades
  later die at once. This is exactly what happens to a Ring Realms colony with one-day years and no births.
- **Seasons rule**: crops grow only in the warm months, winter needs firewood and warm clothes, a bad harvest
  starves.
- **Nomads** arrive (accept or refuse; they may bring disease).
- **Disasters**: fire, tornado, disease, famine.
- **Labour panel**: one row per profession, + and - to set how many work it. The simplest direct control there is.
- **Stock limits** per good ("stop making tools at 200") on the town hall.
- **Graphs**: population, food, births and deaths over time.

### Dwarf Fortress
- **Labours and work details**: which dwarf may do which work; work details group them.
- **Work orders with conditions** ("make 10 barrels when barrels < 5"), close to Ring Realms' rule blocks but laid
  out as one-line orders.
- **Nobles and mandates**: officials appear with growth and make demands; ignoring them angers people.
- **Strange moods**: a dwarf grabs a workshop and makes an artifact if fed the right materials, or goes mad.
- **Migrant waves** tied to fortress wealth; **caravans** arrive in a set season each year.
- **Sieges and ambushes** grow with wealth; a military with squads, schedules and uniforms.
- **History as content**: engravings show past events; Legends mode browses the world's history. Ring Realms keeps
  a history log already.

### Frostpunk
- **Two meters, Hope and Discontent**, instead of one mood: one falls with suffering, the other rises with harsh
  laws. Hitting either end ends the game.
- **Book of Laws**: laws in two trees, each with a clear card (what it does, what it costs in mood), a cooldown
  between signings, and a fork late on (Order or Faith). Ring Realms' policies with complexity and points are the
  same idea; the presentation is the lesson.
- **Promises and demands**: citizens demand something ("heat the houses within 2 days"); a promise kept raises
  Hope, a broken one crashes it.
- **Shifts**: extended and emergency shifts as laws, with deaths and Discontent as the price.
- **The top bar**: temperature, day, every resource, and counts of sick, hungry and homeless, always visible.
- **Heat overlay**: see at a glance where it is cold.

### Manor Lords
- **Families**, not individuals, are the unit: a family is assigned to a building.
- **Burgage plots**: houses with back yards for a vegetable garden, chickens or an artisan; houses level up when
  their needs are met (market access, a church, goods), which raises what they produce and pay.
- **Approval**: drives whether families move in or leave.
- **Fields have fertility per crop**, crop rotation, seasons; harvest time matters.
- **Regions** with their own resources; **development points** spent on a perk tree per region.
- **Militia from families** in a crisis, a paid retinue, bandit camps, raiders, claiming regions.
- **Markets** where stalls distribute goods to houses; trade routes bought with pack animals.

### Songs of Syx *(details unsure)*
- Thousands of citizens of several species, each species with its own likes, needs and hates of other species.
- Rooms painted and furnished; their quality matters. Laws, crime and punishment per species; nobles with demands;
  armies on a world map.
- Closest in spirit to Ring Realms' races with prejudice, at a far bigger scale. Its UI leans on overlays and
  per-species summaries.

### Others worth a line
- **Going Medieval**: rooms recognised by furniture (like plaques without the choice), seasons, raids, perks.
- **Anno**: population tiers that need goods to rise; the goods chain is the game.
- **Stronghold**: popularity from food, tax and fear; fear makes workers faster but sadder. Close to Ring Realms'
  harsh policies.
- **Bannerlord** (for later phases): settlements with loyalty, security, prosperity and food; projects in a queue;
  governors with perks. Fits Aaron's governor rule.

## Part 3: rules to rework or add

Ordered by how much they change play. Size: S (data or small code), M (a system), L (a phase).

### R1. Life cycle: births, children, families (M to L)
**Today**: no births. Colonists arrive as adults aged `adult_age` to twice that (`Recruit`), and die at `lifespan`
(`ColonySim`, "old age"). At 20 real minutes a day:

| Race | Arrives aged | Dies at | Days left | Real hours left |
|---|---|---|---|---|
| Orc | 12 to 24 | 50 | 26 to 38 | 9 to 13 |
| Man | 18 to 36 | 80 | 44 to 62 | 15 to 21 |
| Hobbit | 33 to 66 | 110 | 44 to 77 | 15 to 26 |
| Dwarf | 30 to 60 | 250 | 190 to 220 | 63 to 73 |
| Elf | 50 to 100 | never | | |

So an Orc or Man colony turns over completely in a long weekend of play, losing every skill learned, while Dwarves
and Elves are effectively permanent. Immigration (one a day at most) is the only replacement.

**Rework**: couples form (MCA, RimWorld), a free bed in a house lets a couple have a child (Banished, MineColonies),
children grow to `adult_age` (Dwarf children for 30 days, Orc for 12) and learn from a school or a parent's job
(Banished school, MineColonies school), and an heir keeps part of a parent's skill. Mixed-race couples follow the
relation data (Aaron's call). Optionally slow ageing with a `years_per_day` setting, keeping the one-day-one-year
default. Watch parity holds: births and growth are rolls on the colony's random at the step, never on bodies.

### R2. Seasons and winter (M)
**Today**: crops grow by their site's clock all year; only a rule block reads the day of the year. `lotr_port` has
seasons (`season/Seasons`) and already feeds the temperature need through `Providers.temperature`.

**Rework** (Banished, Manor Lords, Frostpunk): crops sow and grow only in their months (data on `crop/*.json`),
winter needs fuel for homes (firewood or coal from the stores, by house), and warm clothes (the inventory's armour
slots) raise cold comfort. A season provider in the API so any world's seasons count.

### R3. Threats with a storyteller (L)
**Today**: none (audit C1, C2). Guards keep only the peace; colonists can't drown, fall or suffocate.

**Rework**: one threat director (RimWorld's storyteller) that sizes events by wealth, population and level, and
waits after a hard one. Events as data so a pack maker tunes them:
- Raids: orc bands, wargs, bandits; in Middle-earth from `lotr_port`'s invasion spawner and faction data, sent to
  Ring Realms through the API. Unwatched raids auto-resolve by the same numbers a watched raid is checked against
  (watch parity: the fight's outcome is rolled at the step; bodies play it out, like caravans).
- Disease (from newcomers, like Banished nomads; from bad food), fire in wooden rooms, blight, a hard winter.
- Good events: a wandering craftsman, a refugee family, a found cache, a festival guest.
- Defence: guards and a militia policy that arms everyone (Manor Lords), a watchtower site, walls with gates
  counted by a Wall plaque.
- A difficulty setting and an off switch (MineColonies lets raids be turned off).

### R4. Requests and demands (M)
**Today**: colonists never ask the player for anything.

**Rework** (MineColonies requests, Frostpunk promises, Dwarf Fortress mandates): colonists raise requests from
their unmet needs and from their job's missing inputs and tools, shown over their heads ("!") and on a Requests
list on the colony screen; the player fills them by hand-in, the couriers fill what the stores can. Bigger demands
come from levels and nobles ("a tavern within 3 days"); kept, they add a lasting good thought, broken, a bad one.
This also earns **prestige** (the playthrough's blocker 2): kept promises, levels reached and research done.

### R5. Building designs and upgrades (M)
**Today**: Create schematics only (needs Create and a schematic the player already has); buildings have no levels.

**Rework**: ship a schematic book of designs per race and culture (a Hobbit smial, a Dwarf hall, a Mannish
longhouse, an Orc camp), placed with a ghost preview like MineColonies' Build Tool and built by builders who list
missing materials as requests (R4). Buildings rise in level when their room quality and fittings reach a bar
(MineColonies hut levels, Manor Lords burgages), raising workers or beds. Plaques stay the only registration; a
design just builds the room a plaque then registers.

### R6. Families as households (S once R1 exists)
Manor Lords' unit: a household shares a house, eats together and moves in and out together. Fits Hobbit holes and
Dwarf halls; gives bark lines and journal entries more meaning (Aaron decides whether this replaces single
applicants).

### R7. Food variety and goods tiers (S to M)
MineColonies and Banished both want **variety**; Anno and Manor Lords tie house levels to goods. Ring Realms has
four crops and one food need. Add a variety thought (data: how many kinds eaten in the last days) and let LOTR's
foods count through data. Houses at higher levels want ale, pipeweed, furniture.

### R8. Mood as two meters for rulers (S)
Frostpunk's Hope and Discontent, Bannerlord's loyalty: keep colonist mood, and add a colony-wide **loyalty** to the
ruler that harsh laws, broken promises and taxes lower and festivals and kept promises raise. It feeds desertion,
rebellion and, later, the founding plan's governors and kingdoms.

### R9. Death with ceremony (S)
Burials at a graveyard site, a funeral thought, a grave marker that the history log can name (Dwarf Fortress
memorials). Sailing West for Elves (already in the design).

### Not worth copying
- **Pause and speed controls** (RimWorld, Banished): Minecraft can't pause a shared server; the unseen simulation
  already covers "fast".
- **Thousands of colonists** (Songs of Syx): bodies are capped at `max_bodies` 40 for good reason.
- **Body-part health** (RimWorld): a lot of work for little in Minecraft's combat; a wound/illness state with
  healers is enough.

## Part 4: UI to rework

From the 2026-12-11 screenshots (`/mnt/project-files/ring-realms/screens-2026-12-11/`) and the screen code.

### U1. A Work page that directs people (M)
**Today** (`c_work.png`): one line, "Guard 2 / 2", and "22 more jobs need a building or a site". No people.
Colonists show "Idle" on the People page with no way to give them a job.
**Rework**: two views on one page.
- *Simple* (Banished): one row per open job with its count and + and - buttons (they write the job's quota, which
  the rule blocks already read).
- *Detailed* (RimWorld work tab): people down, jobs across, cells set to 1 to 4 or off, skill shown in each cell,
  click a name to pin a colonist to a job. `Assign` already sorts by priority; this adds a per-colonist one.
- Locked jobs listed greyed with the building or research that opens them, instead of "22 more jobs".

### U2. Explain every number (S)
**Today** (`c_overview.png`): "Mood: 50", "People: 16 (beds: 0)", "Policies: complexity 0 of 3, points 1".
**Rework** (RimWorld thoughts, MineColonies happiness breakdown):
- Hovering or clicking mood shows the thoughts behind it with numbers, the colony's and each colonist's, with the
  break and inspiration lines drawn on the bar.
- Shortfalls in red with their fix: "16 people, 0 beds: build a House" linking to the plan step.
- Plain words for policy budget: "Laws: 0 of 3 slots used; 1 point to spend".

### U3. A status strip and alerts, not chat (S to M)
Frostpunk's top bar and RimWorld's alert column: a small HUD strip while in the colony (people, food days, mood,
homeless, sick, beds), and a short column of **live** problems ("3 homeless", "Smithy has no iron", "Raid coming")
that disappear when fixed. Not chat, not a summary of what happened away: live state only, off by a CLIENT config.
Aaron should confirm this fits his no-chat rule.

### U4. Laws as a book (S to M)
**Today** (`c_laws.png`): checkboxes with `cx 1 +1 pts` per line, no description visible.
**Rework** (Frostpunk Book of Laws): one card per law with what it does, which races like or hate it (from the
thoughts data), its cost in words, and the laws it rules out. Group as now; show signed laws first.

### U5. Research as a tree (M)
**Today** (`c_research.png`): a list by lane with `0 / 50`, no unlocks shown, no prerequisites drawn.
**Rework** (MineColonies University, RimWorld research): a scrolling tree with lines from prerequisites, each node
listing what it unlocks (rooms, jobs, laws) with their icons, the current project at the top with its progress and
scholars, and forks drawn as a split with the closed rival greyed.

### U6. Live screens (S)
Every colony tab has a Refresh button. The plaque screen already refreshes every two seconds; do the same for the
colony screen and drop the button.

### U7. People page (S)
**Today** (`c_people_colonist.png`): the detail panel's text runs off the right ("waiting at the"); skills are a
wrapped line; the green bar is unlabelled.
**Rework**: wrap or truncate with a tooltip; skills as bars with passion marks; a label or tooltip on the bar
(mood); sort and filter (by job, race, mood); a family line once R1 exists.

### U8. Overlays in the world (M)
Frostpunk's heat overlay, Manor Lords' fertility, MineColonies' border: a key that shows the colony border, room
outlines with their type colour, fields' crops and season, and where it is cold. Plaque labels and red sparks are
already the start of this.

### U9. Graphs (S)
Banished and RimWorld history graphs: population, food, mood, births and deaths over the colony's years, from data
the history log already records. A tab or a section of the Journal.

### U10. Journal (S)
Severity colours (RimWorld letters: red threat, yellow warning, blue news), filters, and a Show me link on entries
about a place or a person.

## Suggested order

Aaron is playing in creative for now (2026-12-11: no recipes or research costs yet), so the survival way in (a
Town Hall recipe, earnable prestige) waits; everything below works in creative.

1. U1, U2, U6, U7: the cheapest changes that make the colony controllable and readable.
2. R1 life cycle (the turnover problem gets worse the longer anyone plays).
3. R2 seasons and R4 requests, with U3 alerts.
4. R3 threats with defence, then U4, U5, U8 to U10.
5. R5 designs and upgrades, R6 to R9.
6. When survival play starts: the Town Hall recipe, and prestige earned through R4.

## For Aaron to decide
- Births and families (R1), or slower ageing, or both.
- Whether a HUD alert strip (U3) is fine under "nothing in chat".
- Whether threats are on by default, and how hard.
- Whether households (R6) replace single applicants.
