package com.porcupinestudios.tardisrb.creature.ood;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Part of the Ood Brain, the third mind that joins every Ood to every other. Laying a hand on it begins a communion that
 * needs no friend and no other singer, for anyone the Ood don't fear; breaking it is the worst thing one can do to them.
 */
public final class OodBrainBlock extends Block {
    OodBrainBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level instanceof ServerLevel server && player instanceof ServerPlayer p) {
            if (OodSong.standing(server, p) == Standing.FEARED && !p.isCreative()) {
                p.displayClientMessage(Component.translatable("ood.tardis_rb.brain.feared"), true);
            } else {
                BlockPos ground = middle(server, pos);
                p.displayClientMessage(Communion.begin(server, ground, p.getUUID()).orElse(
                        Component.translatable("ood.tardis_rb.brain.begins")), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The middle of the whole brain, at the height of the floor beside it: where the singers stand round. */
    static BlockPos middle(ServerLevel level, BlockPos touched) {
        var parts = level.getPoiManager().findAll(h -> h.is(OodContent.BRAIN_POI.getKey()), p -> true, touched, 10,
                net.minecraft.world.entity.ai.village.poi.PoiManager.Occupancy.ANY).toList();
        long x = 0, z = 0;
        for (BlockPos p : parts) {
            x += p.getX();
            z += p.getZ();
        }
        return parts.isEmpty() ? touched : new BlockPos((int) Math.round((double) x / parts.size()), touched.getY(),
                (int) Math.round((double) z / parts.size()));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(20) == 0 && level.getBlockState(pos.above()).isAir()) {
            level.addParticle(ParticleTypes.END_ROD, pos.getX() + random.nextDouble(), pos.getY() + 1.05,
                    pos.getZ() + random.nextDouble(), 0, 0.02, 0);
        }
    }
}
