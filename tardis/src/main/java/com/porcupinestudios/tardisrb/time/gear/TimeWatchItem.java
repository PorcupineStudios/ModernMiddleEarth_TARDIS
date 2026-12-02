package com.porcupinestudios.tardisrb.time.gear;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The Time Watch: a strap-on time machine for one, in the spirit of the Doctor Who vortex manipulator. Used, it opens
 * its face ({@link WatchTravel}): wind it back and jump, or go home. Cheap and nasty next to a TARDIS: dearer in time
 * energy, a rough landing, and it can't pull you out of a past that has started to unravel.
 */
public class TimeWatchItem extends Item {
    public TimeWatchItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            WatchTravel.open(sp, "");
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatableWithFallback("item.tardis_rb.time_watch.tip",
                "Use it to wind back time and jump, alone").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatableWithFallback("item.tardis_rb.time_watch.fuel",
                "Runs on time energy from the cells you carry").withStyle(ChatFormatting.DARK_GRAY));
    }
}
