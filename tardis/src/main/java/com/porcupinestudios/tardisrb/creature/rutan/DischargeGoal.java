package com.porcupinestudios.tardisrb.creature.rutan;

import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/** Stops, glows brighter and brighter, and lets go. Out of its sight or reach before that, and the charge is lost. */
final class DischargeGoal extends Goal {
    private final Rutan rutan;
    private int charge;
    private long ready;

    DischargeGoal(Rutan rutan) {
        this.rutan = rutan;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return rutan.level().getGameTime() >= ready && inReach();
    }

    private boolean inReach() {
        LivingEntity t = rutan.getTarget();
        double range = RutanSettings.get().shock().range();
        return t != null && t.isAlive() && rutan.distanceToSqr(t) < range * range && rutan.getSensing().hasLineOfSight(t);
    }

    @Override
    public boolean canContinueToUse() {
        return charge > 0 && inReach();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        charge = Math.max(1, RutanSettings.get().shock().charge());
        rutan.getNavigation().stop();
        rutan.setCharging(true);
    }

    @Override
    public void tick() {
        LivingEntity target = rutan.getTarget();
        if (target == null) {
            return;
        }
        rutan.getLookControl().setLookAt(target);
        if (--charge == 0) {
            rutan.arc(Discharge.at((ServerLevel) rutan.level(), rutan, target));
        }
    }

    @Override
    public void stop() {
        ready = rutan.level().getGameTime() + RutanSettings.get().shock().cooldown();
        rutan.setCharging(false);
    }
}
