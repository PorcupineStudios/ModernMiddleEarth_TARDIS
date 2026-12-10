package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Shalebark, after the book art: thin rounded shelves with fringed rims, like bracket fungus. Like a sea pickle, one
 * block holds 1-4 of them ({@link #SHELVES}): using the item on shalebark of the same kind adds a shelf. It grows
 * mostly on the sides of rock ({@link #FACING} north/south/east/west: the way the shelves point, out of the block they
 * hang on) and, low, on top of it (FACING up). It needs a sturdy face to hang on and drops when that goes.
 */
public class ShalebarkCrustBlock extends Block {
    public static final MapCodec<ShalebarkCrustBlock> CODEC = simpleCodec(ShalebarkCrustBlock::new);
    public static final DirectionProperty FACING = DirectionProperty.create("facing", d -> d != Direction.DOWN);
    public static final IntegerProperty SHELVES = IntegerProperty.create("shelves", 1, 4);
    public static final int MAX = 4;

    private static final Map<Direction, VoxelShape[]> SHAPES = new EnumMap<>(Direction.class);

    static {
        VoxelShape[] up = new VoxelShape[MAX + 1], north = new VoxelShape[MAX + 1], south = new VoxelShape[MAX + 1],
                west = new VoxelShape[MAX + 1], east = new VoxelShape[MAX + 1];
        for (int n = 1; n <= MAX; n++) {
            up[n] = Block.box(1, 0, 1, 15, 1.5 + n, 15);              // low on the ground: a little taller per shelf
            double d = 9 + n / 2.0;                                    // on a wall: a little deeper per shelf
            north[n] = Block.box(0, 1, 16 - d, 16, 14, 16);
            south[n] = Block.box(0, 1, 0, 16, 14, d);
            west[n] = Block.box(16 - d, 1, 0, 16, 14, 16);
            east[n] = Block.box(0, 1, 0, d, 14, 16);
        }
        SHAPES.put(Direction.UP, up);
        SHAPES.put(Direction.NORTH, north);
        SHAPES.put(Direction.SOUTH, south);
        SHAPES.put(Direction.WEST, west);
        SHAPES.put(Direction.EAST, east);
    }

    public ShalebarkCrustBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(SHELVES, 1));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SHELVES);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING))[state.getValue(SHELVES)];
    }

    /** Whether shalebark pointing {@code facing} can hang at {@code pos}: the block behind needs a sturdy face. */
    public static boolean canHang(LevelReader level, BlockPos pos, Direction facing) {
        if (facing == Direction.DOWN) {
            return false;
        }
        BlockPos s = pos.relative(facing.getOpposite());
        return level.getBlockState(s).isFaceSturdy(level, s, facing);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return canHang(level, pos, state.getValue(FACING));
    }

    /** Using the item on shalebark of the same kind adds a shelf, as with sea pickles (sneak to place beside it). */
    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return !context.isSecondaryUseActive() && context.getItemInHand().is(asItem()) && state.getValue(SHELVES) < MAX
                || super.canBeReplaced(state, context);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState here = context.getLevel().getBlockState(context.getClickedPos());
        if (here.is(this)) {
            return here.setValue(SHELVES, Math.min(MAX, here.getValue(SHELVES) + 1));
        }
        // the face clicked first, then the way the player looks (like a torch); never under a ceiling
        Direction clicked = context.getClickedFace();
        if (clicked != Direction.DOWN && canHang(context.getLevel(), context.getClickedPos(), clicked)) {
            return defaultBlockState().setValue(FACING, clicked);
        }
        for (Direction look : context.getNearestLookingDirections()) {
            Direction facing = look.getOpposite();
            if (canHang(context.getLevel(), context.getClickedPos(), facing)) {
                return defaultBlockState().setValue(FACING, facing);
            }
        }
        return null;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return direction == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos)
                ? Blocks.AIR.defaultBlockState() : super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
