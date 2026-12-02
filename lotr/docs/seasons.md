# Seasons (2026-12-01; plan and research: `docs/plans/seasons.md`)

- **The year** is the Shire Reckoning's, as the weather's (`weather/WeatherSim.yearFraction`: the calendar from
  Yule, or `year_days`), plus `lag`: `season/Seasons.of(dayTime)`. `ringbearer_api`'s `Season` (year 0-1 from
  midwinter; `kind()` winter/spring/summer/autumn as quarters centred on midwinter, the equinoxes and midsummer;
  `third()`; `summer()` -1..1; `weights()` for blending) and `SeasonProvider` (`Providers.season(level, x, z)`), which
  the port answers for Middle-earth's biomes (`shared/SharedApiHooks`). `/lotr_season` says the season, the day from
  Yule and the model's temperature here; ops `/lotr_season <winter|spring|summer|autumn>` move every level's date
  forward to that season's middle (same hour).
- **Snow and ice from the weather model's temperature** (`mixin/BiomeSeasonMixin`): in Middle-earth's biomes (known
  by identity: `Seasons.learnBiomes` on server start and on joining), `Biome.getPrecipitationAt` (rain or snow,
  drawn and played on the client from the player's model temperature carried by the lapse rate), `shouldSnow`
  (snow settling where the model says it precipitates: `mixin/WeatherMixin`) and `shouldFreeze` use the model's
  temperature at the block (`Seasons.temperature`, `LocalWeather.temperature`): snow under `snow_below`, freezing
  under `freeze_below`. World generation keeps the biome's own temperature (no live level, other threads). The thaw
  (`mixin/SnowMeltMixin`, `mixin/IceMeltMixin`): snow layers and ice under the open sky melt above `snow_melt_above`
  / `ice_melt_above` (a layer at a time, `*_melt_chance` per random tick). Numbers: `data/<ns>/season/settings.json`.
- **Colours** (`client/SeasonLook`, client mixin `BiomeColourMixin` on `Biome.getGrassColor`/`getFoliageColor`):
  each season's grass and leaf tint blended in by its amount, eased across the year, scaled by how cold the biome is
  (full at base temperature `cold_full` 0.7, none at `warm_none` 1.3: the Shire, 0.8, gets ~80%); per-biome rules (`lothlorien*`: mallorn gold from
  autumn till spring; `northern_golden_larchwoods`), `fixed` biomes never change (Mordor, Harad, the deserts,
  `imladris_autumn_woods`, the oceans). Colours step `steps` (96) times a year; each step clears the tint caches and
  re-meshes the chunks. Shader packs draw the vertex colours, so they hold under packs. Data
  `assets/<ns>/season/colours.json`; client config `vfx.seasonColours`.
- **Seasonal grade** (`SeasonLook.grade`, added in `ColorGrade`, so drawn over a pack's frame too): cold, pale winter
  light, warm gold autumn, fresh spring (`grade`, `grade_strength`, `grade_pack_strength`); config `vfx.seasonGrade`.
- **Mountains are cold** (`weather/Terrain`, 2026-12-01): a cell above `lowland_m` takes the lowland round it
  (`lowland_km`) less the lapse rate for the height between, or its biome's temperature if colder. Before, the
  Misty Mountains' highest peak (10.9 km on the model's height scale) was 8 C at a midsummer noon, so the thaw would
  have taken the mountains' snow every summer; now -44 C.
- GameTests `SeasonTests` (batch `weather`): the season's kind, thirds and weights, Yule winter and the Lithe summer;
  the far north frozen all of a midwinter day (warmest -3.7 C) and thawing at a midsummer noon (3.4 C), Eriador above
  the snow line all of a midsummer day (16.8 C at its coldest), the northern ranges' highest peak frozen at a
  midsummer noon.
- **Every LOTR leaf block takes the season** (2026-12-01; Nora: "Make sure LOTR leaves are all tintable"): LOTR's leaf
  models have vanilla's leaves tint index, so `SeasonLook.leafColours` gives every `*_leaves` block a colour handler
  multiplying its texture by its kind's seasonal tint (`leaves` in `colours.json`: `deciduous` gold-olive in autumn
  and dun in winter, `mallorn` gold from autumn till spring, `larch`, and every block not listed `evergreen`, a gentle
  shift); fallen leaves follow their tree's kind (the converter's `fallen_tint.py` puts the tint index on all 44
  fallen leaves models), except fallen oak, dark oak and acacia, which take the biome's foliage colour. 79 blocks.
