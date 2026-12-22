package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Furrows worn in the Purelake's bed ({@code stormlight_archive:lakebed_furrow}; docs/plans/roshar-regions/purelake.md).
 * Canon: the bed is mostly smooth, easy walking, but holed and furrowed (OB 92), and the water runs into its holes when
 * a storm comes (TWoK I-1). Ours: a few winding grooves, one or two blocks wide and deep, cut into the bed under the
 * water. They run roughly east to west, as if scoured by storm water, and are floored now and then with gravel. Only
 * the bed is cut; dry land is left alone.
 */
public class LakebedFurrowFeature extends Feature<LakebedFurrowFeature.Config> {
    public record Config(BlockState floor, float floorChance, int minFurrows, int maxFurrows, int minLength, int maxLength,
                         int maxDepth) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("floor").forGetter(Config::floor),
                Codec.floatRange(0, 1).fieldOf("floor_chance").forGetter(Config::floorChance),
                Codec.intRange(1, 8).fieldOf("min_furrows").forGetter(Config::minFurrows),
                Codec.intRange(1, 8).fieldOf("max_furrows").forGetter(Config::maxFurrows),
                Codec.intRange(2, 40).fieldOf("min_length").forGetter(Config::minLength),
                Codec.intRange(2, 40).fieldOf("max_length").forGetter(Config::maxLength),
                Codec.intRange(1, 3).fieldOf("max_depth").forGetter(Config::maxDepth)).apply(i, Config::new));
    }

    public LakebedFurrowFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        int furrows = c.minFurrows() + r.nextInt(Math.max(1, c.maxFurrows() - c.minFurrows() + 1));
        boolean any = false;
        for (int f = 0; f < furrows; f++) {
            double x = cx + r.nextInt(15) - 7, z = cz + r.nextInt(15) - 7;
            double heading = (r.nextBoolean() ? 0 : Math.PI) + (r.nextDouble() - 0.5) * 0.9;   // east-west, give or take
            int length = c.minLength() + r.nextInt(Math.max(1, c.maxLength() - c.minLength() + 1));
            int width = 1 + r.nextInt(2);
            for (int s = 0; s < length; s++) {
                heading += (r.nextDouble() - 0.5) * 0.5;
                x += Math.cos(heading);
                z += Math.sin(heading);
                if (Math.abs(x - cx) > 21 || Math.abs(z - cz) > 21) {
                    break;
                }
                int depth = Math.min(c.maxDepth(), 1 + (s > 1 && s < length - 2 && r.nextInt(3) == 0 ? 1 : 0));
                for (int w = 0; w < width; w++) {
                    any |= carve(level, r, c, Mth.floor(x) + (Math.abs(Math.sin(heading)) > 0.7 ? w : 0),
                            Mth.floor(z) + (Math.abs(Math.sin(heading)) > 0.7 ? 0 : w), depth);
                }
            }
        }
        return any;
    }

    /** Cuts one column of the bed under the water down by {@code depth}; false where there is no water over it. */
    private static boolean carve(WorldGenLevel level, RandomSource r, Config c, int x, int z, int depth) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, FeatureSurface.height(level, x, z), z);
        while (!level.getFluidState(m).isEmpty() || level.getBlockState(m).isAir()) {
            m.move(0, -1, 0);
            if (m.getY() <= level.getMinBuildHeight() + depth + 1) {
                return false;
            }
        }
        if (!level.getFluidState(m.above()).is(net.minecraft.tags.FluidTags.WATER) || !level.getBlockState(m).isSolid()) {
            return false;
        }
        for (int d = 0; d < depth; d++) {
            level.setBlock(m.below(d), Blocks.WATER.defaultBlockState(), 2);
        }
        BlockPos bottom = m.below(depth);
        if (level.getBlockState(bottom).isSolid() && r.nextFloat() < c.floorChance()) {
            level.setBlock(bottom, c.floor(), 2);
        }
        return true;
    }
}
