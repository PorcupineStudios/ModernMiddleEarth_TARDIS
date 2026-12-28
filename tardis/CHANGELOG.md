# Changelog: TARDIS: Ring Bearer

All notable changes to this mod. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow
[semantic versioning](https://semver.org/) and are tagged `tardis-v<version>` (see the root `CLAUDE.md`).

## [Unreleased]
First release (0.1.0) in development. Nothing has been released yet.

### Added
- Wiring: 1-pixel cables that lay themselves along floors and walls (Wire Spool), the Splitter, the Signal Plate to and
  from redstone, and logic panels in three sizes with a breadboard screen: gates, comparing, maths, timing, memory with
  1, 8 or 64 values, and ten ready-made boards. Nodes grow a new socket when all are used; a wire let go over bare
  board lists the nodes it fits; nodes drop into wires, swap kind, and several can be made into one node of your own, which opens, is saved
  for every world, and changes in all its copies at once. The large panel holds 64 nodes.
- Buses of 4, 8, 16 and 32 lines that join machines port by port by name, hubs where they branch, consoles (desk, table,
  wall) with controls the player chooses, an editor for controls, free labels and where the wires come out, display screens that join and are cheap to have many of, covers that hide wires, and wire inspection.
- The crashed, dead TARDIS and its repair tree; rooms, the Architect and the Regenerator; the console and engine.
- Short hops, the time vortex, free flight, dimensions and space; time travel with paradox; the see-through door.
- Room and corridor themes: each interior version builds added rooms, shells, corridors and ducts in its own blocks
  (data `tardis/theme/`, block slots swapped 1 for 1, custom room and hull overrides), restyled in place on a change.
