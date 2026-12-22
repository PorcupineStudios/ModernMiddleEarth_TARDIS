# The Purelake (first pass 2026-12-15)

Biomes: `purelake` (the water) and `purelake_shores` (the land round it). Map: south-central Roshar. The bed is one
block under the water (calf-deep, the usual depth), two in broad shallow hollows, deeper only in drain holes
(`roshar_globe_gen.py`, after the canon review).

## Canon (paraphrased)
- An immense, glass-clear lake, the largest inland water on Roshar, hundreds of miles wide. Never more than about six
  feet deep, mostly calf-deep, and warm; it only turns cold in highstorms (TWoK Interlude I-1, Ishikk; WoR 81, Zahel).
- The bed is only occasionally rocky or uneven and easy to walk; the water drains into pits and holes when a storm
  comes, and people shove their rafts into crevices between ridges of stone to shelter (TWoK I-1). The bed has many
  holes and furrows (Oathbringer 92).
- The tides are irregular; when the water drops, cottages sometimes drain (TWoK I-1).
- Highstorms are weaker here than in the east (TWoK I-1).
- Gnarled trees stand out of the shallows, roots gripping the holes and furrows of the bed; rock outcrops break the
  surface near the coast, the open lake further in is placid and empty (Oathbringer 92, Szeth).
- Full of tiny fish (kolgril, said to ease aching joints, and the elusive stumpy cort among them), colourful cremlings,
  and eel-like riverspren; schools of fish scatter from a walker (TWoK I-1; OB 92). Sanderson has likened its fish to
  the aviar of *Sixth of the Dusk*.
- Purelakers live in villages (Fu Abra, Fu Ralis, Fu Namir, Fu Albast, Fu Moorin), in cottages whose floors sit under a
  few inches of water, with tables raised above it; they walk the lake in lake sandals, keep fish traps, and worship
  Nu Ralik in holy grottos (TWoK I-1).
- A Skybreaker fortress stands near the Purelake (Oathbringer).

## Guesses (not in canon)
- **Stagm** is canon as a brownish tuber growing in puddles (TWoK 54); growing in the Purelake's shallows is a guess.
- **Lakebed stone**: the bed's rock, pale and warm grey, worn smooth; gravel in the furrows and silt of fresh crem in
  patches. Also the rock of the shores, so the lake and its shores read as one country.
- **Gnarlroot** (the gnarled trees, unnamed in canon): a short crooked trunk of grey, stony bark that branches, standing
  on a skirt of roots reaching through the water into the holes of the bed, with a small crown of muted sea-green
  fronds. Sparse on the open lake, a few on the shores.
- **Ribbonfrond**: rust-amber ribbons swaying under water from the rock. Most Rosharan plants pull in when touched;
  this one is a flat ribbon (retracting is not built).
- **Lakebed pebbles**: pale stones lying on the bed.
- **Drain holes**: small shafts 3-7 blocks deep into the bed, the "pits and holes" the lake drains into. Kept as water
  for now (draining in storms is not built).
- Shores: lakebed stone with crem and stonegrass, sparse rockbuds, vinebuds, gnarlroots, stagm, low boulders.
- Water colour pale turquoise, with a light underwater fog so it reads as clear.
- Storm shelter value 0.7 on the lake, 0.8 on the shores (weather/roshar.json `shelter`): storms hit softer than in
  the east, as canon says, but still kill in the open.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `lakebed_stone` | stone | Pixel Perfection CE `diorite`, recoloured |
| `gnarlroot_log` | log | Pixel Perfection CE `jungle_log` and `jungle_log_top`, recoloured |
| `gnarlroot_fronds` | leaves | Pixel Perfection CE `jungle_leaves`, recoloured |
| `ribbonfrond` | under-water plant | Pixel Perfection CE `kelp_plant` (first frame), recoloured |
| `stagm` | waterloggable tuber | the CC0 "Potato" model by Paulo Moisés, voxelized and recoloured |
| `lakebed_pebbles` | waterloggable pebbles | `Pebble_2a` from Asset Quest's CC0 Free Lowpoly Pond Kit, voxelized and recoloured |

## Features
Lake: drain holes and outcrops (local step); gnarlroots, stagm, ribbonfrond, pebbles (vegetation step). Shores: low
boulders; rockbuds, gnarlroots, stagm, vinebuds. Tropical fish stand in for the lake's tiny fish until its own creatures
are made.

