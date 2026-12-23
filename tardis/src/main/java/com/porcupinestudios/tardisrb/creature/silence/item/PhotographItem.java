package com.porcupinestudios.tardisrb.creature.silence.item;

import com.porcupinestudios.tardisrb.creature.silence.Silence;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A photograph of a Silent, out of a trap camera. In either hand, where you keep looking at it, you know what you are
 * seeing: you don't forget, lose no time, and take no suggestion. Put it away and you forget again. The price is the
 * hand; and each time their lightning strikes you it singes the picture.
 */
public class PhotographItem extends Item {
    public PhotographItem(Properties properties) {
        super(properties);
    }

    /** The photograph in a player's hands, or an empty stack. */
    public static ItemStack held(Player p) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (p.getItemInHand(hand).getItem() instanceof PhotographItem) {
                return p.getItemInHand(hand);
            }
        }
        return ItemStack.EMPTY;
    }

    /** Lightning went through whoever holds one. */
    public static void singe(ServerPlayer p) {
        ItemStack s = held(p);
        if (!s.isEmpty()) {
            s.hurtAndBreak(1, p.serverLevel(), p, i -> p.displayClientMessage(
                    Component.translatable("item.tardis_rb.silent_photograph.burnt"), true));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Long taken = stack.get(Silence.TAKEN.get());
        if (taken != null) {
            lines.add(Component.translatable("item.tardis_rb.silent_photograph.day", taken / 24_000 + 1)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.add(Component.translatable("item.tardis_rb.silent_photograph.tip").withStyle(ChatFormatting.GRAY));
    }
}
