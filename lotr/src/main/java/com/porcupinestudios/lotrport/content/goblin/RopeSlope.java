package com.porcupinestudios.lotrport.content.goblin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * How a rope bridge's deck or a rope rail joins its neighbours along its axis (issue #109's sibling #110, Nora: a
 * sagging bridge was a staircase of loose half-block plates with its ropes floating at two heights). Each block sits
 * at a level, twice its y plus one for the top half. A block whose neighbour along its axis is half a block higher on
 * one side becomes a ramp rising that way, so a bridge reads flat, ramp, flat, half a block up, with no gap; its rope
 * rail follows the same steps. {@link #UP} rises toward the axis's positive direction, {@link #DOWN} toward the
 * negative one.
 */
public enum RopeSlope implements StringRepresentable {
    FLAT("flat"),
    UP("up"),
    DOWN("down");

    public static final EnumProperty<RopeSlope> SLOPE = EnumProperty.create("slope", RopeSlope.class);

    private final String name;

    RopeSlope(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    /** The rope bridge or rail at pos, ramped toward a neighbour half a block higher (same block type and axis). */
    static BlockState shaped(BlockState s, BlockGetter level, BlockPos pos) {
        Direction.Axis axis = s.getValue(BlockStateProperties.HORIZONTAL_AXIS);
        int low = level(s, pos);
        Direction pos1 = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
        boolean up = higher(s, level, pos, pos1, low);
        boolean down = higher(s, level, pos, pos1.getOpposite(), low);
        return s.setValue(SLOPE, up == down ? FLAT : up ? UP : DOWN);
    }

    /** Twice y, plus one for the top half: the height of the block's lower edge in half blocks. */
    static int level(BlockState s, BlockPos pos) {
        return 2 * pos.getY() + (s.getValue(BlockStateProperties.HALF) == Half.TOP ? 1 : 0);
    }

    /** Whether the neighbour toward d (at the same y or one up) meets this block's side half a block higher. */
    private static boolean higher(BlockState s, BlockGetter level, BlockPos pos, Direction d, int low) {
        for (BlockPos n : new BlockPos[] {pos.relative(d), pos.relative(d).above()}) {
            BlockState o = level.getBlockState(n);
            if (o.getBlock() == s.getBlock()
                    && o.getValue(BlockStateProperties.HORIZONTAL_AXIS) == s.getValue(BlockStateProperties.HORIZONTAL_AXIS)
                    && edge(o, n, d.getOpposite()) == low + 1) {
                return true;
            }
        }
        return false;
    }

    /** The level of a block's edge on side {@code side}: its low level, one more on the side a ramp rises to. */
    static int edge(BlockState s, BlockPos pos, Direction side) {
        int low = level(s, pos);
        RopeSlope slope = s.getValue(SLOPE);
        if (slope == FLAT) {
            return low;
        }
        boolean towardPositive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return low + ((slope == UP) == towardPositive ? 1 : 0);
    }

    /**
     * Neighbours one down diagonally along either axis look at this block as their raised neighbour, but aren't told
     * when it changes (only face neighbours are): reshape them.
     */
    static void reshapeBelow(LevelAccessor level, BlockPos pos, Block block) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = pos.relative(d).below();
            BlockState o = level.getBlockState(n);
            if (o.getBlock() == block) {
                BlockState shaped = o.getBlock() instanceof GoblinBlocks.RopeRailBlock
                        ? GoblinBlocks.RopeRailBlock.connected(o, level, n) : shaped(o, level, n);
                if (shaped != o) {
                    level.setBlock(n, shaped, Block.UPDATE_ALL);
                }
            }
        }
    }

    /**
     * A box along the block's axis: {@code a0..a1} along it (0 at the axis's negative end, mirrored for a ramp rising
     * toward the negative end), {@code w0..w1} across, {@code y0..y1} up, in pixels.
     */
    static VoxelShape box(Direction.Axis axis, RopeSlope slope, double a0, double a1, double w0, double w1, double y0,
                          double y1) {
        if (slope == DOWN) {
            double t = 16 - a1;
            a1 = 16 - a0;
            a0 = t;
        }
        return axis == Direction.Axis.Z ? Block.box(w0, y0, a0, w1, y1, a1) : Block.box(a0, y0, w0, a1, y1, w1);
    }

    static VoxelShape or(VoxelShape a, VoxelShape b) {
        return Shapes.or(a, b);
    }
}
