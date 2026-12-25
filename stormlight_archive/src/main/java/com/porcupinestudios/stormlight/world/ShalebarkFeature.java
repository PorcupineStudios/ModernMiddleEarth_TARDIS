package com.porcupinestudios.stormlight.world;

import com.porcupinestudios.stormlight.block.ShalebarkCrustBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.BlockStateConfiguration;

/**
 * A patch of shalebark ({@code stormlight_archive:shalebark}, config {@code {"state": ...}} picks the kind): tries air
 * round the origin and hangs shelves on any rock side next to it (1-4 to a block, more often few), and now and then
 * sets a low clump on top of rock. Walls win: a spot with a rock side beside it always gets a wall shelf, and a
 * wall shelf runs on along the wall for a few blocks, so the shelves join into long bands.
 */
public class ShalebarkFeature extends Feature<BlockStateConfiguration> {
    static final int TRIES = 64, XZ = 4, Y = 4;
    /** The chance a spot with only ground under it (no wall beside it) still gets a low clump. */
    static final float FLOOR_CHANCE = 0.08f;

    public ShalebarkFeature() {
        super(BlockStateConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<BlockStateConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        BlockState kind = ctx.config().state;
        if (!(kind.getBlock() instanceof ShalebarkCrustBlock)) {
            return false;
        }
        List<BlockPos> done = new ArrayList<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        List<Direction> walls = new ArrayList<>(4);
        for (int i = 0; i < TRIES; i++) {
            p.setWithOffset(ctx.origin(), r.nextInt(2 * XZ + 1) - XZ, r.nextInt(2 * Y + 1) - Y, r.nextInt(2 * XZ + 1) - XZ);
            if (!level.isEmptyBlock(p)) {
                continue;
            }
            walls.clear();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (ShalebarkCrustBlock.canHang(level, p, d)) {
                    walls.add(d);
                }
            }
            Direction facing;
            if (!walls.isEmpty()) {
                facing = walls.get(r.nextInt(walls.size()));
            } else if (r.nextFloat() < FLOOR_CHANCE && ShalebarkCrustBlock.canHang(level, p, Direction.UP)) {
                facing = Direction.UP;
            } else {
                continue;
            }
            if (facing == Direction.UP) {
                set(level, p, kind, facing, 1 + r.nextInt(2), done);
                continue;
            }
            // a run along the wall, the shelf count drifting by one from block to block
            int shelves = 1 + Math.min(r.nextInt(4), r.nextInt(4)), run = 1 + r.nextInt(5);
            Direction along = r.nextBoolean() ? ShalebarkCrustBlock.left(facing) : ShalebarkCrustBlock.right(facing);
            BlockPos.MutableBlockPos q = p.mutable();
            for (int k = 0; k < run && level.isEmptyBlock(q) && ShalebarkCrustBlock.canHang(level, q, facing); k++) {
                set(level, q, kind, facing, shelves, done);
                shelves = Math.clamp(shelves + r.nextInt(3) - 1, 1, ShalebarkCrustBlock.MAX);
                q.move(along);
            }
        }
        for (BlockPos d : done) {          // now every piece is down, join each to its neighbours
            BlockState now = level.getBlockState(d);
            if (now.getBlock() instanceof ShalebarkCrustBlock) {   // a write the region dropped leaves air here
                level.setBlock(d, ShalebarkCrustBlock.connected(level, d, now), Block.UPDATE_CLIENTS);
            }
        }
        return !done.isEmpty();
    }

    private static void set(WorldGenLevel level, BlockPos pos, BlockState kind, Direction facing, int shelves,
                            List<BlockPos> done) {
        if (level.setBlock(pos, kind.setValue(ShalebarkCrustBlock.FACING, facing).setValue(ShalebarkCrustBlock.SHELVES, shelves),
                Block.UPDATE_CLIENTS)) {
            done.add(pos.immutable());
        }
    }
}
