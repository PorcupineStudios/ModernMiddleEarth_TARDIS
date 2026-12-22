# The Ood

Read when the task touches `creature/ood`, the Ood Sphere, or a colonist race from this mod. Why it plays this way:
`docs/plans/ood.md`. All of it registers from `OodContent.register` (one line in `TardisRB`), and its English is a file
of its own (`assets/tardis_rb_ood/lang/`).

## Where things are
| What | Class | Data (`data/tardis_rb/tardis/ood/`) |
|---|---|---|
| The field (grief) and each player's standing | `OodSong` (griefs per world, standing once for all worlds) | `tuning/main.json` (`OodTuning` says what each number does) |
| The creature: condition (wild, captive, free), role, order, what holds its mind | `Ood`, `Condition` | `role/*.json` (names, looks) |
| What can take a mind: eye colour, reach, spread, lines | `Influence` | `influence/*.json` |
| Orders | `task/OodOrder` over `task/OodTask` types | `order/*.json` |
| Singing together | `Communion` (in memory; a restart ends one) | `tuning` `choir` |
| Elders' dreams | `Dream` (`way`, `weather`, `words`) | `dream/*.json` |
| Damper, Ood Brain, gauge, translator sphere | `DamperBlock`, `OodBrainBlock`, `GaugeItem`, `TipItem` | recipes, loot |
| Talking | `OodNet`, `client/OodScreen` | |
| The Ood Sphere | `world/OodStructure` | written by `tools/ood_world.py` |

Operators have `/ood field|grieve|calm|standing|talk|communion` for testing.

## Things that aren't obvious
- **Dampers and the Brain are points of interest**, so finding one never scans blocks. A damper hides grief, it doesn't
  remove it: `pent` is what is there, `felt` is what gets out.
- **Nothing takes an Ood that stands in a communion's ring** (`Ood.open`). Without this a red-eyed captive near by, or
  the Beast below y -40, could break a song that has only just enough singers.
- `red_eye` is an influence like the others, but driven by the field (`"grief": true`).
- An order the captive Ood carry out adds grief each time; free Ood add none.
- Structures look for level ground within two chunks of their spot, because the Ood Sphere is steep; `dataLoads` checks
  that at least 8 of 36 spots work and logs the nearest.
- GameTests: each has its own batch, since grief carries 48 blocks.
- Not tied into time travel yet: a visit to the past doesn't show the grief of that time.

## Adding to it
- **An order**: a file naming a task type. A new type: extend `OodTask`, register it under an id (see `OodTask`).
- **A mind that takes them**: a file in `influence/`.
- **A look**: `tools/ood_art.py` paints every texture and writes the model's shape (`client/OodShape`, generated: change
  the script). `ood_sounds.py` makes the sounds. `ood_shots.py` takes pictures in the headless client; run the GameTests
  first, it uses their world.

## Colonist races from this mod (shared by every race)
Ring Realms already has races as data, so a race of ours joins it with three pieces, none of which need Ring Realms
installed:
1. `data/tardis_rb/ringrealms/race/<id>.json`: what it is like (stats, food, passions, jobs it refuses). `weight` is
   how often it turns up; 0 keeps it out. The Ood are at 0 until colonies are made ready for them.
2. `RegisterProvidersEvent.colonistRace(...)`: a `ColonistRaceProvider` that says how willing it is to join this owner
   (a factor on the weight). The Ood answer with their standing: none for the feared, more for kin.
3. On the client, `ColonistHeads.register(race, head)`: its own head model on the colonist's body, whose skin comes from
   the race file.
