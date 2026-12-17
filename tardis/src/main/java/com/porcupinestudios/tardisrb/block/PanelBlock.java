package com.porcupinestudios.tardisrb.block;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * One block of a picture laid over several blocks (Kayla, 2026-12-09: "maybe they should be multi-block textures"):
 * the Create room's exterior windows ({@code tools/create_room_blocks.py}).
 * {@code FACING} is the side the picture is on, {@code PART} which piece of it, row by row from the top left as you
 * look at it. Placed by the room's structure; by hand a block is the picture's middle piece.
 */
public class PanelBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 24);
    private final int middle;

    /** {@code parts} pieces ({@code width} across, at most 25); a 3 x 3 picture has parts 0..8, the rest unused. */
    public PanelBlock(Properties properties, int width, int parts) {
        super(properties);
        this.middle = Math.min(parts - 1, (parts / width) / 2 * width + width / 2);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, middle));
    }

    /** The picture's middle piece. */
    public int middle() {
        return middle;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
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
