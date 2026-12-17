# The ink map

The pack's one world map (key M), in the API so every mod and every dimension shares it. It replaces JourneyMap and
Xaero's: a dimension's painted map (Middle-earth's, Roshar's) with the chunks the player has explored drawn block by
block over it, in an ink-on-parchment style that a world, a resource pack or a player can change. Plan and later
slices: `docs/plans/ink-map.md`.

## How it fits together

```
the world's facts            the look                      on screen
-----------------            --------                      ---------
client/map/ChunkScanner  ->  map/ink/MapRegion (per world, per dimension, saved)
                             map/ink/TileShader  <-  InkStyle (assets/<ns>/map_styles/*.json)
                             client/map/MapTiles (textures)
client/map/MapAtlas (painted sheet, labels)  ---------->   client/map/InkMapScreen
client/map/MapLayer (+ InkMarking)           ---------->   (atlas, fog, tiles, layers, legend)
server: map/MapRules (fog, operators, hidden layers) -->
```

- **What is mapped** is only what this client has seen: `ChunkScanner` reads each chunk as it arrives (a few a tick,
  config `map.chunksPerTick`) and the chunks round the player again every few seconds, so building shows. Per column
  it keeps the surface height, the top block's colour (its top face's texture averaged and tinted as the game tints
  it, so any mod's blocks and resource packs come out right), the water depth, the biome and the block.
- **Saved per world only**, never per style: `<game dir>/ringbearer_map/<world>/<dimension>/r.<x>.<z>.dat`, one file
  per 512 x 512 blocks, NBT with a `dataVersion` (`MapRegion`). `<world>` is the save's folder in single player and the
  server's address in multiplayer. Waypoints and death points: `ringbearer_map/<world>/waypoints.json`.
- **Drawn per style**: `TileShader` turns a region into a picture (Xaero-style 3D slope light, JourneyMap-style
  two-pass slope shading, height depth, ambient occlusion, cast shadows from a low sun, washed water that deepens, ink
  where the ground steps, paper showing through with grain, a faint chunk grid). It is pure, so it runs on the map's
  worker thread and in unit tests (`api/src/test/.../map/ink/InkMapTest`).

## Fog of war (server config)

`config/ringbearer_api-common.toml`, read by the server and sent to each player (`MapRules`):

| Setting | Values |
|---|---|
| `map.fog` | `FULL`: land the player hasn't explored is black. `SEMI` (default): the painted map shows everywhere, the block view only where the player has been. `NONE`: no fog. |
| `map.operatorsSeeAll` | Operators get no fog (default true). Showing chunks the server generated that the operator never visited is a later slice. |
| `map.deathPoints` | How many of the latest deaths the map keeps (default 5, 0 keeps none). |

## Earning the map later

Everything is free today. `map/MapAccess` is the hook: a mod `gate`s a layer id and adds a `Rule` (for example: only
a player who carries a map, or a stormwarden, sees the `weather` layer; a server config can allow everyone). The
server sends each player the gated layers they may not see; the legend leaves them out. Gating `MapAccess.MAP` hides
the whole map ("You have no map of this place").

## Styles

Client resources `assets/<ns>/map_styles/<name>.json`; F3+T reloads them. Every field is optional and a style names
only what it changes over its `"parent"` (objects merge key by key, anything else replaces). The base is
`ringbearer_api:ink` (`api/src/main/resources/assets/ringbearer_api/map_styles/ink.json`, every field with its
meaning in `map/ink/InkStyle`):

```json
{
  "parent": "ringbearer_api:ink",
  "paper": { "color": "#dfe8ee", "blend": 0.25 },
  "ink": { "line": "#24323e" },
  "water": { "tint": "#9fb8c8" },
  "washes": { "#minecraft:is_ocean": "#7c98aa@0.3", "minecraft:snowy_plains": "#ffffff@0.2" },
  "concepts": { "waypoint": "starwars:beacon" }
}
```

Which style draws a dimension: the player's choice (the map's pen button, or client config `map.style`), else the
world's own (`MapAtlas.style()`), else `ringbearer_api:ink`.

## Adding to the map

- **A painted map for a dimension**: implement `client/map/MapAtlas` (sheet texture and size in map units, blocks
  per unit, origin, wrapping, labels, zoom range, hover text, teleport) and `MapAtlases.register` it from your client
  entry. Roshar's: `stormlight_archive/.../client/RosharAtlas`.
- **A layer** (roads, borders, a mod's overlay): implement `client/map/MapLayer` and `MapLayers.register` it. It draws
  with a `MapContext` (the camera, the style, `ctx.mark(...)`) and may add hover lines. To let a server hide it, use the
  same id with `MapAccess.gate`.
- **An ink marking** (a new way to draw a thing): `InkMarkings.register(id, (ctx, concept, x, y, colour, rotation) ->
  ...)`, then point a style's `"concepts"` at it. Its settings come from the style's `"markings": {"<id>": {...}}`
  (`ctx.settings(id)`). Built-ins: `pin` (waypoints), `cross` (deaths), `arrow`, `face` (the player), `dot` (places).
- **Opening it**: the map key asks the server; a mod's `MapProvider` opens its own screen, and where none fits the
  server sends `OpenInkMap`. A mod can open the ink map itself with `InkMapScreen.open(dimension)` (Roshar does, after
  its server packet).

## Using it

Drag or WASD to move, scroll to zoom (at the cursor), right-click to add a waypoint (type a name, Enter) or to remove
the waypoint or death point under the cursor, the gear button (or O) opens the map's options (JourneyMap-style
categories that open and close, each with Reset: layers on and off, style, the map screen, how fast the map fills in,
and what the server allows; kept in `ringbearer_api-map-client.toml`), T (rebindable) teleports to
the cursor where the map allows it, M or Esc closes.
