package com.porcupinestudios.lotrport.npc;

import com.porcupinestudios.lotrport.rig.RigDef;
import com.porcupinestudios.lotrport.rig.RigPart;
import com.porcupinestudios.lotrport.rig.RigPose;
import com.porcupinestudios.lotrport.rig.RigSkeleton;
import com.porcupinestudios.lotrport.rig.RigState;
import com.porcupinestudios.lotrport.rig.Rigs;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.entity.PartEntity;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * An NPC drawn on a procedural rig ({@code rig/}): legs placed on the real ground by IK, the body tilting to fit them,
 * and hitboxes per body part. It is a {@link LotrNpc} in every other way (type, faction, behaviours, AI); spawns of an
 * NPC type named by a rig file become this entity ({@link LotrNpc#entityTypeFor}). Both sides tick the rig.
 */
public class RiggedNpc extends LotrNpc {
    /** Hitbox slots every rigged NPC has (part entity ids are reserved up front, as the Ender Dragon does). */
    public static final int MAX_PARTS = 12;
    /** Client hook for footfalls (sound, dust, camera shake); set by client setup. */
    public static Consumer<Footfall> clientFootfall = f -> { };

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
    /** Ticks since it last had something to fight (server; hiding creatures hide again after the rig's settle). */
    private int idle;
    private boolean wasHidden;
    private float hideNow;
    private float hidePrev;
    private float sitNow;
    private float sitPrev;
    private int actionIdx = -1;
    private int actionStart;
    private float actionSeq;
    private int flinchBone = -1;
    private int flinchStart;
    private float flinchSeq;
    @Nullable
    private String lastPartHit;
    private int lastPartHitTick;

    /** A foot landing, for the client's effects. */
    public record Footfall(RiggedNpc npc, int leg, double x, double y, double z, float heavy, float scale) {}

    public RiggedNpc(EntityType<? extends RiggedNpc> type, Level level) {
        super(type, level);
        for (int i = 0; i < MAX_PARTS; i++) {
            parts[i] = new RigPart(this);
        }
        setId(ENTITY_COUNTER.getAndAdd(MAX_PARTS + 1) + 1);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < MAX_PARTS; i++) {
            if (parts[i] != null) {
                parts[i].setId(id + i + 1);
            }
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return parts;
    }

    /** The rig for this NPC's type on this side; rebuilt state when the rig reloads. */
    @Nullable
    public RigSkeleton skeleton() {
        RigSkeleton now = Rigs.forType(level(), typeId());
        if (now != skeleton) {
            skeleton = now;
            state = now == null ? null : new RigState(now);
            pose = now == null ? null : new RigPose(now);
            renderPose = now == null ? null : new RigPose(now);
            if (now != null) {
                for (int i = 0; i < MAX_PARTS; i++) {
                    if (i < now.parts.length) {
                        RigSkeleton.Part p = now.parts[i];
                        parts[i].configure(true, p.name(), p.width(), p.height(), p.damage(), p.solid());
                    } else {
                        parts[i].configure(false, "", 0.1f, 0.1f, 0, false);
                    }
                }
            }
            refreshDimensions();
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

    /** The creature's size on its rig: the rig's scale times its scale state (a spider's size roll). */
    public float rigScale() {
        RigSkeleton sk = skeleton;
        if (sk == null) {
            return 1;
        }
        float s = sk.def.scale();
        if (sk.def.scaleState().isPresent()) {
            float v = state(sk.def.scaleState().get());
            s *= v > 0 ? v : 1;
        }
        return s;
    }

    /** Fills the rig's inputs from this entity, positions and turns interpolated by {@code partial}. */
    public RigState.Body body(float partial) {
        RigState.Body b = body;
        b.x = Mth.lerp(partial, xo, getX());
        b.y = Mth.lerp(partial, yo, getY());
        b.z = Mth.lerp(partial, zo, getZ());
        b.yaw = Mth.rotLerp(partial, yBodyRotO, yBodyRot);
        b.vx = getX() - xo;
        b.vz = getZ() - zo;
        b.scale = rigScale();
        b.walk = Math.min(1, walkAnimation.speed(partial));
        b.headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, yHeadRotO, yHeadRot) - b.yaw);
        b.headPitch = getViewXRot(partial);
        b.age = tickCount + partial;
        float u = hideProgress(partial);
        b.hide = u <= 0 ? 0 : smooth(Math.min(1, u / CROUCH));
        b.airborne = !onGround() && !isInWater() && !onClimbable() && getDeltaMovement().y < -0.2;
        b.sit = sitProgress(partial);
        if (b.sit > 0) {
            b.airborne = false;
        }
        b.action = actionIdx;
        b.actionTime = Math.max(0, tickCount - actionStart + partial);
        b.flinchBone = flinchBone;
        b.flinchTime = Math.max(0, tickCount - flinchStart + partial);
        return b;
    }

    // ---------------------------------------------------------------- actions (keyframed moves) and flinches

    /** Synced state: which action plays (index + 1, 0 none), a counter that restarts it, the yaw it holds. */
    public static final String ACTION = "rig_action";
    public static final String ACTION_N = "rig_action_n";
    public static final String ACTION_YAW = "rig_action_yaw";
    /** Synced state: the bone recoiling from a hit (index + 1) and a counter that restarts the recoil. */
    public static final String FLINCH = "rig_flinch";
    public static final String FLINCH_N = "rig_flinch_n";

    /**
     * Plays one of the rig's actions by name from now, on both sides (server only); a locked action holds the body
     * facing {@code yaw}. Returns its length in ticks, or -1 if the rig has no such action.
     */
    public int playAction(String name, float yaw) {
        RigSkeleton sk = skeleton();
        int a = sk == null ? -1 : sk.action(name);
        if (a < 0 || level().isClientSide) {
            return -1;
        }
        setState(ACTION_YAW, yaw);
        setState(ACTION, a + 1);
        setState(ACTION_N, state(ACTION_N) + 1);
        actionTick(sk); // start it this tick here too
        return sk.actions[a].ticks();
    }

    /** Stops the action playing (it snaps back; for a fight that ends mid-swing). */
    public void stopAction() {
        setState(ACTION, 0);
        setState(ACTION_N, state(ACTION_N) + 1);
    }

    /** The action playing now, or null. */
    @Nullable
    public String action() {
        RigSkeleton sk = skeleton();
        return sk == null || actionIdx < 0 || actionIdx >= sk.actions.length ? null : sk.actions[actionIdx].name();
    }

    /** Ticks into the action playing. */
    public int actionTicks() {
        return tickCount - actionStart;
    }

    /** The part last hit and how many ticks ago (for a boss's weak spots), or null if none in {@code within} ticks. */
    @Nullable
    public String lastPartHit(int within) {
        return lastPartHit != null && tickCount - lastPartHitTick <= within ? lastPartHit : null;
    }

    private void actionTick(RigSkeleton sk) {
        float n = state(ACTION_N);
        if (n != actionSeq) {
            actionSeq = n;
            int a = (int) state(ACTION) - 1;
            actionIdx = a >= 0 && a < sk.actions.length ? a : -1;
            actionStart = tickCount;
        }
        if (actionIdx >= 0) {
            RigSkeleton.Action act = sk.actions[actionIdx];
            int t = tickCount - actionStart;
            if (t > act.ticks()) {
                actionIdx = -1;
            } else {
                if (act.lock()) {
                    float yaw = state(ACTION_YAW);
                    setYRot(yaw);
                    setYBodyRot(yaw);
                    yBodyRotO = yaw;
                    yRotO = yaw;
                }
                if (level().isClientSide) {
                    for (int c = 0; c < act.cueTimes().length; c++) {
                        if (act.cueTimes()[c] > t - 1 && act.cueTimes()[c] <= t) {
                            RigState.Body b = body(1f);
                            Vector3d w = RigState.toWorld(b).transformPosition(new Vector3d(act.cueAt()[c].x,
                                    act.cueAt()[c].y, act.cueAt()[c].z));
                            clientFootfall.accept(new Footfall(this, -1, w.x, w.y, w.z, act.cueShake()[c], b.scale));
                        }
                    }
                }
            }
        }
        float f = state(FLINCH_N);
        if (f != flinchSeq) {
            flinchSeq = f;
            flinchBone = (int) state(FLINCH) - 1;
            flinchStart = tickCount;
        }
    }

    /** Where a point of a bone is in the world now (model pixels, absolute at rest), from the last posed tick. */
    public Vec3 bonePoint(String bone, float x, float y, float z) {
        RigSkeleton sk = skeleton();
        int b = sk == null ? -1 : sk.bone(bone);
        if (b < 0 || pose == null) {
            return position();
        }
        Vector3f local = RigSkeleton.point(java.util.List.of(x, y, z)).sub(sk.pivot[b]);
        Vector3f c = pose.point(b, local);
        Vector3d w = RigState.toWorld(body(1f)).transformPosition(new Vector3d(c.x, c.y, c.z));
        return new Vec3(w.x, w.y, w.z);
    }

    @Override
    public void tick() {
        super.tick();
        RigSkeleton sk = skeleton();
        if (sk == null || state == null) {
            return;
        }
        if (sk.def.hide().isPresent()) {
            hideTick(sk.def.hide().get());
        }
        seatTick(sk.def.seat().orElse(null));
        actionTick(sk);
        RigState.Body b = body(1f);
        RigDef.Gait gait = sk.def.gait();
        state.tick(b, this::groundHeight, (leg, x, y, z) -> landed(gait, leg, x, y, z, b.scale));
        if (!isAlive() || sk.parts.length == 0) {
            return;
        }
        if (asBlocks()) { // a pile of blocks: only the body's own box can be hit
            for (int i = 0; i < sk.parts.length && i < MAX_PARTS; i++) {
                parts[i].configure(false, sk.parts[i].name(), 0.1f, 0.1f, 0, false);
                parts[i].follow(getX(), getY(), getZ());
            }
            return;
        }
        pose.pose(state, b, 1f, hasLegParts(sk));
        Matrix4d world = RigState.toWorld(b);
        for (int i = 0; i < sk.parts.length && i < MAX_PARTS; i++) {
            RigSkeleton.Part p = sk.parts[i];
            Vector3f c = pose.point(p.bone(), p.local());
            Vector3d w = world.transformPosition(new Vector3d(c.x, c.y, c.z));
            parts[i].configure(true, p.name(), p.width() * b.scale, p.height() * b.scale, p.damage(), p.solid());
            parts[i].follow(w.x, w.y, w.z);
        }
    }

    /** Whether it wants to be hidden (synced state {@code rig_hidden}); see {@link #hideProgress}. */
    public boolean hidden() {
        return state("rig_hidden") > 0.5f;
    }

    /** How far into hiding, 0 standing to 1 a pile of blocks, interpolated; both sides step it the same way. */
    public float hideProgress(float partial) {
        return Mth.lerp(partial, hidePrev, hideNow);
    }

    /** Fully hidden: drawn only as blocks, no part hitboxes. */
    public boolean asBlocks() {
        return hideNow >= 1f;
    }

    /** The share of the hide that is the crouch (the rest is the settle into blocks). */
    public static final float CROUCH = 0.8f;

    /**
     * Stone giants hiding as rocks, like huorns as trees: with no target within {@code wake} and nothing hurting it for
     * {@code settle} ticks it stops on the block grid, a quarter turn, and over {@code ticks} crouches into its hide
     * pose and settles into blocks; a target near or a hit wakes it the same way back. It doesn't move until it is
     * fully up again.
     */
    private void hideTick(RigDef.Hide hide) {
        if (tickCount <= 1 && hidden()) { // loaded or first seen hidden: already a pile
            hideNow = 1;
        }
        hidePrev = hideNow;
        float step = 1f / Math.max(1, hide.ticks());
        boolean blocksBefore = hideNow >= 1;
        hideNow = hidden() ? Math.min(1, hideNow + step) : Math.max(0, hideNow - step);
        if (blocksBefore != (hideNow >= 1)) {
            refreshDimensions(); // a pile is lower than the creature standing
        }
        if (level().isClientSide) {
            boolean settled = hideNow >= CROUCH;
            if (settled != wasHidden && tickCount > 1) { // dust as it turns to blocks or breaks out of them
                BlockState s = hideBlock(hide);
                double r = getBbWidth() * 0.6;
                for (int i = 0; i < 40; i++) {
                    level().addParticle(new net.minecraft.core.particles.BlockParticleOption(
                            net.minecraft.core.particles.ParticleTypes.BLOCK, s),
                            getX() + (random.nextDouble() - 0.5) * 2 * r, getY() + random.nextDouble() * getBbHeight(),
                            getZ() + (random.nextDouble() - 0.5) * 2 * r, 0, 0.1, 0);
                }
            }
            wasHidden = settled;
            return;
        }
        LivingEntity target = getTarget();
        boolean near = target != null && target.isAlive() && distanceTo(target) <= hide.wake();
        boolean hurtLately = getLastHurtByMob() != null && tickCount - getLastHurtByMobTimestamp() < hide.settle();
        if (near || hurtLately) {
            idle = 0;
            setState("rig_hidden", 0f);
        } else {
            if (target == null || !target.isAlive()) {
                idle++;
            }
            if (!hidden() && idle >= hide.settle() && onGround() && hideNow <= 0) {
                float yaw = Math.round(getYRot() / 90f) * 90f;
                moveTo(Mth.floor(getX()) + 0.5, getY(), Mth.floor(getZ()) + 0.5, yaw, 0);
                setYBodyRot(yaw);
                yBodyRotO = yaw;
                setYHeadRot(yaw);
                setState("rig_hidden", 1f);
            }
        }
        if (hidden() || hideNow > 0) { // hiding, hidden or getting up: hold still, square to the grid
            getNavigation().stop();
            setDeltaMovement(new net.minecraft.world.phys.Vec3(0, getDeltaMovement().y, 0));
            float yaw = Math.round(getYRot() / 90f) * 90f;
            setYRot(yaw);
            setYBodyRot(yaw);
            yBodyRotO = yaw;
            setYHeadRot(yaw);
            yHeadRotO = yaw;
        }
    }

    /** Whether it wants to sit (synced state {@code rig_seated}, set by its behaviour); see {@link #sitProgress}. */
    public boolean seated() {
        return state(SEATED) > 0.5f;
    }

    /** Sits down (true) or gets up (false), facing {@code yaw} while it sits (server). */
    public void setSeated(boolean sit, float yaw) {
        if (sit) {
            setState(SEAT_YAW, yaw);
        }
        setState(SEATED, sit ? 1f : 0f);
    }

    /** How far into sitting, 0 standing to 1 seated, interpolated; both sides step it the same way. */
    public float sitProgress(float partial) {
        return Mth.lerp(partial, sitPrev, sitNow);
    }

    /** Synced state names for the seat. */
    public static final String SEATED = "rig_seated";
    public static final String SEAT_YAW = "rig_seat_yaw";

    /**
     * Sitting on a seat (the Goblin King on his throne): its behaviour sets {@code rig_seated}; both sides then step
     * the sit over the rig's seat {@code ticks}. While it sits, sits down or gets up it holds still, facing the seat's
     * way (its head still turns to look about). A creature loaded or first seen seated is already sat down.
     */
    private void seatTick(@Nullable RigDef.Seat seat) {
        if (tickCount <= 1 && seated()) {
            sitNow = 1;
            sitPrev = 1;
        }
        sitPrev = sitNow;
        float step = 1f / Math.max(1, seat == null ? 1 : seat.ticks());
        sitNow = seated() ? Math.min(1, sitNow + step) : Math.max(0, sitNow - step);
        if (sitNow <= 0 && sitPrev <= 0) {
            return;
        }
        float yaw = state(SEAT_YAW);
        setYRot(yaw);
        setYBodyRot(yaw);
        yBodyRotO = yaw;
        yRotO = yaw;
        if (!level().isClientSide) {
            getNavigation().stop();
            setDeltaMovement(new net.minecraft.world.phys.Vec3(0, Math.min(0, getDeltaMovement().y), 0));
        }
    }

    /** A sitting king isn't shoved off his throne. */
    @Override
    public void knockback(double strength, double x, double z) {
        if (sitNow <= 0) {
            super.knockback(strength, x, z);
        }
    }

    /** The block a hiding creature looks like (stone if the rig names an unknown one). */
    public static BlockState hideBlock(RigDef.Hide hide) {
        return block(hide.block());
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
        if (level().isClientSide) {
            clientFootfall.accept(new Footfall(this, leg, x, y, z, gait.heavy(), scale));
            return;
        }
        if (gait.stomp() > 0 && isAlive()) {
            double r = 0.35 * scale;
            AABB box = new AABB(x - r, y - 0.1, z - r, x + r, y + 0.6 * scale, z + r);
            for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, box,
                    e -> e != this && e.isAlive() && !sameSide(e) && e.getBbHeight() < getBbHeight())) {
                e.hurt(damageSources().mobAttack(this), gait.stomp());
            }
        }
    }

    /** The top of the highest collision shape in a column between two heights; NaN if none. */
    double groundHeight(double x, double z, double top, double bottom) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        for (int y = Mth.floor(top); y >= Mth.floor(bottom); y--) {
            pos.set(bx, y, bz);
            BlockState s = level().getBlockState(pos);
            if (s.isAir()) {
                continue;
            }
            VoxelShape shape = s.getCollisionShape(level(), pos);
            if (!shape.isEmpty()) {
                double h = y + shape.max(Direction.Axis.Y);
                if (h <= top + 0.01) {
                    return h;
                }
            }
        }
        return Double.NaN;
    }

    /** A hit on one of its parts: the part's factor is already applied. The part's bone flinches. */
    public boolean hurtPart(RigPart part, DamageSource source, float amount) {
        lastPartHit = part.partName();
        lastPartHitTick = tickCount;
        boolean hurt = hurt(source, amount);
        RigSkeleton sk = skeleton();
        if (hurt && sk != null && sk.flinchTicks > 0 && !level().isClientSide) {
            for (RigSkeleton.Part p : sk.parts) {
                if (p.name().equals(part.partName())) {
                    setState(FLINCH, p.bone() + 1);
                    setState(FLINCH_N, state(FLINCH_N) + 1);
                    break;
                }
            }
        }
        return hurt;
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    @Override
    public boolean isPushable() {
        return hideNow <= 0 && sitNow <= 0 && super.isPushable();
    }

    @Override
    public boolean canCollideWith(Entity other) {
        return !(other instanceof RigPart p && p.getParent() == this) && super.canCollideWith(other);
    }

    /** The type's hitbox grown by the rig's scale (the size roll is already in it). */
    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose p) {
        net.minecraft.world.entity.EntityDimensions d = super.getDefaultDimensions(p);
        if (parts == null) { // still constructing
            return d;
        }
        RigSkeleton sk = skeleton();
        if (sk == null) {
            return d;
        }
        d = d.scale(sk.def.scale());
        if (hideNow >= 1 && sk.voxels().cells.length > 0) {
            int top = 0;
            for (int[] c : sk.voxels().cells) {
                top = Math.max(top, c[1] + 1);
            }
            d = net.minecraft.world.entity.EntityDimensions.scalable(d.width(), Math.min(d.height(), top));
        }
        return d;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        RigSkeleton sk = skeleton;
        AABB box = super.getBoundingBoxForCulling();
        return sk == null ? box : box.inflate(sk.reach * rigScale());
    }
}
