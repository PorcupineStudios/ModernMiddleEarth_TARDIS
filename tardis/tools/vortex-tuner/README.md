# Vortex map tuner

Draws the vortex's currents and dangers on one map, and changes every number live. Open `index.html` in a browser: no install,
no internet. Brief: `docs/plans/vortex-current-tuner.md` (currents) and `docs/plans/tardis-dangers.md` (dangers).

- **Maths check:** `node tardis/tools/vortex-tuner/test.mjs`, or Files > Run the checks in the page.
- **One file:** `index.html` holds four scripts: `core` (maths; also runs in workers and Node), `defaults` (starting values),
  `checks`, `ui`. `core` copies `flight/blind/Currents.java`. If that class changes, change `core` and the table in `checks`.

## Files it writes

| File | Goes to | Read by the mod |
|---|---|---|
| `vortex.json` | `data/tardis_rb/tardis/currents/` | Yes, by `CurrentTuning` |
| `vortex-dangers.json` | `data/tardis_rb/tardis/dangers/vortex.json` | **Not yet**: the dangers aren't built |
| `vortex-tuner-project.json` | Anywhere; only the tool reads it | No |

Unknown keys are kept, so the mod can gain settings the tool hasn't heard of.

## The dangers file (a proposal)

Nothing is stored in a world: the seed, the time and this file decide where everything is, as with the currents. The reference
code is `makeWorld`, `measures`, `spotsIn` and `dangersIn` in `core`.

- `cell`: the grid the currents are read on, in blocks. `damage`: the kinds of damage. `deck`: cards in each danger's deck.
- `strong_places`: areas where every danger hits `times` as hard, shaped like the currents' broken patches.
- `kinds`: each has an `id` (its seed comes from it, so the order of the list moves nothing), `beat` (seconds between hits),
  `strength`, `throws` (damage in a hit), `speed_effect` (0 to 1: how far a hit grows with the ship's speed), `breaks` (the deck)
  and a `place`:

| `place.type` | It lies |
|---|---|
| `currents` | where every condition in `when` holds: `push`, `shear`, `squeeze`, `spread`, `spin` or `broken`, `above` or `below` a value, read from the first `layers` layers and averaged `smooth` blocks each way |
| `patches` | where its own noise of size `scale` is over `above` |
| `spots` | in circles of `min_size` to `max_size`, at most one per square of `spacing`, with a `chance`. `drift` above 0 makes them ride the current for `life` seconds |

With the starting values the six dangers read from the currents lie exactly where `docs/plans/tardis-engine/vortex_places.py`
puts them, given the same currents.
