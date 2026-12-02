package com.porcupinestudios.lotrport.npc.chase;

import com.porcupinestudios.lotrport.npc.LotrNpc;
import java.util.EnumSet;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A chase hunter runs its runner down: to its own place round them while far (so they come from several sides),
 * faster when left behind, leaping down from a level above when the runner is below and in reach, pouncing from a few
 * blocks. Close in, its usual melee goal takes over. Not while it climbs, and not after a runner who is out.
 */
final class PursueGoal extends Goal {
    private final Chase chase;
    private final LotrNpc g;
    private final float slot;
    private int repath;

    PursueGoal(Chase chase, LotrNpc g) {
        this.chase = chase;
        this.g = g;
        this.slot = (g.getUUID().hashCode() & 1023) / 1024f * Mth.TWO_PI;
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = g.getTarget();
        return !chase.ended() && t instanceof Player p && p.isAlive() && chase.isRunning(p) && !chase.isClimbing(g)
                && g.distanceTo(t) > 2.2f;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        repath = 0;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity t = g.getTarget();
        if (t == null) {
            return;
        }
        ChaseDef.Pursuit pu = chase.def().pursuit();
        g.getLookControl().setLookAt(t, 30, 30);
        double d = g.distanceTo(t);
        double flat = Math.hypot(t.getX() - g.getX(), t.getZ() - g.getZ());
        double drop = g.getY() - t.getY();
        // off the level above, down onto them (no fall damage for hunters)
        if (g.onGround() && drop > 2.5 && drop <= pu.leapDrop() && flat <= pu.leapReach() && flat > 1
                && g.getRandom().nextFloat() < pu.leapChance() && g.hasLineOfSight(t)) {
            double ticks = Math.sqrt(2 * drop / 0.08) + 6;
            double v = Mth.clamp(flat / ticks, 0.15, 0.9);
            Vec3 dir = t.position().subtract(g.position()).multiply(1, 0, 1).normalize().scale(v);
            g.setDeltaMovement(dir.x, 0.38, dir.z);
            g.hurtMarked = true;
            g.getNavigation().stop();
            repath = 12;
            Chase.play((net.minecraft.server.level.ServerLevel) g.level(), chase.def(), "leap", g.position(),
                    1.2f + g.getRandom().nextFloat() * 0.3f);
            return;
        }
        if (--repath <= 0) {
            repath = 6 + g.getRandom().nextInt(4);
            Vec3 to = t.position();
            if (d > 3.5) {
                double r = Math.min(2.0, d * 0.4);
                to = to.add(Mth.cos(slot) * r, 0, Mth.sin(slot) * r);
            }
            double speed = d > pu.catchupDistance() ? pu.catchupSpeed() : pu.speed();
            g.getNavigation().moveTo(to.x, to.y, to.z, speed);
        }
        if (d > 3 && d < 6 && Math.abs(drop) < 1.5 && g.onGround() && g.getRandom().nextFloat() < pu.pounceChance()) {
            Vec3 dir = t.position().subtract(g.position()).multiply(1, 0, 1).normalize().scale(pu.pounceSpeed());
            g.setDeltaMovement(dir.x, 0.42, dir.z);
            g.hurtMarked = true;
            g.getNavigation().stop();
            repath = 8;
        }
    }
}