- **Falling leaves in autumn** (`SeasonLook.fallingLeaves`, an emitter in `client/vfx/Emitters`): the `lotr_port:leaf`
  particle from the canopy, by how far into autumn it is and the biome's season scale (`falling_leaves`).
- **Light snow above freezing** (`Seasons.snows`): snow below `snow_below` (0.5 C) at any rate, and up to
  `light_snow_below` (2.5 C) while the fall is under `light_snow_rate` (1 mm/h); heavier falls there are rain. Snow
  only settles below `snow_below`. GameTest `lightSnowFallsAboveFreezing`.
- **Rain and snow drawn by intensity** (`client/Precipitation`, client mixin `LevelRendererPrecipitationMixin`): a
  share of the rain columns round the camera, picked by a hash of each column, falls with the local intensity (from
  `min_density` 0.15 in a drizzle to all at `full_at` 0.7 of the rain level); light snow above freezing stays sparse
  (`light_snow_density`). Packs draw the same columns. Data `storm_style.json` `precipitation`. Seen headless: sparse
  streaks at 0.8 mm/h, fewer at 0.4.
- **Time travel**: the season is the date's. The shared clock (`ringbearer_api` `time/WorldClock`) knows the day time
  of any tick and its clock layer sends a traveller's client their moment's day time, so the client's own clock is
  already that moment's and `SeasonLook.dayTime` needs no offset (the old `WeatherNet.DayOffset` is gone).
- **Day and daylight length by season** (2026-12-02, `progress/MiddleEarthTime.model`, data `season/settings.json`):
  Middle-earth's day lasts `time.dayLength` (48000) ticks; the sun's share of it follows the Shire Reckoning year as
  seen from Hobbiton (`daylight_latitude` 52, `daylight_tilt` 23.44, clamped to `daylight_min`/`daylight_max`):
  about 16 hours of sun at midsummer and 8 at midwinter, noon and midnight in place (`seasonal_daylight` 0 turns it
  off). `day_swing` (0) also makes whole days longer in summer. Sleepers wake at that day's sunrise. The sun's warp is
  applied to `Level.getTimeOfDay` (`ringbearer_api` `mixin/LevelSunMixin`), so light levels, mobs and the sky all
  follow it.
- The thaw was checked headless (`devscripts/thaw_count.txt`; the dev save's `randomTickSpeed` is 0, so the script
  sets 3 during the sprint): 169 three-layer snow patches laid in the Shire, 57 left after a sprinted midsummer at
  27.5 C.
