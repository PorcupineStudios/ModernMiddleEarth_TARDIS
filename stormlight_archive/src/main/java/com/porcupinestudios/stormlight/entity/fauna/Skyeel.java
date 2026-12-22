package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.ringbearer.api.rig.RigDriver;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import com.porcupinestudios.ringbearer.api.rig.Rigs;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.CreatureStats;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * A skyeel (docs/plans/roshar-fauna.md): an eel that flies on lighter-than-air gas in pouches under its wings, trailed
 * by luckspren. Drawn on its rig ({@code rig/skyeel.json}): a body that swims through the air, rippling wings, its
 * pitch and roll from how it flies.
 * <p>
 * It soars over coasts and water; when hungry it picks prey below (fish under the surface, small animals, fish left
 * lying about), vents its gas and dives, ending in a rolling pounce; it curls up to eat; then, empty, it wriggles
 * clumsily to a hollow and curls there while its pouches fill, and lifts off again. Before a highstorm it comes down
 * into a hollow out of the wind and waits it out. Unafraid of people.
 */
public class Skyeel extends PathfinderMob implements RigHost {
    private static final ResourceLocation RIG = StormlightArchive.id("skyeel");
    static final FaunaTuning T = FaunaTuning.of("skyeel");
    private static CreatureStats stats;

    private static final EntityDataAccessor<CompoundTag> RIG_STATE =
            SynchedEntityData.defineId(Skyeel.class, EntityDataSerializers.COMPOUND_TAG);
    /** How full its pouches are, 0..1. */
    private static final EntityDataAccessor<Float> GAS = SynchedEntityData.defineId(Skyeel.class, EntityDataSerializers.FLOAT);
    /** Game tick its rolling pounce began (the roll is the body's tilt). */
    private static final EntityDataAccessor<Integer> ROLL_AT =
            SynchedEntityData.defineId(Skyeel.class, EntityDataSerializers.INT);

    public enum Mode { SOAR, DIVE, EAT, CRAWL, NEST }

    private final RigDriver rig;
    private final PathNavigation flyNav;
    private final PathNavigation groundNav;
    private final MoveControl flyMove;
    private final MoveControl groundMove;
    private boolean aloft;
    private Mode mode = Mode.SOAR;
    private int hunger;
    private float pitchNow;
    private float pitchPrev;
    private float rollNow;
    private float rollPrev;
    private float lastYaw;

    public Skyeel(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        rig = new RigDriver(this);
        setId(ENTITY_COUNTER.getAndAdd(RigDriver.MAX_PARTS + 1) + 1);
        flyMove = new FlyingMoveControl(this, 12, true);
        groundMove = new MoveControl(this);
        FlyingPathNavigation fly = new FlyingPathNavigation(this, level);
        fly.setCanOpenDoors(false);
        fly.setCanFloat(true);
        flyNav = fly;
        groundNav = new GroundPathNavigation(this, level);
        setAloft(true);
    }

    static CreatureStats stats() {
        if (stats == null) {
            stats = CreatureStats.load("skyeel");
        }
        return stats;
    }

