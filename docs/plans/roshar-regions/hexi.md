# Greater Hexi and Marat (first pass 2026-12-15)

Biomes: `hexi_highlands` (stone; no rockbuds, almost no stonegrass) and `marat_steppe` (tuff, grass steppe).

## Canon (paraphrased)
- **Hexi** (Oathbringer 114, through Fandom: Greater Hexi and Coppermind): windswept flatlands much like Alethkar's, but
  without a single rockbud. The ground is wrinkled into ripples a couple of inches deep. Their stormward side is crusted
  with lichen; on the lee side grass grows flattened. The few trees are scrawny and hunched, with thistle leaves, their
  branches bent leeward until they almost touch the ground. The mountainsides nearby are bare and scoured. Nomads live
  in its backwaters (Oathbringer 106).
- **Marat** (Fandom: Marat; Coppermind via search; Oathbringer 106): loosely joined tribal cities under a highprince
  the locals call "elder brother", on the road between the Vorin east and the Makabaki west. A wheat-like grain grows
  from burrows. Disc-shaped, clawed creatures eat it and leave seed-filled droppings to the east. The seeds sprout
  polyps, which carry the grain back west.

## Guesses (not in canon)
- Hexi: a grey sky and dusty fog; ripples every two blocks with breaks; the thistle leaves are grey-purple.
- Marat: the steppe as a whole. Brushgrass is a tall brown grass in long swathes, after the brown grass of northern
  Tashikk next door (Edgedancer). The steppe also has low tuff tors, a golden-brown grass tint and fields of the grain.

## New worldgen pieces
- `stormlight_archive:hexi_ripple` (`block/RippleCrustBlock`): a low lichen crust on the east side and flattened grass
  on the rest. It has three shapes, chosen at random.
- Feature `stormlight_archive:ripple_field` (`world/RippleFieldFeature`): rows of the crust running north to south,
  across the storms' path. The rows waver and break. They are worked out from world coordinates, so they line up across
  chunks, and they appear only in the configured biome.
- Feature `stormlight_archive:hunched_tree` (`world/HunchedTreeFeature`): a short trunk whose branches arch west and
  come down to one block above the ground.
- New blocks: hunchwood log, thistle leaves, brushgrass, marat grain.
- Textures: ambientCG Moss002 (CC0) for the lichen; Pixel Perfection CE grass, acacia log, spruce leaves and wheat;
  Minetest dry grass. All are recoloured and credited in credits.md.

## Not built yet
Marat's grain-eating disc creatures and the polyps; the grain pulling down into its burrows; (Hexi's nomad camps: built in a second pass below);
Marat's tribal cities (Rossen Dar, Jabom and Ja Dran: built below; others along the Southern Depths).

## Canon review (2026-12-15)
A separate agent checked the design against the Fandom wiki (Greater Hexi, Marat, Tu Fallia) and Coppermind snippets.
It found no conflicts. One small note: canon describes the ripples as shallow grooves, and ours are raised crusts of
the same depth. It suggested Marat's burrowing grain as a signature plant, which was added as `marat_grain` fields.

- Second pass (claude/roshar-pass2-nomad-camps): nomad camps (`stormlight_archive:nomad_camp`). Canon (Oathbringer 106): nomads live in Hexi's backwaters. The camp itself is our guess: a crescent windbreak of piled stone, two high, open to the west (the lee), sheltering two or three low hide tents (brown wool, carpet floors) round a cold fire pit, the doors facing the fire. About one chunk in 60.
- Second pass (claude/roshar-pass2-marat-grain): Marat grain pulls down into its burrow when something comes near and rises again 1.5-3 s later, like fingermoss. It uses the same client-side `drawn` state, so it works with shaders, and drawn it is a two-pixel stub. Canon (Coppermind: Marat): a wheat-like grain that pulls down into its burrows. Oathbringer 106 is Szeth's chapter on Marat's cities and nomads, not the grain's source.

