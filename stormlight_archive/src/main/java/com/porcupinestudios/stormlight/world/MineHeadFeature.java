package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A small Bav mine ({@code stormlight_archive:mine_head}; docs/plans/roshar-regions/jahkeved.md). Canon (TWoK Interlude
 * 3): Bavland, a small land bordering Jah Keved south-west of the Horneater Peaks, has many small mines and villages and
 * the transient workers they draw. Ours: a timber-lined shaft two wide, a ladder down one wall to a short drift at the
 * foot, a headframe of posts and a beam over it with a windlass log, a fence round the mouth but on the ladder side, and
 * a spoil heap beside it with ore showing in the waste. Sizes and blocks come from the feature's JSON.
 */
public class MineHeadFeature extends Feature<MineHeadFeature.Config> {
    public record Config(BlockState post, BlockState lining, BlockState fence, BlockState ladder, List<BlockState> spoil,
            List<BlockState> ore, int minDepth, int maxDepth, float oreChance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("post").forGetter(Config::post),
                BlockState.CODEC.fieldOf("lining").forGetter(Config::lining),
                BlockState.CODEC.fieldOf("fence").forGetter(Config::fence),
                BlockState.CODEC.fieldOf("ladder").forGetter(Config::ladder),
                BlockState.CODEC.listOf().fieldOf("spoil").forGetter(Config::spoil),
                BlockState.CODEC.listOf().fieldOf("ore").forGetter(Config::ore),
                Codec.intRange(4, 30).fieldOf("min_depth").forGetter(Config::minDepth),
                Codec.intRange(4, 30).fieldOf("max_depth").forGetter(Config::maxDepth),
                Codec.floatRange(0, 1).fieldOf("ore_chance").forGetter(Config::oreChance)).apply(i, Config::new));
    }

    public MineHeadFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = ctx.origin();
        int y = FeatureSurface.height(level, o.getX(), o.getZ());
        BlockPos top = new BlockPos(o.getX(), y, o.getZ());
        for (int k = 0; k < 3 && level.getBlockState(top.below()).canBeReplaced(); k++) {
            top = top.below();
        }
        if (!level.getBlockState(top.below()).isFaceSturdy(level, top.below(), Direction.UP)) {
            return false;
        }
        int depth = c.minDepth() + r.nextInt(Math.max(1, c.maxDepth() - c.minDepth() + 1));
        // the shaft: a 2 x 2 hole inside a lining ring 4 x 4, ladder on the north wall
        for (int d = 1; d <= depth; d++) {
            for (int dx = -1; dx <= 2; dx++) {
                for (int dz = -1; dz <= 2; dz++) {
                    BlockPos p = top.offset(dx, -d, dz);
                    boolean inside = dx >= 0 && dx <= 1 && dz >= 0 && dz <= 1;
                    level.setBlock(p, inside ? air() : c.lining(), 2);
                }
            }
            level.setBlock(top.offset(0, -d, 0), c.ladder().setValue(LadderBlock.FACING, Direction.SOUTH), 2);
        }
        // the drift at the foot: a short tunnel east, timbered at its mouth
        BlockPos foot = top.below(depth);
        for (int i = 2; i <= 5; i++) {
            for (int h = 0; h < 2; h++) {
                level.setBlock(foot.offset(i, h, 0), air(), 2);
                level.setBlock(foot.offset(i, h, 1), air(), 2);
            }
            level.setBlock(foot.offset(i, -1, 0), c.lining(), 2);
            level.setBlock(foot.offset(i, -1, 1), c.lining(), 2);
            if (i == 3) {
                for (int h = 0; h < 2; h++) {
                    level.setBlock(foot.offset(i, h, -1), c.post(), 2);
                    level.setBlock(foot.offset(i, h, 2), c.post(), 2);
                }
                level.setBlock(foot.offset(i, 2, 0), c.lining(), 2);
                level.setBlock(foot.offset(i, 2, 1), c.lining(), 2);
            }
            if (r.nextFloat() < c.oreChance() * 2) {
                level.setBlock(foot.offset(i, 0, r.nextBoolean() ? -1 : 2), pick(c.ore(), r), 2);
            }
        }
        // the mouth: fence round it but on the ladder (north) side
        for (int dx = -1; dx <= 2; dx++) {
            for (int dz = -1; dz <= 2; dz++) {
                boolean ring = dx == -1 || dx == 2 || dz == -1 || dz == 2;
                if (ring && dz != -1) {
                    level.setBlock(top.offset(dx, 0, dz), c.fence(), 2);
                } else if (!ring) {
                    level.setBlock(top.offset(dx, 0, dz), air(), 2);
                }
            }
        }
        level.setBlock(top.offset(0, 0, -1), c.lining(), 2);                // holds the top rung
        level.setBlock(top.offset(0, 0, 0), c.ladder().setValue(LadderBlock.FACING, Direction.SOUTH), 2);
        // the headframe: posts at two corners, a beam across, a windlass log under it
        for (int h = 0; h < 4; h++) {
            level.setBlock(top.offset(-1, h, 0), c.post(), 2);
            level.setBlock(top.offset(2, h, 0), c.post(), 2);
        }
        for (int dx = -1; dx <= 2; dx++) {
            level.setBlock(top.offset(dx, 4, 0), c.lining(), 2);
        }
        level.setBlock(top.offset(0, 3, 1), c.post(), 2);
        // the spoil heap: a low mound to the west, ore showing in the waste
        BlockPos heap = top.offset(-5, 0, 1);
        int rad = 2 + r.nextInt(2);
        for (int dx = -rad; dx <= rad; dx++) {
            for (int dz = -rad; dz <= rad; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                int h = (int) Math.round((rad + 0.5 - dist) * 0.9);
                for (int k = 0; k < h; k++) {
                    BlockPos p = heap.offset(dx, k, dz);
                    if (level.getBlockState(p).canBeReplaced()) {
                        level.setBlock(p, r.nextFloat() < c.oreChance() ? pick(c.ore(), r) : pick(c.spoil(), r), 2);
                    }
                }
            }
        }
        return true;
    }

    private static BlockState air() {
        return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
    }

    private static BlockState pick(List<BlockState> list, RandomSource r) {
        return list.get(r.nextInt(list.size()));
    }
}
