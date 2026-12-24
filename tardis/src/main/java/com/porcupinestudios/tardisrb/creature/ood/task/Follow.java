package com.porcupinestudios.tardisrb.creature.ood.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import net.minecraft.world.entity.player.Player;

/** Walks after whoever asked, stopping {@code near} blocks off. */
public record Follow(double near, double pace) implements OodTask {
    static final MapCodec<Follow> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.DOUBLE.optionalFieldOf("near", 3.0).forGetter(Follow::near),
            Codec.DOUBLE.optionalFieldOf("pace", 1.1).forGetter(Follow::pace))
            .apply(i, Follow::new));

    @Override
    public MapCodec<Follow> codec() {
        return CODEC;
    }

    @Override
    public Work start(Ood ood) {
        return () -> {
            Player boss = ood.boss();
            if (boss == null || boss.isSpectator()) {
                return;
            }
            ood.getLookControl().setLookAt(boss, 10, ood.getMaxHeadXRot());
            if (ood.distanceToSqr(boss) <= near * near) {
                ood.getNavigation().stop();
            } else if (ood.tickCount % 10 == 0) {
                ood.getNavigation().moveTo(boss, pace);
            }
        };
    }
}
