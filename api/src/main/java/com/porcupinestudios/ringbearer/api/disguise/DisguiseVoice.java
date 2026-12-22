package com.porcupinestudios.ringbearer.api.disguise;

import com.porcupinestudios.ringbearer.api.mixin.LivingVoiceInvoker;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** The name and sounds of a disguised creature: what the mixins ask. */
public final class DisguiseVoice {
    /** Every mob, through {@code MobVoiceMixin}: its idle sound. */
    public interface Ambient {
        SoundEvent ringbearer$ambientSound();
    }

    /** Client: whether the player at this screen sees this wearer as it is ({@link Disguises#seesThrough}). */
    public static java.util.function.Predicate<LivingEntity> unmasked = w -> false;

    private DisguiseVoice() {}

    @Nullable
    public static SoundEvent ambient(LivingEntity self, Supplier<SoundEvent> own) {
        if (!Disguises.isDisguised(self)) {
            return own.get();
        }
        return Puppets.of(self) instanceof Ambient a ? a.ringbearer$ambientSound() : null;
    }

    @Nullable
    public static SoundEvent hurt(LivingEntity self, DamageSource source, Supplier<SoundEvent> own) {
        if (!Disguises.isDisguised(self)) {
            return own.get();
        }
        LivingEntity puppet = Puppets.of(self);
        return puppet == null ? SoundEvents.PLAYER_HURT : ((LivingVoiceInvoker) puppet).ringbearer$hurtSound(source);
    }

    @Nullable
    public static SoundEvent death(LivingEntity self, Supplier<SoundEvent> own) {
        if (!Disguises.isDisguised(self)) {
            return own.get();
        }
        LivingEntity puppet = Puppets.of(self);
        return puppet == null ? SoundEvents.PLAYER_DEATH : ((LivingVoiceInvoker) puppet).ringbearer$deathSound();
    }

    /** Who makes the step: the puppet, put where the wearer is, or the creature itself. */
    public static Entity stepper(Entity self) {
        if (self.level().isClientSide || !(self instanceof LivingEntity wearer) || !Disguises.isDisguised(wearer)) {
            return self;
        }
        LivingEntity puppet = Puppets.of(wearer);
        if (puppet == null) {
            return self;
        }
        Puppets.place(puppet, wearer);
        return puppet;
    }

    public static Component name(Entity self, Component original) {
        if (!self.level().isClientSide || !(self instanceof LivingEntity wearer)) {
            return original;
        }
        Disguise d = Disguises.get(wearer);
        if (d.isNone() || unmasked.test(wearer)) {
            return original;
        }
        return Disguises.shownName(wearer);
    }
}
