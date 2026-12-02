package com.porcupinestudios.lotrport.npc.boss;

import com.porcupinestudios.lotrport.npc.LotrNpc;
import java.util.EnumSet;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * A horde goblin on the deck runs at its player, not straight in a queue but to its own place round them (from
 * {@link BossFight#slot}), so a few of them close in from all sides; a few blocks off it may leap at them. Once close
 * its usual melee goal takes over. Not while it climbs.
 */
final class SwarmGoal extends Goal {
    private final BossFight fight;
    private final LotrNpc g;
    private int repath;

    SwarmGoal(BossFight fight, LotrNpc g) {
        this.fight = fight;
        this.g = g;
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        LivingEntity t = g.getTarget();
        return !fight.ended() && t != null && t.isAlive() && !fight.isClimbing(g) && g.distanceTo(t) > 2.4f;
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
        BossFightDef.Horde h = fight.def().horde();
        g.getLookControl().setLookAt(t, 30, 30);
        double d = g.distanceTo(t);
        if (--repath <= 0) {
            repath = 6 + g.getRandom().nextInt(4);
            Vec3 to = t.position();
            Float a = fight.slot(g);
            if (a != null && d > 3.5) { // to its place round them; the last steps straight in
                double r = Math.min(2.2, d * 0.5);
                to = to.add(Mth.cos(a) * r, 0, Mth.sin(a) * r);
            }
            g.getNavigation().moveTo(to.x, to.y, to.z, h.swarmSpeed());
        }
        if (d > 3 && d < 6 && g.onGround() && g.getRandom().nextFloat() < h.pounceChance()) {
            Vec3 dir = t.position().subtract(g.position()).multiply(1, 0, 1).normalize().scale(h.pounceSpeed());
            g.setDeltaMovement(dir.x, 0.42, dir.z);
            g.getNavigation().stop();
            repath = 8;
        }
    }
}
