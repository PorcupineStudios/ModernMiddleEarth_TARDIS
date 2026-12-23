package com.porcupinestudios.tardisrb.creature.sontaran.ai;

import com.porcupinestudios.tardisrb.creature.sontaran.Order;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.Grenade;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/** Under {@link Order#FLUSH}: throws a grenade at where the enemy was last seen, to drive it out of cover. */
public final class GrenadeGoal extends Goal {
    private static final int WIND_UP = 20;
    private final Sontaran mob;
    private int windUp;
    private long ready;

    public GrenadeGoal(Sontaran mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (mob.grenades() <= 0 || mob.order() != Order.FLUSH || mob.level().getGameTime() < ready
                || mob.squad() == null || mob.squad().lastSeen() == null) {
            return false;
        }
        var rules = SontaranData.settings().grenade();
        double d = mob.position().distanceTo(mob.squad().lastSeen());
        return d >= rules.least() && d <= rules.most();
    }

    @Override
    public boolean canContinueToUse() {
        return windUp > 0;
    }

    @Override
    public void start() {
        windUp = WIND_UP;
        mob.getNavigation().stop();
        mob.gesture(Sontaran.Gesture.THROW, WIND_UP);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Vec3 at = mob.squad() == null ? null : mob.squad().lastSeen();
        if (at == null) {
            windUp = 0;
            return;
        }
        mob.getLookControl().setLookAt(at.x, at.y + 1, at.z);
        if (--windUp == 0) {
            mob.useGrenade();
            ready = mob.level().getGameTime() + SontaranData.settings().grenade().cooldown();
            Grenade.lob(mob, at);
        }
    }
}
