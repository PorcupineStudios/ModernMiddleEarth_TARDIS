package com.porcupinestudios.lotrport.palantir;

import com.porcupinestudios.ringbearer.api.scry.Scrying;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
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
 * A seeing-stone. Use it to gaze: pick a place, a player or another stone, and the stone shows it (see the API's {@link Scrying}).
 * Used while another stone is turned on you, it resists: a battle of wills. A crafted stone is unbound until first
 * used; then it is a stone of its own, named by its anvil name or after its maker.
 */
public class PalantirItem extends Item {
    public PalantirItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            Scrying.use(sp, PalantirArt.INSTANCE, () -> {
                Palantiri.bind(sp, stack); // a crafted stone becomes a stone of its own
                return Optional.of(PalantirArt.focusOf(stack));
            });
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public Component getName(ItemStack stack) {
        Component named = stack.get(DataComponents.ITEM_NAME);
        return named != null ? named : Component.translatableWithFallback("item.lotr_port.palantir", "Palantír");
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(Palantiri.STONE.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(stack.has(Palantiri.STONE.get())
                ? Component.translatableWithFallback("item.lotr_port.palantir.awake",
                        "Use it to gaze; use it again when another stone looks on you to resist")
                        .withStyle(ChatFormatting.GRAY)
                : Component.translatableWithFallback("item.lotr_port.palantir.unbound",
                        "Unbound: it becomes a stone of your own when first used").withStyle(ChatFormatting.DARK_GRAY));
    }
}
