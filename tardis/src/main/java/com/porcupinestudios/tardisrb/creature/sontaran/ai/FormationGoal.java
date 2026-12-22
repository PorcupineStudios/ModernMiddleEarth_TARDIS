package com.porcupinestudios.tardisrb.creature.sontaran.ai;

import com.porcupinestudios.tardisrb.creature.sontaran.Order;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** Walks to its place in the squad's order. */
public final class FormationGoal extends Goal {
    private static final double NEAR = 1.4;
    private final Sontaran mob;
    private Vec3 place;
    private int repath;

    public FormationGoal(Sontaran mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    private boolean pick() {
        if (mob.squad() == null || mob.staying()) {
            return false;
        }
        Order order = mob.order();
        if ((order == Order.PATROL || order == Order.WITHDRAW) && (mob.leads() || mob.ownerId() != null)
                || mob.squad().duel() != null && mob.squad().duel().champion() == mob) {
            return false;
        }
        place = mob.squad().slot(mob);
        return place != null && horizontal(place) > NEAR * NEAR;
    }

    private double horizontal(Vec3 to) {
        double dx = to.x - mob.getX();
        double dz = to.z - mob.getZ();
        return dx * dx + dz * dz;
    }

    @Override
    public boolean canUse() {
        return pick();
    }

    @Override
    public boolean canContinueToUse() {
        return pick();
    }

    @Override
    public void start() {
        repath = 0;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (--repath <= 0) {
            repath = 5 + mob.getRandom().nextInt(5);
            mob.getNavigation().moveTo(place.x, place.y, place.z, mob.order().charges() ? 1.25
                    : mob.order() == Order.PATROL ? 0.9 : 1.05);
        }
        if (mob.squad().duel() != null) {
            mob.getLookControl().setLookAt(mob.squad().duel().champion());
        }
    }
}
