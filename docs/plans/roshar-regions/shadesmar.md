# Shadesmar's land (first pass 2026-12-15)

Biomes: the obsidian biomes of Shadesmar, which mirror Roshar's oceans. Shadesmar's bead seas already existed and are
not changed here.

## Canon (paraphrased; Fandom: Shadesmar and the Nexus pages; Coppermind through search)
- Shadesmar's land is black obsidian ridges under a black sky with a small, near white sun. Lights like candle flames
  hover over the seas.
- Plants and trees there are obsidian, glass or crystal, in many colours. Many are brittle.
- Tree-high mushroom-shaped obsidian growths are alive but grow very slowly (Oathbringer 97).
- The northern shores of the Sea of Lost Lights have ferns and obsidian mushrooms.
- An island further south has black trees with many-coloured leaves.
- The southern edge has leafless crystal trees with spiky limbs.
- True forests grow near the Thaylenah Oathgate and Lasting Integrity.
- Plants grow where people think about a place (Brandon). The Nexuses are large land regions that mirror open oceans,
  which few people think about.

## What's built (which biome gets what is our guess)
| Biome | Growth |
|---|---|
| `obsidian_shore` | tree-high obsidian mushrooms with a crying-obsidian underside (new `stone_mushroom` feature), glass ferns |
| `obsidian_isle` | black see-through (tinted glass) trunks with many-coloured stained-glass crowns, glass ferns |
| `obsidian_causeway` | glass ferns |
| `obsidian_wastes` | an occasional obsidian mushroom |
| `nexus_of_*` | nearly bare: a rare patch of glass ferns |
| `frosted_obsidian` | leafless crystal trees, with forking spiky limbs of pale blue glass |

Glass ferns are a new block, `glassfern`: pale cyan, glassy, faintly glowing, and shattering like glass.

## Not built yet
- Plants that shatter when walked through: built in a second pass below.
- Red trees with mineral branch tips: built in a second pass below.
- The forests near the Thaylenah Oathgate and Lasting Integrity.
- Mountains for the Nexus of Transition.
- The candle-flame souls, the sky rippling with light in a highstorm, and the road of clouds.

## Canon review (2026-12-15)
A separate agent checked this design against the Fandom wiki and Coppermind snippets. It found one conflict, now
fixed. The coloured-glass jungle had been in all three Nexuses, but canon gives them no plants and Brandon ties plants
to human thought. The Nexuses are now nearly bare, and the jungle grows on the isles, after the canon island of black
trees. The screenshot of the jungle was taken before that move. The icy frosted ground is our invention.

## Second pass (2026-12-15): fern colours
The canon review noted that many of Shadesmar's ferns are black and some are bright colours that blend like stained
glass (Coppermind, through search). Glass fern patches are now mostly black (`glassfern_black`), with pale cyan
(`glassfern`) and a few rose and amber ferns among them. The coloured ferns glow faintly; the black ones don't.

- Second pass (claude/roshar-pass2-shatter): the glass ferns (all four colours) shatter when a creature walks through them. They break with a crash of glass and leave a low stub of shards, which grows back over about 20 minutes (`shatter_regrow_chance` in the new `stormlight/plants.json`). Sneaking through spares them (`shatter_spare_sneaking`). The regrowth and the sneaking are our guesses. Checked by a GameTest, with no screenshot yet.

- Second pass (claude/roshar-pass2-mineral-trees): red trees whose limbs end in minerals, on `obsidian_isle` with the glass jungle. Canon (Coppermind, from Oathbringer): they grow on the island for the Longbrow's Straits with the black, many-coloured-leaved trees. Ours have forking trunks of red glass, knots of amethyst, calcite and raw copper at each limb's end, and amethyst clusters standing on the knots. The minerals chosen are a guess. Sources: https://coppermind.net/wiki/Special:MobileDiff/146447
- Canon check of the later passes (2026-12-16): the glass ferns and mineral trees are supported. The black jungle trees have see-through trunks in canon, so their trunks are now tinted glass instead of obsidian. Regrowth and sneaking are game rules.
