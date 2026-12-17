package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * A Rosharan plant that pulls in when something comes near (canon: fingermoss pulls in when the rock near it is
 * tapped, frillblooms snap shut, knobweed draws its fronds into the stem). {@link #DRAWN} is set only in the client's
 * own copy of the world ({@code client/StonegrassMotion}), like stonegrass's pull: nothing is sent, and the plant draws
 * as an ordinary chunk model in both states, so shader packs see a normal plant.
 */
public class RetractingPlantBlock extends RockPlantBlock {
    public static final MapCodec<RetractingPlantBlock> CODEC = simpleCodec(RetractingPlantBlock::new);
    public static final BooleanProperty DRAWN = BooleanProperty.create("drawn");

    public RetractingPlantBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(DRAWN, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DRAWN);
    }
}
