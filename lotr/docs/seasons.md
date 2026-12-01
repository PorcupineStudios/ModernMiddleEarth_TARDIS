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
