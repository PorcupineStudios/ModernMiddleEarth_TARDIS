package com.porcupinestudios.ringbearer.harness.sail;

import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/**
 * The wind for sails (harness/docs/sails.md): the shared API's ({@code Providers.wind}, the LOTR port's weather model
 * in Middle-earth) when the Ring Bearer API is loaded, else a light breeze turning slowly with the hours, stronger in
 * rain and thunder. The harness never needs the API: the call is in {@link Api}, loaded only when it's there.
 * Returns {east, south} m/s at the given height over the ground, with gusts.
 */
public final class WindSource {
    private static final boolean API = ModList.get() != null && ModList.get().isLoaded("ringbearer_api");
    /** Tests: a fixed wind {east, south} m/s instead of the world's (null: the world's). */
    public static volatile double[] override;

    private WindSource() {}

    public static double[] at(Level level, double x, double y, double z, double heightOverGround) {
        double[] fixed = override;
        if (fixed != null) {
            return fixed.clone();
        }
        if (API) {
            return Api.at(level, x, y, z, heightOverGround);
        }
        double rain = level.getRainLevel(1);
        double thunder = level.getThunderLevel(1);
        double speed = 4 + 6 * rain + 6 * thunder;
        double a = level.getGameTime() / 24000.0 * 2 * Math.PI / 3 + Math.sin(level.getGameTime() / 7000.0);
        double gust = 1 + (0.2 + 0.3 * rain) * Math.sin(level.getGameTime() / 20.0 * 0.9 + x * 0.031)
                * Math.sin(level.getGameTime() / 20.0 * 0.37 + z * 0.027);
        return new double[] {Math.cos(a) * speed * gust, Math.sin(a) * speed * gust};
    }

    /** Loaded only when the API is: its wind at a mast's height, with its gusts. */
    private static final class Api {
        static double[] at(Level level, double x, double y, double z, double height) {
            var w = com.porcupinestudios.ringbearer.api.provider.Providers.wind(level, x, y, z).atHeight(height);
            double g = w.gust(level.getGameTime(), x, z);
            return new double[] {w.east() * g, w.south() * g};
        }
    }
}
