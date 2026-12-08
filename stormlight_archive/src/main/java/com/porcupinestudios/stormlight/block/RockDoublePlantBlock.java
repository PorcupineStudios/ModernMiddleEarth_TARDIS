package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A two-block Rosharan plant (the vinebud): like vanilla's tall plants, but it roots on bare rock or crem, needing
 * only a solid top below it, not soil.
 */
public class RockDoublePlantBlock extends DoublePlantBlock {
    public static final MapCodec<RockDoublePlantBlock> CODEC = simpleCodec(RockDoublePlantBlock::new);

    public RockDoublePlantBlock(Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<? extends DoublePlantBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return state.isFaceSturdy(level, pos, Direction.UP);
    }
}
