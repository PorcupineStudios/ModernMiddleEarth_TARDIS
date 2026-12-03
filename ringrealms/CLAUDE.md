# Ring Realms (Minecraft 1.21.1 NeoForge)

Mod id `ringrealms`, package `com.porcupinestudios.ringrealms`, main class `RingRealms`. Aaron's colony and kingdoms
mod (TekTopia + RimWorld + Bannerlord). Design: `docs/plans/ring-realms.md`; his interview answers:
`docs/plans/ring-realms-interview.md`. Read the design before changing anything here.

Depends on `ringbearer_api` only. It never depends on `lotr_port`, and `lotr_port` never on it (Aaron's choice,
2026-12-02): LOTR content reaches Ring Realms as data under `data/lotr_port/ringrealms/...` (its subraces today).

## Where things are
| Package | What |
|---|---|
| `def/` | Data definitions (codecs) and `Defs`, the reload listeners for `data/<ns>/ringrealms/<kind>/*.json` |
| `rules/` | Pure logic with unit tests: `WeightedRoll`, `Mood`, `Starvation`, `PolicyBudget`, `WorkMath`; `rules/block/` the rule blocks (`Expr`, `Stmt`, `RuleProgram` with JSON import and export) |
| `state/` | Saved state: `Colonies` (SavedData `ringrealms_colonies`, `dataVersion` 1), `Colony`, `Colonist`, `Room`, `Site`, `Stock`, `BuildOrder` |
| `sim/` | The simulation: `ColonySim` (one step: needs, eating, starvation, mood, breaks, work, immigration, rules, levels), `Assign` (homes and jobs), `CatchUp`, `Bodies`, `Schedules`, `Building`, `Places`, `Founding`, `Recruit`, `Policies`, `ColonyTicker` |
| `world/` | Town Hall and marker blocks, `RoomScan` (room fill) and `SiteScan` (fence fill) |
| `body/` | `ColonistEntity` and `ActivityGoal` (visible work: farm, chop, build, sleep) |
| `net/`, `client/` | `ColonyView` sent to the screen, `RRNet` payloads; `ColonyScreen`, `RuleEditorScreen`, `ColonistRenderer` |
| `command/` | `/ringrealms colony ...`, `build ...`, `prestige ...` |
| `gametest/` | `ColonyTests`: Phase 1's done-when |

## How it runs
- A colony is simulated in steps of `period_ticks` (600) game ticks. Needs are a value, the tick it was set and a
  rate, worked out when read, so a step costs the same however long it covers. Unseen colonies are advanced by
  `ColonyTicker`; when a player comes within `observe_radius` of the Hall, `CatchUp.arrive` runs the missed steps,
  grows the farms' crops to their clock and places the blocks builders owed, and `Bodies.sync` spawns bodies.
- Seen farms produce from what bodies really harvest; unseen ones from the site's yield. Never both.
- Bodies are never saved (`shouldBeSaved` false); they are made again from the colony.
- All tuning is data (see `docs/data.md`); `ringrealms:colony` settings hold the simulation numbers. Configs:
  COMMON `ringrealms-common.toml` (founding, difficulty, colonies), CLIENT (names over heads).

## Tests
`./gradlew :ringrealms:test` (unit tests for `rules/`) and `./gradlew :ringrealms:runGameTestServer` (7 GameTests,
under a minute). CI runs the GameTests in the `ringrealms` matrix entry. Tests set `Defs.overrideSettings` (hall gap
0) and build their own rooms and farms so the real scans run.

## Not verified yet
- The Create schematic hookup (`sim/Schematics`): component ids are from memory, Create's jar couldn't be fetched.
  Blueprints from `structure:<id>` and `file:<path>` are tested.
- The screens and the renderer have not been opened in a client.
- Bodies' visible work (`ActivityGoal`) is not GameTested; only their spawning is.
