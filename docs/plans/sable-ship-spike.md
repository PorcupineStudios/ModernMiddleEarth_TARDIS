# Sable ship spike (scratch branch `claude/sable-ship-spike`, not for merging)

Question: can Sable (the sub-level library under Create Aeronautics, NeoForge 1.21.1) carry Shadesmar's ships, with
ships floating on the bead sea while bodies sink? Tried with Sable 2.0.6 (and 1.2.2 for the NPC check) and the Sable
Pathfinder add-on 1.4.0, on a sea_of_lost_lights column at about -3888, 3968.

How to run: `-Psable` copies Sable and the Pathfinder into `run/mods` (`-PnoPathfinder` leaves the add-on out).
Scripts: `devscripts/sable_ship_spike.txt` (float, blocks, riding, sinking), `sable_npc_spike.txt`,
`sable_visuals_spike.txt`. For shaders, put Sodium 0.8.13, Iris 1.8.14-beta.1 and Distant Horizons jars in `run/mods`
too: Sable 2.x refuses Sodium below 0.8.12, and Sodium 0.8 doesn't load from the dev classpath (jar-in-jar).

## Results
- Floating: Sable's buoyancy treats any block whose state is `liquid()` as fluid. Adding `.liquid()` to the beads'
  properties is the whole change: a 13x9 oak raft dropped from y 72 plunges to 60.5, bobs and settles at the surface in
  about 6 s. Without the flag it falls straight through. Bodies still sink (BeadsBlock.entityInside): a player put in
  open beads was at y 55 five seconds later. Vanilla reads `liquid()` only to keep spawns, falling blocks and
  /spreadplayers off a block, which suits beads.
- Buoyancy is one fixed constant for every fluid (as water); draft comes from block mass/volume (Sable tags, wood is
  "light" and floats half sunk) or the dimension's gravity (`dimension_physics`). Bead drag is strong: a push of 300
  stops in about 2 s, so ships need a steady force (an AI helm) to travel.
- Blocks on board: chest opens (its item there), lever toggles, blocks break; a player on deck rides along when the
  ship moves. Under Iris + Complementary Reimagined the ship and a mob on it draw correctly, moving or still.
- NPCs: a husk put on the deck walks across it to a target, with or without the add-on (Sable itself handles that).
  From a pier: without the add-on the husk stops at the pier's end; with it, it steps onto the deck edge and sticks
  there (same with Sable 1.2.2, the version the add-on was made for).
- Server cost: 25 rafts (234 blocks each) on the bead sea took the dimension from 0.4 to 8-9.5 ms a tick, the same
  idle or moving; samples show the time in Rapier's native step. About 0.35 ms a ship.
- Distant Horizons: inconclusive here; at 180 blocks neither the ship nor the (world-block) pier showed through the
  fog. The separate add-on "Separate Sable Render Distance" exists for drawing sub-levels at DH range.

## Licences
Sable: PolyForm Shield 1.0.0 (use and redistribution allowed, not in a competing product). Sable Pathfinder: All Rights
Reserved (a pack can link it, we can't patch or ship a copy).
