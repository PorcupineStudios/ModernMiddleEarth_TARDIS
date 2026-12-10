package com.porcupinestudios.tardisrb.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * The Create room's catwalk (Kayla, 2026-12-09: "make this catwalk be a multi-block texture and have the outermost
 * edges (horizontally) have a encasing border"): a grate plate whose pattern runs on across blocks, 2 x 2 blocks to a
 * repeat ({@code PART}, from the block's x and z), with a raised frame along each side that doesn't meet more
 * catwalk ({@code north}, {@code east}, {@code south}, {@code west}). Art: {@code tools/create_room_blocks.py}.
 */
public class CatwalkBlock extends TransparentBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 3);
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;

    public CatwalkBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, 0).setValue(NORTH, false).setValue(EAST, false)
                .setValue(SOUTH, false).setValue(WEST, false));
    }

    /** Which piece of the 2 x 2 pattern a catwalk at {@code pos} shows. */
    public static int part(BlockPos pos) {
        return (pos.getX() & 1) + 2 * (pos.getZ() & 1);
    }

    public static BooleanProperty side(Direction d) {
        return switch (d) {
            case NORTH -> NORTH;
            case EAST -> EAST;
            case SOUTH -> SOUTH;
            default -> WEST;
        };
    }

    private BlockState framed(BlockState state, BlockGetter level, BlockPos pos) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            state = state.setValue(side(d), !level.getBlockState(pos.relative(d)).is(this));
        }
        return state;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, NORTH, EAST, SOUTH, WEST);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return framed(defaultBlockState().setValue(PART, part(context.getClickedPos())), context.getLevel(),
                context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction d, BlockState neighbour, LevelAccessor level,
            BlockPos pos, BlockPos neighbourPos) {
        if (d.getAxis().isHorizontal()) {
            return state.setValue(side(d), !neighbour.is(this));
        }
        return state;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        BlockState out = state;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            out = out.setValue(side(rotation.rotate(d)), state.getValue(side(d)));
        }
        return out;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState out = state;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            out = out.setValue(side(mirror.mirror(d)), state.getValue(side(d)));
        }
        return out;
    }
}
