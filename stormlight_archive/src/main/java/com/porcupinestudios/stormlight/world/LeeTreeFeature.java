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
 * A tree that grows leaves on its lee side only ({@code stormlight_archive:lee_tree}; docs/plans/roshar-regions/highlands.md):
 * the stumpweight (canon: about six feet tall, a knobby trunk, leaves only on the leeward side, folding round the trunk
 * in a storm). A short trunk with knobs sticking out, and leaves down its whole west face. Trunk,
 * leaves, heights and knob chance come from the feature's JSON.
 */
public class LeeTreeFeature extends Feature<LeeTreeFeature.Config> {
    public record Config(BlockState trunk, BlockState leaves, int minHeight, int maxHeight, float knobChance)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("trunk").forGetter(Config::trunk),
                BlockState.CODEC.fieldOf("leaves").forGetter(Config::leaves),
                Codec.intRange(2, 12).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(2, 12).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.floatRange(0, 1).fieldOf("knob_chance").forGetter(Config::knobChance)).apply(i, Config::new));
    }

    public LeeTreeFeature() {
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
        BlockState up = axis(c.trunk(), Direction.Axis.Y);
        for (int y = 0; y < height; y++) {
            set(level, base.above(y), up);
            if (y >= 1 && y < height - 1 && r.nextFloat() < c.knobChance()) {      // knobs, never on the lee face
                Direction d = new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST}[r.nextInt(3)];
                set(level, base.above(y).relative(d), axis(c.trunk(), d.getAxis()));
            }
        }
        BlockState leaf = c.leaves().hasProperty(BlockStateProperties.PERSISTENT)
                ? c.leaves().setValue(BlockStateProperties.PERSISTENT, true) : c.leaves();
        // big leaves on the west face all the way down the trunk, like the rungs of a ladder (canon): a row every
        // block, alternately wide and long, crowned by one over the top
        for (int y = 1; y <= height; y++) {
            set(level, base.offset(-1, y, 0), leaf);
            if (y % 2 == 1) {
                set(level, base.offset(-1, y, -1), leaf);
                set(level, base.offset(-1, y, 1), leaf);
            } else if (r.nextFloat() < 0.6f) {
                set(level, base.offset(-2, y, 0), leaf);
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
