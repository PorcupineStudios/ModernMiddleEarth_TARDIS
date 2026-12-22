package com.porcupinestudios.stormlight.client.surge;

import com.porcupinestudios.stormlight.surge.SlideMath;
import com.porcupinestudios.stormlight.surge.Surge;
import com.porcupinestudios.stormlight.surge.SurgeField;
import com.porcupinestudios.stormlight.surge.SurgeNet;
import com.porcupinestudios.stormlight.surge.SurgeTier;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Moves the local player by their Surges: falling the way they are lashed, sliding, and slipping on slick ground. */
final class SurgeMotion {
    /** The game slows a body in the air more sideways than up and down; a lashed one falls alike every way. */
    private static final double AIR = 0.91;
    private static final double FALL = 0.98;

    private static Vec3 slide = Vec3.ZERO;
    private static boolean sliding;
    private static boolean grounded;
    private static double groundY;
    private static double climb;
    private static double lastY;
    private static Vec3 from = Vec3.ZERO;

    private SurgeMotion() {}

    static void reset() {
        slide = Vec3.ZERO;
        sliding = false;
    }

    static void boost(float push) {
        double v = slide.length();
        double most = ClientSurges.tier(Surge.ABRASION).num("max_speed", 1.4);
        if (v > 1e-3) {
            slide = slide.scale(Math.min(most, v + push) / v);
        } else if (net.minecraft.client.Minecraft.getInstance().player != null) {
            slide = Vec3.directionFromRotation(0, net.minecraft.client.Minecraft.getInstance().player.getYRot()).scale(push);
        }
    }

    static void before(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LocalPlayer p)) {
            return;
        }
        SurgeNet.Active a = ClientSurges.of(p);
        from = p.position();
        if (p.isPassenger() || p.getAbilities().flying) {
            sliding = false;
            return;
        }
        if (a.lashings() > 0) {
            sliding = false;
            fall(p, a);
        } else if (a.sliding()) {
            slide(p);
        } else {
            if (sliding) {
                sliding = false; // lets go with the speed it has
                p.setDeltaMovement(slide.x, p.getDeltaMovement().y, slide.z);
            }
            slip(p);
        }
    }

    private static void fall(LocalPlayer p, SurgeNet.Active a) {
        SurgeTier t = ClientSurges.tier(Surge.GRAVITATION);
        Vec3 down = a.lash();
        if (!p.level().noCollision(p, p.getBoundingBox().move(down.scale(0.15)).deflate(1e-4))) {
            // landed on whatever is that way: walk on it, the keys along its face
            Vec3 ahead = across(p.getLookAngle(), down);
            Vec3 left = across(Vec3.directionFromRotation(0, p.getYRot() - 90), down);
            Vec3 go = ahead.scale(p.input.forwardImpulse).add(left.scale(p.input.leftImpulse));
            go = go.lengthSqr() < 1e-4 ? Vec3.ZERO : go.normalize().scale(t.num("wall_speed", 0.28));
            p.setDeltaMovement(go.add(down.scale(0.1)));
            return;
        }
        Vec3 v = p.getDeltaMovement();
        if (!p.onGround()) {
            v = new Vec3(v.x * FALL / AIR, v.y, v.z * FALL / AIR);
        }
        v = v.add(down.scale(t.num("accel", 0.08) * a.lashings()));
        double most = t.num("max_speed", 1.2);
        p.setDeltaMovement(v.length() > most ? v.normalize().scale(most) : v);
    }

    /** The part of a direction that runs along the face {@code down} points into. */
    private static Vec3 across(Vec3 v, Vec3 down) {
        Vec3 flat = v.subtract(down.scale(v.dot(down)));
        return flat.lengthSqr() < 1e-4 ? Vec3.ZERO : flat.normalize();
    }

    private static void slide(LocalPlayer p) {
        SurgeTier t = ClientSurges.tier(Surge.ABRASION);
        Vec3 v = p.getDeltaMovement();
        if (!sliding) {
            sliding = true;
            slide = new Vec3(v.x, 0, v.z);
            groundY = p.getY();
            climb = 0;
            lastY = p.getY();
            grounded = p.onGround();
        }
        double up = v.y;
        if (p.onGround()) {
            slide = SlideMath.step(slide, p.getYRot(), groundY - p.getY(), p.input.forwardImpulse > 0, t);
            groundY = p.getY();
            climb = climb * 0.7 + (p.getY() - lastY) * 0.3;
        } else if (grounded && climb > 0.08 && up < climb) {
            up = climb * t.num("launch", 1); // off the ramp's end with the climb it had
        }
        lastY = p.getY();
        grounded = p.onGround();
        p.setDeltaMovement(slide.x, up, slide.z);
    }

    /** Slick ground under someone else's feet: their speed stays with them and their steps hardly turn it. */
    private static void slip(LocalPlayer p) {
        if (!p.onGround() || p.isCreative()) {
            return;
        }
        for (SurgeField f : ClientSurges.FIELDS.values()) {
            if (f.kind() == SurgeField.Kind.SLICK && !f.owner().equals(p.getUUID()) && f.box().contains(p.position())) {
                Vec3 v = p.getDeltaMovement();
                double k = Math.hypot(v.x, v.z) < 0.4 ? 1.75 : 1.2;
                p.setDeltaMovement(v.x * k, v.y, v.z * k);
                return;
            }
        }
    }

    static void after(PlayerTickEvent.Post event) {
        if (sliding && event.getEntity() instanceof LocalPlayer p && p.horizontalCollision) {
            // ran into something: keep only the speed that got past it
            Vec3 went = p.position().subtract(from);
            slide = new Vec3(went.x, 0, went.z);
        }
    }
}
