package com.porcupinestudios.tardisrb.creature.vashta.library;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A reading lamp: a glass globe under a ceiling, or a lit block in a wall. In a Great Library its floor's lighting desk
 * rules it ({@link Libraries#lamps}); anywhere else redstone does.
 */
final class LampBlock extends Block {
    private static final VoxelShape GLOBE = Shapes.or(box(4, 3, 4, 12, 11, 12), box(7, 11, 7, 9, 16, 9));

    LampBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.LIT, false)
                .setValue(BlockStateProperties.HANGING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.LIT, BlockStateProperties.HANGING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HANGING, context.getClickedFace()
                == net.minecraft.core.Direction.DOWN).setValue(BlockStateProperties.LIT,
                context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block from, BlockPos fromPos,
            boolean moving) {
        boolean powered = level.hasNeighborSignal(pos);
        if (level instanceof net.minecraft.server.level.ServerLevel server
                && state.getValue(BlockStateProperties.LIT) != powered && Libraries.at(server, pos).isEmpty()) {
            level.setBlock(pos, state.setValue(BlockStateProperties.LIT, powered), UPDATE_ALL);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(BlockStateProperties.HANGING) ? GLOBE : Shapes.block();
    }
}
