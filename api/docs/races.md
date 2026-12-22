# Races and disguises

What race a player is, how big they are, what they are drawn as, and looking like something else. Moved from the LOTR
port on 2026-12-22 so any mod can add races and build illusions on them. Code: `race/`, `client/race/`, mixins
`RaceCrouchMixin`, `RaceHungerMixin`, `client/RaceSkinMixin`.

## A race
`data/<ns>/ringbearer/races/<id>.json` (`race/Race`), reloaded with `/reload`:

| Field | Meaning |
|---|---|
| `name`, `description`, `order` | the picker's text and place (`race.<ns>.<id>` in a lang file wins over `name`) |
| `scale` | body size; hitbox, eyes and camera follow it (`minecraft:generic.scale`) |
| `max_height`, `crouch_height` | cap on the standing hitbox in blocks; factor on the crouching one |
| `attributes` | attribute id to amount added (health, reach, speed) |
| `hunger`, `temperature` | hunger drain; the climate it likes (`race/Climate`; a mod with weather acts on it) |
| `model` | the body it is drawn on (below); left out: the vanilla player |
| `skin`, `female_skin`, `own_skin` | the race's skins, and whether the player's own skin is converted instead (default) |

A mod may keep fields of its own in the same file and read them with its own `CodecJsonLoader` on
`ringbearer/races`: LOTR's factions, starting alignment, home and settlers (`player/LotrRaces.Extra`).

- `Races.of(player)`: their real race. `Races.shown(player)`: what they look like.
- `Races.choose(player, race, female)`: they picked it. Posts `RaceChosenEvent` (`first()`: give starting gifts). Check
  first whether they may; `Races.set` is the operator's way, without the event.
- `Races.tuned(server, id)`: the race with this world's admin changes (`RaceTunes`).
- The picker screen, the admin screen and `/lotr_race` are still LOTR's, because they are drawn with LOTR's `ui/` kit.
  They list every mod's races. A mod that ships races to a pack without LOTR needs a picker of its own that ends in
  `Races.choose`.

## A body
On the client, in `EntityRenderersEvent.RegisterLayerDefinitions`:
`RaceBodies.register(id, new Body(layer, root -> model, ownSkins, fit))`. `ownSkins`: players' skins can be converted
to it, by the rules in `assets/<ns>/ringbearer/race_skin/<path>.json` (`hair_rows`, `feet`, `hang`, `ears`, `ear_y`,
`goblin`, `orcish`, `beard`; `client/race/RaceSkinRemap`). `RaceBodies.addLayer` draws something more on every body.
Client config `ringbearer_api-race-client.toml`: `race.skins`, `race.ownSkins`.

## A disguise
```java
Disguises.put(player, Disguise.as(MY_SOURCE, race));             // that race, at its size
Disguises.put(player, Disguise.as(MY_SOURCE, race).sized(1.4f)); // any size, 0.1 to 4
Disguises.remove(player, MY_SOURCE);
```
- It changes body, skin and size. Health, reach, speed, hunger and temperature stay the real race's. The size is real:
  hitbox, eyes and camera change, so a small disguise fits through small gaps.
- It lasts until it is removed, the player dies or leaves; it is never saved. Whoever puts it on charges for it.
- One at a time: a new one replaces the old.
- Seeing through: `Disguises.seer((viewer, disguised) -> ...)`; those viewers are sent the real body and skin (the size
  stays). Call `Disguises.refreshFor(viewer)` when someone gains or loses the sight.
- Operators: `/disguise <player> as <race> [size]`, `/disguise <player> off`.
- Name tags don't change.

## Discovered races
`RaceDiscovery.knows(player, race)` and `known(player)`: their own race and any they have seen within
`races.discoverRange` blocks (16; 0 turns sight off), kept on death. `discover(player, race)` teaches one (a book, a
quest). A mod with people of its own says what they are: `RaceDiscovery.people(entity -> Optional<race>)`. Nothing is
limited to discovered races unless the caller checks.

## Tests
GameTests in LOTR, which has the races: `RaceTests`, `GoblinFactionTests.playersCanBeGoblins`. JUnit here:
`RaceSkinRemapTest`.
