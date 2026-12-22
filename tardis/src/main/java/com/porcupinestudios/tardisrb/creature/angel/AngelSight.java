package com.porcupinestudios.tardisrb.creature.angel;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Who sees what. A player's client says how wide their view is and which eyes are shut ({@link AngelNet.Eyes}); a
 * player whose client never said so gets an ordinary view. The server does the rest: a point is seen when it is inside
 * that view, nothing opaque is in the way, and there is light to see it by.
 */
public final class AngelSight {
    /** A share of the view past its edge that still counts, so nothing moves at the very rim of the screen. */
    private static final double RIM = 1.08;

    /**
     * One player's eyes.
     *
     * @param tanX tangent of half the view's width
     * @param tanY tangent of half its height
     * @param blinkUntil the game tick until which a blink they couldn't hold back lasts
     */
    record View(boolean leftShut, boolean rightShut, double tanX, double tanY, long blinkUntil) {
        static final View DEFAULT = new View(false, false, 1.25, 0.72, 0);

        View blink(long until) {
            return new View(leftShut, rightShut, tanX, tanY, until);
        }

        boolean blind(long now) {
            return leftShut && rightShut || now < blinkUntil;
        }

        /** Whether a direction (right, up, forward of the camera) is in view. */
        boolean covers(double right, double up, double forward) {
            if (forward <= 0.05) {
                return false;
            }
            double x = right / forward;
            double y = up / forward;
            if (Math.abs(x) > tanX * RIM || Math.abs(y) > tanY * RIM) {
                return false;
            }
            return !(leftShut && x < 0) && !(rightShut && x > 0);
        }
    }

    private static final Map<UUID, View> VIEWS = new ConcurrentHashMap<>();

    private AngelSight() {}

    static View view(ServerPlayer p) {
        return VIEWS.getOrDefault(p.getUUID(), View.DEFAULT);
    }

    /** What a player's client says of their eyes; a view wider than any real screen's is cut down. */
    static void set(ServerPlayer p, boolean leftShut, boolean rightShut, float tanX, float tanY) {
        double x = Float.isFinite(tanX) ? Mth.clamp(tanX, 0.1, 4) : View.DEFAULT.tanX;
        double y = Float.isFinite(tanY) ? Mth.clamp(tanY, 0.1, 2.5) : View.DEFAULT.tanY;
        VIEWS.put(p.getUUID(), new View(leftShut, rightShut, x, y, view(p).blinkUntil));
    }

    static void blink(ServerPlayer p, long until) {
        VIEWS.put(p.getUUID(), view(p).blink(until));
    }

    static void forget(UUID p) {
        VIEWS.remove(p);
    }

    /** Whether a player sees any part of an angel (or of a frame with one's likeness). */
    public static boolean sees(ServerPlayer p, Entity angel, double range) {
        long now = p.level().getGameTime();
        if (p.level() != angel.level() || p.isSpectator() || !p.isAlive() || p.isSleeping()
                || p.distanceToSqr(angel) > range * range) {
            return false;
        }
        View view = view(p);
        if (view.blind(now) || p.hasEffect(MobEffects.BLINDNESS)) {
            return false;
        }
        Vec3 eye = p.getEyePosition();
        if (!lit(p, angel, eye)) {
            return false;
        }
        Vec3 forward = p.getViewVector(1);
        Vec3 up = p.getUpVector(1);
        Vec3 right = forward.cross(up);
        double w = angel.getBbWidth() * 0.6;
        double h = angel.getBbHeight();
        // up the middle, and out to the wings on both sides as this player sees them
        Vec3 out = new Vec3(right.x, 0, right.z);
        out = out.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : out.normalize();
        double[][] points = {{0, 0.9}, {0, 0.5}, {0, 0.08}, {-w, 0.75}, {w, 0.75}, {-w, 0.3}, {w, 0.3}};
        for (double[] at : points) {
            Vec3 to = angel.position().add(out.x * at[0], h * at[1], out.z * at[0]);
            Vec3 d = to.subtract(eye);
            if (view.covers(d.dot(right), d.dot(up), d.dot(forward)) && clear(angel, eye, to)) {
                return true;
            }
        }
        // so close that it fills the view though no point of it is in it
        return angel.getBoundingBox().inflate(0.2).clip(eye, eye.add(forward.scale(range))).map(hit ->
                !view.leftShut && !view.rightShut && clear(angel, eye, hit)).orElse(false);
    }

    /** Whether there is light enough at the angel for this player to make it out. */
    private static boolean lit(ServerPlayer p, Entity angel, Vec3 eye) {
        AngelTuning.Sight s = AngelTuning.get().sight();
        if (p.hasEffect(MobEffects.NIGHT_VISION) || eye.distanceToSqr(angel.getEyePosition()) < s.darkReach()
                * s.darkReach()) {
            return true;
        }
        BlockPos head = BlockPos.containing(angel.getEyePosition());
        // light at the head or the feet: a torch on the floor shows a statue too
        return Math.max(angel.level().getMaxLocalRawBrightness(head),
                angel.level().getMaxLocalRawBrightness(angel.blockPosition())) >= s.darkLight();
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
