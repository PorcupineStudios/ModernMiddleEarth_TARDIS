package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.tardisrb.net.WiringNet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A logic panel: a breadboard in a frame, {@code width} x {@code height} blocks and a quarter of a block deep, hung on
 * the back of its blocks. Click it to open the breadboard; wires join it along its bottom edge, inputs on the left. Its lower
 * left block (as you face it) is its home, which holds the board; its limits are data
 * ({@code LogicTuning.Panel}, by {@link #size}).
 */
public final class LogicPanelBlock extends BaseEntityBlock {
    public static final MapCodec<LogicPanelBlock> CODEC = simpleCodec(p -> new LogicPanelBlock(p, null, 1, 1));
    /** The way its front faces. */
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Which of its blocks this is: along + width x up. */
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 5);
    /** How far the frame stands out from the wall, in blocks. */
    public static final double DEPTH = 0.25;

    private final ResourceLocation size;
    private final int width;
    private final int height;

    public LogicPanelBlock(Properties p, ResourceLocation size, int width, int height) {
        super(p);
        this.size = size;
        this.width = width;
        this.height = height;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 0));
    }

    public ResourceLocation size() {
        return size;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** Toward the right of someone facing the panel. */
    public static Direction right(BlockState s) {
        return s.getValue(FACING).getCounterClockWise();
    }

    public BlockPos home(BlockPos pos, BlockState s) {
        int part = s.getValue(PART);
        return pos.relative(right(s), -(part % width)).below(part / width);
    }

    private BlockPos part(BlockPos home, BlockState s, int i) {
        return home.relative(right(s), i % width).above(i / width);
    }

    public static LogicPanelBlockEntity board(BlockGetter level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.getBlock() instanceof LogicPanelBlock b
                && level.getBlockEntity(b.home(pos, s)) instanceof LogicPanelBlockEntity be ? be : null;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, PART);
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        return switch (s.getValue(FACING)) {
            case NORTH -> box(0, 0, 12, 16, 16, 16);
            case SOUTH -> box(0, 0, 0, 16, 16, 4);
            case WEST -> box(12, 0, 0, 16, 16, 16);
            default -> box(0, 0, 0, 4, 16, 16);
        };
    }

    // ------------------------------------------------------------------ placing and breaking

    /** The block clicked becomes the middle of the bottom row. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite())
                .setValue(PART, (width - 1) / 2);
        BlockPos home = home(c.getClickedPos(), s);
        for (int i = 0; i < width * height; i++) {
            BlockPos p = part(home, s, i);
            if (!c.getLevel().getBlockState(p).canBeReplaced(c) || c.getLevel().isOutsideBuildHeight(p)
                    || !c.getLevel().getWorldBorder().isWithinBounds(p)) {
                return null;
            }
        }
        return s;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState s, LivingEntity who, ItemStack stack) {
        BlockPos home = home(pos, s);
        for (int i = 0; i < width * height; i++) {
            BlockPos p = part(home, s, i);
            if (!p.equals(pos)) {
                level.setBlock(p, s.setValue(PART, i), Block.UPDATE_ALL);
            }
        }
        if (!level.isClientSide && level.getBlockEntity(home) instanceof LogicPanelBlockEntity be) {
            be.fromItem(stack);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
        LogicPanelBlockEntity be = board(level, pos);
        if (be != null && player.isCreative() && !be.built()) {
            be.keepItem(false);
        }
        return super.playerWillDestroy(level, pos, s, player);
    }

    /** Any of its blocks going takes the whole panel; it drops once, with its circuit. */
    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!s.is(next.getBlock())) {
            BlockPos home = home(pos, s);
            if (!level.isClientSide && level.getBlockEntity(home) instanceof LogicPanelBlockEntity be) {
                be.drop();
            }
            super.onRemove(s, level, pos, next, moved);
            for (int i = 0; i < width * height; i++) {
                BlockPos p = part(home, s, i);
                if (level.getBlockState(p).is(this)) {
                    level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_ALL);
                }
            }
        } else {
            super.onRemove(s, level, pos, next, moved);
        }
    }

    @Override
    public ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState s) {
        return new ItemStack(this);
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) {
        return s.setValue(FACING, r.rotate(s.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState s, Mirror m) {
        return s; // a mirrored panel would have its blocks in the wrong order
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
        LogicPanelBlockEntity be = board(level, pos);
        if (be == null) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer sp) {
            WiringNet.open(sp, be);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return s.getValue(PART) == 0 ? new LogicPanelBlockEntity(pos, s) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> type) {
        return level.isClientSide ? null
                : createTickerHelper(type, Wiring.PANEL_BE.get(), LogicPanelBlockEntity::tick);
    }
}
