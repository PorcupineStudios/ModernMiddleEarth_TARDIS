package com.porcupinestudios.lotrport.season;

import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Snow that builds up and goes away over days (season/Seasons, docs/plans/seasons.md). Vanilla lays at most one layer
 * (the {@code snowAccumulation} game rule) and never melts it; in Middle-earth snow settles by the weather model's
 * snowfall instead: each time vanilla's precipitation tick picks a column (every ~4096 ticks), the snow that fell
 * there since (mm/h of water x hours x {@code snow_layers_per_mm}) is laid on, filling a layer block to a full block
 * and going on above it, up to {@code snow_max_layers} deep. It melts by degree-days ({@link #meltLayers}):
 * {@code melt_layers_per_degree_day} layers a day for each degree above {@code melt_from}, from the top down, so a
 * deep winter's snow lingers through a mild spell and goes over the days of a thaw.
 */
public final class SnowCover {
    /** Since the server started: columns looked at, raining there, cold enough, layers laid (for /lotr_season). */
    public static final java.util.concurrent.atomic.AtomicLong[] COUNTS = {new java.util.concurrent.atomic.AtomicLong(),
            new java.util.concurrent.atomic.AtomicLong(), new java.util.concurrent.atomic.AtomicLong(),
            new java.util.concurrent.atomic.AtomicLong()};

    private SnowCover() {}

    /** Lays the snow that fell on a column since vanilla's precipitation tick last picked it. */
    public static void accumulate(ServerLevel level, BlockPos column) {
        if (!Weathers.simulated(level)) {
            return;
        }
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
        WeatherSim sim = Weathers.sim(level);
        COUNTS[0].incrementAndGet();
        if (sim == null || !Weathers.rainingAt(level, top.getX(), top.getZ())) {
            return;
        }
        COUNTS[1].incrementAndGet();
        Biome biome = level.getBiome(top).value();
        if (!Seasons.middleEarth(biome) || !biome.hasPrecipitation()) {
            return;
        }
        double t = Seasons.temperature(level, top);
        if (Double.isNaN(t) || t >= Seasons.num("snow_below", 0.5)) {
            return; // it falls as rain, or melts as it lands
        }
        COUNTS[2].incrementAndGet();
        var snap = sim.snapshot();
        double rate = snap.t().sample(snap.rain(), top.getX() + 0.5, top.getZ() + 0.5);
        double hours = 16.0 * 256 * com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().secondsPerTick / 3600; // between picks of a column
        int n = round(rate * hours * Seasons.num("snow_layers_per_mm", 0.4), level.random);
        if (n > 0) {
            COUNTS[3].addAndGet(lay(level, top, n, (int) Seasons.num("snow_max_layers", 24)));
        }
    }

    /** Lays {@code n} layers of snow on the surface at {@code top}, filling up and stacking, at most {@code max} deep. */
    public static int lay(ServerLevel level, BlockPos top, int n, int max) {
        BlockPos p = top;
        BlockState below = level.getBlockState(top.below());
        if (below.is(Blocks.SNOW) && below.getValue(SnowLayerBlock.LAYERS) < 8) {
            p = top.below();
        }
        int depth = depth(level, p);
        int laid = 0;
        while (n > 0 && depth < max) {
            BlockState st = level.getBlockState(p);
            if (st.is(Blocks.SNOW)) {
                int l = st.getValue(SnowLayerBlock.LAYERS);
                int put = Math.min(Math.min(8 - l, n), max - depth);
                if (put > 0) {
                    BlockState next = st.setValue(SnowLayerBlock.LAYERS, l + put);
                    level.setBlockAndUpdate(p, Block.pushEntitiesUp(st, next, level, p));
                    n -= put;
                    laid += put;
                    depth += put;
                }
                if (l + put < 8) {
                    break;
                }
                p = p.above();
            } else if ((st.isAir() || buried(st)) && level.getBrightness(LightLayer.BLOCK, p) < 10
                    && Blocks.SNOW.defaultBlockState().canSurvive(level, p)) {
                int put = Math.min(Math.min(8, n), max - depth);
                level.setBlockAndUpdate(p, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, put));
                n -= put;
                laid += put;
                depth += put;
                if (put < 8) {
                    break;
                }
                p = p.above();
            } else {
                break;
            }
        }
        return laid;
    }

    /** Short plants snow buries (grass, ferns, flowers: replaceable, no fluid in them). */
    private static boolean buried(BlockState st) {
        return st.canBeReplaced() && st.getFluidState().isEmpty() && !st.is(Blocks.SNOW);
    }

    /** How many snow layers lie at and under {@code p} (counting down through full layer blocks). */
    public static int depth(ServerLevel level, BlockPos p) {
        int d = 0;
        BlockPos q = p;
        for (int i = 0; i < 16; i++) {
            BlockState st = level.getBlockState(q);
            if (!st.is(Blocks.SNOW)) {
                break;
            }
            d += st.getValue(SnowLayerBlock.LAYERS);
            q = q.below();
        }
        return d;
    }

    /**
     * How many layers melt off an exposed snow block on one random tick at {@code t} C: degree-days spread over the
     * random ticks a block gets in a day (at the level's {@code randomTickSpeed}).
     */
    public static int meltLayers(ServerLevel level, double t, RandomSource random) {
        double from = Seasons.num("melt_from", 0.5);
        if (t <= from) {
            return 0;
        }
        int speed = level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        double ticksPerDay = 24000.0 * Math.max(1, speed) / 4096;
        return round(Seasons.num("melt_layers_per_degree_day", 1.0) * (t - from) / ticksPerDay, random);
    }

    private static int round(double x, RandomSource r) {
        int n = (int) Math.floor(x);
        return n + (r.nextDouble() < x - n ? 1 : 0);
    }
}
