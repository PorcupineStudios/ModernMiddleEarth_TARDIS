package com.porcupinestudios.tardisrb.creature.ood.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import com.porcupinestudios.tardisrb.creature.ood.OodContent;
import com.porcupinestudios.tardisrb.creature.ood.OodSong;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

/** Sings at its post: every {@code period} ticks, monsters in {@code radius} forget who they hunt and slow down. */
public record Sing(int radius, int period) implements OodTask {
    static final MapCodec<Sing> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(1, 32).optionalFieldOf("radius", 10).forGetter(Sing::radius),
            Codec.intRange(5, 1200).optionalFieldOf("period", 60).forGetter(Sing::period))
            .apply(i, Sing::new));

    @Override
    public MapCodec<Sing> codec() {
        return CODEC;
    }

    @Override
    public Work start(Ood ood) {
        return new Work() {
            @Override
            public void tick() {
                var level = (net.minecraft.server.level.ServerLevel) ood.level();
                boolean muffled = ood.tickCount % 20 == 0 ? OodSong.damped(level, ood.blockPosition()) : !ood.singing();
                if (ood.tickCount % 20 == 0) {
                    ood.sing(!muffled);
                    ood.homeward();
                }
                if (muffled || ood.tickCount % period != 0) {
                    return;
                }
                for (Mob m : level.getEntitiesOfClass(Mob.class, ood.getBoundingBox().inflate(radius),
                        m -> m instanceof Enemy && !m.getType().is(OodContent.DEAF))) {
                    m.setTarget(null);
                    m.setLastHurtByMob(null);
                    m.getNavigation().stop();
                    m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, period + 20, 1, true, false));
                    m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, period + 20, 0, true, false));
                }
            }

            @Override
            public void stop() {
                ood.sing(false);
            }
        };
    }
}
