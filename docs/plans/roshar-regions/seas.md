# The seas and the polar ice (first pass 2026-12-15)

Biomes: `shallow_sea`, `ocean`, `pack_ice` and `polar_ice_sheet`. Before this pass none of them had any features.

## Canon (paraphrased)
- **Santhids** are rare sea creatures that follow ships. Their great shells are crusted with seaweed and small crystals
  (Words of Radiance 1; Fandom: Santhid).
- Being caught at sea in a highstorm means death (The Way of Kings 16).
- The **Reshi Sea** is warm. Some of its islands are living or dead greatshells (Fandom: Reshi Isles).
- The far side of the world is mostly empty ocean (Word of Brandon, Fandom: Roshar).
- **Ice**: the highstorms leave ice fields on the Horneater Peaks (Words of Radiance 46). Canon says nothing of sea ice
  or polar ice. Roshar lies mostly in the southern hemisphere.

## Guesses
- **Shallow floors**: shell beds, which are patches of broken carapace (`dead_carapace`) from dead sea creatures and
  greatshells, and sea fronds, the dark weed found on santhid shells.
- **Deep floor**: only an occasional small shell bed, so the open ocean stays mostly empty.
- **Pack ice**: the sea freezes over, with packed and blue icebergs (vanilla features). It appears only in the far
  south and never near the warm Reshi Sea, because the globe places it there.
- **Polar ice sheet**: packed ice under deep snow, combed by the highstorms into ice ridges. The ridges are blunt on the
  east side, because the storms blow east to west, and are built with our `storm_ridge` feature in packed ice.

## Not built yet
- Santhids themselves.

## Canon review (2026-12-15)
A separate agent checked the design against the Fandom wiki and Coppermind snippets. It found no conflicts. Canon is
silent on sea and polar ice, and the Horneater ice fields support storm-shaped ice. It suggested the crystal flecks
listed above, and confirmed that pack ice must stay away from the warm Reshi Sea, which it does.

## Crystal flecks (pass 31)
Small crystal clusters (`shell_crystals`: pale shards in white, blue and rose that glow faintly, at light 3) grow on
the shell beds under water. There are more on the shallow floor and fewer in the deep ocean. Canon only says santhid
shells crust with small crystals (WoR 1); putting crystals on the beds of broken shell is our choice. They're mined
with a pickaxe and drop themselves. The seas GameTest checks that they grow on carapace under water. No shot yet,
because shots under water need a lit diving devscript.
