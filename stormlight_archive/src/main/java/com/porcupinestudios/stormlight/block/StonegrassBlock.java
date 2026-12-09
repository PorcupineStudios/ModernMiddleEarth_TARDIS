package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Stonegrass: tinted tufts on rock or crem that pull in near movement. {@link #PULL} is how far a tuft is pulled in:
 * 0 standing (all the world ever stores), 1 pulled right down, 2 and 3 rising again. Only the client sets it, on its
 * own copy of the world ({@code client/StonegrassMotion}): nothing is sent, and the tufts draw as ordinary chunk models,
 * so every renderer and shader pack shows them.
 */
public class StonegrassBlock extends RockPlantBlock {
    public static final MapCodec<StonegrassBlock> CODEC = simpleCodec(StonegrassBlock::new);
    public static final IntegerProperty PULL = IntegerProperty.create("pull", 0, 3);

    public StonegrassBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PULL, 0));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PULL);
    }
}
