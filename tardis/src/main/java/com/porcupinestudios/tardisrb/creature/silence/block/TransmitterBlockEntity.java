package com.porcupinestudios.tardisrb.creature.silence.block;

import com.porcupinestudios.tardisrb.creature.silence.Broadcasts;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Tells {@link Broadcasts} whether this transmitter is on the air, and plays the words now and then. */
public class TransmitterBlockEntity extends BlockEntity {
    private int ticks;

    public TransmitterBlockEntity(BlockPos pos, BlockState state) {
        super(Silence.TRANSMITTER_BE.get(), pos, state);
    }

    void tick() {
        boolean on = getBlockState().getValue(TransmitterBlock.LIT);
        if (level != null && ticks++ % 10 == 0) {
            Broadcasts.set(level, worldPosition, on);
        }
        if (on && level != null && ticks % 300 == 5) {
            level.playSound(null, worldPosition, Silence.BROADCAST.get(), SoundSource.RECORDS, 1.5F, 1);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide) {
            Broadcasts.set(level, worldPosition, false);
        }
        super.setRemoved();
    }
}
