# Crem

Settled with Aaron 2026-12-21. Replaces the crem rules in `highstorm-shelter.md`: windward faces are scoured clean, not
splashed. A readable version with a drawing: https://claude.ai/artifact/2UxZeCEMhWufVWSE2MdaiD

## The design
- Crem lies by the storm shadow that shelters players. The lee side collects, more the deeper in the shadow; east faces
  and open tops are scoured clean.
- **Soft crem** arrives with each storm and thins, turning patchy, until the next. It coats any block, modded ones too,
  stored beside the blocks. Not on mobs or dropped items.
- **Hard crem** builds slowly in the deepest lee: banks of crem-stone west of ridges, boulders and walls, crag and tail,
  that stop inside the shadow's edge. The land must not flatten, and nothing may depend on the order chunks load in.
- A chunk that missed storms goes to the right state in one step.
- A dusting is cosmetic; past a threshold, blocks you use are locked until scraped with a chisel.

## How it is built
- `weather/crem/CremRules`: the arithmetic, tested on its own. A bank's final height comes from the land without any
  crem-stone, within a chunk's reach, so it can't feed itself.
- Our own additions, to confirm: banks are at most `bank_max` high and grow only on natural ground
  (`#crem_bank_ground`). Filling the whole shadow would bury valleys, the Shattered Plains' chasms and city streets.
- Banks come before soft crem, and a chunk's soft crem waits for its neighbours' banks, so load order doesn't show.
- New chunks start fully weathered. Chunks saved before crem existed start clean.
- `client/crem/CremShell` bakes the coat into the chunk mesh: six patch textures cut from one noise, then a shell 1 to 3
  pixels thick.
- Size, measured in new land (seed 1221): Shattered Plains 496 bytes a chunk on average and 3.6 KB at most; open
  highlands 110 bytes and 840. Four bytes a coated block before the save file's own compression.

## Open questions (what the first version does)
| Question | Now |
|---|---|
| Crem per storm, thinning | 5 levels a storm, 3 thinned before the next |
| When an untended base locks | level 10, the 4th storm in deep shelter |
| Banks: height, rate | 4 blocks at most, a block per 8 storms |
| Banks on paving and in cities | no, natural ground only |
| Roofs | protect fully |
| Other ways to clean; does cleaning drop crem | none; no |
| A cured crust on a block | not built |
| Hoppers, redstone; doors, levers | don't jam; don't lock |
| Other dimensions | Roshar only |

## Not built
Curing in place, drips and roof collapse, crem as armour, a sign in the world of how soon a block will lock.
