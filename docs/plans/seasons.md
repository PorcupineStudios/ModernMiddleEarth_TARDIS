# Seasons (2026-12-01)

Nora (2026-12-01): "Work on adding seasons (seasons can change wind, weather, shaders, and textures) research if
theres any mods that we can use as a base to customize to our needs".

## Research: mods to build on

| Mod | Loader (1.21.1) | Licence | What it does | Use for us |
|---|---|---|---|---|
| Serene Seasons (Glitchfiend) | NeoForge, Forge, Fabric | All rights reserved | 4 seasons x 3 sub-seasons; grass and foliage colours shift; crops fertile by season (tags); snow and ice in winter by lowering the biome's temperature; a season sensor block; an API other mods read (`SeasonHelper`, `ISeasonState`) | Compat only (its API, as a soft dependency); no code |
| Ecliptic Seasons (TeamTeaMC) | NeoForge, Forge | All rights reserved | 24 solar terms; snow that builds up and melts gradually, a thin snow layer drawn on snowy blocks; rain that varies by term; crop growth by humidity and season; a Serene Seasons API bridge exists | Compat only; the snow-depth-by-biome idea |
| Fabric Seasons (lucaargolo) | Fabric only | MPL-2.0 | Seasonal grass/foliage colormaps per biome (resource-pack textures), seasonal crops, winter snow and ice, melting | Design reference; MPL lets us adapt its code file by file if useful (those files stay MPL) |
| Simple Seasons | Fabric, Quilt | LGPL-3.0 | Per-block, per-biome season colours from resource packs | Design reference (colours as pack data) |
| Euphoria Patches | all | MPL-2.0 (patches Complementary, whose own licence forbids shipping changes) | Complementary options, among them a winter mode | Nothing to ship; players who use it set their own winter |
| Nova Reimagined, Snowimagined, All4 | shader packs | custom / Complementary's licence | Shader-side seasons (snow on surfaces, autumn colours), Nova keyed to Serene Seasons | Not ours to ship; they show packs read vertex colours and vanilla snow |

None of the NeoForge season mods is open, and none knows Middle-earth's calendar, its weather model or its regions.
Our weather already has seasons (the Shire Reckoning year drives temperature, storm frequency and the wind belts:
`docs/plans/weather.md`), so seasons are built on it, with Fabric Seasons' approach (colours as data, snow from
temperature) as the reference, and a Serene Seasons API bridge later so mods that ask Serene Seasons get our season.

## What seasons change

- **Weather and wind** (exists): the model's temperature swings with the year (more inland), winter brings more and
  deeper lows, summer afternoons thunderstorms, the wind belts move north in summer.
- **Snow and ice from the model's temperature** (slice 1): rain or snow, snow settling, lakes freezing and both
  thawing are decided by the weather model's temperature where they happen (season, hour, cloud, height), not the
  biome's fixed one: the Shire can see snow on a cold winter night, it melts in the thaw, the tundra's snow goes in
  high summer, the mountains keep theirs.
- **Colours** (slice 1): grass and leaves shift through the year by data: fresh in spring, deep in summer, gold and
  red in autumn, dun in winter, more where winters are cold, none in evergreen and hot lands; Lothlórien's mallorns
  turn gold in autumn and keep their gold through winter. Chunks are re-meshed as the colours step on.
- **Shaders** (slice 1): packs draw vertex colours, vanilla snow and ice and the rain/snow switch, so all of the
  above shows under any pack; a seasonal colour grade (warm autumn light, cold pale winter) is drawn over the pack's
  frame by the colour grade pass, as the region looks are.
- **Textures** (slice 2): bare deciduous trees in winter (leaf blocks drawn with a bare-branch model by season),
  blossom in spring, falling leaves in autumn (particles), snowy leaves under snow.
- **Life** (slice 3): crops grow by season (fertile seasons per crop as tags/data, slower out of season, none in
  frost), animals breed in spring, NPC traders' seasonal goods, Yule and Lithe feasts in hobbit villages.
