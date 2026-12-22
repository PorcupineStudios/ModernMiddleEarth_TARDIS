package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.ringbearer.api.rig.RigDriver;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import com.porcupinestudios.ringbearer.api.rig.Rigs;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.CreatureStats;
import com.porcupinestudios.stormlight.weather.Highstorms;
import java.util.EnumSet;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * A shalebuck (docs/plans/roshar-fauna.md, Shalebucks): a herd animal about two blocks tall under five bands of shell
 * whose scalloped hems interlock with its neighbours'. Drawn on its rig ({@code rig/shalebuck.json}, the young
 * {@code rig/shalebuck_calf.json}).
 * <p>
 * It does nothing alone: what it does each tick is its herd's choice ({@link ShalebuckHerd}), and it is this class that
 * walks, grazes, locks its shell and huddles as told. A highstorm batters to death any out in it: the young always
 * unless they lie in a mound's calm, the grown unless they stand locked with two others or more. Every number:
 * {@code fauna/shalebuck.json}.
 */
public class Shalebuck extends Animal implements RigHost {
    private static final ResourceLocation RIG = StormlightArchive.id("shalebuck");
    private static final ResourceLocation CALF = StormlightArchive.id("shalebuck_calf");
    static final FaunaTuning T = FaunaTuning.of("shalebuck");
    /** East: into the wind of a highstorm. */
    public static final float EAST = -90f;
    private static final String HEM = "hem";
    private static final String COAT = "coat";
    public static final int COATS = 3;
    private static CreatureStats stats;

    private static final EntityDataAccessor<CompoundTag> RIG_STATE =
            SynchedEntityData.defineId(Shalebuck.class, EntityDataSerializers.COMPOUND_TAG);

    private final RigDriver rig;
    /** Which herd it belongs to, and what it remembers of it (the herd is made again from these on load). */
    @Nullable
    private UUID herdId;
    private int storms;
    private boolean tame;
    @Nullable
    private BlockPos home;
    /** Grown ones and young it still has to bring with it: the first of a wild herd to spawn (-1: none). */
    private int bringsGrown = -1;
    private int bringsYoung;
    @Nullable
    private ShalebuckHerd herd;
    private int shed;
    /** Client: how brightly its hem glows, eased. */
    private float glow;
    private float glowBefore;

    public Shalebuck(EntityType<? extends Shalebuck> type, Level level) {
        super(type, level);
        rig = new RigDriver(this);
        setId(ENTITY_COUNTER.getAndAdd(RigDriver.MAX_PARTS + 1) + 1);
    }

    // ---------------------------------------------------------------- numbers

    static CreatureStats stats() {
        if (stats == null) {
            stats = CreatureStats.load("shalebuck");
        }
        return stats;
    }

