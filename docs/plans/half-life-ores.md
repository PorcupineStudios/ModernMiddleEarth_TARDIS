# Half-life ores: review and a Middle-earth redesign (2026-12-02)

Kayla: "Review and refine the idea of half-life ores. Maybe make them LOTR themed. Tune the numbers to make sense and
space out progression." Source: TardisTimeTravelAddon (1.7.10) `docs/half-life/half-life.md`, `time-upgrades.md`,
`halflife/Tier.java`. Time travel design: `docs/plans/time-travel.md`.

## 1. The idea

Some ores hold energy that fades as the world ages: a block is worth `floor + (birth - floor) x 2^(-age / halfLife)`
when a cell drains it. Early in a world they are rich; later they trickle. Going back in time (or before the world
began, "deep time") is how you get the rich ore again, which gives time travel a reason beyond sightseeing. The value
is a pure function of the world's age: no per-block state, which suits memory first.

## 2. Review of the 1.7.10 numbers

Value per block (old defaults) after this many hours of server time:

| Tier | 0 h | 1 h | 2 h | 5 h | 10 h | 20 h | 40 h | 100 h |
|---|---|---|---|---|---|---|---|---|
| 1 Pitchblende | 200 | 101 | 51 | 8 | 2 | 2 | 2 | 2 |
| 2 Chronium | 500 | 354 | 251 | 90 | 18 | 3 | 3 | 3 |
| 3 Entangled Quartz | 1000 | 129 | 20 | 5 | 5 | 5 | 5 | 5 |

Problems:

- **Everything is spent in an afternoon.** Half-lives of 1 h, 2 h and 20 minutes against a modpack that runs for a
  hundred hours or more: by hour 10 every tier sits at its floor (2 to 5 per block), so a 5,000-unit cell takes over
  1,000 blocks. The early hours are a jackpot nobody is equipped to use.
- **The tiers cross over too early.** Tier 3 is worth less than tier 2 from the first hour on (129 vs 354, then 20 vs 251), so
  the "rarest" ore is the weakest for most of the game.
- **The clock runs while nobody plays.** World age was server-up time: a server left running empty for a weekend
  (about 3.5 million ticks) finds every ore at its floor on Monday.
- **The progression isn't spaced.** No tier is tied to a stage of the TARDIS; all three are found from day one, and
  the costs (Time Accelerator 3,000, Stasis Crate 2,500, Primordial Core 100,000) were set without the decay in mind.
- **Too many energy currencies and machines** for one mechanic (four energies, four cells, cell crafting, a generator
  for three power mods, a crate, an accelerator, a chest, a seed, a charm...). Several only made sense next to 1.7.10
  mods (AE2, RFTools, Waystones).
- **Naming**: Pitchblende and radiation sit oddly in Middle-earth.

What works and stays: the formula, the "drain with a cell, the block becomes depleted rock" rule, deep time growing the
value before creation, and using the ore as the fuel and parts of time travel.

## 3. The redesign: the fading of the world

Tolkien's world diminishes as the Ages pass: the light of the Trees is gone, Númenor is drowned, the Elves fade. These
ores are what is left of older Ages in the rock, and their virtue fades the same way. The older the Age, the stronger
the ore and the faster it fades in the present, so the deeper tiers need time travel.

| Tier | Ore (block) | Energy | Age it remembers | Found | Gate |
|---|---|---|---|---|---|
| 1 | Ithilite (moon-silver lode) | Moonlight | the Third Age | mountains of Eriador and the Misty Mountains, y 0 to 60 | none |
| 2 | Westernesse crystal | Westlight | the Second Age (Númenor) | coasts and the Ered Luin, deep (y -40 to 20) | TARDIS `flight_worthy` |
| 3 | Treelight shard | Treelight | the Years of the Trees | very deep (y -60 to -20), rare | `time_travel` feature |
| 4 | Song-stone | Song | before the Sun and Moon | only in deep time (before the world's first tick) | deep time |

All names are placeholders for Kayla/Aaron to change; they appear only in data and lang files.

### Numbers

Value per block (proposed) after this many hours of **played** time:

| Tier | 0 h | 1 h | 2 h | 5 h | 10 h | 20 h | 40 h | 100 h |
|---|---|---|---|---|---|---|---|---|
| 1 Ithilite (birth 120, floor 12, half-life 10 h) | 120 | 112 | 106 | 88 | 66 | 39 | 18 | 12 |
| 2 Westernesse crystal (400, 4, 4 h) | 400 | 336 | 284 | 170 | 74 | 16 | 4 | 4 |
| 3 Treelight shard (1500, 0, 1.5 h) | 1500 | 944 | 595 | 148 | 14 | 0 | 0 | 0 |
| 4 Song-stone (0 at creation, toward 5000 with a 14.5-day half-life before it) | deep time only: 1 day (24,000 ticks) before creation ~235, 10 days ~1,900, 100 days ~4,960 | | | | | | | |

- An older Age's ore is worth more per block until it is nearly spent (Treelight over Westernesse crystal for the
  first 4 to 5 hours, Westernesse over Ithilite for the first 11), then it fades below: the older the Age, the faster
  it goes. The 1.7.10 tier 3 fell below tier 2 within the first hour and stayed there.
