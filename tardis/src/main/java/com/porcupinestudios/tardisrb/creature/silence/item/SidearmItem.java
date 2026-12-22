package com.porcupinestudios.tardisrb.creature.silence.item;

import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.SilenceTuning;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** The Order's sidearm: a short bolt that hurts little and slows a lot. Copper mends it. */
public class SidearmItem extends Item {
    public SidearmItem(Properties properties) {
        super(properties);
    }

    /** Fires one bolt along {@code aim}. Gives what it hit, or null. */
    public static Entity fire(ServerLevel level, LivingEntity by, Vec3 from, Vec3 aim, float damage) {
        double range = SilenceTuning.get().order().range() + 4;
        Vec3 to = from.add(aim.scale(range));
        Vec3 wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, by))
                .getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, by, from, wall,
                by.getBoundingBox().expandTowards(wall.subtract(from)).inflate(1),
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && !by.isAlliedTo(e), 0.15F);
        Vec3 end = hit == null ? wall : hit.getLocation();
        Vec3 muzzle = from.add(aim.scale(0.7)).add(0, -0.25, 0);
        double length = muzzle.distanceTo(end);
        for (double d = 0; d < length; d += 0.45) {
            Vec3 p = muzzle.lerp(end, d / length);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        level.playSound(null, by.getX(), by.getEyeY(), by.getZ(), Silence.SIDEARM_SHOT.get(),
                by instanceof Player ? SoundSource.PLAYERS : SoundSource.HOSTILE, 0.8F,
                0.95F + level.random.nextFloat() * 0.1F);
        if (hit == null || !(hit.getEntity() instanceof LivingEntity e)) {
            return null;
        }
        var source = by instanceof Player p ? level.damageSources().playerAttack(p)
                : level.damageSources().mobAttack(by);
        if (e.hurt(source, damage)) {
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, false));
        }
        return e;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel sl) {
            SilenceTuning.Order o = SilenceTuning.get().order();
            fire(sl, player, player.getEyePosition(), player.getViewVector(1), o.damage());
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            player.getCooldowns().addCooldown(this, o.cooldown());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return repair.is(net.neoforged.neoforge.common.Tags.Items.INGOTS_COPPER);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.order_sidearm.tip").withStyle(ChatFormatting.GRAY));
    }
}
