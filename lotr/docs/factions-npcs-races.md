# Factions, NPCs and player races

_Part of the LOTR port's notes, moved here from `lotr/CLAUDE.md` on 2026-11-27 (its index says which file covers what). Add new notes here, not there._

## Factions and realms (phase 4)
- Great powers are data: `data/<ns>/faction/*.json` (`FactionDef`, reloads), generated from LOTR by
  `converter/factions.py`; names and ranks are lang keys `faction.<ns>.<id>[.rank.<rank>]`.
- `Factions` merges them with realms (`Realms` SavedData, ids `lotr_port:realm/<n>`); a realm without its own
  relations uses its culture's. Relations: `Diplomacy` SavedData overrides the data defaults; vassals live there too.
  Every change goes into the history log.
- Kills: `FactionKills` reads the `lotr_port:faction` entity attachment; LOTR's rules, see "Alignment by LOTR's
  rules" below. Pledging (`Pledges`) needs the pledge rank and makes the player's realm a vassal.
- Conditions `lotr_port:alignment`, `lotr_port:pledged`, `lotr_port:relation`. Commands under `/lotr faction`,
  `/lotr pledge`, `/lotr realm found`. Clients get faction data only through the bar (`HudNet`) and the Factions
  screen (`FactionNet`).

## Alignment by LOTR's rules (2026-12-01; read from the 1.7.10 jar, decompiled for reference only)
- Kills (`FactionKills`, LOTRPlayerData.addAlignment): worth the NPC type's `alignment_bonus` (LOTR's per-entity
  getAlignmentBonus: soldiers 2, captains 5, a few bosses 50, townsfolk 1, Gandalf 0), else the faction's
  `kill_value`. The victim's own faction ALWAYS pays (LOTR; before this the port only charged it within reach), its
  allies and friends pay and its enemies and mortal enemies gain by `FactionInfluence.multiplier` (1 on its land or
  near its people, fading across its influence range past its land, else 0: "Influence ranges" below). Losses scale
  with standing
  (`AlignmentSettings.scalePenalty`: x alignment/50, 1..20). Civilians (`civilian` on the NPC type: not target
  seekers, units for hire, mercenaries or bosses) earn nothing with factions that don't approve of war crimes. A hired
  unit of someone else attacking you, killed while you stand above 0 with its faction, is self-defence (no change).
  `converter/npc_alignment.py` reads both values from the jar's bytecode (`npcs.py` calls it; run it alone to patch the
  generated types).
- Gains (`Alignment.earn` for rewards, `adjustGain` for kills): halved (`unpledged_bonus_factor`) at or above the pledge
  rank while not pledged; never past 0 with a mortal enemy of the pledged faction (the lock icon on the Factions screen).
  Quests use `earn`.
- Pledging (`Pledges`): needs the pledge rank, no mortal enemy above 0 (`ENEMIES`), no cooldown (`COOLDOWN`). It breaks
  by itself when the player no longer qualifies (checked on every `Alignment.set`) or on a second kill of the pledged
  faction's/allies' people within `pledge_kill_grace`. Breaking costs two ranks (no lower than half the pledge rank)
  and a cooldown of `pledge_break_cooldown` + up to `pledge_break_cooldown_extra` (by standing above the rank).
  Founding a kingdom and `/lotr pledge <player> none` use `Pledges.release` (no penalty).
