# Alethkar and the Unclaimed Hills (first pass 2026-12-15)

Biomes: `alethkar` and `unclaimed_hills`. Both already had rockbuds, shalebark, vinebuds and prickletac; this pass
adds the trees and scrub canon gives them.

## Canon (paraphrased)
- Alethkar isn't the harshest of the stormlands but no soft western land either: buildings are low and squat, their
  sturdy sides to the east and windows only on the lee, and the grass and trees have learned to weather the storms too
  (Oathbringer 5).
- Markel trees: bark coated with stone, branches thick as a man's leg (TWoK 16); broad clam-shaped leaves that open and
  close, up to about 16 feet tall; they grow in Jah Keved and north-western Alethkar (Coppermind, via search).
- Snarlbrush grows in dense thickets round the bases of stout markels, surviving storms by crowding together; dry, it is
  tan, and thrown water turns it green at once before it fades back (Kaladin remembering a lesson of Lirin's at
  Hearthstone, TWoK; Coppermind, via search). Hearthstone's grain comes from fields of lavis polyps
  (TWoK 16); small slimy lurgs hop on the rocks (TWoK 16).
- The Unclaimed Hills, in the Frostlands by Alethkar: monotonous rocky hills, tough retracting grass, spiny plants and
  scrub; highstorms very strong far in (TWoK 2). Now nearly empty (TWoK 28); once part of the Granite Kingdom, Natanatan (the map of Roshar).

## Guesses (not in canon)
- **Markel tree shape**: short (about five blocks), a stout trunk of grey stone-coated bark forking into a couple of
  heavy limbs, with low broad clumps of leaves (standing in for the clam-shaped ones, which don't open and close yet).
  Leaf colour is a guess (dark olive). Scattered over Alethkar, about one every three chunks; none in the Unclaimed
  Hills (canon names no trees there).
- **Snarlbrush** drawn tan (its dry state); in Alethkar it grows only round markels (our rule; canon says it grows
  thickly there, not that it grows nowhere else); in the Unclaimed Hills as loose scrub. Greening when wet is not built.
- The retracting grass of both lands is the mod's stonegrass (already there).
- Tree-like plants on rock: the block under a markel's trunk becomes stone.

## Blocks
| Block | Kind | Look from |
|---|---|---|
| `markel_log` | log (stone-hard, stone sounds) | Pixel Perfection CE `dark_oak_log` and `dark_oak_log_top`, recoloured |
| `markel_leaves` | leaves | Pixel Perfection CE `oak_leaves`, recoloured |
| `snarlbrush` | plant | Pixel Perfection CE `dead_bush`, recoloured |

## Features
Alethkar: markel trees, then snarlbrush thickets round them (after the existing rockbuds, shalebark, vinebuds,
prickletac). Unclaimed Hills: the same thinner, and loose snarlbrush scrub.

## Not built yet
Lavis polyp fields and wild polyps; lurgs (fist-sized, six-legged, brown-green and slimy, living in silk cocoons in rock
crevices); knobweed (TWoK 23) and longroot (in stone cracks where storm water pools, TWoK 37); markel leaves opening and
closing and snarlbrush greening when wet (built in a second pass below); Kholinar's windblades (curving fins of rock with red, white, yellow and orange
strata, WoR interludes; built in a second pass below) and its carved ornamental shalebark; Alethi towns and Kholinar (built in second passes
below; war camps are still open); hills (terrain stays flat).

## Canon review (2026-12-15)
Checked against the Fandom wiki (Alethkar, Hearthstone, Unclaimed Hills, Flora of Roshar, Lurg, Lavis Polyp, Kholinar,
Natanatan, Shalebark, chapter summaries TWoK 2, 16, 28 and Oathbringer 5-10) and Coppermind search snippets. Two
conflicts, fixed: markels were drawn as tall round-crowned trees, but they are short (up to about 16 feet) with broad
clam-shaped leaves, so they are now short forking trees with low broad leaf clumps; and nothing puts markels in the
Unclaimed Hills, so they are gone from there. Citations fixed (snarlbrush; Natanatan from the map); knobweed,
longroot, lurg details, windblades and Hearthstone's buildings noted for later.

