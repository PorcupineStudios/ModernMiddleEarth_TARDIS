package com.porcupinestudios.tardisrb.creature.silurian;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

/** A Silurian's venom, and what it makes of those who outlive it. */
public final class Venom {
    private static final ResourceKey<DamageType> DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, TardisRB.id("silurian_venom"));
    private static final ResourceLocation BLOOD_SPEED = TardisRB.id("silurian_blood_speed");
    private static final ResourceLocation BLOOD_DAMAGE = TardisRB.id("silurian_blood_damage");

    private Venom() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Expired event) -> {
            MobEffectInstance e = event.getEffectInstance();
            if (e != null && e.is(Silurians.VENOM) && event.getEntity() instanceof Player p && !p.level().isClientSide) {
                p.addEffect(new MobEffectInstance(Silurians.BLOOD, MobEffectInstance.INFINITE_DURATION, 0, false, false, true));
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("tardis_rb.silurian.changed"), false);
            }
        });
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Remove event) -> {
            if (event.getEffect().value() instanceof Blood) {
                Blood.clear(event.getEntity());
            }
        });
    }

    /** 0, 1 or 2 by how much of the venom's time is left. */
    static int stage(int left, int whole) {
        return left > whole * 2 / 3 ? 0 : left > whole / 3 ? 1 : 2;
    }

    /** Three stages worked out from the time left; milk doesn't help. */
    static final class Effect extends MobEffect {
        Effect() {
            super(MobEffectCategory.HARMFUL, 0x4E8F3A);
        }

        @Override
        public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance instance) {
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int left, int amplifier) {
            return left % SilurianData.settings().venom().interval() == 0;
        }

        @Override
        public boolean applyEffectTick(LivingEntity body, int amplifier) {
            MobEffectInstance e = body.getEffect(Silurians.VENOM);
            if (e == null || body.level().isClientSide || body instanceof BodyHeat.ColdBlooded) {
                return true;
            }
            SilurianSettings.Venom v = SilurianData.settings().venom();
            int stage = stage(e.getDuration(), v.duration());
            if (stage >= 1) {
                body.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, v.interval() + 10, stage - 1, false, false));
                float by = Math.min(v.damage() * stage, body.getHealth() - v.floor());
                if (by > 0) {
                    body.hurt(new DamageSource(body.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                            .getHolderOrThrow(DAMAGE)), by);
                }
            }
            if (stage == 2 && body.getRandom().nextInt(4) == 0) {
                body.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160, 0, false, false));
            }
            return true;
        }
    }

    /** Silurian blood: the warmth round the player makes them quick and strong, the cold slow. A pod undoes it. */
    static final class Blood extends MobEffect {
        Blood() {
            super(MobEffectCategory.NEUTRAL, 0x7FA34D);
        }

        @Override
        public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance instance) {
        }

        @Override
        public boolean shouldApplyEffectTickThisTick(int left, int amplifier) {
            return true;
        }

        @Override
        public boolean applyEffectTick(LivingEntity body, int amplifier) {
            if (!body.level().isClientSide && body.tickCount % 20 == 0) {
                SilurianSettings.Venom v = SilurianData.settings().venom();
                float t = BodyHeat.ambient(body.level(), body.blockPosition());
                float by = t >= v.bloodHot() ? 0.25F : t <= v.bloodCold() ? -0.25F : 0;
                set(body.getAttribute(Attributes.MOVEMENT_SPEED), BLOOD_SPEED, by);
                set(body.getAttribute(Attributes.ATTACK_DAMAGE), BLOOD_DAMAGE, by);
            }
            return true;
        }

        private static void set(AttributeInstance a, ResourceLocation id, float by) {
            if (a == null) {
                return;
            }
            if (by == 0) {
                a.removeModifier(id);
            } else {
                a.addOrUpdateTransientModifier(new AttributeModifier(id, by, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }

        static void clear(LivingEntity body) {
            set(body.getAttribute(Attributes.MOVEMENT_SPEED), BLOOD_SPEED, 0);
            set(body.getAttribute(Attributes.ATTACK_DAMAGE), BLOOD_DAMAGE, 0);
        }
    }
}
