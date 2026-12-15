# The Storm Barrens (first pass 2026-12-15)

Biome: `storm_barrens`, the mod's name (not canon) for Roshar's easternmost shore facing the Origin. Before this pass
it was bare smooth basalt.

## Canon (paraphrased)
- Highstorms come from the Origin across the Ocean of Origins, which no one has crossed and come back (TWoK 12, 16);
  they are fiercest in the east and weaken westward, so the east has the hardiest life; the winds leave crumbling
  cliffs and jagged rock (Fandom: Highstorm). The east coast is stripped to rough rock, nearly all life has a shell to
  hide in, and doors and gardens face west (Fandom: Roshar; Coppermind via search: Origin).
- The far eastern Shattered Plains are worn into small plateaus and spindly pillars (TWoK 46). The coast crumbles; Puuli
  keeps his lighthouse Defiance on the cliffs (Oathbringer Interlude 1). Rockbuds that cling to stone eat it after a
  storm, leaving pockmarks; they are deep crimson (TWoK 46).
- In canon there is no separate land beyond old Natanatan; this biome is best read as its outermost coastal strip.

## Guesses (not in canon)
- **Storm ridges**: wind-carved ridges like yardangs, blunt jagged heads to the east and tails to the west.
- **Spindly pillars** of dark rock (after the Plains' pillars).
- **Stonebiters**: our name for the crimson stone-eating rockbuds, in scattered clusters.
- Dark basalt ground, almost no soil or grass, a storm-grey look (kept muted; Natanatan's granite boulders carry the
  Granite Kingdom's name).

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `stonebiter` | plant on rock | Pixel Perfection CE `crimson_roots`, recoloured |

New worldgen feature type `stormlight_archive:storm_ridge` (`world/StormRidgeFeature`): block, length, height and width
in the feature's JSON.

## Features
Storm ridges, pillars; stonebiter clusters.

## Not built yet
Crumbling sea cliffs and Puuli's lighthouse; the map question of whether this strip should exist east of the Plains.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Origin of Storms, Ocean of Origins, Natanatan, New Natanan, Rockbud, Shattered Plains,
Highstorm, Roshar, Puuli, Everstorm) and Coppermind snippets. Fixed: stonebiters were a dense cover in a land canon
calls nearly bare, now scattered clusters; spindly pillars added. Noted: canon has no land beyond old Natanatan (a map
question), and canon names granite for Natanatan; a granite try looked garish, so basalt stays here.
