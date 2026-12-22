# The Surges (package `surge/`, client `client/surge/`)

The Radiant Surges designed in `docs/plans/radiant-ideals.md`, built once each. Not designed, so not built:
Transportation, Cohesion, Tension.

## How it fits together
- **Who holds what** comes only through `SurgeUser` (order, Ideal, squire or not, Stormlight). Nothing else in the
  package knows about oaths.
- **An order's tier is data.** `data/stormlight_archive/surge/<surge>.json` is layers, each replacing keys of the one
  before: `base`, `ideals` (all up to the Radiant's), `orders.<order>.set`, `orders.<order>.ideals`, `lesser` (squires).
  `modes` lists what the Radiant can do, so an order gains a power by naming it. Never copy a Surge for an order.
- **The server decides and pays**; the client sends key presses. What a player moves by (lashing, slide) is worked out by
  their own client from the same numbers, sent to it.
- **Fields** (`SurgeField`, `SurgeFields`): Stormlight left on a place for a while: a sticky coat, a pull, slick
  ground, a wall of light. Not saved.
- Everything reloads with `/reload`. Changing a block fires the normal break event, so claims and oaths hear of it.

## Controls (Options > Controls > Stormlight Archive)
R and C use the order's first and second Surge; B changes the first's mode (sneaking: the second's; or hold B and
scroll); X lets everything go, doubles and false walls too.

## What each does
| Surge | Modes | Tiers |
|---|---|---|
| Adhesion | Full Lashing: coat the block you look at, or what a creature touches. How firmly it holds: `grip.json` | base |
| Gravitation | Basic Lashing: fall the way you look; again the same way adds a Lashing; walk on what you land against. Reverse Lashing: a point that draws creatures and bends arrows | base |
| Abrasion | Slide (sprint: a boost). Slick ground: others slip and fall | Edgedancers cheaper and nimbler |
| Division | Hold: unmake a block (no drops), or burn the very part of a creature touched, and its armour. Smelt: a furnace in the hand | Dustbringers heat up, scorch and spill until they master it; Skybreakers base |
| Progression | Hold: heal who you look at, or yourself. Growth: plants near where you look | Edgedancers quick, on the move; Truthwatchers standing still, slower and stronger, cures and lifts curses from the Fourth |
| Illumination | Truthwatchers: sight (the invisible, unopened loot, weak points, illusions; shared from the Third), scrying from the Third (`ScryingArt`, on the API's `scry/`: Roshar's cities and players in range), storm foresight at the Fifth. Lightweavers: a double, a false wall, disguise as a race they have met (the API's `race/Disguises`) | the order's list of modes |
| Transformation | The ten Essences on a block or a dropped item | base |

Damage type `stormlight_archive:division` is in the tag `divides_carapace`, which a chasmfiend's plates give way to.

## Defaults chosen while building (nor hasn't confirmed them; all data)
- Adhesion's strength rating per mob: by body size, with overrides (bosses and players break free sooner each time).
- Edgedancers' slide is cheaper, turns faster and loses less speed.
- Growth ages crops. Vines that entangle are not built (only proposed).
- Lashed, the camera stays upright.
- Dustbringers lose control by holding Division too long, not by bare chance.
- A Lightweaver wears only races they have met (`disguise_known_only`), at that race's size. Roshar has no races of its
  own yet, so there are only LOTR's, when that mod is installed.
- Skybreakers, Bondsmiths and Elsecallers, and the Dustbringers' slide, use the base until their layers are designed.

## Tests
`surge/SurgeTests` (GameTests; beside the code because they call package-private methods).

In a running client: `devscripts/surge_shots.txt` uses the Surges and takes pictures. A push that changes it (or running
the workflow by hand) runs it on GitHub (`.github/workflows/stormlight-screenshots.yml`); the pictures are the run's
artifact, and small copies are in its log.
