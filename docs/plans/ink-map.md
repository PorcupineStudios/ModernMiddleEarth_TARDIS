# Ink map (2026-12-17)

One map system for the whole pack, in the API, replacing JourneyMap and Xaero's. Design discussion with Aaron and the
mockups: the Claude Doc "Ink map system: themes, layers and markings"
(https://claude.ai/artifact/XzfmF7dWUmHiAWirQkgfkP). How to use what is built: `api/docs/ink-map.md`.

## Aaron's decisions

- The engine lives in the API; it must stay theme-agnostic (Middle-earth, Roshar, later Hoth or Tatooine), easy to add
  ink markings to, and easy to restyle.
- Roads, realm borders and colonies are universal (every dimension), so they are API layers, not theme layers. Roads
  live in the API and Ring Realms references them.
- Tiles are cached per world only; the style is applied when drawing.
- Day one: waypoints and death points. Plan an underground view, don't build it yet. No minimap (a compass for now).
- Fog of war is a server config: full fog (unexplored is black), semi fog (the painted map everywhere, the block view
  only where you have been), and operators' full map of every chunk the server has generated.
- The map is free for now but built so it can be earned later (an item or skill; a stormwarden for forecasts).
- The weather layer shows the current weather for now; later forecasts need a stormwarden, with a server config to
  allow them for everyone.
- The world picks the style; players may choose another; uploading their own themes may come later.

## Slices

| Slice | What | Status |
|---|---|---|
| 1 | Engine: chunk scanner, per-world region store, tile shading, one style (`ringbearer_api:ink`), style packs with inheritance, layers and ink markings, fog modes, waypoints and death points, the map screen; Roshar's and Shadesmar's painted maps moved onto it | Built 2026-12-17 |
| 2 | Operators' full map: the server sends chunks it has generated that the operator never visited (read from region files on the server, budgeted) | Not started |
| 3 | Weather layer: the API weather model's storms, fronts and wind drawn as ink (the mockup's `weather.py` markings), current weather only; `MapAccess` gate ready for a stormwarden | Not started |
| 4 | Roads, borders, colonies: an API road geometry provider (LOTR `road/RoadWorks`, Ring Realms' trade routes reference it), territory borders, colony markers | Not started |
| 5 | Middle-earth: LOTR's painted map and labels as a `MapAtlas` instead of LOTR's own screen | Not started |
| 6 | Compass HUD; underground view (scan a slice below the player's y in caves and the Nether) | Planned only |
| 1b | Globes and star systems (Aaron 2026-12-17: "work universally with future mods like Star Wars and Star Trek"): zoom out from the flat map to a planet's globe, then to its system as an orrery; click a planet to go in. From code (`MapSystems`, TARDIS planets and systems) or JSON (`assets/<ns>/map_systems`); Roshar is a globe in the Rosharan system | Built 2026-12-17 |
| 1c | Outer Wilds-style system view (Aaron 2026-12-20): the orrery tilted, turned and tipped by dragging, names on hover, stations as their own kind, heights off the plane; a flat galaxy chart above it for hyperdrives (stars, lanes, regions; `MapGalaxies`, `assets/<ns>/map_galaxies`); Roshar in a small Cosmere chart | Built 2026-12-20 |
| 8 | Space, later: ships and stations from code shown live in the system view (positions that move, not only orbits), lanes that need a drive or a chart to show (a `MapAccess` gate), plotting a jump from the galaxy chart for mods that have hyperdrives | Planned only |
| 7 | More styles (Roshar's own, a Hoth survey look), players' own style packs | Not started |

## Done-when for slice 1

- A new world's map fills in as chunks load and keeps what was seen after leaving and coming back (region files).
- Each fog mode draws as described; operators see no fog when `map.operatorsSeeAll` is on.
- Waypoints can be added and removed; deaths leave death points, only the latest `map.deathPoints` kept.
- A style file with a parent changes only what it names (unit test), and F3+T reloads styles.
- Roshar's map opens on the ink map with its labels, the Shattered Plains layer, biome hover and the teleport key.
- Tests: `api` JUnit `InkMapTest` (styles, inheritance, camera, region save, shading); stormlight GameTest
  `inkMapRulesFollowTheConfigAndGates` (server rules, gates, packet).

## Open questions

- How a map is earned (an item in the hand, a cartographer's skill) once that slice comes.
- Whether players' uploaded styles are shared by the server (sent to clients) or stay client-side.
