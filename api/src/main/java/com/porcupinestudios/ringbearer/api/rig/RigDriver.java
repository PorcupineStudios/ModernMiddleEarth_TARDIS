package com.porcupinestudios.ringbearer.api.rig;

import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.entity.PartEntity;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Runs a mob's procedural rig ({@code data/<ns>/rig/*.json}): legs placed on the real ground by IK, the body tilting
 * to fit them, chains lagging, keyframed actions, flinches, hiding as blocks, sitting, hitboxes per body part, and
 * footfalls. Both sides tick it from the same inputs. A mob uses it by implementing {@link RigHost}, holding one of
 * these, and forwarding:
 * <ul>
 * <li>its constructor: {@code setId(ENTITY_COUNTER.getAndAdd(RigDriver.MAX_PARTS + 1) + 1)} after making the driver
 * (part ids are reserved up front, as the Ender Dragon does); {@code setId} calls {@link #setIds};</li>
 * <li>{@code isMultipartEntity} (true while it has a rig) and {@code getParts} ({@link #parts});</li>
 * <li>{@code tick} (after super) to {@link #tick}; {@code getDefaultDimensions} through {@link #dimensions};
 * {@code getBoundingBoxForCulling} through {@link #cullingBox}; {@code isPushable} and {@code knockback} through
 * {@link #still}; {@code canCollideWith} through {@link #ownPart}.</li>
 * </ul>
 * Drawn by {@code client/rig/RigRenderer}. Moved here from the LOTR port (2026-12-05) so every mod's big creatures
 * share it.
 */
public final class RigDriver {
    /** Hitbox slots every rigged mob has. */
    public static final int MAX_PARTS = 96;
    /** The share of the hide that is the crouch (the rest is the settle into blocks). */
    public static final float CROUCH = 0.8f;
    /** Synced state: which action plays (index + 1, 0 none), a counter that restarts it, the yaw it holds. */
    public static final String ACTION = "rig_action";
    public static final String ACTION_N = "rig_action_n";
    public static final String ACTION_YAW = "rig_action_yaw";
    /** Synced state: the bone recoiling from a hit (index + 1) and a counter that restarts the recoil. */
    public static final String FLINCH = "rig_flinch";
    public static final String FLINCH_N = "rig_flinch_n";
    /** Synced state: hidden as blocks. */
    public static final String HIDDEN = "rig_hidden";
    /** Synced state names for the seat. */
    public static final String SEATED = "rig_seated";
    public static final String SEAT_YAW = "rig_seat_yaw";
    /** Synced state: the stance it stands in (index + 1, 0 none: every leg walks). */
    public static final String STANCE = "rig_stance";

    /** Client hook for footfalls and action cues (sound, dust, camera shake); set by {@code RigRenderer}. */
    public static Consumer<Footfall> clientFootfall = f -> { };

    /** A foot landing (leg -1: an action's cue), for the client's effects. */
    public record Footfall(Mob mob, int leg, double x, double y, double z, float heavy, float scale) {}

    private final Mob mob;
    private final RigHost host;
    private final RigPart[] parts = new RigPart[MAX_PARTS];
    @Nullable
    private RigSkeleton skeleton;
    @Nullable
    private RigState state;
    @Nullable
    private RigPose pose;
    @Nullable
    private RigPose renderPose;
    private final RigState.Body body = new RigState.Body();
    private boolean looked;
    private int idle;
    private boolean wasHidden;
    private float hideNow;
    private float hidePrev;
    private float sitNow;
    private float sitPrev;
    private int actionIdx = -1;
    private int actionStart;
    /** Stance poses eased in, last tick and this (by stance index). */
    private float[] stancePrev;
    private float[] stanceNow;
    /** The tick it froze at (-1 not frozen): its sways and actions stop there. */
    private int frozenAt = -1;
    private float actionSeq;
    private int flinchBone = -1;
    private int flinchStart;
    private float flinchSeq;
    @Nullable
    private String lastPartHit;
    private int lastPartHitTick;

    /** The real ground and walls round the mob, for its feet. */
    private final RigState.Ground ground = new RigState.Ground() {
        @Override
        public double height(double x, double z, double top, double bottom) {
            return groundHeight(x, z, top, bottom);
        }

        @Override
        public double wall(double x, double y, double z, double dx, double dz, double max) {
            return wallDistance(x, y, z, dx, dz, max);
        }

        @Override
        public boolean solid(double x, double y, double z) {
            BlockPos pos = BlockPos.containing(x, y, z);
            BlockState s = mob.level().getBlockState(pos);
            if (s.isAir()) {
                return false;
            }
            VoxelShape shape = s.getCollisionShape(mob.level(), pos);
            return !shape.isEmpty() && shape.bounds().move(pos).contains(x, y, z);
        }
    };

    public <T extends Mob & RigHost> RigDriver(T mob) {
        this.mob = mob;
        this.host = mob;
        for (int i = 0; i < MAX_PARTS; i++) {
            parts[i] = new RigPart(mob);
        }
    }

    public Mob mob() {
        return mob;
    }

    /** The part entities' ids follow the mob's ({@code setId}). */
    public void setIds(int id) {
        for (int i = 0; i < MAX_PARTS; i++) {
            if (parts[i] != null) {
                parts[i].setId(id + i + 1);
            }
        }
    }

    public PartEntity<?>[] parts() {
        return parts;
    }

    /** The rig on this side; the state is rebuilt when the rig reloads or the mob starts or stops using one. */
    @Nullable
    public RigSkeleton skeleton() {
        RigSkeleton now = host.findRig();
        if (now != skeleton || !looked) {
            looked = true;
            skeleton = now;
            state = now == null ? null : new RigState(now);
            pose = now == null ? null : new RigPose(now);
            renderPose = now == null ? null : new RigPose(now);
            for (int i = 0; i < MAX_PARTS; i++) {
                if (now != null && i < now.parts.length) {
                    RigSkeleton.Part p = now.parts[i];
                    parts[i].configure(true, p.name(), p.width(), p.height(), p.damage(), p.solid());
                } else {
                    parts[i].configure(false, "", 0.1f, 0.1f, 0, false);
                }
            }
            mob.refreshDimensions();
        }
        return skeleton;
    }

    @Nullable
    public RigState rigState() {
        skeleton();
        return state;
    }

    /** A pose for drawing (client), separate from the one the hitboxes use. */
    @Nullable
    public RigPose renderPose() {
        skeleton();
        return renderPose;
    }

    /** How far ahead of the mob's middle its head reaches at rest, blocks (0 before the rig loads). */
    public double frontReach() {
        RigSkeleton sk = skeleton();
        return sk == null ? 0 : sk.front * scale();
    }

    /**
     * How far its jaws reach ahead of its tilt centre (the point its pitch and roll turn about), blocks; 0 without a
     * rig.
     */
    public double reachFromCentre() {
        RigSkeleton sk = skeleton();
        return sk == null ? 0 : (sk.front - sk.tiltCentre.z) * scale();
    }

    /**
     * Where its front-most part (its jaws) would be reared {@code pitch} degrees nose up about its tilt centre:
     * {blocks ahead of its feet, blocks over them}; {0, 0} without a rig. For checking there is room to rear or turn.
     */
    public double[] jawsAt(double pitch) {
        RigSkeleton sk = skeleton();
        if (sk == null) {
            return new double[2];
        }
        Vector3f front = sk.pivot[0];
        for (Vector3f p : sk.pivot) {
            if (p.z > front.z) {
                front = p;
            }
        }
        double s = scale();
        double fz = (front.z - sk.tiltCentre.z) * s;
        double fy = (front.y - sk.tiltCentre.y) * s;
        double r = Math.toRadians(pitch);
        return new double[] {fz * Math.cos(r) - fy * Math.sin(r), sk.tiltCentre.y * s + fz * Math.sin(r) + fy * Math.cos(r)};
    }

    /** How high its highest part (the head, usually) stands over its feet at rest, blocks; 0 without a rig. */
    public double headroom() {
        RigSkeleton sk = skeleton();
        return sk == null ? 0 : sk.top * scale();
    }

    /** How far ahead of its feet its tilt centre is, blocks; 0 without a rig. */
    public double centreAhead() {
        RigSkeleton sk = skeleton();
        return sk == null ? 0 : sk.tiltCentre.z * scale();
    }

    /** How high its tilt centre is over its feet standing level, blocks; 0 without a rig. */
    public double centreHeight() {
        RigSkeleton sk = skeleton();
        return sk == null ? 0 : sk.tiltCentre.y * scale();
    }

    /** The creature's size on its rig: the rig's scale, times its scale state, times the mob's own scale. */
    public float scale() {
        RigSkeleton sk = skeleton;
        if (sk == null) {
            return 1;
        }
        float s = sk.def.scale();
        if (sk.def.scaleState().isPresent()) {
            float v = host.rigState(sk.def.scaleState().get());
            s *= v > 0 ? v : 1;
        }
        return s * mob.getScale();
    }

    // ---------------------------------------------------------------- stances

    /** Stands in the rig's stance {@code name} ({@link RigDef.Stance}), or with every leg walking for null (server). */
    public void setStance(@Nullable String name) {
        RigSkeleton sk = skeleton();
        int s = sk == null || name == null ? -1 : sk.stance(name);
        host.setRigState(STANCE, s + 1);
    }

    /** The stance it stands in, or null. */
    @Nullable
    public String stance() {
        RigSkeleton sk = skeleton();
        int s = (int) host.rigState(STANCE) - 1;
        return sk == null || s < 0 || s >= sk.stanceNames.length ? null : sk.stanceNames[s];
    }

    /** Each stance's pose eased toward in (1) or out (0), a tick at a time. */
    private void stanceTick(RigSkeleton sk) {
        int n = sk.stanceNames.length;
        if (n == 0) {
            return;
        }
        if (stanceNow == null || stanceNow.length != n) {
            stanceNow = new float[n];
            stancePrev = new float[n];
            body.stanceBlend = new float[n];
        }
        int cur = (int) host.rigState(STANCE) - 1;
        for (int s = 0; s < n; s++) {
            stancePrev[s] = stanceNow[s];
            float step = 1f / sk.stanceTicks[s];
            stanceNow[s] = s == cur ? Math.min(1, stanceNow[s] + step) : Math.max(0, stanceNow[s] - step);
            if (mob.tickCount <= 1) {
                stancePrev[s] = stanceNow[s] = s == cur ? 1 : 0;
            }
        }
    }

    // ---------------------------------------------------------------- frozen

    /**
     * Frozen (a variant that freezes the mob, {@code MobVariant.Behaviour.frozen}: a crystal shell): its rig stops
     * where it is: no steps, sways, actions or chains, the same pose every frame.
     */
    public boolean frozen() {
        return com.porcupinestudios.ringbearer.api.variant.MobVariants.get(mob).frozen();
    }

    /** Fills the rig's inputs from the mob, positions and turns interpolated by {@code partial}. */
    public RigState.Body body(float partial) {
        boolean frozen = frozen();
        if (frozen) {
            if (frozenAt < 0) {
                frozenAt = mob.tickCount;
            }
            partial = 1; // the last tick's pose, every frame: no flicker between it and the one before
        } else {
            frozenAt = -1;
        }
        int now = frozen ? frozenAt : mob.tickCount;
        RigState.Body b = body;
        b.x = Mth.lerp(partial, mob.xo, mob.getX());
        b.y = Mth.lerp(partial, mob.yo, mob.getY());
        b.z = Mth.lerp(partial, mob.zo, mob.getZ());
        b.yaw = Mth.rotLerp(partial, mob.yBodyRotO, mob.yBodyRot);
        b.vx = mob.getX() - mob.xo;
        b.vz = mob.getZ() - mob.zo;
        b.scale = scale();
        b.walk = Math.min(1, mob.walkAnimation.speed(partial));
        b.headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, mob.yHeadRotO, mob.yHeadRot) - b.yaw);
        b.headPitch = mob.getViewXRot(partial);
        b.age = now + partial;
        float[] tilt = host.rigTilt(partial);
        b.tiltPitch = tilt == null ? 0 : (float) Math.toRadians(tilt[0]);
        b.tiltRoll = tilt == null || tilt.length < 2 ? 0 : (float) Math.toRadians(tilt[1]);
        float u = hideProgress(partial);
        b.hide = u <= 0 ? 0 : smooth(Math.min(1, u / CROUCH));
        b.airborne = !mob.onGround() && !mob.isInWater() && !mob.onClimbable() && mob.getDeltaMovement().y < -0.2;
        b.sit = sitProgress(partial);
        if (b.sit > 0) {
            b.airborne = false;
        }
        b.action = actionIdx;
        b.actionTime = Math.max(0, now - actionStart + partial);
        b.flinchBone = flinchBone;
        b.flinchTime = Math.max(0, now - flinchStart + partial);
        RigSkeleton sk = skeleton;
        b.stance = sk == null ? -1 : (int) host.rigState(STANCE) - 1;
        if (b.stanceBlend != null && stanceNow != null) {
            for (int s = 0; s < b.stanceBlend.length; s++) {
                b.stanceBlend[s] = Mth.lerp(partial, stancePrev[s], stanceNow[s]);
            }
        }
        return b;
    }

    // ---------------------------------------------------------------- actions and flinches

    /**
     * Plays one of the rig's actions by name from now, on both sides (server only); a locked action holds the body
     * facing {@code yaw}. Returns its length in ticks, or -1 if the rig has no such action.
     */
    public int playAction(String name, float yaw) {
        RigSkeleton sk = skeleton();
        int a = sk == null ? -1 : sk.action(name);
        if (a < 0 || mob.level().isClientSide) {
            return -1;
        }
        host.setRigState(ACTION_YAW, yaw);
        host.setRigState(ACTION, a + 1);
        host.setRigState(ACTION_N, host.rigState(ACTION_N) + 1);
        actionTick(sk);
        return sk.actions[a].ticks();
    }

    /** Stops the action playing (it snaps back). */
    public void stopAction() {
        host.setRigState(ACTION, 0);
        host.setRigState(ACTION_N, host.rigState(ACTION_N) + 1);
    }

    @Nullable
    public String action() {
        RigSkeleton sk = skeleton();
        return sk == null || actionIdx < 0 || actionIdx >= sk.actions.length ? null : sk.actions[actionIdx].name();
    }

    public int actionTicks() {
        return mob.tickCount - actionStart;
    }

    /** The part last hit, or null if none in {@code within} ticks. */
    @Nullable
    public String lastPartHit(int within) {
        return lastPartHit != null && mob.tickCount - lastPartHitTick <= within ? lastPartHit : null;
    }

    private void actionTick(RigSkeleton sk) {
        float n = host.rigState(ACTION_N);
        if (n != actionSeq) {
            actionSeq = n;
            int a = (int) host.rigState(ACTION) - 1;
            actionIdx = a >= 0 && a < sk.actions.length ? a : -1;
            actionStart = mob.tickCount;
        }
        if (actionIdx >= 0) {
            RigSkeleton.Action act = sk.actions[actionIdx];
            int t = mob.tickCount - actionStart;
            if (t > act.ticks()) {
                actionIdx = -1;
            } else {
                if (act.lock()) {
                    float yaw = host.rigState(ACTION_YAW);
                    mob.setYRot(yaw);
                    mob.setYBodyRot(yaw);
                    mob.yBodyRotO = yaw;
                    mob.yRotO = yaw;
                }
                if (mob.level().isClientSide) {
                    for (int c = 0; c < act.cueTimes().length; c++) {
                        if (act.cueTimes()[c] > t - 1 && act.cueTimes()[c] <= t) {
                            RigState.Body b = body(1f);
                            Vector3d w = RigState.toWorld(b).transformPosition(new Vector3d(act.cueAt()[c].x,
                                    act.cueAt()[c].y, act.cueAt()[c].z));
                            clientFootfall.accept(new Footfall(mob, -1, w.x, w.y, w.z, act.cueShake()[c], b.scale));
                        }
                    }
                }
            }
        }
        float f = host.rigState(FLINCH_N);
        if (f != flinchSeq) {
            flinchSeq = f;
            flinchBone = (int) host.rigState(FLINCH) - 1;
            flinchStart = mob.tickCount;
        }
    }

    // ---------------------------------------------------------------- severed limbs

    /** How many limbs can be cut (synced slots in the host's rig state). */
    public static final int MAX_CUTS = 24;

    /**
     * Cuts a bone off, with everything that hangs from it (server; synced): it is no longer drawn, its parts' boxes
     * go, and a leg that loses its upper or lower bone stops walking (its stump tucks under the hip). False if the
     * rig has no such bone, it is cut already or every slot is used.
     */
    public boolean sever(String bone) {
        RigSkeleton sk = skeleton();
        int b = sk == null ? -1 : sk.bone(bone);
        if (b < 0 || mob.level().isClientSide) {
            return false;
        }
        for (int k = 0; k < MAX_CUTS; k++) {
            int at = (int) host.rigState("cut" + k) - 1;
            if (at == b) {
                return false;
            }
            if (at < 0) {
                host.setRigState("cut" + k, b + 1);
                cutTick(sk);
                return true;
            }
        }
        return false;
    }

    /** Whether a bone is cut off (it or a bone it hangs from was severed). */
    public boolean severed(String bone) {
        RigSkeleton sk = skeleton();
        int b = sk == null ? -1 : sk.bone(bone);
        return b >= 0 && state != null && state.cut[b];
    }

    /** The bones severed, by name, in the order they were cut. */
    public java.util.List<String> severedBones() {
        java.util.List<String> out = new java.util.ArrayList<>();
        RigSkeleton sk = skeleton();
        for (int k = 0; sk != null && k < MAX_CUTS; k++) {
            int at = (int) host.rigState("cut" + k) - 1;
            if (at < 0 || at >= sk.count) {
                break;
            }
            out.add(sk.names[at]);
        }
        return out;
    }

    /** Every limb grows back (server; synced). */
    public void mendAll() {
        for (int k = 0; k < MAX_CUTS; k++) {
            host.setRigState("cut" + k, 0);
        }
    }

    /** The state's cut bones from the synced slots (both sides). */
    private void cutTick(RigSkeleton sk) {
        if (state == null) {
            return;
        }
        java.util.Arrays.fill(state.cut, false);
        for (int k = 0; k < MAX_CUTS; k++) {
            int at = (int) host.rigState("cut" + k) - 1;
            if (at < 0) {
                break;
            }
            if (at < sk.count) {
                state.setCut(at, true);
            }
        }
    }

    /** Where a point of a bone is in the world now (model pixels, absolute at rest), from the last posed tick. */
    public Vec3 bonePoint(String bone, float x, float y, float z) {
        RigSkeleton sk = skeleton();
        int b = sk == null ? -1 : sk.bone(bone);
        if (b < 0 || pose == null) {
            return mob.position();
        }
        Vector3f local = RigSkeleton.point(java.util.List.of(x, y, z)).sub(sk.pivot[b]);
        Vector3f c = pose.point(b, local);
        Vector3d w = RigState.toWorld(body(1f)).transformPosition(new Vector3d(c.x, c.y, c.z));
        return new Vec3(w.x, w.y, w.z);
    }

    // ---------------------------------------------------------------- the tick

    /** Call from the mob's {@code tick}, after super. */
    public void tick() {
        RigSkeleton sk = skeleton();
        if (sk == null || state == null) {
            return;
        }
        if (frozen()) {
            // held as it was: the parts keep their places, nothing else moves
            mob.getNavigation().stop();
            mob.setDeltaMovement(new Vec3(0, Math.min(0, mob.getDeltaMovement().y), 0));
            return;
        }
        if (sk.def.hide().isPresent()) {
            hideTick(sk.def.hide().get());
        }
        seatTick(sk.def.seat().orElse(null));
        stanceTick(sk);
        actionTick(sk);
        cutTick(sk);
        RigState.Body b = body(1f);
        RigDef.Gait gait = sk.def.gait();
        state.tick(b, ground, (leg, x, y, z) -> landed(gait, leg, x, y, z, b.scale));
        if (!mob.isAlive() || sk.parts.length == 0) {
            return;
        }
        if (asBlocks()) {
            for (int i = 0; i < sk.parts.length && i < MAX_PARTS; i++) {
                parts[i].configure(false, sk.parts[i].name(), 0.1f, 0.1f, 0, false);
                parts[i].follow(mob.getX(), mob.getY(), mob.getZ());
            }
            return;
        }
        pose.pose(state, b, 1f, hasLegParts(sk));
        Matrix4d world = RigState.toWorld(b);
        for (int i = 0; i < sk.parts.length && i < MAX_PARTS; i++) {
            RigSkeleton.Part p = sk.parts[i];
            Vector3f c = pose.point(p.bone(), p.local());
            Vector3d w = world.transformPosition(new Vector3d(c.x, c.y, c.z));
            // a severed limb's box goes with it
            parts[i].configure(!state.cut[p.bone()], p.name(), p.width() * b.scale, p.height() * b.scale, p.damage(),
                    p.solid());
            parts[i].follow(w.x, w.y, w.z);
        }
    }

    // ---------------------------------------------------------------- hiding as blocks

    public boolean hidden() {
        return host.rigState(HIDDEN) > 0.5f;
    }

    public float hideProgress(float partial) {
        return Mth.lerp(partial, hidePrev, hideNow);
    }

    /** Fully hidden: drawn only as blocks, no part hitboxes. */
    public boolean asBlocks() {
        return hideNow >= 1f;
    }

    private void hideTick(RigDef.Hide hide) {
        if (mob.tickCount <= 1 && hidden()) {
            hideNow = 1;
        }
        hidePrev = hideNow;
        float step = 1f / Math.max(1, hide.ticks());
        boolean blocksBefore = hideNow >= 1;
        hideNow = hidden() ? Math.min(1, hideNow + step) : Math.max(0, hideNow - step);
        if (blocksBefore != (hideNow >= 1)) {
            mob.refreshDimensions();
        }
        if (mob.level().isClientSide) {
            boolean settled = hideNow >= CROUCH;
            if (settled != wasHidden && mob.tickCount > 1) {
                BlockState s = block(hide.block());
                double r = mob.getBbWidth() * 0.6;
                for (int i = 0; i < 40; i++) {
                    mob.level().addParticle(new net.minecraft.core.particles.BlockParticleOption(
                            net.minecraft.core.particles.ParticleTypes.BLOCK, s),
                            mob.getX() + (mob.getRandom().nextDouble() - 0.5) * 2 * r,
                            mob.getY() + mob.getRandom().nextDouble() * mob.getBbHeight(),
                            mob.getZ() + (mob.getRandom().nextDouble() - 0.5) * 2 * r, 0, 0.1, 0);
                }
            }
            wasHidden = settled;
            return;
        }
        if (!host.rigAutoHide()) {
            idle = 0;
        } else {
            autoHide(hide);
        }
        if (hidden() || hideNow > 0) {
            mob.getNavigation().stop();
            mob.setDeltaMovement(new Vec3(0, mob.getDeltaMovement().y, 0));
            float yaw = Math.round(mob.getYRot() / 90f) * 90f;
            mob.setYRot(yaw);
            mob.setYBodyRot(yaw);
            mob.yBodyRotO = yaw;
            mob.setYHeadRot(yaw);
            mob.yHeadRotO = yaw;
        }
    }

    /** Hides with nothing to fight for {@code settle} ticks; wakes when a target comes near or it is hurt. */
    private void autoHide(RigDef.Hide hide) {
        LivingEntity target = mob.getTarget();
        boolean near = target != null && target.isAlive() && mob.distanceTo(target) <= hide.wake();
        boolean hurtLately = mob.getLastHurtByMob() != null
                && mob.tickCount - mob.getLastHurtByMobTimestamp() < hide.settle();
        if (near || hurtLately) {
            idle = 0;
            host.setRigState(HIDDEN, 0f);
        } else {
            if (target == null || !target.isAlive()) {
                idle++;
            }
            if (!hidden() && idle >= hide.settle() && mob.onGround() && hideNow <= 0) {
                float yaw = Math.round(mob.getYRot() / 90f) * 90f;
                mob.moveTo(Mth.floor(mob.getX()) + 0.5, mob.getY(), Mth.floor(mob.getZ()) + 0.5, yaw, 0);
                mob.setYBodyRot(yaw);
                mob.yBodyRotO = yaw;
                mob.setYHeadRot(yaw);
                host.setRigState(HIDDEN, 1f);
            }
        }
    }

    /** Hides it as blocks now (true) or wakes it (false), for a mob that hides on cue ({@link RigHost#rigAutoHide}). */
    public void setHidden(boolean hide) {
        if (hide && !hidden()) {
            float yaw = Math.round(mob.getYRot() / 90f) * 90f;
            mob.moveTo(Mth.floor(mob.getX()) + 0.5, mob.getY(), Mth.floor(mob.getZ()) + 0.5, yaw, 0);
            mob.setYBodyRot(yaw);
            mob.yBodyRotO = yaw;
            mob.setYHeadRot(yaw);
        }
        host.setRigState(HIDDEN, hide ? 1f : 0f);
    }

    // ---------------------------------------------------------------- sitting

    public boolean seated() {
        return host.rigState(SEATED) > 0.5f;
    }

    /** Sits down (true) or gets up (false), facing {@code yaw} while it sits (server). */
    public void setSeated(boolean sit, float yaw) {
        if (sit) {
            host.setRigState(SEAT_YAW, yaw);
        }
        host.setRigState(SEATED, sit ? 1f : 0f);
    }

    public float sitProgress(float partial) {
        return Mth.lerp(partial, sitPrev, sitNow);
    }

    private void seatTick(@Nullable RigDef.Seat seat) {
        if (mob.tickCount <= 1 && seated()) {
            sitNow = 1;
            sitPrev = 1;
        }
        sitPrev = sitNow;
        float step = 1f / Math.max(1, seat == null ? 1 : seat.ticks());
        sitNow = seated() ? Math.min(1, sitNow + step) : Math.max(0, sitNow - step);
        if (sitNow <= 0 && sitPrev <= 0) {
            return;
        }
        float yaw = host.rigState(SEAT_YAW);
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.yBodyRotO = yaw;
        mob.yRotO = yaw;
        if (!mob.level().isClientSide) {
            mob.getNavigation().stop();
            mob.setDeltaMovement(new Vec3(0, Math.min(0, mob.getDeltaMovement().y), 0));
        }
    }

    // ---------------------------------------------------------------- forwarded from the mob

    /** Hiding or sitting: it holds still (the mob isn't pushed or knocked back while this is true). */
    public boolean still() {
        return hideNow > 0 || sitNow > 0;
    }

    /** Whether another entity is one of this mob's own parts (it never collides with those). */
    public boolean ownPart(Entity other) {
        return other instanceof RigPart p && p.getParent() == mob;
    }

    /** The mob's size grown by the rig's scale, and as low as its pile of blocks while hidden. */
    public EntityDimensions dimensions(EntityDimensions base) {
        RigSkeleton sk = skeleton();
        if (sk == null) {
            return base;
        }
        EntityDimensions d = base.scale(sk.def.scale());
        if (hideNow >= 1 && sk.voxels().cells.length > 0) {
            int top = 0;
            for (int[] c : sk.voxels().cells) {
                top = Math.max(top, c[1] + 1);
            }
            d = EntityDimensions.scalable(d.width(), Math.min(d.height(), top));
        }
        return d;
    }

    /** The culling box grown by how far the rig reaches. */
    public AABB cullingBox(AABB box) {
        RigSkeleton sk = skeleton;
        return sk == null ? box : box.inflate(sk.reach * scale());
    }

    /** A hit on one of its parts: the part's factor is already applied. The part's bone flinches. */
    public boolean hurtPart(RigPart part, DamageSource source, float amount) {
        lastPartHit = part.partName();
        lastPartHitTick = mob.tickCount;
        boolean hurt = mob.hurt(source, amount);
        RigSkeleton sk = skeleton();
        if (hurt && sk != null && sk.flinchTicks > 0 && !mob.level().isClientSide) {
            for (RigSkeleton.Part p : sk.parts) {
                if (p.name().equals(part.partName())) {
                    host.setRigState(FLINCH, p.bone() + 1);
                    host.setRigState(FLINCH_N, host.rigState(FLINCH_N) + 1);
                    break;
                }
            }
        }
        return hurt;
    }

    /** A block by id; stone if there is none of that name. */
    public static BlockState block(String id) {
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(id);
        return rl == null ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(rl)
                        .orElse(net.minecraft.world.level.block.Blocks.STONE).defaultBlockState();
    }

    private static boolean hasLegParts(RigSkeleton sk) {
        for (RigSkeleton.Part p : sk.parts) {
            for (RigSkeleton.Leg l : sk.legs) {
                if (p.bone() == l.upper() || p.bone() == l.lower()) {
                    return true;
                }
            }
        }
        return false;
    }

    private void landed(RigDef.Gait gait, int leg, double x, double y, double z, float scale) {
        if (mob.level().isClientSide) {
            clientFootfall.accept(new Footfall(mob, leg, x, y, z, gait.heavy(), scale));
            return;
        }
        if (gait.stomp() > 0 && mob.isAlive()) {
            double r = 0.35 * scale;
            AABB box = new AABB(x - r, y - 0.1, z - r, x + r, y + 0.6 * scale, z + r);
            for (LivingEntity e : mob.level().getEntitiesOfClass(LivingEntity.class, box,
                    e -> e != mob && e.isAlive() && !host.rigAlly(e) && e.getBbHeight() < mob.getBbHeight())) {
                e.hurt(mob.damageSources().mobAttack(mob), gait.stomp());
            }
        }
    }

    /**
     * How far along a level direction from a point the first block with a collision shape is (to the block's near
     * face, stepped a quarter block at a time), up to {@code max}; NaN if none.
     */
    public double wallDistance(double x, double y, double z, double dx, double dz, double max) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-6) {
            return Double.NaN;
        }
        dx /= len;
        dz /= len;
        for (double d = 0.25; d <= max; d += 0.25) {
            pos.set(Mth.floor(x + dx * d), Mth.floor(y), Mth.floor(z + dz * d));
            BlockState s = mob.level().getBlockState(pos);
            if (!s.isAir() && !s.getCollisionShape(mob.level(), pos).isEmpty()) {
                return Math.max(0, d - 0.2);
            }
        }
        return Double.NaN;
    }

    /** The top of the highest collision shape in a column between two heights; NaN if none. */
    public double groundHeight(double x, double z, double top, double bottom) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        for (int y = Mth.floor(top); y >= Mth.floor(bottom); y--) {
            pos.set(bx, y, bz);
            BlockState s = mob.level().getBlockState(pos);
            if (s.isAir()) {
                continue;
            }
            VoxelShape shape = s.getCollisionShape(mob.level(), pos);
            if (!shape.isEmpty()) {
                double h = y + shape.max(Direction.Axis.Y);
                if (h <= top + 0.01) {
                    return h;
                }
            }
        }
        return Double.NaN;
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }
}
