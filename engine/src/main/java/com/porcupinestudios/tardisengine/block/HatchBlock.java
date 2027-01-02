package com.porcupinestudios.tardisengine.block;

import com.porcupinestudios.tardisengine.EngineData;
import com.porcupinestudios.tardisengine.world.EngineWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The way into a tank: loads it, and opens for cleaning. Opening it while the tank is in use ruptures it. */
public final class HatchBlock extends ShellBlock implements EntityBlock {
    public HatchBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(BlockStateProperties.OPEN);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return new HatchBlockEntity(pos, s);
    }

    /** Open, you can reach through it: only the frame is solid to the crosshair when you aim at the frame. */
    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        return s.getValue(BlockStateProperties.OPEN) ? FRAME : Shapes.block();
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(this) && level.getBlockEntity(pos) instanceof HatchBlockEntity b) {
            Block.popResource(level, pos, b.empties);
        }
        super.onRemove(s, level, pos, now, moving);
    }

    private static final VoxelShape FRAME = Shapes.join(Shapes.block(), Shapes.or(Block.box(2, 2, 0, 14, 14, 16),
            Block.box(0, 2, 2, 16, 14, 14), Block.box(2, 0, 2, 14, 16, 14)), net.minecraft.world.phys.shapes.BooleanOp.ONLY_FIRST);

    @Override
    protected VoxelShape getOcclusionShape(BlockState s, BlockGetter level, BlockPos pos) {
        return s.getValue(BlockStateProperties.OPEN) ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel sl) {
            if (s.getValue(BlockStateProperties.OPEN)) {
                level.setBlockAndUpdate(pos, s.setValue(BlockStateProperties.OPEN, false));
                level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1, 0.7f);
            } else if (!EngineWorld.get(sl).ruptureIfUsed(pos)) {
                level.setBlockAndUpdate(pos, s.setValue(BlockStateProperties.OPEN, true));
                level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1, 0.7f);
            }
            Parts.changed(level);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        EngineData.Load load = EngineData.loadOf(stack);
        if (load != null || level.isClientSide && isLoad(stack)) {
            if (level instanceof ServerLevel sl) {
                String problem = EngineWorld.get(sl).load(pos, load);
                if (problem != null) {
                    player.displayClientMessage(Component.translatable("tardis_engine.load." + problem), true);
                } else {
                    stack.consume(1, player);
                    if (!player.hasInfiniteMaterials() && load.leaves() != net.minecraft.world.item.Items.AIR) {
                        player.getInventory().placeItemBackInInventory(new ItemStack(load.leaves()));
                    }
                    level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1, 0.8f);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, s, level, pos, player, hand, hit);
    }

    // the list of loads lives on the server; the client only has to not place the bucket or the ice
    private static boolean isLoad(ItemStack stack) {
        return stack.is(com.porcupinestudios.tardisengine.EngineRegistry.LOADS);
    }
}