    public static AttributeSupplier.Builder createAttributes() {
        CreatureStats s = stats();
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, s.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, s.get("movement_speed"))
                .add(Attributes.ARMOR, s.get("armor"))
                .add(Attributes.FOLLOW_RANGE, s.get("follow_range"))
                .add(Attributes.STEP_HEIGHT, s.get("step_height"));
    }

    static double num(String key, double fallback) {
        return T.num(key, fallback);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RIG_STATE, new CompoundTag());
    }

    // ---------------------------------------------------------------- the rig

    @Override
    public RigDriver rig() {
        return rig;
    }

    @Nullable
    @Override
    public RigSkeleton findRig() {
        return Rigs.byId(level(), isBaby() ? CALF : RIG);
    }

    @Override
    public float rigState(String key) {
        return RigBits.get(entityData, RIG_STATE, key);
    }

    @Override
    public void setRigState(String key, float value) {
        if (rigState(key) != value || !entityData.get(RIG_STATE).contains(key)) {
            RigBits.set(entityData, RIG_STATE, key, value);
        }
    }

    @Override
    public boolean rigAlly(Entity other) {
        return other instanceof Shalebuck;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (rig != null) {
            rig.setIds(id);
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return false;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return rig.parts();
    }

    @Override
    public boolean canCollideWith(Entity other) {
        return !(other instanceof Shalebuck) && !rig.ownPart(other) && super.canCollideWith(other);
    }

    @Override
    public boolean isPushable() {
        return !bound() && super.isPushable();
    }

    @Override
    protected void doPush(Entity other) {
        // a herd gathering for a storm slips past one another: they stand closer than their boxes would let them
        if (!(other instanceof Shalebuck s && (bound() || s.bound()))) {
            super.doPush(other);
        }
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (!locked()) {
            super.knockback(strength, x, z);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return rig.cullingBox(super.getBoundingBoxForCulling());
    }

    /** The young have a rig of their own that is already small. */
    @Override
    public float getAgeScale() {
        return 1;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return rig.dimensions(super.getDefaultDimensions(pose));
    }

    public int coat() {
        return Math.floorMod((int) rigState(COAT), COATS);
    }

    public void setCoat(int coat) {
        setRigState(COAT, coat);
    }

    // ---------------------------------------------------------------- locking

    /** Standing locked in a mound, shell spread, whether or not enough stand with it to hold. */
    public boolean locked() {
        String s = rig.stance();
        return s != null && s.startsWith("lock_");
    }

    /** In a mound or on its way to its place there. */
    private boolean bound() {
        return herd != null ? herd.gathering() : locked() || rig.seated();
    }

    /** The mound holds: its hem lights. */
    void setHem(boolean lit) {
        setRigState(HEM, lit ? 1 : 0);
    }

    public boolean hemLit() {
        return rigState(HEM) > 0.5f;
    }

    /** How brightly the hem glows now, 0 to 1 (client): it comes up as the shells lock and swells slowly. */
    public float hemGlow(float partial) {
        float g = Mth.lerp(partial, glowBefore, glow);
        return g <= 0 ? 0 : g * (0.85f + 0.15f * Mth.sin((tickCount + partial) * 0.09f + getId() * 0.7f));
    }

    // ---------------------------------------------------------------- spawning

    /** On firm ground in the open, by day or night. */
    public static boolean canSpawn(EntityType<Shalebuck> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
            RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /** One that comes with the world brings its herd: never fewer grown ones than can lock and lose a few. */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
            @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, reason, data);
        setCoat(random.nextInt(COATS));
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) {
            setAge(0);
            herdId = UUID.randomUUID();
            bringsGrown = between("herd_min", 5, "herd_max", 9) - 1;
            bringsYoung = between("young_min", 1, "young_max", 3);
        }
        return out;
    }

    private int between(String lo, int a, String hi, int b) {
        int min = T.ticks(lo, a);
        return min + random.nextInt(Math.max(1, T.ticks(hi, b) - min + 1));
    }

    /** The rest of a wild herd, set down round its first (on its first tick: world generation can't add them). */
    private void bringHerd(ServerLevel level) {
        int grown = bringsGrown;
        int n = grown + bringsYoung;
        bringsGrown = -1;
        for (int i = 0; i < n; i++) {
            Shalebuck s = Fauna.SHALEBUCK.get().create(level);
            if (s == null) {
                return;
            }
            boolean young = i >= grown;
            if (young) {
                s.setBaby(true);
            }
            BlockPos at = blockPosition();
            for (int k = 0; k < 12; k++) {
                double a = random.nextDouble() * Math.PI * 2;
                double r = young ? 1.5 + random.nextDouble() * 2 : 2 + random.nextDouble() * 5;
                BlockPos p = StormSense.standing(s, Mth.floor(getX() + Math.cos(a) * r), Mth.floor(getZ() + Math.sin(a) * r),
                        getBlockY());
                if (p != null) {
                    at = p;
                    break;
                }
            }
            s.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
            s.yBodyRot = s.getYRot();
            s.setCoat(random.nextInt(4) == 0 ? random.nextInt(COATS) : coat());
            s.herdId = herdId;
            level.addFreshEntity(s);
        }
    }

    // ---------------------------------------------------------------- the herd

    @Nullable
    public UUID herdId() {
        return herdId;
    }

    /** Its herd, once it has ticked on the server. */
    @Nullable
    public ShalebuckHerd herd() {
        return herd;
    }

    /** No longer afraid of people. */
    public boolean tame() {
        return herd != null ? herd.tame() : tame;
    }

    int rememberedStorms() {
        return storms;
    }

    boolean rememberedTame() {
        return tame;
    }

    @Nullable
    BlockPos rememberedHome() {
        return home;
    }

    void join(UUID id) {
        herdId = id;
        herd = null;
    }

    /** What the herd has been through, kept on each of its members so it lasts as long as one of them. */
    void remember(int storms, boolean tame, @Nullable BlockPos home) {
        this.storms = storms;
        this.tame = tame;
        this.home = home;
    }

    // ---------------------------------------------------------------- the tick

    @Override
    public void tick() {
        super.tick();
        rig.tick();
        if (level().isClientSide) {
            glowBefore = glow;
            glow = Mth.clamp(glow + (hemLit() ? 0.05f : -0.1f), 0, 1);
            return;
        }
        ServerLevel level = (ServerLevel) level();
        if (bringsGrown >= 0) {
            bringHerd(level);
        }
        if (herd == null || !herd.id().equals(herdId)) {
            if (herdId == null) {
                herdId = ShalebuckHerd.near(this);
            }
            herd = ShalebuckHerd.of(level, herdId);
        }
        herd.tick(this);
        batter(level);
        if (!isBaby() && ++shed >= T.ticks("shed_ticks", 24000)) {
            shed = random.nextInt(Math.max(1, T.ticks("shed_ticks", 24000) / 3));
            spawnAtLocation(Fauna.SHALEBUCK_PLATE.get()); // an old plate, a trail sign
        }
    }

    /** Out in a highstorm it is dead in seconds, whatever its armour. */
    private void batter(ServerLevel level) {
        if ((tickCount + getId()) % Math.max(1, T.ticks("batter_ticks", 20)) != 0 || herd == null) {
            return;
        }
        double blow = herd.stormOver(this);
        if (blow < Highstorms.settings().exposedIntensity() || herd.sheltered(this)) {
            return;
        }
        double exposure = Highstorms.exposure(level, this);
        if (exposure < Highstorms.settings().shelteredBelow()) {
            return;
        }
        hurt(new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(Highstorms.BATTERED)), (float) (getMaxHealth() * num("batter_share", 0.17) * exposure));
    }

    @Override
    protected float getDamageAfterArmorAbsorb(DamageSource source, float amount) {
        return source.is(Highstorms.BATTERED) ? amount : super.getDamageAfterArmorAbsorb(source, amount);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && herd != null && source.getEntity() instanceof LivingEntity by && !(by instanceof Shalebuck)) {
            herd.struck(by);
        }
        return hurt;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (herd != null) {
            herd.lost(this);
        }
        super.remove(reason);
    }

    // ---------------------------------------------------------------- food and young

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(Fauna.SHALEBUCK_FOOD);
    }

    /** Only a tame one takes food from a hand. */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        return level().isClientSide || tame() || !isFood(player.getItemInHand(hand)) ? super.mobInteract(player, hand)
                : InteractionResult.PASS;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        Shalebuck young = Fauna.SHALEBUCK.get().create(level);
        if (young != null) {
            young.herdId = herdId; // born to a tame herd it is tame
            young.setCoat(random.nextBoolean() || !(other instanceof Shalebuck o) ? coat() : o.coat());
        }
        return young;
    }

    // ---------------------------------------------------------------- goals

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new BreedGoal(this, 1.0) {
            @Override
            public boolean canUse() {
                return herd != null && herd.settled() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return herd != null && herd.settled() && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(2, new HerdGoal());
    }

    /** Does what the herd does. */
    private final class HerdGoal extends Goal {
        HerdGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return herd != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (herd != null) {
                herd.guide(Shalebuck.this);
            }
        }
    }

    // ---------------------------------------------------------------- moving as told

    /** Stands as named (null: at ease). */
    void stand(@Nullable String stance) {
        if (!java.util.Objects.equals(stance, rig.stance())) {
            rig.setStance(stance);
        }
    }

    void halt() {
        navigation.stop();
    }

    /** Lets go of its neighbours, or gets up out of the lee. */
    void release() {
        if (rig.seated()) {
            rig.setSeated(false, getYRot());
        }
        setHem(false);
        if (locked()) {
            stand(null);
        }
    }

    /** Where the path it is on leads. */
    @Nullable
    private Vec3 pathTo;

    /**
     * Walks to a point: straight there when the ground between lets it (a herd crossing open ground should not weave
     * along a path's grid), else by a path found round what is in the way.
     */
    void walk(Vec3 to, double speed) {
        if (clearWay(to)) {
            navigation.stop();
            getMoveControl().setWantedPosition(to.x, to.y, to.z, speed);
            getLookControl().setLookAt(to.x, to.y + 1.2, to.z);
        } else if (navigation.isDone() || pathTo == null || (tickCount + getId()) % 10 == 0 && pathTo.distanceToSqr(to) > 2.25
                || (tickCount + getId()) % 60 == 0) {
            // not more often: a new path starts at a block's middle, a step back, and it would dither in a narrow place
            navigation.moveTo(to.x, to.y, to.z, speed);
            pathTo = to;
        } else {
            navigation.setSpeedModifier(speed);
        }
    }

    /** Whether it could walk the straight line to a point: firm ground all the way, no step too high, room for it. */
    boolean clearWay(Vec3 to) {
        return clearWay(position(), to);
    }

    boolean clearWay(Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from).multiply(1, 0, 1);
        double len = way.length();
        if (len > 8) {
            return false;
        }
        double y = from.y;
        int steps = Math.max(1, Mth.ceil(len / 0.3));
        for (int i = 1; i <= steps; i++) {
            double x = from.x + way.x * i / steps;
            double z = from.z + way.z * i / steps;
            double g = footing(level(), this, x, y, z);
            if (Double.isNaN(g)) {
                return false;
            }
            y = g;
        }
        return true;
    }

    /**
     * A step or two aside from which the way to a point is open (a shoulder caught on a corner), the shortest there is;
     * or null.
     */
    @Nullable
    Vec3 sidestep(Vec3 to) {
        for (double r = 0.3; r < 1.4; r += 0.3) {
            for (int k = 0; k < 8; k++) {
                Vec3 q = position().add(Math.cos(k * Math.PI / 4) * r, 0, Math.sin(k * Math.PI / 4) * r);
                if (clearWay(q) && clearWay(q, to)) {
                    return q;
                }
            }
        }
        return null;
    }

    /** The height it would stand at in a spot reached from height {@code y}, or NaN if it can't step there. */
    static double footing(Level level, Shalebuck s, double x, double y, double z) {
        double w = s.getBbWidth() / 2 - 0.002; // all but its whole width: a shoulder a hair over catches on corners
        AABB body = new AABB(x - w, 0, z - w, x + w, s.getBbHeight(), z + w);
        for (int k = 2; k >= -3; k--) {
            // half steps, so slabs and the like count: up a block, down one and a half
            double g = Math.floor(y * 2 + 0.01) / 2 + k * 0.5;
            if (!level.noCollision(s, body.move(0, g + 0.01, 0))) {
                continue;
            }
            if (!level.noCollision(s, body.setMinY(0).setMaxY(0.5).move(0, g - 0.5, 0))) {
                BlockPos feet = BlockPos.containing(x, g + 0.1, z);
                return level.getFluidState(feet).isEmpty() || level.getFluidState(feet.above()).isEmpty() ? g : Double.NaN;
            }
        }
        return Double.NaN;
    }

    /** It keeps its feet at the edge of a drop, whoever shoulders it (a blow still sends it over). */
    @Override
    protected Vec3 maybeBackOffFromEdge(Vec3 move, MoverType type) {
        if (type != MoverType.SELF || !onGround() || move.y > 0 || hurtTime > 0
                || move.x == 0 && move.z == 0 || !held(0, 0)) {
            return move;
        }
        double dx = move.x;
        double dz = move.z;
        for (int i = 0; i < 40 && !held(dx, dz); i++) {
            if (!held(dx, 0)) {
                dx = Math.abs(dx) < 0.05 ? 0 : dx - Math.signum(dx) * 0.05;
            }
            if (!held(0, dz)) {
                dz = Math.abs(dz) < 0.05 ? 0 : dz - Math.signum(dz) * 0.05;
            }
            if (held(dx, 0) && held(0, dz) && !held(dx, dz)) {
                dx = 0; // a corner
            }
        }
        return new Vec3(dx, move.y, dz);
    }

    /** Whether there is ground under its middle, no deeper than it would jump down, once moved so far. */
    private boolean held(double dx, double dz) {
        double in = getBbWidth() * 0.3;
        return !level().noCollision(this, getBoundingBox().deflate(in, 0, in).move(dx, 0, dz)
                .expandTowards(0, -getMaxFallDistance(), 0));
    }

    /** On the way together, whoever is behind gives way: a queue that shoves would pin the one in front to a corner. */
    @Override
    public void push(Entity other) {
        Shalebuck front = other instanceof Shalebuck o && herd != null && o.herd == herd ? herd.inFront(this, o) : null;
        Vec3 was = front == null ? null : front.getDeltaMovement();
        super.push(other);
        if (front != null) {
            front.setDeltaMovement(was);
        }
    }

    /** Settles the last way to its place, turning to face {@code yaw}; whether it is there. */
    boolean settle(Vec3 at, float yaw, double speed) {
        navigation.stop();
        float turned = Mth.approachDegrees(getYRot(), yaw, 12);
        setYRot(turned);
        yBodyRot = turned;
        yHeadRot = turned;
        Vec3 off = at.subtract(position()).multiply(1, 0, 1);
        double d = off.length();
        Vec3 step = d <= speed ? off : off.scale(speed / d);
        setDeltaMovement(step.x, getDeltaMovement().y, step.z);
        return d < 0.12 && Math.abs(Mth.wrapDegrees(yaw - turned)) < 2;
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (herdId != null) {
            tag.putUUID("Herd", herdId);
        }
        tag.putInt("Storms", storms);
        tag.putBoolean("Tame", tame);
        tag.putInt("Coat", coat());
        tag.putInt("Shed", shed);
        if (home != null) {
            tag.put("Home", NbtUtils.writeBlockPos(home));
        }
        if (bringsGrown >= 0) {
            tag.putInt("BringsGrown", bringsGrown);
            tag.putInt("BringsYoung", bringsYoung);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        herdId = tag.hasUUID("Herd") ? tag.getUUID("Herd") : null;
        storms = tag.getInt("Storms");
        tame = tag.getBoolean("Tame");
        setCoat(tag.getInt("Coat"));
        shed = tag.getInt("Shed");
        home = NbtUtils.readBlockPos(tag, "Home").orElse(null);
        bringsGrown = tag.contains("BringsGrown") ? tag.getInt("BringsGrown") : -1;
        bringsYoung = tag.getInt("BringsYoung");
    }

    // ---------------------------------------------------------------- sounds

    @Override
    public int getAmbientSoundInterval() {
        return 260;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return Fauna.SHALEBUCK_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Fauna.SHALEBUCK_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Fauna.SHALEBUCK_DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(Fauna.SHALEBUCK_STEP.get(), 0.18f, 0.9f + random.nextFloat() * 0.2f);
    }

    @Override
    public float getVoicePitch() {
        return (isBaby() ? 1.55f : 1f) * (0.94f + random.nextFloat() * 0.12f);
    }
}
