# Ring Realms: the same world watched or not (caravans in view, work on one ledger)

Aaron, 2026-12-04:

> Add in some features like caravans gathering and starting towards their trip, and make it where if you load in the
> chunk the caravan is simulated walking through it loads in the caravan for real and they continue walking to their
> destination in-view of you. One core rule this project will follow is that watching/not-watching shouldn't really
> effect the output, its okay to make simplifications but there should be no pros/cons to watching a caravan travel
> the entire time and letting it travel in a simulation. For all intents and purposes it should take the same time.
> Same with work stations and production

Status (2026-12-05): built. `sim/WorkLedger`, `sim/FieldClock`, `Fields.growSites`, `sim/CaravanBodies`,
`ActivityGoal.caravan`; GameTests `ProfessionTests.quarryOwesTheSameWatchedOrNot` and
`CaravanTests.caravanGathersAndIsSeenOnItsRoute`. Not yet watched in a real client: caravan bodies walking a
whole route, and pack animals following them.

## The rule

**Watching changes what you see, never what happens.** For every system with bodies (seen) and a simulation
(unseen), the simulation decides how much happens and when. Bodies only act it out, and they wait when they have
nothing left to act. Simplifications are fine where nobody can tell or gain from them.

## Where things stood (audit, 2026-12-04)

| System | Watched | Unwatched | Same? |
|---|---|---|---|
| Room work (smithy, kitchen...: every job at a station) | the step makes batches; bodies only stand and animate | the step makes batches | yes |
| Farms and forestries | bodies reap, sow, fell and plant as fast as they act (one act each `body_act_ticks`); crops grow by the game's random ticks | owed cells worked at `per_worker` cells a cycle; crops grown by the site's `cycle_days` clock | **no**: rates and growth differ |
| Quarries | bodies mine a block each act (about 600 a day) | `blocks_per_day` (48) a worker | **no**: watching digs about 12 times faster |
| Pastures | bodies tend and slaughter each act | `tend_per_day`, `slaughter_per_day` | **no** |
| Fisheries, apiaries | a body casts each act, `bite_chance` a catch; empties any full hive | `catches_per_day`, `harvests_per_day` | **no** |
| Builders | bodies place a block each act; owed placements keep growing too and are placed after | owed placements put in place | **no**: watched builders build twice |
| Couriers | bodies walk real trips | trips made within a working-time budget worked out from the same walk speed and stops | close (a simplification) |
| Caravans | members vanish; nothing to see | the trip runs on its times | the times are the same, but nothing can be watched |

## What changes

### Work: one ledger
Each site keeps one ledger of owed work in the colony's vars, which the step fills by the same rate whether watched
or not: cells for farms and forestries (`_owed:<site>`), blocks for quarries (`_dig:<site>`), tasks for pastures
(`_herd:<work>:<site>`), catches and harvests for fisheries and apiaries (`_gather:<site>`), placements for builders
(`BuildOrder.owed`).
- **Unwatched**, the step works the ledger off in the world, as now.
- **Watched**, a body only does a unit of work when the ledger holds one, and takes it off. With nothing owed it
  waits at its place. A fisher casts but nothing bites; a quarryman rests on his pick.
- **Bodies that fall behind** (a long walk, a blocked path) don't lose the work: whatever is owed past
  `seen_backlog_days` of the site's rate is worked off by the step, as if unwatched.
- Crops and saplings in colony farm and forestry cells grow only by the site's clock (`Fields.grow`, every step,
  watched or not). The game's own random growth is stopped there, so a field near a player grows as fast as one far
  away. Days a field couldn't grow because its land wasn't loaded are kept and grown when it is.

### Caravans: a schedule you can walk into
A trip has fixed times from the moment it is sent: **gathering** (members and animals come to the Town Hall,
`gather_hours`), the **way out** along the planned route (its cells' centres, saved in the trip), the **way back**,
and home. Where the caravan is at any tick follows from those times and the route alone, the same for everyone.
- Sent while watched, the members' bodies walk to the Hall and the pack animals go with them; then they leave
  along the route.
- When a player comes within `observe_radius` of where the caravan is, its members and animals are put there for
  real and walk on along the route. They walk a little ahead of the schedule. If they fall more than `catch_up`
  blocks behind (a river, a cliff, a mob), they are put down where the schedule says. When the player goes, they
  go back into the simulation. A caravan arrives at the same tick, watched the whole way, part of it, or not at all.
- Pack animals are saved into the trip while unseen and are real entities while seen. An animal saved in a chunk with
  the caravan's mark while the server stopped is dropped on load, since the trip keeps its copy.

## Done when (GameTests)
1. A quarry, a farm, a pasture, a fishery and a builder worked for the same time watched and unwatched produce the
   same amount (within one unit of work).
2. Crops in a colony farm next to a watching player grow by the site's clock, not the game's random ticks.
3. A caravan sent by rule gathers at the Hall, then leaves. Its bodies appear when a viewer stands on its route,
   walk along it, and the caravan comes home at the same tick as an unwatched one.

## Settings (data)
`colony.json` `work.seen_backlog_days` (0.1); `trade.caravan.gather_hours` (1), `trade.caravan.catch_up` (24),
`trade.caravan.lead_blocks` (3).
