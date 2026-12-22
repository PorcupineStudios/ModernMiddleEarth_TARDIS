# The mountains of Ur round Urithiru (first pass 2026-12-15)

Biomes: `urithiru_peaks` (calcite under snow) and `urithiru_foothills` (stone). The tower is not part of this pass.

## Canon (paraphrased)
- Urithiru stands in the mountains of Ur, south of the Purelake near Tu Bayla and Emul (WoR 87; Rhythm of War Ars
  Arcanum), on a plateau about 15,000 feet up where the air is thin; storms pass below it (Coppermind via search).
- The peaks are cold, barren and very high, under deep permanent pristine snow, with life only in pockets (Coppermind
  via search: Mountains of Ur). The plateaus at the tower's foot were farmed with the tower's help; as it failed the air
  cooled and plants wilted (Oathbringer 69). Caverns follow a stream down to the Tu Fallia foothills (Oathbringer 53).
  Few rockbuds near the Oathgates, and small ones (WoR).
- The strata, bands of brown, yellow, red, orange and emerald, are in the tower's carved stone, smooth and too hard to
  scratch (Oathbringer 8, 9, 25; Coppermind via search).

## Guesses (not in canon)
- White calcite as the peaks' rock; deep snow drifts (2-6 layers) on them; stone foothills with very sparse rockbuds and
  light snow; deep blue sky and pale fog for the height.
- **Strata stone** blocks in the five canon colours, made for building the tower later; not placed in the wild.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `strata_brown`, `strata_yellow`, `strata_red`, `strata_orange`, `strata_emerald` | stone | Pixel Perfection CE `smooth_stone`, recoloured |

## Features
Peaks: deep snow drifts. Foothills: very sparse rockbuds, light snow.

