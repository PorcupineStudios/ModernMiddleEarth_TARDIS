# Sontarans (built 2026-12-22)

Code `creature/sontaran/` (one `Sontarans.register` line in `TardisRB`), tuning `data/tardis_rb/tardis/sontaran/`, art
and sounds `tools/sontaran.py`, pictures `tools/sontaran_shots.py` (needs `tardis/run/world` from a GameTest run). Plan:
`docs/plans/sontarans.md`. Lang and sounds have their own namespace, `tardis_rb_sontaran`.

## Data (all live on `/reload`)
| File | What |
|---|---|
| `settings.json` | vent, squad thresholds, honour, duel, weapons, sphere, vat limits, how many barks per occasion |
| `rank/<id>.json` | a rank: look, body, weapon, duty, authority, weight (0 = never picked at random) |
| `campaign.json` | invasion stages: spheres, crews, beamed waves, emitter, `vat` (soldiers the first sphere's vat is good for) |
| `clone/<id>.json` | what a vat grows: rank, pattern item (shown to the vat, not used up), paste, cells, ticks |
| `ringrealms/race/sontaran.json` | the colonist race for Ring Realms (small weight: rare newcomers), with three batches (`subrace/`), its own day (`schedule/`), lines (`bark/`) and relations |

A new rank needs `rank/`, a skin `textures/entity/sontaran/<look>.png` and the lang key `<ns>.sontaran.rank_name.<id>`.

## How it works
- **Vent** (`ProbicVent`): a pure test of where the blow came from and how high it landed.
- **Squads** (`Squads`, `Squad`): never saved. Members save a squad id; the squad is rebuilt from who is loaded.
  `Tactics` picks the order and `Formation` the places, both pure (unit tests in `SontaranRulesTest`).
- **Loyal** soldiers have an owner, and their squad id is the owner's UUID. The swagger stick commands them.
- **Campaign** (`war/Campaign`): one saved record per level. `/sontaran campaign start [stage]` to try it.
- **Emitter**: found through `EmitterField`, filled in the block entity's `onLoad`, which runs a tick after placing.
- **Helmets** (`Sontaran.wantsHelmet`, `helmet` in settings): bare on arrival and in peace, on some seconds into a
  fight; a rank with `"helmet": "hurt"` (commander, general, medic) and a share of soldiers (`bare`, by UUID) only
  once hurt; a blow to the vent knocks it off; the owner sneaks with an empty hand to keep it off or give it back.
- **Colonist skins** are on the player's body (`colonist_skin` in `sontaran.py`), as Ring Realms draws colonists.
- **Clone vat** (`vat/`): saves when the clone began and how long it takes, so it grows while unloaded. "Idle" is
  `growing == null`, never a negative time. No owner = the Empire's: it feeds itself until its batch is spent. A swagger
  stick takes it over when no Sontaran who can still fight is within 16 blocks. A finished clone waits in the tank while
  the way out is blocked or the owner has `most_loyal` soldiers loaded (only loaded ones are counted).
- **Their armour on a player** (`gear/Suit`): the whole suit cuts blows from the front and passes for a Sontaran beyond
  `suit.notice` blocks (not after a grudge); the cuirass has the vent, which takes `suit.vent` times the damage. Bones are
  in `sontaran/suit.json`, named `<vanilla part>_<slot>`; the item models are the same boxes. It drops from soldiers
  killed by players and lies in spheres; there is no recipe.

## Rutans (`creature/rutan/`, data `tardis/rutan/settings.json`)
- Natural shape only so far. It glows for `shock.charge` ticks, then `Discharge` leaps from the target to whoever is
  near, less each time; water and metal armour (tag `rutan_metal_armour`) make it worse, and a block of the tag
  `rutan_grounds` (lightning rods) near the target takes it all. Fire hurts it more, cold and falls don't, lightning heals.
- The arc's points go to clients in one synced tag; `RutanRenderer` draws everything from the time, with no model file.
- They come alone in thunderstorms (`arrival`) and after the first sphere of a campaign stage with `rutans`.
- Attributes are set from the settings each time one enters a world, so changed numbers reach old ones.
- **Shapeshifting** is to use the shared `api/disguise` once that is in main. Don't write another.

## Pitfalls
- GameTests that care who is near use their own batch (`sontarans_vats`): neighbouring tests stand 12 blocks apart.
  Run them all with `-Dringbearer.gametest.only=sontarans.*` (the pattern must match the whole batch name).
- `tools/sontaran.py` rewrites every `.ogg` with new bytes even when nothing changed; pass `--no-sounds` for art only.
- A test where mobs fight uses the template `arena` and its own batch. The game puts barriers round a test's template
  and spaces tests by its size, so on `empty` (one block) they stood in barriers and in each other's plots.
- Never call `helper.onEachTick` inside a callback: it changes the schedule being run and can crash the test server.
- The client can't be told to stop drawing a jammed bow, so the emitter also puts it on a short cooldown.

## Not built
Rutan shapeshifting, osmic projector. Colonists: willingness by honour and their own 3D head wait for the shared
colonist hook; how a colony with Sontarans balances out over years has not been played.
