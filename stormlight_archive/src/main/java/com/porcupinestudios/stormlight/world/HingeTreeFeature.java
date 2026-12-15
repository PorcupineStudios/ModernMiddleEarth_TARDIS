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
 * Babatharnam's hinge trees ({@code stormlight_archive:hinge_tree}; docs/plans/roshar-regions/babatharnam.md): a trunk
 * hinged at its foot that either stands or lies flat along the ground, whole, as the trees lie down for a highstorm.
 * The crown is a flat tuft at the trunk's end. {@code lying_chance} is the share found lying (slow to rise after a
 * storm; folding them for real when a storm comes is not built yet).
 */
public class HingeTreeFeature extends Feature<HingeTreeFeature.Config> {
    public record Config(BlockState trunk, BlockState crown, int minLength, int maxLength, float lyingChance)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("trunk").forGetter(Config::trunk),
                BlockState.CODEC.fieldOf("crown").forGetter(Config::crown),
                Codec.intRange(2, 16).fieldOf("min_length").forGetter(Config::minLength),
                Codec.intRange(2, 16).fieldOf("max_length").forGetter(Config::maxLength),
                Codec.floatRange(0, 1).fieldOf("lying_chance").forGetter(Config::lyingChance)).apply(i, Config::new));
    }

    public HingeTreeFeature() {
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
        int length = c.minLength() + r.nextInt(Math.max(1, c.maxLength() - c.minLength() + 1));
        boolean lying = r.nextFloat() < c.lyingChance();
        Direction along = lying ? Direction.Plane.HORIZONTAL.getRandomDirection(r) : Direction.UP;
        // the whole trunk must have room (and, lying, ground under most of it)
        for (int i = 1; i <= length; i++) {
            BlockPos p = base.relative(along, i);
            if (!level.isEmptyBlock(p)) {
                return false;
            }
        }
        BlockState log = axis(c.trunk(), along.getAxis());
        level.setBlock(base, log, 2);
        for (int i = 1; i <= length; i++) {
            level.setBlock(base.relative(along, i), log, 2);
        }
        BlockPos end = base.relative(along, length + 1);
        BlockState leaf = c.crown().hasProperty(BlockStateProperties.PERSISTENT)
                ? c.crown().setValue(BlockStateProperties.PERSISTENT, true) : c.crown();
        if (lying) {
            // a crown pressed flat: a low fan spreading from the trunk's end, two blocks high at most
            Direction side = along.getClockWise();
            for (int a = 0; a <= 2; a++) {
                for (int s = -2; s <= 2; s++) {
                    for (int y = 0; y <= (Math.abs(s) < 2 && a < 2 ? 1 : 0); y++) {
                        if (Math.abs(s) + a > 3 || (Math.abs(s) == 2 && a == 2)) {
                            continue;
                        }
                        leaves(level, end.relative(along, a).relative(side, s).above(y), leaf);
                    }
                }
            }
        } else {
            // an umbrella tuft: a wide flat layer and a smaller one over it, with fronds drooping at the rim
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int d = Math.abs(dx) + Math.abs(dz);
                    if (d <= 3) {
                        leaves(level, end.offset(dx, -1, dz), leaf);
                    }
                    if (d <= 1) {
                        leaves(level, end.offset(dx, 0, dz), leaf);
                    }
                    if (d == 3 && r.nextInt(3) == 0) {
                        leaves(level, end.offset(dx, -2, dz), leaf);
                    }
                }
            }
        }
        return true;
    }

    private static void leaves(WorldGenLevel level, BlockPos p, BlockState leaf) {
        if (level.isEmptyBlock(p) || level.getBlockState(p).canBeReplaced()) {
            level.setBlock(p, leaf, 2);
        }
    }

    private static BlockState axis(BlockState s, Direction.Axis a) {
        return s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, a) : s;
    }
}
