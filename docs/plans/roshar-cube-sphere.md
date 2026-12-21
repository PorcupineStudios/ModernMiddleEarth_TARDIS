# Roshar on a cube-sphere (2026-12-21)

Aaron 2026-12-21: "build it and keep it compatible with the space map", after asking for the cube method instead of a
barrier or a flip over the poles. Built on branch `claude/roshar-cube-sphere` (on top of the flat-Shadesmar work).

## What it is
The planet is laid on the six faces of a cube (`world/CubeSphere`), equi-angular: a face coordinate is an angle `a, b`
in [-45, 45] degrees from the face's middle, and the point on the planet is `normalize(n + tan(a) e + tan(b) s)`
(`n` the face's normal, `e` its east axis, `s` its south axis). Equal steps of angle are near-equal distances on the
planet, at most about 1.4 times apart, so nothing stretches without limit at the poles as on a latitude-longitude map.

The cube stands on the planet's axis. Faces 0 to 3 go round the equator, face k's middle at longitude
`face0_lon_deg + 90 k` (`cube.face0_lon_deg` in `roshar_map.json`, -12). Face 4 is the north pole's, face 5 the south
pole's. Face 0 is the one both poles' faces join, so all four of its edges run straight on in the world; -12 was
chosen by scanning the height map for the least land near the edges that move players: 2.8% of the land lies within
3000 blocks of one (8.2% at 67, the first guess), and face 0 holds 41% of it (Azir to Jah Keved and the south coast).
Kholinar is on face 1, just east of face 0.

## How it lies in the world (`world/RosharGlobe`)
A cross: faces 3, 0, 1, 2 in a row west to east, face 4 directly north of face 0, face 5 directly south of it.
Where land still lies within 3000 blocks of an edge that moves players (the same scan): the Frostlands, eastern Jah
Keved and southern Alethkar (face 1 with face 5, south of Kholinar's meridian; the Shattered Plains' southern rim just
reaches it), and the uncharted isles in the far north (face 4 with face 2). Each
face is `circumference / 4` = 65,536 blocks square; a block is `1 / radius` radians of face angle, so on the row
world x is exactly longitude, as on the old flat map (the weather model, highstorm walls and the seam keep their x).
Kholinar is world 0, 0. The whole world repeats every circumference in x (the row loops; `WorldWrap` moves players
across the old seam in the far ocean as before).

- **Edges that meet in the world** (along the row, and face 0 with both poles' faces) run straight on: same ground
  either side.
- **Edges that meet nothing** (the poles' faces with faces 1, 2 and 3): past them a column shows the nearest face's
  plane carried on (`RosharGlobe.owner`, `point`), so the land looks right from a distance. A player more than
  `SEAM_MARGIN` (1 block) past such an edge is moved onto the face the ground belongs to (`seamMove`), on the same
  ground, turned so they keep their heading (the turn is the step east carried over; at most ~16 degrees off near
  corners, where faces' scales differ). Their mount and passengers go with them.

## What uses it
Every reader of Roshar positions moved onto it (Aaron's rule: refactor everything that used the old systems):
- `RosharMap`: `mapAt(x, z)` and `blockAt(mx, mz)` replace `mapX`/`mapZ`/`blockX`/`blockZ`; biomes and heights by
  the column's point on the planet; hills noise read in 3D on the sphere (`SphereNoise`, seamless everywhere;
  `PeriodicNoise` stays for Shadesmar). `globe()` for lon/lat, faces and seams.
- `RosharRivers`: rivers are lines on the planet, resampled every 16 blocks along it, each sample laid on every face
  whose plane reaches it; a column looks only at the line as laid on the face that owns it. Lookup cells in a sparse
  map.
- `ShatteredPlains`: centre from `blockAt` (on face 1, with Kholinar).
- `ShadesmarMap.toShadesmar`/`toRoshar` (the one mapping between the realms): map pixels through `mapAt`/`blockAt`;
  Shadesmar itself is unchanged (flat cartogram of the latitude-longitude map).
- Weather: the model stays on the flat map (`RosharWeather.Adapter`, model blocks = map pixels from Kholinar's times
  64). The API's `WeatherMap` got `toModel(x, z)` and `toWorldVector(x, z, u, v)` (identity by default, so
  Middle-earth is unchanged); `Weathers`' lookups by level and position use them, and the storms and cloud map sent
  for the sky are moved back round the player. On the row, model x is world x.
- The map screen (`client/MapScreen`), `MapNet`, `/stormlight where` (now shows latitude, longitude and the face).
- `tools/export_mod_data.py` `cube_block`: city and site positions (Yeddaw, Vedenar, Thaylen City, Azimir, Kasitor,
  Urithiru, Kharbranth, Akinah, the Shin monasteries...) from their map pixels through the same projection;
  `CubeSphereTest.theExportPlacesAsTheGameDoes` holds a few values so the two copies stay in step.
- Removed: the pole flip (`WorldWrap.overPole`, `RosharMap.northPoleZ`/`southPoleZ`, `poles` in the map json).

## Tests
- JUnit `CubeSphereTest`: Kholinar is the origin; one block either side of every edge that meets in the world is one
  block apart on the planet; 20,000 random points have one place and come back; 20,000 seam moves land on the same
  ground, on a face, not moved straight back, heading kept; the export's numbers match.
- GameTest `WorldTests.theWorldRepeatsOnceRound` (with `rosharIsACubeSphere`): heights match across face 0's edges,
  moves past faces 1-3's edges land on the same ground, the poles are on their faces.

## Known limits (not built)
- Builds near an edge that meets nothing are not mirrored onto the far side (as at the seam).
- Near the cube's eight corners three faces meet with 270 degrees round the corner in the world: the two carried-on
  planes meet along a diagonal there, with a visible join in the ground, and land near the corner can show twice
  in the carried-on ground (south of the Frostlands both faces carry the Shattered Plains on; see `roshar_cube.png`).
- The storm shadow sweep (`LeeField`) runs along world +x: right on the row, only roughly east on the poles' faces.
  Highstorm visuals use model z; on the row they line up, on the poles' faces (the Frostlands' south coast) roughly.
- Entities other than players (and their mounts) are not moved over edges that meet nothing.
- Devscripts (`devscripts/*.txt`) still teleport to old coordinates for places off the equator; re-aim them with
  `/stormlight where` or the map.
- The ink map (PR 264) draws Roshar's globe and flat map from a latitude-longitude rectangle; it needs a projection
  hook (`lonLat(x, z)`, `block(lon, lat)`) that `RosharAtlas` fills from `RosharMap.globe()`. Whichever merges second
  carries it.
- Existing Roshar worlds: chunks already generated keep the old layout; new chunks follow the cube. Start a new world.

## The painted map laid out as the world
`textures/gui/map/roshar_cube.png` (2560 x 1920) is the painted map resampled into world layout over one period of
the cube (`cube.net` in `roshar_map.json`: x from the seam, -161228.8, one circumference wide; z from the north
face's top, -117290.4, three faces tall). Ground past the faces' edges, which players only see from a distance, is
faded towards paper. It repeats every circumference in x like the world, so a flat world map can draw it under its
block tiles with a plain x wrap. Made by `cube_net_image` in the export.
