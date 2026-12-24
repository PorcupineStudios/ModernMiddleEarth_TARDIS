# Shadesmar's bead ocean (2026-12-22)

The sea of glass beads as something you play with, on top of the Shadesmar that phase 1 built. nor asked for it
("make a thread for shadesmar's beads", "automated with minimal input", 2026-12-21), so the choices below marked
**default** were made without asking and are easy to change.

## Canon (paraphrased; Coppermind "Rosharan subastral" and Reactor's Oathbringer reread, chapter 89)
- Each bead is the soul of an object in the Physical Realm. Touching one gives an impression of the object; Investiture
  makes that easier.
- Beads give no buoyancy and can't be swum in. They force their way into the mouth and smother you. They have waves and
  strong currents, over a solid floor.
- With Stormlight a bead's soul can shape the beads round it into its object. Shallan raised a copy of a rooftop and a
  large door and crossed on the two by turns. Shapes last longer when fed more Stormlight.
- Walking on loose beads isn't in the books, and isn't in the game.

## How it plays
| What | How | Default chosen |
|---|---|---|
| Sinking | You sink. Holding jump keeps your head up while your breath lasts, less and less; never more than head and shoulders out | out of breath in about 11 s of struggling, 8 s if you don't |
| The shore | Against rock, holding jump climbs, and on up the bank to 4 blocks above the beads, so a fall near land is survivable | about 15 blocks' reach |
| Currents | A slow drift that turns over space and minutes | half a block a second |
| Holes | Below the bead line beads run into empty blocks beside and under them, like an endless spring | on |
| Feeling for a soul | Empty hand on the beads. The object is one that stands at the matching place on Roshar if that chunk is loaded (reaching loads it), else one from the data's lists | certain with Stormlight, 35% without |
| Shaping | Use the bead on the sea: a flat shape, or one that stands up as cover. In the beads yourself, you rise on it | a door is 3 by 5, a roof 7 by 7 |
| How long it lasts | Firmness runs down, the last step looks cracked, then it is beads again. An infused sphere touched to it (or a sneaking empty hand) renews the whole shape | 40 s from spheres, up to 80 s from better sources |
| Cost | Paid from Stormlight held in the body, then infused spheres | a door is 0.3 of a mark from spheres |
| Arriving | Crossing from Roshar into beads leaves you your breath for a moment: time to find a bead and rise | 5 s |
| Radiants | Stormlight held in the body stands in for breath | 0.01 of a mark a second |

Anyone with an infused sphere can shape beads. In the books the talent is rare; the game lets everyone, dearly, and
leaves the better prices and firmness to Lightweavers and Elsecallers.

## Where it is
- `shadesmar/`: `BeadSea` (movement, breath, currents, flow), `BeadSouls` (which object a bead is),
  `BeadShaping`, `SoulBeadItem`, `StormlightSupply`, `BeadSettings`, `ShadesmarBeads` (registration).
- `block/BeadsBlock`, `block/FirmBeadsBlock`; `client/BeadSeaClient` (fog under the beads, ripples on top).
- Numbers: `data/stormlight_archive/stormlight/beads.json`. Souls and their shapes: `data/<ns>/bead_souls/*.json`.
  Both reload; the numbers are sent to clients. Textures and names: `tools/beads.py`.
- **Radiant Stormlight plugs in** through `StormlightSupply.register(Source)`: what it holds, its price
  (`costFactor`), how firm its shapes are (`firmness`), and whether it stands in for breath.
- **Spren and other natives** go in the entity tag `stormlight_archive:bead_dwellers`: the beads leave them alone.
- **Look** (2026-12-24, after nor asked why it hadn't been made any better looking):
  - The sea near you (72 blocks) is `client/BeadSurface`: a sheet over the sea's flat face, heaving with a slow swell
    that dies down at shores and round shapes. The shader `bead_sea` draws each bead on it as a ball of glass and a
    road of light under the sun; far beads run together. Beyond it, and with the client setting `bead_sea_detail` off
    or a shader pack on, you see the block's own texture (`tools/beads.py`, `sea`), kept to the shader's colours.
  - Ripples: a damped wave field, 128 cells of half a block round the camera, stirred by moving bodies, handed to the
    shader as a texture (`client/BeadSeaClient`).
  - Under the beads: glass pressed against your eyes (shader `under_beads`), darker the deeper you are.
  - Shapes: each face of a firm block is 8 by 8 beads in the colours of the object whose soul it is, read from the
    game's own block textures (`client/FirmBeadsModel`, `SoulPicture`; `FirmBeadsBlockEntity` remembers which piece it
    is). On the last step they go dark and beads drop out.
  - The sky (`client/ShadesmarSky`): black, one small sun that never moves, long thin clouds that all point to it.
  - The sea is no longer see-through, which also ends the vanishing patches (vanilla laid an old translucent draw order
    on a rebuilt chunk section).

## Done when
`gametest/BeadTests` (run inside `WorldTests.shadesmarHasBeadSeasOverRoshar`): bodies sink and are smothered but can
climb out at the shore; beads close over holes; every soul in the data has real objects and a bead can come from what
stands on the land; a shape costs Stormlight, lifts you, wears down, is renewed by a touch and goes back to beads.

## Not built yet
- Ships on the beads (pulled by mandras) and the spren cities: phase 5 of `stormlight-archive.md`.
- Beads swarming towards whoever holds Stormlight, and going home to their object if not stored.
- Shapes that move, and steering a shape's form with the Transformation Surge.
