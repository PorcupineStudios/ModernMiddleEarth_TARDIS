package com.porcupinestudios.tardisrb.creature.kantrofarri.item;

import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.DreamEvents;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The Dreamer's Manual: opens at the page numbered by the slot it is held in and reads out the first word. Awake the
 * word on a page is always the same, whoever holds the book. Asleep it never is.
 */
public class ManualItem extends Item {
    /** Words in the language file, {@code tardis_rb.manual.word.0} on. */
    private static final int WORDS = 48;

    public ManualItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack book = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            int page = 10 + 37 * (hand == InteractionHand.OFF_HAND ? 9 : p.getInventory().selected);
            int word = Math.floorMod(DreamEvents.page(p, page * 31 + 7), WORDS);
            p.displayClientMessage(Component.translatable("tardis_rb.manual.reads", page,
                    Component.translatable("tardis_rb.manual.word." + word)), true);
            p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, net.minecraft.sounds.SoundSource.PLAYERS, 1, 1);
            p.getCooldowns().addCooldown(this, 15);
        }
        return InteractionResultHolder.sidedSuccess(book, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 4; i++) {
            lines.add(Component.translatable("item.tardis_rb.dreamers_manual.desc" + i, Component.keybind("key.sneak"),
                    Component.keybind("key.use")).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
