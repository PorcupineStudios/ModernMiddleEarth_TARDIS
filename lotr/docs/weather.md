# Weather (simulated, 2026-11-30)

Plan and reasoning: `docs/plans/weather.md`. Code: `weather/`; settings `data/lotr_port/weather/settings.json`
(`WeatherSettings`, a reload listener; real units). Config `weather.simulated` (COMMON) turns it off.

- **Model** (`WeatherSim`, on `Terrain`, 2 km cells, 200 x 250): water vapour and cloud water moved by the wind,
  rain where air rises (up slopes, by the free wind; in lows and on their fronts; in thunderstorms), drying where it
  sinks, evaporation from water and land, temperature from the biome, season, hour, rain and sinking air. A step is
  ~5 ms, every `step_ticks` (100) on a background thread. Built when Middle-earth loads (terrain grid and wind ~3 s,
  in the background); a new world first runs two game days so the air settles.
- **Wind** (`WindField`): the prevailing belts (polar easterlies, westerlies, Harad's weak subtropical ridge, Far
  Harad's trades; they move with the season and wobble over days) made mass-conserving over the terrain: Froude
  number blocking (`K = Fr^2`), a pressure solve coarse to fine, the blocking faded beyond a Rossby radius. Solved once
  for 8 directions per terrain and blended each step.
- **Storms** (`Storm`): cyclones born over the western sea (more in winter), steered by the mid-level wind and
  drifting poleward, with counter-clockwise winds, a cold front trailing south-west (thunder in deep lows) and a warm
  front ahead; they deepen over sea and fill over land and mountains. Thunderstorms on hot humid afternoons over land.
  Dust where the wind is strong over dry ground.
- **Local weather** (`LocalWeather`): the grid at a place plus shower noise carried by the wind (two staggered layers,
  so it never shears), thunder from the storms' fronts and cells, temperature by the lapse rate. `Weathers` sends each
  player theirs every second (`net/WeatherNet`); `client/ClientWeather` eases the level's rain and thunder to it (dust
  stands in for rain in dry lands, so the effects' sandstorms follow the model) and gives the effects its wind.
- **Gameplay** (`mixin/WeatherMixin`, `mixin/LevelRainMixin`): no world-wide weather cycle in Middle-earth; rain at a
  block, snow, ice and cauldrons from the model; lightning near players under thunder (`Weathers.strike`). Vanilla's
  `/weather` does nothing there; dev shot scripts that used it need `/lotr_weather storm|thunderstorm` instead.
- **Wind for other mods** (sails, windmills): the shared API's `Providers.wind(level, x, y, z)` (`api/.../provider/
  Wind`, `WindProvider`): m/s at 10 m, gustiness, roughness; `Wind.atHeight` (log profile), `Wind.gust`. Middle-earth
  answers from the model (`Weathers.wind`), on the client from the last synced wind; elsewhere a default breeze.
- `/lotr_weather`: temperature, wind, cloud, rain here; ops: `storm <depth>`, `thunderstorm`, `clear`.
- Saved: `WeatherData` (`lotr_port_weather`, `dataVersion` 1): the model's clock, storms, the vapour grid.
- GameTests `WeatherTests` (batch `weather`): air blocked before the Misty Mountains (1.3 m/s at the west face
  against 8 upwind), their rain shadow (18 mm on the western slopes, 9 in the Anduin vale over two calm days), a low
  drifts east and deepens at sea, lows fill over land and faster over mountains, rain only under a low, the wind hooks,
  a step's cost.
