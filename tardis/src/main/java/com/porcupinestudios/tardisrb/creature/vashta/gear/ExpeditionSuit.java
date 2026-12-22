package com.porcupinestudios.tardisrb.creature.vashta.gear;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaContent;
import java.util.List;
import java.util.Map;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.Items;

/**
 * The expedition suit: sealed, white, with a big visor. Little use against swords. Whole, it slows an extra shadow
 * down and the swarm chews through its mesh before it gets to you. A torn piece seals nothing.
 */
public final class ExpeditionSuit {
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private ExpeditionSuit() {}

    public static ArmorMaterial material() {
        return new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 1, ArmorItem.Type.CHESTPLATE, 4, ArmorItem.Type.LEGGINGS,
                3, ArmorItem.Type.BOOTS, 1, ArmorItem.Type.BODY, 4), 9, SoundEvents.ARMOR_EQUIP_LEATHER,
                () -> Ingredient.of(Items.IRON_INGOT),
                List.of(new ArmorMaterial.Layer(TardisRB.id("expedition_suit"))), 0, 0);
    }

    /** Whether someone wears the whole suit. */
    public static boolean sealed(LivingEntity e) {
        return SLOTS.stream().allMatch(s -> e.getItemBySlot(s).getItem() instanceof ArmorItem a
                && a.getMaterial().is(VashtaContent.SUIT_MATERIAL.getId()));
    }

    /** The swarm chews on the suit: the piece with the most left takes it, so the whole suit goes at about once. */
    public static void wear(LivingEntity e, int amount) {
        SLOTS.stream().max(java.util.Comparator.comparingInt(s -> e.getItemBySlot(s).getMaxDamage()
                - e.getItemBySlot(s).getDamageValue())).ifPresent(s -> e.getItemBySlot(s).hurtAndBreak(amount, e, s));
    }
}
