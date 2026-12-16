package com.porcupinestudios.stormlight.block;

import com.porcupinestudios.stormlight.weather.PlantSettings;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Remedies and poisons from Roshar's plants (docs/plans/roshar-regions/highlands.md). Knobweed sap (canon: a surgeon's
 * antiseptic, Kaladin's standby against infection) clears poison and gives a little regeneration; blackbane leaf
 * (canon: a deadly poison) poisons and withers whoever eats it. A pinch of firemoss (canon: rubbed between the fingers
 * it smoulders into a vapour that washes pain away and steadies resolve; a narcotic one comes to need more of) gives
 * resistance and strength for a while, with smoke; taken again while still under it, it leaves the user reeling
 * (nausea), our stand-in for its hold. A strip of ridgebark (a cheap stimulant chewed to stay awake) quickens the
 * hands and feet. Fourleaf sap is an antiseptic like knobweed's; winterwort oil (canon: a surgeon's sedative) slows
 * the user and lets them heal. Lengths and strengths: plants.json.
 */
public class HerbItem extends Item {
    public enum Kind { SAP, POISON, MOSS, BARK, SEDATIVE }

    private final Kind kind;

    public HerbItem(Kind kind) {
        super(new Item.Properties().stacksTo(16)
                .food(new FoodProperties.Builder().nutrition(0).saturationModifier(0).alwaysEdible().build()));
        this.kind = kind;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return kind == Kind.SAP ? UseAnim.DRINK : UseAnim.EAT;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide) {
            PlantSettings s = PlantSettings.get();
            if (kind == Kind.SAP) {
                entity.removeEffect(MobEffects.POISON);
                entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, s.sapRegenTicks(), 0));
            } else if (kind == Kind.POISON) {
                entity.addEffect(new MobEffectInstance(MobEffects.POISON, s.blackbaneTicks(), 1));
                entity.addEffect(new MobEffectInstance(MobEffects.WITHER, s.blackbaneTicks(), s.blackbaneWither()));
            } else if (kind == Kind.MOSS) {
                if (entity.hasEffect(MobEffects.DAMAGE_RESISTANCE)) {
                    entity.addEffect(new MobEffectInstance(MobEffects.CONFUSION, s.firemossTicks(), 0));
                }
                entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, s.firemossTicks(), 0));
                entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, s.firemossTicks(), 0));
                if (level instanceof net.minecraft.server.level.ServerLevel sl) {
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, entity.getX(), entity.getEyeY() - 0.2,
                            entity.getZ(), 8, 0.15, 0.1, 0.15, 0.01);
                }
            } else if (kind == Kind.SEDATIVE) {
                entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, s.winterwortTicks(), 1));
                entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, s.winterwortTicks(), 0));
            } else {
                entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, s.ridgebarkTicks(), 0));
                entity.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, s.ridgebarkTicks(), 0));
            }
        }
        return super.finishUsingItem(stack, level, entity);
    }
}
