package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The ride into a Teselecta, and out: whoever is on it is lifted off their feet, shrinks and is drawn in through the
 * machine's eye, or the same backwards. It is a thing they ride, so their own view glides along with it, and both sides
 * work out where it is from its age alone. The light is drawn by {@code client/TeselectaClient}.
 */
public final class TractorBeam extends Entity {
    private static final EntityDataAccessor<Integer> MACHINE =
            SynchedEntityData.defineId(TractorBeam.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> OUT =
            SynchedEntityData.defineId(TractorBeam.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> LENGTH =
            SynchedEntityData.defineId(TractorBeam.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> GROUND =
            SynchedEntityData.defineId(TractorBeam.class, EntityDataSerializers.VECTOR3);

    /** Waiting to be put on a beam: just moved between worlds, which a client needs a moment for. */
    private record Waiting(LivingEntity who, Teselecta machine, Vec3 to, int[] tries) {}

    private static final List<Waiting> WAITING = new ArrayList<>();

    private int age;
    private float from = 1;
    private boolean done;
    @Nullable
    private Runnable then;

    public TractorBeam(EntityType<? extends TractorBeam> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(MACHINE, 0);
        builder.define(OUT, false);
        builder.define(LENGTH, 40);
        builder.define(GROUND, new Vector3f());
    }

    // ---- setting off

    /** Draws {@code who} in, from {@code scale} of their size; {@code then} runs once they are at the eye. */
    static boolean in(Teselecta m, LivingEntity who, float scale, Runnable then) {
        if (on(who) != null || who.level() != m.level()) {
            return false;
        }
        TractorBeam b = make(m, who.position(), false, TeselectaTuning.get().inside().beamIn());
        b.from = scale;
        b.then = then;
        who.stopRiding();
        if (!m.level().addFreshEntity(b) || !who.startRiding(b, true)) {
            b.discard();
            return false;
        }
        m.playSound(TeselectaSounds.TRACTOR.get(), 1, 1);
        return true;
    }

    /** Sets {@code who}, already in the machine's world and at its eye, down at {@code to}. */
    static void out(Teselecta m, LivingEntity who, Vec3 to) {
        Fleet.scale(who, least());
        WAITING.add(new Waiting(who, m, to, new int[1]));
    }

    private static TractorBeam make(Teselecta m, Vec3 ground, boolean out, int length) {
        TractorBeam b = new TractorBeam(TeselectaContent.TRACTOR.get(), m.level());
        b.entityData.set(MACHINE, m.getId());
        b.entityData.set(OUT, out);
        b.entityData.set(LENGTH, Math.max(1, length));
        b.entityData.set(GROUND, ground.toVector3f());
        b.setPos(out ? m.getEyePosition() : ground);
        return b;
    }

    static void tickWaiting() {
        for (Waiting w : List.copyOf(WAITING)) {
            boolean gone = w.who.isRemoved() || !w.who.isAlive()
                    || w.who instanceof ServerPlayer p && p.hasDisconnected();
            if (gone || w.machine.isRemoved() || w.who.level() != w.machine.level() || ++w.tries[0] > 40) {
                WAITING.remove(w);
                Fleet.scale(w.who, 1);
                if (!gone) {
                    w.who.teleportTo(w.to.x, w.to.y, w.to.z);
                }
            } else if (w.tries[0] > 2 || !(w.who instanceof ServerPlayer)) {
                TractorBeam b = make(w.machine, w.to, true, TeselectaTuning.get().inside().beamOut());
                if (w.machine.level().addFreshEntity(b) && w.who.startRiding(b, true)) {
                    WAITING.remove(w);
                    w.machine.playSound(TeselectaSounds.TRACTOR.get(), 1, 1.2F);
                } else {
                    b.discard();
                }
            }
        }
    }

    static void forgetRun() {
        WAITING.clear();
    }

    /** The beam {@code who} is on, or null. */
    @Nullable
    public static TractorBeam on(@Nullable Entity who) {
        return who != null && who.getVehicle() instanceof TractorBeam b ? b : null;
    }

    private static float least() {
        return (float) TeselectaTuning.get().weapons().shrinkTo();
    }

    // ---- where it is

    @Nullable
    public Teselecta machine() {
        return level().getEntity(entityData.get(MACHINE)) instanceof Teselecta m ? m : null;
    }

    public boolean outward() {
        return entityData.get(OUT);
    }

    /** How far through the ride, 0 to 1. */
    public float progress(float partial) {
        return Mth.clamp((age + partial) / entityData.get(LENGTH), 0, 1);
    }

    /** How far in: 0 on the ground at full size, 1 at the eye. */
    public float inward(float partial) {
        float f = progress(partial);
        return outward() ? 1 - f : f;
    }

    private static float smooth(float f) {
        float c = Mth.clamp(f, 0, 1);
        return c * c * (3 - 2 * c);
    }

    /** Up off the ground first, hanging there a moment, then a long curve in to the eye. */
    private Vec3 along(float in) {
        Vec3 ground = new Vec3(entityData.get(GROUND));
        Teselecta m = machine();
        Vec3 lifted = ground.add(0, 0.9 * smooth(in / 0.35F), 0);
        if (m == null) {
            return lifted;
        }
        Vec3 eye = m.getEyePosition();
        float s = smooth((in - 0.3F) / 0.7F);
        s *= s; // slowly at first, then all at once
        Vec3 over = lifted.add(eye).scale(0.5).add(0, 0.5 + 0.12 * lifted.distanceTo(eye), 0);
        return lifted.scale((1 - s) * (1 - s)).add(over.scale(2 * s * (1 - s))).add(eye.scale(s * s));
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        setPos(along(inward(0)));
        Entity who = getFirstPassenger();
        if (level().isClientSide) {
            // sparks don't shrink with them, and right before your own eyes they hide everything
            boolean own = who instanceof Player p && p.isLocalPlayer();
            if (who != null && !own && who.getBbHeight() > 0.6F) {
                for (int i = 0; i < 2; i++) {
                    level().addParticle(ParticleTypes.ELECTRIC_SPARK, who.getRandomX(0.7), who.getRandomY(),
                            who.getRandomZ(0.7), 0, 0.03, 0);
                }
            }
            return;
        }
        Teselecta m = machine();
        if (!(who instanceof LivingEntity l) || !l.isAlive()) {
            finish(null);
        } else if (m == null || m.offline()) {
            finish(l); // it lets go of them
        } else {
            if (m.aiFree()) {
                face(m, l);
            }
            Fleet.scale(l, Math.pow(least() / from, smooth(inward(0) * 1.1F)) * from);
            if (age >= entityData.get(LENGTH)) {
                if (outward()) {
                    Vec3 to = new Vec3(entityData.get(GROUND));
                    finish(l);
                    l.teleportTo(to.x, to.y, to.z);
                } else {
                    Runnable next = then;
                    finish(l);
                    if (next != null) {
                        next.run();
                    }
                }
            }
        }
    }

    /** It looks at whoever it has in its beam: the light comes from its eyes. */
    private static void face(Teselecta m, LivingEntity who) {
        Vec3 to = who.getEyePosition().subtract(m.getEyePosition());
        if (to.horizontalDistanceSqr() < 0.01) {
            return; // at the eye: no way to turn
        }
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
        m.setYRot(Mth.approachDegrees(m.getYRot(), yaw, 15));
        m.setYBodyRot(m.getYRot());
        m.setYHeadRot(Mth.approachDegrees(m.getYHeadRot(), yaw, 25));
        m.getLookControl().setLookAt(who, 25, 40);
    }

    /** Lets go: full size again, on their own feet. */
    private void finish(@Nullable LivingEntity who) {
        done = true;
        if (who != null) {
            who.stopRiding();
            Fleet.scale(who, 1);
            who.resetFallDistance();
        }
        discard();
    }

    /** Lets go of whoever is leaving the game. */
    static void abort(LivingEntity who) {
        TractorBeam b = on(who);
        if (b != null) {
            b.finish(who);
        }
        WAITING.removeIf(w -> w.who == who);
    }

    /** Nobody climbs off half way. */
    boolean holds() {
        return !done && !isRemoved();
    }

    // ---- being a ride

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        move.accept(passenger, getX(), getY(), getZ());
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public boolean dismountsUnderwater() {
        return false;
    }

    /** Both sides know the way; the server's word on it would only make it jerk. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {}

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