- Tier 1 never runs out (floor 12): early game and automation always work in the present.
- Tier 2 is worth mining in the present through the mid game (hours 5 to 15, about when the TARDIS flies) and is
  spent by hour 30; after that it comes from the past.
- Tier 3 is gone from the present before anyone can use it: it exists to be fetched from the first hours of the world,
  which is what the `time_travel` feature unlocks. Going back to hour 1 gives ~940 a block, to hour 5 only ~150, and the
  trip back to hour 1 costs more fuel and (with paradox) more risk: a real choice, not a chore.
- Tier 4 rewards deep time and needs the late-game hull.

### Costs, spaced along the TARDIS stages

The hours are rough guesses at when a group reaches each stage; playtesting will move them.

| Stage | What needs half-life energy | Cost | Blocks at that time |
|---|---|---|---|
| wreck / patched (h 0-5) | small Moonlight cell (2,000), lamps, the ore finder | 200 to 2,000 Moonlight | 2 to 20 Ithilite |
| flight_worthy (h 5-15) | vortex drive repairs, Westlight cell (20,000), time controls | 2,000 to 10,000 Westlight | 15 to 60 crystal |
| time_travel (h 15-40) | each trip's fuel (grows with how far back), stabilisers, paradox dampers | 1,000 to 20,000 Treelight | 2 to 25 shards from hour 1 |
| deep time (h 40+) | the deep time hull, its fuel | 20,000 to 100,000 Song | 4 to 20 stones from 100 days back |

The amounts are data (the TARDIS's `cost` files take items and tags; the ore values, half-lives and veins are a data
file per tier), so a pack can retune them with `/reload`.

### The clock: played time, not server time

The age that drives decay is **played time**: game ticks with at least one player online in the world. It is kept like
the world clock: an anchor `(game tick, played ticks)` each time the first player joins or the last leaves (a few bytes
per session), so the played age of any past tick is worked out, and a traveller in a moment drains ore at that
moment's value. An empty server no longer spends the world's ore. Config `halflife.clock` = `played` (default) or
`game` for packs that want the old behaviour.

## 4. How it fits the 1.21.1 mods

