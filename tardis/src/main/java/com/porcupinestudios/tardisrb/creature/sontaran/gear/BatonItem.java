package com.porcupinestudios.tardisrb.creature.sontaran.gear;

import com.porcupinestudios.tardisrb.creature.sontaran.Barks;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The swagger stick: an officer's weapon and its way of giving orders. A hit weakens and numbs the hand. A player with
 * Sontarans of their own points at an enemy to send them at it, or sneaks and uses it to have them hold or follow; used
 * on an enemy commander while sneaking it is a challenge ({@code Sontaran.mobInteract}).
 */
public final class BatonItem extends Item {
    public BatonItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        numb(target);
        return true;
    }

    /** Weakens a target, and keeps a player's hand from using what it holds for a moment. */
    public static void numb(LivingEntity target) {
        if (target.level().isClientSide) {
            return;
        }
        var rules = SontaranData.settings().baton();
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, rules.weakenTicks(), 0));
        if (target instanceof Player p && !p.getMainHandItem().isEmpty()) {
            p.stopUsingItem();
            p.getCooldowns().addCooldown(p.getMainHandItem().getItem(), rules.numbTicks());
        }
        target.playSound(Sontarans.BATON_HIT.get(), 0.9f, 1f);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        double range = SontaranData.settings().baton().commandRange();
        List<Sontaran> mine = level.getEntitiesOfClass(Sontaran.class, player.getBoundingBox().inflate(range),
                s -> player.getUUID().equals(s.ownerId()));
        if (mine.isEmpty()) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.isSecondaryUseActive()) {
            boolean stay = mine.stream().anyMatch(s -> !s.staying());
            mine.forEach(s -> s.setStaying(stay));
            Barks.say(mine.getFirst(), stay ? "command.hold" : "command.follow", player.getDisplayName());
        } else {
            Vec3 eye = player.getEyePosition();
            Vec3 reach = player.getLookAngle().scale(range);
            var hit = ProjectileUtil.getEntityHitResult(player, eye, eye.add(reach),
                    player.getBoundingBox().expandTowards(reach).inflate(1),
                    e -> e instanceof LivingEntity l && l.isAlive() && mine.getFirst().canAttack(l), range * range);
            if (hit == null || !(hit.getEntity() instanceof LivingEntity target) || !player.hasLineOfSight(target)) {
                return InteractionResultHolder.pass(stack);
            }
            mine.forEach(s -> s.setTarget(target));
            Barks.say(mine.getFirst(), "command.attack", target.getDisplayName());
        }
        player.getCooldowns().addCooldown(this, 10);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (String line : new String[] {"attack", "hold", "duel"}) {
            lines.add(Component.translatable("tardis_rb.sontaran.baton." + line).withStyle(ChatFormatting.GRAY));
        }
    }
}
