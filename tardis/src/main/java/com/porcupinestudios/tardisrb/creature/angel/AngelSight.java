package com.porcupinestudios.tardisrb.creature.angel;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * What players see, worked out by the server: an angel is seen when any part of its body is on somebody's screen (the
 * client says how wide its view is) and nothing opaque is in the way. Nothing else counts: no light, no blinking.
 */
public final class AngelSight {
    /** A share of the view past its edge that still counts, so nothing moves at the very rim of the screen. */
    private static final double RIM = 1.08;

    /**
     * How much one player sees.
     *
     * @param tanX tangent of half the view's width
     * @param tanY tangent of half its height
     */
    record View(double tanX, double tanY) {
        static final View DEFAULT = new View(1.25, 0.72);

        /** Whether a direction (right, up, forward of the camera) is in view. */
        boolean covers(double right, double up, double forward) {
            return forward > 0.05 && Math.abs(right / forward) <= tanX * RIM && Math.abs(up / forward) <= tanY * RIM;
        }
    }

    private static final Map<UUID, View> VIEWS = new ConcurrentHashMap<>();

    private AngelSight() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> VIEWS.remove(e.getEntity()
                .getUUID()));
    }

    /** What a player's client says of its view; one wider than any real screen's is cut down. */
    static void set(ServerPlayer p, float tanX, float tanY) {
        double x = Float.isFinite(tanX) ? Mth.clamp(tanX, 0.1, 4) : View.DEFAULT.tanX;
        double y = Float.isFinite(tanY) ? Mth.clamp(tanY, 0.1, 2.5) : View.DEFAULT.tanY;
        VIEWS.put(p.getUUID(), new View(x, y));
    }

    /** Whether a player sees any part of an angel (or of a frame with one's likeness). */
    public static boolean sees(ServerPlayer p, Entity angel, double range) {
        return p.level() == angel.level() && sees(p, angel.getBoundingBox(), range);
    }

    /** Whether a player sees any part of a body in their own level. */
    static boolean sees(ServerPlayer p, AABB body, double range) {
        Vec3 eye = p.getEyePosition();
        if (p.isSpectator() || !p.isAlive() || p.isSleeping() || p.hasEffect(MobEffects.BLINDNESS)
                || body.distanceToSqr(eye) > range * range) {
            return false;
        }
        View view = VIEWS.getOrDefault(p.getUUID(), View.DEFAULT);
        Vec3 forward = p.getViewVector(1);
        Vec3 up = p.getUpVector(1);
        Vec3 right = forward.cross(up);
        double w = body.getXsize() * 0.6;
        double h = body.getYsize();
        Vec3 feet = body.getBottomCenter();
        // up the middle, and out to the wings on both sides as this player sees them
        Vec3 out = new Vec3(right.x, 0, right.z);
        out = out.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : out.normalize();
        double[][] points = {{0, 0.9}, {0, 0.5}, {0, 0.08}, {-w, 0.75}, {w, 0.75}, {-w, 0.3}, {w, 0.3}};
        for (double[] at : points) {
            Vec3 to = feet.add(out.x * at[0], h * at[1], out.z * at[0]);
            Vec3 d = to.subtract(eye);
            if (view.covers(d.dot(right), d.dot(up), d.dot(forward)) && clear(p, eye, to)) {
                return true;
            }
        }
        // so close that it fills the view though no point of it is in it
        return body.inflate(0.2).clip(eye, eye.add(forward.scale(range))).map(hit -> clear(p, eye, hit)).orElse(false);
    }

    /** Whether nothing opaque stands between two points (glass doesn't). */
    static boolean clear(Entity who, Vec3 from, Vec3 to) {
        return who.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, who))
                .getType() == HitResult.Type.MISS;
    }

    /** Whether one angel's face is turned to another, with nothing (and nobody) in between. */
    static boolean faces(WeepingAngel from, LivingEntity to, AngelTuning.Sight s) {
        Vec3 eye = from.getEyePosition();
        Vec3 at = to.getEyePosition();
        Vec3 d = at.subtract(eye);
        double len = d.horizontalDistance();
        if (len > s.kinRange() || Math.abs(d.y) > s.kinRange() / 2) {
            return false;
        }
        Vec3 look = Vec3.directionFromRotation(0, from.getYRot());
        if (len > 0.01 && (look.x * d.x + look.z * d.z) / len < Math.cos(Math.toRadians(s.kinAngle()))) {
            return false;
        }
        for (var p : from.level().players()) {
            if (p.isAlive() && !p.isSpectator() && p.getBoundingBox().inflate(0.15).clip(eye, at).isPresent()) {
                return false; // someone stands between them
            }
        }
        return clear(from, eye, at);
    }
}