- **Compat** (slice 3): a Serene Seasons API bridge (our season reported to mods that read Serene Seasons), and an
  `api` season provider other Ring Bearer mods read (the TARDIS's planets can have their own).

## Core

`api`: `Season` (year fraction from midwinter, the season and its third, how summery -1..1) and `SeasonProvider`
(`Providers.season(level, pos)`), so the TARDIS mod and others ask the same question. `lotr`: `season/Seasons`
answers it for Middle-earth from the calendar (`progress/Calendar.yearFraction`), with all numbers in
`data/lotr_port/season/settings.json` (season boundaries, snow and melt temperatures, colour steps) and the client
looks in `assets/lotr_port/season/colours.json`. `/lotr_season` says the season; ops can jump to one.

## Status

Slice 1 (2026-12-01): the season core (`api` `Season`/`SeasonProvider`, `season/Seasons`, `/lotr_season`), snow
and ice from the model's temperature with the thaw, seasonal grass and leaf colours, the seasonal grade
(`lotr/docs/seasons.md`). Two weather fixes it needed: seas take the nearby land's temperature (the far north was
wet and overcast all winter) and high ground is as cold as its height (the Misty Mountains' peaks were 8 C at a
midsummer noon, so their snow would have melted every summer). GameTests `SeasonTests`, `theFarNorthIsDry`; all 284
pass. Seen headless in the Shire through the year, plain and under Complementary (autumn's gold leaves show
strongest under the pack). LOTR's own leaf blocks (fruit trees, mallorns) are drawn from their textures, not the
biome's foliage colour, so they don't change yet: slice 2. Winter snow not yet seen in a client (the Shire's
midwinter noon was 5 C).

Slice 2 (2026-12-01): every LOTR leaf block and its fallen leaves tinted by season (kinds as data; mallorns gold
till spring, seen headless), falling leaves in autumn, light snow up to 2.5 C when the fall is light, rain and snow
drawn by intensity, the thaw checked headless. Time travel: the weather is deterministic (seeded per step, commands
logged, exact saves, keyframes) and rebuilt for a traveller's tick, the date of any tick comes from a clock history,
so a traveller sees that moment's season and weather (`lotr/docs/weather.md`); GameTests `WeatherReplayTests`. All
288 GameTests pass.

2026-12-01: winter grass by climate (dead where winters are cold, greener on humid coasts, straw in dry summers;
the server's climate map), blizzards (snow driven by wind, blowing snow in deep cold; the Misty Mountains and
Forodwaith boosted; freezing those caught out), and the wind near the ground from the map's heights (crests, hollows,
passes and gorges as wind tunnels, summits in the free flow) (`lotr/docs/weather.md`, `lotr/docs/seasons.md`).

2026-12-02: a living winter: continental winters (the Shire snowy), snow cover to full blocks and beyond with a
degree-day thaw, body temperature (felt temperature from the model, wind chill by exposure raycasts, wetness, water,
heat sources; armour insulation by LOTR set; hypothermia and heat stroke), the wind's push on exposed players, deep
snow slowing (`lotr/docs/temperature.md`). 
2026-12-02: avalanches; weather as a progression gate: deadly only in the danger zones (Misty Mountains, Harad
deserts, Mount Doom), elsewhere hunger and a maximum-health penalty (`lotr/docs/temperature.md`).

2026-12-02: the seasons by latitude (weaker toward the equator, turned round south of it: other worlds and a moved
`shire_latitude`; the default map runs 60 N to 6 N), fronts that bring their air (the warm sector, the cold air
behind), Mordor's climate as data, rain inland (humid land's evaporation, afternoon showers, lows that last over land)
and a climate report plotted by `tools/climate/plot_climate.py` (`lotr/docs/weather.md`). GameTests `ClimateTests`.

Next: Rohan's rain shadow; bare deciduous trees in winter (a bare-branch model by season), blossom in spring, crops by season, the Serene
Seasons bridge.
