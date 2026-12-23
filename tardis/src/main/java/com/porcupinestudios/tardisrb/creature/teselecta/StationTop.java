package com.porcupinestudios.tardisrb.creature.teselecta;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The upper half of a station taller than a block: nothing to see or bump into, but using it uses the station. */
public class StationTop extends Block {
    private static final VoxelShape CHAIR = Block.box(2, 0, 2, 14, 12, 14);

    public StationTop(Properties properties) {
        super(properties);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        BlockState station = level.getBlockState(pos.below());
        return station.is(TeselectaContent.HELM.get()) ? CHAIR
                : station.getBlock() instanceof StationBlock ? Shapes.block() : Shapes.empty();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        BlockState below = level.getBlockState(pos.below());
        return below.getBlock() instanceof StationBlock
                ? below.useItemOn(held, level, player, hand, hit.withPosition(pos.below()))
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        BlockState below = level.getBlockState(pos.below());
        return below.getBlock() instanceof StationBlock
                ? below.useWithoutItem(level, player, hit.withPosition(pos.below())) : InteractionResult.PASS;
    }
}
