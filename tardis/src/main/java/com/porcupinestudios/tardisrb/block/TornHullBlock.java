package com.porcupinestudios.tardisrb.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/**
 * Hull torn open round a hole (the dead TARDIS, Kayla 2026-12-09: "custom models will be required for a lot of this,
 * especially the holes"). A plate whose {@code facing} points out of the hole's face (into the room for a wall, down
 * for the dome) and whose sides toward the hole ({@code up}, {@code right}, {@code down}, {@code left}, as you look at
 * it against its facing) are bitten into jagged teeth. Models: {@code tools/wreck_room.py}. Whatever is torn is still
 * solid enough to stand against; the hole itself has an invisible wall behind it ({@code breach_barrier}).
 */
public class TornHullBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty UP = BooleanProperty.create("up");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    public static final BooleanProperty DOWN = BooleanProperty.create("down");
    public static final BooleanProperty LEFT = BooleanProperty.create("left");

    public TornHullBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(UP, false)
                .setValue(RIGHT, false).setValue(DOWN, false).setValue(LEFT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, UP, RIGHT, DOWN, LEFT);
    }
}
