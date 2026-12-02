# Ages (`api/age`)

Ages are named spans of a world's history: the Ages of Middle-earth, the Ages of Narnia ("The Lion, the Witch and the
Wardrobe", "The Horse and His Boy"...). Kayla (2026-12-02): "add the foundations of ages; I don't want to add actual
ages in yet but eventually I will". So the framework is built and no mod ships an age yet: everything below is data
or a provider, and the first ages are only data files.

## Pieces

| Piece | What it is | Where |
|---|---|---|
| Timeline | Which dimensions share one history, and how its own time runs against game ticks | data `ringbearer/timelines/*.json` |
| Age | A span of a timeline, begun at a time or by a story event | data `ringbearer/ages/*.json` |
| `TimelineClock` | Game tick <-> timeline time. Data gives a straight line; code can register any clock | `RegisterProvidersEvent.timelineClock(id, clock)` |
| `Ages` | Which age any moment is in, story begin/close, conditions, the `/ages` command | `api/age/Ages` |
| `AgeChangeEvent` | Posted (game bus) when the age of a timeline changes; players in it are told | checked once a second |
| `AgeLayer` | Time layer: a time traveller sees the age of their moment | built in |
| Condition `ringbearer_api:age` | True when the player's moment is in that age (`or_later`: or any later one) | `condition/Conditions` |

History is always kept in the overworld's game ticks. A timeline's time is its own clock read from them, so ages can
start before tick 0 (deep time) and a world whose time runs strangely needs only a different clock.

## Timeline file

```json
{
  "name": "Narnia",
  "dimensions": ["example:narnia"],
  "fallback": false,
  "rate": 1.0,
  "offset": 0,
  "year_ticks": 24000
}
```

- `dimensions`: the dimensions on this timeline. `fallback: true` makes it the timeline of every dimension no other
  timeline lists (keep one fallback per world: with several, which one is used is not defined).
- `rate`, `offset`: the straight-line clock, timeline time = `offset + rate x game tick`. A mod that needs another
  shape registers a `TimelineClock` under the timeline's id and the line is ignored.
- `year_ticks`: timeline ticks per year, for "year N of the age" in descriptions; 0 shows no years.

## Age file

```json
{
  "timeline": "example:narnia",
  "name": "The Long Winter",
  "start": 0,
  "end": 960000,
  "parent": "example:age_of_the_witch",
  "order": 0,
  "announce": true,
  "reachable": {"type": "tardis_rb:research", "research": "example:narnia_coordinates"},
  "traits": {"example:weather": {"always": "snow"}}
}
```

- `start`, `end` (both optional, timeline time, may be negative): an age with a `start` begins then on its own; one
  without waits for a story event (`Ages.begin`). `end` closes it at that time; `Ages.close` closes it by story.
- Which age a moment is in: of the ages begun by then and not yet ended, the one that began last wins; a tie goes to
  the higher `order`. An age that ends hands back to its `parent`, so an age can have parts ("the Golden Age" inside
  "the Reign of the Pevensies").
- `reachable` (any condition): whether a traveller may go to that age at all (`Ages.reachable`); missing = yes.
- `traits`: open data for later features, keyed by the feature's id, read with `age.trait(id, codec)`. Nothing reads
  any trait yet. That is where an age's weather, music, structures, factions or rules go when those get built, without
  changing the age format.
- `announce`: whether players are told when it begins.

## Story events

`Ages.begin(server, age)` and `Ages.close(server, age)` mark the age begun or closed now. The marks are saved
(`ringbearer_ages` saved data) and written to the history log (`ringbearer_api:age_change`), so a time traveller
going back before the mark is in the earlier age. Quests and the story engine call these; `/ages begin <age>` and
`/ages close <age>` do it by hand (operators).

## A worked example, in prose (not shipped)

Narnia's time runs unevenly against our world: a long stay there can be minutes here, and a short one centuries. A
Narnia mod would add a timeline for its dimension and register a `TimelineClock` that advances Narnian time fast while
nobody from our world is there and at a walk while someone is. Its ages would then be ordinary data: "the Long Winter"
with an `end` set by story (`Ages.close` when the Witch falls), "the Golden Age" begun by the same quest, "the Age of
the Telmarines" with a `start` far later, each with `traits` for what that age changes. The TARDIS reaches any of them
with `/tardis time age <id>` or by its moment, and the condition `ringbearer_api:age` gates quests and unlocks to the
right age.

## Commands

`/ages list`, `/ages where` (the age here and now), `/ages at <tick>`, `/ages begin <age>`, `/ages close <age>`.
`/tardis time age <age> [player]` sends a traveller to the moment an age first began.

## Tests

JUnit `api/src/test/.../age/AgesTest`: ages follow time and story (parts, ends handing back to the parent), and a
timeline runs at its own rate. Run with `./gradlew :api:test`.
