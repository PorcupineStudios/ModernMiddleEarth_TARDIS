package com.porcupinestudios.tardisrb.creature.sontaran.ai;

import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.BodyRotationControl;

/**
 * A body bred for high gravity turns no faster than its rank's turn rate, so a quick enemy can get round behind it.
 * Runs on both sides from the same synced angles.
 */
public final class HeavyBodyControl extends BodyRotationControl {
    private final Sontaran mob;

    public HeavyBodyControl(Sontaran mob) {
        super(mob);
        this.mob = mob;
    }

    @Override
    public void clientTick() {
        if (mob.isStunned()) {
            return;
        }
        double dx = mob.getX() - mob.xo;
        double dz = mob.getZ() - mob.zo;
        boolean walking = dx * dx + dz * dz > 2.5e-7 && !mob.isAiming();
        float goal = walking ? mob.getYRot() : mob.yHeadRot;
        if (walking || Math.abs(Mth.wrapDegrees(goal - mob.yBodyRot)) > 8) {
            mob.yBodyRot = Mth.approachDegrees(mob.yBodyRot, goal, mob.turnRate());
        }
        mob.yHeadRot = Mth.rotateIfNecessary(mob.yHeadRot, mob.yBodyRot, mob.getMaxHeadYRot());
    }

    /** Whether its body faces a yaw within some degrees: it can only strike and shoot ahead of itself. */
    public static boolean faces(Sontaran mob, net.minecraft.world.entity.Entity target, float within) {
        double yaw = Math.toDegrees(Math.atan2(-(target.getX() - mob.getX()), target.getZ() - mob.getZ()));
        return Math.abs(Mth.wrapDegrees(yaw - mob.yBodyRot)) <= within;
    }
}
