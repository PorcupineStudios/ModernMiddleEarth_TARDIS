# Weather that moves across Middle-earth (2026-11-30)

Nora (2026-11-30): "can we make a weather system that actually simulates storms moving across middle earth and being
affected by mountains? we want to fake as much as we can while making it follow extremely realistic principles".

## Idea

Vanilla weather is one switch for the whole world. Here a coarse atmosphere over the whole map is simulated on the
server (cheap: a few thousand numbers per step), and everything the player sees and plays in is read from it where
they stand, with fine detail faked on top. The coarse model keeps real meteorology's rules; the fakes only add what
a 1 km grid can't hold.

## Scale

The map is 3200 x 4000 pixels at 128 blocks a pixel. Tolkien's map gives the Shire to Rivendell about 640 km;
in game that is ~50,000 blocks, so **1 block is about 12.8 m across**. Heights are not to scale (the Misty Mountains
stand ~200 blocks over the sea, really ~3-4 km), so **heights count 20x** for the air (`vertical_scale`). A game day
is 24 hours, so **a tick is 3.6 s**. With these, real numbers work: a 10 m/s wind is 2.8 blocks a tick and a storm
crosses Eriador in about 1.5 game days.

## The model (server, `weather/`)

A grid of 2048-block cells (200 x 250), stepped every 100 ticks (6 game minutes). All constants in
`data/<ns>/weather/settings.json` (reload listener).

