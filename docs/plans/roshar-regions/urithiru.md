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
The tower and its plateau fields; thin air; storms passing below; the caverns to Tu Fallia; the foothills village.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Urithiru) and Coppermind snippets (Urithiru, Mountains of Ur, Windblades). Main
conflict, fixed: the first build put banded strata pillars and boulders in the wild, but canon's strata are the
tower's carved walls, so they were taken out of worldgen (the blocks stay for the tower); rimefrost and crem were taken
off the foothills (no canon for them there) and deep snow put on the peaks.
- Second pass (claude/roshar-pass2-thin-air): thin air (`weather/ThinAir`, tuning `stormlight/thin_air.json`, a reload listener). Canon: lowlanders find Urithiru's air thin and cold, and Rock calls them airsick lowlanders, saying the air below the Peaks makes the brain stop working (WoR 12). Untested note: if Rhythm of War has the awakened tower keeping its air pressure up, the effect should stop inside an awakened Urithiru (the tower isn't built yet). Ours: in Urithiru's peaks, the Misted Mountains and the Thaylen peaks above y 240, sprinting costs extra food. Sprinting ten seconds without a break leaves a player winded (slowness for five seconds); breath comes back twice as fast as it goes. Creative and spectator players are spared. The Horneater Peaks are left out: their people live there, and the warm crater rings are livable. Not built: the cold, the tower itself.
