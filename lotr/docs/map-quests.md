# Map, waypoints and mini-quests

_Part of the LOTR port's notes, moved here from `lotr/CLAUDE.md` on 2026-11-27 (its index says which file covers what). Add new notes here, not there._

## Map, waypoints and mini-quests (phase 8)
- Waypoints: `data/<ns>/waypoint/<id>.json` (x, z, map pixel, region, faction, hidden); 274 from LOTR. Entering a biome
  tagged `waypoint_region/<r>` unlocks region r (`travel/FastTravel`, player attachment `travel`). Travel needs the
  region, alignment >= 0 with the waypoint's faction, no mob attacking you, and the wait over
  (`fast_travel/settings.json`: 180-1800 s by distance). `/lotr_travel`, `/lotr_waypoints`; admin
  `/lotr waypoint unlock|ready|info`.
- Map screen (rebuilt 2026-11-04 to match LOTR's `LOTRGuiMap`): key M opens it (`client/MapScreen`); since 2026-12-04 M is the shared API's map key (`ringbearer_api` `client/MapKey`), which opens the map of where the player is: this one in Middle-earth and wherever no other world's map fits (`shared/SharedApiHooks` registers it as a `MapProvider`), Roshar's on Roshar. Fullscreen by
  default, widget for a framed window (30 px border); zoom powers -3..4 eased over 6 ticks; drag or WASD/arrows to
  pan; LOTR's 105 map labels (`assets/lotr_port/map/labels.json`, read by `converter/classfile.py` from the constants
  in LOTR's label class, lang `map_label.lotr_port.<id>` or the biome name) fading over their zoom range; widgets for
  waypoints, labels, zoom, fullscreen and sepia (icons from LOTR's map sheet). Hovering shows the biome and block
  x, z; an operator or creative player in Middle-earth presses Map Teleport (T, `MapNet.Teleport`, checked again on
  the server) to go there. Click a waypoint to select it, Fast Travel (F) travels; tooltips give distance and why
  travel is blocked. Drawn like LOTR 1.7.10's (2026-11-14, from the decompiled LOTRGuiMap): the full map image with
  nearest filtering at every zoom (`client/MapTextures`, plain and sepia), red-to-black frame, 1 px road dots every
  400 blocks / zoom, 4 px waypoint dots placed from their block x/z (the data's `map_x` is the pixel corner, half a
  pixel off the roads), names above them from zoom -1, LOTR's dark red-edged waypoint box. Zoom is eased by the clock
  (`System.nanoTime`) and panning lerps with `DeltaTracker.getGameTimeDeltaPartialTick`: in 1.21 a screen's render
  gets the frame delta, not the partial tick, which made both jitter. Waypoint reach shrinks from 5 px to 2 px zoomed
  out; a click selects the dot hovered in the last frame. The parchment overlay is one stretch over the window at 20% (as LOTR), the sea beyond the edge the map's ocean
  colour. Packets in `net/MapNet` (the client handler is set in client setup, so common code never names the screen).
- Mini-quests: `quest_pool/<group>.json` (collect / kill_faction / kill_npc, min-max, weight, reward factor; coins
  and alignment per target), named by an NPC type's `quests`. Right-click a giver (not traders/captains) to get LOTR's
  offer page (`client/QuestOfferScreen`, `QuestNet.Offer`; the roll waits server-side in `Quests.PENDING` until
  Accept/Decline). Right-click again: progress or thanks above its head. Using the Red Book (item kind `red_book`)
  opens `client/RedBookScreen` (list, details, abandon) with a tab strip above it: Quests, then Factions, Titles, Achievements and Groups, which are the UI-core view `progress/RedBookViews` (`lotr_port:red_book_tabs`; Titles can wear one, every page has a Quests button; Groups lists your colonies, LOTR's fellowships). GameTest `redBookOpensEachTab`. Textures: LOTR's `gui/quest/*` copied by `quests.py`.
  Player attachment `quests` (`quest/QuestLog`); history `quest_completed`. `/lotr_quests [abandon <n>]`.
  LOTR's per-quest lines (`speech/miniquest/<group>/<quest>_start|progress|complete`) need the exporter to record each
  quest's speech key first.
- The Grey Wanderer's welcome quest (2026-12-18, LOTRGreyWandererTracker + LOTRMiniQuestWelcome; `quest/GreyWanderer`,
  player attachment `welcome_quest` = `quest/WelcomeQuest`). He comes to each player `first_delay_ticks` (100) after
  their first spawn, 4 to 16 blocks away on open ground, and while the quest isn't done he comes again `return_ticks`
  (12000, 10 min) after he was last seen; only in `dimensions` (Middle-earth; empty = any). Tuning:
  `data/lotr_port/grey_wanderer/settings.json`. Right-clicking him (`GandalfBehaviour.interact`) walks through LOTR's
  `speech/char/gandalf/quest` lines (numbered from 1 as `getSpeechAtLine`): offer, then the Red Book (`book_gifts`),
  wait until the book is opened (`QuestNet.sendBook` with open), the book/map/peoples/alignment/faction-guide lines,
  three small pouches (`pouch_gifts`), farewell = done and achievement `doGreyQuest`. The quest shows last in the
  Red Book's list while open. Not ported: Legacy's steps that waited for the map key and the alignment-cycle keys
  (they are talks here), and his arrival not counting as a quest offer page. GameTests `GreyWandererTests`.
- Offers (2026-11-04, LOTR's `LOTREntityQuestInfo`): a giver offers a quest only now and then. Each tick a giver not
  offering starts with chance 1 in the pool's `offer_chance` (20000, about once in 17 min; LOTR's renegades and
  shieldmaidens 4000) and the offer lasts `offer_ticks` (24000, a day). Traders, captains and hired units never offer.
  The synced `QUEST_OFFER` colour (faction colour, -1 = none) draws LOTR's quest mark (`textures/gui/quest/
  quest_offer.png`) above the head within 16 blocks (`NpcRenderer.renderQuestMark`). Right-clicking an unmarked giver
  just talks; taking the quest ends the offer (`Quests.accept`). `/lotr npc offer [radius]` starts offers for testing.
  Not yet: hiding the mark from players below the alignment (clients don't have faction data yet).
- Companions (2026-11-19, `travel/Companions`): fast travel and the map's teleport take the mount you ride (you stay
  on), animals on your lead, tamed pets not sitting and your hired units on follow (within 24 blocks).
- Not yet: bounty, retrieve and pickpocket quests, LOTR's quest speech (fellowships and titles:
  below).

## Title screen map (2026-11-27, issue #68)
- LOTR's main menu backdrop: the map, drawn like the map screen (crisp pixels, LOTR's parchment overlay at 20%),
  drifts from the Shire to random places on land, steering in slow curves (`client/MenuBackdrop`, in place of the
  panorama through `mixin/TitleScreenMixin`). Start point: `assets/lotr_port/menu_map.json` (map pixels). Client
  config `menu.backdrop` (MAP or PANORAMA, the Shire panorama), `menu.mapZoom`, `menu.mapSpeed`. Without the LOTR jar
  there is no map, so the panorama shows. Checked in the dev client: starts over the Shire and moves.

## LOTR's menu, shields, capes, fellowships and titles (2026-12-01)
- **Menu** (`client/LotrMenuScreen`, key `key.lotr_port.menu`, L): LOTR's in-game menu with its icons
  (`menu_icons.png`): Achievements, Map, Factions (Red Book tab), Fellowships, Titles, Shields, Options (the mod's
  config screen); LOTR's "?" stays greyed out. A Capes button sits under the icons. L shares vanilla's advancements
  key: when vanilla opens advancements on it, the menu replaces them. Each screen has LOTR's Menu arrow back.
- **Shields** (`progress/Cosmetics`, `ShieldMenu`, `ShieldNet`, `client/ShieldScreen`): LOTR's shields by kind;
  wear one on your back (`client/ShieldLayer`, also on race players) or stamp it on a real vanilla shield in the
  screen's slot (component `lotr_port:shield_design`, drawn by `mixin/ShieldItemMixin`, `client/ShieldDesigns`).
  Rules: alignment shields need their faction at 1000 (from `shields.json`); `data/lotr_port/shield_unlock/*.json`
  (reloadable) gives the achievement ones (25/50/100/200 achievements, single achievements for alcoholic, troll
  chieftain, mallorn ent); a shield with no rule is for operators (LOTR's exclusive ones). `/lotr_shield` opens it.
- **Capes**: LOTR only put capes on NPCs; here players wear them. LOTR's cape textures use vanilla's cape layout, so
  a worn cape replaces the player's cape (`mixin/PlayerCapeMixin`; race players get the API's `client/race/CapeLayer`). Rules:
  `data/lotr_port/cape_unlock/*.json` (faction + alignment: soldiers' capes 500, captains' 1000, champion 1500,
  traders' 250; Gandalf's two operator only; `galadhrimSmith` hidden, LOTR has no texture for it). Cape textures
  are mapped by our ids in `lotr_port_legacy_extra.tsv`. `client/CapeScreen`, `/lotr_cape`.
- **Fellowships** (`social/Fellowships`, `FellowshipNet`, `client/FellowshipScreen`): built on `Social` groups
  (data version 2 adds icon and LOTR's three switches, all on by default). LOTR's rules: leader, guides, members;
  you may lead 1 + achievements / 20; guides invite, remove members, set the icon, switch PvP and hired-unit
  friendly fire; only the leader disbands, renames, hands over, makes guides and hides the map. Members can't hurt
  each other or each other's hired units (unless the unit attacks them). `/fmsg <fellowship> <message>`. Tuning:
  `data/lotr_port/fellowship/settings.json`.
- **Titles** (`progress/TitleNet`, `client/LotrTitlesScreen`): LOTR's list with how each is earned, and its colour
  picker; the colour is kept in attachment `title_color`.
- Text: LOTR's own strings (`lotr.gui.fellowships.*`, `lotr.gui.shields.*`, `lotr.titles.unlock.*`...) come from its
  jar's lang files (`client/LegacyLang`); only our additions are in our lang file.
- GameTests: `CosmeticsTests` (shield, cape and title rules, stamping, fellowship permissions and PvP). The screens
  were not opened in a client when written.

## Custom waypoints (2026-12-01)
- LOTR's player-made waypoints (`travel/CustomWaypoints`, `CustomWaypoint`): made where you stand, named, renamed,
  deleted, shared with fellowships you are in. Kept in world saved data `lotr_port_custom_waypoints` (owner's
  waypoints with the next id, and per viewer which shared ones are unlocked and hidden), not on the player, so a
  shared waypoint is there while its owner is offline (LOTR copied it into every member's data). Fellowships the
  owner has left are skipped wherever sharing is read, so leaving or disbanding needs no clean-up.
- Rules as LOTR's, tuning in `data/lotr_port/custom_waypoint/settings.json` (reloadable): `base` 5 plus one per
  `achievements_per_extra` 5 achievements (LOTR's check let you make one over the limit; ours stops at it);
  Middle-earth only; `min_y` (LOTR's config, default no limit); `max_name_length` 32; not on land claimed by
  someone else (claims' `build` permission, LOTR's banner protection); operators may make them when `enabled` is
  off. A waypoint shared with you is locked until you come within `unlock_range` 1000 blocks of it (checked each
  second, a chat line when it opens).
- Travel: the usual wait and enemy checks (`FastTravel.busy`, `FastTravel.arrive`, so the cooldown and the history
  entry are the same), landing on the saved block if safe, else the nearest safe spot in the column (LOTR's
  `getYCoord`). LOTR's per-waypoint use counts (each trip shortened the next wait) are not kept: the port's wait
  depends only on distance. Map ids are `lotr_port_custom:<owner uuid>/<id>`; `MapNet.Travel` routes them.
  LOTR's log file (config "Custom Waypoint logging") is history entries `lotr_port:custom_waypoint` instead.
- Map: `MapNet.MapData.custom` (count, limit, why you can't make one here, your fellowships, the waypoints);
  `MapNet.CustomAction` (create, delete, rename, share, unshare, hide, unhide), answered with fresh map data that
  refreshes the open screen in place. LOTR's widgets at LOTR's places: create (greyed when you can't), and for a
  selected own waypoint delete, rename, share; for a shared one hide/unhide; toggles for custom waypoints and for
  hidden shared ones. Each opens LOTR's overlay box (LOTR's text from its jar); sharing lists your fellowships as
  buttons (LOTR typed the fellowship's name instead). Icons from LOTR's map sheet rows: standard waypoints brown
  (row 200, which the map now uses; it had used the custom and shared rows), own custom grey/white (204), shared
  yellow (208); an open waypoint that is blocked just now keeps the unlocked icon, as in LOTR. The selected
  waypoint's lines say which fellowships it is shared with (and by whom).
- GameTests: `CustomWaypointTests` (settings, ids, make/rename/limit/travel/delete, sharing and unlocking near it,
  hiding, leaving the fellowship). Making one needs Middle-earth, so where the test level isn't, those tests check
  only the refusal. Not run or opened in a client when written (the sandbox couldn't reach the Maven repos).
