package com.porcupinestudios.ringbearer.api.variant;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;

/**
 * The goals a variant gives a mob. Goals aren't saved, so they are put in again whenever a marked mob joins a level.
 * Every goal added here implements {@link VariantGoal}, so they can be found and taken out again.
 */
public final class VariantGoals {
    private VariantGoals() {}

    /** Marks goals added by a variant. */
    public interface VariantGoal {}

    public static void install(Mob mob, MobVariant variant) {
        uninstall(mob);
        MobVariant.Behaviour b = variant.behaviour();
        if (b.fearless()) {
            mob.goalSelector.removeAllGoals(g -> g instanceof PanicGoal || g instanceof AvoidEntityGoal
                    || g instanceof TemptGoal || g instanceof BreedGoal || g instanceof FollowParentGoal);
        }
        if (!b.hostile()) {
            return;
        }
        if (mob instanceof PathfinderMob pm && needsAttack(mob)) {
            float damage = b.attackDamage() + b.attackPerHealth() * mob.getMaxHealth();
            mob.goalSelector.addGoal(1, new Attack(pm, damage));
        }
        if (mob instanceof PathfinderMob pm) {
            mob.targetSelector.addGoal(0, new Retaliate(pm));
        }
        mob.targetSelector.addGoal(1, new Hunt(mob));
    }

    public static void uninstall(Mob mob) {
        mob.goalSelector.removeAllGoals(g -> g instanceof VariantGoal);
        mob.targetSelector.removeAllGoals(g -> g instanceof VariantGoal);
    }

    /** True if the mob has no way to fight of its own. */
    private static boolean needsAttack(Mob mob) {
        if (mob.getAttribute(Attributes.ATTACK_DAMAGE) == null) {
            return true;
        }
        if (mob instanceof RangedAttackMob) {
            return false;
        }
        for (var wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof MeleeAttackGoal) {
                return false;
            }
        }
        return true;
    }

    /** Whether a marked mob should hunt {@code target}: anything alive outside its own variant. */
    public static boolean isPrey(LivingEntity hunter, LivingEntity target) {
        if (target == hunter || !target.isAlive() || MobVariants.sameVariant(hunter, target)) {
            return false;
        }
        if (target instanceof Player p) {
            return !p.isCreative() && !p.isSpectator();
        }
        return target.getType().getCategory() != MobCategory.MISC;
    }

    /** Melee for any pathfinding mob; mobs with no attack damage of their own hit for the variant's damage. */
    static final class Attack extends MeleeAttackGoal implements VariantGoal {
        private final float damage;

        Attack(PathfinderMob mob, float damage) {
            super(mob, 1.25, true);
            this.damage = damage;
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (!canPerformAttack(target)) {
                return;
            }
            resetAttackCooldown();
            mob.swing(InteractionHand.MAIN_HAND);
            if (mob.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
                mob.doHurtTarget(target);
            } else {
                target.hurt(mob.damageSources().mobAttack(mob), damage);
            }
        }
    }

    static final class Hunt extends NearestAttackableTargetGoal<LivingEntity> implements VariantGoal {
        Hunt(Mob mob) {
            super(mob, LivingEntity.class, 10, true, false, t -> isPrey(mob, t));
        }
    }

    static final class Retaliate extends HurtByTargetGoal implements VariantGoal {
        Retaliate(PathfinderMob mob) {
            super(mob);
        }

        @Override
        public boolean canUse() {
            LivingEntity by = mob.getLastHurtByMob();
            return by != null && !MobVariants.sameVariant(mob, by) && super.canUse();
        }
    }

    /** For tests: whether the mob has variant goals in. */
    public static boolean installed(Mob mob) {
        return mob.targetSelector.getAvailableGoals().stream().map(w -> (Goal) w.getGoal())
                .anyMatch(g -> g instanceof VariantGoal);
    }
}
