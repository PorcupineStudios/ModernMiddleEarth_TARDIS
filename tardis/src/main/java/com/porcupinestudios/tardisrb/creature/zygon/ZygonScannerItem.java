package com.porcupinestudios.tardisrb.creature.zygon;

import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Shows Zygons for what they are to whoever holds it (within {@link #SIGHT} blocks, with a clear view), and used, it
 * sweeps for the nearest print being worn: the faster the click, the closer. Forms made permanent don't show.
 */
public class ZygonScannerItem extends Item {
    static final double SIGHT = 12;
    private static final double SWEEP = 48;

    public ZygonScannerItem(Properties properties) {
        super(properties);
    }

    /** Registered with {@link Disguises#addSeer}: runs on both sides, every frame on the client. */
    static boolean sees(LivingEntity viewer, LivingEntity wearer) {
        return viewer instanceof Player && wearer instanceof Zygon
                && (viewer.getMainHandItem().is(Zygons.SCANNER) || viewer.getOffhandItem().is(Zygons.SCANNER))
                && viewer.distanceToSqr(wearer) < SIGHT * SIGHT;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            LivingEntity nearest = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(SWEEP),
                    e -> e != player && Disguises.isDisguised(e)
                            && (e instanceof Zygon || e instanceof net.minecraft.server.level.ServerPlayer p
                                    && ZygonEvents.wearsPrint(p))).stream()
                    .min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
            if (nearest == null) {
                player.displayClientMessage(Component.translatable("zygon.scanner.clear"), true);
            } else {
                int blocks = (int) player.distanceTo(nearest);
                player.displayClientMessage(Component.translatable(blocks < SIGHT ? "zygon.scanner.here"
                        : "zygon.scanner.near", blocks / 4 * 4), true);
                level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS,
                        0.6f, (float) (2 - 1.4 * blocks / SWEEP));
            }
            player.getCooldowns().addCooldown(this, 40);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("zygon.scanner.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
