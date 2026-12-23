package com.porcupinestudios.tardisrb.creature.sontaran.ai;

import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/** A loyal soldier keeps up with its owner, and beams to them when left far behind. */
public final class OwnerGoal extends Goal {
    private static final double START = 6;
    private static final double STOP = 3;
    private static final double BEAM = 28;
    private final Sontaran mob;

    public OwnerGoal(Sontaran mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    private boolean follows(double beyond) {
        Player owner = mob.owner();
        return owner != null && !owner.isSpectator() && !mob.staying() && mob.getTarget() == null
                && mob.distanceToSqr(owner) > beyond * beyond;
    }

    @Override
    public boolean canUse() {
        return follows(START);
    }

    @Override
    public boolean canContinueToUse() {
        return follows(STOP);
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        Player owner = mob.owner();
        if (owner == null) {
            return;
        }
        mob.getLookControl().setLookAt(owner);
        if (mob.distanceTo(owner) > BEAM && owner.onGround()) {
            Sontaran.beam((ServerLevel) mob.level(), mob.position());
            mob.moveTo(owner.getX(), owner.getY(), owner.getZ());
            mob.getNavigation().stop();
            Sontaran.beam((ServerLevel) mob.level(), mob.position());
        } else if (mob.tickCount % 8 == 0 || mob.getNavigation().isDone()) {
            mob.getNavigation().moveTo(owner, 1.2);
        }
    }
}
