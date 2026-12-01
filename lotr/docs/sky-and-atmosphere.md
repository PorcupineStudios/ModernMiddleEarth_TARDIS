# Forest floor, fog, colour grading and sky

_Part of the LOTR port's notes, moved here from `lotr/CLAUDE.md` on 2026-11-27 (its index says which file covers what). Add new notes here, not there._

## Forest floor, fog, colour grading and sky (World generation)
- Forest floor (`ForestFloorFeature`, LOTRBiomeDecorator): fallen leaves (trees / 2 a chunk), leaf bushes (trees / 3),
  rotten logs (`logsPerChunk`); ferns and tall grass where LOTR had them. Foggy biomes (tag `lotr_port:foggy`, LOTR's
  biomeColors foggy) get a client fog (entry `atmosphere/foggy.json`). Region looks (2026-11-16, `client/Atmosphere`): fog distance, fog colour and a screen filter per biome from `assets/lotr_port/atmosphere/*.json` (biome ids, `#tags`, `prefix*`; highest `priority` wins; F3+T reloads); client config `atmosphere.*` toggles and scales them. Screenshot scripts: `lotr/run/mt.txt`,
  `converter/run/client/shots3.txt` (the shot runner gives night vision; `goto ... floor` = ground under trees).
- Colour grading (2026-11-16, `client/ColorGrade`, shader `shaders/core/grade.*`): each atmosphere file's `grade`
  (offsets: saturation, contrast, warmth, brightness, vignette, bloom) runs as a post pass after the world, eased with
  the region look; `atmosphere/middle_earth.json` (priority -100) is the base look for every lotr_port biome. Config
  `atmosphere.grading`. Dark-land effects (grain, colour fringes, heat shimmer, edge blur), the One Ring's
  wraith-world and drawing over Iris shader packs (2026-11-25): **read `lotr/docs/ring-and-looks.md`**.
- Sky (2026-11-16, `client/MiddleEarthSky`, dimension type effects `lotr_port:middle_earth`): LOTR's sun (half-size 10),
  8-phase moon, painted night sky (3x2 cube maps `textures/environment/middle_earth/night_<n>`, one per night) and
  Earendil near the sun at dusk and dawn; vanilla sky colour, sunrise glow and clouds. Config `sky.enabled`.
  Night-box face orientation is a guess from LOTR's renderer, not checked in game.

## Visual effects (2026-11-30, `client/vfx`; plan `docs/plans/atmosphere-and-terrain.md`)
Nora: "hone in on atmosphere and creating visual effects system that is built with shaders in mind". No shader pack
is used as a base: with a pack on, Iris replaces the whole pipeline, so an effect written into one pack works only
with that pack (and the packs' licences restrict shipping modified copies). Each effect goes through what Iris already
hands every pack, and our own shader does only what packs do themselves, stepping aside when one is on:
- **Data**: each atmosphere file may have a `vfx` block (`client/vfx/VfxSpec`): `mist` (`density` a block, `top` y or
  `top_above_sea`, `falloff`, `color`, `times` = strength at night, dawn, day, dusk), `particles` (emitters: `type`,
  `rate` a second, `place` air/ground/canopy/low, `radius`, `height`, `when`, `weather`, `colors`, `strength`),
  `storm` (what rain becomes: `kind` sand/snow/ash, `fog_end`, `color`, `particles`, `wind`), `aurora`, `shafts`,
  `wind`. Every look whose biomes match adds its effects (highest priority's mist and storm first); a file with
  `"layer": "vfx"` only adds effects and never replaces a region's fog and grade (`autumn_woods`, `river_mist`,
  `far_north`, `high_mountains`, `gorgoroth`).
- **Particles** (`vfx/VfxParticles`, registered both sides; `client/vfx/VfxParticle`, one class, a behaviour a kind):
  mist wisps, spray, fireflies, leaves, sand, embers, steam, pollen; sprites drawn by `converter/vfx_sprites.py` (our
  own art, `textures/particle/`). Translucent sheet, so packs draw and light them; fireflies and embers full-bright, so
  packs bloom them. `Emitters` (client tick): the region's emitters, the storm's particles blown upwind of the player,
  and sensors: the foot of every falling water column within 32 blocks (spray, more for taller falls, and mist: where
  Rivendell's falls land), lava at the surface (embers), magma (steam: Gorgoroth's vents). A slow turning wind with
  gusts carries the light ones.
- **Mist and sun shafts** (`client/vfx/VfxPost`, `shaders/core/vfx.*`): after the world, before the grade, only without
  a pack: height fog integrated along each pixel's ray from the depth buffer (16 jittered steps; thick under `top`,
  thinning over `falloff`), lit by the hour; sun shafts as a radial blur of the sky mask toward the sun. With a pack on,
  `Storms` folds the mist into the vanilla fog (which Iris gives the pack as `fogStart`/`fogEnd`/`fogColor`, though
  Complementary ignores it above ground), and `Emitters.packMist` shows it as mist wisps on the low ground, which packs
  draw: the mist's `pack_wisps` a second (default 24) by its strength at the hour.
- **Storms** (`client/vfx/Storms`): rain in a land with a `storm` closes the fog to its `fog_end` in its colour while
  `Emitters` blows its particles: sandstorms in the Harad deserts, blizzards on the high ranges and in the far north,
  ash in Mordor. A storm starts only where the biome's own weather is its kind (`Emitters.fits`: sand and ash where it
  never rains, a blizzard where it snows at that height), because shader packs make their own dust fog and white-out
  from the biome's precipitation; elsewhere rain stays rain (GameTest `stormsHaveTheirWeather`). Sand and ash are also
  drawn as weather sheets (`client/vfx/StormSheets`, from `MiddleEarthSky.renderSnowAndRain`, textures by
  `converter/vfx_sprites.py`) in the columns without rain, inside the level renderer's weather stage, so a shader pack
  lights and fogs them as its weather; the storm's `sheet` (0-1, default 0.3) sets how thick.
