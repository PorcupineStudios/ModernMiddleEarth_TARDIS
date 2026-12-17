package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A Reshi village on a greatshell island ({@code stormlight_archive:reshi_village}; docs/plans/roshar-regions/reshi.md).
 * Canon (WoR Interlude 3): the islands are living greatshells; the Reshi live on them in villages of huts and lower food
 * to the creature's mouth on ropes over the shell's edge. Ours: three to five open-sided huts raised a step on frondtree
 * posts with a plank floor and a peaked roof thatched with dried fronds (light, so the island's moving and the warm wet air don't matter;
 * our guess), and at the nearest shore a feeding post with a rope hanging over the water.
 */
public class ReshiVillageFeature extends Feature<ReshiVillageFeature.Config> {
    public record Config(BlockState post, BlockState floor, BlockState thatch, BlockState rope, int minHuts, int maxHuts,
                         int radius) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("post").forGetter(Config::post),
                BlockState.CODEC.fieldOf("floor").forGetter(Config::floor),
                BlockState.CODEC.fieldOf("thatch").forGetter(Config::thatch),
                BlockState.CODEC.fieldOf("rope").forGetter(Config::rope),
                Codec.intRange(1, 8).fieldOf("min_huts").forGetter(Config::minHuts),
                Codec.intRange(1, 8).fieldOf("max_huts").forGetter(Config::maxHuts),
                Codec.intRange(4, 16).fieldOf("radius").forGetter(Config::radius)).apply(i, Config::new));
    }

    public ReshiVillageFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        if (!dry(level, cx, cz)) {
            return false;
        }
        List<BlockPos> huts = new ArrayList<>();
        int want = c.minHuts() + r.nextInt(Math.max(1, c.maxHuts() - c.minHuts() + 1));
        for (int tries = 0; tries < want * 10 && huts.size() < want; tries++) {
            int x = cx + r.nextInt(2 * c.radius() + 1) - c.radius(), z = cz + r.nextInt(2 * c.radius() + 1) - c.radius();
            if (huts.stream().anyMatch(h -> Math.abs(h.getX() - x) < 7 && Math.abs(h.getZ() - z) < 7)) {
                continue;
            }
            boolean ok = true;
            for (int dx = -2; dx <= 2 && ok; dx += 2) {
                for (int dz = -2; dz <= 2 && ok; dz += 2) {
                    ok = dry(level, x + dx, z + dz);
                }
            }
            if (!ok) {
                continue;
            }
            BlockPos base = top(level, x, z);
            huts.add(base);
            hut(level, base, c);
        }
        if (huts.isEmpty()) {
            return false;
        }
        feedingPost(level, new BlockPos(cx, 0, cz), c);
        return true;
    }

    /** An open-sided hut: four posts, a plank floor a step up, a peaked roof of fronds. */
    private static void hut(WorldGenLevel level, BlockPos base, Config c) {
        int floorY = base.getY();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int y = floorY; y <= floorY + 6; y++) {
                    level.setBlock(base.offset(dx, y - floorY, dz), Blocks.AIR.defaultBlockState(), 2);
                }
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                if (corner) {
                    for (int y = -1; y <= 2; y++) {
                        level.setBlock(base.offset(dx, y, dz), c.post(), 2);
                    }
                } else {
                    level.setBlock(base.offset(dx, 0, dz), c.floor(), 2);
                }
            }
        }
        // the roof: a frond pyramid from a 7x7 eave down to a point
        for (int ring = 3, y = 3; ring >= 0; ring--, y++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == ring || ring == 0) {
                        level.setBlock(base.offset(dx, y, dz), c.thatch(), 2);
                    }
                }
            }
        }
    }

    /** The feeding post: at the nearest shore, a post with an arm over the water and a rope hanging from it. */
    private static void feedingPost(WorldGenLevel level, BlockPos centre, Config c) {
        Direction best = null;
        int bestD = Integer.MAX_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i <= 22; i++) {
                if (!dry(level, centre.getX() + d.getStepX() * i, centre.getZ() + d.getStepZ() * i)) {
                    if (i < bestD) {
                        bestD = i;
                        best = d;
                    }
                    break;
                }
            }
        }
        if (best == null || bestD < 2) {
            return;
        }
        BlockPos land = top(level, centre.getX() + best.getStepX() * (bestD - 1), centre.getZ() + best.getStepZ() * (bestD - 1));
        BlockPos waterTop = top(level, centre.getX() + best.getStepX() * bestD, centre.getZ() + best.getStepZ() * bestD);
        for (int y = 0; y < 3; y++) {
            level.setBlock(land.above(y), c.post(), 2);
        }
        BlockState arm = c.post().hasProperty(BlockStateProperties.AXIS)
                ? c.post().setValue(BlockStateProperties.AXIS, best.getAxis()) : c.post();
        BlockPos armAt = land.above(3).relative(best);
        level.setBlock(land.above(3), arm, 2);
        level.setBlock(armAt, arm, 2);
        for (int y = armAt.getY() - 1; y >= waterTop.getY(); y--) {
            BlockPos p = new BlockPos(armAt.getX(), y, armAt.getZ());
            if (level.getBlockState(p).isAir()) {
                level.setBlock(p, c.rope(), 2);
            }
        }
    }

    /** Dry land here: the column's top isn't water. */
    private static boolean dry(WorldGenLevel level, int x, int z) {
        int y = FeatureSurface.height(level, x, z) - 1;
        return !level.getBlockState(new BlockPos(x, y, z)).is(Blocks.WATER)
                && !level.getFluidState(new BlockPos(x, y, z)).isSource();
    }

    /** The first open block above the ground (plants, fronds and logs of trees count as open). */
    private static BlockPos top(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, FeatureSurface.height(level, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced() && !below.is(net.minecraft.tags.BlockTags.LEAVES)
                    && !below.is(net.minecraft.tags.BlockTags.LOGS)) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.immutable();
    }
}
