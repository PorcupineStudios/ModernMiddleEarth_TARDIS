# Virtual playthrough: what a survival player can't reach (2026-12-11)

Aaron, 2026-12-11: "mentally walk through the code as if you were the game being played by a player. go from call to
call to call. and actually do a virtual playthrough of the current content and see what is inaccessible and
uncomplete".

**How this was done.** Read from `main` at `97321acc` (PR #244), not played. Two kinds of checks:
- *Traced by hand*: the code path a survival player takes, from first join through the TARDIS, the LOTR colony,
  pledging and the boss fight. Each finding names the file or data it comes from.
- *Scripted*: every item model in all four content mods checked against every recipe (faction-table recipes
  included), loot table, NPC shop, data file and structure template; every NPC type checked against every way one
  spawns (natural spawn lists, structure templates, delves, invasions, borders, bosses, chases). The scripts don't see
  Java that places blocks or spawns NPCs, so each scripted hit below was also grepped for in the Java.

Open PRs (#245 to #249) are not counted. The Ring Realms audit of 2026-12-04 (`ring-realms-player-audit.md`) is not
repeated here; only what is still true from it, or new, is listed.

## Ordered by how badly it blocks a player

### 1. Whole features a survival player can never reach

| # | What | Why (from the code) | Fix size |
|---|---|---|---|
| 1 | **Ring Realms can't be started** | `ringrealms:town_hall` still has no recipe, shop or loot (only `/ringrealms` and creative give it). Same finding as 2026-12-04, still open. | S: one recipe |
| 2 | **No brass in Middle-earth** | Create adds zinc ore only to `#minecraft:is_overworld` (checked in Create 6.0.10's own `zinc_ore.json` biome modifier); no Middle-earth biome is in that tag, and the LOTR ores have tin but no zinc. The Overworld is reachable only by TARDIS, after the Restored Core milestone. Blocks the Artron Alternator, Artron Battery, Hull Plate, Escape Capacitor, and every brass part of Create and Aeronautics (so the harness mod's vehicles too) until then. | S: tag Middle-earth biomes into `is_overworld` (or a zinc ore feature of our own); check nothing else keys on that tag |
| 3 | **Rift energy doesn't exist** | `energy/rift.json` and `tuning.energy.rift` describe rifts, but no Java spawns a rift or adds rift energy, and there is no `feature/rift_scoop.json`. So Hull 3, Navigation 4, Stabilizers 3, Rooms 3 and the Cavern and Megastructure shells can never be paid. Hull 3 also gates Deep Time. | M: the rift entity, spawning and the scoop |
| 4 | **The Vortex Drive and Void Anchor milestones can only be passed by command** | Neither milestone file has `requirements` ("none = only by command", `docs/progression.md`). Behind them: the Nether destination, the End destination, time travel, Deep Time, and the Navigation 5, Power 4 and Rooms 3 caps. (The console's time controls are hidden on purpose, Aaron 2026-11-19.) | S: requirements in data, once decided |
| 5 | **The Great Goblin's boss fight never starts on its own** | The only caller of `BossFights.start` is `/lotr_boss start` (`npc/boss/BossCommand`); `lotr/docs/boss-fights.md` says so too. Walking up and hitting him gives a plain melee mob. The after-boss chase waits on the fight's end, so it never runs either (the alarm-kill chase still does). | S: start it when a player enters the throne zone or hits him |
| 6 | **No hired units for four factions** | Their only captain never spawns: Lothlórien (`galadhrim_lord`), Woodland Realm (`wood_elf_captain`), Blue Mountains (`blue_dwarf_commander`), Rhûn (both). Also never spawning: Angmar and Mordor orc mercenary captains, the Mordor slaver, the Rohirrim Marshal, the Rivendell Lord, Near Harad and Harnedor warlords, the Nomad chieftain. | M: put them in structures or spawn lists |
| 7 | **59 shops sit on NPCs that never spawn** | Village market folk were never placed: bakers, brewers, butchers, florists, fishmongers, masons, lumbermen and miners of Bree, Gondor, Rohan, Rhûn, Harad, Umbar and the Gulf; merchants of Dale, Dorwinion, the Iron Hills and the Blue Mountains; the Galadhrim, Rivendell and scrap traders. **Isengard has no trader at all** (`uruk_hai_trader`). Cause: each village kind is one fixed template, and the templates carry few of LOTR's market NPCs. | M to L: market stalls in the village templates |
| 8 | **The Wizard can't be recruited** | `recruit/wizard.json` needs a `lotr_port:gandalf` envoy, and Gandalf spawns nowhere. (Rangers of the North do spawn.) | S: a spawn rule for him |

### 2. Things that start but can't be finished

| # | What | Why | Fix size |
|---|---|---|---|
| 9 | **Some mini-quests can't be completed** | Quest pools ask for creatures that never spawn: bandits (Bree, Dorwinion, Nomads), Harad bandits and desert scorpions (Nomads, Gulf of Harad), crocodiles (Morwaith), birds, rabbits and scrap traders (Dorwinion, Rhûn). | S: drop those entries, or spawn the creatures |
| 10 | **Three immigration perks and the Midsummer festival can't be unlocked** | They need the colony upgrades `guest_house`, `open_roads` and `scholars_welcome`. No research, building or milestone grants an upgrade; only `/lotr colony upgrade` sets one. | S: grant them from research or milestones |
| 11 | **Hired units have no horn** | The Horns of Command (halt, ready, summon) are registered items with no recipe and no code behind them. Units still answer to sneak + right-click. | M: the horns' behaviour, then a recipe |

### 3. Slow or confusing, but possible

| # | What | Why | Fix size |
|---|---|---|---|
| 12 | **A new LOTR colony grows by one person per half hour** | `colony_immigration/settings.json`: 1 slot, groups of 1, the board redrawn every 36000 ticks (30 minutes); a taken or refused offer leaves its slot empty until then. A second slot only comes at 5 people. So the first five people take about two and a half hours. Aaron just asked for a refresh command for this reason. | S: more slots or a shorter refresh early on |
| 13 | **Two colony mods, two items called "Building Plaque"** | `lotr_port:building_plaque` (gold nuggets and planks, LOTR colonies) and `ringrealms:building_plaque` (a sign and paper, Ring Realms) have the same name and different rules, and both mods found colonies differently (a Colony Charter versus a Town Hall block). A player who crafts the wrong one gets a plaque that ignores their colony. | Decision: which colony system the pack keeps for what |
| 14 | **A Town Hall's table requirement was cut off its tooltip** | Fixed in PR #249 (open, CI green). | Done when merged |
| 15 | **"Village" means two things** | Immigration's "Village" level starts at 5 people; the colony milestone "Village" needs 15. | S: rename one |
| 16 | **The Overworld, Nether-return aside, is TARDIS-only** | Nothing in the LOTR port moves a player between Middle-earth and the Overworld (no portal; LOTR's ring portal isn't ported). Nether portals return players to the world they came from, so the Nether works. Vanilla villages, strongholds and the End wait for Restored Core. This may be intended. | Decision |

### 4. Items and blocks with no way to get them

Scripted, then each checked for Java that places it. Spawn eggs and admin blocks (NPC respawner, spawn egg) are left
out, and so is the retired Building Writ.

- **Never generated and never crafted**: copper, silver and gold treasure piles; stalactites and stalagmites (stone
  and ice); goran and cargoran; Chill of Daedelos; exploding termites; giraffeskin rug; marsh lights; troll statues 2
  and 3.
- **Utumno and the portals** (not ported, already in `lotr/docs/missing-features.md`): Utumno key parts, Utumno
  portal and return portal, the elven and Morgul portals. The Utumno orcs, wargs and trolls never spawn either.
- **TARDIS**: the Repair Station block has no recipe. The repair core under the console opens the same tree, so
  nothing is blocked.

Creatures that never spawn (so nothing that needs them happens): butterflies, swans, seagulls, fish, midges,
termites, gorcrows, crebain, the mallorn ent, the mountain troll chieftain, Saruman, and the barrow, ruin and pyramid
wraiths. Bears, aurochs, lions, flamingos and other animals listed in `npc_animals` were counted as spawning.

## What worked when traced

These paths were followed call by call and nothing blocked them:
- **First join**: `Worlds.placeOnFirstJoin` moves the player to the start world (Middle-earth) and its saved spawn;
  the race picker opens on the dimension change (`Races.joined`); the crash-site TARDIS is placed east of that spawn
  on the first server start (`CrashSite.place`).
- **The TARDIS's first three stages**: the wreck starts with 0 kinetic, but the power subsystem's level 0 already
  holds 100, so a Winder (copper, a Create shaft and andesite casing, all makeable in Middle-earth) on any Create
  power next to the box pays Navigation 1, Power 1 and Console 1. Materialised Flight then lets the box fly, and
  flying turns kinetic into artron for the artron repairs and research. Patched and Flight-worthy need only kinetic
  and artron, and Restored Core opens the Middle-earth and Overworld destinations (500 kinetic, under the 1000 cap at
  Power 2).
- **Founding a LOTR colony**: pledge on the Factions screen once at the pledge rank; the Colony Charter (paper, ink,
  gold) founds the colony; the Town Hall is a room with 12 floor blocks and a crafting or faction table, registered
  with a plaque; every building's counted blocks have recipes.
- **Pledging**: every faction but Hostile, Ruffians, Unaligned, Utumno and the Dark Huorns has a pledge rank.
- **Harness**: every recipe uses vanilla items, and LOTR's horses, ponies, elk, camels, wargs and the rest are mapped
  as draught animals.

## Suggested order

1. Cheap, unblocking data fixes: a Town Hall recipe (1), zinc in Middle-earth (2), requirements for the two
   command-only milestones (4), granting the three colony upgrades (10), trimming impossible quests (9), faster early
   immigration (12).
2. One trigger in code: start the Great Goblin's fight by itself (5).
3. Spawning work: captains, Gandalf, the market traders and the missing creatures (6, 7, 8 and the creature list).
4. Rifts (3), then the horns (11).
5. A decision from Aaron on the two colony mods (13) and on how players reach the Overworld (16).