## Not built yet
The tower and its plateau fields (built in a second pass below); thin air (built below); storms passing below; the caverns to Tu Fallia; the foothills village.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Urithiru) and Coppermind snippets (Urithiru, Mountains of Ur, Windblades). Main
conflict, fixed: the first build put banded strata pillars and boulders in the wild, but canon's strata are the
tower's carved walls, so they were taken out of worldgen (the blocks stay for the tower); rimefrost and crem were taken
off the foothills (no canon for them there) and deep snow put on the peaks.
- Second pass (claude/roshar-pass2-thin-air): thin air (`weather/ThinAir`, tuning `stormlight/thin_air.json`, a reload listener). Canon: lowlanders find Urithiru's air thin and cold, and Rock calls them airsick lowlanders, saying the air below the Peaks makes the brain stop working (WoR 12). Untested note: if Rhythm of War has the awakened tower keeping its air pressure up, the effect should stop inside an awakened Urithiru (the tower isn't built yet). Ours: in Urithiru's peaks, the Misted Mountains and the Thaylen peaks above y 240, sprinting costs extra food. Sprinting ten seconds without a break leaves a player winded (slowness for five seconds); breath comes back twice as fast as it goes. Creative and spectator players are spared. The Horneater Peaks are left out: their people live there, and the warm crater rings are livable. Not built: the cold, the tower itself.
- Second pass (claude/roshar-pass2-urithiru): the tower (feature `urithiru`, `UrithiruFeature`, city-scale at the map's label, world -35180, 14796; listed in `urithiru_foothills`, `urithiru_peaks` and `central_highlands`). Canon (Oathbringer 4, 8, 25; Coppermind via search; paraphrased): ten tiers, each smaller than the one below, which look round from the front but are half circles flat on the east (stormward) side; fields and gardens on the roofs of the wider lower tiers; the bottom tier juts out in plateau-sized sections grooved with old furrows; smooth carved strata of brown, yellow, red, orange and emerald; a shaft as wide as a ballroom up the middle from the first floor to the last, lined with balcony lifts in trenches; many windows and balconies, large glass windows stormward (a fan draft: unconfirmed); the ten Oathgate platforms in a ring on the plateau before the tower, about ten feet high with ramps. Ours: scaled to the world's height (canon's 180 storeys at about 15 feet would be some 800 blocks): base radius 112, ten tiers of 24 blocks (six storeys of 4), each tier's radius stepping down to a third, five round plateau lobes on the bottom tier; hollow storeys with floors, pillars every 10 and sphere lamps; outer walls in 6-block strata bands weighted toward brown and yellow (Aaron's muted look), a row of windows on every storey, glazed bays across the whole flat east face; coarse-dirt furrows on the terraces and lobes (cold, unfarmed), parapets at the edges and battlements on the crown; the shaft open top to bottom, west of the face, with balcony slabs at staggered heights; a levelled stone plaza east with the ten platforms in polished andesite, ramps toward the ring's middle, each with a small round building (canon: a round building with a curved wall, a lock plate and glyph mosaics on the floor, Oathbringer 58; our dome, strata bands and the ramps' direction are guesses) on a light-blue mosaic floor. Numbers in the export (`urithiru`: radius, tiers, tier_height, storey, band, strata order). GameTest `urithiruRisesInTiers` (a small copy); shots: pass2_urithiru*.jpg (devscripts/urithiru_shots.txt; needs renderDistance 18 in run/options.txt). Not built: rooms and corridors, the lifts moving, the library, the crystal pillar, the caverns to Tu Fallia, the mountains melding with the lower tiers (terrain stays flat). Canon check 2026-12-16: tiers, half circles flat on the east (the front is east, so the plaza is right), the plaza ring of ten platforms, the shaft and lifts, the strata colours and the farmed lower tiers confirmed; the plateau-sized furrowed sections not checked; the lower tiers melding into mountains north and south is the main gap (terrain stays flat).

- Pass 67 (claude/roshar-pass67-urithiru-scree): scree below Urithiru.
  - Ours, from canon's high, cold, bare peaks: frost-split rubble fans (feature `scree_gravel`, disks of gravel,
    cobblestone, andesite and tuff, two a chunk) and loose slabs of rock (feature `scree_stones`).
  - They are on all the Urithiru foothills, and thick in the `urithiru_scree` sub-biome (six and five a chunk).
  - Shots kr_urithiru_scree_a.jpg and kr_urithiru_foothills_a.jpg (devscripts/urithiru_scree_shots.txt).

Pass 82 (2026-12-22): rimeknot (ours). It is a fist-sized knot of thick grey-violet leaves, frosted at the tips, that
grows on the high peaks (Urithiru's, Thaylenah's and the Misted Mountains). It takes only bare rock where the wind keeps
the snow off, never the snow itself, and pulls its leaves in tight to sit out the storms. The texture is drawn by
tools/export_mod_data.py. GameTest `rimeknotHoldsToBareRock`. Close-up (the second frame failed to move to the peaks):
/mnt/project-files/stormlight/regions/kr_rimeknot_close_t.jpg.

## Sub-biome: Urithiru glacier tongues (pass 126, 2026-12-22)
- Canon: Urithiru stands among ice-capped peaks where it is always cold. The tongues of ice are our guess.
- `urithiru_glacier_tongues` (weight 18): packed ice over 45% of the ground in long tongues down the slopes; no scree,
  orange stormlichen or leetails. Portrait: regions/kr_biome_urithiru_glacier_tongues_s.jpg.
- Adding it moved the foothills' and scree's portraits out of their biomes; both moved back and re-shot. The snow
  shoulders had no portrait; it has one now.

## Crookstem (pass 182, ours)
A storm-proof plant for the scree below Urithiru: a pale chartreuse stalk rising from a dark foot and bent over at the top into a crook; before a storm the crook curls down into a tight hard coil against the stones. Patches of 40 tries, one a chunk (two crowded the high scree). Block stormlight_archive:crookstem (RockPlantBlock), drawn texture, GameTest crookstemsBendOverTheScree. Shots: /mnt/project-files/stormlight/regions/kr_crookstem_close_b.jpg, kr_crookstem_field_b.jpg
