package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One storm ripple of Greater Hexi's ground (docs/plans/roshar-regions/hexi.md): a low crust a few pixels high with
 * lichen on its stormward (east) face and grass laid flat behind it on the lee (west). Storms always come from the
 * east, so it has no facing. Walk over it like a carpet.
 */
public class RippleCrustBlock extends Block {
    public static final MapCodec<RippleCrustBlock> CODEC = simpleCodec(RippleCrustBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(9, 0, 0, 14, 2, 16), Block.box(0, 0, 0, 16, 1, 16));

    public RippleCrustBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos)
                ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }
}
