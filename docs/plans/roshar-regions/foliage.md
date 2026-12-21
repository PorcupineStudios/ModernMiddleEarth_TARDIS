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
