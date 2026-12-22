# Thaylenah (first pass 2026-12-15)

Biomes: `thaylen_highlands` (the islands' grey highlands) and `thaylen_peaks` (their mountains). Before this pass both
were plain andesite and stone.

## Canon (paraphrased)
- An island kingdom in Roshar's southeast: three main islands and many islets, the largest several times the size of
  the rest and home to most people, cut off from the Frostlands by Longbrow's Straits, with lighthouses along them
  (Thaylenah; Oathbringer Interlude 1; Coppermind via search).
- Cold, called frigid by others, though Thaylens find it pleasantly cool; the big island's interior is mountains running
  down to tall cliffs on its north coast (Coppermind via search).
- Highstorms reach it weak: Thaylen City had only known the mildest storm winds, which is why so much of it, the Loft
  Wards and the docks especially, could be wood; the Everstorm, coming over open ocean from the west, smashed it
  (Oathbringer 58).
- Thaylen City, on the west coast with its back to a mountain like Kharbranth, was famed for art, trade and fine marble;
  a squat wall runs from the sea cliffs to the foothills, stepped wards climb behind it to the Royal Ward and its ten
  domed temples (Oathbringer 58-59). Klna, further east, builds ships (Coppermind via search).

## Guesses (not in canon)
- **Thaylen marble**: white with soft grey veins (canon names fine marble, not its colour). Boulders of it on the
  highlands, and the peaks' own rock.
- **Mastwood**: tall straight trees, 9-14 blocks, grey bark and narrow crowns of blue-green needles, in groves with a
  few lone trees, sparse on the peaks. No Thaylen tree is named; a wooden city and a shipbuilding people need timber,
  and mild storms let a tall tree stand. Nothing else in Roshar has this shape.
- **Fingermoss** (muted pink-violet tendrils) and **frillbloom** (orange fans): canon Rosharan plants (TWoK 49, 57;
  WoR 12) not placed in Thaylenah by the books; here because gentle storms suit soft, showy growth.
- Grey andesite ground with stonegrass, rockbuds and vinebuds; colours of fog, sky and water; snow on the peaks (cold
  climate, temperature 0.0 there, 0.2 in the highlands).

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `thaylen_marble` | stone | ambientCG `Marble006` (CC0), downscaled to 16 px, inverted, recoloured |
| `mastwood_log` | log | Pixel Perfection CE `spruce_log` and `spruce_log_top`, recoloured |
| `mastwood_needles` | leaves | Pixel Perfection CE `spruce_leaves`, recoloured |
| `fingermoss` | plant on rock | Pixel Perfection CE `bubble_coral`, recoloured |
| `frillbloom` | plant on rock | Pixel Perfection CE `fern`, recoloured |

No free 3D model fitted these (all are flat crosses or full blocks), so none was adapted.

## Features
Highlands: marble boulders; mastwood groves (where a broad noise is high) and lone mastwoods; fingermoss, frillbloom,
rockbuds and vinebuds. Peaks: lone mastwoods and light snow.

## Not built yet
Islands, straits and north-coast cliffs (the map and flat terrain decide them for now); Thaylen City (second pass below) and
Klna (lighthouses and shipwrights' villages: second pass below); (frillbloom and fingermoss pulling in when touched: built in a second pass below); santhids and skyeels at sea.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Thaylenah, Thaylen City, Longbrow's Straits, Flora of Roshar, Battle of Thaylen Field)
and Coppermind snippets. No built item contradicts canon; marble and mild storms are canon. One mismatch in spirit,
fixed: the climate is cold, not merely cool and misty, so both biomes got colder. Islands, cliffs, lighthouses and Klna
noted for later; the guesses above are labelled as such.

- Second pass (claude/roshar-pass2-retract): fingermoss, frillbloom and knobweed pull in when a player walks into them (block state `drawn`, a low tight model) and open again 1.5-3 s later. Canon: Rosharan plants draw in at a touch or a footstep (frillblooms fold shut, fingermoss pulls back; TWoK). Knobweed doing the same is a guess.

- Second pass (claude/roshar-pass2-thaylen-coast): the Thaylen coast (feature `thaylen_harbours`, `ThaylenHarbourFeature`, about 1 in 30 coastal Thaylen highland chunks; shared shore helpers in `world/Shore`). Canon: storms reach Thaylenah weak, so Thaylen City could build so much in wood, the docks and the Loft Wards especially (Oathbringer 58); Klna builds ships (Coppermind via search); lighthouses stand along Longbrow's Straits (Oathbringer Interlude 1). Ours, two kinds: a shipwrights' village of two two-storey timber houses (birch plank walls on mastwood posts, glazed windows, pitched dark-oak roofs with a loft under them, doors to the sea), a plank pier on posts, and a ship's hull on the slip, its landward half planked and its seaward half still bare ribs; or, one time in three, a tall slender lighthouse of Thaylen marble, about 21 high, with a sphere lamp in an open gallery under a pointed cap, made to contrast with the squat lighthouses of the storm-beaten east. Timber and pitched roofs are rare on Roshar elsewhere in the mod (a design choice, not canon: canon has wooden stilt houses in Yeddaw's immigrant quarter, Edgedancer 4), and the tall lighthouses follow Puuli's paintings of sleek, fashionable lighthouses along Longbrow's Straits (Oathbringer Interlude 1). Shots: `devscripts/thaylen_harbour_shots.txt` (two villages that generated by themselves; the lighthouse is checked by the GameTest).

