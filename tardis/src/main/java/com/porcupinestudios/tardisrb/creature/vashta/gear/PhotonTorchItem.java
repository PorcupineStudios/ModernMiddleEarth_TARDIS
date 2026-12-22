package com.porcupinestudios.tardisrb.creature.vashta.gear;

import com.porcupinestudios.tardisrb.creature.vashta.Prey;
import com.porcupinestudios.tardisrb.creature.vashta.Shadowed;
import com.porcupinestudios.tardisrb.creature.vashta.SwarmSuit;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaContent;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaSwarm;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaTuning;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A beam of hard daylight, for as long as it is held and charged: burns swarms, slows suits, and pointed at your own
 * feet starves the shadow on you faster. Charges in daylight, anywhere in the inventory.
 */
public class PhotonTorchItem extends Item {
    private static final int EVERY = 4;

    public PhotonTorchItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (empty(stack)) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /** An empty torch isn't broken: it stops one point short. */
    private static boolean empty(ItemStack stack) {
        return stack.getDamageValue() >= stack.getMaxDamage() - 1;
    }

    /** How far the beam gets before it meets a wall. */
    public static double length(LivingEntity user, double range) {
        Vec3 eye = user.getEyePosition();
        HitResult hit = user.level().clip(new ClipContext(eye, eye.add(user.getLookAngle().scale(range)),
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, user));
        return hit.getLocation().distanceTo(eye);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        int used = getUseDuration(stack, user) - left;
        if (!(level instanceof ServerLevel server) || used % EVERY != 0) {
            return;
        }
        if (empty(stack)) {
            user.stopUsingItem();
            return;
        }
        if (!user.hasInfiniteMaterials()) {
            stack.setDamageValue(Math.min(stack.getMaxDamage() - 1, stack.getDamageValue() + EVERY / 2));
        }
        if (used % 20 == 0) {
            level.playSound(null, user, VashtaContent.BEAM.get(), SoundSource.PLAYERS, 0.5F, 1);
        }
        VashtaTuning.Gear t = VashtaTuning.get().gear();
        Vec3 eye = user.getEyePosition(), look = user.getLookAngle();
        double reach = length(user, t.torchRange()) + 1.5;
        AABB box = new AABB(eye, eye.add(look.scale(reach))).inflate(3);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != user)) {
            boolean swarm = e instanceof VashtaSwarm;
            if (!swarm && !(e instanceof SwarmSuit)) {
                continue;
            }
            // a swarm is as wide as its shadow: the beam need only touch its edge
            Vec3 to = e.position().add(0, swarm ? 0.1 : 1, 0).subtract(eye);
            double along = to.dot(look);
            double off = to.subtract(look.scale(along)).length();
            double wide = along * Math.sqrt(1 / (t.torchCone() * t.torchCone()) - 1)
                    + (e instanceof VashtaSwarm s ? s.reach() * 0.7 : 0.5);
            if (along < 0 || along > reach || off > wide || !user.hasLineOfSight(e)) {
                continue;
            }
            if (e instanceof VashtaSwarm s) {
                s.lose(t.torchBurn() * EVERY / 20, user instanceof Player p ? level.damageSources().playerAttack(p)
                        : Prey.damage(user));
            } else {
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 2, false, false));
            }
        }
        if (user instanceof ServerPlayer p && look.y < -0.85) {
            Shadowed.shine(p, EVERY * 3);
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!level.isClientSide && stack.isDamaged() && level.isDay()
                && level.getGameTime() % VashtaTuning.get().gear().torchCharge() == 0
                && level.canSeeSky(holder.blockPosition())
                && !(holder instanceof LivingEntity e && e.getUseItem() == stack)) {
            stack.setDamageValue(stack.getDamageValue() - 1);
        }
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack after, boolean slotChanged) {
        return slotChanged || !after.is(before.getItem());
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72_000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFFF2B0;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.photon_torch.tip").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.tardis_rb.photon_torch.charge").withStyle(ChatFormatting.DARK_GRAY));
    }
}
