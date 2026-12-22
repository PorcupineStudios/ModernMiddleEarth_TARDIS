package com.porcupinestudios.tardisrb.creature.zygon;

import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Zygon body-print technology in a player's hands. Used on a pod, or on somebody stunned, it takes their print; used
 * in the air it puts the form on and off. The same rules hold as for Zygons: a print of somebody in a pod lasts until
 * they are freed or it runs out, one of somebody loose fades in a minute or two. What a player wears this way is
 * remembered on them ({@link ZygonEvents}), so it runs out wherever the receptor is.
 */
public class PrintReceptorItem extends Item {
    public PrintReceptorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        var state = level.getBlockState(context.getClickedPos());
        if (!state.is(Zygons.POD) || context.getPlayer() == null) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            SpecimenPodBlockEntity pod = SpecimenPodBlock.at(level, context.getClickedPos(), state);
            keep(context.getItemInHand(), context.getPlayer(),
                    pod == null ? Optional.empty() : pod.print(server));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Called from the entity-interact event, before the creature's own answer (a villager's trades). */
    static boolean takeFrom(ItemStack stack, Player player, LivingEntity target) {
        if (!target.hasEffect(Zygons.VENOM) && !player.isCreative()) {
            player.displayClientMessage(Component.translatable("zygon.receptor.struggles"), true);
            return false;
        }
        keep(stack, player, BodyPrint.take(target));
        return true;
    }

    private static void keep(ItemStack stack, Player player, Optional<BodyPrint> print) {
        if (print.isEmpty()) {
            player.displayClientMessage(Component.translatable("zygon.receptor.nothing"), true);
            return;
        }
        stack.set(Zygons.PRINT, print.get());
        player.displayClientMessage(Component.translatable(print.get().linked() ? "zygon.receptor.linked"
                : "zygon.receptor.loose", name(print.get())), true);
        player.level().playSound(null, player.blockPosition(), Zygons.POD_SEAL.get(), SoundSource.PLAYERS, 0.7f, 1.4f);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer wearer)) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (ZygonEvents.wearsPrint(wearer)) {
            ZygonEvents.takeOff(wearer);
            return InteractionResultHolder.consume(stack);
        }
        BodyPrint print = stack.get(Zygons.PRINT);
        if (print == null) {
            player.displayClientMessage(Component.translatable("zygon.receptor.none"), true);
        } else if (print.freshness(wearer.server) <= 0) {
            stack.remove(Zygons.PRINT);
            player.displayClientMessage(Component.translatable("zygon.receptor.faded", name(print)), true);
        } else if (Disguises.isDisguised(player)) {
            player.displayClientMessage(Component.translatable("zygon.receptor.other_disguise"), true);
        } else {
            ZygonEvents.putOn(wearer, print);
        }
        return InteractionResultHolder.consume(stack);
    }

    static Component name(BodyPrint print) {
        return print.form().name().orElseGet(() -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .get(print.form().type()).getDescription());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(Zygons.PRINT);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        BodyPrint print = stack.get(Zygons.PRINT);
        lines.add((print == null ? Component.translatable("zygon.receptor.tooltip.empty")
                : Component.translatable("zygon.receptor.tooltip.print", name(print))).withStyle(ChatFormatting.GRAY));
        if (print != null) {
            lines.add(Component.translatable(print.linked() ? "zygon.receptor.tooltip.linked"
                    : "zygon.receptor.tooltip.loose").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
