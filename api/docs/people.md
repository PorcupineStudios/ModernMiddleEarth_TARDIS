# People: taking somebody whose life is data, and giving them back

Read when a creature, ship or machine carries people off, wears their face or lets them go.

A Ring Realms colonist is saved data in their colony. The body that walks about is made when a player is near, is never
saved, and has a new entity id every time. So "put the entity in a box" isn't enough: the colony would make another body
for the same person. `api/people` is how to take the person.

| Call (`People`, server side) | What it does |
|---|---|
| `of(body)`, `of(server, id)` | Who it is: lasting id, name, leader (the player who may order them), home, skills |
| `idOf(body)` | The id to remember anybody by; for an ordinary creature its entity id |
| `hold(server, id, new Hold(reason, secret))` | Takes them out of their life: no work, no needs, no body, saved. Discard the body yourself. `reason` is a lang key of a few words their people are shown. `secret`: nobody notices until `noticed` |
| `noticed(server, id)` | A secret hold is found out |
| `giveBack(level, id, pos, yaw, rescued)` | Ends it. In their colony's dimension a body stands at `pos` and walks home; from elsewhere they are home at once |
| `died(server, id, cause)` | They died where they were held |
| `stranger(level, near, random)` | Somebody made up, of the peoples who live around a place, not in the world yet |
| `settle(level, stranger, host)` | A stranger now in the world asks to join the host's people |
| `exist()` | Whether any mod with such people is installed |

Everything works by id, whether the colony is loaded or not. An id nobody knows gives empty or false.

## Say what you hold
Register `People.addHolder((server, id) -> ...)` at start-up: true while you have that person, also when your ship or
pod isn't loaded (keep a list in saved data). Colonies ask now and then, and take home whoever nobody has, so a lost
ship or an uninstalled mod never costs a colonist. **A hold without a holder ends by itself.**

## Being a provider
Implement `PeopleProvider` and register it with `RegisterProvidersEvent.people`. Ring Realms' is `sim/Taken`.
Users: the Zygons' pods (`tardis/docs/zygons.md`). Tests: `ringrealms/gametest/TakenTests`.
