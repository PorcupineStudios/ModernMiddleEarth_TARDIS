package com.porcupinestudios.ringbearer.harness.sail;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringbearer.harness.HarnessMod;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A sail on a ship (harness/docs/sails.md): a stretch of mast with its canvas. It faces the bow (place it looking the
 * way the ship sails). The canvas swings to its trim (drawn by {@code client/SailRenderer}); the force is
 * {@link SailBlockEntity}'s. Its rig (fore-and-aft or square) is data ({@code sail_rig/}).
 */
public class SailBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<SailBlock> CODEC = simpleCodec(SailBlock::new);
    private static final VoxelShape MAST = Block.box(6.5, 0, 6.5, 9.5, 16, 9.5);

    public SailBlock(Properties properties) {
        super(properties);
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

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return MAST;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SailBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide && type == HarnessMod.SAIL_BE.get()
                ? (l, p, s, be) -> ((SailBlockEntity) be).clientTick() : null;
    }
}
