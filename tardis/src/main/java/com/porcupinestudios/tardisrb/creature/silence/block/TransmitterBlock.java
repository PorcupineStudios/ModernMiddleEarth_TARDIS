package com.porcupinestudios.tardisrb.creature.silence.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.item.NanoRecorderItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A transmitter. Give it a recording of a wounded Silent's words and redstone power, and everyone in its reach is told
 * to kill them all on sight ({@code Broadcasts}).
 */
public class TransmitterBlock extends BaseEntityBlock {
    public static final MapCodec<TransmitterBlock> CODEC = simpleCodec(TransmitterBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** On the air: it holds the words and has power. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** Holds the words. */
    public static final BooleanProperty LOADED = BooleanProperty.create("loaded");
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

    public TransmitterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false)
                .setValue(LOADED, false));
    }

    @Override
    protected MapCodec<TransmitterBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, LOADED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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
        return new TransmitterBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, Silence.TRANSMITTER_BE.get(),
                (l, p, s, be) -> be.tick());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof NanoRecorderItem)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            if (state.getValue(LOADED)) {
                player.displayClientMessage(Component.translatable("block.tardis_rb.transmitter.has"), true);
            } else if (!NanoRecorderItem.of(stack).hasOrder()) {
                player.displayClientMessage(Component.translatable("block.tardis_rb.transmitter.nothing"), true);
            } else {
                BlockState loaded = state.setValue(LOADED, true);
                level.setBlockAndUpdate(pos, loaded);
                refresh(level, pos, loaded);
                level.playSound(null, pos, Silence.RECORDER.get(), SoundSource.BLOCKS, 1, 0.8F);
                player.displayClientMessage(Component.translatable(level.hasNeighborSignal(pos)
                        ? "block.tardis_rb.transmitter.on" : "block.tardis_rb.transmitter.loaded"), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable(state.getValue(LIT) ? "block.tardis_rb.transmitter.on"
                    : state.getValue(LOADED) ? "block.tardis_rb.transmitter.loaded"
                            : "block.tardis_rb.transmitter.empty"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
            boolean moved) {
        if (!level.isClientSide) {
            refresh(level, pos, state);
        }
    }

    static void refresh(Level level, BlockPos pos, BlockState state) {
        boolean on = state.getValue(LOADED) && level.hasNeighborSignal(pos);
        if (on != state.getValue(LIT)) {
            level.setBlock(pos, state.setValue(LIT, on), Block.UPDATE_ALL);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT)) {
            level.addParticle(ParticleTypes.NOTE, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                    random.nextDouble(), 0, 0);
        }
    }
}
