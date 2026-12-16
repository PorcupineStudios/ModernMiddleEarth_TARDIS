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
 * (canon: a deadly poison) poisons and withers whoever eats it. Lengths and strengths: plants.json.
 */
public class HerbItem extends Item {
    public enum Kind { SAP, POISON }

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
            } else {
                entity.addEffect(new MobEffectInstance(MobEffects.POISON, s.blackbaneTicks(), 1));
                entity.addEffect(new MobEffectInstance(MobEffects.WITHER, s.blackbaneTicks(), s.blackbaneWither()));
            }
        }
        return super.finishUsingItem(stack, level, entity);
    }
}
