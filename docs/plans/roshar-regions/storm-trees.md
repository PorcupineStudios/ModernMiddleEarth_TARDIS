# Rosharan trees (storm_tree)

Aaron, 2026-12-21: "The trees aren't very rosharan"; "We need sources of wood, but they should be very sturdy
stone-like plants that are short and stubby". Shinovar keeps Earth's trees (canon).

`world/StormTreeFeature` (feature `stormlight_archive:storm_tree`) grows them all from JSON:
- a squat trunk (3-6 blocks), two thick at the foot where `girth` is 2, patched with stone or crem crust;
- roots that flare out over the ground and dive into the rock;
- a few thick, short limbs leaving the trunk on a slant, aimed mostly to the lee (west);
- flat pads of leaves at the limb ends, cut back on the windward (east) side.

| Tree | Shape | Canon basis |
|---|---|---|
| Markel | girth 2, tuff crust, 2-4 thick limbs, broad pads | stone-coated bark, limbs thick as a leg (TWoK) |
| Jella | crem-crusted, many short climbing limbs with small bursts | crem-crusted trunks, bursts of long needles |
| Mastwood | girth 2, 4-6 tall, limbs and pads combed west like a banner | ours (Thaylen timber) |
| Valaplume | short climbing limbs, a plume of red needles to the lee | thin red leaves (Coppermind) |

GameTest `stormTreesAreSquatAndLeanToTheLee`: each kind grows, leaves stay within 9 of the ground, more leaves west
than east, roots in the rock. Shots: `devscripts/storm_tree_shots.txt`.
Next: scalespray, breachtree, stormbent, frondtree and the Misted trees onto the same shape language.