- Drain (`AlignmentHud.drainNow`, LOTR's alignment drain, on by default as in LOTR): every `drain_interval` ticks each
  faction the player stands above 0 with while also above 0 with one of its mortal enemies loses `drain_amount`; a
  chat line the first time (`PlayerLotrData.seen`), the drain icon by the bar each time.
- All numbers: `data/lotr_port/alignment/settings.json` (`AlignmentSettings`, reloads).
- Saved: `PlayerLotrData` v2 adds `pledging` (broken pledge, cooldown as overworld game times, kill grace), `stats`
  (per faction: enemies killed, its people killed, trades, hires, mini-quests) and `seen`. Version 1 reads with them empty.
- Factions screen (`client/FactionsScreen`, LOTRGuiFactions; key O, the Red Book's Factions tab, or the factions
  table's "Faction pages"/row action): LOTR's `gui/factions.png`/`factions_full.png` (added to the jar list), the bar
  with ranks either side, subtitle, a little map of the faction's lands, war-crimes icon, pages front / ranks / allies /
  enemies, the pledge seal (alignment.png row 180) with LOTR's pledge, enemies and cooldown pages, the region's faction
  strip and the region button (Red Book art). The page's faction becomes the watched one. Data: `FactionNet.View` from
  `FactionScreens.view`, refreshed every 2 s while open. Rank names: `HudNet.Rank` carries the lang key, the client
  picks short / full (`.f`) and feminine (`_fm`, client config `hud.feminineRanks`) forms.
- Pop-ups (`client/AlignmentPopups`, LOTRRenderAlignmentBonus): one faction per pop-up, picked on the server by LOTR's
  rules (`AlignmentHud.pick`: the watched faction if it changed, else the victim's on a loss from 0 or above, else
  the best-standing gain...), the ring and gold bordered "+2.0", the NPC type or "Mini-quest" under it, half size with
  "(Rohan...)" for an unwatched faction, through walls, 80 ticks + up to 220 for big changes.
- Influence ranges (Aaron's ask 2026-12-01: "how far they can be influenced around the edge of their borders"):
  a faction's land is what it holds on the border map (`Borders.owner`: the original map, colony claims, conquest);
  one holding none there (Gundabad, the Goblins) counts LOTR's control zones instead. Its word reaches past the edge
  by its `influence_range` (faction data, map pixels of 128 blocks; `converter/factions.py` `INFLUENCE_RANGE`, run
  `python3 converter/factions.py` to write it into the generated factions): Hobbits 8, Fangorn and Dark Huorns 5,
  Bree 15, Lothlórien and the Taurethrim 20, Gondor 60, Mordor 80, the Rangers 150, most others 30-60; Goblins 20
  (hand-made). Kingdoms use `influence.kingdom_range` (30), a faction without one `influence.default_range` (50,
  LOTR's). A kill counts in full on the land and fades to nothing at the range (`influence.fade`; false = full to the
  range). `FactionInfluence.around` scans the border map once per map pixel within the widest range (150: ~70k
  lookups), cached per pixel until the borders, the original map or the ranges change. Pure maths in
  `InfluenceMath` (JUnit `InfluenceMathTest`). The Factions screen shows each faction's reach in blocks under its map.
- GameTests: `AlignmentTests`, `StoryTests.alignmentPopupShowsTheFactionLotrWould`.
- Checked in game 2026-12-01 (dev client on a flat world with LOTR's jar in `run/mods`, script
  `devscripts/alignment_shots.txt`): bar, pop-up, every Factions page and the pledge flow draw from LOTR's art.
  Pitfall: the pop-up's bordered text flushes its black border before drawing the gold (`text_see_through` sorts its
  quads on upload, so in one batch the border landed on top of the text).

## NPCs (phase 6)
- One entity, `lotr_port:npc` (`npc/LotrNpc`), plays every NPC type from data: `data/<ns>/npc/<type>.json`
  (`NpcType`: faction, skins + `skin_height` 32/64, scale, health, speed, attack, gear, name bank, pools,
  `trade_alignment`). Pools: `npc_trades/` (`buy` = what the trader sells, `sell` = what it buys; coins), `npc_units/`
  (captains), names `npc_names/`. All generated by `converter/npcs.py`; everything reloads with /reload.
- Clients get only what they draw (synced type id, skin, 64x64 flag); size comes from the `generic.scale` attribute.
  Renderer `client/NpcRenderer` (classic humanoid mesh, two layer sizes); client code only in `client/`.
- Trading is LOTR's own screens (2026-11-17, `npc/Traders`): right-click shows Talk / Trade / Exchange Coins
  (`client/TraderInteractScreen`); `TraderMenu` (`client/TradeScreen`, LOTR's trade.png: Buy row = click to pay and take,
  Sell row prices, Sell offers + coin button) and `CoinExchangeMenu` (`client/CoinExchangeScreen`). Deals from
  `NpcTrading` (max 9 per row, uses in memory only, not saved). Hiring:
  right-click a captain (sneak if it also trades) opens its hire screen (view `lotr_port:hire`, `Hiring.HireView`; no
  chat links anywhere, Aaron 2026-11-17);
  `Hiring.hire` checks alignment, pledge and coins. Hired units: sneak + right-click switches follow/guard; they defend
  the owner. `People` (SavedData) keeps a record only for hired units (history: `npc_hired`, `npc_died`).
- Speech: `speech/<bank>/<mood>.json` (`{"lines": [...]}`, `#` = player name, `@` = place, avoided), from LOTR's speech
  banks; the type's `speech` names the bank. Right-click (not trade/hire) says a line above the head (synced `SPEECH`,
  drawn by `NpcRenderer`): `hired` for the owner, `hostile` below 0 alignment, else `friendly`, then `neutral`.
  Model + speech share the `NpcType.Persona` codec (a codec group holds at most 16 fields).
- Creature NPCs (2026-11-06): a type whose `model` is an id (`lotr_port:warg`) is drawn on one of LOTR's creature
  models, `assets/<ns>/npc_model/<id>.json`, which `converter/entity_models.py` builds by replaying the LOTRModel*
  constructor. It's drawn with `client/CreatureModel` and `CreatureRenderer` at `render_scale`, animated by LOTR's
  own setRotationAngles: `converter/model_anim.py` runs it symbolically into expressions (branches merged as
  if-then-else, shared subtrees in `defs`), which `client/CreatureAnim` compiles and runs each frame. Entity state
  LOTR read (tail droop, troll kind, hurt time) is answered in `CreatureAnim.entity`; behaviour state not ported
  yet (rock throwing, sniffing, Gollum sitting...) reads 0. Its hitbox is `width` x `height` (synced; `LotrNpc.getDefaultDimensions`). Huorns are trees of
  real blocks with a face (`client/HuornRenderer`). Skins LOTR picked in code (warg colours per kind, ents,
  spiders, char/) come from `npcs.py CODE_SKINS` and `warg_type`.
- Not yet: female NPCs, LOTR's trader outfits. `/lotr npc spawn|types|people` for testing.
- Big creatures on procedural rigs (2026-11-16: IK legs on the real ground, body tilt, hitbox parts; spiders first):
  **read `api/docs/rigs.md`** before touching `rig/`, `RiggedNpc` or `data/<ns>/rig/`.

## Player races
- **Moved to the shared API on 2026-12-22: read `api/docs/races.md`.** There: `race/Races`, `Race`, `RaceTunes`, the drawing
  (`client/race/RaceRenderer`, `RaceSkins`, `RaceSkinRemap`) and the crouch and hunger mixins. Here: `player/LotrRaces`
  (picker, admin screen, `/lotr_race`, factions, alignment, home, settlers), `player/RaceClimate`, and the bodies
  (`client/NpcModels`, registered in `LotrClient.layers`). Below, `race_skin/` is `ringbearer/race_skin/`.
- Races are `data/<ns>/ringbearer/races/<id>.json` (`Race`: scale, attributes, `model` = an `NpcModels` body,
  `skin`, `own_skin`, `hunger`, `max_height`, `female_skin`, `temperature`...), picked on first entering Middle-earth; admins tune them (`RaceTunes`). `RaceRenderer`
  draws race players on the LOTR body. With `own_skin` (default true; every race since 2026-11-26) the player's own
  skin is converted to that body by `RaceSkins` (read back from the GPU, cached per skin and body) using
  `RaceSkinRemap` (pure Java, unit tested): trouser/jacket/sleeve layers flattened, hair from the hat (hangs
  down the sides and back), hobbit feet from the leg bottom, elf ears from the head side, goblin ears and nose in the
  face's colour (see Goblins). Per-body rules:
  `assets/<ns>/ringbearer/race_skin/<body>.json` (`hair_rows`, `feet`, `goblin`, `hang`, `ear_y`, `ears`, `orcish`). The race `skin` is the fallback (skin not
  loaded, not 64x64), so it must be in the body's 64x64 layout.
- Orcs and Uruks (2026-11-26, Aaron: a skin converter that still makes a player look orcish): bodies `orc` (a stoop,
  arms a little long, legs a little short) and `uruk` (broad, thick-limbed, upright) are `client/ShapedModel` shapes
  with pointed ears swept back (the elves' box at (0, 0)). Their `race_skin` `orcish` block: every pixel coloured like
  the face (chromaticity within `tolerance`, half to 1.7 times as bright) takes the `skin` tone [h, s, v] at its own
  relative brightness, so shading, mouth and features stay; clothes and hair get `grime`; eye whites (nearly
  colourless and brighter than the face) glow in `eyes` with the iris beside them turned to a dark pupil; lower
  `tusks` at the mouth corners; `scars`; Uruks carry the White Hand (`hand`). Orcs: LOTR's grey-green, red eyes.
  Uruks: dark brown, amber eyes, the hand. Pixels are ABGR (NativeImage's order). Fallback skins: LOTR's orc and Uruk
  skins padded to 64x64 by `converter/orc_player_skins.py` (`textures/entity/orc/player/`). `converter/body_preview.py`
  draws any of these bodies; JUnit `RaceSkinRemapTest`, GameTest `RaceTests.ownSkinIsSyncedPerRace`.
  Armour: feet hide under boots and ears under helmets (`NpcModels.fitArmor`, NPCs too). API client config
  `race.ownSkins` turns the conversion off.
- Race tweaks (2026-12-01):
  - Spawn: choosing a first race no longer sends the player to the race's `spawn` waypoint or sets their respawn
    there (they keep the starting alignment). The code stays in `LotrRaces.start`, behind COMMON config
    `race.spawnAtHome` (default false).
  - Height: `max_height` (blocks) caps the standing hitbox; elves (scale 1.05, 1.89 blocks) have 1.8, a Man's, so
    they fit under every two-block ceiling a Man does (carpet, paths, snow layers); their eyes stay at the elf
    height (`RaceCrouchMixin`, synced in the `RaceLook` payload). `RaceRenderer` now draws race players at
    vanilla's 15/16 player size: they were drawn at a mob's full size, 1/16 taller than their hitbox, so an elf's
    head went through a ceiling two blocks up.
  - Uruk and orc reskin on any skin (`RaceSkinRemap.orcish`): the skin tone is the face's commonest colour family
    (the eye rows weigh most, skin-like colours more), so a beard, fringe, mask or helmet doesn't set it; skin then
    grows three pixels into neighbours of a drifting hue (hue-shifted shading) on the head and arms; the torso and
    legs need a tighter match (0.03) because tan and brown cloth sits close to skin; eye whites are found on very
    pale faces too, and a face without them gets glowing eyes on its most contrasting mirrored pair (else Steve's
    irises). Slim (Alex) skins get 4-wide arms (middle column doubled) on every race body, and HD skins (128, 256...)
    are sampled to 64. Checked against LOTR's own NPC skins put into player layout (Gondor, Dale, Harad, Rhun, Bree,
    hobbits, elves, a scarf-masked one, one without eye whites, a slim one).
  - Dwarf beards: `race_skin/dwarf.json` `beard` (`mask`: 12 rows of 32 over the hair box's sides, `colour`,
    `female`) paints a beard round the jaw and below the chin in the player's hair colour (hat top, else head top,
    else the face's top row, whichever isn't skin-coloured; else `colour`), as LOTR's dwarf skins have one. Women
    have none (`female: false`; set true for Tolkien's bearded dwarf-women).
  - Gender: the picker's race page (click a race) has Man and Woman; saved as attachment `race_female` (kept on
    death), synced in `RaceLook`, set by ops with `/lotr_race gender <player> male|female` or on the admin player
    page. Women show LOTR's chest box (6 x 3 x 2 at (24, 0), a child of the body on every race body, hidden under a
    chestplate: `NpcModels.fitArmor(model, entity, female)`), its texture taken from the shirt when converting their
    own skin, and fall back to the race's `female_skin` (LOTR's `*_female/0.png` for Men, hobbits, dwarves, elves,
    listed in `lotr_port_legacy_extra.tsv`; orcs, Uruks and goblins have none and use `skin`). NPCs stay male.
  - Race variables: `hunger` is now set per race (hobbits 1.25, orcs 1.15, Uruks 1.1, dwarves 0.9, elves 0.75), and
    `temperature` (`race/Climate`: `comfort_min`, `comfort_max`, `insulation`, `heat_tolerance`, `exhaustion`,
    `frost_from`, `weakness_from`, degrees C) is felt in Middle-earth by `player/RaceClimate`: once a second the
    weather's air temperature (the biome's, 20 x base - 2, when not simulated), towards 15 C under a roof
    (`race.shelter`), plus the nearest lit block in `lotr_port:warms_players` (`race.fireWarmth` fading over
    `race.fireRadius`), less `race.wetChill` when wet; leather (`minecraft:freeze_immune_wearables`) adds
    `race.leatherInsulation` a piece. Past the comfortable range: extra exhaustion, then frost (vanilla's frozen
    look and slowness, held under the freezing-damage mark; none in leather) or Weakness; a hotbar line when the
    feeling changes. `race.temperature` turns it off (packs with Cold Sweat or similar). The admin screen's race
    page tunes comfortable from/to, insulation and heat tolerance (`RaceTunes.Tune.climate`, empty = the file's).
    Only while body temperature (`survival.temperature`, docs/temperature.md) is off: that system counts races itself
    (`insulation.json` `races`), rooms, caves and the danger zones. Both at once froze a hobbit in the Shire on
    spawning (issue #164, 2026-12-02).
  - Tests: JUnit `RaceSkinRemapTest` (slim arms, beards, chest, masked and eye-white-less faces, beige clothes),
    GameTests `RaceTests.elvesFitUnderTwoBlocks`, `womenGetTheFemaleSkin`, `racesCarryTheirClimate`.

## Pop-ups, spawn damping, unit gear, respawning, day length (2026-11-27)
- Alignment pop-ups (#60): a kill (`FactionKills.killed`) or a finished quest sends `HudNet.AlignmentBonus` through
  `AlignmentHud.popup`; `client/AlignmentPopups` draws the source's name and "+5 Gondor" per faction in its colour,
  rising a block and fading over LOTR's 80 ticks.
- Spawn damping (#20): `NpcSpawner.dampedCap` is LOTR's rule (each player past the first near you cuts the cap by the
  damping, by at most 0.5 + damping / 2, never below 1). Config `npc.spawnDamping` and `npc.animalSpawnDamping`
  (0 = off, LOTR's default); `/lotr spawndamping [npcs|animals <0..1>]` shows and sets them.
- Hired unit gear (#61): the unit screen's Inventory button opens `unit/UnitInventoryMenu` (within 8 blocks, owner
  only): armour and both hands, edited on the unit itself; what you give it always drops if it dies. No bomb slot:
  the port has no orc bombs yet.
- Respawning (`player/LotrRespawn`, config `respawn.*`): after a death in Middle-earth, your bed if within 5000 blocks
  of where you died, else Middle-earth's spawn (API `Worlds.spawn`) if within 2000, else 500 to 1500 blocks from where you died.
- Day length (#21): `progress/MiddleEarthTime`, config `time.dayLength` (48000, LOTR's) via NeoForge's
  `setDayTimePerTick`, only when Middle-earth is the start world (every dimension shares one clock, which runs on the
  start world's days).
  `/lotr time [set <ticks>]`. The calendar counts clock days, so it follows.
- GameTests: `StoryTests`.
