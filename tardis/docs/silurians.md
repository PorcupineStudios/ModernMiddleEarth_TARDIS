# Silurians
Read when: touching `creature/silurian`, its data, or anything about underground shelters, body heat or venom.
Design: `docs/plans/silurians.md` (repo root). This file: where things are and what bit us.

## Where
- Registers: `Silurians` (blocks, items, entities, effects, structure, tab). Numbers: `data/tardis_rb/tardis/silurian/`
  (`settings/`, `caste/`, `trade/`), live on `/reload`. Names: `assets/tardis_silurian/lang/`.
- Heat: `BodyHeat`; anything implementing `BodyHeat.ColdBlooded` is warmed by heat rays instead of hurt by Silurians' shots.
- A shelter is its core (`ShelterCoreEntity`); `Shelters` indexes the loaded ones, hears game events and decides who is
  an enemy. Noise is a value and a tick (`Noise`), decay computed on read. `/silurian` shows and changes all of it.
- Structure: `ShelterPlan.at(x, y, z)` gives any block from the seed, nothing stored; `ShelterPiece` writes it and the
  ring on the surface. Biomes: tag `has_structure/silurian_shelter` (vanilla ones only so far).
- Behaviour: `SilurianGoals`, one class per goal, each asks the caste data if it applies.
- Art: `tools/silurian_art.py` paints every texture and writes models, blockstates and block loot. Edit it, not the output.

## Checking
- Tests: `SilurianTests` (11), batches `silurian*`; `-Dringbearer.gametest.only=silurian.*` runs only those.
- Pictures: `tools/silurian_shots.py world`, then `... shots <dir> [views]`. Rebuild the world after a `ShelterPlan` change.

## Pitfalls
- `ProjectileUtil.getEntityHitResult(level, ...)` returns the entity's feet as the location; clip the box for the real point.
- `RenderType.lightning()` culls back faces: a flat beam needs both windings.
- Seats: the entity type needs `ridingOffset`, or a biped rider stands on the saddle.
- Blue grass is not in `#minecraft:dirt`, so that trees don't grow inside the ring. Snares list it themselves.
- The GameTest server reads `run/server.properties`: a `level-name` left there makes the tests run in, and wreck, that world.

## Colonists
Race file `data/tardis_rb/ringrealms/race/silurian.json`, weight 0, so none arrive by chance. Still to do when the
colony mod can ask a mod whether a race is willing: treaty holders only, and a head model.
