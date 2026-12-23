# Disguises (`api/disguise`, `api/client/disguise`)

Any living thing, players included, can look like any other creature or player. The Teselecta and the Zygons use it.

One value on the wearer, `Disguise` (an attachment: saved and synced): entity type, the part of the copied creature's
saved data that shapes its look, its own name if it had one, a player's profile, and the id of the style the change
is drawn in. Everything else follows from the creature shown, asked of a **puppet** (`Puppets`): a copy of it that is
never in the world, one per wearer and side.

| Follows the disguise | How |
|---|---|
| Look | the puppet is drawn by its own renderer in the wearer's place and pose (`DisguiseRendering`, a mixin on `EntityRenderDispatcher.render`), so any mod's creature works |
| Size and eye height | `EntityEvent.Size` |
| Size | A creature born big or small (its `scale` attribute's base) is copied at that size |
| Name | `Entity.getName` on clients only; the server keeps the truth (logs, death messages) |
| Idle, hurt, death and step sounds | mixins that ask the puppet (`DisguiseVoice`); a player's: the player sounds |
| What hunts it | `DisguisePerception`: mobs with a "nearest X" goal hunt what it looks like and ignore what it is |

## Using it
- `Disguises.of(target)`: a disguise as that creature looks now (copying a disguised one copies what it shows).
  `Disguises.of(EntityType)`: an ordinary one. `Disguises.apply(wearer, d.withStyle(...))`, `clear`, `get`,
  `isDisguised`, all callable at any time on the server. `DisguiseChangedEvent` is posted after each change.
- `Disguises.addSeer((viewer, wearer) -> ...)`: who sees through one. On the client that viewer sees the wearer's own
  body and name; on the server a mob that sees through isn't fooled. Asked every frame: keep it cheap.
- A way of drawing the change: `DisguiseRendering.style(id, DisguiseStyle)` (client). `QuadBuffers` hands a style every
  quad of any model, to cut up, move or drop.
- What can't be copied: entity tag `ringbearer_api:cannot_be_copied`. What a copy leaves out and how far mobs look:
  `data/<ns>/ringbearer/disguise/settings.json` (merged across mods; add your mob's private data to `strip`).
- `/disguise as|copy|clear` for operators.

## Pitfalls
- A mob within `witness_range` that sees the change, or was hit by the wearer, isn't fooled.
- Mobs with brains (piglins, villagers fleeing) don't use targeting goals and aren't fooled yet.
- A puppet isn't ticked: idle animations that run in a mob's own tick (a chicken's wings) stand still.
- Looks kept only in synced data, never in saved data, aren't copied.
- No player puppet exists on the server, so a player's look is handled apart there (`DisguisePerception.hunts`).
- Tests: `tardis` `DisguiseTests` (the API has no GameTests of its own).

A body the camera is inside (a creature you pilot): `DisguiseRendering.hide(test)` leaves it out in whatever shape it is.
