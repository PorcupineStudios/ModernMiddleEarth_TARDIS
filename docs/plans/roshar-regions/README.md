# Roshar, region by region (started 2026-12-15)

Aaron's standing loop (2026-12-15): design every region of Roshar in turn from canon, filling gaps with educated
guesses that differ from the other regions; textures from free texture packs, block models adapted from free 3D models
(custom only as a last resort); every design checked against canon by a separate reviewer. Land stays flat for now
(Aaron 2026-12-10), so no region changes terrain heights.

Each region's doc marks what is **canon** (with where it comes from) and what is a **guess**, lists the blocks and
features it adds, and ends with the canon review's findings and what was changed for them.

## Sources
- The Stormlight Archive Fandom wiki (stormlightarchive.fandom.com, read through its API) and Reactor/Tor.com's
  ecology articles. Coppermind turns automated readers away (a Cloudflare check), so it isn't read directly.
- Nothing is quoted from the books: canon details are paraphrased.

## Assets
- Textures: recoloured from Pixel Perfection CE (CC BY-SA 4.0) and Minetest Game (CC BY-SA 3.0),
  `stormlight_archive/tools/third_party/`.
- Block models: free 3D models (CC0 so far) voxelized by `stormlight_archive/tools/mesh_to_block.py`, kept in
  `tools/third_party/models/`.
- Everything is credited in `assets/stormlight_archive/credits.md` (written by the export).

## Regions
| Region | Biomes | Branch | Status |
|---|---|---|---|
| [The Purelake](purelake.md) | `purelake`, `purelake_shores` | `claude/roshar-region-purelake` | First pass 2026-12-15 |
| [Shinovar](shinovar.md) | `shinovar` | `claude/roshar-region-shinovar` (stacked on the Purelake) | First pass 2026-12-15 |
| [The Reshi Isles](reshi.md) | `reshi_isles`, `reshi_coast` | `claude/roshar-region-reshi` (stacked on Shinovar) | First pass 2026-12-15 |
| [The Frostlands](frostlands.md) | `frostlands` | `claude/roshar-region-frostlands` (stacked on the Reshi Isles) | First pass 2026-12-15 |
| [Alethkar and the Unclaimed Hills](alethkar.md) | `alethkar`, `unclaimed_hills` | `claude/roshar-region-alethkar` (stacked on the Frostlands) | First pass 2026-12-15 |
| [The Horneater Peaks](horneater.md) | `horneater_peaks`, `horneater_foothills` | `claude/roshar-region-horneater` (stacked on Alethkar) | First pass 2026-12-15 |
| [Thaylenah](thaylenah.md) | `thaylen_highlands`, `thaylen_peaks` | `claude/roshar-region-thaylenah` (stacked on the Horneater Peaks) | First pass 2026-12-15 |
| [Jah Keved](jahkeved.md) | `jah_keved` | `claude/roshar-region-jahkeved` (stacked on Thaylenah) | First pass 2026-12-15 |
| [Herdaz](herdaz.md) | `herdaz_crags` | `claude/roshar-region-herdaz` (stacked on Jah Keved) | First pass 2026-12-15 |
| [Kharbranth](kharbranth.md) | `kharbranth_cliffs` | `claude/roshar-region-kharbranth` (stacked on Herdaz) | First pass 2026-12-15; city redesign plan: [kharbranth-redesign.md](kharbranth-redesign.md) |
| [Rira](rira.md) | `rira_woods` | `claude/roshar-region-rira` (stacked on Kharbranth) | First pass 2026-12-15 |
| [Babatharnam](babatharnam.md) | `babatharnam_jungle` | `claude/roshar-region-babatharnam` (stacked on Rira) | First pass 2026-12-15 |
| [Iri](iri.md) | `iri_plains` | `claude/roshar-region-iri` (stacked on Babatharnam) | First pass 2026-12-15 |
| [Aimia](aimia.md) | `aimia` | `claude/roshar-region-aimia` (stacked on Iri) | First pass 2026-12-15 |
| [Natanatan](natanatan.md) | `natanatan` | `claude/roshar-region-natanatan` (stacked on Aimia) | First pass 2026-12-15 |
| [The Storm Barrens](stormbarrens.md) | `storm_barrens` | `claude/roshar-region-stormbarrens` (stacked on Natanatan) | First pass 2026-12-15 |
| [The mountains of Ur](urithiru.md) | `urithiru_peaks`, `urithiru_foothills` | `claude/roshar-region-urithiru` (stacked on the Storm Barrens) | First pass 2026-12-15 |
| [The Misted Mountains](misted.md) | `misted_mountains`, `misted_foothills` | `claude/roshar-region-misted` (stacked on the mountains of Ur) | First pass 2026-12-15 |
| [Greater Hexi and Marat](hexi.md) | `hexi_highlands`, `marat_steppe` | `claude/roshar-region-highlands` (stacked on the Misted Mountains) | First pass 2026-12-15 |
| [The central and northern highlands](highlands.md) | `central_highlands`, `northern_highlands` | `claude/roshar-region-highlands` (same branch as Hexi and Marat) | First pass 2026-12-15 |
| [Steen](steen.md) | `steen_coast` | `claude/roshar-region-steen` (stacked on the highlands) | First pass 2026-12-15 |
| [The uncharted isles](isles.md) | `uncharted_isles` | `claude/roshar-region-isles` (stacked on Steen) | First pass 2026-12-15 |
| [Makabak: Azir, Tashikk, Emul](makabak.md) | `azir_scrubland`, `makabak_plains`, `emul_rocklands` | `claude/roshar-region-makabak` (stacked on the isles) | Refined 2026-12-15 |
| [The seas and the polar ice](seas.md) | `shallow_sea`, `ocean`, `pack_ice`, `polar_ice_sheet` | `claude/roshar-region-seas` (stacked on Makabak) | First pass 2026-12-15 |
| [Shadesmar's land](shadesmar.md) | Shadesmar's obsidian biomes | `claude/roshar-region-shadesmar` (stacked on the seas) | First pass 2026-12-15 |

Ground and plant colours follow one set of rules in every region: [colours.md](colours.md).

## Checks
`RegionTests` (GameTest): on a patch of each region's ground built in the test world, every new feature is placed and
must leave its blocks.
