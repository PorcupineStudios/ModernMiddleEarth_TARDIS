package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A plant that lives under water on a rock bed (ribbonfrond in the Purelake): seagrass's rules (water only, a solid
 * top below), but bone meal doesn't turn it into vanilla's tall seagrass.
 */
public class UnderwaterPlantBlock extends SeagrassBlock {
    public static final MapCodec<UnderwaterPlantBlock> CODEC = simpleCodec(UnderwaterPlantBlock::new);

    public UnderwaterPlantBlock(Properties properties) {
        super(properties);
    }

    @Override
    @SuppressWarnings("unchecked")
    public MapCodec<SeagrassBlock> codec() {
        return (MapCodec<SeagrassBlock>) (MapCodec<?>) CODEC;
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return false;
    }
}
