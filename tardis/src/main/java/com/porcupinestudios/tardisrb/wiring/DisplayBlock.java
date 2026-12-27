package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A screen that shows what is wired into it, each value as a number, a bar, a dial or a warning light. It only shows;
 * nothing can be worked from it. Screens in one plane join into the biggest rectangle they make and share what they show;
 * wires go into the bottom row.
 */
public final class DisplayBlock extends BaseEntityBlock {
    public static final MapCodec<DisplayBlock> CODEC = simpleCodec(DisplayBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Whether the same screen goes on that way (left and right as its reader sees them). */
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty LEFT = DeskBlock.LEFT;
    public static final BooleanProperty RIGHT = DeskBlock.RIGHT;
    /** The biggest a joined screen gets, in blocks. */
    public static final int WIDEST = 8;
    public static final int TALLEST = 5;
    /** How far its face is from the block behind it, in pixels. */
    public static final double DEPTH = 3;

    public DisplayBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(UP, false)
                .setValue(DOWN, false).setValue(LEFT, false).setValue(RIGHT, false));
    }

    public int lines() {
        return LogicTuning.get().lines(BuiltInRegistries.BLOCK.getKey(this));
    }

    public static Direction right(BlockState s) {
        return s.getValue(FACING).getCounterClockWise();
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, UP, DOWN, LEFT, RIGHT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        return switch (s.getValue(FACING)) {
            case NORTH -> box(0, 0, 13, 16, 16, 16);
            case SOUTH -> box(0, 0, 0, 16, 16, 3);
            case WEST -> box(13, 0, 0, 16, 16, 16);
            default -> box(0, 0, 0, 3, 16, 16);
        };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    // ------------------------------------------------------------------ joining

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(s, level, pos, old, moved);
        if (!old.is(this) && !level.isClientSide) {
            form(level, pos, s.getValue(FACING));
        }
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(s, level, pos, next, moved);
        if (!s.is(next.getBlock()) && !level.isClientSide) {
            for (Direction d : around(s.getValue(FACING))) {
                form(level, pos.relative(d), s.getValue(FACING));
            }
        }
    }

    private static Direction[] around(Direction facing) {
        return new Direction[] {Direction.UP, Direction.DOWN, facing.getClockWise(), facing.getCounterClockWise()};
    }

    private static boolean screen(BlockGetter level, BlockPos p, Direction facing) {
        BlockState s = level.getBlockState(p);
        return s.getBlock() instanceof DisplayBlock && s.getValue(FACING) == facing;
    }

    /**
     * Cuts every screen that touches this one into rectangles: from the lowest left block, as wide as it goes and then as
     * high as whole rows go, then the same with what is left.
     */
    private static void form(Level level, BlockPos from, Direction facing) {
        if (!screen(level, from, facing)) {
            return;
        }
        Set<BlockPos> all = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        all.add(from.immutable());
        todo.add(from.immutable());
        while (!todo.isEmpty() && all.size() < 256) {
            BlockPos p = todo.poll();
            for (Direction d : around(facing)) {
                BlockPos n = p.relative(d);
                if (level.isLoaded(n) && screen(level, n, facing) && all.add(n)) {
                    todo.add(n);
                }
            }
        }
        Direction right = facing.getCounterClockWise();
        java.util.Comparator<BlockPos> order = java.util.Comparator.<BlockPos>comparingInt(BlockPos::getY)
                .thenComparingInt(p -> p.getX() * right.getStepX() + p.getZ() * right.getStepZ());
        while (!all.isEmpty()) {
            BlockPos o = all.stream().min(order).orElseThrow();
            int w = 1;
            while (w < WIDEST && all.contains(o.relative(right, w))) {
                w++;
            }
            int h = 1;
            while (h < TALLEST && row(all, o.above(h), right, w)) {
                h++;
            }
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    BlockPos p = o.relative(right, x).above(y);
                    all.remove(p);
                    BlockState s = level.getBlockState(p).setValue(LEFT, x > 0).setValue(RIGHT, x < w - 1)
                            .setValue(DOWN, y > 0).setValue(UP, y < h - 1);
                    level.setBlock(p, s, Block.UPDATE_CLIENTS);
                    if (level.getBlockEntity(p) instanceof DisplayBlockEntity be) {
                        be.part(x, y, w, h);
                    }
                }
            }
            DeskBlock.refresh(level, o);
        }
    }

    private static boolean row(Set<BlockPos> all, BlockPos from, Direction right, int w) {
        for (int x = 0; x < w; x++) {
            if (!all.contains(from.relative(right, x))) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ using

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return WireSpoolItem.tool(stack) || stack.getItem() instanceof net.minecraft.world.item.BlockItem b
                && b.getBlock() == this ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** A click on a value opens how it is shown. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof DisplayBlockEntity be)) {
            return InteractionResult.PASS;
        }
        DisplayBlockEntity.Cell c = be.aimed(hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)));
        if (c == null) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer sp && player.mayBuild()) {
            com.porcupinestudios.tardisrb.net.WiringNet.openControl(sp, c.at(), c.shown().line());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void tick(BlockState s, net.minecraft.server.level.ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof DisplayBlockEntity be) {
            be.send();
        }
    }

    @Override
    protected BlockState rotate(BlockState s, Rotation r) {
        return s.setValue(FACING, r.rotate(s.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
        return new DisplayBlockEntity(pos, s);
    }
}
