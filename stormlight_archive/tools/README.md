# Map pipeline

Three scripts, run in order. Python 3 with numpy, scipy, Pillow, and trimesh with rtree (for `mesh_to_block.py`,
which the export runs to turn the free 3D models in `third_party/models/` into block models).

```
curl -o locations.json https://raw.githubusercontent.com/jofwu/roshar-map/master/src/store/locations.json
python3 roshar_globe_gen.py globe locations.json 1173      # ~90 s: the globe map, rivers, Shadesmar layers, renders
python3 shadesmar_warp.py globe shadesmar                  # ~30 s: Shadesmar's attention cartogram and warp tables
python3 export_mod_data.py globe shadesmar ..              # the mod's src/generated/resources/
```

- `locations.json` (MIT, The 17th Shard) gives place positions only; it is not committed. Coastlines, regions, ranges
  and islands are hand-placed around those points in `roshar_globe_gen.py` and roughened with seeded noise. Nothing is
  traced from a published map.
- `roshar_globe_gen.py` also writes renders (`roshar_parchment.jpg`, `shadesmar_render.jpg`) and viewer layers; the
  mod uses `roshar_biomes.png`, `roshar_height.png` and `roshar_globe.json`.
- `export_mod_data.py` holds the tuning tables: ground mixes and rock per biome (`GROUND`), hills (`ROUGH`), climate,
  blocks per pixel, sea level, Shadesmar's `hv`. Change them there and re-run; don't edit the generated files.
- The seed (1173) fixes the map. A new seed gives a different coastline wobble, islands and rivers.
- `biome_colours.py` scores every biome's ground and plants against the colour rules
  (`docs/plans/roshar-regions/colours.md`). The export runs it last and fails on a clash; run it alone to list them.
  `vanilla_colours.json` holds the average colours of the vanilla blocks it may meet.
