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
- **Time travel**: the season is the date's, and a traveller's date comes from the clock history (`weather/Clock`;
  `lotr/docs/weather.md`), so the client draws the season of the moment they are in (`SeasonLook.dayTime`).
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

