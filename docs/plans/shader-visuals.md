# Regional visuals under shader packs: research and plan (2026-11-30)

Nora (2026-11-30): "Research how other mods do biome/region specific shader-compatible visuals. I want advanced
impactful visuals". Follows `docs/plans/atmosphere-and-terrain.md` (the effects system built for both pipelines).

## What a shader pack does with a mod's visuals

Checked in the Iris 1.8.12 (NeoForge 1.21.1) jar and in Complementary Reimagined r5.10's files, not only in docs.

- Iris swaps every vanilla render type for the pack's program of the same stage: particles go to the pack's particle
  program, things drawn while the level renderer draws the sky to `gbuffers_skybasic`/`skytextured` (stage
  `CUSTOM_SKY` for a mod's sky), anything drawn inside `LevelRenderer.renderSnowAndRain` (stage `RAIN_SNOW`, which
  NeoForge's `DimensionSpecialEffects.renderSnowAndRain` runs in) to `gbuffers_weather`. A mod's own core shader is not
  run through the pack (our `VfxPost` already steps aside).
- Biome uniforms Iris gives every pack: `biome`, `biome_category`, `biome_precipitation`, `rainfall`, `temperature`.
  - `biome` knows vanilla biomes only: a mixin on vanilla's `Biomes` fills `BiomeUniforms.getBiomeMap()` (public,
    static), and `IrisDefines` turns that map into the `BIOME_<NAME>` defines. A modded biome reads as 0.
  - `biome_category` comes from vanilla biome tags, first match wins: `has_structure/village_snowy` ICY, `is_hill`
    EXTREME_HILLS, `is_taiga`, `is_ocean`, `is_jungle`, `is_forest`, `is_badlands` MESA, `is_nether`, `is_end`,
    `is_beach`, `has_structure/desert_pyramid` DESERT, `is_river`, `has_closer_water_fog` SWAMP,
    `plays_underwater_music` UNDERGROUND, `without_zombie_sieges` MUSHROOM, `is_mountain`; anything else PLAINS. It
    is cached on the biome object.
  - `biome_precipitation` is `getPrecipitationAt(player)`, so it follows our biome JSON's `has_precipitation` and
    temperature, with height.
- `dimension.properties`: Complementary maps `*` to `world0`, so Middle-earth as its own dimension is shaded as the
  overworld. A pack with a `dimension.properties` and no `*` would use its base folder.
- Complementary in the overworld:
  - Ignores vanilla `fogStart`/`fogEnd`/`fogColor` (it uses `fogColor` only underwater and in the Nether) and builds
    its own fog. So our storm fog and the mist folded into the vanilla fog do not show under it (the plan's earlier
    table said packs "that use vanilla fog follow them": Complementary is not one).
  - Tints its sky with vanilla `skyColor`, which is the biome's `sky_color`.
  - `inDry`/`inRainy`/`inSnowy` from `biome_precipitation` drive its own biome weather (`SPECIAL_BIOME_WEATHER`):
    in rain, a thick dust fog and stronger light shafts in dry biomes, a white-out in snowy ones.
  - Draws its own aurora in snowy biomes near full moon (`AURORA_CONDITION` 3).
  - Draws a mod's textured sky (our aurora) as "custom sky", colour squared, so dimmer.
  - Lights weather sheets and keeps their colour (rain or snow told apart by brightness).
- Complementary's licence (1.8): a modpack may not change it in any way (1.2c); a modified copy may be shared only
  under another name and looking noticeably different (1.3). So we never ship or write a patched Complementary.

## How other mods do it

