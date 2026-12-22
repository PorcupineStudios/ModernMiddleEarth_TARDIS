package com.porcupinestudios.tardisrb.creature.ood.task;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.tardisrb.creature.ood.Ood;

/** Stays where it was asked to, and walks back if it was moved. */
public record Wait() implements OodTask {
    static final MapCodec<Wait> CODEC = MapCodec.unit(new Wait());

    @Override
    public MapCodec<Wait> codec() {
        return CODEC;
    }

    @Override
    public Work start(Ood ood) {
        return () -> {
            if (ood.tickCount % 20 == 0 && ood.anchor().distToCenterSqr(ood.position()) > 4) {
                ood.walkTo(ood.anchor(), 1.0);
            }
        };
    }
}
