# The dead TARDIS: a hollowed-out wreck rebuilt piece by piece

Kayla, 2026-12-09 (with two reference pictures, kept in the project files under
`console-redesign/dead-tardis/`; the plain grey one is the base):
"my vision is a hollowed-out Tardis that is basically scraps. The Tardis is dead and doesn't have a TARDIS
soul/consciousness. what the player replaces the dead consciousness with determines the type of Tardis and may come
with special abilities. The Tardis console will be gutted and be basically just the structural-wireframe with ruined
controls and most of the console being gaps of air. The room itself will be a ruined version that barely has
structural integrity and is very scrappy. it needs to be very plain since it will be the base that
repair-characteristics replace." Also: "1.7.10 didnt have it, but i want the broken pieces to follow similar gameplay"
(the engine's broken components, fixed by clicking them holding a part), "finer details are not suitable for
minecraft. custom models will be required for a lot of this, especially the holes. multiblocks are encouraged. holes
in the wall need to not allow the player to fall into the void and the skybox of the Tardis dimension needs to be
appropriate for a Tardis dimension."

Works with `docs/plans/tardis-energy.md` (every cost is energy) and `docs/plans/console-redesign.md` (interior
styles, dimension systems).

## What the player finds
- **The wreck room**: the console room as a ruin, plain grey hull with a blue cast (reference 2), no style of its
  own. Ribbed dome with holes torn through it and the walls, roundels cracked or missing, floor plates buckled with
  gaps down to the deck below, railings bent and broken, the police-box doors at one side. Big shapes only: torn
  edges are custom models on multiblock panels, not block-by-block noise.
- **The gutted console**: only its structural frame (the ribs, the pedestal, the rim's skeleton) and a few dead,
  snapped controls. Most of the console is air. The glass column is shattered to stumps; cables hang from the frame.
- **No consciousness**: the core under the console is dark and empty. Nothing works except what a player turns by
  hand (the winder and the alternator outside, so kinetic energy can be stored).

## The consciousness
- The TARDIS's soul is gone. The player puts a new one into the core socket under the console. It decides the
  TARDIS's **type**: the style every repaired piece comes back in, and a **signature ability**.
- Data, so packs and later dimensions add their own (`tardis/consciousness/<id>.json`): the item, the style, the
  abilities (features it unlocks), its name and glow colour.
- Proposed first four (names and items are placeholders for Kayla to change):
  - **Clockwork Mind** (Create): brass and precision mechanisms. Style: the Create room. Ability: the Kinetic Port.
  - **Palantír Shard** (Middle-earth): a seeing-stone's splinter. Style: Middle-earth. Ability: the Palantír link.
  - **Bonded Spren** (Roshar): a spren caught in a gem. Style: Rosharan. Ability: the fabrial bench.
  - **Heart of a TARDIS** (standard Doctor Who): the classic. Style: standard. Ability: the classic console set.
- Until one is in, the TARDIS can't fly or repair beyond the first scraps. Swapping it later (if allowed) changes
  how new repairs look, not ones already done.
- Open question: today a TARDIS can have every dimension system round the core. Proposed: the consciousness gives
  the type and its signature ability; other dimensions' machines can still be added round the core.

## Broken pieces (the 1.7.10 gameplay)
- The room and console are split into **pieces**: a wall section, a hole in the dome, a floor gap, a console panel,
  the glass column, a railing run. Each is a multiblock region with a broken look and a repaired look per style.
- To fix one: hold the right crafted part and click the broken piece. The TARDIS pays the piece's energy and the
  piece is rebuilt in the consciousness's style. As in 1.7.10, the part is used up, and the central piece (the core
  housing) has to be fixed first.
- Each repair in the tree is a set of pieces (hull = wall and dome holes, navigation = the console's nav panel,
  power = the core's conduits, rooms = the corridor door...). The tree shows which pieces are left; there is no
  "buy" button for them any more.
- Damage breaks pieces again: each time health drops through another tenth, a random repaired piece breaks back to
  its ruin (1.7.10's hull bands), and it is fixed the same way.
- Data per piece (`tardis/piece/<id>.json`): the region in room coordinates, the broken template, the repaired
  template per style, the part item, the energy cost, the repair it belongs to.

## Holes and the sky
- A hole in a wall or the dome is open to the sky but has an invisible wall behind it (the collision-only block the
  rooms already use), so nobody falls out. Gaps in the floor drop onto the deck below, never into the void.
- The interior dimension gets its own sky (today it borrows the End's): deep blue-black with a slow time-vortex
  swirl and faint stars, so a hole shows the space between moments. Its own `DimensionSpecialEffects`, shader-safe.

## Built
- 2026-12-10 (PR #242): phase 1 and the model of phase 2: the wreck room, torn hull, breach barriers, the
  interior sky, the wreck console and its stub controls. Notes: `tardis/docs/dead-tardis.md`. Shots in the project
  files, `console-redesign/dead-tardis/v2/`. v4 (same day): the boiler under the console is replaced by the empty
  heart cradle (Kayla: "more neutral than a steam-engine. that's create's basement"), the engine ports are gone
  from the base, the duct grating is plain steel, and the gallery stair's underside faces the right way. Next: the consciousness (phase 3) picks the wreck style while empty.

## Phases
1. The wreck room (structure, from a script like `tools/create_room.py`), torn-edge hole panels and the invisible
   walls behind them, the interior sky. Real game screenshots before anything else.
2. The gutted console (a wreck console model) and the dark, empty core socket.
3. Consciousness items, data and the core socket; the four types; signature abilities hooked to the existing systems.
4. Pieces: data, clicking a broken piece with a part, energy paid, rebuilt in the style; repairs as sets of pieces;
   damage breaks them again.
5. Pieces for the Create style first (its repaired looks come from the existing Create room), then the other styles.
GameTests: a new TARDIS has no consciousness and can't fly; a fixed piece takes its part and energy and changes the
blocks; damage through a tenth breaks one; nobody falls through a hole.
