package com.porcupinestudios.lotrport.halflife;

import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

/**
 * A charge cell: use it on a half-life ore to drain the block's worth into it ({@link HalfLife#drain}). An empty cell
 * binds to the first energy it takes; its energy is the shared API's {@link TimeCharge}, which the TARDIS spends.
 */
public final class ChargeCellItem extends Item {
    public ChargeCellItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (HalfLife.tierOf(ctx.getLevel().getBlockState(ctx.getClickedPos())).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (ctx.getLevel() instanceof ServerLevel level && ctx.getPlayer() instanceof ServerPlayer player) {
            player.displayClientMessage(HalfLife.drain(player, level, ctx.getClickedPos(), ctx.getItemInHand()), true);
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }

    @Override
    public Component getName(ItemStack stack) {
        TimeCharge c = TimeCharge.of(stack);
        Component base = Component.translatableWithFallback(getDescriptionId(), "Charge Cell");
        return c.tier() == 0 || c.energy() <= 0 ? base
                : HalfLife.tier(c.tier()).map(t -> (Component) Component.translatableWithFallback(
                        "item.lotr_port.charge_cell.of", "%s Cell", HalfLife.energyName(t.energy()))).orElse(base);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return TimeCharge.of(stack).capacity() > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        TimeCharge c = TimeCharge.of(stack);
        return c.capacity() <= 0 ? 0 : (int) Math.round(13.0 * c.energy() / c.capacity());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return switch (TimeCharge.of(stack).tier()) {
            case 1 -> 0xD8E4F0;
            case 2 -> 0x6FB7FF;
            case 3 -> 0xFFD25A;
            default -> 0xC07BFF;
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        TimeCharge c = TimeCharge.of(stack);
        if (c.capacity() > 0) {
            tooltip.add(Component.translatableWithFallback("item.lotr_port.charge_cell.held", "%s / %s (tier %s)",
                    c.energy(), c.capacity(), c.tier()).withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatableWithFallback("item.lotr_port.charge_cell.empty",
                    "Empty: use on a half-life ore to drain it").withStyle(ChatFormatting.GRAY));
        }
    }
}
