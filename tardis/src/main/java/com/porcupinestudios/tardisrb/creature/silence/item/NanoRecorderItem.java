package com.porcupinestudios.tardisrb.creature.silence.item;

import com.porcupinestudios.tardisrb.creature.silence.Playback;
import com.porcupinestudios.tardisrb.creature.silence.Recordings;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * A recorder worn in the palm. It keeps what its owner said to it during each encounter with a Silent, and blinks
 * red while there is something on it they haven't heard. Playing it tells them what they forgot, and what they were
 * told to do: knowing that frees them of it. A wounded Silent's own words, recorded, go into a transmitter.
 */
public class NanoRecorderItem extends Item {
    public NanoRecorderItem(Properties properties) {
        super(properties);
    }

    public static Recordings of(ItemStack stack) {
        return stack.getOrDefault(Silence.RECORDINGS.get(), Recordings.EMPTY);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            Recordings r = of(stack);
            level.playSound(null, p.blockPosition(), Silence.RECORDER.get(), SoundSource.PLAYERS, 0.6F, 1);
            if (r.entries().isEmpty()) {
                p.displayClientMessage(Component.translatable("item.tardis_rb.nano_recorder.empty"), true);
            } else {
                Playback.play(p, r, p.isShiftKeyDown());
                stack.set(Silence.RECORDINGS.get(), r.heard());
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        // a quiet beep now and then: something is on it
        if (!level.isClientSide && entity instanceof ServerPlayer p && p.tickCount % 600 == 0
                && of(stack).unheard() > 0) {
            p.playNotifySound(Silence.RECORDER.get(), SoundSource.PLAYERS, 0.25F, 1.5F);
        }
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack after, boolean slotChanged) {
        return slotChanged || before.getItem() != after.getItem();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Recordings r = of(stack);
        lines.add(Component.translatable("item.tardis_rb.nano_recorder.tip").withStyle(ChatFormatting.GRAY));
        if (r.unheard() > 0) {
            lines.add(Component.translatable("item.tardis_rb.nano_recorder.unheard", r.unheard())
                    .withStyle(ChatFormatting.RED));
        }
        if (r.hasOrder() && r.unheard() == 0) {
            lines.add(Component.translatable("item.tardis_rb.nano_recorder.order").withStyle(ChatFormatting.GOLD));
        }
    }
}
