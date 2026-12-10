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
 * hang on) and, low, on top of it (FACING up). It needs a sturdy face to hang on and drops when that goes. Wall shelves
 * join the same shalebark hung the same way beside them into long shelves, counting the sea-pickle shelves: each
 * shelf has a fixed height (the first at mid-height, then above, below, top), and a shelf runs on into the next block
 * only if that block has a shelf at its height. {@link #LEFT} and {@link #RIGHT} hold how many shelves the neighbour
 * clockwise and anticlockwise of the facing has (0: none to join), so the models turn with the facing.
 */
public class ShalebarkCrustBlock extends Block {
    public static final MapCodec<ShalebarkCrustBlock> CODEC = simpleCodec(ShalebarkCrustBlock::new);
    public static final DirectionProperty FACING = DirectionProperty.create("facing", d -> d != Direction.DOWN);
    public static final IntegerProperty SHELVES = IntegerProperty.create("shelves", 1, 4);
    public static final IntegerProperty LEFT = IntegerProperty.create("left", 0, 4);
    public static final IntegerProperty RIGHT = IntegerProperty.create("right", 0, 4);
    /**
     * How far the shelves bulge out (3) or dip in (0) across this block, from smooth noise along the wall. Shelves meet
     * their neighbours at a fixed depth at the block edges, so a joined run stays unbroken while its edge swells and
     * narrows. (One value per block, not one per edge: per-edge reach multiplied the block states past what model
     * loading could hold.)
     */
    public static final IntegerProperty REACH = IntegerProperty.create("reach", 0, 3);
    public static final int MAX = 4;
    /** Blocks between the reach noise's lattice points along a wall. */
    static final double REACH_SCALE = 3.0;
    /** Blocks between the reach noise's lattice points up a wall. */
    static final double REACH_SCALE_Y = 2.0;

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
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(SHELVES, 1)
                .setValue(LEFT, 0).setValue(RIGHT, 0)
                .setValue(REACH, 1));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SHELVES, LEFT, RIGHT, REACH);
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
        BlockState placed = hangFor(context);
        return placed == null ? null : connected(context.getLevel(), context.getClickedPos(), placed);
    }

    @Nullable
    private BlockState hangFor(BlockPlaceContext context) {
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

    /** The sides a wall shelf joins along: left is clockwise of its facing, right anticlockwise. */
    public static Direction left(Direction facing) {
        return facing.getClockWise();
    }

    public static Direction right(Direction facing) {
        return facing.getCounterClockWise();
    }

    /** {@code state} with its joins set from the blocks beside it: the same shalebark, hung the same way. */
    public static BlockState connected(BlockGetter level, BlockPos pos, BlockState state) {
        Direction f = state.getValue(FACING);
        if (f == Direction.UP) {
            return state.setValue(LEFT, 0).setValue(RIGHT, 0).setValue(REACH, 1);
        }
        return state.setValue(LEFT, joins(state, level.getBlockState(pos.relative(left(f)))))
                .setValue(RIGHT, joins(state, level.getBlockState(pos.relative(right(f)))))
                .setValue(REACH, reach(pos, f));
    }

    /**
     * The reach (0-3) of shelves at {@code pos} pointing {@code facing}: smooth 2D value noise over the wall (along it
     * and up it), seeded by the wall's own plane (its depth coordinate and facing), so it drifts gently from block to
     * block both ways. Within a block each shelf takes it differently (the models), so stacked shelves differ too.
     */
    public static int reach(BlockPos pos, Direction facing) {
        Direction.Axis along = facing.getClockWise().getAxis();
        double t = (pos.get(along) + 0.5) / REACH_SCALE, u = (pos.getY() + 0.5) / REACH_SCALE_Y;
        long seed = it.unimi.dsi.fastutil.HashCommon.mix(pos.get(facing.getAxis()) * 31L + facing.ordinal() * 1_000_003L);
        long ct = (long) Math.floor(t), cu = (long) Math.floor(u);
        double st = smooth(t - ct), su = smooth(u - cu);
        double lo = lattice(seed, ct, cu) * (1 - st) + lattice(seed, ct + 1, cu) * st;
        double hi = lattice(seed, ct, cu + 1) * (1 - st) + lattice(seed, ct + 1, cu + 1) * st;
        return Math.min(3, (int) ((lo * (1 - su) + hi * su) * 4));
    }

    private static double smooth(double f) {
        return f * f * (3 - 2 * f);
    }

    private static double lattice(long seed, long cell, long row) {
        return lattice(seed ^ (row * 0xC2B2AE3D27D4EB4FL), cell);
    }

    private static double lattice(long seed, long cell) {
        return (it.unimi.dsi.fastutil.HashCommon.murmurHash3(seed ^ (cell * 0x9E3779B97F4A7C15L)) >>> 11) / (double) (1L << 53);
    }

    /** How many shelves {@code other} offers to join: its shelf count if it's the same shalebark hung the same way. */
    private static int joins(BlockState state, BlockState other) {
        return other.is(state.getBlock()) && other.getValue(FACING) == state.getValue(FACING) ? other.getValue(SHELVES) : 0;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        if (direction == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return direction.getAxis().isHorizontal() ? connected(level, pos, state)
                : super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState turned = state.rotate(mirror.getRotation(state.getValue(FACING)));
        return mirror == Mirror.NONE ? turned
                : turned.setValue(LEFT, state.getValue(RIGHT)).setValue(RIGHT, state.getValue(LEFT));
    }
}
