package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Kholinar's windblades ({@code stormlight_archive:windblade}; docs/plans/roshar-regions/alethkar.md): thin curving
 * fins of rock that swing side to side as they run, rise and fall along their length like fish leaping, and curl over
 * a little at the top, their sides banded with strata. The bands follow the world's height, so every fin shows the
 * same layers. Stays within the chunks a feature may touch: the fin is centred on its chunk.
 */
public class WindbladeFeature extends Feature<WindbladeFeature.Config> {
    public record Config(List<BlockState> strata, int minLength, int maxLength, int minHeight, int maxHeight)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.listOf().fieldOf("strata").forGetter(Config::strata),
                Codec.intRange(8, 40).fieldOf("min_length").forGetter(Config::minLength),
                Codec.intRange(8, 40).fieldOf("max_length").forGetter(Config::maxLength),
                Codec.intRange(3, 48).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(3, 48).fieldOf("max_height").forGetter(Config::maxHeight)).apply(i, Config::new));
    }

    public WindbladeFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        if (c.strata().isEmpty()) {
            return false;
        }
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        int length = Mth.nextInt(r, c.minLength(), Math.max(c.minLength(), c.maxLength()));
        int height = Mth.nextInt(r, c.minHeight(), Math.max(c.minHeight(), c.maxHeight()));
        double angle = r.nextDouble() * Math.PI;
        double dx = Math.cos(angle), dz = Math.sin(angle);
        double swing = 2 + r.nextDouble() * 3, wave = length * (0.6 + r.nextDouble() * 0.6), phase = r.nextDouble() * 6.28;
        double lean = (r.nextBoolean() ? 1 : -1) * (2 + r.nextDouble() * 2);
        double humps = 1 + r.nextInt(2), humpPhase = r.nextDouble();
        int minX = cx - 8 - 16, maxX = cx + 8 + 15, minZ = cz - 8 - 16, maxZ = cz + 8 + 15;
        boolean placed = false;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (double t = -length / 2.0; t <= length / 2.0; t += 0.5) {
            double u = (t + length / 2.0) / length;                   // 0..1 along
            double side = swing * Math.sin(t / wave * 6.28 + phase);
            double ends = Mth.clamp(Math.min(u, 1 - u) / 0.18, 0, 1);         // steep ends, a long crest between
            double rise = ends * ends * (3 - 2 * ends) * (0.6 + 0.4 * Math.abs(Math.sin(Math.PI * (u * humps + humpPhase))));
            int h = (int) Math.round(height * rise);
            if (h < 1) {
                continue;
            }
            double bx = cx + dx * t - dz * side, bz = cz + dz * t + dx * side;
            int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, (int) Math.floor(bx), (int) Math.floor(bz));
            for (int y = -2; y < h; y++) {
                double f = Math.max(0, (double) y / h);
                double off = lean * f * f;                             // curls over toward the top
                double thick = 0.9 - 0.5 * f;                          // thick at the foot, a blade at the crest
                for (double w = -thick / 2; w <= thick / 2; w += 0.5) {
                    int x = (int) Math.floor(bx - dz * (off + w)), z = (int) Math.floor(bz + dx * (off + w));
                    if (x < minX || x > maxX || z < minZ || z > maxZ) {
                        continue;
                    }
                    int yy = ground + y;
                    m.set(x, yy, z);
                    BlockState here = level.getBlockState(m);
                    if (y >= 0 && !here.isAir() && !here.canBeReplaced()) {
                        continue;
                    }
                    level.setBlock(m, band(c.strata(), yy), 2);
                    placed = true;
                }
            }
        }
        return placed;
    }

    /** The stratum at a height: bands one to three blocks thick, in an order that never repeats closely. */
    static BlockState band(List<BlockState> strata, int y) {
        long h = Mth.getSeed(0, y / 2, 0) ^ (y * 0x9E3779B97F4A7C15L >>> 7);
        int i = (int) Math.floorMod(h >> 9, strata.size());
        return strata.get(i);
    }
}