| Approach | Mods | What they do | With packs |
|---|---|---|---|
| Particles only | Particle Rain, Immersive Storms | sandstorms, fog, wind, rain and snow as vanilla-type particles | particles work everywhere; Particle Rain says Iris gives particles no PBR and its fog particles' custom shading failed in some versions; Immersive Storms says its fog will not work with most packs |
| Patch a copy of the pack at launch | Iris Caves (Alex's Caves), Euphoria Patches, Colorwheel Patcher | Iris Caves writes `<pack>_iriscaves` with `lib/misc/alexCavesBiomes.glsl`, detects the cave biome and the boss in Java; full set on Complementary with Euphoria Patches, a lighter one on BSL, Bliss and Solas, others untouched | works, but per pack, and needs the pack makers' permission (Euphoria Patches is Complementary's own add-on) |
| Resource-pack shader add-ons | Supplemental Patches (MIT) | mixins into Iris internals: `BiomeUniforms.addBiomeUniforms` adds a `moddedBiome` uniform, `IrisDefines.createIrisReplacements` adds `MOD_<modid>` and `MOD_BIOME_<path>`; per-mod Java-fed uniforms (`yungSandstorm`, `scorchfulSandstorm`, Enhanced Celestials' `moonColor`); uniforms and GLSL come from resource packs (`uniforms/*.json` with `code` and `conditions`) and are patched into Euphoria Patches | Complementary with Euphoria Patches only; modded biomes need a shader reload after joining (datapack biomes are known only then) |
| Pack made for the mod | Simple Clouds with "Iris/Oculus for Simple Clouds" | the clouds and storms work only in packs the author adapts (Atmospheric Shaders) | one pack |
| Lighting through a library | Veil with Iris Veil Compat / Veil Iris Lights Compat (Create: Aeronautics) | separate compat mods render Veil's lights in Iris packs | per library |
| Custom sky | Twilight Forest | its skybox breaks some packs; players disable it with a datapack | avoid custom sky geometry the pack can't read |
| Far terrain | Distant Horizons | LODs to the horizon; `IDhApiWorldGenerator` lets a mod generate them (`generateChunks` for VANILLA_CHUNKS, or API chunks); Complementary has Distant Horizons paths | works with DH-aware packs |
| PBR | LabPBR resource packs (e.g. Fyxe's PBR Addons for modded blocks) | `_n`/`_s` maps beside a texture; static files | every PBR pack |

## What we do (most impact for the work first)

Every pack, no pack code:
1. **Climate that matches the storms.** Complementary's own dust fog and white-out start from `biome_precipitation`,
   so a storm land must have the matching climate: sand and ash with no precipitation, snow with snow at the storm's
   height. Today it rains (so packs show rain, not dust) in `harad_mountains`, `lostladen`, `far_harad_arid` and
   `_hills` under the sand storm, and in the Angmar lowlands under the snow storm. Fix in the converter; a GameTest
   checks each storm kind against its biomes' precipitation.
2. **Region skies through the biome's `sky_color`**, which Complementary tints its sky with: Mordor's brown-red,
   the Dead Marshes' green-grey, Mirkwood's and Angmar's dark, Lorien's gold. Where a look only tints the sky in our
   renderer today, the colour moves into the biome.
3. **Middle-earth biomes in Iris's biome system.** A compat class, loaded only with Iris, puts each `lotr_port` biome
   key into `BiomeUniforms.getBiomeMap()` (ids from 2000) before the pack loads, so `biome` reads them and Iris
   defines `BIOME_MORDOR`, `BIOME_RIVENDELL`... for any pack's `shaders.properties`; and sets each biome's category
   (data: mountains EXTREME_HILLS or MOUNTAIN, marshes SWAMP, deserts DESERT, the far north ICY) on Iris's per-biome
   cache, so it needs no structure tags. Iris internals, not its API: guarded by a version check and a try/catch that
   turns it off.
4. **Storms drawn as weather.** In storm lands `DimensionSpecialEffects.renderSnowAndRain` draws sand, ash or driving
   snow sheets (our textures) instead of rain. Iris hands them to the pack's weather program, which lights and fogs
   them, so storms look like storms in every pack, not only as particles.
5. **Waterfall mist as particles.** Big, slow, translucent mist particles at each fall's foot and along tall falls
   (packs draw particles), replacing the depth mist there under a pack.
6. **More shader aliases** (`client/ShaderAliases`): every LOTR light block, glowing plant and ore glows as its vanilla
   look-alike; mallorn and other leaves and plants wave; ice and glass-like blocks get the pack's translucency.
7. **Distant Horizons LODs from the map.** An `IDhApiWorldGenerator` that fills LOD columns straight from
   `MiddleEarthMap` (height, biome, surface) instead of generating chunks: the Misty Mountains, Mount Doom and the White
   Mountains on the horizon, under Complementary's DH support. The largest single change to how Middle-earth looks.

Optional, for Complementary players (pack code, through the pack makers' own add-on route):
8. **A Middle-earth add-on for Supplemental Patches** (MIT, rides on Euphoria Patches): custom uniforms written on the
   `BIOME_*` ids of 3 (`inMordor`, `inLorien`, `inRivendell`, `inDeadMarshes`, `inMirkwood`) and GLSL for Mordor's
   red-black sky and ash haze, Lorien's golden light, Rivendell's valley haze, the Dead Marshes' green fog, Mirkwood's
   gloom; plus uniforms our mod feeds from Java the same way Supplemental Patches does (`lotrMist`, `lotrStorm`,
   `lotrStormKind`, `lotrWind`, `lotrAurora`), so the region data drives the pack's volumetrics.
9. **PBR maps made at runtime** from the player's LOTR textures (`client/LegacyComposer`): normals from height by
   luminance, specular by material (metal, polished stone, ice), offered as `_n`/`_s` resources. To try on a few
   blocks first: Iris must pick up runtime resources the way it picks up a resource pack's.

Not doing: writing or shipping a patched Complementary (its licence), our own core shaders under a pack (not run),
effects that live only in vanilla fog (Complementary ignores it in the overworld; they are drawn as a haze instead).

## Status (2026-11-30)

Built and checked in the headless client (xvfb, software GL; `lotr/devscripts/vfx_shots_iris.txt` and
`vfx_shots_storm.txt` run plain and with `-Piris`, Complementary Reimagined r5.10):
- 1: storms only where the biome's weather is theirs (`Emitters.fits`, GameTest `stormsHaveTheirWeather`). Under
  Complementary the Harad sandstorm shows the pack's own dust fog with our blown sand.
- 3: 211 Middle-earth biomes get Iris ids from 2000 (Rivendell 2176) before the pack's defines are built, the 8
  whose names vanilla has are left out, and 219 get their category; Complementary compiled with the extra defines.
  Reading the list through the class loader matters: Iris loads its first pack before the mod list exists.
- 4: sand and ash sheets in the weather stage (`StormSheets`); plain they read as a driving storm (default `sheet`
  0.3 after a first try at 0.8 made a solid wall); under Complementary its own dust fog is what shows.
- 5: mist wisps under a pack (`Emitters.packMist`); 6: lights and glass aliased (2097 states filled under
  Complementary, with the plants).
- What Complementary does with the rest: Rivendell shades well by day and at dawn; the night is dark and misty, the
  fireflies too small to read at that distance; our valley mist and storm fog don't show (as the research said).

GameTests: all 247 pass (the terrain rule tests in their own batch); the world check passed.

2026-12-01 (Nora: "make the mod more compatible with shaders, not just the new stuff. I noticed that mordor isnt as
dark with shaders on, make sure the vibes stick with or without shaders"): what lived only in vanilla fog (the region
looks' fog, storm fog, the weather model's fog) is now also drawn as a haze over the pack's frame by the colour grade,
thickest at the horizon from the camera's pitch, no depth needed; looks have a `pack` block (extra grade under a pack,
haze) and the dark lands use it; thick ash dims the day the same way with or without a pack; rainbows and lightning
are drawn over the pack's frame only where the sky shows (`SkyMask`: the world's depth copied at the end of the
level); Distant Horizons' far fog is told to close in with the vanilla fog (`compat/dh`, not yet seen working on a
real GPU) (`lotr/docs/sky-and-atmosphere.md`, `lotr/docs/weather.md`).

Next: 7 (Distant Horizons LODs from the map), 2 (region skies in the biomes), 8 (the Supplemental Patches add-on,
now possible on the BIOME_ ids), 9 (runtime PBR maps).
