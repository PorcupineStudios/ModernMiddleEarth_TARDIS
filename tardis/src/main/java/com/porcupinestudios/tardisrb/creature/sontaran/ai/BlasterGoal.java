package com.porcupinestudios.tardisrb.creature.sontaran.ai;

import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.BlasterItem;
import java.util.EnumSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/** Shoots bursts at the target while {@link FormationGoal} does the walking. Only shoots ahead of its body. */
public final class BlasterGoal extends Goal {
    private final Sontaran mob;
    private int wait;
    private int shots;

    public BlasterGoal(Sontaran mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive() && mob.getMainHandItem().getItem() instanceof BlasterItem
                && (mob.order().fights() || mob.ownerId() != null);
    }

    @Override
    public void start() {
        wait = 12 + mob.getRandom().nextInt(12);
        shots = 0;
    }

    @Override
    public void stop() {
        mob.setAiming(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return;
        }
        var rules = SontaranData.settings().blaster();
        mob.getLookControl().setLookAt(target, 30, 30);
        boolean sees = mob.distanceToSqr(target) <= rules.range() * rules.range()
                && mob.getSensing().hasLineOfSight(target);
        mob.setAiming(sees);
        if (--wait > 0 || !sees || !HeavyBodyControl.faces(mob, target, 25)) {
            return;
        }
        BlasterItem.shootAt(mob, target, rules);
        if (++shots >= rules.burst()) {
            shots = 0;
            wait = rules.pause() + mob.getRandom().nextInt(rules.pause() / 2 + 1);
        } else {
            wait = rules.cooldown();
        }
    }
}