- Second pass (claude/roshar-pass2-marat-discs): Marat's grain cycle. Canon (Coppermind: Marat): disc-shaped, clawed creatures eat the grain and leave its seeds in their droppings to the east; the seeds grow into polyps that the wind carries back west, where they grow into grain again. Ours: Marat discs (`entity/MaratDisc`, a flat stepped shell on short legs with two picking claws, texture from Pixel Perfection CE horn coral, pixels shuffled) spawn in the Marat steppe, walk to grain within six blocks and eat it, and graze eastward (six wanders in ten aim east). A minute after eating, a disc leaves a pale, fleshy polyp (`block/MaratPolypBlock`, Pixel Perfection CE bubble coral, recoloured) where it stands. On random ticks a polyp tumbles a block or two downwind (the API's wind at the place; on Roshar the trade winds blow west), more often in a stronger wind (`marat_polyp_full_wind`), and now and then takes root as Marat grain. (A canon check changed this from creeping west by itself.) Numbers in `creature/marat_disc.json` and `marat_polyp_*` in `stormlight/plants.json`. The look of both is our guess. Shots: `devscripts/marat_disc_shots.txt`.
- Second pass (claude/roshar-pass2-rossen-dar): Rossen Dar (feature `rossen_dar`, `RossenDarFeature`, city-scale, radius 110, at world -41804, 25344 on Marat's south coast toward its western end, in `marat_steppe` and `shallow_sea`). Canon (Coppermind's Rossen Dar and Marat pages via search; paraphrased): Marat's port and the centre of its trade on the Southern Depths, near the Tukari border and west of Jabom, perhaps its capital; foreign merchants crowd its bazaar for fine housewares; a cluster of luxury villas built entirely of crem stands in its northern reaches; Marat's cities are loosely tied and tribally run under one highprince, called "elder brother" (Oathbringer 106). The map has no label for it, so its place is ours. Ours (guesses past those): flat-roofed courtyard houses of dried crem, a third of them two storeys, round a small open court, parapets of hardened crem, cloth awnings on some roofs; two packed-mud avenues and a grid of lanes; an open-air bazaar of canopied stalls (wool canopies, decorated pots, barrels, lanterns, rugs) set back from the shore point; a hardened-crem quay and piers south into the sea; in the north, walled villas of hardened and fresh crem with rooms round a garden court of Marat grain and a fresh-crem domed hall. GameTest `rossenDarTradesInCrem`; shots pass2_rossen_dar*.jpg (devscripts/rossen_dar_shots.txt). Not built: Jabom and Ja Dran, the elder brother's seat (one for all Marat). Canon check 2026-12-16: no conflicts; the elder-brother wording fixed; the bazaar and villa details rest on Coppermind search snippets not re-checked.
- Pass 44 (claude/roshar-pass44-marat-cities): Jabom and Ja Dran (features `jabom` and `ja_dran`). Canon has Marat as
  loosely joined, tribally run cities (Oathbringer 106), with Rossen Dar west of Jabom. Neither city has a map label, so
  ours stand east of Rossen Dar on the same coast: Jabom at (-36000, 25560) and Ja Dran at (-33000, 25440).
  - Both reuse `RossenDarFeature` at a smaller radius (85 and 65). A new config `style` gives each tribe its own
    houses: Jabom (`towered`) has a corner tower on half its courtyard houses, with red and purple awnings. Ja Dran
    (`domed`) has round houses under hardened-crem domes, some with a flag, and blue and white awnings.
  - Shots kr_jabom_b.jpg and kr_ja_dran_b.jpg (devscripts/marat_cities_shots.txt). Open: from above, Jabom's towers read only faintly.
- Pass 45 (claude/roshar-pass45-marat-lanes): the Marat cities' lanes jog. A new config `stagger` slides each row of
  house cells along by its own amount (up to 4 in Rossen Dar, 6 in Jabom, 8 in Ja Dran), so lanes meet in T-junctions
  instead of crossing the town in straight lines. The two avenues stay straight. Shot kr_ja_dran_c.jpg.

## Sub-biome: Hexi scoured slopes (pass 123, 2026-12-22)
- Canon: the mountainsides near Hexi are bare and scoured (Oathbringer 114).
- `hexi_scoured_slopes` (weight 16): no ripples, trees, lichen, leetails or nomad camps; one loose andesite boulder a
  chunk (`hexi_scour_boulders`), gravel over 30% of the ground. Portrait: regions/kr_biome_hexi_scoured_slopes_s.jpg.
  Adding it moved the grove hollows' and open ripples' portraits out of their biomes; both were moved back and re-shot.

## Plant: clasproot (pass 138, 2026-12-22)
- Ours. On the scoured slopes nothing stands up to the storms; a plant there would lie flat and leave no edge to lift.
- Clasproot (`stormlight_archive:clasproot`, a RockPlantBlock): a flat leathery grey-green disc pressed to the rock,
  rooted all round its rim, a ring of pale buds at its centre. Feature `clasproots` (40 tries, spread 6, 6 patches a
  chunk), only in `hexi_scoured_slopes` (through the variant's add list).
- GameTest `clasprootsHugBareRock`. Shots: regions/kr_clasproot_close_b.jpg and the scoured slopes' portrait.
