package com.porcupinestudios.tardisrb.creature.sontaran.ai;

import com.porcupinestudios.tardisrb.creature.sontaran.Duel;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.BlasterItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

/** Fights hand to hand: always with a baton, and with the butt of the blaster when the enemy is on top of it. */
public final class BatonGoal extends MeleeAttackGoal {
    private static final double CLOSE = 2.6;
    private final Sontaran sontaran;

    public BatonGoal(Sontaran mob) {
        super(mob, 1.15, true);
        this.sontaran = mob;
    }

    private boolean fit(double close) {
        LivingEntity target = sontaran.getTarget();
        if (target == null || !target.isAlive()) {
            return false;
        }
        Duel duel = sontaran.squad() == null ? null : sontaran.squad().duel();
        if (duel != null) {
            return duel.champion() == sontaran;
        }
        if (!sontaran.order().fights() && sontaran.ownerId() == null) {
            return false;
        }
        return !(sontaran.getMainHandItem().getItem() instanceof BlasterItem)
                || sontaran.distanceToSqr(target) < close * close;
    }

    @Override
    public boolean canUse() {
        return fit(CLOSE) && super.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        return fit(CLOSE * 1.6) && super.canContinueToUse();
    }

    @Override
    protected void checkAndPerformAttack(LivingEntity target) {
        if (HeavyBodyControl.faces(sontaran, target, 70)) {
            super.checkAndPerformAttack(target);
        }
    }
}
