package com.porcupinestudios.tardisrb.creature.zygon;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Fixes the trilanic signal to whoever it is used on, and the nearest Skarasen comes for them. Used on the Skarasen
 * itself, it swallows the thing, forgets whom it was after and goes home.
 */
public class TrilanicActivatorItem extends Item {
    public TrilanicActivatorItem(Properties properties) {
        super(properties);
    }

    /** Marks {@code target}. False when they already carry a signal. */
    static boolean signal(LivingEntity target, LivingEntity by) {
        if (target.hasEffect(Zygons.SIGNALLED)) {
            return false;
        }
        target.addEffect(new MobEffectInstance(Zygons.SIGNALLED, ZygonRules.get().skarasen().signalTicks()), by);
        target.level().playSound(null, target.blockPosition(), Zygons.SIGNAL.get(), SoundSource.HOSTILE, 1, 1);
        return true;
    }

    /** Called from the entity-interact event, before the creature's own answer. */
    static boolean useOnCreature(ItemStack stack, Player player, EquipmentSlot slot, LivingEntity target) {
        if (target instanceof Skarasen beast) {
            beast.calm();
        } else if (!signal(target, player)) {
            return false;
        }
        stack.hurtAndBreak(1, player, slot);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("zygon.activator.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
