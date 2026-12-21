# Weather (simulated, 2026-11-30)

Plan and reasoning: `docs/plans/weather.md`. Since 2026-12-10 the model is in the shared API (`ringbearer_api`
`weather/`, `api/docs/weather.md`) so Roshar can use it; Middle-earth registers itself on it in
`weather/MiddleEarthWeather` (its map, the Shire Reckoning, the seasons' snow rule and snow cover, `/lotr_weather`).
Class names below are the API's. Settings `data/lotr_port/weather/settings.json` (`WeatherSettings`, a reload
listener; real units). Config `weather.simulated` (COMMON) turns it off.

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
- **Storms you can see coming** (`client/vfx/SkyStorms`, slice 2): every five seconds the server sends the storms
  whose fronts come within `sight_km` (150) (`Weathers.stormsInSight`, `net/WeatherNet.Storms`); the client carries
  them on by their drift and draws them in the sky where they are: a low's cold front as a line of towers, its warm
  front and middle as decks, a thunderstorm as a tower with an anvil; cloud base and top from real heights (1-2 km,
  up to ~10 km) against distance in metres and the earth's curve, rain curtains below, hazed toward the horizon
  colour; close cells fade out (the local rain takes over). Lightning flashes in thundery cells, thunder plays after
  distance / 343 m/s when within 30 km. Drawn in the sky stage with vanilla's textured sky shader and no depth, so
  Distant Horizons' far terrain covers storms behind it; under a shader pack the colour is given as its square root
  (packs square a mod's sky colour) and hard-edged textures are used. Checked headless (`devscripts/weather_shots.txt`):
  plain, a thunderstorm on the horizon by day and in silhouette at dusk with a frontal deck beside it; under
  Complementary the same, behind the pack's own cloud layers. Client config `vfx.skyStorms`. Distant Horizons itself
  not run.
- **The storm look where you stand** (`client/vfx/StormStyle`, `SkyStorms` styleLayers; Nora 2026-12-01: "make the
  shader version a little more stylized", dark moody storm skies and branching lightning as references): a cool, dark,
  contrasty grade with a blue tint easing in with the local rain, thunder and cloud (through `client/ColorGrade`, so
  over a shader pack's frame too, `pack_strength` 1.35 there, `vanilla_strength` 0.6), a short cool flash per strike;
  a low storm ceiling (a seamless noise deck drifting with the wind, fading to the horizon); rain veils ringing the
  horizon; lightning bolts as jagged branching strokes with a glow, half a second each, near ones while it thunders
  here and at every distant strike. Under a shader pack the pack's fog covers anything drawn in the sky, so the bolts
  are projected with the sky pass's camera and drawn over the finished frame (`SkyStorms.overlay`). Data
  `assets/<ns>/weather/storm_style.json`; client config `vfx.stormStyle`. Checked headless
  (`devscripts/weather_style.txt`, the dev script's `bolt [km]` forces a strike): plain and under Complementary.
- **Storms stay outside** (issue #167, 2026-12-02: a blizzard's white-out filled Goblin Town): a storm's fog,
  sheets and driven particles (blizzard, sand, ash) fade out while the camera is sheltered (`Emitters.sheltered`: no
  sky, and a solid non-leaf block within `shelter.scan` (32) above; the API's `exposure/Exposure.roofed`), and come
  back outside. The wind's push (the API's `client/WindPush`) stops there too (it blew players about in Goblin Town's galleries).
- **Orodruin's ash** (slice 3): each volcano on the map (a mountain with lava: Mount Doom) pours `ash_per_hour` into the
  air, carried on the free upper wind (a plume rises kilometres, above the ranges round Mordor), rained out
  (`ash_washout`) and settling over `ash_hours`. Wherever it drifts the client plays an ash storm (particles, fog,
  sheets) by the ash's thickness (`storm_style.json` `ash`), Mordor or not.
- **Fog from the model**: radiation fog where humid, still air cools under a clear night sky, thickest in low ground
  (`Terrain.hollow`), and sea fog over water at any hour (`fog_humidity`, `fog_wind`, `fog_hollow_m`); it lies low
  (thins over ~60 blocks above the valley floor). On the client it closes the vanilla fog and scales the regions'
  valley mist (`VfxPost.mistNow`), so Rivendell is misty on still, damp nights, not every dawn.
- **Seasons from the calendar**: the season is the Shire Reckoning's (`progress/Calendar.yearFraction`, from Yule,
  midwinter), `seasons_from_calendar` (else `year_days`).
- GameTests slice 3: ash drifts downwind of Orodruin, fog gathers on still nights and not over land at noon, the
  seasons follow the calendar.
- **Rainbows** (2026-12-01, `client/vfx/Rainbow`): with the sun up but under 40 degrees, the sky lit here (cloud
  under ~0.85) and rain the other way (a storm's raining clouds in sight within 40 km and ~35 degrees of the point
  opposite the sun, or a light shower here), a bow at 42 degrees round that point, red outside, and a faint second bow
  at 51 with its colours reversed; it eases in and out over seconds. Drawn in the sky pass; under a shader pack
  projected with the sky pass's camera over the finished frame (as the bolts are), only where the sky shows
  (ringbearer_api `client/SkyMask`, moved there 2026-12-10: the world's depth copied at the end of the level, before the GUI pass clears it; things drawn
  at the far plane pass the depth test only on sky pixels), so trees and hills stay in front; the bolts use it too. Data `storm_style.json` `rainbow`; client config `vfx.skyStorms`.
- **Seas as warm as the land round them** (2026-12-01): the biome map gives every sea vanilla's temperate ocean
  temperature, so the Ice Bay of Forochel was as warm as Belfalas, and the far north got 75 mm of snow in four calm
  winter days (Eriador 20) under cloud 98% of the time. Within `sea_from_land_km` (120) of land a cell's water now
  takes the nearby land's temperature (`Terrain`); the far north gets 4 mm and clear skies, and the northern lights
  show over Forodwaith at night, plain and under Complementary (its sky program draws them; `devscripts/aurora_shots.txt`).
  GameTest `theFarNorthIsDry`.
- **The Darkness out of Mordor** (2026-12-01, the War of the Ring): `/lotr_weather darkness [days]` (ops; 0 ends it;
  default `darkness_days` 5). Orodruin pours out `darkness_ash` times its ash and the plume rides a wind from
  `darkness_from` degrees (95: out of the east) at `darkness_speed` m/s in place of the upper westerlies, so the ash
  goes west over Ithilien and Gondor, as before the siege of Minas Tirith; it eases out over its last tenth of a day
  and is saved with the world (`WeatherData` `darkness`). Thick ash anywhere dims and browns the day on the client
  (`storm_style.json` `ash.grade`, applied by the colour grade, so it holds under shader packs). Where the ash is
  `ash_shade` (0.8) or more the sun is hidden (`Weathers.sunHidden`): orcs aren't weakened by day, trolls don't turn
  to stone, and the dark's creatures spawn by day, as the Darkness let Mordor's armies march. GameTest
  `theDarknessComesOutOfMordor`.
- **Weather map** (`client/WeatherMapLayer`, key V on the map screen): wind arrows coloured by speed, rain as a blue
  wash, Orodruin's ash as brown smoke, the model's fog as pale grey, lows ("L" and their depth) with their fronts in chart colours, thunderstorms; the server sends the whole map's
  wind every other cell (`Weathers.windMap`, ~50 KB) every two seconds while it is on.
- `/lotr_weather`: temperature, wind, cloud, rain here; ops: `storm <depth> [east south]`,
  `thunderstorm [east south]` (offsets from you, blocks), `darkness [days]`, `clear`. Dev scripts: `keybind <key>` and `key <key>`
  (`client/DevScript`) open the map and press keys in it.
- Saved: `WeatherData` (`lotr_port_weather`, `dataVersion` 1): the model's clock, storms, the vapour grid.
- GameTests `WeatherTests` (batch `weather`): air blocked before the Misty Mountains (1.3 m/s at the west face
  against 8 upwind), their rain shadow (18 mm on the western slopes, 9 in the Anduin vale over two calm days), a low
  drifts east and deepens at sea, lows fill over land and faster over mountains, rain only under a low, the wind hooks,
  storms in sight and the wind map, a step's cost.
- **Deterministic, for time travel and reloading** (2026-12-01; Nora: "keep everything compatible with the time
  travel delta tracker, time traveling should take you to the same season and weather should be deterministic so
  that it can be reloaded properly"):
  - The model's clock is game time (`WeatherSim.ticks`); the live model always steps up to the current tick, catching
    up if a step ran long (`Weathers.advance`), each step with the day time the clock gives for its end.
  - Each step's random numbers come from the seed and the step's game time, not one running generator.
  - Commands (`storm`, `thunderstorm`, `clear`, `darkness`) are queued and applied before the step whose end they
    fall in, and logged in the world history log (`lotr_port:weather_command`), so a replay applies them at the same
    point.
  - Each step's day time comes from the shared clock (`ringbearer_api` `time/WorldClock`: anchors only where the
    clock jumps, a day model with Middle-earth's 48000-tick day and seasonal daylight), so any past tick's date and
    hour are worked out, not stored (2026-12-02; it replaced `weather/Clock`).
  - The save (`WeatherData`, `dataVersion` 2) keeps everything carried between steps at full precision (the clock,
    storms, the Darkness, vapour, cloud, rising air, ash and the last step's rain), so a reloaded world goes on
    exactly; version 1 saves are read (their clock is set to the game time). Commands given in the last step before a
    save are queued again from the log on load.
  - Runs, not keyframes (`WeatherRuns`, file `lotr_port_weather_runs`, 2026-12-02; the ~500 KB keyframes of
    `WeatherHistory` are gone): every `run_days` (2) a fresh run takes over. It starts `spinup_days` (2) earlier
    beside the run in force, from the model's own fresh air plus only the storms alive, the counters and any commands
    still waiting (`WeatherRuns.Start`, a few hundred bytes), and is stepped with the same day times and commands.
    `Weathers.rebuild(level, t)` = the run in force at `t`, restarted fresh, given the commands logged since its
    start, stepped to `t`: exactly what was played, at most 4 days of steps. A reload or rewind in the middle of a
    spin-up rebuilds the spinning-up run the same way. Cost: at a switch the air jumps to the fresh run's
    (`weatherReplaysExactlyFromItsRuns` logs by how much). Commands reach the stepping thread through an inbox, so the
    live run and the spinning-up run take them at the same step.
  - A time traveller (`Providers.timeOf`) gets the local weather and storms in sight of the moment they are in,
    rebuilt off the server thread (again whenever their moment moves into another run) and stepped on as their tick
    moves; the weather time layer (`time/LotrTimeLayers`) starts it again on every shift. Their date and season come
    with the shared clock layer, which sends their client the moment's day time. A `HistoryRewindEvent` puts the live
    weather back to that tick and drops the later runs. Guide: `api/docs/time-layers.md`.
  - Not covered: changing the weather settings with `/reload` changes what a replay gives; the future (no run covers
    more than one run ahead).
  - GameTests `WeatherReplayTests`: played past a run switch with a storm put in and a reload in the middle of a
    spin-up, rebuilt from the runs bit for bit; a saved state goes on exactly as the live one; the clock across a
    day-time jump.
- **Wind near the ground from the map's heights** (2026-12-01; Nora: "If we generate height maps upon generating
  mountains we should use them to calculate wind tunnels and the such"): `weather/TerrainWind` reads the heights the
  mountains are generated from (`MiddleEarthMap.mapHeightAt`, two rings of eight points `local_wind_near` 96 and
  `local_wind_far` 256 blocks out, cached per 32-block patch) for each patch's exposure (how far it stands over the
  ground round it) and its gap (the axis whose walls on both sides stand highest). Wind speeds up over crests by the
  hill speed-up 2H/L (`crest_speedup`), drops in hollows (`shelter`), is funnelled along gaps (`channel_speedup`, full
  at `channel_wall_m` walls) and mostly blocked across them, so passes and gorges are wind tunnels. Applied in
  `LocalWeather.at`, so the client's wind, the effects and `Providers.wind` (sails) feel it. A 10 m/s wind: 12.4 on a
  crest, 7.6 in a hollow, 18 along a gap, 2.5 across it.
- **Summits stand in the free wind**: the wind near the ground blends toward the free (unblocked) flow over the
  ranges with height above the sea (`free_wind_from_m` 1200 to `free_wind_full_m` 4000, times `free_wind_gain` 1.5,
  the wind strengthening with height); the snapshot carries the free wind for it.
- **Blizzards** (`LocalWeather.blizzard`): falling snow (`season/Seasons.snows`) driven by wind from `blizzard_wind` 9
  to full at `blizzard_full` 18 m/s, or below `blowing_snow_below` (-5 C) snow blown off the ground even under a
  clear sky; times the land's `blizzard_boost` (Misty Mountains 1.6, Forodwaith 1.4, the Grey and Angmar mountains
  1.2). Sent to the client: a white-out (the snow storm of the effects, `storm_style.json` `blizzard`: close
  white fog, driven snow, sheets; the pack haze under a shader pack) with every snow column drawn. Players caught
  out in one (open sky, no leather: vanilla's `canFreeze`) freeze as in powder snow, `blizzard_freeze` frozen ticks a
  second at full over the two a tick they thaw. A winter low over the Misty Mountains' highest peak: a full
  blizzard at 30 m/s. GameTests `BlizzardTests`.

- **Seasons by latitude and hemisphere** (2026-12-02; Nora: "reverse seasons in different hemispheres"): the map has
  a latitude, `shire_latitude` (52 N, England's) less a degree every 111 km south (`WeatherSettings.latitude`), so
  the map runs from ~60 N (Forodwaith) to ~6 N (the far south of Far Harad). The seasons' swing (temperature, the
  climate map's winter and summer, the client's colours) scales with `sin(latitude) / sin(52)` (`seasonScale`, per
  row in `Terrain.seasonScale`; `seasons_by_latitude`): 1.12 in the far north, 0.69 in Harad, 0.13 at the map's south
  edge. South of the equator it turns negative: summer at midwinter, Coriolis turning lows clockwise, the season API
  (`Seasons.of(dayTime, z)`) half a year on, and the grass and leaves coloured by the south's year
  (`SeasonLook.weightsSouth`). The default map is all northern (the equator lies ~2,600 km beyond its south edge); a
  pack that moves `shire_latitude`, or another world on the same model, gets a southern hemisphere.
- **Fronts bring their air** (`WeatherSim.frontAir`, the Norwegian cyclone model): round each low, by the angle from
  its heading turned toward the equator, the warm sector between the warm front (ahead, 27 degrees) and the trailing
  cold front (119 degrees) is `front_warm_sector` (4 C) warmer, the air behind the cold front `front_cold_air` (6 C)
  colder, and the cool air under the warm front's deck `front_ahead` (1.5 C) cooler, scaled by the low's depth
  (full at 25 hPa) and fading beyond 1.2 radii. Mirrored south of the equator.
- **Biomes' climate as data**: `biome_temperature` (yearly mean in C by biome path, or a prefix with `*`) replaces a
  biome's vanilla temperature in the model. Mordor's biomes are 2.0 in vanilla terms, a desert's, which made Gorgoroth
  51 C at a summer's midday; now Gorgoroth 19, Udun 18, Mordor 15, Nan Ungol 13, its mountains 12 (Mount Doom's own
  heat is the survival `volcano_heat`).
- **Rain inland** (2026-12-02, from the climate report): land gives back water by its humidity (`evaporation_land`
  0.1 kg/m2/h, x0.6 in deserts rising to x`evaporation_land_humidity` 4 in the wettest lands; plants and wet ground),
  and warm, humid, unstable air over land rises on its own on afternoons (`convection_grid_lift`: showers at the
  grid's scale beside the thunderstorm cells), so the jungle and summer lands rain without a front. Lows are larger
  (`radius_min`/`radius_max` 9000-20000 blocks, ~115-260 km) and fill more slowly over land (`friction_per_day` 2.5,
  `barrier_per_km` 0.05, `dry_per_day` 4): they had filled from 24 to 6 hPa within a day of reaching the coast, so
  inland lands never saw a front. Rohan stays nearly dry (the White Mountains and the Misty Mountains wring the
  westerlies out; lows track north-east into Eriador): the next thing to tune.
- **The climate report** (GameTest `ClimateTests.climateReport`, by hand): `JAVA_TOOL_OPTIONS=-Dlotr_port.climatereport=<dir>
  ./gradlew :lotr:runGameTestServer` writes `climate_year.csv` (24 days through the year in ten lands (Rivendell's biome is not on the grid at 2 km): mean, low and
  high temperature, rain and snow, cloud, wind) and `front_passage.csv` (a 24 hPa low, 200 km across, put in 380 km west of the Shire
  in late autumn, step by step for two days, with where the low is); `tools/climate/plot_climate.py <dir> <out>`
  (matplotlib) draws them. Run it after tuning the climate and look.
- **The lands' own weather** (`biome_weather`, `Weathers.traits`, 2026-12-02): by biome path or prefix*, the first
  match: the wind near the ground times `wind` (still air under Fangorn, Mirkwood, the Old Forest, the jungles;
  stronger over Rohan, the Wold, the Wind Mountains) and `fog` added (the Dead Marshes, the Nindalf, Midgewater, the
  Barrow-downs, Dol Guldur). Applied to what players feel and see. More `biome_temperature` corrections: the Dead
  Marshes and Nindalf 12 C (vanilla 0.4 made them 6 C beside Rohan's 15), the Field of Celebrant 13 (was 21), the
  Old Forest 13, Morgul Vale 12, the Brown Lands 15, Emyn Muil 11, Dunland 9. GameTest
  `landsHaveTheirOwnWeather`.


## Clouds, severity and the forecast (2026-12-02; Nora: "almost like a real-life forecast... rain and storms of varying severity and visual effects to match... rain drops and HUGE cloud systems... all the different types of clouds... the color to change depending on the water saturation")
- **Cloud kinds in the model** (`weather/Clouds`, each step, packed 8 bytes a cell into the snapshot): three layers a
  cell, each with its cover and WMO genus. Low: cumulus (afternoon heating over land, in the cold air behind a
  front), stratocumulus, stratus (saturated still air), nimbostratus (steady rain, a front's shield), cumulonimbus
  (thunderstorm cells, a cold front's line). Mid: altostratus (the shield), altocumulus (patches; castellanus on
  sultry mornings). High: cirrus (far ahead of a warm front, the jet, anvils), cirrostratus, cirrocumulus. Plus the
  cloud's water (how dark from below) and the tower top. A warm front comes in as on Earth: cirrus, cirrostratus,
  altostratus, nimbostratus (GameTest `cloudsComeInTheirOrder` walks out from a front and checks the order, and logs
  how common each kind is over the land). Tuning: `clouds` in `weather/settings.json`. Patches from noise of place
  and time on the world's climate seed (the same clouds for a time traveller).
- **The cloud map** (`net/WeatherNet.CloudMap`, every 5 s with the storms): the model cells within `cloud_map_km`
  (420) of the player, 10 bytes each (clouds, rain, ground height), deflated: a few KB.
- **The cloud sky, our own shader** (`client/vfx/CloudShader`, `shaders/core/cloud_sky.fsh`): each pixel's ray marched
  through the layers over the curved earth, at a fraction of the screen (`vfx.cloudResolution`, 2) and laid over the
  sky with a soft filter. Low cloud a volume shaped by its kind: heaped cumulus with flat bases and rounded tops up
  to the model's tower height, lumpy stratocumulus, a grey stratus sheet, deep dark nimbostratus with ragged scud, a
  cumulonimbus mountain spreading into its anvil. Lit by the sun with two shadow taps toward it, forward scattering
  (bright rims against the sun), the powder of thin edges, bases in their own shade; greyer to near black as the
  cloud holds more water; tone-mapped so the cloud by the sun rolls off rather than clipping. Mid cloud a thin volume
  (altocumulus cloudlets, altostratus), high cloud a sheet (cirrus fibres, a milky cirrostratus veil, cirrocumulus
  grains). Rain shafts under raining cloud. Haze with distance; low cloud seen to ~170 km, high to `vfx.cloudRangeKm`.
  The map comes as three small textures, the shapes from one tiling noise texture (puffs, fbm, billows, fibres)
  made once off the render thread and mipmapped: far samples read it as smooth as their step (no grain). Steps:
  `vfx.cloudSteps` (32). Vanilla's clouds are not drawn while it is on. Under a shader pack (core shaders replaced)
  the older textured sheets draw instead (`client/vfx/CloudSky`: layered meshes per kind at three densities); the
  shader falls back to them too if a driver rejects it. `SkyStorms` keeps its lightning and thunder; its towers and
  decks give way to the cloud sky.
- **Severity** (`weather/Severity`, `clouds.severity`): rain and snow by rate: drizzle, light, moderate, heavy,
  violent (the model's cell rates run below a gauge's, so the thresholds are lower than the AMS's); thunderstorms:
  thunder, strong, severe; a severe one in air between 0 and 32 C hails. On the client (`client/vfx/RainFx`):
  drizzle drawn faint, rain and snow leaning with the wind (each vanilla rain column sheared by height,
  `mixin/LevelRendererPrecipitationMixin`, so shader packs lean them too), visibility closing in by class
  (`visibility_km`, `snow_visibility_km`, through `Storms.fog`), more splashes in heavy rain, hailstones bouncing and
  clattering. On the server hail stings a bare head out under the sky (`hail_damage`, `hail_damage_chance`). GameTest
  `severityHasItsClasses`.
- **The forecast** (`weather/Forecast` in the API, `/lotr_weather forecast`): an ensemble (`forecast.members` 3) of quiet copies of the
  model (`WeatherSim.forecastCopy`: no snapshots made each step; each member its own seed for the storms yet to be
  born and its lows nudged) run `forecast.days` (3) ahead off the server thread, summed by `period_hours` (6) on a
  coarse grid: chance of rain (the share of members with rain), its class, thunder and hail chances, low and high,
  wind, cloud, snow. As on Earth, near hours are sure (the lows already out there), days ahead are chances. Made on
  the first asking in a period and kept for everyone; lines like "Tomorrow, afternoon: mostly cloudy, moderate
  showers likely (100%), thunder possible (33%), 13 to 18 C, wind W 9 m/s; a cold front passes". The climate seed
  (hard winters) stays the world's in the copies. GameTest `forecastSeesTheLowComing`.
- **No dithering** (2026-12-02; Nora: "The dithering doesn't look good"): the cloud shader no longer jitters its
  steps. It steps coarsely through clear air (a cheap test of the cloud map: cover over the place, the height
  between the ground and the cell's tallest cloud) and finely through a cloud's slab, each fine step a few pixels'
  worth long at that distance (`View.x`, the radians a pixel spans), its sample at the step's middle; the noise is
  read no finer than a pixel there shows. The samples go where the cloud is, so few of them leave it sharp without
  grain. The accumulation pass (`cloud_accum`) stays for a `clouds.frame_weight` under 1 but is skipped by default.
  A shader that won't compile no longer stops the game loading: the sheets draw instead.
- **3D noise** (2026-12-02): without dither, the low cloud's 2D noise (slid along with height) showed as slanted
  columns, which in perspective drew radial streaks overhead. The low cloud now reads a 64^3 tiling 3D noise
  (`client/vfx/CloudNoise3d`: Perlin-Worley puffs, fbm, Worley billows; 1 MB, made once off the render thread),
  bound by hand on texture unit 12 (vanilla binds only 2D textures) as `Noise3`; the mid and high cloud keep the
  2D noise. Past the low cloud's reach the deck goes on to the horizon as cover-weighted haze-grey (the cover there,
  or past the map's edge StormSky's overcast in `Map.w`), so the cloud doesn't end in a rim over clear sky.
- **Storm sky** (2026-12-02; Nora: "Storms should change the sky box so unloaded chunks dont show a clear sky";
  `client/vfx/StormSky`): how overcast it is (the cloud map's low and mid cover overhead and out to ~60 km, the near
  counting most, the local cloud and rain), eased, greys the sky dome (`MiddleEarthSky`), the fog's colour (the
  horizon, the land past the loaded chunks, the clouds' haze), the sunrise glow, the stars and the sun; darker for
  wetter cloud, rain and thunder.

