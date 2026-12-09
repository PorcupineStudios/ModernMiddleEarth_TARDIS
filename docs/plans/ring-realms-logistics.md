# Ring Realms: workplace chests, storehouses and couriers

Aaron, 2026-12-04: "each workplace should have a chest responsible for storage and couriers will be responsible for
taking items from the workplace to a storehouse, and from storehouses to workplaces requesting materials. make it a
robust system that works smarter not harder"

## Where goods are
- **Depots.** Every workplace (a room or site with a job) has its own stock, its depot, kept in the colony's saved
  data. A chest (or barrel) in the room, inside the fence, beside the fence or beside the plaque is the depot's
  **workplace chest**: while its chunk is loaded the chest shows the depot's goods, and what a player puts in or takes
  out is read back. Without a chest the depot still works and holds `depot_stacks` stacks.
- **Storehouse.** The colony's stores (what colonists eat, builders build with, research and machines use) are the
  storehouse: chests in a room of type Storehouse, and chests beside the Town Hall. They mirror the stores the same
  way. With no storehouse chests the stores are kept at the hall, as before.
- Workers put what they make into their depot (farm, quarry, pasture, fishery, apiary and every room job) and take
  their inputs from it (seeds, saplings, feed, buckets, recipe inputs). A depot whose chest is full stops its work.

## Couriers (the hauler job, renamed)
- **Requests**: each depot asks for what its work needs: recipe inputs for `input_batches` batches, the farm's seed,
  saplings, the herd's feed and buckets. **Offers**: everything else in a depot is output and goes to the storehouse.
- **Smarter, not harder**:
  1. Inputs before outputs: a starved workplace stops; a full one only slows.
  2. One round trip does two jobs: a courier bringing inputs to a place takes its outputs back on the return.
  3. Straight across: a request is filled from another depot's output when the storehouse has none (quarry stone
     to the mason) without passing through the storehouse.
  4. Full loads: a trip waits until it can carry `min_load` items or a request is urgent, so couriers don't walk for
     one item.
  5. Nearest first: trips are planned from the courier's position, shortest walk first.
  6. Trips are saved: goods being carried are in the trip, never lost, and delivered when the colony is next stepped
     if the body went away.
- Unwatched, the step moves goods within the couriers' capacity (trips a day from each walk's length, times their
  load). Watched, courier bodies take a trip, walk to the chest (it opens), carry the goods in hand and put them in
  the other chest.
- With no courier at all, workers carry their own goods, more slowly (`self_haul_ticks` each a day), so a small
  colony never deadlocks.

All numbers in data (`logistics` in the colony settings). Done when: GameTests show goods going workplace to
storehouse and storehouse to workplace by couriers, straight across, round trips counted as one, a full chest
stopping work, a chest mirrored both ways, and a courier body carrying a load.

**Status (2026-12-04): built.** `sim/Logistics`, `sim/Chests`, `state/Depots`; `LogisticsTests` covers the done-when
(52 GameTests pass, run locally). Not yet: depot and courier figures on the plaque and colony screens; couriers
watched in a real client.
