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

Next (slice 2): LOTR's leaves seasonal (a tint layer or seasonal textures from the player's LOTR textures), bare
deciduous trees in winter, blossom, falling-leaf particles in autumn; then crops by season and the Serene Seasons
bridge.
