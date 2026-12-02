package com.porcupinestudios.tardisrb.time.gear;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * Chrono-Glasses (ported from 1.7.10's helmet): worn, they open the timeline (K) and show the past round the wearer
 * at a playhead that plays, pauses ({@code \}), rewinds ({@code [}) and fast-forwards ({@code ]}). Taking them off
 * ends the view. Only the wearer sees it ({@link PastView}).
 */
public class ChronoGlassesItem extends ArmorItem {
    public ChronoGlassesItem(Holder<ArmorMaterial> material, Properties properties) {
        super(material, Type.HELMET, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatableWithFallback("item.tardis_rb.chrono_glasses.tip",
                "Wear them, then press K for the timeline").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatableWithFallback("item.tardis_rb.chrono_glasses.keys",
                "[ rewind   \\ pause   ] fast-forward").withStyle(ChatFormatting.DARK_GRAY));
    }
}
