# Ring Realms: shared routes and real work

Aaron, 2026-12-04: "I want better pathfinding ... save common routes and only do real-pathfinding once the colonist
is past the common routes ... I also want real progress. Quarries (and mineshafts when we add them) should give the
materials that are really there and dig in real ground. Same with forestry, farming, ranching, and butchering. You
should be able to watch the entire process of item generation wherever applicable."

## What large simulations do (from known designs; the web search was not available to this session)
- **Hierarchical pathfinding (HPA\*)**: cut the world into clusters, find a route over cluster entrances first, then
  plan in detail only inside the cluster the agent is in. Factorio does this for biters (an abstract path over chunk
  pieces, refined near the unit) and keeps a **path cache**: a unit whose start and goal are near a cached path's
  joins it instead of planning anew.
- **Reachability by regions** (RimWorld): the map is split into regions and rooms; whether a place can be reached is
  answered by the region graph, so expensive searches are never started for unreachable goals.
- **Budgets and queues** (MineColonies, Factorio): searches are queued and only so many run each tick, so a hundred
  workers asking at once costs the same tick time as a few.
- **Flow fields**: one field from a goal serves every agent heading there; good for crowds with one destination.

## Ring Realms routes (stage 1)
- A colony keeps **trunk routes**: for each place (a room's door, a site's plaque, the Hall) the path from the Hall
  to it, learned the first time a body walks it in full and kept while it works.
- A body going somewhere: if a trunk to its destination passes near it (`join_distance`), it plans only a short
  path to the nearest trunk node, follows the trunk, and plans in full only for the last stretch inside the place
  (a quarry's pit, a farm's rows), which changes as work goes on. Homes are reached by trunk to the house's door.
- A trunk that stops working (a body on it gets stuck, a short leg can't be planned) is dropped and learned again.
- Full path searches are queued, at most `path_budget` a tick per level; a body waiting its turn stands still.
- Numbers (`join_distance`, `path_budget`, `trunk_max_age_days`) are data in `ringrealms:colony` settings.
- Done when: GameTests show a second body reuses a trunk without a full search, a broken trunk is relearned, and a
  hundred bodies setting off at once stay under the per-tick budget.

## Real work (stages 2 to 5)
Land yields from the world, not from numbers. What a site gives is what its workers take from the blocks and
animals there, and players can watch it happen. While nobody is near, the work is **owed**: kept as work units and
done for real (blocks mined, trees grown and felled, crops reaped, animals bred and slaughtered) the next time the
site's chunks are loaded, before anyone sees it, the way builders' owed blocks are placed today. Goods from owed
work reach the stores then, not before.

- **Quarry (stage 2)**: the fenced area is dug layer by layer, top down, to `max_depth` (data). A stair is kept
  along the inner wall, one step a layer, so workers walk down and out with ordinary pathfinding. Each block mined
  gives its real drops (as mined with the job's tool). Water and lava stop a layer; a cave opening is fenced off
  (left unmined around it). Mineshafts later use the same digger along a tunnel instead of a pit.
- **Forestry and farming (stage 3)**: already real when seen. Unseen, owed work grows saplings into trees and crops
  to their age, then fells and reaps them for real.
- **Ranching and butchering (stage 4)**: a pasture holds real animals. Herders feed and breed them, shear sheep and
  milk cows; a new butcher job slaughters animals over the pasture's keep count (set on its plaque), for their real
  drops. Hides go to the tanner. Owed work breeds and slaughters on arrival.
- **Fishery and apiary (stage 5)**: fishers cast a real line and catch from the fishing loot table; beekeepers take
  honeycomb from hives that are full (bees and flowers needed).
- Done when: per stage, GameTests show the goods match the blocks or animals removed, owed work is done on arrival,
  and nothing is given while a site's chunks are unloaded.

## Status (2026-12-04)
All five stages are built and GameTested (47 GameTests pass; `./gradlew :ringrealms:runGameTestServer`). How each
differs from the plan above:
- Quarry: the stair is cut into the walls (Aaron's sketch, 2026-12-04): from the gate round the inside of the fence,
  then the next ring in, with solid rock under every step; the pit goes no deeper than the stair. A cave opening is
  not fenced off yet; only blocks touching water or lava are left.
- Forestry and farming: owed work is done at each colony step rather than on arrival, with the site's chunks loaded
  for it (`work_unloaded_land`), so stores fill while the player is away.
- Ranching: the keep count is the site's data (`herd.keep`), not yet a plaque setting. Unwatched pastures keep their
  chunks loaded by a ticket so the animals live; butchering does not route hides to the tanner beyond what the
  animals' loot gives (cows give leather).
- Fishery: bodies don't throw a real hook; a cast is a roll of the fishing loot table at a real water block (so no
  treasure). Apiary: bees must fill the hives; nothing fills them by the clock.
