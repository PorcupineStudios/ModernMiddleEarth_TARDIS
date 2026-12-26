package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The two small plates wires end on, flat on any side of a block. A <b>Signal Plate</b> joins wires and redstone: it
 * gives redstone what its wire carries, or (clicked over) reads the redstone round it. A <b>Splitter</b> turns one
 * strand into four: four copies, or (clicked over) a level into its four on/off bits.
 */
public final class PlateBlock extends BaseEntityBlock {
    public static final MapCodec<PlateBlock> CODEC = simpleCodec(p -> new PlateBlock(p, false));
    /** Away from the block it sits on. */
    public static final DirectionProperty FACING = DirectionalBlock.FACING;
    /** The plate's second use: reading redstone, or splitting into bits. */
    public static final BooleanProperty OTHER = BooleanProperty.create("other");

    private final boolean splitter;

    public PlateBlock(Properties p, boolean splitter) {
        super(p);
        this.splitter = splitter;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(OTHER, false));
    }

    public boolean splitter() {
        return splitter;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, OTHER);
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        int e = splitter ? 3 : 4;
        int h = 3;
        return switch (s.getValue(FACING)) {
            case UP -> box(e, 0, e, 16 - e, h, 16 - e);
            case DOWN -> box(e, 16 - h, e, 16 - e, 16, 16 - e);
            case NORTH -> box(e, e, 16 - h, 16 - e, 16 - e, 16);
            case SOUTH -> box(e, e, 0, 16 - e, 16 - e, h);
            case WEST -> box(16 - h, e, e, 16, 16 - e, 16 - e);
            default -> box(0, e, e, h, 16 - e, 16 - e);
        };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState().setValue(FACING, c.getClickedFace());
        return s.canSurvive(c.getLevel(), c.getClickedPos()) ? s : null;
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        Direction f = s.getValue(FACING);
        BlockPos on = pos.relative(f.getOpposite());
        return level.getBlockState(on).isFaceSturdy(level, on, f);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor level, BlockPos pos,
            BlockPos from) {
        return d == s.getValue(FACING).getOpposite() && !s.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(s, d, n, level, pos, from);
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) {
        return s.setValue(FACING, r.rotate(s.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState s, Mirror m) {
        return s.setValue(FACING, m.mirror(s.getValue(FACING)));
    }

    // ------------------------------------------------------------------ using

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return stack.getItem() instanceof WireSpoolItem ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            boolean other = !s.getValue(OTHER);
            level.setBlock(pos, s.setValue(OTHER, other), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4F, other ? 0.7F : 0.6F);
            player.displayClientMessage(Component.translatable("tardis_rb." + (splitter ? "splitter" : "signal_plate")
                    + (other ? ".other" : ".first")), true);
            if (level.getBlockEntity(pos) instanceof PlateBlockEntity be) {
                be.changed();
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ------------------------------------------------------------------ redstone

    @Override
    protected boolean isSignalSource(BlockState s) {
        return !splitter && !s.getValue(OTHER);
    }

    @Override
    protected int getSignal(BlockState s, BlockGetter level, BlockPos pos, Direction d) {
        return isSignalSource(s) && level.getBlockEntity(pos) instanceof PlateBlockEntity be ? be.power() : 0;
    }

    /** Through the block it sits on, like a lever. */
    @Override
    protected int getDirectSignal(BlockState s, BlockGetter level, BlockPos pos, Direction d) {
        return d == s.getValue(FACING) ? getSignal(s, level, pos, d) : 0;
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block b, BlockPos from, boolean moved) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PlateBlockEntity be) {
            be.sense();
        }
    }

    /** Once after loading, for a plate that reads: redstone may have changed meanwhile. */
    @Override
    protected void tick(BlockState s, net.minecraft.server.level.ServerLevel level, BlockPos pos,
            net.minecraft.util.RandomSource random) {
        if (level.getBlockEntity(pos) instanceof PlateBlockEntity be) {
            be.sense();
        }
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this) && level.getBlockEntity(pos) instanceof PlateBlockEntity be && !level.isClientSide) {
            be.sense();
        }
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moved) {
        boolean gone = !s.is(next.getBlock());
        super.onRemove(s, level, pos, next, moved);
        if (gone && !splitter) {
            level.updateNeighborsAt(pos, this);
            level.updateNeighborsAt(pos.relative(s.getValue(FACING).getOpposite()), this);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return new PlateBlockEntity(pos, s);
    }
}
