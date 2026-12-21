# Exposure (shared, 2026-12-18)

How open to the weather a body or a place is, for every world: the wind reaching a player, a roof overhead, the room
they stand in, how far underground. Moved from the LOTR port (`survival/WindExposure`, `survival/Rooms`,
`client/WindPush`, `client/vfx/Emitters.sheltered`) so any mod's survival, weather effects and creatures ask the same
thing. Code: `api/.../exposure/`, the push `api/.../client/WindPush`.

## Asking
- `Exposure.wind(level, entity, u, v, rays, length)`: 0 sheltered to 1 in the open. `rays` short rays cast upwind
  (body to head, fanned a little), the share that reach open air. A wall, a hill or a house upwind shelters; open
  ground, a ridge or a pass doesn't. With a last `roofScan` argument it is also 0 under a roof (below).
- `Exposure.roofed(level, eye, scan)`: no sky above, and a solid block that isn't leaves within `scan` blocks overhead,
  or anything solid higher up still (`covered`, the heightmap: a great hall like Goblin Town). A forest is no roof.
- `Exposure.covered(level, pos)`, `Exposure.open(level, pos)`: the heightmap checks (follow each block placed,
  unlike sky light).
- All of these take a `Level`, so they work the same on the server and the client.

## Rooms
`Rooms.of(serverPlayer)` (cached, rescanned on moving or every `rescan_ticks`) or `Rooms.scan(level, pos)`: the air
round the head flood-filled through every block air passes, up to `max_volume` and `max_radius`. A `Room` says
whether it is outdoors (`open`), its volume, walls, leaks, roofless columns, its walls' insulation, the heat sources'
power in it and its `shelter` (0-1, from its leaks' share of its bounds). Then:
- `Rooms.pull(room)`: how far the room draws the air toward a sheltered temperature (shelter and walls).
- `Rooms.heat(room)`: the warmth its fires give all of it (C).
- `Rooms.underground(level, head)`: 0-1, rock overhead times how shut in by the earth (`enclosed`): any cave, mine or
  Moria, however large, which the flood fill gives up on.
- `Rooms.heatPower`: what a block gives as a heat source (heat x radius). The mod that owns body temperature sets it
  (the LOTR port, from its `temperature/heat_sources.json`); without one, rooms have no heat.

Data `data/<ns>/ringbearer/exposure/rooms.json`, every namespace's file merged (`data/MergedJsonLoader`: the API's
first, then the others by namespace; objects key by key, lists joined, numbers replaced). The API's file has every
number and the vanilla walls and leaky blocks; a mod adds its own blocks (`lotr_port` adds thatch, reed, wattle and
its bars). The keys are explained in the file's `comment` and in `lotr/docs/temperature.md` (Rooms).

## The wind's push (client)
`client/WindPush`: above `from` m/s the wind where the player stands (`ClientWeather.wind`) pushes them downwind by
`k` x the excess squared, times `Exposure.wind` (none under a roof) and gusts; sneaking braces, in the air more, in
water less, at most `max` blocks/tick each tick. Every world on the simulated weather gets it. Client resources
`assets/<ns>/ringbearer/weather/wind_push.json`, merged as above; `worlds_off` lists dimensions whose mod pushes
players its own way. CLIENT config `weather.windPush` (`ringbearer_api-weather-client.toml`; was the LOTR port's
`survival.windPush`).

## What stays in the mods
- Body temperature, insulation and heat sources: the LOTR port (`survival/BodyTemperature`).
- Roshar's storm shadow map (`stormlight_archive/.../weather/shelter/StormShelter`): one lee line per column swept
  from the east for the highstorm, and the highstorm's own push. It is built for one wind from one side and kept up
  to date on block changes; if another world needs a storm from a fixed side, it can move here.

## Tests
GameTests in the LOTR port (`SurvivalTests`: a wall's shelter, sealed, fenced, holed and roofless rooms, wool and
glass walls, a fire's room heat, underground under a thick roof and in rock) run against the API's code. JUnit
`MergedJsonLoaderTest` checks the merge and `Rooms.glob`.
