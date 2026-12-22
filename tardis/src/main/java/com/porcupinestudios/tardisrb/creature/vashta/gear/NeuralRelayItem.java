package com.porcupinestudios.tardisrb.creature.vashta.gear;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Used on a suit with a swarm in it, it lets the swarm talk (SwarmSuit opens the parley). */
public class NeuralRelayItem extends Item {
    public NeuralRelayItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.neural_relay.tip").withStyle(ChatFormatting.GRAY));
    }
}
