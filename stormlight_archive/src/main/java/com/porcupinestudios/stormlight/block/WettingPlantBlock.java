package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * A tan plant that greens when wet (snarlbrush; docs/plans/roshar-regions/alethkar.md; canon, TWoK: dry it is tan,
 * and water turns it green at once before it fades back). On random ticks, under open sky where the weather model
 * says it is raining (a highstorm's rain included), it turns {@link #WET}; tan again once the rain has gone. Random
 * ticks green a thicket bit by bit as the rain sets in and fade it the same way after.
 */
public class WettingPlantBlock extends RockPlantBlock {
    public static final MapCodec<WettingPlantBlock> CODEC = simpleCodec(WettingPlantBlock::new);
    public static final BooleanProperty WET = BooleanProperty.create("wet");

    public WettingPlantBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WET, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WET);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean wet = level.canSeeSky(pos) && (Weathers.simulated(level) ? Weathers.rainingAt(level, pos.getX(), pos.getZ())
                : level.isRainingAt(pos.above()));
        if (wet != state.getValue(WET)) {
            level.setBlock(pos, state.setValue(WET, wet), Block.UPDATE_CLIENTS);
        }
    }
}
