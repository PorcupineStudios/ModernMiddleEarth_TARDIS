# Atmosphere, visual effects and terrain rules (2026-11-30)

Nora (2026-11-30), after the list of terrain and atmosphere ideas for immersion and variety: "Avoid structures for now,
do everything else and hone in on atmosphere and creating visual effects system that is built with shaders in mind
(you can choose a shader if you want to use it as a base or use its hooks)".

## Visual effects: built for both pipelines

What exists (2026-11-16 to 11-25): region looks (`client/Atmosphere`, `assets/<ns>/atmosphere/*.json`: fog distance
and colour, a screen filter, a colour grade), the grade pass (`client/ColorGrade`, drawn over Iris packs too), the
sky (`client/MiddleEarthSky`), Iris detection (`compat/iris/IrisCompat`), and shader block aliases so packs wave LOTR's
plants (`client/ShaderAliases`).

**No shader pack as a base.** With a pack on, Iris replaces the whole render pipeline with the pack's programs, so an
effect written into one pack only works with that pack, and the packs' licences restrict shipping modified copies.
Instead every effect is fed through what Iris already passes to any pack, and our own shader does only what a pack
would do itself (so it steps aside when one is on):

| Layer | Without a pack | With an Iris pack |
|---|---|---|
| Fog, storms (`client/Atmosphere`) | vanilla fog distance and colour | the same values reach the pack as its `fogColor`, `fogStart`, `fogEnd` uniforms, but Complementary ignores them in the overworld (`shader-visuals.md`) |
| Valley mist, light shafts (`client/vfx/VfxPost`, `shaders/core/vfx.*`) | depth-based height mist and sun shafts after the world | off (packs draw their own volumetrics); the mist is folded into the vanilla fog instead |
| Particles (`client/vfx/*Particle`, `Emitters`) | data-driven emitters: mist wisps, waterfall spray, fireflies, falling leaves, pollen, sand, embers, steam | drawn by the pack's particle program and lit by it; the glowing ones are full-bright so packs bloom them |
| Aurora (`client/vfx/Aurora`) | curtains in the northern night sky | drawn in the sky stage with vanilla's textured shader, which packs shade as sky |
| Colour grade (`ColorGrade`) | after the world | over the pack's frame (as before) |
| Biome climate (biome JSON temperature, downfall, precipitation) | vanilla rain and snow | packs' wetness, snow and puddles read it |
| Block aliases (`ShaderAliases`) | none | LOTR plants wave, light blocks glow as their vanilla look-alikes |

All of it is data: each atmosphere file gets a `vfx` block (mist, particles, storm, aurora, shafts, wind). Client config
(Mods > Config) turns each layer off; `atmosphere.reduceMotion` calms the moving ones.

## Terrain rules (no structures)

Seeded per world unless they are a named place. In order:
1. Treeline and altitude zones on every range: forest, stunted trees, alpine meadow, scree, snow.
2. The Emyn Muil: a seeded labyrinth of cracks.
3. Barrow mounds on the Barrow-downs; lone hills in Rohan.
4. Mesas, buttes and dry wadis in Harad.
5. Gorgoroth's pits and steaming vents; craters on Dagorlad.
6. Cairns and white stones on trails; fords where paths cross rivers.
7. Landmark shapes beyond Rivendell's valley (lone hill, lake with falls) for Weathertop, Rauros and Nen Hithoel,
   Edoras' hill and Dunharrow's switchbacks, Helm's Deep's gorge (terrain only, buildings later).

Each lands with a GameTest on the map or a world-check step, and previews.

## Status (2026-11-30)

Done (notes: `lotr/docs/sky-and-atmosphere.md`, `lotr/docs/worldgen-terrain.md`):
- The effects system: particles and their sprites, emitters and sensors (waterfall spray and mist, lava embers, vent
  steam), the wind, storms through the fog, valley mist and sun shafts (vanilla pipeline; folded into the fog with a
  pack), the aurora; region data for Rivendell, Lothlorien, the Shire, the forests, Mirkwood, the marshes, the
  Barrow-downs, Mordor, Harad, Rohan, Gondor, Ithilien, Lindon, the jungle, Angmar, the far north and the high ranges.
- Terrain rules 1-5 and the barrows, stone rings, cairns and vents of 6: the treeline with stunted shrubs, alpine
  meadows and scree; the Emyn Muil's labyrinth; Rohan's lone hills; Harad's mesas and buttes; Gorgoroth's pits and
  Dagorlad's craters.
- Weathertop needs nothing new: it is one of LOTR's single peaks already (map.json `mountains`, 24128, -960).

Still to do:
- Fords where paths cross rivers (roads data) and white stones on the trail from the East Road to Rivendell's path.
- Landmark shapes for Rauros and Nen Hithoel (a waterfall on the Anduin needs the river above sea level upstream),
  Edoras' hill and Dunharrow's switchbacks, Helm's Deep's gorge.
- Waterfall mist under shader packs (packs draw particles, so spray shows; the depth mist does not).
- Checking the effects with an Iris pack in game (the compat paths were written for it, not run).
- What packs make of each effect, and the plan to make the regions show under them: `docs/plans/shader-visuals.md`.
