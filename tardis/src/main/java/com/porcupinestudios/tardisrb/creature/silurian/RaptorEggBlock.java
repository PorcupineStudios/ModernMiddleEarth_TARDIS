package com.porcupinestudios.tardisrb.creature.silurian;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A raptor's egg. It only grows while it is warm, and the hatchling takes the nearest player near it for its own. */
public final class RaptorEggBlock extends Block {
    public static final IntegerProperty HATCH = BlockStateProperties.HATCH;
    private static final VoxelShape SHAPE = box(4, 0, 4, 12, 11, 12);
    /** Degrees C it needs. */
    static final float WARM = 26;

    public RaptorEggBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(HATCH, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HATCH);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (BodyHeat.ambient(level, pos) >= WARM) {
            grow(state, level, pos);
        }
    }

    /** One step nearer hatching. */
    static void grow(BlockState state, ServerLevel level, BlockPos pos) {
        int hatch = state.getValue(HATCH);
        level.playSound(null, pos, SoundEvents.SNIFFER_EGG_CRACK, SoundSource.BLOCKS, 0.8F, 0.8F);
        if (hatch < 2) {
            level.setBlock(pos, state.setValue(HATCH, hatch + 1), 2);
            return;
        }
        ShelterRaptor raptor = Silurians.RAPTOR.get().create(level);
        if (raptor == null) {
            return;
        }
        level.destroyBlock(pos, false);
        raptor.setBaby(true);
        raptor.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        raptor.heat().set(SilurianData.settings().heat().full());
        Player near = level.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 10, false);
        if (near != null) {
            raptor.tame(near);
            near.displayClientMessage(Component.translatable("tardis_rb.silurian.hatched"), true);
        }
        raptor.setPersistenceRequired();
        level.addFreshEntity(raptor);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(HATCH) > 0 && random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 0.8,
                    pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.01, 0);
        }
    }
}
