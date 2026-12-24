package com.porcupinestudios.stormlight.entity.spren;

import com.porcupinestudios.ringbearer.api.rig.RigDriver;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import com.porcupinestudios.ringbearer.api.rig.Rigs;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.CreatureStats;
import com.porcupinestudios.stormlight.world.Realms;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * An intelligent spren, of any {@link SprenKind}. Its form follows the realm it is in: a person in Shadesmar, the small
 * thing people see in Roshar everywhere else. In Roshar nothing can hurt it.
 *
 * <p>It can follow a player ({@link #setCompanion}), hide from everyone but them ({@link #setPrivateToCompanion}), speak
 * ({@link #speak}, {@link SprenInteractEvent}) and be a deadeye ({@link #setDeadeye}). It knows nothing of oaths or
 * standing: those are kept with the player, and {@link SprenBonds} calls these.
 */
public class RadiantSpren extends PathfinderMob implements RigHost {
    /** Which form it shows. {@code REALM} is the rule; the others are for commands, scenes and tests. */
    public enum Form {
        REALM, ROSHAR, SHADESMAR
    }

    static final String DEADEYE_KEY = "Deadeye";
    static final String PRIVATE_KEY = "Private";
    static final String BOND_KEY = "OfBond";
    private static final CreatureStats STATS = CreatureStats.load("spren");
    private static final double DRAG = 0.7;

    private static final EntityDataAccessor<Byte> FORM =
            SynchedEntityData.defineId(RadiantSpren.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> LOOK =
            SynchedEntityData.defineId(RadiantSpren.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DEADEYE =
            SynchedEntityData.defineId(RadiantSpren.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> PRIVATE =
            SynchedEntityData.defineId(RadiantSpren.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> COMPANION =
            SynchedEntityData.defineId(RadiantSpren.class, EntityDataSerializers.OPTIONAL_UUID);

    private static final EntityDataAccessor<Direction> FACE =
            SynchedEntityData.defineId(RadiantSpren.class, EntityDataSerializers.DIRECTION);

    /** Set by the client: whether this client's player must not see a spren. */
    public static Predicate<RadiantSpren> hiddenHere = s -> false;

    // no initialiser: the entity's constructor asks for the kind before this class's fields are set
    private SprenKind kind;
    private boolean settled;
    private boolean ofBond;
    private long quietUntil;
    @Nullable
    private Vec3 home;
    @Nullable
    private Vec3 wanderTo;
    private int wanderFor;
    @Nullable
    private Vec3 besideFrom; // where its player stood when it chose its place beside them
    @Nullable
    private Vec3 beside;
    @Nullable
    private SprenTrail trail;
    @Nullable
    private SprenGlide glide;
    @Nullable
    private RigDriver rig; // client only: a Roshar form that walks on legs
    private float climb;
    private float climbBefore;

    public RadiantSpren(EntityType<? extends RadiantSpren> type, Level level) {
        super(type, level);
        refreshDimensions();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.FOLLOW_RANGE, STATS.get("follow_range"))
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FORM, (byte) 0);
        builder.define(LOOK, 0);
        builder.define(DEADEYE, false);
        builder.define(PRIVATE, false);
        builder.define(COMPANION, Optional.empty());
        builder.define(FACE, Direction.UP);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.4));
        goalSelector.addGoal(2, new FollowGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7) {
            @Override
            public boolean canUse() {
                return companionId() == null && !isDeadeye() && super.canUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f) {
            @Override
            public boolean canUse() {
                return !isDeadeye() && super.canUse();
            }
        });
        goalSelector.addGoal(7, new RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return !isDeadeye() && super.canUse();
            }
        });
    }

    // ---------------------------------------------------------------- what it is

    public SprenKind kind() {
        if (kind == null) {
            kind = SprenKind.of(getType());
        }
        return kind;
    }

    /** Whether it shows its Shadesmar form, a person. */
    public boolean inPerson() {
        return switch (form()) {
            case ROSHAR -> false;
            case SHADESMAR -> true;
            case REALM -> Realms.isShadesmar(level());
        };
    }

    public Form form() {
        return Form.values()[Mth.clamp(entityData.get(FORM), 0, 2)];
    }

    public void setForm(Form form) {
        entityData.set(FORM, (byte) form.ordinal());
        refreshDimensions();
        changed();
    }

    /** Which of its kind's bodies it has, from 0. */
    public int look() {
        return Math.floorMod(entityData.get(LOOK), kind().looks());
    }

    public void setLook(int look) {
        settle(); // or the look it is given at first would replace this one
        entityData.set(LOOK, look);
        changed();
    }

    public boolean isDeadeye() {
        return entityData.get(DEADEYE);
    }

    /** Killed by a broken bond (or alive again): its eyes scratched out, silent, trailing after its companion. */
    public void setDeadeye(boolean dead) {
        entityData.set(DEADEYE, dead);
        changed();
    }

    @Nullable
    public UUID companionId() {
        return entityData.get(COMPANION).orElse(null);
    }

    @Nullable
    public ServerPlayer companion() {
        UUID id = companionId();
        return id == null || level().getServer() == null ? null : level().getServer().getPlayerList().getPlayer(id);
    }

    /**
     * Whom it follows, or null to let it go. From then on it is kept with the player ({@link SprenCompanions}): it comes
     * along between realms and is there again when they log in.
     */
    public void setCompanion(@Nullable ServerPlayer player) {
        ServerPlayer before = companion();
        if (before != null && before != player) {
            SprenCompanions.forget(before, this);
        }
        settle();
        entityData.set(COMPANION, Optional.ofNullable(player).map(Entity::getUUID));
        if (player == null) {
            ofBond = false;
            home = position();
            setPersistenceRequired();
        }
        changed();
    }

    /** Whether it is with its companion through their oaths, so {@link SprenBonds} looks after it. */
    public boolean isOfBond() {
        return ofBond;
    }

    void setOfBond(boolean ofBond) {
        this.ofBond = ofBond;
        changed();
    }

    public boolean isPrivateToCompanion() {
        return entityData.get(PRIVATE);
    }

    /** Only its companion sees and hears it. */
    public void setPrivateToCompanion(boolean only) {
        entityData.set(PRIVATE, only);
        changed();
    }

    /** Whether a player can't see it: it keeps itself to its companion. */
    public boolean hiddenFrom(Player player) {
        return isPrivateToCompanion() && companionId() != null && !companionId().equals(player.getUUID())
                && !player.isSpectator();
    }

    @Override
    public boolean isInvisibleTo(Player player) {
        return hiddenFrom(player) || super.isInvisibleTo(player);
    }

    /** Its player's copy of it is up to date. */
    private void changed() {
        ServerPlayer player = level().isClientSide ? null : companion();
        if (player != null) {
            SprenCompanions.keep(player, this);
        }
    }

    /** Gives it a look and a name, once. */
    private void settle() {
        if (settled || level().isClientSide) {
            return;
        }
        settled = true;
        entityData.set(LOOK, random.nextInt(kind().looks()));
        List<String> names = SprenTuning.names(kind());
        if (!hasCustomName() && !names.isEmpty()) {
            setCustomName(Component.literal(names.get(random.nextInt(names.size()))));
        }
    }

    // ---------------------------------------------------------------- its body

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        var size = STATS.json().getAsJsonObject("sizes").getAsJsonObject(kind().id())
                .getAsJsonArray(inPerson() ? "shadesmar" : "roshar");
        float w = size.get(0).getAsFloat();
        float h = size.get(1).getAsFloat();
        return EntityDimensions.scalable(w, h).withEyeHeight(h * 0.87f);
    }

    /** How tall its body is drawn, in blocks. */
    public float bodyHeight(boolean inPerson) {
        return STATS.json().getAsJsonObject("sizes").getAsJsonObject(kind().id())
                .getAsJsonArray(inPerson ? "shadesmar" : "roshar").get(1).getAsFloat();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (FORM.equals(key)) {
            refreshDimensions();
        }
        if (FACE.equals(key)) {
            setBoundingBox(makeBoundingBox());
        }
    }

    /** Through the air: the flying kinds in Roshar. */
    public boolean flying() {
        return kind().flies() && !inPerson();
    }

    /** Flat on the faces of blocks, whichever way they look: a Cryptic in Roshar ({@link SprenGlide}). */
    public boolean gliding() {
        return kind().glides() && !inPerson();
    }

    /** The way the face it lies on looks; up for all that don't glide. */
    public Direction face() {
        return gliding() ? entityData.get(FACE) : Direction.UP;
    }

    /** Puts it on a face. */
    void lie(Vec3 at, Direction face) {
        entityData.set(FACE, face);
        setPos(at);
    }

    /** Where it was met, which it keeps near. */
    Vec3 home() {
        if (home == null) {
            home = position();
        }
        return home;
    }

    private SprenGlide glide() {
        if (glide == null) {
            glide = new SprenGlide(this);
        }
        return glide;
    }

    /** On a wall it is as thin as on the ground, but upright, so it can still be looked at and spoken to. */
    @Override
    protected AABB makeBoundingBox() {
        Direction face = getType() == null || entityData == null ? Direction.UP : face();
        if (face == Direction.UP) {
            return super.makeBoundingBox();
        }
        double half = getBbWidth() / 2;
        double thin = getBbHeight() / 2;
        Vec3 out = Vec3.atLowerCornerOf(face.getNormal());
        return AABB.ofSize(position().add(out.scale(thin)), Math.abs(out.x) * 2 * (thin - half) + 2 * half,
                Math.abs(out.y) * 2 * (thin - half) + 2 * half, Math.abs(out.z) * 2 * (thin - half) + 2 * half);
    }

    @Override
    public boolean onClimbable() {
        return !inPerson() && !kind().flies() && !gliding() && horizontalCollision || super.onClimbable();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && (!inPerson() || isDeadeye() || companionId() != null)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return inPerson() && super.causeFallDamage(distance, multiplier, source);
    }

    @Override
    public boolean isPushable() {
        return inPerson() && super.isPushable();
    }

    @Override
    protected void doPush(Entity other) {
        if (inPerson()) {
            super.doPush(other);
        }
    }

    @Override
    public boolean isPickable() {
        return super.isPickable() && !(level().isClientSide && hiddenHere.test(this));
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return inPerson() && !isDeadeye() && super.canBeSeenAsEnemy();
    }

    @Override
    public boolean isAffectedByPotions() {
        return inPerson() && super.isAffectedByPotions();
    }

    // ---------------------------------------------------------------- how it moves

    @Override
    public void tick() {
        if (!level().isClientSide) {
            settle();
            if (companionId() != null && !stayWithCompanion()) {
                return;
            }
            if (!gliding()) {
                glide().letGo();
            }
            setNoGravity(flying() || glide().holding());
        }
        noPhysics = flying() && companionId() != null // slips through what it can't get round
                || gliding() && !level().isClientSide && glide().holding();
        super.tick();
        if (level().isClientSide && !inPerson()) {
            if (trail == null) {
                trail = new SprenTrail();
            }
            trail.tick(position(), tickCount, position().subtract(xo, yo, zo), gliding() ? face() : kind().flies() ? Direction.UP : surface());
            climbBefore = climb;
            climb += ((trail.surface() == Direction.UP ? 0 : 80) - climb) * 0.25f;
            if (rig != null) {
                rig.tick();
            }
        } else if (level().isClientSide && kind() == SprenKind.ASHSPREN && !isDeadeye() && random.nextInt(5) == 0) {
            level().addParticle(ParticleTypes.WHITE_ASH, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0, 0);
        }
    }

    /** The face it lies on: the ground, or the wall it is climbing. */
    private Direction surface() {
        Vec3 p = position();
        if (!level().noCollision(new AABB(p.x - 0.1, p.y - 0.3, p.z - 0.1, p.x + 0.1, p.y - 0.01, p.z + 0.1))) {
            return Direction.UP;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            Vec3 at = p.add(d.getStepX() * 0.4, 0.2, d.getStepZ() * 0.4);
            if (!level().noCollision(AABB.ofSize(at, 0.2, 0.2, 0.2))) {
                return d.getOpposite();
            }
        }
        return Direction.UP;
    }

    /** False if it left: its player is gone or in another realm, where it will turn up beside them. */
    private boolean stayWithCompanion() {
        ServerPlayer player = companion();
        if (player == null || player.level() != level() || isDeadeye() && form() == Form.REALM && !inPerson()) {
            discard();
            return false;
        }
        if (!SprenCompanions.holds(player, getUUID())) {
            entityData.set(COMPANION, Optional.empty()); // let go while it was away
            return true;
        }
        double far = SprenTuning.num("teleport_distance", 24);
        if (!isDeadeye() && distanceToSqr(player) > far * far) {
            arrive(player);
        }
        return true;
    }

    /** Appears by its player: living spren at their side, a deadeye a little way off. */
    void arrive(ServerPlayer player) {
        double angle = random.nextDouble() * Math.PI * 2;
        double off = isDeadeye() ? 4 : inPerson() ? 2 : 1;
        for (int i = 0; i < 8; i++) {
            Vec3 at = player.position().add(Math.cos(angle) * off, flying() ? 1.2 : 0, Math.sin(angle) * off);
            if (player.level().noCollision(getDimensions(getPose()).makeBoundingBox(at))
                    && (flying() || !player.level().noCollision(getDimensions(getPose()).makeBoundingBox(at.add(0, -1, 0))))) {
                moveTo(at.x, at.y, at.z, player.getYRot(), 0);
                return;
            }
            angle += Math.PI / 4;
        }
        moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
    }

    @Override
    protected void updateControlFlags() {
        super.updateControlFlags();
        if (flying() || gliding()) { // drift() or its glide steers instead of the goals
            goalSelector.setControlFlag(Goal.Flag.MOVE, false);
            goalSelector.setControlFlag(Goal.Flag.JUMP, false);
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (flying()) {
            drift();
        } else if (gliding()) {
            glide().tick();
        }
        if (!isDeadeye() && random.nextDouble() < SprenTuning.num("voice_chance", 0.004)) {
            voice(0.25f);
        }
    }

    /** Eases to its companion's side, or from place to place round where it was met. */
    private void drift() {
        ServerPlayer player = companion();
        Vec3 goal;
        if (player != null) {
            // at the right edge of their view; it picks a new place only when they walk on, so they can turn to it
            if (besideFrom == null || besideFrom.distanceToSqr(player.position()) > 1) {
                besideFrom = player.position();
                double yaw = Math.toRadians(player.yBodyRot);
                double side = SprenTuning.num("hover_side", 1.0);
                double ahead = SprenTuning.num("hover_ahead", 0.9);
                beside = besideFrom.add(-Math.cos(yaw) * side - Math.sin(yaw) * ahead,
                        SprenTuning.num("hover_height", 1.5), -Math.sin(yaw) * side + Math.cos(yaw) * ahead);
            }
            goal = beside.add(0, Math.sin(tickCount * 0.09) * 0.12, 0);
            getLookControl().setLookAt(player);
            Vec3 to = player.position().subtract(position()); // always on the move, so its body turns only with its yaw
            setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f, 12));
        } else {
            if (wanderTo == null || --wanderFor <= 0) {
                double r = SprenTuning.num("wander_radius", 6);
                Vec3 to = home().add((random.nextDouble() * 2 - 1) * r, random.nextDouble() * 2, (random.nextDouble() * 2 - 1) * r);
                wanderTo = level().noCollision(this, getBoundingBox().move(to.subtract(position()))) ? to : position();
                wanderFor = (int) SprenTuning.num("wander_ticks", 60) / 2 + random.nextInt((int) SprenTuning.num("wander_ticks", 60) + 1);
            }
            goal = wanderTo;
        }
        Vec3 d = goal.subtract(position());
        double dist = d.length();
        if (dist > 1e-3) {
            double pull = SprenTuning.num("fly_speed", 0.09) * Math.min(dist / 3, player != null ? 1.5 : 0.4);
            setDeltaMovement(getDeltaMovement().add(d.scale(pull / dist)));
            if (dist > 0.6 && player == null) {
                setYRot((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f);
            }
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (gliding() && glide().holding()) {
            calculateEntityAnimation(false);
            return; // its glide has moved it already
        }
        if (!flying()) {
            super.travel(input);
            return;
        }
        if (isControlledByLocalInstance()) {
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(DRAG));
        }
        calculateEntityAnimation(false);
    }

    /** Client only, in its Roshar form: where it has been. */
    @Nullable
    public SprenTrail trail() {
        return trail;
    }

    // ---------------------------------------------------------------- the rig of a form that walks on legs

    /** Made the first time it is drawn on one ({@code client/spren/SprenLooks}); it has no hitboxes, so only the client runs it. */
    @Override
    public RigDriver rig() {
        if (rig == null) {
            rig = new RigDriver(this);
        }
        return rig;
    }

    /** {@code data/stormlight_archive/rig/<kind>.json}. */
    @Nullable
    @Override
    public RigSkeleton findRig() {
        return Rigs.byId(level(), StormlightArchive.id(kind().id()));
    }

    @Override
    public float rigState(String key) {
        return 0; // no actions, nothing to hide as
    }

    @Override
    public void setRigState(String key, float value) {
    }

    /** Nose up as it climbs a wall. */
    @Nullable
    @Override
    public float[] rigTilt(float partial) {
        float tilt = Mth.lerp(partial, climbBefore, climb);
        return tilt < 0.5f ? null : new float[] {tilt, 0};
    }

    /** Walks after its companion; a deadeye slowly and to their very side, as it is drawn to its Blade. */
    private final class FollowGoal extends Goal {
        private int again;

        FollowGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private double gap() {
            ServerPlayer p = companion();
            return p == null || p.level() != level() ? -1 : Math.sqrt(distanceToSqr(p));
        }

        @Override
        public boolean canUse() {
            return gap() > (isDeadeye() ? 2 : SprenTuning.num("follow_far", 5));
        }

        @Override
        public boolean canContinueToUse() {
            return gap() > (isDeadeye() ? 1.8 : SprenTuning.num("follow_near", 2.5));
        }

        @Override
        public void start() {
            again = 0;
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            ServerPlayer p = companion();
            if (p == null) {
                return;
            }
            getLookControl().setLookAt(p);
            if (--again <= 0) {
                again = adjustedTickDelay(10);
                double speed = isDeadeye() ? SprenTuning.num("deadeye_speed", 0.6) : 1.2;
                if (!getNavigation().moveTo(p, speed) && isDeadeye()) {
                    getMoveControl().setWantedPosition(p.getX(), p.getY(), p.getZ(), speed); // straight on, whatever is there
                }
            }
        }
    }

    // ---------------------------------------------------------------- what it says

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || isDeadeye() || hiddenFrom(player)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer sp && level().getGameTime() >= quietUntil) {
            quietUntil = level().getGameTime() + (long) SprenTuning.num("talk_cooldown", 40);
            getLookControl().setLookAt(player);
            if (!NeoForge.EVENT_BUS.post(new SprenInteractEvent(sp, this)).isCanceled()) {
                int lines = SprenTuning.talkLines(kind());
                if (lines > 0) {
                    speak(sp, Component.translatable("spren.stormlight_archive." + kind().id() + ".talk."
                            + (1 + random.nextInt(lines))));
                }
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Says something to one player, in its own voice. A deadeye says nothing. */
    public void speak(ServerPlayer player, Component line) {
        if (isDeadeye()) {
            return;
        }
        player.sendSystemMessage(Component.translatable("spren.stormlight_archive.says", getDisplayName(), line));
        voice(0.8f);
    }

    private void voice(float volume) {
        ResourceLocation id = ResourceLocation.tryParse(SprenTuning.text(kind(), "voice", ""));
        SoundEvent sound = id == null ? null : BuiltInRegistries.SOUND_EVENT.getOptional(id).orElse(null);
        if (sound == null) {
            return;
        }
        float pitch = (float) SprenTuning.num(kind().id(), "voice_pitch", 1) * (0.92f + random.nextFloat() * 0.16f);
        if (isPrivateToCompanion()) {
            ServerPlayer player = companion();
            if (player != null) {
                player.playNotifySound(sound, SoundSource.NEUTRAL, volume, pitch);
            }
        } else {
            playSound(sound, volume, pitch);
        }
    }

    // ---------------------------------------------------------------- spawning and saving

    /** On Shadesmar's dry land, a few at a time ({@code spren/common.json}); eggs and commands put them anywhere. */
    public static boolean canSpawn(EntityType<RadiantSpren> type, ServerLevelAccessor level, MobSpawnType reason,
                                   BlockPos pos, RandomSource random) {
        if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
            return false;
        }
        if (reason != MobSpawnType.NATURAL) {
            return true;
        }
        if (random.nextDouble() >= SprenTuning.num("spawn_chance", 0.15)) {
            return false;
        }
        double r = SprenTuning.num("spawn_radius", 64);
        return level.getLevel().getEntitiesOfClass(RadiantSpren.class, AABB.ofSize(pos.getCenter(), r * 2, r * 2, r * 2),
                s -> s.companionId() == null).size() < SprenTuning.num("spawn_nearby", 3);
    }

    /** Those put somewhere on purpose stay there; those that wandered by wander off. */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data) {
        if (reason != MobSpawnType.NATURAL) {
            setPersistenceRequired();
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    /** A companion is saved with its player instead of the chunk. */
    @Override
    public boolean shouldBeSaved() {
        return companionId() == null && super.shouldBeSaved();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return companionId() == null;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("dataVersion", 1);
        tag.putString("Form", form().name());
        tag.putBoolean(DEADEYE_KEY, isDeadeye());
        tag.putBoolean(PRIVATE_KEY, isPrivateToCompanion());
        tag.putBoolean(BOND_KEY, ofBond);
        if (settled) {
            tag.putInt("Look", entityData.get(LOOK));
        }
        tag.putString("Face", face().getSerializedName());
        if (companionId() != null) {
            tag.putUUID("Companion", companionId());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        for (Form f : Form.values()) {
            if (f.name().equals(tag.getString("Form"))) {
                entityData.set(FORM, (byte) f.ordinal());
            }
        }
        entityData.set(DEADEYE, tag.getBoolean(DEADEYE_KEY));
        entityData.set(PRIVATE, tag.getBoolean(PRIVATE_KEY));
        ofBond = tag.getBoolean(BOND_KEY);
        Direction face = Direction.byName(tag.getString("Face"));
        entityData.set(FACE, face == null ? Direction.UP : face);
        entityData.set(COMPANION, tag.hasUUID("Companion") ? Optional.of(tag.getUUID("Companion")) : Optional.empty());
        if (tag.contains("Look")) {
            entityData.set(LOOK, tag.getInt("Look"));
            settled = true;
        }
        refreshDimensions();
    }
}
