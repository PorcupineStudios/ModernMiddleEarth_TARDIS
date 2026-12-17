package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * An under-water plant that pulls in when something swims or wades into it (ribbonfrond in the Purelake; canon: most
 * Rosharan plants pull in when touched). Same {@link RetractingPlantBlock#DRAWN} state, set only in the client's own
 * copy of the world by {@code client/StonegrassMotion}.
 */
public class RetractingWaterPlantBlock extends UnderwaterPlantBlock {
    public static final MapCodec<RetractingWaterPlantBlock> CODEC = simpleCodec(RetractingWaterPlantBlock::new);

    public RetractingWaterPlantBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(RetractingPlantBlock.DRAWN, false));
    }

    @Override
    @SuppressWarnings("unchecked")
    public MapCodec<SeagrassBlock> codec() {
        return (MapCodec<SeagrassBlock>) (MapCodec<?>) CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RetractingPlantBlock.DRAWN);
    }
}
