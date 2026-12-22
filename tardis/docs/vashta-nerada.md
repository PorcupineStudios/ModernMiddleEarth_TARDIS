# Vashta Nerada (`creature/vashta`)
Read when: the task touches the shadow swarms, hives, the extra shadow, walking suits, parley or their gear.
Design and reasons: `docs/plans/vashta-nerada.md`.

## Map
- `VashtaContent.register` is the one call from `TardisRB`: all registrations and game events are in this package, so
  other creatures' branches don't collide with it. Lang and sounds are in their own asset namespace
  (`assets/tardis_rb_vashta/`; translation keys still start with `tardis_rb.vashta.`). Tab: "Vashta Nerada".
- Numbers: `data/tardis_rb/tardis/vashta/settings.json` (`VashtaTuning`), sent to clients on join and `/reload`.
- Art and sounds are generated: `tools/vashta_art.py [sheet.png]`, `tools/vashta_sounds.py`. Edit those, not the files.
- Tests: `VashtaTests` (template `dark_room`, a sealed stone box 13 x 6 x 9), JUnit `EchoTest`.
- `/vashta locate | hive | hive anger <n> | swarm <mass> | shadow <player> [off] | suit | parley` (op).

## Rules
- "Is it dark?" is only ever `Shade.light` / `Shade.dark`. Held torches count at half strength (`light.held`). Add
  other lights to `Shade.LIGHTS`.
- A swarm has 1 health; its `mass` is what counts. Hurt it with `lose(mass, source)`. `hurt` lets through only
  `#tardis_rb:vashta_burned_by` and `/kill`.
- Players are never bitten by a swarm: `Shadowed.touch` puts part of it on them, and that part bites.
- `Prey.DAMAGE` deaths: bones instead of meat (`Prey.drops`); helmet and chestplate make a `SwarmSuit`. The armour
  moves from the drops to the suit in `LivingDropsEvent`, so it is never doubled; if the armour wasn't in the drops
  (keepInventory, a grave mod) the suit wears copies with drop chance 0.
- Last chat lines are held in memory only (3 per player, gone on logout); a suit that rises saves the ones it says.
  `suit.echo_chat: false` turns that off.
- `HiveMemory` saves only what players changed. Anger is stored with its time and fades by formula.
- Hive cells ask the biome source for one biome per cell, cached; no chunk is loaded.
- A structure that is a hive of its own adds itself to `Hives.PLACES`; it is asked before forests and books.

## Pitfalls
- `VashtaTuning.get()` on a client falls back to the server's sent numbers; in single player it reads the loader.
- `SurfaceDecal` draws with `entityShadow`, which doesn't write depth and doesn't repeat its texture.
