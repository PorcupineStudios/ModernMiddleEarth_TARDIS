package com.porcupinestudios.ringbearer.api.navigation;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Client-side steering of a big creature between the server's position updates. Vanilla moves a remote mob straight
 * from where it was to each new position the server sends (every few ticks), so a big body lurches at corners and when
 * it starts and stops. With its path ({@link PathSync}) the client instead walks the body along the path itself, at
 * the speed it sees the creature go, turning no faster than the creature's turn rate, and pulls gently toward where
 * the server says it is so the two never drift apart (and snaps if they're far apart). Without a path it eases toward
 * the server's position.
 * <p>
 * A mob uses it by forwarding two of its methods on the client: {@code lerpTo} to {@link #lerpTo} (when it returns
 * true, skip vanilla's), and the start of {@code aiStep} to {@link #step}.
 */
public final class Steering {
    private static final Map<Mob, Steering> ALL = new WeakHashMap<>();

    private List<Vec3> path = List.of();
    private int next;
    private float turn = 8;
    private Vec3 server;
    private Vec3 serverVel = Vec3.ZERO;
    private float serverYaw;
    private int sinceUpdate;
    private double speed = 0.1;
    private boolean active;

    private Steering() {
    }

    public static Steering of(Mob mob) {
        synchronized (ALL) {
            return ALL.computeIfAbsent(mob, m -> new Steering());
        }
    }

    /** Whether the mob is being steered (it has a path from the server). */
    public static boolean steering(Mob mob) {
        synchronized (ALL) {
            Steering s = ALL.get(mob);
            return s != null && s.active;
        }
    }

    void follow(List<Vec3> points, float turnDegrees) {
        path = List.copyOf(points);
        next = 0;
        turn = turnDegrees;
        active = !path.isEmpty();
    }

    /**
     * The server's position update. True when steering takes it (skip vanilla's lerp); the position is remembered and
     * the body is pulled toward it over the next ticks.
     */
    public static boolean lerpTo(Mob mob, double x, double y, double z, float yaw) {
        Steering s = of(mob);
        Vec3 now = new Vec3(x, y, z);
        if (s.server != null) {
            int dt = Math.max(1, s.sinceUpdate);
            Vec3 moved = now.subtract(s.server);
            s.serverVel = moved.scale(1.0 / dt);
            double seen = Math.sqrt(moved.x * moved.x + moved.z * moved.z) / dt;
            s.speed = s.speed * 0.6 + seen * 0.4;
        }
        s.server = now;
        s.serverYaw = yaw;
        s.sinceUpdate = 0;
        return s.active;
    }

    /** One client tick, at the start of {@code aiStep}: moves the body along the path (or toward the server). */
    public static void step(Mob mob) {
        Steering s;
        synchronized (ALL) {
            s = ALL.get(mob);
        }
        if (s == null || s.server == null || !s.active) {
            return;
        }
        s.sinceUpdate++;
        Vec3 pos = mob.position();
        // the server's position, carried forward by its speed for the ticks since its update (at most a few)
        Vec3 serverNow = s.server.add(s.serverVel.scale(Math.min(s.sinceUpdate, 4)));
        while (s.next < s.path.size() && flat(s.path.get(s.next), pos) < Math.max(0.7, mob.getBbWidth() * 0.5)) {
            s.next++;
        }
        if (s.next >= s.path.size()) { // the end of the path: settle onto the server's position
            s.active = false;
            mob.setPos(pos.add(serverNow.subtract(pos).scale(0.4)));
            return;
        }
        Vec3 target = lookAhead(s, pos, Math.max(1.5, mob.getBbWidth() * 0.9)); // as SteeringMoveControl
        double dx = target.x - pos.x;
        double dz = target.z - pos.z;
        double len = Math.sqrt(dx * dx + dz * dz);
        float yaw = mob.getYRot();
        if (len > 1e-3) {
            float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
            yaw += Mth.clamp(Mth.wrapDegrees(want - yaw), -s.turn, s.turn);
        }
        // walk forward along the heading at the speed it's seen going
        double vx = -Mth.sin(yaw * Mth.DEG_TO_RAD) * s.speed;
        double vz = Mth.cos(yaw * Mth.DEG_TO_RAD) * s.speed;
        Vec3 next = new Vec3(pos.x + vx, pos.y + (serverNow.y - pos.y) * 0.4, pos.z + vz);
        Vec3 err = serverNow.subtract(next);
        if (err.lengthSqr() > 16) {
            next = serverNow;                              // too far apart: trust the server
        } else {
            next = next.add(err.x * 0.12, 0, err.z * 0.12); // a gentle pull, so the two never drift apart
        }
        mob.setPos(next);
        mob.setYRot(yaw);
        mob.setYBodyRot(Mth.approachDegrees(mob.yBodyRot, yaw, s.turn));
    }

    /** A point {@code ahead} blocks along the path from the next point (or its end). */
    private static Vec3 lookAhead(Steering s, Vec3 pos, double ahead) {
        Vec3 last = pos;
        double left = ahead;
        for (int i = s.next; i < s.path.size(); i++) {
            Vec3 p = s.path.get(i);
            double d = flat(p, last);
            if (d >= left) {
                return last.add(p.subtract(last).scale(left / d));
            }
            left -= d;
            last = p;
        }
        return last;
    }

    private static double flat(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