## Not built yet
Purelaker villages (cottages with flooded floors, raised tables, fish traps, holy grottos in the rock ridges), rafts,
the Skybreaker fortress (built in a second pass below), cremlings, kolgril and stumpy cort, riverspren, irregular tides, storms draining the lake into
its holes; (ribbonfrond retracting: built in a second pass below).

## Canon review (2026-12-15)
A separate reviewer checked this design against the Fandom wiki (The Purelake, Ishikk, Kolgril, Flora of Roshar,
Cremling, Holy grotto, Highstorm, Selay, the Interlude I-1 summary). No conflicts in the guesses; "gnarlroot" and
"ribbonfrond" are not canon names. Fixed for it: the lake was up to three blocks deep (canon: never over about six
feet, mostly calf-deep), now one block with two in hollows; the water was too tinted for "perfectly transparent", now
fainter with a lighter fog and less crem on the bed; citations corrected (holes and furrows are Oathbringer 92; stagm's
Purelake home is a guess; no source for sleeping on rafts, dropped); villages, tides, fish traps, grottos, the
stumpy cort and the Skybreaker fortress added above for later.

- Second pass (claude/roshar-pass2-ribbonfrond): ribbonfrond pulls in when something wades or swims into it, and opens again 1.5-3 s later, like fingermoss and frillbloom (`RetractingWaterPlantBlock`, the same client-side `drawn` state, so it works with shaders). Pulled in, it is a low tuft of its ribbons.
- Second pass (claude/roshar-pass2-purelake-villages): Purelaker villages (feature `purelake_villages`, `PurelakeVillageFeature`, about 1 in 70 lake chunks). Canon (TWoK Interlude 1): Purelakers keep their cottage floors low enough that a few inches of water cover them, and in a storm they push their rafts into crevices between stone ridges. Our guesses: three to five low cottages of lakebed stone stand straight on the lakebed, so the lake runs in over the floor. They have gnarlroot corner posts, flat spruce roofs, the door on the west (lee) side and a side window. Inside, a table is raised on a post above the water. Fish traps (rings of mangrove stakes with one side open) sit between the houses, and rafts are moored by the doors. Still not built: holy grottos, the Skybreaker fortress, kolgril and stumpy cort, riverspren, tides, the lake draining in storms. Shots: pass2_purelake_village*.jpg.
- Second pass (claude/roshar-pass2-purelake-grottos): storm ridges and holy grottos (feature `purelake_grottos`, `PurelakeGrottoFeature`, about 1 in 45 lake chunks). Canon (TWoK Interlude 1): in a highstorm a Purelaker pushes their raft into a crevice between two ridges of stone and huddles beside it, and they worship Nu Ralik only inside a holy grotto. Ours: two ridges of lakebed stone run north to south, across the storm's path, with a crevice between them (still water-filled here, though canon has the lake draining into pits and holes in a storm, so in a storm it should run low; not built) and a raft pushed into it. In the western ridge is a small grotto with its door to the lee and the lake for its floor. A ledge along the back wall holds lit candles, and sea pickles glow in the water. The inside of the grotto is our guess. Shots: pass2_purelake_grotto*.jpg.
- Second pass (claude/roshar-pass2-skybreaker-compound): the Skybreakers' stronghold (feature `skybreaker_compound`, `SkybreakerCompoundFeature`, one place on the lake's north shore, world -36812, 2880, in `reshi_coast` and `purelake`, local step) and the obsidian ruins (feature `obsidian_ruins`, the Herdaz ruin's broken houses in obsidian, scattered only round one place near the lake's middle, `PURELAKE_FORTRESS`, as the pieces of the one fortress). Canon (Coppermind's Purelake page via search; paraphrased): the Skybreakers keep a stronghold on the lake's northern edge in Marabethia where they train their squires, often using the lake, as by setting things in the water for them to fetch; Marabethia calls on them to enforce its law (prisoners broke out of a small north-shore town's jail in 1174, and the squires hunted them as a test); the squires' fighting test was on the lake, among poles topped with pouches of coloured powder reached by Lashing (Oathbringer 98); and a great obsidian fortress is said to have stood on the lake before the Recreance, thought destroyed, which locals still talk of and outsiders call myth. Ours (guesses past place and purpose): a square walled compound of smooth basalt with polished basalt pillars and merlons, a gate to the lake; barracks along the west wall, a cell block with iron bars on the east; a packed-mud yard; a slender spire 42 high in the middle with a floor every six blocks and ledges jutting out on a turning side for flying drills; an earth path down to the water and a dark oak pier on posts with lanterns, barrels sunk on the lakebed beside it for the fetching drills; east of the pier a field of poles in the water topped with coloured carpet as the powder pouches (canon). The cells are our guess: canon's jail was the town's. The ruins: broken obsidian walls standing in the shallows. GameTest `skybreakersTrainOnTheLake`; shots: pass2_skybreaker_compound.jpg, pass2_skybreaker_pier.jpg, pass2_obsidian_ruins.jpg (devscripts/skybreaker_shots.txt). Canon check 2026-12-16: place and purpose confirmed, the look is all ours; fixed: the jail belongs to a north-shore town, the obsidian fortress is one place (ruins now cluster round it), powder poles added from Oathbringer 98.

- Riverspren (pass 23, claude/roshar-pass23-water-spren): canon eel-like spren of the Purelake and rivers (TWoK Interlude 1), as glowing eels at the water's surface everywhere on Roshar (see nature-spren.md).
- Kolgril and stumpy cort (pass 24, claude/roshar-pass24-named-fish). Canon (TWoK Interlude 1): kolgril are lucky and said to ease aching joints; stumpy cort are elusive. Here they are rare schools of the Purelake fish: kolgril green-gold (5% of schools), stumpy cort drab brown (3%); cort flee from 2.5 times as far and even from a sneaking wader. Each gives its own catch: kolgril (eaten: luck for 3 minutes and a short regeneration, our reading of 'eases aches'), stumpy cort (a filling meal). Numbers in creature/purelake_fish.json. GameTest kolgrilAndStumpyCortGiveTheirCatch.

- Pass 57 (claude/roshar-pass57-lakebed-furrows): furrows in the bed (feature `lakebed_furrows`, `LakebedFurrowFeature`,
  about 1 lake chunk in 2).
  - Canon: the bed is holed and furrowed (OB 92). The holes were already built as `drainholes`.
  - Ours: one to three winding grooves, 1-2 blocks wide and deep, running roughly east to west under the water, with
    gravel floors now and then. They show through the clear water as darker lines.
  - GameTest lakebedFurrowsCutOnlyUnderWater. Shots kr_lakebed_furrows_a.jpg and _top_a.jpg
    (devscripts/lakebed_furrow_shots.txt).

## Open waters (pass 91, 2026-12-22)
`purelake_open_waters` is the Purelake's second sub-biome. Canon (OB 92) says that further from the coast the lake is
placid and empty. These patches have no gnarlroots, outcrops or stagm. They keep the bare bed with its furrows and drain
holes, the ribbonfrond, the pebbles and the fish. Villages and grottos can still turn up there. Portrait at
(-39408, 5472), added to devscripts/biome_portraits_7.txt:
/mnt/project-files/stormlight/regions/kr_biome_purelake_open_waters_s.jpg. Every land and lake parent now has at least
two sub-biomes.

## Sub-biome: Purelake wading flats (pass 115, 2026-12-22)
- Canon: the Purelake is a vast warm sheet of water, rarely deeper than a man's waist (TWoK Interlude 2). Shore flats
  where it seeps out in pools are our guess.
- `purelake_wading_flats` (weight 20 in the shores): a pool in nearly every chunk (`purelake_shore_pools`, the Iri
  pond feature), stagm beds instead of lone stagm, no gnarlroots, pale clay over 35% of the ground.
  Portrait: regions/kr_biome_purelake_wading_flats_s.jpg.

## Sub-biome: Purelake village waters (pass 129, 2026-12-22)
- Canon: Purelakers live out on the lake in villages of low houses (Oathbringer 92).
- `purelake_village_waters` (weight 22): villages more than twice as often (`purelake_villages_often`, chance 30),
  ribbonfrond in every chunk (`ribbonfrond_meadow`) and more pebbles (`lakebed_pebbles_thick`), no outcrops or
  gnarlroots. First tried as "frond meadows", but the fronds are too small to read from above, so it was renamed for
  what shows: the villages. Portrait: regions/kr_biome_purelake_village_waters_s.jpg.
- The gnarled shallows' and open waters' portraits had moved out of their biomes; both moved back and re-shot.