1. **Terrain** (once, from `MiddleEarthMap.mapHeightAt`): each cell's mean and highest ground, sea share, slope.
2. **Wind that goes round mountains.** A prevailing westerly (Middle-earth's weather comes off Belegaer), turning
   and strengthening with the season, is made mass-conserving over terrain the way air is: a pressure solve
   (`div(K grad p) = div(K U)`, Jacobi/SOR) where each cell's permeability `K` falls with how high its barrier
   stands against the wind's Froude number (`Fr = U / (N h)`, N = 0.01/s). Low Froude air goes round a range; gaps
   speed it up (the Gap of Rohan, the Anduin vale); strong wind spills over. Solved per wind direction and cached.
3. **Water in the air** (column vapour, kg/m², and cloud water), moved by the wind (semi-Lagrangian advection).
   Evaporation from the sea and lakes (more where warm), a little from land and forest. Capacity from the
   Clausius-Clapeyron curve at each cell's temperature (Tetens), so cold air holds less.
4. **Rain from lifting air** (Smith-Barstad upslope model): condensation = `Cw * U . grad(h)` where air climbs,
   scaled by relative humidity; it becomes cloud water that falls out over ~1000 s, so rain falls on windward slopes
   and spills just past the crest, and the lee is dry (rain shadow). Descending air warms (foehn) and dries clouds.
5. **Temperature**: the biome's, a seasonal swing (larger inland), a daily swing (larger under clear skies),
   minus the lapse rate on high ground, cooled under rain, warmed in the lee.
6. **Storms** (cyclones): born over the western sea in a latitude band (more in autumn and winter), and in the lee of
   ranges when strong wind crosses them; steered by the mid-level wind (which only the highest ranges turn);
   cyclonic winds round them (counter-clockwise); rising air in them makes rain from the vapour they cross. They
   deepen over warm sea, fill over land by friction, weaken crossing ranges, and die when they run out of water.
7. **Thunderstorms**: hot humid afternoons (an instability index from surface heat and humidity) grow small cells
   that drift with the wind, rain hard and throw lightning; Harad, Gondor and Rhun in summer.
8. **Dust and ash**: strong wind over dry ground lifts dust (sandstorms where the sim's wind is strong, not when it
   "rains"); Orodruin's plume is a tracer moved by the wind, so Mordor's ash drifts where the wind goes.
9. **Fog**: still, clear, damp nights in valleys (radiation fog) and damp air over cold water (sea fog).

Saved with the world (storms and the vapour grid, Codec + `dataVersion`).

## What players get

- **Local weather** from the grid at their position, sharpened by a moving noise field so squall lines have edges:
  rain or snow (vanilla's rain and snow drawn by intensity), thunder, wind (drives the effects' wind, particles and
  storms), cloud cover, temperature, dust.
- **Gameplay**: `isRainingAt` (crops, fire, farmland, mobs), snow and cauldrons, lightning only under thunderstorms,
  all from the local weather. Vanilla's world-wide weather is off in Middle-earth.
- **Storms you can see coming** (slice 2): the nearby storms are sent to the client and drawn at their real places:
  cloud banks on the horizon, grey rain curtains under them, lightning flashes inside, moving with the wind.
- **The map** (slice 3): storms and rain on the map screen.
- `/lotr_weather` shows the weather where you stand; ops can start a storm.

## Faked, on purpose

The grid is 1 km; the edges of rain, the gusts, the visible storms and the fog are drawn finer than the model knows.
No vertical columns: a single layer with a mid-level steering wind. Pressure is not solved for the storms
themselves; their winds are a vortex profile. All of that keeps one step to a few milliseconds.

## Slices

1. The model (terrain, wind solve, vapour, upslope rain, temperature, storms, thunderstorms), local weather, the
   gameplay hooks, the client sync; GameTests: the rain shadow of the Misty Mountains, storms drift east, mountains
   weaken storms, the Gap of Rohan speeds the wind, rain only under rain.
2. Seeing weather coming: distant storms drawn in the sky; wind and dust into the effects; Orodruin's ash.
3. Fog from the model (drives the valley mist), the map overlay, seasons tied to the calendar.

## Status (2026-11-30)

Slice 1 built and its GameTests pass (notes: `lotr/docs/weather.md`), kept light at Nora's ask ("super lightweight
and mainly be concerned about correct output, not correct calculations"): 2 km cells, the wind solved once per
direction and blended, a step ~5 ms off the server thread, tuned on what it produces (the rain shadow, blocked air,
storm tracks). The wind is open to other mods for sails (`Providers.wind`, Nora 2026-11-30). Not yet seen in a client.

Slice 2 (2026-11-30, Nora: "storms you can see coming (make it distant horizons and shader compatible. also make a
debug map that shows windflow in an wind-arrow overlay ontop of the middle earth map UI"): storms drawn in the sky
where they are, distant thunder, the map's weather overlay (key V); checked headless, plain and under Complementary.
Distant Horizons: the storms are sky, so its far terrain covers them; not run with it here.

The storm look (2026-12-01): a cool dark grade over packs, a low ceiling, rain veils, branching bolts drawn over a
pack's frame (`lotr/docs/weather.md`).

Slice 3 (2026-12-01): Orodruin's ash on the upper wind, fog from the model driving the valley mist, seasons from
the calendar (`lotr/docs/weather.md`).

2026-12-01: ash and fog on the map's overlay; the Darkness out of Mordor (`/lotr_weather darkness`: Orodruin's ash
many times over on a wind out of the east, dimming the day wherever it lies, with or without a shader pack). Storm and
model fog drawn as a haze over shader packs, which ignore the vanilla fog they went through.

2026-12-02: fronts bring their air (the Norwegian cyclone model's warm sector and cold air behind), seasons by
latitude and hemisphere, rain inland, and the climate report: a year in ten lands and a low passing the Shire,
plotted (`lotr/docs/weather.md`).

2026-12-02: clouds by kind in the model (cumulus to cirrus, the warm front's sequence), a cloud sky drawn by our own
raymarching shader (lit volumes, colour by the cloud's water, sunset light, rain shafts; textured sheets under shader
packs), rain and storm severity with matching effects (drizzle to violent rain, wind-leaning rain, visibility, hail),
and an ensemble forecast (`/lotr_weather forecast`) (`lotr/docs/weather.md`).