    public static AttributeSupplier.Builder createAttributes() {
        CreatureStats s = stats();
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, s.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, s.get("movement_speed"))
                .add(Attributes.FLYING_SPEED, s.get("flying_speed"))
                .add(Attributes.ATTACK_DAMAGE, s.get("attack_damage"))
                .add(Attributes.FOLLOW_RANGE, 24);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RIG_STATE, new CompoundTag());
        builder.define(GAS, 1f);
        builder.define(ROLL_AT, -100);
    }

    public float gas() {
        return entityData.get(GAS);
    }

    public Mode mode() {
        return mode;
    }

    public boolean aloft() {
        return aloft;
    }

    /** Aloft: no weight (its gas bears it), the flier's controls. Grounded: weight, wriggling along the ground. */
    private void setAloft(boolean up) {
        aloft = up;
        setNoGravity(up);
        moveControl = up ? flyMove : groundMove;
        navigation.stop();
        navigation = up ? flyNav : groundNav;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation fly = new FlyingPathNavigation(this, level);
        fly.setCanFloat(true);
        return fly;
    }

    // ---------------------------------------------------------------- the rig

    @Override
    public RigDriver rig() {
        return rig;
    }

    @Nullable
    @Override
    public RigSkeleton findRig() {
        return Rigs.byId(level(), RIG);
    }

    @Override
    public float rigState(String key) {
        return RigBits.get(entityData, RIG_STATE, key);
    }

    @Override
    public void setRigState(String key, float value) {
        RigBits.set(entityData, RIG_STATE, key, value);
    }

    /** Nose up or down with its climb or dive, banked into its turns, and the full roll of a pounce. */
    @Override
    public float[] rigTilt(float partial) {
        float roll = Mth.lerp(partial, rollPrev, rollNow);
        float spin = 0;
        long age = level().getGameTime() - entityData.get(ROLL_AT);
        if (age >= 0 && age < 12) {
            float u = (age + partial) / 12f;
            spin = 360f * (u * u * (3 - 2 * u));
        }
        return new float[] {Mth.lerp(partial, pitchPrev, pitchNow), roll + spin};
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (rig != null) {
            rig.setIds(id);
        }
    }

    @Override
    public PartEntity<?>[] getParts() {
        return rig.parts();
    }

    @Override
    public boolean canCollideWith(Entity other) {
        return !rig.ownPart(other) && super.canCollideWith(other);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return rig.cullingBox(super.getBoundingBoxForCulling());
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return rig.dimensions(super.getDefaultDimensions(pose));
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        return false; // amphibious
    }

    // ---------------------------------------------------------------- spawning

    /** Over the coasts: open sky with water near. */
    public static boolean canSpawn(EntityType<Skyeel> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
            RandomSource random) {
        if (reason == MobSpawnType.SPAWN_EGG || reason == MobSpawnType.COMMAND) {
            return true;
        }
        if (!level.canSeeSky(pos) || level.getRawBrightness(pos, 0) <= 7) {
            return false;
        }
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-8, -3, -8), pos.offset(8, 1, 8))) {
            if (level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    /** Born aloft, its pouches full, a little over the ground. */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
            @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, reason, data);
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) {
            setPos(getX(), getY() + 4 + random.nextInt(8), getZ());
        }
        double lo = T.num("scale_min", 0.6);
        double hi = T.num("scale_max", 1.0);
        getAttribute(Attributes.SCALE).setBaseValue(lo + (hi - lo) * Math.pow(random.nextDouble(), 2.5));
        refreshDimensions();
        hunger = random.nextInt(T.ticks("hunger_ticks", 3600));
        return out;
    }

    // ---------------------------------------------------------------- the tick

    @Override
    public void tick() {
        super.tick();
        // body tilt from how it moves (both sides, from positions alone)
        pitchPrev = pitchNow;
        rollPrev = rollNow;
        Vec3 v = new Vec3(getX() - xo, getY() - yo, getZ() - zo);
        double flat = Math.sqrt(v.x * v.x + v.z * v.z);
        boolean flying = !onGround() && !isInWater();
        float wantPitch = flying && (flat > 0.02 || Math.abs(v.y) > 0.02)
                ? (float) Mth.clamp(Math.toDegrees(Math.atan2(v.y, Math.max(flat, 0.05))), -70, 50) : 0f;
        float turn = Mth.wrapDegrees(yBodyRot - lastYaw);
        lastYaw = yBodyRot;
        float wantRoll = flying ? Mth.clamp(-turn * 4f, -40f, 40f) : 0f;
        pitchNow += (wantPitch - pitchNow) * 0.2f;
        rollNow += (wantRoll - rollNow) * 0.15f;
        rig.tick();
        if (level().isClientSide) {
            if (isAlive() && every(4)) {
                RigBits.luckspren.accept(this);
            }
            return;
        }
        hunger++;
        if (aloft && gas() <= 0.01f) {
            setAloft(false);
        }
    }

    private void vent() {
        entityData.set(GAS, 0f);
        RigBits.sound(this, Fauna.SKYEEL_HISS.get(), 1f, 1f);
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.2, getZ(), 8, 0.3, 0.1, 0.3, 0.02);
        }
    }

    private void startRoll() {
        entityData.set(ROLL_AT, (int) level().getGameTime());
    }

    // ---------------------------------------------------------------- behaviour

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new BrainGoal());
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 6f) {
            @Override
            public boolean canUse() {
                return mode == Mode.SOAR && super.canUse();
            }
        });
    }

    /** Everything it does, as one state machine: soar, dive, eat, crawl, nest (refill or ride out a storm). */
    final class BrainGoal extends Goal {
        @Nullable
        private Vec3 waypoint;
        @Nullable
        private Entity prey;
        @Nullable
        private BlockPos hollow;
        private int left;
        private int crawlTicks;
        private Vec3 home;

        BrainGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return true;
        }

        @Override
        public void start() {
            home = position();
        }

        @Override
        public void tick() {
            switch (mode) {
                case SOAR -> soar();
                case DIVE -> dive();
                case EAT -> eat();
                case CRAWL -> crawl();
                case NEST -> nest();
            }
        }

        private void soar() {
            if (!aloft) {
                mode = Mode.CRAWL;
                return;
            }
            boolean storm = StormSense.coming(level(), getX(), getZ(), T.num("storm_sense_ticks", 1800));
            if (storm) { // come down out of the wind before it arrives
                hollow = StormSense.shelter(Skyeel.this, (int) T.num("shelter_radius", 32), 48);
                vent();
                setAloft(false);
                mode = Mode.CRAWL;
                crawlTicks = 0;
                return;
            }
            if (hunger > T.num("hunger_ticks", 3600) && every(10)) {
                prey = findPrey();
                if (prey != null) {
                    vent();
                    setNoGravity(false);
                    rig.playAction("dive", getYRot());
                    mode = Mode.DIVE;
                    left = T.ticks("dive_ticks", 60);
                    return;
                }
            }
            if (waypoint == null || position().distanceToSqr(waypoint) < 4 || random.nextInt(200) == 0) {
                waypoint = nextWaypoint();
                if (random.nextInt(4) == 0) {
                    RigBits.sound(Skyeel.this, Fauna.SKYEEL_CALL.get(), 1f, 1f);
                    rig.playAction("call", getYRot());
                }
            }
            if (waypoint != null) {
                getMoveControl().setWantedPosition(waypoint.x, waypoint.y, waypoint.z, T.num("soar_speed", 1.0));
            }
        }

        /** Somewhere round its range, a few blocks over the ground or water there; preferring over water. */
        @Nullable
        private Vec3 nextWaypoint() {
            for (int i = 0; i < 12; i++) {
                double r = 6 + random.nextDouble() * T.num("range", 28);
                double a = random.nextDouble() * Math.PI * 2;
                double x = home.x + Math.cos(a) * r;
                double z = home.z + Math.sin(a) * r;
                int ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
                boolean water = !level().getFluidState(new BlockPos(Mth.floor(x), ground - 1, Mth.floor(z))).isEmpty();
                if (!water && random.nextInt(3) != 0) {
                    continue;
                }
                double y = ground + T.num("soar_min", 5) + random.nextDouble() * (T.num("soar_max", 16) - T.num("soar_min", 5));
                Vec3 to = new Vec3(x, y, z);
                if (level().clip(new net.minecraft.world.level.ClipContext(position(), to,
                        net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                        Skyeel.this)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
                    return to;
                }
            }
            return null;
        }

        /** Prey below and ahead: a living catch or fish left lying about; the nearest. */
        @Nullable
        private Entity findPrey() {
            double r = T.num("hunt_radius", 20);
            AABB below = getBoundingBox().inflate(r, 0, r).expandTowards(0, -24, 0);
            Entity best = null;
            List<Entity> found = level().getEntities(Skyeel.this, below, e -> e.isAlive() && e.getY() < getY() - 1
                    && (e instanceof LivingEntity l && l.getType().is(Fauna.SKYEEL_PREY)
                        || e instanceof ItemEntity i && i.getItem().is(Fauna.SKYEEL_PREY_ITEMS)));
            for (Entity e : found) {
                if (best == null || distanceToSqr(e) < distanceToSqr(best)) {
                    best = e;
                }
            }
            return best;
        }

        private void dive() {
            left--;
            Entity p = prey;
            if (p == null || !p.isAlive() || left <= 0) {
                pounce(null);
                return;
            }
            Vec3 aim = p.position().add(p.getDeltaMovement().scale(4)).add(0, p.getBbHeight() * 0.5, 0);
            Vec3 d = aim.subtract(position());
            double speed = T.num("dive_speed", 0.85);
            setDeltaMovement(d.normalize().scale(speed));
            float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
            setYRot(yaw);
            setYBodyRot(yaw);
            if (d.length() < 1.4 + p.getBbWidth() || onGround() || isInWater()) {
                pounce(d.length() < 2.2 + p.getBbWidth() ? p : null);
            }
        }

        /** The rolling strike at the end of the dive; it eats what it caught. */
        private void pounce(@Nullable Entity caught) {
            startRoll();
            rig.playAction("pounce", getYRot());
            setNoGravity(false);
            boolean ate = false;
            if (caught instanceof ItemEntity item) {
                item.getItem().shrink(1);
                if (item.getItem().isEmpty()) {
                    item.discard();
                }
                ate = true;
            } else if (caught instanceof LivingEntity l) {
                ate = l.hurt(damageSources().mobAttack(Skyeel.this), (float) getAttributeValue(Attributes.ATTACK_DAMAGE))
                        && !l.isAlive();
            }
            prey = null;
            if (ate) {
                hunger = 0;
                mode = Mode.EAT;
                left = T.ticks("eat_ticks", 100);
                rig.playAction("curl", getYRot());
            } else {
                mode = Mode.CRAWL;
                crawlTicks = 0;
                hollow = null;
            }
        }

        private void eat() {
            navigation.stop();
            if (--left <= 0) {
                mode = Mode.CRAWL;
                crawlTicks = 0;
                hollow = null;
                return;
            }
            if (left % 24 == 0) {
                rig.playAction("chew", getYRot());
            }
        }

        /** Grounded and empty: wriggle to a hollow (out of the wind if a storm is coming), clumsily. */
        private void crawl() {
            crawlTicks++;
            if (aloft) {
                setAloft(false);
            }
            if (hollow == null && crawlTicks % 20 == 1) {
                hollow = findHollow();
            }
            if (hollow == null || crawlTicks > T.num("crawl_give_up", 400)
                    || position().distanceToSqr(Vec3.atBottomCenterOf(hollow)) < 1.5) {
                navigation.stop();
                mode = Mode.NEST;
                rig.playAction("curl", getYRot());
                return;
            }
            if (navigation.isDone() || crawlTicks % 40 == 0) {
                navigation.moveTo(hollow.getX() + 0.5, hollow.getY(), hollow.getZ() + 0.5, T.num("crawl_speed", 0.6));
            }
        }

        /** A hole or hollow: a spot walled on three sides or roofed; with a storm coming, the best lee in reach. */
        @Nullable
        private BlockPos findHollow() {
            if (StormSense.coming(level(), getX(), getZ(), T.num("storm_sense_ticks", 1800))) {
                BlockPos lee = StormSense.shelter(Skyeel.this, 16, 32);
                if (lee != null) {
                    return lee;
                }
            }
            BlockPos best = null;
            int bestWalls = 2;
            BlockPos here = blockPosition();
            for (int i = 0; i < 40; i++) {
                BlockPos p = StormSense.standing(Skyeel.this, here.getX() + random.nextInt(25) - 12,
                        here.getZ() + random.nextInt(25) - 12, here.getY());
                if (p == null) {
                    continue;
                }
                int walls = 0;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    walls += level().getBlockState(p.relative(d)).isSolid() ? 1 : 0;
                }
                walls += level().getBlockState(p.above()).isSolid() ? 1 : 0;
                if (walls > bestWalls || walls == bestWalls && best != null && p.distSqr(here) < best.distSqr(here)) {
                    best = p;
                    bestWalls = walls;
                }
            }
            return best;
        }

        /** Curled in its hollow, the pouches filling; off again when full, unless a storm is on or coming. */
        private void nest() {
            navigation.stop();
            float g = gas();
            if (g < 1) {
                entityData.set(GAS, Math.min(1f, g + 1f / T.ticks("refill_ticks", 1500)));
                if (every(200)) {
                    RigBits.sound(Skyeel.this, Fauna.SKYEEL_FILL.get(), 0.6f, 1f);
                }
            }
            if (every(60)) {
                rig.playAction("curl", getYRot());
            }
            boolean storm = StormSense.coming(level(), getX(), getZ(), T.num("storm_sense_ticks", 1800));
            if (gas() >= 1f && !storm) {
                setAloft(true);
                setDeltaMovement(0, 0.35, 0);
                RigBits.sound(Skyeel.this, Fauna.SKYEEL_FLAP.get(), 1f, 1f);
                home = position();
                waypoint = null;
                mode = Mode.SOAR;
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && aloft && source.getEntity() != null) {
            // startled aloft: away and up (it isn't afraid of people, but it won't be swatted)
            Vec3 away = position().subtract(source.getEntity().position()).normalize().scale(8).add(0, 5, 0);
            getMoveControl().setWantedPosition(getX() + away.x, getY() + away.y, getZ() + away.z, 1.6);
        }
        return hurt;
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Gas", gas());
        tag.putString("Mode", mode.name());
        tag.putInt("Hunger", hunger);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(GAS, tag.contains("Gas") ? tag.getFloat("Gas") : 1f);
        try {
            mode = Mode.valueOf(tag.getString("Mode"));
        } catch (IllegalArgumentException e) {
            mode = Mode.SOAR;
        }
        if (mode == Mode.DIVE) {
            mode = Mode.CRAWL;
        }
        hunger = tag.getInt("Hunger");
        setAloft(gas() > 0.01f && mode == Mode.SOAR);
    }

    // ---------------------------------------------------------------- sounds

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return mode == Mode.SOAR ? Fauna.SKYEEL_CALL.get() : null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Fauna.SKYEEL_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Fauna.SKYEEL_DEATH.get();
    }

    @Override
    public float getVoicePitch() {
        return (float) (1.2 - 0.3 * (getScale() - 1));
    }

    /**
     * Once every {@code n} ticks, in step with its goals: a mob checks whether its goals can start only on ticks where
     * its tick count plus its id is even, so {@code tickCount % n == 0} (n even) never comes true there for a mob with
     * an odd id, and a goal guarded by it never starts (CI: a chasmfiend that never went for the bait).
     */
    private boolean every(int n) {
        return (tickCount + getId()) % n == 0;
    }
}
