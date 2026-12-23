package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.EnumSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/** An owned machine with nobody at the controls: stands, follows its captain, or wanders as its shape would. */
final class AutopilotGoal extends Goal {
    private final Teselecta machine;
    private int wait;

    AutopilotGoal(Teselecta machine) {
        this.machine = machine;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return machine.aiFree() && machine.crew() == Teselecta.Crew.OWNED
                && machine.autopilot() != Teselecta.Autopilot.STAND && machine.power() > 0;
    }

    @Override
    public void tick() {
        if (--wait > 0) {
            return;
        }
        if (machine.autopilot() == Teselecta.Autopilot.FOLLOW) {
            wait = 10;
            ServerPlayer captain = machine.captain().orElse(null);
            if (captain == null || captain.level() != machine.level() || machine.distanceTo(captain) > 48) {
                return;
            }
            if (machine.distanceTo(captain) > 4) {
                machine.getNavigation().moveTo(captain, 1.15);
            } else {
                machine.getNavigation().stop();
            }
        } else {
            wait = 80 + machine.getRandom().nextInt(120);
            Vec3 to = DefaultRandomPos.getPos(machine, 10, 5);
            if (to != null) {
                machine.getNavigation().moveTo(to.x, to.y, to.z, 0.7);
            }
        }
    }

    @Override
    public void stop() {
        machine.getNavigation().stop();
        wait = 0;
    }
}
