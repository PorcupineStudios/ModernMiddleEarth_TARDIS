package com.porcupinestudios.tardisrb.creature.zygon;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/** A bottle of Skarasen milk: filling, and it clears a Zygon's venom and the poison that follows it. */
public class LacticFluidItem extends Item {
    public LacticFluidItem(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity drinker) {
        if (!level.isClientSide) {
            drinker.removeEffect(Zygons.VENOM);
            drinker.removeEffect(MobEffects.POISON);
        }
        return super.finishUsingItem(stack, level, drinker);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }
}
