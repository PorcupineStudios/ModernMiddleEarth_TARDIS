# Scrying

Seeing far places and people, and fighting over it. Moved from LOTR's palantíri on 2026-12-22 so any mod can add its own
way of seeing. Code: `scry/`, `client/scry/ScryScreen`. LOTR's art: `lotrport/palantir/PalantirArt`
(`docs/plans/palantiri.md`).

`Scrying` runs everything shared: the gaze, the vision (`Vision`: a small model of the land and who is on it), the
screen, and battles of wills (`WillBattle`). A target is vague unless it is linked: coarse, nameless, off-centre. The
server decides, so a vague vision never carries names or exact places.

## Adding an art
Implement `ScryArt`, call `Scrying.register(art)` at start-up, and `Scrying.use(player, art)` when they use it.

| Method | Says | Default |
|---|---|---|
| `focus(player)` | what they gaze with (id, name, colour, will), or empty if they can't; asked every tick | |
| `settings(player)` | how they see: `ScrySettings`. Make it better for a stronger player | |
| `places`, `place` | places on the list, and where one is | none |
| `maySee(gazer, seen)` | whether they may look at a player (range, same world) | anyone |
| `linked(gazer, seen)` | seen clearly, told of it, able to resist | they use this art too |
| `upkeep(gazer, ticks)` | takes the cost at each redraw; false ends the gaze | food exhaustion |
| `rival(gazer, focus)` | something that seizes this gaze (LOTR's Eye); roll the chance here | nothing |
| `listsFoci`, `holder` | whether others' foci can be named as targets (stones) | no |
| `say(line, args)` | the messages in this art's words | the API's plain words |

`ScrySettings.MAP_CODEC` reads the numbers from the mod's own settings file. `vague_clarity` 0.75 or more makes
unlinked targets clear, `vague` and `full` set reach and fineness, `vague_offset` how far off-centre a player is shown.

An example, a Radiant's sight: `focus` is present while they hold Stormlight and have the Surge (id from their UUID),
`upkeep` drains Stormlight, `settings` picks hazier or sharper numbers by Ideal, `maySee` and `places` limit the range.

- Losing a battle bars every art for `lose_cooldown_ticks`, not just the one lost with.
- Battles are between users of the same art. Override `linked` to be seen clearly by others.
- Sessions and battles live in memory and end when the server stops.
- Each battle goes in the history log (`historyBattle()`).

## Tests
GameTests in LOTR: `PalantirTests`. JUnit here: `WillBattleTest`.
