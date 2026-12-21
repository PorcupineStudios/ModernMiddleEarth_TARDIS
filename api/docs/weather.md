# Simulated weather (shared, 2026-12-10)

The weather model built for Middle-earth (`lotr/docs/weather.md` has its design, tuning and tests) lives in the API
since 2026-12-10, so any world can run on it. Code: `api/.../weather/`; client easing `api/.../client/ClientWeather`;
gameplay mixins `mixin/WeatherMixin` (no world-wide weather cycle, rain and snow where the model says) and
`mixin/LevelRainMixin` (rain at a block).

## Putting a world on it
At mod construction:
```java
Weathers.register(new WeatherWorld(MY_DIMENSION, MyMod.id("my_world"), "mymod_weather", "My World",
        MyWeather::map, MyConfig.WEATHER_SIMULATED::get));
```
- `map`: a `WeatherMap` (size in pixels, blocks per pixel, origin, ground height and biome at a block, sea level,
  volcanoes, `circumference()` if the world loops; `toModel`/`toWorldVector` when the world isn't laid out as the
  map is: Roshar's world is a cube-sphere and its map latitude and longitude, so the lookups by level and position in
  `Weathers` take a world column to the model's place, turn the wind back into the world, and move the storms and
  cloud map sent for the sky back round the player). Middle-earth: `lotr/.../weather/MiddleEarthWeather`; Roshar:
  `stormlight_archive/.../weather/RosharWeather`.
- Settings: `data/<ns>/weather/<path>.json`, named by the id (`lotr_port:settings`, `stormlight_archive:roshar`).
  Every number has Middle-earth's default (`WeatherSettings`); a world sets what differs (scale, wind bands by z,
  `shire_latitude` = the latitude at z 0, year, seasons, cyclones' spawn box).
- Saved data: `<file>` and `<file>_runs` in the level's data folder.
- Commands: `WeatherCommand.tree("<name>")` gives the shared tree (the weather here; ops `storm`, `thunderstorm`,
  `darkness`, `clear`); register it under your own name and add to it.
- Hooks a mod may set: `WeatherSim.calendar` (a world calendar for `seasons_from_calendar`), `LocalWeather.snows`
  (rain or snow), `Weathers.AFTER_PRECIPITATION` (after each precipitation tick: the LOTR port's snow cover).
- Reading it: `Weathers.at(level, x, y, z)`, `rainingAt`, `stormWall(s)`, `Providers.wind` (the API answers for
  every simulated world). Client: `ClientWeather` (rain, thunder, wind, cloud, fog, wall, wallAhead).

Time travel and replays work as in Middle-earth: runs (`WeatherRuns`), commands logged in the history log
(`ringbearer_api:weather_command`; the old `lotr_port:weather_command` entries are still read).

## Storm walls (Roshar's highstorms)
`StormWalls`, set by a `storm_walls` block in the settings (none without it). Worked out, not simulated: wall `k`
leaves `origin_x` at about `k * period_days` (seeded `jitter_days`), runs west at `blocks_per_second` (or `speed` m/s)
for `travel_blocks`, fading over `fade_blocks`, its front bent by up to `bend_blocks` (growing from the origin),
wrapping round a looping world. Where it passes: `wall_minutes` of the worst, `storm_hours` easing, `tail_hours` of
riddens' rain; the weather there swings to `wind` m/s from the east, `rain` mm/h, thunder, cloud, `cooling`. Biomes
in `shelter` (path or prefix*) weaken it. Because it follows from the seed and the tick alone, time travellers,
reloads and replays see the same storms with nothing saved, and `StormWalls.next` / `arrival` give a stormwarden's
table. Ops can send one (`Weathers.sendStormWall`, logged in the history so replays see it too). Players get
`wall` (intensity here) and `wallAhead` (blocks to the next coming, within `sight_blocks`) with their local weather.

## Drawing weather in the sky (client)
- `client/SkyLayers`: draw in vanilla's sky pass, after the sun, moon and stars (a mixin on `LevelRenderer.renderSky`),
  for worlds that keep vanilla's sky. Things drawn there are covered by the terrain, Distant Horizons' too.
- `client/IrisCompat.shaderPackInUse()`: whether a shader pack is on (Iris by reflection; moved from the LOTR port).
- `client/SkyMask` (moved from the LOTR port): under a pack, draw over the finished frame only where the sky shows.
  `begin()` adds light (lightning, rainbows); `beginOver()` covers too (a dark storm wall), with `additive()` for
  light on top. Vertices end at `SkyMask.FAR`: in device coordinates, or through the sky pass's projection with its
  depth row set to `FAR` times its w row (as Roshar's highstorm does).
- Why not draw in the sky pass under a pack: Complementary lights textured sky as the sun (Roshar's wall came out
  orange) and fogs bolts away; over the frame it looks as without a pack.
