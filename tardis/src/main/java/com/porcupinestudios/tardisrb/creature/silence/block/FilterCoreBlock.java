package com.porcupinestudios.tardisrb.creature.silence.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.tardisrb.creature.silence.Nests;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The perception filter at the heart of a nest. It keeps the nest full of sleepers and draws the Silence's attention
 * to everyone in its reach. Break it and both end, once you have dealt with those it was hiding.
 */
public class FilterCoreBlock extends BaseEntityBlock {
    public static final MapCodec<FilterCoreBlock> CODEC = simpleCodec(FilterCoreBlock::new);
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 16, 14);

    public FilterCoreBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<FilterCoreBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FilterCoreBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, Silence.FILTER_CORE_BE.get(),
                (l, p, s, be) -> be.tick());
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState to, boolean moved) {
        if (!state.is(to.getBlock()) && level instanceof ServerLevel sl) {
            Nests.broken(sl, pos);
        }
        super.onRemove(state, level, pos, to, moved);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.2 + random.nextDouble() * 0.6,
                    pos.getY() + 0.4 + random.nextDouble() * 0.5, pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0,
                    0.05, 0);
        }
    }
}
