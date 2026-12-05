package com.porcupinestudios.ringrealms.body;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * How many path searches bodies may start in a level each tick ({@code path_budget}); a body that finds none left
 * waits for the next tick. So a hundred bodies setting off at once cost the tick what a few do.
 */
public final class PathBudget {
    private static final Map<ResourceKey<Level>, long[]> USED = new ConcurrentHashMap<>(); // {tick, used}
    private static volatile int most;

    private PathBudget() {}

    public static boolean take(ServerLevel level, int budget) {
        long[] u = USED.computeIfAbsent(level.dimension(), k -> new long[] {-1, 0});
        long now = level.getGameTime();
        if (u[0] != now) {
            u[0] = now;
            u[1] = 0;
        }
        if (u[1] >= budget) {
            return false;
        }
        u[1]++;
        most = (int) Math.max(most, u[1]);
        return true;
    }

    /** The most searches started in one tick since {@link #resetMost}, for tests. */
    public static int most() {
        return most;
    }

    public static void resetMost() {
        most = 0;
    }
}
