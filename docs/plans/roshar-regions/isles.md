# The uncharted isles (first pass 2026-12-15)

Biome: `uncharted_isles`. These are the mod's own small archipelagos scattered across the far oceans
(`tools/roshar_globe_gen.py`), so that a voyage round the world has landfalls.

## Canon (paraphrased; Fandom: Origin of Storms, Ocean of Origins, Uvara, Roshar, Rockbud)
- Nobody has sailed to the Origin of Storms in the east and come back. Being at sea in a highstorm means death
  (The Way of Kings 12 and 16).
- Legends tell of an inhabited island out there. In Derethil's tale (The Way of Kings 57), the Uvara islands ring a
  great whirlpool in the western Endless Ocean.
- Brandon has said there is something on the far side of the world, but that it is mostly empty ocean. So the isles
  stay small, not continents.
- Prickletac is a canon colony plant that grows like coral, each generation on the dead shells of the last.

## Guesses
These are lands no person has touched, where shell-life grows unchecked under the full force of storms fresh from the
Origin. They have:
- squat, thick-footed spirebud colonies, built the way prickletac grows (each generation on the last one's dead
  shells), with living pink tips, in a mauve kind and a rarer ochre one;
- thick rockbud fields and vinebuds on grey stone;
- a clear sea sky.

## New worldgen pieces
- Feature `stormlight_archive:spire_colony` (`world/SpireColonyFeature`): clustered columns with braced feet, branches
  that turn upward, and a tip on every top.
- Blocks: `spirebud`, `spirebud_ochre`, `spirebud_tip`. Their textures are recoloured from Pixel Perfection CE's horn
  and tube coral.

## Not built yet
- The Uvara isles round the whirlpool. The archipelagos are random, so if they are wanted, that spot needs special
  handling in the globe generator.
- Any trace of the legendary inhabited isle toward the Origin.

## Canon review (2026-12-15)
A separate agent checked the design against the Fandom wiki. It found no direct conflicts. It did point out that isles
facing the Origin take fresh storms at full force, so the colonies were made squat with thick, braced feet (they were
4-10 tall, now 3-7). It also suggested framing them as prickletac-like growth, and adding the Uvara caveat and the
"mostly ocean" limit, which are above.

## Pass 109 (2026-12-22): barnaclebuds
- Ours (no canon plant is named for these isles): `barnaclebud`, a clump of small ribbed shell cones on the bare sea
  rock of every Uncharted isles biome (`barnaclebuds`, 36 tries a patch, about 1 in 4 chunks). Each cone opens a fringe
  of feeding fronds in calm air and clamps its lid shut before a storm, like Roshar's rockbuds pulling in.
- Texture drawn by the export (`_draw_barnaclebud`), recoloured over Pixel Perfection CE grass (CC BY-SA).
- GameTest `barnaclebudsClingToSeaRock`. Close-up: regions/kr_barnaclebud_close_b.jpg (devscripts/barnaclebud_shots.txt).

## Sub-biome: Uncharted rock pools (pass 121, 2026-12-22)
- Ours: canon says nothing of these isles. Bare sea rock pocked with pools that the storms refill.
- `uncharted_rock_pools` (weight 18): a pool in nearly every chunk (`uncharted_tide_pools`, the Iri pond feature),
  barnaclebuds thick (`barnaclebuds_thick`, 12 patches a chunk), no spirebuds, smooth basalt over 25% of the ground.
  Portrait: regions/kr_biome_uncharted_rock_pools_s.jpg (the surface-relative camera tp fails out here, so the
  devscript uses an absolute height).
