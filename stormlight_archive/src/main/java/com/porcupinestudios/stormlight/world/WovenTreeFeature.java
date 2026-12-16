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
 * A drop-dead ({@code stormlight_archive:woven_tree}; docs/plans/roshar-regions/makabak.md): canon, a tall twisty tree
 * whose trunk looks woven of vines and whose branches point up more than out. Two strands wind round each other up a
 * two-by-two column, or (old, thick trees) three or four strands round a three-by-three ring, then a few branches climb
 * steeply out of the top with small tufts of leaves. {@code max_strands} (2-4) caps the strands; how many a tree gets is
 * picked between 2 and that.
 */
public class WovenTreeFeature extends Feature<WovenTreeFeature.Config> {
    public record Config(BlockState trunk, BlockState leaves, int minHeight, int maxHeight, int maxStrands)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("trunk").forGetter(Config::trunk),
                BlockState.CODEC.fieldOf("leaves").forGetter(Config::leaves),
                Codec.intRange(3, 20).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(3, 20).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.intRange(2, 4).optionalFieldOf("max_strands", 2).forGetter(Config::maxStrands)).apply(i, Config::new));
    }

    private static final int[][] TURN = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
    /** The outer cells of a three-by-three column, in order round it. */
    private static final int[][] RING = {{0, 0}, {1, 0}, {2, 0}, {2, 1}, {2, 2}, {1, 2}, {0, 2}, {0, 1}};

    public WovenTreeFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos base = ctx.origin();
        int strands = 2 + r.nextInt(Math.max(1, c.maxStrands() - 1));
        int[][] cells = strands == 2 ? TURN : RING;
        int span = strands == 2 ? 2 : 3;
        for (int x = 0; x < span; x++) {
            for (int z = 0; z < span; z++) {
                BlockPos q = base.offset(x, 0, z);
                if (!level.isEmptyBlock(q) || !level.getBlockState(q.below()).isFaceSturdy(level, q.below(), Direction.UP)) {
                    return false;
                }
            }
        }
        int height = c.minHeight() + r.nextInt(Math.max(1, c.maxHeight() - c.minHeight() + 1)) + (strands - 2);
        BlockState up = axis(c.trunk(), Direction.Axis.Y);
        int phase = r.nextInt(cells.length);
        for (int y = 0; y < height; y++) {
            for (int k = 0; k < strands; k++) {                   // the strands, evenly round the column, turning as they rise
                int[] a = cells[(y / 2 + phase + k * cells.length / strands) % cells.length];
                set(level, base.offset(a[0], y, a[1]), up);
            }
            if (y < 2) {                                          // a solid foot
                for (int x = 0; x < span; x++) {
                    for (int z = 0; z < span; z++) {
                        set(level, base.offset(x, y, z), up);
                    }
                }
            }
        }
        BlockState leaf = c.leaves().hasProperty(BlockStateProperties.PERSISTENT)
                ? c.leaves().setValue(BlockStateProperties.PERSISTENT, true) : c.leaves();
        int branches = 2 + r.nextInt(3) + (strands - 2);
        for (int k = 0; k < branches; k++) {
            int[] start = cells[r.nextInt(cells.length)];
            Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
            BlockPos.MutableBlockPos p = base.offset(start[0], height - 1 - r.nextInt(2), start[1]).mutable();
            int len = 2 + r.nextInt(3);
            for (int i = 0; i < len; i++) {                // steeply up: one out for every one or two up
                p.move(Direction.UP);
                if (i % 2 == 0) {
                    p.move(d);
                }
                set(level, p, up);
            }
            for (Direction t : Direction.values()) {
                if (t != Direction.DOWN && r.nextFloat() < 0.8f) {
                    set(level, p.relative(t), leaf);
                }
            }
            set(level, p.above(2), leaf);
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
