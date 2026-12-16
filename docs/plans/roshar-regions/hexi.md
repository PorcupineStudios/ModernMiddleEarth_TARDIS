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
Marat's tribal cities (Rossen Dar and others along the Southern Depths).

## Canon review (2026-12-15)
A separate agent checked the design against the Fandom wiki (Greater Hexi, Marat, Tu Fallia) and Coppermind snippets.
It found no conflicts. One small note: canon describes the ripples as shallow grooves, and ours are raised crusts of
the same depth. It suggested Marat's burrowing grain as a signature plant, which was added as `marat_grain` fields.

- Second pass (claude/roshar-pass2-nomad-camps): nomad camps (`stormlight_archive:nomad_camp`). Canon (Oathbringer 106): nomads live in Hexi's backwaters. The camp itself is our guess: a crescent windbreak of piled stone, two high, open to the west (the lee), sheltering two or three low hide tents (brown wool, carpet floors) round a cold fire pit, the doors facing the fire. About one chunk in 60.
- Second pass (claude/roshar-pass2-marat-grain): Marat grain pulls down into its burrow when something comes near and rises again 1.5-3 s later, like fingermoss. It uses the same client-side `drawn` state, so it works with shaders, and drawn it is a two-pixel stub. Canon (Coppermind: Marat): a wheat-like grain that pulls down into its burrows. Oathbringer 106 is Szeth's chapter on Marat's cities and nomads, not the grain's source. Not built: the disc creatures and the polyps that carry the grain west.