- **Ores and cells live in `lotr`** (Middle-earth's rock, its Ages). Worldgen as data (placed features by biome tag).
- **The TARDIS reads them through tags** in the shared API (`ringbearer_api:time_charged/tier_1` to `tier_4` for the
  ores and charged cells), so `tardis` never names a LOTR item and works without LOTR (a pack fills the tags with
  something else, or the costs fall back to their non-tagged items).
- **The value function and the played-time clock go in `api`** (`time/PlayedClock`, `time/Fading`), so any mod can
  make a fading resource, and a GameTest checks them like `ChronologyTest`.
- **Draining in the past**: a cell drains a block at the value of the moment its holder is in (`Providers.timeOf`).
  Past worlds are the present turned back by the block recorder, so a block someone drains later in the present is
  still ore in the past; draining it there is a duplicate and raises paradox (`ringbearer_api:drain`, priced per unit
  in the API's paradox settings; see the paradox plan). Draining ore nobody touches later is free and carries home.
- **Dropped from 1.7.10**: the Radiation/AE2/RFTools generator chain, the Entangled Chest, Genesis Seed, Waystone
  charm and the Stasis Crate (no stored-energy decay, so nothing to protect). Kept as ideas for later layers.

## 5. Steps

1. `api`: `Fading` (value function, data codec) and `PlayedClock` (anchors, played age of any tick), JUnit tests.
2. `lotr`: four ore blocks, depleted rock, cells (one item, tier and charge as data components), worldgen data,
   the ore finder; GameTest: a cell drains a block at the moment's value; a traveller in hour 1 gets hour 1's value.
3. `api` tags + `tardis` costs and trip fuel through them; GameTest: a cost paid with a tagged cell.
4. Lang names and textures (Aaron's art; placeholders until then).

## 6. Built (2026-12-02, PR #171)

Kayla: "Continue, finish". Names and numbers as in section 3; all of them are data.

- `api`: `time/Fading`, `time/PlayedClock` (step 1, earlier), and the data component `ringbearer_api:time_charge`
  (`time/TimeCharge`: tier, energy, capacity; `ApiComponents`). Any item holding it is time energy: `TimeCharge.total`
  and `take` add up and spend a tier across an inventory. Item tags `ringbearer_api:time_charged` and
  `time_charged/tier_<n>` (the paradox settings value carried time energy through them).
- `lotr/halflife`: blocks `ithilite_ore`, `westernesse_crystal_ore`, `treelight_shard_ore`, `song_stone`,
  `depleted_rock`; item `charge_cell` (one item, bound to the first energy it drains); creative tab "Fading of the
  Ages". Tier files `data/lotr_port/half_life/*.json` (`block`, `tier`, `energy`, `fading`, `cell_capacity`: 2,000
  Moonlight, 20,000 Westlight, 20,000 Treelight, 100,000 Song). Using a cell on an ore drains its worth at the holder's
  moment (`Providers.timeOf`, so a traveller drains the past's worth), records the change as the player's, and leaves
  depleted rock. In a past the drain goes to the paradox meter first (refused at collapse level).
- Worldgen: vanilla `minecraft:ore` features in `worldgen/{configured,placed}_feature/half_life/`, biome lists in
  `tags/worldgen/biome/half_life/`, one `neoforge:add_features` modifier each. Ithilite: 6 veins of 8 per chunk, y 0-60,
  the mountains and downs of Eriador and the Misty Mountains. Westernesse crystal: 3 of 5, y -40 to 20, the coasts,
  the Ered Luin and Gondor's hills. Treelight: 1 vein of 3 in 1 chunk of 3, y -60 to -20, the great ranges. Song-stone:
  1 vein of 2 in 1 chunk of 12 at the bottom of the world everywhere (worth 0 until deep time is built).
- `tardis`: cost files take `"energy": [{"tier": n, "amount": a}]`; trip fuel is Treelight (`time_travel.fuel_*` in
  `tuning/main.json`: 200 + 50 per day back, at most 5,000).
- Textures are placeholders (vanilla calcite, prismarine, glowstone, amethyst, tuff, echo shard) until Aaron's art.
- GameTests: `lotr` `HalfLifeTests` (the tiers load with these numbers and fade in turn; a cell drains a block at its
  worth and refuses another energy), `tardis` `TimeEnergyTests`.
- Later the same day (Kayla: "Continue until Finish"):
  - The ore finder (`lotr` `halflife/OreFinder`, item `lotr_port:ore_finder`): used in the air it spends 200
    Moonlight (or a higher tier) from a cell and names the nearest half-life ore of each tier within 24 blocks, with
    the way, the height and its worth at the holder's moment (in a past, the past's ore at the past's worth).
    Numbers: `data/lotr_port/half_life_finder/settings.json`. Recipe (`recipe/own/ore_finder.json`) a stand-in.
  - Energy in real costs: `repair/navigation_4` (4,000 Westlight), `stabilizers_3` (6,000 Westlight), the new
    `hull_3` (20,000 Treelight, which deep time needs).
  - Deep time (`tardis`, feature `deep_time`): Song-stone fuel for the part of a trip before tick 0, so Song-stone
    is worth something (`tardis/docs/time-travel.md`).
  - GameTest: `HalfLifeTests.theFinderNamesTheNearestOreAndCostsMoonlight`.
- Not built: lamps, time-control costs in energy. The cell's recipe (`recipe/own/charge_cell.json`: copper, glass
  panes, an amethyst shard) is a stand-in.