- Second pass (claude/roshar-pass2-windblades): Kholinar's windblades. Canon (Kholinar on the Fandom wiki, WoR interlude 12): huge curving fins of rock through the city, sides lined with red, white, yellow and orange strata, curving, rising and falling like leaping fish. Built as `stormlight_archive:windblade`: thin fins 26-40 long and 12-24 tall that swing side to side, have steep ends and a long humped crest, and curl over a little at the top. The bands follow world height, so every fin shows the same layers (vanilla terracottas, weighted toward the paler ones to keep the muted look). They stand within 900 blocks of Kholinar (the map origin, `near_point` placement), thinning over the outer 400. Our guesses: their size, spacing and that they reach past the city. The city itself is still to build.

- Second pass (claude/roshar-pass2-lavis-farms): lavis farms (`stormlight_archive:lavis_farm`). Canon: lavis is a labour-heavy grain grown in polyp fields that feed towns and armies (Hearthstone, TWoK 16). Each farm is 16-26 blocks east to west and 11-17 north to south: rows of lavis polyps on beds of dried crem (our stand-in for seed paste), bare rock furrows between, a few polyps already picked, and a low cobblestone breakwall along the stormward east side with gaps for carts. The rows run with the storm. About one chunk in 28 in Alethkar, Jah Keved and Herdaz. Sizes, the wall and the crem beds are guesses.

- Second pass (claude/roshar-pass2-lurgs): lurg cocoons (`lurg_cocoon`, a small silk lump that clings to rock like lichen; texture: Pixel Perfection CE white wool, recoloured). Canon (TWoK 16): lurgs spin silk cocoons into the cracks between rocks, and rain dissolves the silk. They sit on the west (lee) faces of Alethkar's boulders, where the storm rain hits least. That spot is our guess. Alethkar now gets the boulders the Unclaimed Hills have. The lurgs themselves are still to do.

- Second pass (claude/roshar-pass2-markel-snarl): markel leaves now close for highstorms like the jellas' do (StormFoldingLeavesBlock, same lead time). Snarlbrush greens when wet (`WettingPlantBlock`): under open sky in the rain, a highstorm's included, each plant turns green on a random tick and fades back to tan once the rain has gone. Canon says thrown water greens it at once, so using a water bucket or a water bottle on it greens it for 20 seconds (`snarlbrush_wet_ticks` in plants.json).
- Canon check (2026-12-16): the windblades' shape and colours are supported, but canon puts them in and round the city, so they now thin out from 150 blocks to 550 (was 500 to 900). Lavis: Coppermind says the seed is mixed with stumpweight sap and scattered on hillsides, and crem patches the polyps where farmers dig out worms. So the dried-crem beds stand for those crem patches, and the rows are a game shorthand on flat land. Lurg cocoons in the lee are a guess (canon: in crevices, dissolved by rain); rain releasing the lurgs is still to do. Markel leaves closing for storms is a guess, since canon only says they open and close. Snarlbrush is supported.
- Third pass (claude/roshar-pass2-lurgs-alive): the lurgs themselves (entity `lurg`): a low slick brown-green body, six splayed legs walking in alternating tripods and two eye bumps on the back (canon, TWoK 16), on our own small model; skin from Pixel Perfection CE's slime block, shuffled and recoloured. They hop as they move. Rain falling on a cocoon dissolves it and lets the lurg out (canon: the silk is watertight from inside but rain dissolves it); once dry and out a while, a lurg spins a new cocoon on a nearby rock face (west first) and goes in, so the cocoons are the population. Tuning: `lurg_*` in stormlight/plants.json. Not built: the mucus patches they leave where they land, and hunting insects.

