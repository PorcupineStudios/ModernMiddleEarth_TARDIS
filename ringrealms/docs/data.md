# Ring Realms data

Every file is `data/<namespace>/ringrealms/<kind>/<id>.json` and reloads with `/reload`. Another mod or a datapack
adds races, needs and the rest by adding files; it overrides one by using the same id. Ids below are
`<namespace>:<id>`.

| Kind | Fields (defaults in brackets) |
|---|---|
| `race` | `name`, `weight` [1], `skins`, `scale` [1], `adult_age` [18], `lifespan` [80, 0 = never], `food_per_day` [4], `need_rates` (need -> factor), `stats` (stat -> `{min, max}`), `passions` (skill -> chance), `barred_jobs`, `job_factors` (job id -> factor), `morality` [0], `corruption_resistance` [0.5], `nocturnal`, `names`, `schedule`, `min_temperature` [0], `max_temperature` [1.2] |
| `subrace` | `race`, `name`, `weight` [1, 0 = never rolled], `skill_bonus` (skill -> levels), `names`, `home_faction`, `skins` |
| `need` | `name`, `decay_per_day` [50], `start` [80], `thoughts` (`{max, min?, thought}`), `races` (empty = all). The need's id path is its key: `food`, `rest`, `recreation`, `social`, `beauty`, `comfort`, `safety`, `temperature` have built-in supplies; others use `ColonySim.needSource` |
| `thought` | `name`, `mood`, `days` [0 = while its cause holds], `stack` [1], `stack_factor` [0.5] |
| `job` | `name`, `skill`, `stat`, `place` (`site:<type>`, `room:<type>` or `colony`), `work` (`farm`, `chop`, `cook`, `build`, `haul`, `tend`, `research` (points a day per worker), `operate` (mans a machine post), `repair` (oilings a day); any other value runs the recipes), `per_worker` (cells for sites, batches a day for rooms), `recipes` (`{consumes, produces, keep?}`), `priority` [50, lower fills first], `default_quota` [-1 = as many as places allow], `free_only` [false: slaves may not take it], `animation` (the body's work animation, `ns:name` from `assets/<ns>/colonist_animations/`), `tool` (item id the body holds at work; only shown), `station` (block or `#tag` in its room or site the body stands beside and faces: an anvil, a loom, `minecraft:water` for fishers). `heal`: an infirmary's healers give `per_worker` health a day (times their speed), shared among the hurt, worst first. Work types with no output of their own: `guard` (`per_worker` colonists a guard keeps watch over), `judge` (judges court cases), `handle` (`per_worker` slaves a handler watches) |
| `room` | `name`, `kind` (`home`, `work`, `common`, `cell`: one prisoner a bed), `category` (its tab on the plaque screen) [`ringrealms:work`], `description`, `icon` (item), `min_floor` [4], `min_beds` [0], `max_beds` [-1 = any], `requires` (`{block: id or #tag, count}`), `rank` (order in its tab, higher first; homes: colonists move to the highest they may use), `leisure`, `thought` (held by those who live or work there), `policies` (one must be on to choose it or keep it in use), `min_level` [1], `residents` (homes: `any`, `free`, `slave`; slaves go to slave-only homes first), `optional` (`{name, block: id or #tag, count, quality}`: features it needn't have, each adding its quality when present) |
| `site` | `name`, `category`, `description`, `icon`, `policies`, `min_level` (as for rooms), `min_area` [9], `max_area` [1024], `requires`, `rank`, `cycle_days` [1], `yields` (`{item, per_cell}`), `crop_from_cells` (yield from the crop growing in it), `yield_perk` [`farm_yield`: the modifier its yields are multiplied by; shipped sites use `quarry_yield`, `fish_yield`, `herd_yield`], `dig` (a quarry: its ground is dug for real instead of `yields`: `max_depth` [24] layers, `blocks_per_day` [48] a worker digs when unwatched, times `yield_perk`, `max_per_step` [256] owed blocks dug at once; its job's `work` is `dig`). Farms and forestries (jobs whose `work` is `farm` or `chop`) are worked for real too, seen or not: `cycle_days` is how long a crop takes to ripen or a sapling to grow when nobody watches (times `yield_perk`), and their `yields` and `crop_from_cells` are unused. `herd` (a pasture: its real animals are worked, no `yields`: `keep` [4] adults of each kind the butchers leave, `breed_up_to` [12] herders breed a kind on its food from the stores while it has fewer, `tend_per_day` [24] shearings, gatherings and breedings and `slaughter_per_day` [6] slaughters a worker does when unwatched, times `yield_perk`; `collect`: `{entity, takes, gives, every_days [1]}`, such as milk from a cow with a bucket; its jobs' `work` is `herd` or `butcher`). `fish` (a fishery: each catch is a roll of `loot_table` [`minecraft:gameplay/fishing`; no treasure, which needs a real hook] at one of its water blocks: `catches_per_day` [12] unwatched, `bite_chance` [0.25] for each cast of a body, `min_water` [9] water blocks it must hold; job `work` `fish`). `hive` (an apiary: only hives the bees have filled to honey level 5 are taken from, and start again: `gives` [`{"minecraft:honeycomb": 3}`], `harvests_per_day` [24] unwatched; job `work` `hive`) |
| `building_category` | `name`, `order` (tabs from the lowest), `icon` (item): the tabs of the plaque screen |
| `room_quality` | `ringrealms:default` only: `per_floor`, `size_max`, `per_decoration` (blocks in `#ringrealms:quality`), `decoration_max`, `levels` (`{name, from}`: the bands of the plaque screen's quality bar). A room's quality is size + decorations + its optional features, at most 100 |
| `crop` | `block`, `yields` (unused now: a reaped crop gives its own drops), `seed` (what is sown again), `regions` (lands it may be sown in; empty: anywhere) |
| `region` | a land: `name`, `biomes` (ids or `#tags`; a colony is in the land whose biomes include the one at its Town Hall), `goods` (priced `home_factor` [0.6] at home, `away_factor` [1.8] elsewhere), `recipes` (job id -> extra recipes its workers run only in this land), `fishing_loot` (a loot table fisheries here roll instead of their own). The LOTR port ships 33 Middle-earth lands |
| `level` | `level`, `name`, `population`, `rooms` (room type -> count), `complexity` (policy cap), `points` |
| `policy` | `name`, `description`, `category`, `complexity` [1], `points` [0, positive gives, negative costs], `min_level` [1], `group` (one per group), `modifiers` (`work_speed`, `food_use`, `rest_decay`, `recreation`, `social`, `safety`, `immigration`, `skill_gain`, `beauty`, `farm_yield`, `research_speed`, `cohesion` (quarrels), `crime`, `acclimation`), `thought`, `moral` (-1..1: how much good or evil colonists like it), `justice` (`owner`, `magistrate`, `court` or `mob`: how cases are judged while it is on; with none, the owner judges by hand), `punishments` (crime -> `fine`, `prison`, `labour`, `exile`, `enslave`, `execute`), `morality_per_day` [0, pushes every colonist's morality], `market` (`take`: `pay` [default], `tithe` (up to `tithe_share` of each good a week) or `free`; `donate` [true]; `barter` [false: no coin, the lord's sales are credit for their buys]; `debase_per_day` [0: the coin's worth falls that share a day and the treasury's coins grow to match]; across policies the most generous `take` wins, `donate` needs all, `barter` any) |
| `schedule` | `slots` (`{from: hour after sunrise, activity: sleep/work/eat/leisure}`) |
| `research` | `name`, `description`, `lane`, `tier` [1], `cost`, `requires`, `excludes` (fork rivals), `race`, `prestige` [0], `min_level` [1], `milestone` (a shared `ringbearer_api` condition; Ring Realms adds `ringrealms:colony_level` `{min}`, `ringrealms:population` `{min}`, `ringrealms:research_done` `{research}`), `unlocks` (`job:<id>`, `room:<id>`, `site:<id>`, `policy:<id>`, `rule_block:<type>`: locked until done), `perks` (modifiers like a policy's) |
| `research_tier` | `tier`, `name`, `per_point` (item -> amount used per point) |
| `relation` | `from`, `to` (race or subrace ids; the most specific pair wins), `opinion` (-100..100, a newcomer's), `lasting` (what is left once fully acclimated) |
| `trait` | `name`, `chance` (rolled at arrival), `group` (at most one trait per group), `modifiers` (`bigotry`, `acclimation`, `crime`, `corruptibility`: factors), `morality_per_day` |
| `rule_blocks` | block type -> colony level that unlocks it |
| `value` | item id or `#tag` -> base value, for market prices (an item's own entry wins over its tags; unlisted items are worth `trade.market.default_value`). Any number of files; they add up |
| `currency` | `name`, `priority` [0: the loaded currency with the highest wins, if all its coins exist], `unit_value` [1: what one unit buys, in value], `coins` (item -> units; the smallest coin should be 1 unit). Ring Realms ships emeralds (priority 0), the LOTR port silver coins (priority 10). The treasury is the coins in the stores |
| `settings` | `ringrealms:colony` only: `sim` (with `stuck_ticks` [100]: a body that makes no headway that long is put down at its target; `lost_distance` [32]: blocks past `colony_radius` before a body is brought home; `body_act_ticks` [40]: ticks between a body's harvests or blows at speed 1; `join_distance` [12]: how near a place's trunk route must pass for a body to join it; `path_budget` [8]: path searches bodies may start in a level each tick; `trunk_max_age_days` [1]: a trunk is learned again after this), `food`, `mood`, `immigration`, `work`, `machines` (`wear_per_day`, `max_wear`, `oil`, `wear_per_oil`, `fix_from`, `colony_radius`), `justice` (`friction`: `acclimation_per_day`, `morality_pull_per_day`, `hate_below`, `quarrel_per_day`, `assault_share`, `murder_share`, `assault_damage`, `peace_per_guard`; `crime`: `mood_below`, `theft_per_day`, `steal_max`, `desert_mood_below`, `desert_per_day`, `escape_per_day`, `guard_catch`, `witness_catch`, `false_witness_per_day`, `corruption`, `case_days`, `judge_base`, `judge_per_skill`; `sentences`: `punishments` and `days` per crime, `cell` room type), `logistics` (couriers and workplace chests: `carry` [128] items a trip holds; `min_load` [32] smallest output load worth a trip unless the chest is full; `input_batches` [4] recipe batches a workshop keeps on hand; `seed_keep`, `sapling_keep`, `feed_keep`, `container_keep` what farms, forestries and pastures keep; `walk_speed` [0.2] blocks a tick, `stop_ticks` [40] at each chest and `work_ticks` [9000] a courier's working day, which unwatched trips spend; `self_haul_ticks` [2000] each worker's carrying a day with no courier; `depot_stacks` [27] a chestless workplace's room for goods; `hall_radius` [3] chests this near the Town Hall count as the storehouse; `sync_ticks` [20] how often watched chests are matched), `trade` (`market`: `default_value` [1], `target_days` [4] days of use the colony wants in store, `need_per_colonist` [2] of any good, `food_per_colonist_day` [3] more of each food, `elasticity` [0.5], `min_factor` [0.4] and `max_factor` [3] bound the supply factor (need / stock)^elasticity, `sell_share` [0.7] of the price the colony pays, `gift_value` [40] a gift worth this cheers everyone, `resent_value` [20] a free take worth this is resented, `coin_recover_per_day` [0.05], `min_coin_worth` [0.1]; `caravan`: `carry_per_member` [64], `carry_per_animal` [256], `blocks_per_day` [2400], `loaded_slowdown` [0.3], `min_days` [0.1] a leg, `coin_share` [0.5] of the treasury a caravan takes to buy with, `max_members` [8]) (see `def/Settings.java`, `def/JusticeSettings.java`) |

Entity tag `ringrealms:pack_animals` (horses, donkeys, mules, llamas, camels: what a caravan may take). Block tags: `ringrealms:quality` (decorations: raise room quality), `ringrealms:cooking`, `ringrealms:storage`, `ringrealms:sinks` (a cauldron of water; add modded sinks), `ringrealms:lights`, `ringrealms:seats`, `ringrealms:forges` (furnace, blast furnace), `ringrealms:quarry_stone` (bare rock a quarry needs).

## Rule programs
A colony's rules are a list of programs, exported and imported as JSON from the rule editor:
```json
[{"name": "Bread", "every_periods": 1, "body": [
  {"type": "if", "cond": {"type": "compare", "op": "<",
     "a": {"type": "stock", "item": "minecraft:bread"}, "b": {"type": "num", "value": 20}},
   "then": [{"type": "set_quota", "job": "ringrealms:cook", "value": {"type": "num", "value": 2}}],
   "else": [{"type": "set_quota", "job": "ringrealms:cook", "value": {"type": "num", "value": 0}}]}]}]
```
Commands: `if`, `set_var`, `set_quota`, `set_target`, `send_caravan` (`name` of a caravan prefab, `to` a colony's name, `sell` `[{item, count}]`: everything over count, `buy` `[{item, count}]`; in the editor's field as `Name > Colony | sell item>keep, ... | buy item*count, ...`). Values: `caravan` (`name`, `reading`: home, away, members, animals, cargo, days_out, last_profit, trips), `num`, `read` (population, mood, food_days, food,
hour, day, level, idle, starving, sick, beds_free, season_day, research_done, research_queued, machines,
machines_running, machine_wear, crimes_open, prisoners, slaves, guards), `stock`, `get`, `math` (+ - * / min max), `compare`,
`logic` (and, or), `not`. At most 32 programs and 256 blocks a colony.

## Professions shipped
| Job | Building (type) | Unlocked by | Makes |
|---|---|---|---|
| Farmer, Forester | Farm, Forestry (sites) | | crops, logs |
| Fisher, Beekeeper | Fishery, Apiary (sites) | | the fishing loot table's catch; honeycomb from full hives |
| Herder, Butcher | Pasture (site) | buckets, the animals' food | wool, milk, calves and lambs; meat, leather and the rest of the animal's loot |
| Fisher | Fishery (site: fenced water) | | cod, salmon |
| Beekeeper | Apiary (site: beehives) | | honeycomb |
| Herder | Pasture (site: grass and a hay bale) | Animal husbandry | wool, hides, beef, mutton |
| Quarryman | Quarry (site: bare rock; put a fence gate in its fence) | Stonecraft | whatever is really in the ground: dug layer by layer with a stair from the gate |
| Cook | Kitchen | | bread, baked potatoes, soup, machine oil |
| Carpenter | Carpentry (`workshop`) | Woodworking | planks, sticks, bowls, chests, barrels, slabs |
| Blacksmith | Smithy (anvil and furnace) | Metalworking | ingots, tools, shears, buckets, nuggets |
| Mason | Masonry (stonecutter) | Stonecraft | stone, stone bricks, walls, stairs |
| Weaver | Weavery (loom) | | wool from string, beds, carpets, banners |
| Tanner | Tannery (cauldron and barrel) | Animal husbandry | leather, leather goods, books, leads |
| Healer | Infirmary (2 beds and a brewing stand) | Medicine | health for the hurt |
| Scholar, Judge, Guard, Courier, Builder, Machinist, Mechanic, Slave handler | as before | | |

## Colonist animations
`assets/<ns>/colonist_animations/*.json` (a resource pack, so `F3+T` reloads them) are Blockbench animation files
(Bedrock format 1.8.0, made with Blockbench's animation editor on a player model): `animation.colonist.<name>` is
`<ns>:<name>`. Bones `head`, `body`, `rightArm`, `leftArm`, `rightLeg`, `leftLeg`; channels `rotation` (degrees)
and `position` (pixels), fixed or keyframed by seconds, blended linearly; `loop` and `animation_length`. Molang isn't
read. Only the bones named move, so a carry keeps the walk's legs. Rotations follow Blockbench's Java convention (as
GeckoLib): positive x raises an arm forward. The body plays its job's animation while it is at its work spot; the
18 shipped: hoe, chop, hammer, place, stir, read, pickaxe, carry, saw, weave, scrape, heal, feed, fish, guard, talk,
tend, craft (`body/WorkAnimation` reads them, `client/ColonistModel` plays them).

## The Create patch
`src/main/resources/compat/create` is a data pack Ring Realms adds (above Create's data) only when Create is loaded.
It removes `create:sequenced_assembly/precision_mechanism` and adds the tinker's job (precision mechanisms made by
hand in a workshop) and the Precision work project that unlocks it.
