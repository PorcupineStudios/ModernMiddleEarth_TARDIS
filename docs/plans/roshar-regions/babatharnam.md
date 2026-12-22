# Babatharnam (first pass 2026-12-15)

Biome: `babatharnam_jungle` (an older id; canon never calls it a jungle). Before this pass it was stone with crem.

## Canon (paraphrased)
- A western country, once part of Sela Tales: the Reshi Sea to the north, Marabethia north-east, the Purelake east,
  Yulay south-east, Rira north-west, mountains south and west (Fandom: Babatharnam, Silver Kingdoms). In the west the
  highstorms come weaker.
- Its trees are peculiar: when a highstorm comes the whole plant, trunk and all, lies down as if hinged (Sigzil,
  TWoK 46). Rock's distant cousin says its snails are very tasty (TWoK 46).
- Babath women show patterns of veins under the skin; the oldest rule, as the Most Ancient (TWoK 46).

## Guesses (not in canon)
- **Hinge trees**: brown-barked trunks of 5-9 blocks hinged at the foot, crowned with a flat umbrella tuft of green
  fronds; dense stands. About one in eight lies flat, whole, crown pressed into a low fan (slow to rise after a storm:
  our idea; canon only has them lie down as a storm comes).
- **Babath snails**: small brown spiral shells on the rock (canon has them only as food).
- Warm humid look, thick stonegrass, dense rockbuds and vinebuds.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `hingetree_log` | log | Pixel Perfection CE `stripped_jungle_log` and its top, recoloured |
| `hingetree_fronds` | leaves | Pixel Perfection CE `jungle_leaves`, recoloured |
| `babath_snail` | small block | 3D model "Snail 3D model" by tinyworlds (CC0, OpenGameArt), its old ASCII FBX read into OBJ by a small script, voxelized and recoloured by `tools/mesh_to_block.py` |

New worldgen feature type `stormlight_archive:hinge_tree` (`world/HingeTreeFeature`): trunk, crown, length range and
lying share all in the feature's JSON.

## Features
Hinge trees (six tries a chunk); rockbud fields, vinebuds, snails.

## Not built yet
Hinge trees folding flat: built in the second pass below;
the Reshi Sea coast, the lake by Rira and the mountains (map); (Panatham: built in pass 63 below) and Sween.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Babatharnam, Marabethia, Yulay, Purelake, Rira, Silver Kingdoms) and Coppermind
snippets. Fixed: the lying trees kept an upright stump, but canon has the whole plant lie down, so they now lie whole;
and fewer lie flat (canon ties lying down to an approaching storm). Snails, the humid look and the jungle id are
labelled guesses.

- Second pass (claude/roshar-pass2-storm-fold): hinge trees fold their leaves for a highstorm. Each leaf block shuts on a random tick in the minutes before the wall (`fold_lead_ticks` in highstorms.json, 3 min) and stays shut while the storm is strong (`fold_intensity`), then opens again. It is a real block state, so every player sees the same and shader packs work. The folded look keeps the darker inner share of the leaf texture.

- Second pass (claude/roshar-pass2-hinge): hinge trees now lie down for real. Each tree stands on a `hingetree_foot` block; in the minutes before a highstorm it lays the whole tree (trunk and crown) flat to the west, the lee, and some time after the storm it raises it again (`hinge_rise_chance` in highstorms.json, slow to rise). A tree only swings where the ground is clear. Trees found lying at worldgen rise after a few minutes unless a storm is near.
- Canon check of the plant passes (2026-12-16): lying flat for a storm is canon (TWoK 46), but canon never names these trees: "hinge tree" is our name. Falling to the west and rising slowly are our guesses.

- Pass 63 (claude/roshar-pass63-panatham): Panatham (feature `panatham`, Rossen Dar's city plan with a new
  `"stilted"` house style).
  - Canon: a city of Babatharnam (map label). The country's trees lie down for storms, and its rulers are the oldest
    (TWoK 46). How the city looks isn't told.
  - Ours: at its map label (-46720, 3014), radius 90, a jungle town of houses on stilts. Each has posts three high,
    a jungle-plank floor and walls, a dark hipped roof stepping up to a ridge, and a ladder to the west door.
    Orange, yellow and green canopies stand at the bazaar.
  - Shot kr_panatham_a.jpg (devscripts/panatham_shots.txt).

## Sub-biome: Babatharnam snail bogs (pass 111, 2026-12-22)
- Canon: Babatharnam's snails are very tasty (TWoK 46). Bogs where they breed are our guess.
- `babatharnam_snail_bogs` (weight 18): a standing pool in nearly every chunk (`babath_bog_pools`, the Iri pond
  feature), snails in every chunk (`babath_snails_thick`), fewer hinge trees, and dark mud over 35% of the floor.
  Portrait: regions/kr_biome_babatharnam_snail_bogs_s.jpg.
