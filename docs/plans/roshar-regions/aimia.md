# Aimia (first pass 2026-12-15)

Biome: `aimia`. Before this pass it was deepslate with a little crem.

## Canon (paraphrased)
- An island chain west of Shinovar, one large island and many small ones, between the Aimian Sea and the Endless Ocean
  (Fandom: Aimia; Coppermind via search).
- Recently Scoured, likely over its lanceryn, greatshells with gemhearts, now gone (TWoK 36); invaders looted the islands
  and broke the fabrials that kept its ecosystem alive, and harsh storms and cold came back (Coppermind via search:
  Scouring of Aimia). Its creatures are odd and now rare; larkin are nearly extinct (WoR Interlude 3).
- Akinah, on a small northern island: a city among dark tall rock formations like walls, laid out in tenfold symmetry,
  its ruins under crem, its rocky beach strewn with dead greatshells and fake gemhearts, ringed by forty-foot Soulcast
  spikes and a constant storm, guarded by the Sleepless (TWoK 33; Oathbringer Interlude 4; Dawnshard).

## Guesses (not in canon)
- Dark deepslate ground under thick crem, almost nothing growing (a dying land), cool grey-blue look.
- **Greatshell remains**: bleached skeletons, a half-sunk spine with arched ribs, rare (one in about 24 chunks), with
  scattered carapace boulders; canon has them on Akinah's beach, these are thin stand-ins until Akinah is built.
- **Dark spires**: tall dark stone columns, rare, standing in for Akinah's formations.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `dead_carapace` | stone | Pixel Perfection CE `basalt_top`, recoloured bone-pale |

New worldgen feature type `stormlight_archive:greatshell_remains` (`world/GreatshellRemainsFeature`): block, length
and broken-rib chance in the feature's JSON.

## Features
Greatshell remains, dark spires, carapace boulders; thick crem drifts.

## Not built yet
The archipelago (map); Akinah's guarding storm, caverns, Oathgate and the Sleepless; larkin (built) and hordelings; (fake
gemhearts: built in pass 39 below).

## Canon review (2026-12-15)
Checked against the Fandom wiki (Aimia, Akinah, Larkin, Lanceryn, The Sleepless, Kaza) and Coppermind snippets.
Fixed: remains and spires are Akinah's, not the whole nation's, so both are now rare stand-ins; the Scouring was an
ecological collapse more than war damage, so growth is almost gone and crem lies thick.

## Second pass (claude/roshar-pass2-akinah)
Akinah, the Rock of Secrets, as one city-scale feature (`stormlight_archive:akinah`, `world/AkinahFeature`), placed
near a fixed point on the main island's northern shore (the map has no separate northern isle).
- Canon (paraphrased): a city built among natural stone formations, with a tenfold symmetry seen from above (TWoK
  33); ruins under crem, and massive spikes of Soulcast air surrounding the city, some of which Kaza turned to smoke
  so the ship could land (Dawnshard); under a false Oathgate chamber, a working Oathgate hidden in caverns
  (Dawnshard).
- Built: concentric dark walls (deepslate) whose rings ripple tenfold, cut by gates and ten spokes; broken ruins
  (cracked deepslate bricks) half under crem layers between them; a polished dais in the middle; a ring of forty
  basalt spikes outside, leaning outward, rising from the sea surface where they stand over water.
- Guesses: the formations being dark and wall-like, the rings' ripple shape, the dais, the spikes' count, outward
  lean and basalt, and the place. Not built: the hidden Oathgate and its caverns, the Dawnshard mural, the storm. Tuning (radius, ring step, spike
  count and height, blocks) lives in the feature's JSON.
- Test: `RegionTests.akinahStandsInTenfoldRings` checks walls, spikes and tenfold symmetry on a small copy.

- Pass 39 (claude/roshar-pass39-fake-gemhearts): fake gemhearts (block `fake_gemheart`, feature `fake_gemhearts`). Canon
  (Dawnshard) has Akinah's rocky beach strewn with dead greatshells and fake gemhearts.
  - Each is a faceted lump of see-through deep-red glass with a smaller crown on top. It shatters when broken and drops
    nothing, unless broken with silk touch.
  - They're scattered on the rock between 100 and 170 blocks from Akinah's centre: outside the spike ring, among the
    greatshell remains.
  - GameTest fakeGemheartsShatterToNothing. Shot: devscripts/fake_gemheart_shots.txt.
  - The same shot showed the shellfood bed's cross model reading as crossed sticks. It needs a better model.
- Pass 40 (claude/roshar-pass40-shellfood-model): the shellfood bed is now a low knot of six box clams in two shell
  tints, drawn ribbed from the hinge, in place of the cross that read as sticks (shot kr_fake_gemheart_b.jpg).

- Pass 64 (claude/roshar-pass64-aimian-fabrials): broken fabrials (feature `broken_fabrials`,
  `BrokenFabrialFeature`, about 1 Aimia chunk in 60).
  - Canon (Coppermind: the Scouring of Aimia): fabrials kept Aimia's ecosystem alive until the invaders broke them.
  - Ours: a ring of seven polished-deepslate posts (some fallen to stumps) round a chiseled-deepslate plinth. The
    fabrial's oxidized copper cage lies toppled off the plinth and amethyst shards are scattered round it. Inside a
    10-block radius, a last patch of moss, grass, rockbuds and frillbloom stays green, bright against the dark crem.
    The crem layers give way to it.
  - GameTest brokenFabrialKeepsAPatchGreen. Shot kr_broken_fabrial_b.jpg (devscripts/broken_fabrial_shots.txt).

Pass 70 (2026-12-22): in the re-shot portraits Aimia's shell graveyard and spire fields still looked like plain Aimia.
Each now has its own second ground: bleached shell grit (calcite) round the graveyard's carcasses, and bare dark
basalt among the spires (both ours). The basalt is close to the crem's colour and reads only up close. Sheet:
/mnt/project-files/stormlight/biomes/_aimia_variants.jpg.

## Sub-biome: Aimia's frozen scour (pass 108, 2026-12-22)
- Canon: once invaders broke the fabrials that kept Aimia's ecosystem alive, harsh storms and cold came back
  (Coppermind via search: Scouring of Aimia). Where the cold bites hardest is our guess.
- `aimia_frozen_scour` (weight 18): wind-stripped dark rock with ordinary crem drifts instead of thick ones, no
  greatshell remains, packed ice in the hollows (ground patch, 25%) and rime (`aimia_rime`) on deepslate faces.
  Portrait: regions/kr_biome_aimia_frozen_scour_s.jpg.

## Rimebulb (pass 168, ours)
A storm-proof plant for Aimia's frozen scour: a glassy blue-green bulb with a crown of fine whiskers; before a storm the whiskers draw in and the bulb sits sealed like a pebble of ice. Patches of 40 tries, two a chunk. Block stormlight_archive:rimebulb (RockPlantBlock), drawn texture, GameTest rimebulbsSitOnTheScour. Shots: /mnt/project-files/stormlight/regions/kr_rimebulb_close_b.jpg, kr_rimebulb_field_b.jpg

## Plateleaf (pass 177, ours)
A storm-proof plant for the shell graveyard: a short dark stem with four flat wine-red leaf plates tiered up it, widest at the bottom; before a storm the plates stack down flat into a hard column, like the plates of the dead shells around them. Patches of 40 tries, two a chunk. Block stormlight_archive:plateleaf (RockPlantBlock), drawn texture, GameTest plateleavesTierTheShellGraveyard. Shots: /mnt/project-files/stormlight/regions/kr_plateleaf_close_b.jpg, kr_plateleaf_field_b.jpg
