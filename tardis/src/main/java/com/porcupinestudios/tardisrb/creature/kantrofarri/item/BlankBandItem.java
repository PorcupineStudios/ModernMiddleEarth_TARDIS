package com.porcupinestudios.tardisrb.creature.kantrofarri.item;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A headband with a telepathic gland behind the brow: most of what its wearer thinks doesn't get out. */
public class BlankBandItem extends ArmorItem {
    public BlankBandItem(Holder<ArmorMaterial> material, Properties properties) {
        super(material, Type.HELMET, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.blank_band.desc").withStyle(
                net.minecraft.ChatFormatting.GRAY));
    }
}
