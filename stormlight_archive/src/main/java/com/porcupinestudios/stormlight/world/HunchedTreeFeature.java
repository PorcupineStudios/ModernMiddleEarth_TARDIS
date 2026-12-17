package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A scrawny hunched tree ({@code stormlight_archive:hunched_tree}; docs/plans/roshar-regions/hexi.md): a short trunk
 * whose few branches arch over to the west, the lee, and bend down until they almost touch the ground, with small
 * tufts of leaves along them. Trunk, leaves and size ranges come from the feature's JSON.
 */
public class HunchedTreeFeature extends Feature<HunchedTreeFeature.Config> {
    public record Config(BlockState trunk, BlockState leaves, int minHeight, int maxHeight, int minReach, int maxReach)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("trunk").forGetter(Config::trunk),
                BlockState.CODEC.fieldOf("leaves").forGetter(Config::leaves),
                Codec.intRange(3, 8).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(3, 8).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.intRange(2, 10).fieldOf("min_reach").forGetter(Config::minReach),
                Codec.intRange(2, 10).fieldOf("max_reach").forGetter(Config::maxReach)).apply(i, Config::new));
    }

    public HunchedTreeFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos base = ctx.origin();
        if (!level.isEmptyBlock(base) || !level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) {
            return false;
        }
        int height = c.minHeight() + r.nextInt(Math.max(1, c.maxHeight() - c.minHeight() + 1));
        for (int y = 0; y < height; y++) {
            set(level, base.above(y), axis(c.trunk(), Direction.Axis.Y));
        }
        BlockState leaf = c.leaves().hasProperty(BlockStateProperties.PERSISTENT)
                ? c.leaves().setValue(BlockStateProperties.PERSISTENT, true) : c.leaves();
        BlockPos top = base.above(height - 1);
        int branches = 2 + r.nextInt(2);
        for (int b = 0; b < branches; b++) {
            int reach = c.minReach() + r.nextInt(Math.max(1, c.maxReach() - c.minReach() + 1));
            int dz = b == 0 ? 0 : (b == 1 ? -1 : 1) * (1 + r.nextInt(2));
            int prevY = 0;
            for (int i = 1; i <= reach; i++) {
                float t = i / (float) reach;
                // a quarter ellipse: level at first, then falling steeply to one block above the ground
                int drop = Math.max(1, height - 2);
                int y = Math.round(drop * (float) Math.sqrt(Math.max(0, 1 - t * t))) - drop;
                int z = Math.round(dz * Math.min(1, t * 2));
                BlockPos at = top.offset(-i, y, z);
                for (int fill = prevY - 1; fill > y; fill--) {          // no gaps where the branch drops fast
                    set(level, top.offset(-i, fill, z), axis(c.trunk(), Direction.Axis.Y));
                }
                set(level, at, axis(c.trunk(), i == reach || y < prevY - 1 ? Direction.Axis.Y : Direction.Axis.X));
                prevY = y;
                if (i >= reach / 2) {                                   // thin tufts along the outer half
                    for (Direction d : new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST}) {
                        if (r.nextFloat() < (i == reach ? 0.9f : 0.45f)) {
                            set(level, at.relative(d), leaf);
                        }
                    }
                }
            }
        }
        return true;
    }

    private static void set(WorldGenLevel level, BlockPos p, BlockState s) {
        if (level.isEmptyBlock(p) || level.getBlockState(p).canBeReplaced()) {
            level.setBlock(p, s, 2);
        }
    }

    private static BlockState axis(BlockState s, Direction.Axis a) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, a) : s;
    }
}