## Second pass (claude/roshar-pass2-alethi-towns)
Alethi towns like Hearthstone, as one feature (`stormlight_archive:alethi_town`, `world/AlethiTownFeature`), rare in
the alethkar biome (rarity 160).
- Canon (paraphrased; TWoK 16 and 37, Oathbringer 5 and 6): rows of wedge-shaped houses with the low side to the storm,
  thick roofs of tarred wood, few windows on the north and south sides and west fronts that are nearly all window; a
  breakwall round the town; the commonwater, a big hole cut into the rock to catch rain, in the centre; the citylord's
  manor; after the Everstorm, houses missing or standing without roofs.
- Built: a ring breakwall of cobblestone, two thick and five high on the storm (east) half, thinning to two high on
  the lee, with gates west, north and south; a round commonwater cut in steps with standing water; fourteen wedge
  houses (stone brick, crem corners, dark oak roofs stepping down to the east, glazed west fronts with a door)
  in rows along two streets; a larger two-storey manor on the west street. Some lots stay empty and some houses are
  roofless ruins (`empty`, `ruined`).
- Guesses: the size (Hearthstone has about a hundred buildings; a feature fits about fifteen within 22 blocks), the
  stone, the ring shape of the breakwall and the gates; the town is flat, where Hearthstone climbs a hillside.
- Test: `RegionTests.alethiTownsTurnTheirBacksToTheStorm` (glazed west fronts, blind east backs, commonwater, roofs,
  doors, a breakwall taller on the storm side).

## Second pass (claude/roshar-pass2-kholinar)
Kholinar itself, at world 0, 0, as one city-scale feature (`stormlight_archive:kholinar`, `world/KholinarFeature`):
each chunk builds its own columns from one pure plan, so the city is whole however the chunks generate.
- Canon (paraphrased; TWoK 46 and 60, WoR Interlude 12, Oathbringer 1, 61, 62 and 78): the city trusts in enormous
  walls rather than hiding from the storms; it is built among windblades, huge curving spines of rock banded red,
  white, yellow and orange that rise and fall like leaping fish and cut through the city; the ground looks scooped out
  by a finger, and cuts into it show those strata; the wall uses the windblades for much of its length with masonry
  between, about 60 feet high and 10 thick (Coppermind); the palace stands in the north of the city, raised above
  it, and its eastern wing once burned; east of it lies the Oathgate platform, which is the monastery dais, with
  chapels and housing on it, reached from the palace's east side by the Sunwalk, a covered way (OB 78 and 83); the
  monastery buildings there are fine stone with wedge roofs pointing toward the Origin and carved ornamental
  shalebark round their bases (OB 78).
- Built: a ring wall 200 blocks out (polished andesite, 3 thick, 20 high, crenellated) with four gates and paved
  avenues to them; nine long windblades that curve through the city, leap and dip along their length (gaps where they
  dip), thick at the foot, a curling blade at the crest, banded in terracotta strata; four scooped districts dug 5
  below the city, stepped at the rim, their cut faces banded the same way; rows of wedge houses on a lot grid (some two
  storeys, some lots left as squares) with carved shalebark fans at their feet; the palace in the north of the city on a
  smooth stone plinth 8 high with steps from the west, a tall wedge-roofed hall and a flat eastern wing behind it;
  the Sunwalk, a roofed walkway on piers, from the palace's east side to the Oathgate platform; the platform, a
  raised round dais with a tenfold inlay, the control building, four wedge-roofed chapels and a ramp east down to
  the city.
- Guesses: the exact layout, the house grid's wedge roofs and shalebark city-wide (canon names them for the
  monastery buildings), the plinth standing in for the palace's raised ground, the wall's stone, the number
  and paths of the windblades, the bowls. Departs from canon: our wall is a separate masonry ring, where the real
  one is built into the windblades; its round shape is also unconfirmed. The land stays flat: the city is levelled to the height at
  its centre and the bowls are only dug a few blocks in. The countryside's small windblades no longer stand inside
  the wall (`near_point` gained `exclude`).
