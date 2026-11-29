package com.porcupinestudios.lotrport.content;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * LOTR's sand and gravel slabs (LOTRBlockSlabFalling): a slab falls when nothing holds it up, as sand does. Marked
 * {@code "falling": true} in blocks.json (converter/falling.py).
 */
public class FallingSlabBlock extends SlabBlock implements Fallable {
    public FallingSlabBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState old,
            boolean moved) {
        level.scheduleTick(pos, this, 2);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level,
            BlockPos pos, BlockPos neighbourPos) {
        level.scheduleTick(pos, this, 2);
        return super.updateShape(state, dir, neighbour, level, pos, neighbourPos);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (isFree(level.getBlockState(pos.below())) && pos.getY() >= level.getMinBuildHeight()) {
            FallingBlockEntity.fall(level, pos, state);
        }
    }

    private static boolean isFree(BlockState state) {
        return net.minecraft.world.level.block.FallingBlock.isFree(state);
    }
}
