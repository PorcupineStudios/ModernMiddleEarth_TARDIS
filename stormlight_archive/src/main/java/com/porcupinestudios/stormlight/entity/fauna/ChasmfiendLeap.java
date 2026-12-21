package com.porcupinestudios.stormlight.entity.fauna;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A chasmfiend's leap: across a chasm, down off a wall onto prey on the floor, or onto a wall it then crawls.
 * <p>
 * It is meant to be survived by whoever reacts. The wind-up is loud and long ({@code leap_windup} ticks: a low
 * trumpet, the body sinking and coiling, claws drawn up); its aim follows the prey until {@code leap_lock} ticks before
 * it springs, when its mandibles rattle, and from then on it goes where the prey was. Whoever runs at the rattle is
 * not under it when it lands; whoever stands there is thrown, slowed and badly hurt (never killed outright by the
 * landing: the cap on every blow, {@code max_hit_share}), with its claws already reaching for them.
 * <p>
 * The arc is a parabola from its feet to the landing, checked for rock with its collision box before it commits
 * (higher arcs tried first if the low one hits). It flies by moving itself each tick (no gravity), so the rig sees
 * {@link Chasmfiend#rigLeaping()}: feet let go at once, tucked while it rises, reaching down as it falls. A wall hit
 * mid-flight, if its legs can still climb, becomes a cling: it starts crawling the wall where it struck.
 */
final class ChasmfiendLeap {
    enum Phase { NONE, WIND, FLY, FALL }

    private final Chasmfiend f;
    private Phase phase = Phase.NONE;
    private int ticks;
    private int windup;
    private int lockAt;
    private int flight;
    private Vec3 from = Vec3.ZERO;
    private Vec3 to = Vec3.ZERO;
    private double apex;
    /** Aimed at a wall face (it clings where it strikes), its way into the wall. */
    private boolean atWall;
    private Vec3 wallDir = Vec3.ZERO;
    @Nullable
    private LivingEntity prey;
    private boolean locked;
    private int cooldown;
    private int checkIn;
    /** Started from a wall (a crawl): it holds on through the wind-up. */
    private boolean offWall;

    ChasmfiendLeap(Chasmfiend f) {
        this.f = f;
    }

    private static double num(String key, double def) {
        return Chasmfiend.T.num(key, def);
    }

    Phase phase() {
        return phase;
    }

    boolean active() {
        return phase != Phase.NONE;
    }

    boolean locked() {
        return locked;
    }

    /** Where it means to come down (feet), while a leap is under way. */
    Vec3 landing() {
        return to;
    }

    String debug() {
        return "leap " + phase + " t " + ticks + "/" + (phase == Phase.WIND ? windup : flight) + " from " + from + " to "
                + to + (atWall ? " (wall)" : "") + ", cooldown " + cooldown;
    }

    /** Counts its cooldown down; called every server tick whatever it is doing. */
    void tickCooldown() {
        if (cooldown > 0) {
            cooldown--;
        }
        if (checkIn > 0) {
            checkIn--;
        }
    }

    private double sizeFactor(double base, double perSize) {
        return base + perSize * f.getScale();
    }

    /**
     * Considers a leap at {@code t} now, and starts its wind-up if one is planned: always when {@code must} (walking
     * doesn't get there), else by chance every {@code leap_check} ticks. Whether it started.
     */
    boolean consider(LivingEntity t, boolean must) {
        if (active() || cooldown > 0 || t == null || !t.isAlive() || !f.fight().canClimb()) {
            return false;
        }
        if (!must) {
            if (checkIn > 0) {
                return false;
            }
            checkIn = (int) num("leap_check", 10);
            if (f.getRandom().nextFloat() >= num("leap_chance", 0.25)) {
                return false;
            }
        }
        return start(t, must);
    }

    /**
     * Starts a leap at {@code t} if one can be planned (commands and tests come here directly): onto the floor by
     * them, or if {@code wallToo} and no floor will do, onto the wall between.
     */
    boolean start(LivingEntity t, boolean wallToo) {
        if (active() || t == null || !plan(t.position(), wallToo)) {
            return false;
        }
        prey = t;
        offWall = f.life() == Chasmfiend.Life.CRAWL;
        if (offWall) {
            f.leaveCrawlForLeap();
        } else {
            f.setNoGravity(false);
        }
        f.setLife(Chasmfiend.Life.LEAP);
        f.getNavigation().stop();
        phase = Phase.WIND;
        ticks = 0;
        locked = false;
        windup = Math.max(4, (int) num("leap_windup", 24));
        lockAt = Math.max(1, windup - (int) num("leap_lock", 8));
        if (!offWall) {
            face(t.position(), 12);
        }
        f.playLeapAction("leap");
        RigBits.sound(f, Fauna.CHASMFIEND_TRUMPET.get(), 6f, 0.6f);
        return true;
    }

    /** One server tick of the leap under way. */
    void tick() {
        ticks++;
        switch (phase) {
            case WIND -> wind();
            case FLY -> fly();
            case FALL -> {
                if (f.onGround() || f.isInWater()) {
                    land();
                } else if (ticks > 200) {
                    end();
                }
            }
            default -> { }
        }
    }

    private void wind() {
        LivingEntity t = prey;
        if (offWall) {
            f.setDeltaMovement(Vec3.ZERO); // it holds the rock while it coils
        }
        if (!locked && t != null && t.isAlive()) {
            if (!offWall) {
                face(t.position(), 12); // on a wall it keeps its hold as it is, and turns in the air
            }
            if (ticks % 2 == 0) {
                plan(t.position(), false); // follows them; keeps the last good arc if this one won't do
            }
        }
        if (!locked && ticks >= lockAt) {
            locked = true; // from here it goes where they were: the rattle is the moment to run
            RigBits.sound(f, Fauna.CHASMFIEND_CLICK.get(), 4f, 0.6f);
        }
        if (ticks >= windup) {
            phase = Phase.FLY;
            ticks = 0;
            from = f.position(); // the arc starts where its feet are now (the plan's start may be a tick old)
            f.setNoGravity(true);
            f.setRigState("leap", 1);
            f.resetFallDistance();
            RigBits.sound(f, Fauna.CHASMFIEND_HURT.get(), 3f, 0.5f);
        }
    }

    private Vec3 arc(double u) {
        Vec3 p = from.add(to.subtract(from).scale(u));
        return p.add(0, 4 * apex * u * (1 - u), 0);
    }

    private void fly() {
        double u = Math.min(1, ticks / (double) flight);
        Vec3 want = arc(u);
        Vec3 was = f.position();
        Vec3 d = want.subtract(was);
        if (d.lengthSqr() > 9) {
            d = d.normalize().scale(3);
        }
        f.leapMove(d.x, d.y, d.z);
        Vec3 v = to.subtract(from).add(0, 4 * apex * (1 - 2 * u), 0); // the arc's direction now
        double flat = Math.sqrt(v.x * v.x + v.z * v.z);
        float pitch = (float) Mth.clamp(Math.toDegrees(Math.atan2(v.y, Math.max(flat, 1e-3))) * 0.6, -40, 40);
        if (atWall) { // it rears up to meet the wall, legs and claws first, nose up the rock as it strikes
            double k = Mth.clamp((u - 0.25) / 0.55, 0, 1);
            pitch = (float) Mth.lerp(k * k * (3 - 2 * k), pitch, num("climb_pitch", 85));
        }
        f.setLeapTilt(pitch);
        face(to, (float) num("leap_turn_rate", 8) * 1.5f);
        if (f.horizontalCollision && u > 0.05) {
            Vec3 into = new Vec3(d.x, 0, d.z);
            if (into.lengthSqr() < 1e-6) {
                into = wallDir;
            }
            if (f.fight().canClimb() && (atWall || u < 0.85) && into.lengthSqr() > 1e-6
                    && f.clingTo(into.normalize(), prey)) {
                clung();
                return;
            }
            fall(); // struck rock it can't hold: it drops
            return;
        }
        if (f.verticalCollision && d.y > 0) {
            fall(); // struck its back on an overhang
            return;
        }
        if ((f.onGround() || f.verticalCollisionBelow) && u > 0.3 && d.y <= 0) {
            land();
            return;
        }
        if (u >= 1) {
            if (!atWall) {
                f.leapMove(0, -0.5, 0); // the last of the arc rests exactly on the rock: settle onto it
                if (f.onGround() || f.verticalCollisionBelow) {
                    land();
                    return;
                }
            }
            if (atWall && f.fight().canClimb() && wallDir.lengthSqr() > 1e-6 && f.clingTo(wallDir, prey)) {
                clung();
                return;
            }
            fall();
        }
    }

    private void fall() {
        phase = Phase.FALL;
        ticks = 0;
        f.setNoGravity(false);
        f.setRigState("leap", 0); // an ordinary fall from here (its feet hang past their reach, as any fall)
        f.setLeapTilt(0);
        f.setDeltaMovement(to.subtract(f.position()).multiply(0.05, 0, 0.05));
    }

    private void clung() {
        phase = Phase.NONE;
        f.setRigState("leap", 0);
        cooldown = (int) num("leap_cooldown", 160);
        prey = null;
        RigBits.sound(f, Fauna.CHASMFIEND_SLAM.get(), 3f, 0.7f);
    }

    /** It comes down: the blow to all under it, the dust, the shake, and its claws reaching for whoever is left. */
    private void land() {
        float s = f.getScale();
        double r = num("leap_impact_radius", 3.5) * s;
        float base = (float) (f.attackDamage() * num("leap_damage", 1.3));
        double knock = num("leap_knock", 1.4);
        Vec3 at = f.position();
        int slowTicks = (int) num("leap_slow_ticks", 40);
        int slowLevel = (int) num("leap_slow_level", 2);
        AABB box = f.getBoundingBox().inflate(r, 1.5, r);
        for (LivingEntity e : f.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != f && e.isAlive() && !(e instanceof Chasmfiend) && !f.rig().ownPart(e) && !e.isPassenger())) {
            Vec3 rel = e.position().subtract(at).multiply(1, 0, 1);
            double dist = rel.length() - e.getBbWidth() / 2 - f.getBbWidth() / 2;
            if (dist > r) {
                continue;
            }
            float share = (float) (1 - 0.5 * Mth.clamp(dist / r, 0, 1)); // the full blow under it, half at the edge
            if (e.hurt(f.damageSources().mobAttack(f), ChasmfiendFight.capped(e, base * share))) {
                Vec3 push = rel.lengthSqr() > 1e-4 ? rel.normalize() : new Vec3(f.getRandom().nextDouble() - 0.5, 0,
                        f.getRandom().nextDouble() - 0.5).normalize();
                e.push(push.x * knock, 0.45 * knock, push.z * knock);
                e.hurtMarked = true;
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, slowTicks, slowLevel));
            }
        }
        if (f.level() instanceof ServerLevel sl) {
            BlockPos under = BlockPos.containing(at.x, at.y - 0.5, at.z);
            BlockState ground = sl.getBlockState(under);
            if (!ground.isAir()) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.2, at.z,
                        (int) (40 * s), r * 0.6, 0.3, r * 0.6, 0.15);
            }
        }
        RigBits.sound(f, Fauna.CHASMFIEND_SLAM.get(), 6f, 0.6f);
        end();
        f.playLeapAction("land");
        f.grabSoon();
    }

    /** Ends the leap wherever it is (landed, fell, a reload, its death). */
    void end() {
        phase = Phase.NONE;
        f.setNoGravity(false);
        f.setRigState("leap", 0);
        f.setLeapTilt(0);
        f.resetFallDistance();
        if (f.life() == Chasmfiend.Life.LEAP) {
            f.setLife(Chasmfiend.Life.PROWL);
        }
        cooldown = (int) num("leap_cooldown", 160);
        prey = null;
        locked = false;
    }

    /** Turns it toward {@code p}, at most {@code most} degrees. */
    private void face(Vec3 p, float most) {
        Vec3 rel = p.subtract(f.position());
        if (rel.horizontalDistanceSqr() < 1e-2) {
            return;
        }
        float want = (float) (Mth.atan2(rel.z, rel.x) * Mth.RAD_TO_DEG) - 90f;
        float yaw = f.getYRot() + Mth.clamp(Mth.wrapDegrees(want - f.getYRot()), -most, most);
        f.setYRot(yaw);
        f.setYBodyRot(yaw);
        f.setYHeadRot(yaw);
    }

    // ---------------------------------------------------------------- planning

    /**
     * Plans the arc to {@code goal} (where its prey stands): onto the floor there if it can stand there and the way is
     * clear, else (when {@code wallToo}) onto the wall face between, else nothing. Keeps the old plan on failure.
     */
    private boolean plan(Vec3 goal, boolean wallToo) {
        Vec3 here = f.position();
        Vec3 rel = goal.subtract(here);
        double flat = Math.sqrt(rel.x * rel.x + rel.z * rel.z);
        double reach = num("leap_reach", 26) * sizeFactor(0.6, 0.4);
        if (flat < num("leap_min", 7) * sizeFactor(0.6, 0.4) || flat > reach + 2) {
            return false;
        }
        if (rel.y > num("leap_up", 8) * sizeFactor(0.6, 0.4) + (wallToo ? 64 : 0) || rel.y < -num("leap_drop", 30)) {
            return false;
        }
        Vec3 dir = new Vec3(rel.x / flat, 0, rel.z / flat);
        if (rel.y <= num("leap_up", 8) * sizeFactor(0.6, 0.4)) {
            // land a little short of them, its front over them: step back toward itself until it can stand there
            for (int k = 0; k <= 4; k++) {
                Vec3 c = goal.subtract(dir.scale(k * 1.0 + f.getBbWidth() * 0.25));
                Vec3 g = ground(c);
                if (g != null && g.subtract(here).horizontalDistance() <= reach && arcClear(here, g, false)) {
                    to = g;
                    atWall = false;
                    timeFlight();
                    return true;
                }
            }
        }
        if (!wallToo) {
            return false;
        }
        // onto the wall between: the face its line to them strikes, high enough to be a wall
        Vec3 eye = here.add(0, f.getBbHeight() * 0.5, 0);
        BlockHitResult hit = f.level().clip(new ClipContext(eye, goal.add(0, 1, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, f));
        if (hit.getType() != HitResult.Type.BLOCK || !hit.getDirection().getAxis().isHorizontal()) {
            return false;
        }
        Vec3 face = hit.getLocation();
        if (face.subtract(eye).horizontalDistance() > reach || face.subtract(eye).horizontalDistance() < 3) {
            return false;
        }
        Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        // it strikes the face well up it (a leap onto the wall, not into its foot), where there is still rock
        double up = Math.max(2, num("leap_up", 8) * sizeFactor(0.6, 0.4) * 0.6);
        Vec3 strike = new Vec3(face.x, Math.max(face.y, here.y + up + f.getBbHeight() * 0.5), face.z);
        Vec3 behind = strike.subtract(normal.scale(0.5));
        BlockPos rock = BlockPos.containing(behind);
        if (f.level().getBlockState(rock).getCollisionShape(f.level(), rock).isEmpty()) {
            return false; // the wall doesn't go that high
        }
        // its feet where its box rests against the face, its middle at the strike
        Vec3 g = strike.add(normal.scale(f.getBbWidth() / 2 + 0.05)).subtract(0, f.getBbHeight() * 0.5, 0);
        if (!f.level().noCollision(f, box(g).deflate(0.1))) {
            return false;
        }
        if (!arcClear(here, g, true)) {
            return false;
        }
        to = g;
        atWall = true;
        wallDir = normal.scale(-1);
        timeFlight();
        return true;
    }

    private void timeFlight() {
        double flat = to.subtract(f.position()).horizontalDistance();
        double speed = num("leap_speed", 0.85) * sizeFactor(0.7, 0.3);
        flight = Math.max(8, (int) Math.ceil(flat / Math.max(0.1, speed)));
    }

    /** Its collision box with its feet at {@code p}. */
    private AABB box(Vec3 p) {
        return f.getBoundingBox().move(p.subtract(f.position()));
    }

    /** Where it would stand near {@code c} (its box free, rock under it), up to 3 blocks up or 6 down, or null. */
    @Nullable
    private Vec3 ground(Vec3 c) {
        double y0 = Math.floor(c.y);
        for (int dy = 3; dy >= -6; dy--) {
            Vec3 p = new Vec3(c.x, y0 + dy, c.z);
            AABB b = box(p);
            if (f.level().noCollision(f, b.deflate(0.05)) && !f.level().noCollision(f, b.move(0, -0.3, 0).deflate(0.05, 0, 0.05))
                    && !f.level().containsAnyLiquid(b)) {
                return p;
            }
        }
        return null;
    }

    /**
     * Whether its box passes the arc from {@code a} to {@code b} without striking rock, trying higher arcs (sets
     * {@link #apex} to the first clear one). The ends are left out (it stands on rock there, or strikes the wall).
     */
    private boolean arcClear(Vec3 a, Vec3 b, boolean toWall) {
        double flat = b.subtract(a).horizontalDistance();
        double base = num("leap_apex", 2.5) * sizeFactor(0.6, 0.4) + num("leap_apex_per", 0.18) * flat;
        Vec3 savedFrom = from;
        from = a;
        Vec3 savedTo = to;
        double savedApex = apex;
        to = b;
        try {
            for (double k : new double[] {1, 1.6, 2.4}) {
                apex = base * k;
                boolean clear = true;
                int n = Math.max(8, (int) (flat / 1.5));
                double last = toWall ? 0.85 : 0.92;
                for (int i = 1; i < n && clear; i++) {
                    double u = i / (double) n;
                    if (u < 0.06 || u > last) {
                        continue;
                    }
                    clear = f.level().noCollision(f, box(arc(u)).deflate(0.15));
                }
                if (clear) {
                    return true;
                }
            }
            apex = savedApex;
            return false;
        } finally {
            from = savedFrom;
            to = savedTo;
        }
    }
}
