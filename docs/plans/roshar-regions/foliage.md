# Rosharan foliage (pass 27)

Aaron 2026-12-21: standard leaves aren't viable on Roshar, and a recoloured leaf cube reads as a cheap copy of
vanilla; he wants the whole style to be different. So no tree outside Shinovar grows a cube of leaves. Each species
grows one of four storm-proof forms (block/FoliageBlock), with its own models (two shapes, each turned four ways) and
a texture drawn by the export from the species' colour ramp, not taken from a vanilla leaf texture.

| Form | Looks like | Collision | Folded (storm) | Species |
|---|---|---|---|---|
| frond | stiff ribbed blades from a stony knob | the knob | blades shut round the knob | frondtree, hingetree, stormbent, scalespray, dendrolith, gnarlroot |
| pad | tiered plates with a shell rim and growth rings | the plates (stand on them) | a low dome | markel, lakefruit, sinkwood, breachtree |
| tendril | tufts of thin ringed stalks with pale bulbs | none | short stubs | mastwood, thistle, valaplume, drop-dead, vivim, jella (gold, rose) |
| banner | long leaves in ladder rows on one side of a rib | the rib | hung flat against the rib | stumpweight |

Canon check (2026-12-21, sources Coppermind and Fandom summaries):
- Markel's branch ends carry shells that open and close (sketchbook art), which suits the pads.
- Jella has long, thin, retractable leaves, so it's tendrils, not pads.
- Stumpweight has banner-like leaves only on its lee side, in ladder rows (TWoK 37), so it's banners.
- Scalespray's crown of fronds withdraws, and our fronds fold.
- Vivim's branches wind into a wall (OB 10). The branch blocks block, and only the leaf tufts let you through.
- Canon gives no rule limiting foliage to these forms. They are our choice for a single, recognisable Rosharan style.

GameTest: RegionTests.rosharFoliageIsNeverALeafCube. Shots: devscripts/foliage_shots.txt.

Pass 28: banners all point west, the lee of storms that come from the east (no facing state needed, since highstorms
always blow east to west), and breachtree pads carry white cotton bolls.

## Small plants redrawn (pass 29)
Six small plants were recoloured vanilla silhouettes: frillbloom (fern), blackbane (fern), knobweed and bellbloom
(lily of the valley), winterwort (oxeye daisy) and goldgrass (grass). Each now has its own drawn shape:
- Knobweed: rigid knobbed stalks, each with a frond fan on top (TWoK 23).
- Blackbane: narrow dark leaves ending in a three-way prong (TWoK 2, 11).
- Frillbloom: ruffled frills on short stalks.
- Winterwort: a low rosette round a spike of beads.
- Goldgrass: curved blades growing out of a dark burrow mouth.
- Bellbloom: a grey stalk with pale bells shaped like shells.

The last four are our own designs.

Pass 30 redrew the rest:
- Longroot: a pale root along its stone crack (TWoK 37).
- Fourleaf: four round leaves.
- Truthberry: stiff stalks with berry clusters.
- Eyes of Ishi: a spiky bush with big dark-eyed yellow flowers (Coppermind, from the world guide).
- Frostleaf: small thick leaves swept downwind. Fallen frostleaf: loose leaves on the ground.
- Marat grain: a segmented seed head on a stalk out of its burrow.
- Glass ferns: straight shards with bright edges.

Shot: devscripts/small_plant_shots.txt. Only the coral-shaped plants (shalebark fans, fingermoss, spirebud, emberbloom,
marat polyp) still keep vanilla silhouettes. Coral reads as reef life, which suits Roshar.

Pass 73 (2026-12-22): rock moss. In the re-shot portraits, the bright Overworld moss patches (Marat's grain sea, Hexi's
hollows, the Misted foothills, the vivim vale, Babatharnam and others) read as English lawn. Ten ground patches now
use `rock_moss`: a crust of storm-hardened moss on the rock, olive and grey, mined with a pickaxe but soft underfoot
(CC0 ambientCG Moss002, recoloured; our own idea, consistent with canon's hardy, stone-hugging plant life). Kept bright on
purpose: the living patch round a broken Aimian fabrial, and the chasm floors. GameTest `rockMossIsStoneUnderfoot`.
Sheet: /mnt/project-files/stormlight/biomes/_rock_moss.jpg.
