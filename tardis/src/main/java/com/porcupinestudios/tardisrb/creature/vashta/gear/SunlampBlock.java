package com.porcupinestudios.tardisrb.creature.vashta.gear;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * A lamp of artificial daylight, on while it has redstone power. It gives as much light as the sun, and it isn't in
 * the tag of lights the Vashta Nerada can put out: no shadow comes near it while the power holds.
 */
public class SunlampBlock extends Block {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public SunlampBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(LIT, context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block from, BlockPos fromPos,
            boolean moving) {
        boolean powered = level.hasNeighborSignal(pos);
        if (!level.isClientSide && powered != state.getValue(LIT)) {
            level.setBlock(pos, state.setValue(LIT, powered), UPDATE_CLIENTS);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT) && random.nextInt(6) == 0) {
            Direction d = Direction.getRandom(random);
            if (!level.getBlockState(pos.relative(d)).isSolidRender(level, pos.relative(d))) {
                level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.5 + d.getStepX() * 0.6,
                        pos.getY() + 0.5 + d.getStepY() * 0.6, pos.getZ() + 0.5 + d.getStepZ() * 0.6,
                        d.getStepX() * 0.03, d.getStepY() * 0.03, d.getStepZ() * 0.03);
            }
        }
    }
}
