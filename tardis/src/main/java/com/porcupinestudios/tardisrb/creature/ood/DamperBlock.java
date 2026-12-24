package com.porcupinestudios.tardisrb.creature.ood;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A telepathic damper: a pylon that cuts the Ood's field off round it while it runs ({@link OodSong#damped}). A redstone
 * signal switches it off, and whatever grief built up under it is felt at once.
 */
public final class DamperBlock extends Block {
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final VoxelShape SHAPE = net.minecraft.world.phys.shapes.Shapes.or(box(2, 0, 2, 14, 4, 14),
            box(5, 4, 5, 11, 24, 11));

    DamperBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWERED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
            boolean moving) {
        boolean off = level.hasNeighborSignal(pos);
        if (!level.isClientSide && off != state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, off), 3);
            level.playSound(null, pos, off ? OodContent.DAMPER_OFF.get() : OodContent.DAMPER_ON.get(), SoundSource.BLOCKS,
                    1, 1);
            if (off) {
                burst((ServerLevel) level, pos);
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(state, level, pos, next, moving);
        if (!next.is(this) && !state.getValue(POWERED) && level instanceof ServerLevel server) {
            burst(server, pos);
        }
    }

    /** What was held down gets out: only seen when there was something to hold. */
    private static void burst(ServerLevel level, BlockPos pos) {
        if (OodSong.pent(level, pos) >= OodData.tuning().field().uneasy()) {
            level.sendParticles(ParticleTypes.SONIC_BOOM, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 1, 0, 0, 0,
                    0);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(POWERED) && random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.3 + random.nextDouble() * 0.4,
                    pos.getY() + 1.1 + random.nextDouble() * 0.5, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.02, 0);
        }
    }
}
