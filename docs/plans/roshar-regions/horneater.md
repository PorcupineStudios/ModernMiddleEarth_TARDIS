# The Horneater Peaks (first pass 2026-12-15)

Biomes: `horneater_peaks` and `horneater_foothills`, within Jah Keved near Vedenar.

## Canon (paraphrased)
- High mountains inside Jah Keved but independent of it, home of the Unkalaki (Horneaters); near Vedenar (TWoK 46).
- The rock is untainted slate in dark greys: the peaks rise above where crem builds up (Word of Brandon).
- Rock says the peaks are warm; Sigzil says hot springs warm them, each peak's top fallen in to a crater holding a
  large lake of warm water, "emerald pools"; Rock insists each peak has its own small ocean, waters of life, and outsiders
  must not touch them (WoR 46). The warmth makes a pocket of livable land round each lake, with grass and fruit trees
  that wouldn't grow so high; beyond are freezing cold and ice fields left by the storms (WoR 46; Coppermind via search).
  Unkalaki towns ring the lakes, each peak under its own nuatoma (WoR 46, TWoK 23); in Kaladin's storm vision villages
  cluster near vents giving off steam or lava (TWoK 46). Cultivation's perpendicularity is there (Oathbringer 89, 93, 97).
- Rock remembers a land of extremes: bitter ice, powdery snow, boiling heat and blessed humidity (Oathbringer 37).
- A river flows from the peaks to Vedenar on the southern coast (Fandom wiki, Vedenar).

## Guesses (not in canon)
- **Horneater slate** is the peaks' ground and rock; no crem on the peaks at all (canon), snow above y 150 (as other
  peaks).
- **Emerald lakes**: rare warm lakes 15-25 blocks across sunk into the slate, their water deep emerald (the biomes'
  water colour), never frozen (the biome is warm enough), ringed with moss, with magma **steam vents** in the ground near
  them. Not one per peak in a crater: the land stays flat for now, so they are scattered. Not hot to the touch yet.
- **Ice fields** of packed and blue ice in patches on the snow and slate, away from the warmth by chance only.
- **Powder snow** drifts here and there for the "powdery snow".
- Foothills: tuff with slate boulders, stonegrass, sparse rockbuds, mossy pools' edges.
- Humid (downfall 0.8).

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `horneater_slate` | stone | Minetest Game `default_stone`, recoloured dark grey |

## Features
Peaks: emerald pools (lakes step), slate boulders (local), pool moss and powder snow (vegetation). Foothills: slate
boulders, rockbuds, pool moss.

## Not built yet
Crater lakes at true summits (terrain stays flat); heat and steam rising; (grass and fruit trees in the warm ring: built in a second pass below); the
perpendicularity; the river to Vedenar; Unkalaki towns on the lake shores.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Horneater Peaks, Unkalaki, Shardpool, Perpendicularity, Vedenar, Jah Keved,
Lunu'anaki, Song, Nuatoma, the TWoK 46 and WoR 46 summaries) and Coppermind snippets. Conflicts, fixed as far as flat
land allows: the pools were small, scattered and could freeze, but canon has a large warm crater lake on each peak,
so they are now rare big lakes that never freeze (biome temperature raised to 0.35) with steam vents beside them;
canon's ice fields beyond the warmth are added. "Shardpool" is a fan term; the perpendicularity is Cultivation's.

- Second pass (claude/roshar-pass2-warm-ring): the warm ring. Canon (WoR 46): the lakes' warmth keeps a pocket of grass and fruit trees that would not grow so high. Thick stonegrass and lakefruit trees now grow only within about eight blocks of an emerald pool. Lakefruit is our own fruit tree, since canon names none: a short grey-barked tree with deep green leaves and plum-coloured fruit hanging under them (Pixel Perfection CE jungle log, oak leaves and sweet berries, recoloured).
- Second pass (claude/roshar-pass2-unkalaki): Unkalaki hamlets (feature `unkalaki_towns`, `UnkalakiTownFeature`, in about 1 in 3 peak chunks that have a warm pool within 12 blocks of their middle). Canon: the peaks are thickly settled at the top, with villages by the vents (TWoK 46) and towns round the warm crater lakes (WoR 46); the rock is untainted dark slate (Word of Brandon). Canon says "towns": ours are the small ones. The pools are holy to the Unkalaki (WoR 46). Our guesses: three to five low domed huts of piled horneater slate, corbelled shut against the cold, ring the pool with their doors toward the water. Each has a cook pot (a water cauldron) and a lantern by the door, for the Horneaters' cooking. Shot: pass2_unkalaki_huts.jpg (the dark domes by the pools).

- Heat rising (pass 23, claude/roshar-pass23-water-spren): steam puffs rise off the water in every Horneater biome (biome tag `warm_water`; spren/NatureSpren STEAM, drawn by client/NatureSprenFx; chance `warm_steam_chance` in assets/stormlight_archive/spren/nature.json).

## Sub-biome: Horneater vent fields (pass 107, 2026-12-22)
- Canon: in Kaladin's storm vision, Unkalaki villages cluster near vents giving off steam or lava (TWoK 46). Vents out
  on the foothills, away from the crater lakes, are our guess.
- `horneater_vent_fields` (weight 18 in the foothills): `foothill_vents`, two clusters a chunk of magma vents set into
  the slate, and scorched tuff over 30% of the ground. Being a foothills variant it is tagged `warm_water`, so its pools
  steam. Portrait: regions/kr_biome_horneater_vent_fields_s.jpg.

## Flaresprig (pass 181, ours)
A storm-proof plant for the Horneater slate ridges: a dark upright stem forking twice, each of its four tips a bright magenta flare; before a storm the forks fold together into one hard prong. Patches of 40 tries, two a chunk. Block stormlight_archive:flaresprig (RockPlantBlock), drawn texture, GameTest flaresprigsForkOnTheSlateRidges. Shots: /mnt/project-files/stormlight/regions/kr_flaresprig_close_b.jpg, kr_flaresprig_field_b.jpg
