# Vashta Nerada: the shadows that melt the flesh (2026-12-22)

"Not every shadow, but any shadow." Microscopic, airborne, meat-eating swarms that hatch in forests, look like shadow,
and strip a body to bone in seconds. This plan turns that into a survival threat fought with light and care, not
swords. All of it is original code, art and sound; nothing comes from the BBC.

## What it plays like
1. **Count the shadows.** In an old, dark forest (Mirkwood, Fangorn, the Old Forest, a dark oak wood) patches of
   ground are darker than they should be, and they move. Drop meat on one and it is bone before you blink.
2. **Light is the only wall.** A swarm can't enter lit ground, waits at the edge of your torchlight, and big ones put
   lights out one by one. Weapons pass through it; light burns it.
3. **You have two shadows.** Touch a swarm in the dark and part of it follows you: a second, person-shaped shadow
   everybody can see. From then on each second in the dark uses up its patience. When that runs out it feeds.
   Bright light for long enough starves it; so does a jar.
4. **Hey, who turned out the lights?** Whoever dies to it wearing a helmet and chestplate gets up again: a skeleton in
   their armour with the swarm inside, safe from light, repeating the last things they said as the words wear away.
   Beating it is how you get the armour back, and lets the swarm out.
5. **They can be reasoned with.** A suit gives a swarm a voice. With a neural relay you can ask for safe passage, make
   an offering, or pledge to leave its trees alone, and then it hunts monsters in its forest instead of you.
6. **Books are their forests, pulped.** A big library kept dark hatches a swarm of its own. Light your library.

## Where they are: computed, not stored
`Hives` works out from the world seed which cells of the map hold a hive: a seeded centre per cell, kept only where
the biome there is in `#tardis_rb:vashta_forest`, strength falling off from the centre. Libraries are counted from the
bookshelves round a player. `HiveMemory` (saved) only holds what players changed: anger (fades by formula), pledges and
safe passage. An untouched world stores nothing.

## Pieces (`tardisrb/creature/vashta`)
| Piece | What it does |
|---|---|
| `VashtaTuning` | Every number, `data/<ns>/tardis/vashta/settings.json`, reloads with `/reload` |
| `Shade` | The one answer to "how light is it here": block and sky light now, plus lights players hold |
| `VashtaSwarm`, `ShadeNavigation` | The swarm: mass instead of health; paths only through the dark; hunts, feeds, splits, snuffs lights |
| `Prey` | What can be eaten (tags), meat to bone, what is left of a body |
| `Shadowed` | The extra shadow on a player: patience, starving, feeding |
| `SwarmSuit`, `Echo` | The walking suit, and last words that wear away (a function of the line and its age) |
| `Hives`, `HiveMemory`, `HiveDirector` | Where hives are, what players did to them, when swarms come out |
| `Parley`, `VashtaNet` | Talking to a hive through a suit |
| `gear/` | Photon torch, sunlamp, shadow counter, neural relay, containment jar, expedition suit |
| `client/` | Shadow drawn on the real ground (`SurfaceDecal`), the extra shadows, the suit, the parley screen |

## Rules other features can use
- Tags: `#tardis_rb:vashta_forest` (biomes), `vashta_books`, `vashta_snuffable` (blocks), `vashta_meat` (items),
  `vashta_inedible` (entity types), `vashta_burned_by`, damage type `tardis_rb:vashta_nerada`.
- `Shade.LIGHTS`: register anything else that throws light (dynamic light mods, a colony lantern, a sonic).
- `VashtaEvent.Latch` (cancellable) and `VashtaEvent.Devoured`.

## Later
- Colonies: colonists refuse to work in an infested wood; a pledged hive as a colony's night watch.
- A Library: a structure with a core, data ghosts in the walls and thousands of dark shelves.
- A light-detecting sonic app for The Cyberman Mod's screwdriver.
- Time travel: hives younger and weaker in the past.
