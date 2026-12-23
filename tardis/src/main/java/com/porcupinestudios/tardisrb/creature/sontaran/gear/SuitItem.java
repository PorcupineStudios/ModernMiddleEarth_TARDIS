package com.porcupinestudios.tardisrb.creature.sontaran.gear;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A piece of Sontaran armour cut to fit a person. What it does is in {@link Suit}. */
public final class SuitItem extends ArmorItem {
    /** One sheet for all four pieces, worn and in the hand. */
    private static final ResourceLocation TEXTURE = TardisRB.id("textures/item/sontaran_suit.png");

    public SuitItem(Holder<ArmorMaterial> material, Type type, Properties properties) {
        super(material, type, properties);
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot,
            ArmorMaterial.Layer layer, boolean inner) {
        return TEXTURE;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tardis_rb.sontaran.suit.set").withStyle(ChatFormatting.GRAY));
        if (getType() == Type.CHESTPLATE) {
            lines.add(Component.translatable("tardis_rb.sontaran.suit.vent").withStyle(ChatFormatting.GOLD));
        }
    }
}
