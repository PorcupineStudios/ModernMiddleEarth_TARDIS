package com.porcupinestudios.tardisrb.creature.angel;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A mirror silvered with quantum dust. Held up to an angel that is looking your way, it shows the angel an angel: it
 * is stone though you blink. The silver goes with every second it is held.
 */
public class AngelMirrorItem extends Item {

    public AngelMirrorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72_000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        if (!level.isClientSide && left % AngelTuning.get().gear().mirrorWear() == 0) {
            stack.hurtAndBreak(1, user, LivingEntity.getSlotForHand(user.getUsedItemHand()));
        }
    }

    /** Whether a player holds a mirror up to an angel, and it sees itself in it. */
    static boolean holds(ServerPlayer p, WeepingAngel a) {
        if (!p.isUsingItem() || !(p.getUseItem().getItem() instanceof AngelMirrorItem)
                || p.distanceTo(a) > AngelTuning.get().gear().mirror()) {
            return false;
        }
        Vec3 d = a.getEyePosition().subtract(p.getEyePosition());
        Vec3 to = d.normalize();
        return to.dot(p.getViewVector(1)) > 0.8 && to.dot(Vec3.directionFromRotation(0, a.getYRot())) < 0
                && AngelSight.clear(a, a.getEyePosition(), p.getEyePosition());
    }
}