- **Colours by climate** (2026-12-01; Nora: "i want winter grass to look pretty much dead depending on the climate.
  Maybe humidity (with coastal areas having more rainfall etc)"): the server sends each player a climate map once
  (`WeatherNet.Climate`, `Weathers.climate`: every other model cell's winter and summer mean temperature, from the base
  temperature and the seasonal swing, larger inland, and its humidity, `Terrain.humidity`: the biomes' rainfall and
  the sea's nearness). The client (`SeasonLook.strengths`, data `climate` in `colours.json`) makes winter grass die
  back to straw-brown where winters are cold (fully below `dead_below` 2 C, none above `green_above` 12 C), less where
  the air is humid (`humid_keeps`: wet coasts stay greener); autumn and spring follow how hard the winter is; summer
  grass parches to `summer_dry` where it is hot and dry; LOTR's leaves follow the same strengths. Winter tints are
  much stronger (grass straw `#a3905e` at 0.95). Vanilla's foliage colour is biome-wide (asked with no place) and
  keeps the biome scale. The Shire's winter mean is 2.6 C at humidity 0.55: its winter grass is mostly dead.
- **Snow cover** (2026-12-02; Nora: "Why isnt the shire snowy in the winter? ... i want snow layers to actually be able
  to become full snow blocks (that smoothly slowly go away when the temperature rises over the course of in game
  days)"; `season/SnowCover`): vanilla's one layer of snow is off in Middle-earth (`mixin/WeatherMixin` reads the
  `snowAccumulationHeight` rule as 0 there); each time vanilla's precipitation tick picks a column, the snow that fell
  there since (the model's rate x the hours since x `snow_layers_per_mm` 0.4) is laid on: layer blocks fill to a
  full block and go on above it, up to `snow_max_layers` (24) deep, burying short grass, ferns and flowers. The thaw
  is by degree-days (`melt_layers_per_degree_day` 1 for each degree above `melt_from` 0.5 C, spread over the random
  ticks of a day, from the top down; `SnowMeltMixin`), so deep snow goes over the days of a thaw. Vanilla's
  precipitation tick runs inside the random-tick loop, so with `randomTickSpeed` 0 (the dev save) no snow settles.
  Seen headless: one sprinted midwinter day under a low in the Shire, 6,260 layers laid round the player.
- **Why the Shire wasn't snowy**: its midwinter mean was 2.6 C, noon ~7 C, so snow fell on cold nights and melted by
  day, and vanilla lays one layer. Now winters are colder than summers are warm, more inland (`winter_extra_coast`
  1.5, `winter_extra_inland` 6 C: continental winters), the Shire's midwinter mean is -2.8 C, and snow builds up.
  GameTest `theShireHasSnowyWinters`: over ten midwinter days, 18.4 mm as snow on 4 days, 0.9 mm as rain.

## Crops by the weather (2026-12-02, `season/Crops`)
`season/crops.json`: each crop's `min`, `best_low`, `best_high`, `max` (C); a growth tick goes ahead with the chance
the curve gives at the weather model's temperature at the crop (so winter fields stand still, the Shire's spring is
slow, the south grows yams and sugar cane). Under a roof the air is drawn toward `shelter_temp` (a greenhouse); fires
near a crop add `heat_share` of their heat below `heat_below`. Vanilla and LOTR crop blocks through NeoForge's
`CropGrowEvent.Pre`; corn, berry bushes and grapevines through `Crops.grows`. Outside Middle-earth as vanilla.
GameTest `cropsFollowTheWeather`.

## Hard winters (2026-12-02, `WeatherSim.hardWinter`)
Each winter is ordinary, hard (`hard_winter_chance` 0.2, `hard_winter_cold` 4 C) or a Fell Winter
(`fell_winter_chance` 0.06, `fell_winter_cold` 9 C), drawn from the world's weather seed and the winter's number, so
the same world has the same winters (time travel, reloads). The cold peaks at midwinter, eases out `winter_span`
(0.3) of a year either side, and bites harder northward. Rivers and lakes freeze, snow lies and crops stand still
by the model's temperature, so a Fell Winter freezes the Brandywine as in 2911. `/lotr_season` names a hard winter.
GameTest `fellWintersComeRarely`.

## Ice by the frost index (2026-12-02; Nora: "Add rivers freezing over")
Water froze on any night under -2 C and thawed on any day over 1.5 C, so rivers never held ice. Now by the frost
index (`WeatherSim.frostIndex`, `Seasons.frostIndex`): the degrees below zero of each of the last `frost_days` (40)
daily means, less `thaw_weight` (1.5) x the degrees above zero of the last `thaw_days` (10), at the block's height. The
daily means are the climate's (biome, season, hard winters), not the weather's, so the index is the same whenever it
is asked (time travel). Still water freezes from `ice_still` (12 C-days), rivers (`river_biomes`) from `ice_river`
(80); from the shore inward (vanilla's edge rule) until `ice_full` (2) times that, then right across. Ice thaws in
the sun over `ice_melt_above` once the index is under `ice_thaw` (half) of what it took. A month past midwinter: the
Shire 41 (ponds freeze, the Brandywine doesn't), in a Fell Winter 382 (it does, as in 2911), Forodwaith 702.
GameTest `riversFreezeInHardWinters`.

