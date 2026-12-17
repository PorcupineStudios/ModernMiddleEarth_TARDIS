package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A Steen merchant harbour ({@code stormlight_archive:steen_harbour}; docs/plans/roshar-regions/steen.md). Canon: Steen
 * is a small peninsula kingdom on the sea, probably ruled by merchant lords; its land isn't described. Ours (a guess): a
 * plank pier on posts out into the sea from the nearest shore, railed, with barrels stacked on it and a lantern at its
 * end, and two or three warehouses of the coast's pale stone, flat-roofed, with wide doors toward the pier.
 */
public class SteenHarbourFeature extends Feature<SteenHarbourFeature.Config> {
    public record Config(BlockState deck, BlockState post, BlockState rail, BlockState wall, BlockState roof, BlockState cargo,
                         BlockState lamp, int pierLength) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("deck").forGetter(Config::deck),
                BlockState.CODEC.fieldOf("post").forGetter(Config::post),
                BlockState.CODEC.fieldOf("rail").forGetter(Config::rail),
                BlockState.CODEC.fieldOf("wall").forGetter(Config::wall),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("cargo").forGetter(Config::cargo),
                BlockState.CODEC.fieldOf("lamp").forGetter(Config::lamp),
                Codec.intRange(4, 20).fieldOf("pier_length").forGetter(Config::pierLength)).apply(i, Config::new));
    }

    private static final int REACH = 12;

    public SteenHarbourFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        if (water(level, cx, cz)) {
            return false;
        }
        // the nearest shore in the four directions
        Direction sea = null;
        int shore = Integer.MAX_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i <= REACH; i++) {
                if (water(level, cx + d.getStepX() * i, cz + d.getStepZ() * i)) {
                    if (i < shore) {
                        shore = i;
                        sea = d;
                    }
                    break;
                }
            }
        }
        if (sea == null || shore < 6) {
            return false;
        }
        Direction side = sea.getClockWise();
        BlockPos land = ground(level, cx + sea.getStepX() * (shore - 1), cz + sea.getStepZ() * (shore - 1));
        int deckY = land.getY();
        // stay inside the chunks a feature may write to: the pier's end at most 23 from the chunk centre
        int pierLength = Math.max(4, Math.min(c.pierLength(), 23 - (shore - 1)));
        // the pier: three wide, out from the shore over the water, posts down to the bed every third block
        List<BlockPos> rails = new ArrayList<>();
        for (int i = 0; i < pierLength; i++) {
            for (int w = -1; w <= 1; w++) {
                BlockPos p = land.relative(sea, i + 1).relative(side, w).atY(deckY);
                level.setBlock(p, c.deck(), 2);
                if (Math.abs(w) == 1) {
                    if (i % 3 == 0) {
                        for (BlockPos q = p.below(); q.getY() > level.getMinBuildHeight() && !level.getBlockState(q).isSolid(); q = q.below()) {
                            level.setBlock(q, c.post(), 2);
                        }
                    }
                    BlockPos rail = p.above();
                    level.setBlock(rail, c.rail(), 2);
                    rails.add(rail);
                }
            }
        }
        BlockPos end = land.relative(sea, pierLength).atY(deckY + 1);
        level.setBlock(end, c.lamp(), 2);
        for (int k = 0; k < 3; k++) {       // cargo waiting on the pier
            BlockPos p = land.relative(sea, 2 + r.nextInt(Math.max(1, pierLength - 3))).atY(deckY + 1);
            if (level.getBlockState(p).isAir()) {
                level.setBlock(p, c.cargo(), 2);
                if (r.nextBoolean() && level.getBlockState(p.above()).isAir()) {
                    level.setBlock(p.above(), c.cargo(), 2);
                }
            }
        }
        for (BlockPos p : rails) {
            level.setBlock(p, Block.updateFromNeighbourShapes(level.getBlockState(p), level, p), 2);
        }
        // the warehouses, inland of the pier's foot, doors toward it
        int sheds = 2 + r.nextInt(2);
        for (int s = 0; s < sheds; s++) {
            int along = (s - (sheds - 1) / 2) * 9;         // side by side along the shore, nine apart
            BlockPos foot = land.relative(sea.getOpposite(), 6).relative(side, along);
            warehouse(level, ground(level, foot.getX(), foot.getZ()), sea, c);
        }
        return true;
    }

    /** A warehouse: seven by five of pale stone, four high, a flat roof, a doorway two wide facing the sea. */
    private static void warehouse(WorldGenLevel level, BlockPos centre, Direction sea, Config c) {
        Direction side = sea.getClockWise();
        for (int a = -3; a <= 3; a++) {
            for (int b = -2; b <= 2; b++) {
                BlockPos col = centre.relative(side, a).relative(sea, b);
                BlockPos g = col.atY(centre.getY());
                for (int y = -3; y < 0; y++) {
                    if (!level.getBlockState(g.above(y)).isSolid()) {
                        level.setBlock(g.above(y), c.wall(), 2);
                    }
                }
                boolean edge = Math.abs(a) == 3 || Math.abs(b) == 2;
                for (int y = 0; y < 4; y++) {
                    boolean door = b == 2 && (a == 0 || a == 1) && y < 3;
                    level.setBlock(g.above(y), edge && !door ? c.wall() : Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(g.above(4), c.roof(), 2);
            }
        }
    }

    private static boolean water(WorldGenLevel level, int x, int z) {
        int y = FeatureSurface.height(level, x, z) - 1;
        return level.getBlockState(new BlockPos(x, y, z)).is(Blocks.WATER);
    }

    private static BlockPos ground(WorldGenLevel level, int x, int z) {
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
