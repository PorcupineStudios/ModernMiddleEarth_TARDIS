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
 * A storm-bent tree ({@code stormlight_archive:leaning_tree}; docs/plans/roshar-regions/natanatan.md): a thick low trunk
 * that steps downwind (west, the way the highstorms blow) as it rises, and a crown combed out flat on its lee side.
 * Trunk, crown, height range and how often the trunk steps over come from the feature's JSON.
 */
public class LeaningTreeFeature extends Feature<LeaningTreeFeature.Config> {
    public record Config(BlockState trunk, BlockState crown, int minHeight, int maxHeight, float leanChance)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("trunk").forGetter(Config::trunk),
                BlockState.CODEC.fieldOf("crown").forGetter(Config::crown),
                Codec.intRange(2, 16).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(2, 16).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.floatRange(0, 1).fieldOf("lean_chance").forGetter(Config::leanChance)).apply(i, Config::new));
    }

    public LeaningTreeFeature() {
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
        BlockState up = axis(c.trunk(), Direction.Axis.Y), across = axis(c.trunk(), Direction.Axis.X);
        BlockPos.MutableBlockPos p = base.mutable();
        for (int i = 0; i < height; i++) {
            if (!level.isEmptyBlock(p) && !level.getBlockState(p).canBeReplaced()) {
                return i > 1;
            }
            level.setBlock(p, up, 2);
            if (i >= 1 && i < height - 1 && r.nextFloat() < c.leanChance()) {
                p.move(Direction.WEST);
                if (level.isEmptyBlock(p)) {
                    level.setBlock(p, across, 2);
                }
            }
            p.move(Direction.UP);
        }
        BlockPos top = p.below().immutable();
        BlockState leaf = c.crown().hasProperty(BlockStateProperties.PERSISTENT)
                ? c.crown().setValue(BlockStateProperties.PERSISTENT, true) : c.crown();
        // the crown streams west: long on the lee side, cut short on the storm side, low and flat
        for (int dx = -4; dx <= 1; dx++) {
            int half = dx <= -3 ? 1 : 2;
            for (int dz = -half; dz <= half; dz++) {
                for (int dy = 0; dy <= (dx >= -2 && Math.abs(dz) < 2 ? 1 : 0); dy++) {
                    if (dx == 1 && Math.abs(dz) == 2) {
                        continue;
                    }
                    BlockPos q = top.offset(dx, dy, dz);
                    if (level.isEmptyBlock(q) || level.getBlockState(q).canBeReplaced()) {
                        level.setBlock(q, leaf, 2);
                    }
                }
            }
        }
        return true;
    }

    private static BlockState axis(BlockState s, Direction.Axis a) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, a) : s;
    }
}
