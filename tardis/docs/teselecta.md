# The Teselecta
Read when: you touch `creature/teselecta/`. What it is for and how it plays: `../../docs/plans/teselecta.md`.

| Part | Where |
|---|---|
| The machine: power, shapes, scan, beam, miniaturiser, boarding, shut-down | `Teselecta` |
| What a crew came for, phase by phase | `Mission`; when one is sent: `Justice.tick`, `dispatch` |
| Crimes and standing | `Crime`, `Justice`, `JusticeRecords` (fades by arithmetic when read, nothing ticks) |
| The inside: plots, coming and going, shrinking | `Fleet` (saved), `StationBlock` (what each post does) |
| Windows out of its eyes | `EyeWindows` (Immersive Portals) |
| Keys, visor, wardrobe, tiles turning over | `client/` |
| Looking like something else | the shared `api/docs/disguises.md` |

## Changing it
- **Numbers**: `data/<ns>/tardis/teselecta/tuning.json`, merged across packs, `/reload` applies it (clients get it too).
- **A crime or a good deed**: a file in `data/<ns>/tardis/teselecta/crime/`: the victim (type or tag), points (negative is
  good). The heaviest that fits counts. The charge read out is the lang key `teselecta.crime.<ns>.<file>`.
- **Who it hunts near players**: entity tag `tardis_rb:war_criminals`. **Too precious to shrink**: `not_miniaturised`.
- **What it may not copy**: the api's tag `cannot_be_copied`, and `shape.max_width/max_height`.
- **Art, models and the inside**: `python tardis/tools/teselecta.py` writes them all. Moving a post in the structure
  means moving it in `tuning.json` too (`inside.receiver`, `helm`, `crew`, `docks`, `eyes`); a GameTest checks they agree.

## Trying it
`/teselecta spawn mine`, get in, R at something, V. `/teselecta send @s arrest|patrol|invite` skips the waiting.
`/teselecta standing @s 500` makes you wanted, `-500` commended. `/teselecta inside` goes aboard.
GameTests: batch `teselecta` (`TeselectaTests`), and `disguises`.

## Pitfalls
- The inside only ticks near a player or a forced chunk. Tests force the chunks round what moves, or it stops half way.
- Its beam has no knockback (`minecraft:no_knockback`): pushed targets slid out of reach.
- `TeselectaTuning.current` must be declared after `CODEC`: static fields are set in written order.
- Lang keys are in their own namespace file, `assets/tardis_rb_teselecta/lang/`, to keep race branches from conflicting.
