# The Teselecta
Read when: you touch `creature/teselecta/`. What it is for and how it plays: `../../docs/plans/teselecta.md`.

| Part | Where |
|---|---|
| The machine: power, shapes, scan, beam, miniaturiser, boarding, shut-down | `Teselecta` |
| What a crew came for, phase by phase | `Mission`; when one is sent: `Justice.tick`, `dispatch` |
| Crimes and standing | `Crime`, `Justice`, `JusticeRecords` (fades by arithmetic when read, nothing ticks) |
| The inside: plots, coming and going, shrinking | `Fleet` (saved), `StationBlock` (what each post does) |
| Its five parts and their panels: levers to take hold of, keys to press | `Part`, `PanelBlock` |
| Who is at which station or in the captain's chair, and whose orders count | `Stations`, `client/BridgeView` |
| What an order does to the machine | `Controls` |
| The ride in and out | `TractorBeam` (a vehicle; both sides know its path from its age), `client/BeamView` |
| Windows out of its eyes | `EyeWindows` (Immersive Portals) |
| The crew: who holds which post (saved by id, so their work counts with the inside unloaded); colonists are held through the api's `People` | `Fleet.Member`, `JusticeOfficer` |
| Sounds | `TeselectaSounds`; made by `python3 tardis/tools/teselecta_sounds.py` |
| The systems' keys and readout, wardrobe, tiles turning over | `client/` |
| Looking like something else | the shared `api/docs/disguises.md` |

## Changing it
- **Numbers**: `data/<ns>/tardis/teselecta/tuning.json`, merged across packs, `/reload` applies it (clients get it too).
- **A crime or a good deed**: a file in `data/<ns>/tardis/teselecta/crime/`: the victim (type or tag), points (negative is
  good). The heaviest that fits counts. The charge read out is the lang key `teselecta.crime.<ns>.<file>`.
- **Who it hunts near players**: entity tag `tardis_rb:war_criminals`. **Too precious to shrink**: `not_miniaturised`.
- **What it may not copy**: the api's tag `cannot_be_copied`, and `shape.max_width/max_height`.
- **A post**: an entry in `crew.posts` (where they stand, their desk, whether you can hire for it, what it `gives`), and
  lang keys `teselecta.post.<id>`. What can be given: the constants in `TeselectaTuning.Post`.
  `skill` is the colonist's skill that makes them better at it. The ids of `Part` (`neck`, `left_hand`, `legs`, `right_hand`, `systems`): that
  station works at the captain's word.
- **Who can be hired**: colonists of the player's (`People.of`), and whatever a pack puts in the entity tag
  `tardis_rb:teselecta_recruits`. Tests have made-up colonists (`TestPeople`).
- **A panel's buttons**: `controls.panels`, in rows; the names are `Controls.Act`. Run `tools/teselecta.py` after: it draws the
  panels from the same rows, with a sign for each in `SIGNS`.
- **A panel's levers**: `controls(name, pose)` in the same tool, three poses each; which one shows is set in `Stations.orders`.
- **Art, models and the inside**: `python tardis/tools/teselecta.py` writes them all. Moving a post in the structure
  means moving it in `tuning.json` too (`inside.receiver`, `helm`, `docks`, `eyes`, and `crew.posts`); a GameTest checks they agree.

## Trying it
`/teselecta spawn mine`, get in, R at something, V. `/teselecta send @s arrest|patrol|invite` skips the waiting.
`/teselecta standing @s 500` makes you wanted, `-500` commended. `/teselecta inside` goes aboard.
GameTests: batch `teselecta` (`TeselectaTests`), and `disguises`.

## Pitfalls
- Straight ahead is behind the post between the two windows for anyone in the middle of the bridge. Stations that aim (neck,
  hands, systems) stand before a window.
- A window is matched to its machine by the portal's tag (`EyeWindows.of`), not by place: walking, its view and the body are
  apart, and the pilot room saw the machine's own back.
- Teleporting a client to another world in the first second after it joins crashes Immersive Portals (dev rigs only).
- Crew find their way with `DeckNavigation`: what they must not climb on goes in the block tag `teselecta_furniture`. Off duty
  they used to stand on the desks and railings.
- Particles don't shrink: next to a shrunk player's own eyes they fill the screen (`TractorBeam` skips them for that player).
- To watch it with two players: a dev server (`online-mode=false`) and the client's launch command run twice, with its own
  `--gameDir`, `--username` and `--quickPlayMultiplayer localhost`. `/tick rate 2` and a 10x speed-up make smooth videos.
- A block can only be clicked within its own cube: stations taller than one have a `StationTop` over them.
- `Controls` lets go when nobody is aboard (`hold`, from `Fleet.tick`): tests call it themselves.
- The inside only ticks near a player or a forced chunk. Tests force the chunks round what moves, or it stops half way.
- A plot is used again, and what its last ship left behind may load later: `TeselectaContent.onJoin` turns away officers
  who aren't on the ship's roster.
- Its beam has no knockback (`minecraft:no_knockback`): pushed targets slid out of reach.
- `TeselectaTuning.current` must be declared after `CODEC`: static fields are set in written order.
- Lang keys are in their own namespace file, `assets/tardis_rb_teselecta/lang/`, to keep race branches from conflicting.
