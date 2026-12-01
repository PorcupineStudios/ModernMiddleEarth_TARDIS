# LOTR tables from the reflection dump

_Part of the LOTR port's notes, moved here from `lotr/CLAUDE.md` on 2026-11-27 (its index says which file covers what). Add new notes here, not there._

## LOTR tables from the reflection dump (2026-11-06)
- The exporter's `ReflectionDump` writes `export/extra.json.gz` (static fields of LOTR's tables, every drink item,
  every biome's fields incl. music, achievement, invasions, animal lists, villages); `converter/extra.py` turns it
  into: modifiers as data enchantments (+ enchantable tags for all LOTR gear), achievements as advancements
  (`progress/Achievements.grant` by LOTR name), titles (`/lotr_title`), shields and capes (`/lotr_shield`,
  `/lotr_cape`; not drawn yet), drinks (`content/LotrDrinkItem`, components `drink_strength` and `vessel`),
  calendar (`/lotr_date`), music regions (biome music events a pack fills), invasions (`npc/InvasionSpawner`),
  animals (creature NPCs + `npc_animals/`, `AnimalBehaviour`).
- Recipes: unsmeltery computed from crafting recipes, hobbit oven and kebab stand from furnace foods. Lore books
  (`converter/lore.py`) go into structure chests. Quests: pickpocket kind, LOTR's per-quest lines
  (`speech/miniquest/...`). Mounted units ride (`Hiring.mount`).
- What is still missing: `lotr/docs/missing-features.md` ("Still open").
- Faction influence (2026-11-07, `faction/FactionInfluence`; on the border map since 2026-12-01, see
  `factions-npcs-races.md` "Influence ranges"): a kill changes alignment only with factions whose influence reaches
  the player: on its land (Middle-earth only), out in its `influence_range` past it, or within `npc_radius` (24,
  LOTR's) of one of its NPCs in any dimension (`data/lotr_port/alignment/settings.json`). The bar draws LOTR's icons
  either side (`gui/alignment.png`, 14x14, faction-tinted layer then gold frame): arrows (v 74/60) on its land,
  circles (v 102/88) near its people, else arrows faded by the range's strength (1 at the land's edge, 0 at the
  range). Shows outside Middle-earth while a faction NPC is near. Payload
  `HudNet.AlignmentBar.flags` (bits 4-11 the fade). Up/down cycles regions (west, east, south, realms), left/right
  factions in it; factions with fixed alignment, not playable or region `none` (Utumno, Hostile...) are hidden.
- The bar's drawing is `client/AlignmentBarArt` (2026-12-01), shared with the Factions screen as LOTR shared
  renderAlignmentBar; the alignment drain shows LOTR's drain icon (alignment.png v 128) with "-n" left of the bar for
  200 ticks. Kills out in a faction's range count in part (`FactionInfluence.multiplier`), matching the faded arrows.