- **Aurora** (`client/vfx/Aurora`, drawn by `MiddleEarthSky` after the night sky, fixed to the north): three curtains,
  green fading to violet, waving and drifting; its texture made at runtime from noise. Strength: the region's `aurora`
  or the latitude (from block z -32000, full by -58000), at night in clear weather. Drawn with vanilla's textured sky
  shader, which packs shade as sky.
- Client config (Mods > Config): `vfx.particles` (0-2), `vfx.falls`, `vfx.mist`, `vfx.shafts`, `vfx.aurora`,
  `vfx.storms`; `atmosphere.reduceMotion` stills the aurora.
- Shader-pack hooks, for pack makers: the vanilla fog (region fog, storms, folded mist), `rainStrength`/`wetness` (vanilla
  rain), the biomes' climate (temperature, downfall, precipitation in each biome JSON), block aliases
  (`client/ShaderAliases`: LOTR plants wave as their vanilla look-alikes, its torches, chandeliers, glowing ores and
  fires glow as a vanilla light of their colour, its glass is vanilla glass), particles drawn and lit by the pack.
  With Iris, Middle-earth's biomes have Iris biome ids from 2000 (`compat/iris/IrisBiomes`, put in right before a
  pack's defines are built by `mixin/iris/IrisBiomeDefinesMixin`), so a pack can test `biome == BIOME_RIVENDELL`
  (biomes whose name a vanilla one has, `ocean`, `river`, `taiga`..., are left out), and Iris categories
  (`biome_category`) from `shaders/biome_categories.json` (`converter/shader_biomes.py`), set on joining a world (a
  pack's `shaders.properties` custom uniforms can use the ids too). Complementary ignores the vanilla fog in the
  overworld (its own fog; its sky follows the biome's `sky_color`, its dust fog and white-out the biome's
  precipitation): research and plan in `docs/plans/shader-visuals.md`.
- Checked in a headless client (`devscripts/vfx_shots*.txt`, xvfb, software GL; NeoForge's warning about the LOTR jar
  in mods/ needs a click past, `xdotool`): Rivendell's valley mist at dawn, its night under the mist, the mist lifting by
  mid-morning. The far places need long waits (the integrated server makes their chunks slowly).
- **Region looks under shader packs** (2026-12-01; Nora: "mordor isnt as dark with shaders on, make sure the vibes
  stick with or without shaders"). Packs draw their own fog and ignore vanilla's distance and colour, and a land like
  Mordor is dark mostly by its close brown fog, so under a pack it lost it. Now the colour grade (drawn over the
  pack's finished frame) also draws a **haze** in the look's fog colour, a fake distance fog with no depth: thickest at
  the horizon (worked out from the camera's pitch and field of view), thinning down the screen toward the player's
  feet (further down the closer the look's `fog_end`) and a little up the sky, dimmed at night with the sky
  (`client/PackLook`, `assets/<ns>/shader_packs.json`). Each look's haze comes from its fog (`fog_color_strength` x
  (1 - `fog_end`) x `haze_from_fog`) unless its `pack` block sets `haze` / `haze_color`; the `pack` block's `grade`
  adds offsets only under a pack, easing to `grade_night` of it at night (packs are dark at night themselves): the
  dark lands use it (Mordor brightness -0.32 and haze 0.6, Mirkwood, Morgul, the Dead Marshes, Isengard, Angmar, the
  Old Forest, Fangorn). None underground (by the sky light where the camera is). Storm fog (sandstorms, ash storms) and the weather model's fog, which go
  through vanilla fog too, are drawn into the same haze (`client/vfx/Storms.packHaze`; `storm_haze`, `fog_haze`).
- **The morning date** (2026-12-01, as LOTR did): when a new day dawns in Middle-earth (and on joining) the Shire
  Reckoning date (`progress/Calendar.describe`) fades in near the top of the screen and away (`client/DateSplash`;
  timing, size, colour in `assets/<ns>/hud/date_splash.json`; client config `hud.dateSplash`).
- **Distant Horizons** (2026-12-01, `compat/dh`, compiled against DH's API, `dh_version`; dev runs load DH with
  `-Pdh`): DH draws its far terrain past the vanilla view with its own fog, so where a look, a storm or the weather
  model's fog closes the vanilla fog in (Mordor), the land beyond showed clear. `DhFog` reads the vanilla fog's final
  distance each frame and, while it ends short of the view, `DhBridge` has DH's far fog end at the same distance in
  the world's fog colour through DH's config API (overrides that are cleared, giving the player's settings back, once
  the fog opens). DH also turns the vanilla fog off by default, which took every look's fog away with it; while the
  fog is closed in it is kept on. DH's fog distances are shares of the vanilla view (1.0 its nearest edge), not of
  DH's own distance. Client config `compat.distantHorizonsFog`. Run headless with DH 3.3.3 (`devscripts/dh_shots.txt`,
  `-Pdh`): DH accepts every override and they are given back on open land (`[dh]` log lines), but on software GL the
  LODs in Mordor still drew without fog (and vanilla chunks never meshed), so whether DH draws its fog with them is
  not yet seen; check on a real GPU.
