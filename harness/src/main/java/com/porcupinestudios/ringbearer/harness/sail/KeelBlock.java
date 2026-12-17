package com.porcupinestudios.ringbearer.harness.sail;

import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * A keel or a rudder under a ship (harness/docs/sails.md): faces the bow. In water it grips sideways
 * ({@link KeelBlockEntity}); a rudder turns its grip by the redstone on its sides (left minus right, 15 = 35 degrees,
 * as Offroad's wheel mounts steer), so whatever steers Offroad's wheels steers it.
 */
public class KeelBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<KeelBlock> CODEC = simpleCodec(p -> new KeelBlock(p, false));
    final boolean rudder;

    public KeelBlock(Properties properties, boolean rudder) {
        super(properties);
        this.rudder = rudder;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new KeelBlockEntity(pos, state);
    }
}
