package com.porcupinestudios.tardisrb.engine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import com.mojang.serialization.MapCodec;

/**
 * One of the engine's ports (Kayla, 2026-12-09: "every input/output should have a 'port' that is connected to the
 * furnace but not actually part of the furnace so the transport-lines aren't crowded"): a block of its own on the
 * lower deck, joined to the engine by a run under the floor, where lines connect. {@code FACING} is its front, the
 * side lines come to. What each kind takes or gives: {@link Kind}; plan: docs/plans/engine-room-and-rooms.md.
 */
public class EnginePortBlock extends HorizontalDirectionalBlock implements EnginePort {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private final Kind kind;

    /** What a port takes or gives (the drive ports are Create blocks: {@link DrivePortBlock}). */
    public enum Kind {
        /** Furnace fuel in (items). */
        FUEL,
        /** Water in. */
        WATER,
        /** Steam out. */
        STEAM,
        /** Rotation (SU) in, from Create shafts. */
        DRIVE_IN,
        /** Rotation (SU) out, to Create shafts. */
        DRIVE_OUT
    }

    public EnginePortBlock(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    public Kind kind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(p -> new EnginePortBlock(p, kind));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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
