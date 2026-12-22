# The Reshi Isles (first pass 2026-12-15)

Biomes: `reshi_isles` (the islands) and `reshi_coast` (the warm mainland coast facing them).

## Canon (paraphrased)
- The northernmost land of Roshar, across the Reshi Sea from the mainland; many of the "islands" are not islands but
  island-sized greatshells, living creatures (WoR Interlude I-3, Rysn on Tai-na).
- The Reshi Sea is deeper than the Purelake but warm most of the time, dotted with tropical islands and now and then a
  greatshell (TWoK I-8).
- Outsiders seeking the simple life, and islanders alike, "go with" their island: fight when it fights another island,
  rest otherwise; the people of Kadrix ride greatshells (WoR I-3). When an island dies it becomes an empty shell and
  people move off; its gemheart is sought (Word of Brandon, Salt Lake City ComicCon 2017). The Reshi greatshells are
  the largest of all (Word of Brandon, Chicago 2016).
- Relu-na, the one island described closely, is mountainous and very green with no beach: its shell is crusted with
  lichen and small rockbuds, rises in sharp peaks, with deep ledges between the plates; its head and house-sized
  glassy black eyes sit at the shell's edge, and the Reshi lower food to its mouth on ropes (WoR I-3). Villages are huts.
- Kurth, the City of Lightning, is an island city (TWoK 16).

## Guesses (not in canon)
- **Greatshell carapace**: the ground of the isles is the living shell, mottled green with lichen (after Relu-na),
  with stonegrass, crem and fields of small rockbuds on it; **shell spines** (columns of carapace three to eight tall)
  stand for its peaks. Islands that are true rock aren't told apart yet.
- **Frondtree** (fronds that pull in are not built yet; dalewillow's streamer fronds are the canon model): a tall straight trunk of warm brown bark with an umbrella crown of deep green fronds, for the tropical
  look without Earth's palms (only Shinovar has Earth plants). Thick on the isles, scattered on the coast.
- **Tidecup**: a low coral-orange rosette whose leaves close into a cup, in the undergrowth of isles and coast.
- Warm turquoise water round the isles and along the coast.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `greatshell_carapace` | stone | Pixel Perfection CE `basalt_top`, recoloured |
| `frondtree_log` | log | Pixel Perfection CE `acacia_log` and `acacia_log_top`, recoloured |
| `frondtree_fronds` | leaves | Pixel Perfection CE `acacia_leaves`, recoloured |
| `tidecup` | plant | `Water_Lettuce_1` from Asset Quest's CC0 Free Lowpoly Pond Kit, voxelized and recoloured |

## Features
Isles: shell spines (local); frondtrees, tidecups, vinebuds. Coast: scattered frondtrees, tidecups, rockbuds.

## Not built yet
Islands that move and fight (living greatshell islands as creatures, the head and eyes at the shell's edge, feeding
ropes), dead-shell islands (violet blood, luckspren), Kurth, villages of huts, greatshells to ride, larkins, santhids
in the Reshi Sea, deep ledges between the plates (terrain), frondtree fronds pulling in.

## Canon review (2026-12-15)
Checked against the Fandom wiki (Reshi Isles, Tai-na, Relu-na, Greatshell, Santhid, Larkin, Flora of Roshar, the WoR
Interlude 3 summary). One conflict, fixed: the shell was dark plates, but the island canon describes is very green,
lichen- and rockbud-crusted with sharp peaks, so the carapace is now green and mottled, the isles carry rockbud fields
and the spines are taller. Citations fixed (who "goes with" the island; Kadrix for riding; Words of Brandon dated).
"Frondtree" and "tidecup" are not canon names.
- Second pass (claude/roshar-pass2-reshi-villages): Reshi villages (feature `reshi_villages`, `ReshiVillageFeature`, about 1 in 20 isle chunks). Canon (WoR Interlude 3): the Reshi live in villages of huts on the living islands and lower food to the creature's mouth on ropes over the shell's edge. Our guesses:
  - three to five open-sided huts, a step up on frondtree posts, with plank floors and peaked roofs thatched with dried fronds (dark dried-kelp blocks, so they stand apart from the living crowns);
  - at the nearest shore, a feeding post with an arm out over the water and a rope (chain) hanging down to it.

  Shot: pass2_reshi_village.jpg. The same commit fixes our settlement features under `/place` and in tests: they now read the final surface heightmap there (`world/FeatureSurface`). The generation one goes stale in a running world.

## Frond jungle (pass 98, 2026-12-22)
`reshi_frond_jungle` is the Reshi isles' third sub-biome. Canon says the isles are warm and tropical; the jungle itself
is ours. Squat frondtrees stand close together (`frondtrees_jungle`, count 6), vines grow in tangles
(`vinebuds_tangle`), and rock moss covers 30% of the shell ground. Portrait at (-34288, -13984), added to
devscripts/biome_portraits_7.txt: /mnt/project-files/stormlight/regions/kr_biome_reshi_frond_jungle_s.jpg.

## Sub-biome: Reshi coast carapace strand (pass 117, 2026-12-22)
- Canon: the Reshi Isles are the backs of living greatshells (WoR). Their shed carapace washing up on the mainland
  coast is our guess.
- `reshi_coast_carapace_strand` (weight 18): carapace spines (the isles' feature, 1 chunk in 2 as
  `carapace_spines_strand`) standing in the sand, no frondtrees, tidecups kept, pale calcite shell grit over 20% of the
  ground. Portrait: regions/kr_biome_reshi_coast_carapace_strand_s.jpg.

## Plant: shellcap (pass 128, 2026-12-22)
- Ours. Canon has the Reshi isles be the backs of living greatshells; a plant that grows on bare shell has to hold on
  through every highstorm with nothing to shelter it.
- Shellcap (`stormlight_archive:shellcap`, a RockPlantBlock): a low rosette of flat scale-leaves that overlap like roof
  tiles, the orange of the shell it grows on. Before a storm the scales close down flat; two on top lift half open in
  calm air. Feature `shellcaps` (40 tries, spread 6, 5 patches a chunk), only in `reshi_shell_ridges`.
- GameTest `shellcapsGrowOnShellRidges`. Shots: regions/kr_shellcap_close_b.jpg, and the shell ridges' portrait.

## Sub-biome: Reshi coast fishing hamlets (pass 142, 2026-12-22)
- Canon: the Reshi are an island people of the Reshi Sea (WoR). Their hamlets on the facing mainland shore are ours.
- `reshi_coast_fishing_hamlets` (weight 16): Reshi villages in about one chunk in six (`reshi_villages_coast`,
  chance 6), no frondtrees, tidecups and haspers kept, sand over 25%.
  Portrait: regions/kr_biome_reshi_coast_fishing_hamlets_s.jpg.
- The coast's, carapace strand's and frond groves' portraits had moved out of their biomes; all moved and re-shot.
