package com.porcupinestudios.tardisrb.wiring;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/** A control to fit on a console: click the square it should go on. */
public final class ControlItem extends Item {
    private final Control control;

    public ControlItem(Properties p, Control control) {
        super(p);
        this.control = control;
    }

    public Control control() {
        return control;
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Player player = c.getPlayer();
        if (player == null || !player.mayBuild()
                || !(c.getLevel().getBlockEntity(c.getClickedPos()) instanceof DeskBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (!c.getLevel().isClientSide) {
            double[] at = DeskBlock.square(be.getBlockState(), c.getClickLocation()
                    .subtract(Vec3.atLowerCornerOf(c.getClickedPos())));
            Component problem = be.fit(control, at[0], at[1]);
            if (problem == null) {
                c.getItemInHand().consume(1, player);
                WireSpoolItem.sound(c.getLevel(), player, 1.3F);
                be.fullness(player);
            } else {
                WireSpoolItem.say(player, problem.copy().withStyle(ChatFormatting.RED));
                WireSpoolItem.sound(c.getLevel(), player, 0.5F);
            }
        }
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext c, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tardis_rb.fitting." + control.getSerializedName())
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tardis_rb.control.size", control.w, control.h).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tardis_rb.control.tip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
