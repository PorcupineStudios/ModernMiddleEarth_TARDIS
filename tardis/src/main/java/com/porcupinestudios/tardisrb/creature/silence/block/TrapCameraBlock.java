package com.porcupinestudios.tardisrb.creature.silence.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A camera on a tripod that takes a picture by itself of any Silent in front of it, seen or not. Load it with paper;
 * the picture hangs out of its front until somebody takes it, and a comparator tells.
 */
public class TrapCameraBlock extends BaseEntityBlock {
    public static final MapCodec<TrapCameraBlock> CODEC = simpleCodec(TrapCameraBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty FLASH = BooleanProperty.create("flash");
    /** A picture waits to be taken out. */
    public static final BooleanProperty PRINT = BooleanProperty.create("print");
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 16, 13);

    public TrapCameraBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FLASH, false)
                .setValue(PRINT, false));
    }

    @Override
    protected MapCodec<TrapCameraBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FLASH, PRINT);
    }

    /** It looks the way you look when you put it down. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TrapCameraBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, Silence.TRAP_CAMERA_BE.get(),
                (l, p, s, be) -> be.tick((ServerLevel) l));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.PAPER) || state.getValue(PRINT)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.getBlockEntity(pos) instanceof TrapCameraBlockEntity be && !level.isClientSide) {
            int n = be.load(stack.getCount());
            if (n > 0) {
                stack.consume(n, player);
                level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1, 1.2F);
            }
            tell(player, be);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof TrapCameraBlockEntity be && !level.isClientSide) {
            if (be.print().isEmpty()) {
                tell(player, be);
            } else {
                ItemStack print = be.take();
                if (player.getMainHandItem().isEmpty()) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, print);
                } else {
                    player.getInventory().placeItemBackInInventory(print);
                }
                level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1, 0.8F);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void tell(Player player, TrapCameraBlockEntity be) {
        player.displayClientMessage(be.film() == 0 ? Component.translatable("block.tardis_rb.trap_camera.empty")
                : Component.translatable("block.tardis_rb.trap_camera.film", be.film()), true);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState to, boolean moved) {
        if (!state.is(to.getBlock()) && level.getBlockEntity(pos) instanceof TrapCameraBlockEntity be) {
            Block.popResource(level, pos, be.print().copy());
            Block.popResource(level, pos, new ItemStack(Items.PAPER, be.film()));
        }
        super.onRemove(state, level, pos, to, moved);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return state.getValue(PRINT) ? 15 : 0;
    }
}
