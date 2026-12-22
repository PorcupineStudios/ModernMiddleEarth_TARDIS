package com.porcupinestudios.tardisrb.creature.sontaran;

import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The vent at the back of a Sontaran's neck: whether a blow found it. */
public final class ProbicVent {
    private ProbicVent() {}

    /**
     * Whether a blow strikes the vent.
     *
     * @param bodyYaw which way the Sontaran faces, degrees
     * @param fromX the blow's origin less the Sontaran's place, east
     * @param fromZ the same, south
     * @param height where the blow lands, as a share of the body's height
     */
    public static boolean struck(float bodyYaw, double fromX, double fromZ, double height, SontaranSettings.Vent vent) {
        if (height < vent.low() || height > vent.high() || fromX * fromX + fromZ * fromZ < 1e-6) {
            return false;
        }
        double toBlow = Math.toDegrees(Math.atan2(-fromX, fromZ)); // the yaw that would face the blow
        return Math.abs(Mth.wrapDegrees(toBlow - (bodyYaw + 180))) <= vent.arc();
    }

    /** Whether this damage is a blow or shot to the vent of a Sontaran, or of someone in their armour. Blasts, magic, falls and the like never are. */
    public static boolean struck(LivingEntity target, DamageSource source, SontaranSettings.Vent vent) {
        Entity direct = source.getDirectEntity();
        if (direct == null || source.is(DamageTypes.THORNS)
                || source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
            return false;
        }
        AABB box = target.getBoundingBox();
        Vec3 from;
        double y;
        if (direct instanceof Projectile) {
            Vec3 flight = direct.getDeltaMovement();
            from = flight.horizontalDistanceSqr() > 1e-6 ? flight.scale(-1) : direct.position().subtract(target.position());
            y = box.clip(direct.position().subtract(flight.scale(2)), direct.position().add(flight.scale(2)))
                    .map(Vec3::y).orElse(direct.getY());
        } else if (direct instanceof LivingEntity attacker) {
            from = attacker.position().subtract(target.position());
            Vec3 eye = attacker.getEyePosition();
            y = box.clip(eye, eye.add(attacker.getLookAngle().scale(6))).map(Vec3::y)
                    .orElse(Mth.clamp(eye.y, box.minY, box.maxY));
        } else {
            return false;
        }
        return struck(target.yBodyRot, from.x, from.z, (y - box.minY) / box.getYsize(), vent);
    }
}
