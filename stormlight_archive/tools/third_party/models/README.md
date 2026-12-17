# Third-party 3D models

Free 3D models adapted into block models by `../../mesh_to_block.py` (voxelized, recoloured onto a Rosharan ramp,
merged into boxes), run from `../../export_mod_data.py` (table `MESH_BLOCKS`). Only the files used are kept. Every
adapted model is credited in the mod (`assets/stormlight_archive/credits.md`, written by the export).

| Folder | Source | Author | Licence | Files kept |
|---|---|---|---|---|
| `assetquest_pond_kit/` | Free Lowpoly Pond Kit, https://opengameart.org/content/free-lowpoly-pond-kit | Asset Quest (www.assetquest.dev) | CC0 (`Pond_Kit_License.txt`) | `Pebble_2a`, `Water_Lettuce_1` (converted from FBX with `assimp export`), `Pond_Props_BaseColor.png`, `Pond_Plants_Atlas.png` (from the kit's TGA, scaled to 512) |
| `snail_tinyworlds/` | Snail 3D model, https://opengameart.org/content/snail-3d-model | tinyworlds | CC0 | `snail.obj` (from the old ASCII FBX 6.1, which assimp can't read, by a small parser), `snail_color.png` (base colour scaled to 256) |
| `potato_paulo_moises/` | Potato, https://opengameart.org/content/potato | Paulo Moisés | CC0 | `potato.obj`, `potato_texture.png` |

Added for Herdaz (2026-12-15): `assetquest_pond_kit/Pebble_3b_Moss.obj` (converted from the kit's FBX with assimp), the lavis polyp.
