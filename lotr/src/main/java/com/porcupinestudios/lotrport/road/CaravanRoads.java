package com.porcupinestudios.lotrport.road;

import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.lotrport.world.map.Roads;
import com.porcupinestudios.ringbearer.api.provider.RoadProvider;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * Middle-earth's roads for travellers who don't walk them block by block (Ring Realms' caravans, through the shared
 * API): the map's roads (which bridge the rivers they cross) are tier 3; a road works stretch is its tier's rank + 1.
 * A caravan's route wears the stretches it follows ({@code caravan_wear} per route point), so caravans beat paths.
 */
public final class CaravanRoads implements RoadProvider {
    @Override
    public OptionalInt road(ServerLevel level, int x, int z, int radius) {
        int best = -1;
        if (LotrDimensions.isMiddleEarth(level)) {
            best = 0;
            Roads roads = Roads.get();
            double reach = radius + roads.width();
            if (roads.distanceWithin(x, z, reach + 1) <= reach) {
                best = 3;
            }
        }
        for (RoadWorks.Stretch s : near(level, x, z, radius)) {
            int rank = RoadData.tier(s.tier()).map(RoadTier::rank).orElse(0);
            best = Math.max(best, rank + 1);
        }
        return best < 0 ? OptionalInt.empty() : OptionalInt.of(best);
    }

    /** The road works stretches passing within {@code radius} of a column (within their own width). */
    static List<RoadWorks.Stretch> near(ServerLevel level, int x, int z, int radius) {
        RoadWorks works = RoadWorks.get(level.getServer());
        if (radius <= 0) {
            return works.at(level.dimension(), x, z).map(List::of).orElse(List.of());
        }
        Set<RoadWorks.Stretch> out = new LinkedHashSet<>();
        for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++) {
            for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) {
                for (RoadWorks.Stretch s : works.touching(level.dimension(), ChunkPos.asLong(cx, cz))) {
                    double reach = radius + RoadPaving.halfWidth(s);
                    if (s.distanceSq(x + 0.5, z + 0.5) <= reach * reach) {
                        out.add(s);
                    }
                }
            }
        }
        return new ArrayList<>(out);
    }

    @Override
    public void travelled(ServerLevel level, List<BlockPos> route, int radius) {
        Map<RoadWorks.Stretch, Integer> on = new LinkedHashMap<>();
        for (BlockPos p : route) {
            for (RoadWorks.Stretch s : near(level, p.getX(), p.getZ(), radius)) {
                on.merge(s, 1, Integer::sum);
            }
        }
        RoadWorks works = RoadWorks.get(level.getServer());
        long per = RoadData.settings().caravanWear();
        on.forEach((s, n) -> works.addWear(level.getServer(), s, n * per));
    }
}