## Second pass (claude/roshar-pass2-thaylen-city)
Thaylen City as one city-scale feature (`stormlight_archive:thaylen_city`, `world/ThaylenCityFeature`), on the coast
north of its map label (the generated map puts the label inland), on the east shore of a bay.
- Canon (paraphrased; Oathbringer 58, 59 and 120, TWoK 33): a port with its back to a mountain for shelter; a wide,
  squat wall to the west, from the cliffs to the foothills, with the Low Ward's modest stone buildings at its foot,
  which came through the Everstorm, and beyond the wall, on a small western peninsula, the wooden docks (warehouses,
  taverns, shops), swept away completely; the raised Ancient Ward near the middle, shaped by rock
  carved long ago; step-like Loft Wards behind it, many of their buildings wooden; the Royal Ward at the top with
  palaces, mansions and the ten temples of the Heralds (high domes where glyphward smoke pools before leaking out of
  a hole, great braziers); the Oathgate platform on the Royal Ward's northern edge near the sea cliffs, made a sculpture
  garden whose statues are mostly toppled; the city's plan follows a four-pointed star cymatic pattern (TWoK 33, the
  plate Kabsal uses); fine marble; hundreds of buildings fallen in, rubble slid down onto the tiers below.
- Built: marble terraces climbing east in six tiers (3 blocks each), curving back at their ends, cut into the
  ground and built up from it, their faces marble with calcite edges, stair lanes every 40 blocks; the Ancient Ward as
  a raised four-pointed star; the wall (8 deep, 7 high, crenellated) with a gate; ruined piers of posts and broken
  decks wherever the sea lies beyond the wall; timber houses (birch, mastwood posts, hipped dark roofs) on the lower
  tiers and marble mansions on the Royal Ward, about a third of the Loft Wards' fallen into stumps and rubble, the
  Low Ward whole; ten domed temples with a
  smoke hole and a burning brazier; the Oathgate platform with an inlaid ring, its control building and a ring of
  statues, most toppled, placed as far
  north on the Royal Ward's edge as the land reaches (read from the map).
- Guesses: the terraces as built steps on flat land (canon has a mountainside), the star shape of the Ancient Ward
  (canon's star is the whole city's plan),
  the sizes, the temples' layout in two rows, the house style. The map's sea lies north of the city, so the docks
  sit only at its north-west corner where the bay reaches past the wall.
- Not built: palaces, the temples' carvings and statues, the Simulacrum of Paralet, the mountain behind.
- Test: `RegionTests.thaylenCityClimbsToTheRoyalWard` (a 100-block copy: wall, ten braziers, domes, the Oathgate's
  inlay, doors, fallen houses, pier posts, terraces climbing east).

## Rime heath (pass 97, 2026-12-22)
`thaylen_rime_heath` is the Thaylen highlands' third sub-biome. Canon says Thaylenah is cold, frigid to outsiders; the
heath itself is ours. There is no mastwood and no frillbloom. Marble boulders are thick (`marble_boulders_thick`) and
carry rime on their faces (`rimefrost_heath`, the Frostlands' rimefrost allowed on marble, andesite and calcite). Pale
calcite covers 30% of the ground. Portrait at (-14832, 26976), added to devscripts/biome_portraits_7.txt:
/mnt/project-files/stormlight/regions/kr_biome_thaylen_rime_heath_s.jpg. Not checked yet: what the brown patches in the
shot are. (Checked in pass 98: they are crem, which the Thaylen highlands lay over 25% of their ground by design.)

## Sub-biome: Thaylen vine ledges (pass 137, 2026-12-22)
- Ours. Canon: Thaylenah is cold, steep, wet island country; vinebuds are a canon Rosharan plant.
- `thaylen_vine_ledges` (weight 16): vinebuds in every chunk (`vinebuds_ledges`, count 5), mossy cobblestone over 20%,
  no mastwood or frillbloom. Portrait: regions/kr_biome_thaylen_vine_ledges_s.jpg.
- The highlands', moss downs' and rime heath's portraits had moved out of their biomes; all moved and re-shot.

## Lanternwort (pass 171, ours)
A storm-proof plant for the mastwood forest floor: a short dark stalk holding up an open oval cage of curved red-orange ribs; before a storm the ribs clamp together into a hard closed pod. Patches of 40 tries, three a chunk. Block stormlight_archive:lanternwort (RockPlantBlock), drawn texture, GameTest lanternwortsLightTheMastwoodFloor. Shots: /mnt/project-files/stormlight/regions/kr_lanternwort_close_b.jpg, kr_lanternwort_field_b.jpg