- Not built: the palace's inside, the Cult of Moments, the city's river crossing (the Windrunner River), a wall
  that joins the windblades.
- Test: `RegionTests.kholinarTrustsInItsWalls` (a 90-block copy: wall, gate, banded blades and cuts, palace, inlay,
  houses; it clears itself away after, since it reaches other tests' plots).
- Vivim (claude/roshar-pass17-vivim, 2026-12-21). Canon: vivim trees wind their branches together into an almost impenetrable wall (OB 10), and a vivim forest fills a valley by Hearthstone (Coppermind). Ours: canon calls them trees, but no tall trees grow outside Shinovar, so here vivim grows as low hedges, 2 to 3 blocks high, running north-south across the storms' path. Block `vivim` (block/VivimBlock) is a thin bark stem that joins every vivim beside it and roots on solid ground, like a chorus stem, so each hedge is one lattice. It drops 1 to 3 sticks, or itself with silk touch. Small dull green `vivim_leaves` grow on the top and on the lee (west) face. The feature is `vivim_thicket` (world/VivimThicketFeature, sizes in JSON); hedges are scattered across Alethkar, and the variant `alethkar_vivim_vale` has hedge after hedge. GameTest vivimHedgesTangle. Shots: devscripts/vivim_shots.txt.

## Sub-biome: Unclaimed Hills granite ruins (pass 119, 2026-12-22)
- Canon: the Unclaimed Hills were once part of Natanatan, the Granite Kingdom, and are now nearly empty (TWoK 28; the
  map of Roshar). Its ruins standing out here are our guess.
- `unclaimed_granite_ruins` (weight 18): Natanatan's toppled granite ruins (`natan_ruins_unclaimed`, about 1 chunk in
  8), no snarlbrush scrub, granite over 25% of the ground. Portrait: regions/kr_biome_unclaimed_granite_ruins_s.jpg.

## Clampleaf (pass 173, ours)
A storm-proof plant for the Alethi farmland margins: two thick blue-grey leaves opened out either side of a short dark hinge, like a book lying open; before a storm each pair snaps shut into a hard clamshell. Patches of 40 tries, two a chunk (three crowded the fields). Block stormlight_archive:clampleaf (RockPlantBlock), drawn texture, GameTest clampleavesEdgeTheAlethiFields. Shots: /mnt/project-files/stormlight/regions/kr_clampleaf_close_b.jpg, kr_clampleaf_field_b.jpg

## Stormward wilds (pass 184, fifth sub-biome)
Canon: the highstorms blow from the east and hit hardest on eastward faces, and rockbuds and shalebark grow wild across eastern Roshar (TWoK 1-2). Ours: a strip of Alethkar left unfarmed. No lavis farms, towns, vivim hedges or markel; rockbuds and shalebark thick on bare grey stone, cobble patches. Weight 12. Portrait: /mnt/project-files/stormlight/biomes/alethkar_stormward_wilds.jpg (spot checked in-game). Adding it moved the variant cells, so the Alethkar sibling portraits were re-centred.

## Unclaimed Hills windswept tops (pass 185, fifth Unclaimed Hills sub-biome)
Canon: the Unclaimed Hills are rocky and wind-scoured and lie open to the storms (TWoK 2). Ours: bare tops where only the hardiest plants hold on. No snarlbrush, prickletac or shalebark; knuckleworts and stonebiters thick on bare tuff with smooth basalt patches. Weight 14. Portrait: /mnt/project-files/stormlight/biomes/unclaimed_hills_windswept_tops.jpg (spot checked in-game); the Unclaimed Hills sibling portraits were re-centred.
Note: the first order of its added features made a three-biome feature-order cycle that the export's pairwise check missed and the game refused at world load; the check now looks for cycles of any length.
