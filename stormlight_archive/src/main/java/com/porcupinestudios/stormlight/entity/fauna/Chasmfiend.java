package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.ringbearer.api.navigation.LargeNavigation;
import com.porcupinestudios.ringbearer.api.navigation.LevelVoxels;
import com.porcupinestudios.ringbearer.api.navigation.Steering;
import com.porcupinestudios.ringbearer.api.navigation.SurfaceWalker;
import com.porcupinestudios.ringbearer.api.rig.RigDriver;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import com.porcupinestudios.ringbearer.api.rig.Rigs;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.CreatureStats;
import com.porcupinestudios.stormlight.world.Realms;
import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * A chasmfiend: the greatshell of the Shattered Plains' chasms (docs/plans/roshar-fauna.md), on its rig
 * ({@code rig/chasmfiend.json}): fourteen legs, braced on the chasm walls where they reach, four foreclaws, a dozen
 * feeding claws, barbed mandibles and green eyes, schools of luckspren round it.
 * <p>
 * It prowls the chasm floors and eats carrion (anything that died down there, or meat thrown before it, which holds
 * its attention); it fights what comes near with claw slams, sweeps and bites, trumpeting as it begins. Leg wounds add
 * up until it topples, head low. A grown one climbs to a wide plateau before a highstorm, pupates in a chrysalis until
 * the storm has passed, then comes out larger and goes back down. In the chasms through a storm it hunkers, braced.
 */
public class Chasmfiend extends PathfinderMob implements Enemy, RigHost {
    private static final ResourceLocation RIG = StormlightArchive.id("chasmfiend");
    private static final ResourceLocation PUPA_ARMOR = StormlightArchive.id("pupa_armor");
    private static final ResourceLocation LEG_SLOW = StormlightArchive.id("leg_wounds");
    static final FaunaTuning T = FaunaTuning.of("chasmfiend");
    private static CreatureStats stats;

    private static final EntityDataAccessor<CompoundTag> RIG_STATE =
            SynchedEntityData.defineId(Chasmfiend.class, EntityDataSerializers.COMPOUND_TAG);
    /** Its body pitch now (climbing), degrees, synced so the clients tilt it too. */
    private static final EntityDataAccessor<Float> TILT =
            SynchedEntityData.defineId(Chasmfiend.class, EntityDataSerializers.FLOAT);
    /** Its body roll now (crawling sideways on a wall; positive lifts its left side), degrees, synced. */
    private static final EntityDataAccessor<Float> ROLL =
            SynchedEntityData.defineId(Chasmfiend.class, EntityDataSerializers.FLOAT);

    /**
     * Where it is in its life: prowling the chasms, climbing out, walking in, a pupa, climbing back down, crawling a
     * wall, leaping ({@link ChasmfiendLeap}).
     */
    public enum Life { PROWL, CLIMB_UP, WALK_IN, PUPA, CLIMB_DOWN, CRAWL, LEAP }

    private final RigDriver rig;
    private Life life = Life.PROWL;
    private int hunger;
    /** Ticks grown since it last pupated (or was born): past {@code mature_ticks} it is ready. */
    private long grown;
    private float legDamage;
    private int toppled;
    /** The most legs lost on one side when it last toppled from it (each further loss topples it again). */
    private int toppledAt;
    private boolean trumpeted;
    private int busy;
    private long pupaSince;
    private boolean pupaStormSeen;
    private int climbTicks;
    private Vec3 climbDir = Vec3.ZERO;
    @Nullable
    private BlockPos lifeGoal;
    private float tiltNow;
    private float tiltPrev;
    private float rollNow;
    private float rollPrev;
    /** Crawling along a wall past a blocked chasm floor: where it was going, which way along, how long, when next. */
    @Nullable
    private BlockPos crawlGoal;
    private Vec3 crawlAlong = Vec3.ZERO;
    private int crawlTicks;
    private int crawlCooldown;
    /** Where it was at the last crawl check, and how many checks in a row it has hardly moved: a short path whose end
     * it can't get to (beyond the blockage) still counts as walked once it is stuck in front of it. */
    private Vec3 crawlCheckAt;
    private int crawlStuck;
    /**
     * The crawl's body on the rock: it follows the wall's bumps, ledges and steps, onto a ceiling or round an edge,
     * whichever way up; null when not crawling. Whether it has reached the wall yet, and is coming off it.
     */
    @Nullable
    private SurfaceWalker crawler;
    private boolean crawlOnWall;
    private boolean crawlOff;
    /** Food it is making for (bait or carrion): what a crawl may head for, never a wander's random spot. */
    @Nullable
    private Vec3 seeking;
    /** Whether its size was chosen (by the spawner, a command or a test), so a spawn egg's roll doesn't change it. */
    private boolean sized;
    /** A strike to land at the action's cue: ticks to go, which. */
    private int strikeIn = -1;
    private String strikeKind = "";
    /** Its limbs' health and its grip (ChasmfiendFight). */
    private final ChasmfiendFight fight = new ChasmfiendFight(this);
    /** Its way to where walking can't reach (climbing and going down included): {@link ChasmfiendRoute}. */
    private final ChasmfiendRoute route = new ChasmfiendRoute(this);
    /** Its leap: across chasms, off walls onto prey below, onto walls. */
    private final ChasmfiendLeap leap = new ChasmfiendLeap(this);
    /** Just landed a leap: its claws go for whoever is left at once (the fight's grab, no waiting its turn). */
    private boolean grabNow;
    /** Whether the climb under way is part of a route (it goes on with the route after), and a route descent's floor. */
    private boolean routed;
    private double routeFloor = Double.NaN;

    public Chasmfiend(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        rig = new RigDriver(this);
        setId(ENTITY_COUNTER.getAndAdd(RigDriver.MAX_PARTS + 1) + 1);
        xpReward = 80;
        moveControl = new com.porcupinestudios.ringbearer.api.navigation.SteeringMoveControl(this);
    }

    static CreatureStats stats() {
        if (stats == null) {
            stats = CreatureStats.load("chasmfiend");
        }
        return stats;
    }

    public static AttributeSupplier.Builder createAttributes() {
        CreatureStats s = stats();
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, s.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, s.get("movement_speed"))
                .add(Attributes.ATTACK_DAMAGE, s.get("attack_damage"))
                .add(Attributes.ARMOR, s.get("armor"))
                .add(Attributes.ARMOR_TOUGHNESS, s.get("armor_toughness"))
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, s.get("follow_range"))
                .add(Attributes.STEP_HEIGHT, s.get("step_height"))
                .add(Attributes.SAFE_FALL_DISTANCE, 40);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RIG_STATE, new CompoundTag());
        builder.define(TILT, 0f);
        builder.define(ROLL, 0f);
    }

    public Life life() {
        return life;
    }

    ChasmfiendFight fight() {
        return fight;
    }

    /** Its attack damage now (its size's). */
    double attackDamage() {
        return getAttributeValue(Attributes.ATTACK_DAMAGE);
    }

    /** Whether a limb (a part name: legs_3_left, claw_right, arm_left) has been cut off. */
    public boolean limbLost(String part) {
        return fight.lost(part);
    }

    /** Whether the carapace plate over a body part (shell, back, head...) has come off, baring the flesh. */
    public boolean plateOff(String part) {
        return fight.bared(part);
    }

    /** Carapace plates still on (nine whole). */
    public int platesLeft() {
        return fight.plates();
    }

    /** The most one of its blows does to {@code e} (a player is never killed outright by one). */
    public static float cappedHit(LivingEntity e, float damage) {
        return ChasmfiendFight.capped(e, damage);
    }

    /** Who its claw holds, or null. */
    @Nullable
    public Entity held() {
        return fight.held();
    }

    /** Its claw ("left", "right") closes on {@code e} now, if it can (commands and tests; the fight does it itself). */
    public boolean seize(LivingEntity e, String side) {
        return fight.seize(e, side);
    }

    public boolean toppled() {
        return toppled > 0;
    }

    public boolean pupa() {
        return rig.hidden();
    }

    public float legDamage() {
        return legDamage;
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

    @Override
    public boolean rigLeaping() {
        return rigState("leap") > 0;
    }

    @Override
    public boolean rigAutoHide() {
        return false; // it pupates on cue, not when idle
    }

    @Override
    public float[] rigTilt(float partial) {
        float t = Mth.lerp(partial, tiltPrev, tiltNow);
        float r = Mth.lerp(partial, rollPrev, rollNow);
        return t == 0 && r == 0 ? null : new float[] {t, r};
    }

    @Override
    public boolean rigAlly(Entity other) {
        return other instanceof Chasmfiend;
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
        return true;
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

    /**
     * Its collision box is its core, not its whole span: the body between the legs ({@code core_width} of the rig's
     * width, {@code core_height} of its height). The legs reach out over the rest and brace on the chasm walls, so a big
     * one walks (and paths) along a chasm narrower than its legs' span; its parts are still hit where they are.
     */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        if (rig == null) { // still constructing
            return super.getDefaultDimensions(pose);
        }
        EntityDimensions d = rig.dimensions(super.getDefaultDimensions(pose));
        if (rig.hidden()) {
            return d;
        }
        return EntityDimensions.scalable(d.width() * (float) T.num("core_width", 0.55),
                d.height() * (float) T.num("core_height", 0.75)).withEyeHeight(d.eyeHeight());
    }

    @Override
    public boolean isPushable() {
        return !rig.still() && life != Life.PUPA;
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (!rig.still()) {
            super.knockback(strength * 0.1, x, z);
        }
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new LargeNavigation(this, level);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (!level().isClientSide || !Steering.lerpTo(this, x, y, z, yRot)) {
            super.lerpTo(x, y, z, yRot, xRot, steps);
        }
    }

    @Override
    public void aiStep() {
        if (level().isClientSide && life == Life.PROWL && tiltNow == 0 && rollNow == 0 && !rigLeaping()) {
            Steering.step(this);
        }
        super.aiStep();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ---------------------------------------------------------------- spawning

    /** Only on a chasm floor of the Shattered Plains (its spawner checks the room; eggs go anywhere). */
    public static boolean canSpawn(EntityType<Chasmfiend> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
            RandomSource random) {
        return reason == MobSpawnType.SPAWN_EGG || reason == MobSpawnType.COMMAND
                || level.getBiome(pos).unwrapKey().map(k -> k.location().getPath().equals("shattered_plains_chasm"))
                        .orElse(false);
    }

    /**
     * Its size (the scale attribute): a young one about half grown, a grown one near its full length, elders and the
     * rare ancients well past it. Health grows with its area, its blows with its size.
     */
    public void setSize(double scale) {
        sized = true;
        getAttribute(Attributes.SCALE).setBaseValue(scale);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(stats().get("max_health") * scale * scale);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(stats().get("attack_damage") * Math.max(0.5, scale));
        setHealth(getMaxHealth());
        refreshDimensions();
    }

    /**
     * A size picked from {@code sizes} in {@code fauna/chasmfiend.json}: size classes, each a {@code weight} (how
     * often) and a {@code min}..{@code max} scale. The defaults: young 0.45-0.7 (30), grown 0.85-1.1 (50), elder
     * 1.3-1.7 (15), ancient 2.0-2.6 (5).
     */
    public static double rollSize(RandomSource rnd) {
        com.google.gson.JsonArray sizes = T.array("sizes");
        double[][] table = { {30, 0.45, 0.7}, {50, 0.85, 1.1}, {15, 1.3, 1.7}, {5, 2.0, 2.6} };
        if (sizes != null && !sizes.isEmpty()) {
            table = new double[sizes.size()][];
            for (int i = 0; i < sizes.size(); i++) {
                var o = sizes.get(i).getAsJsonObject();
                double min = o.has("min") ? o.get("min").getAsDouble() : 1;
                table[i] = new double[] {o.has("weight") ? o.get("weight").getAsDouble() : 1, min,
                        o.has("max") ? o.get("max").getAsDouble() : min};
            }
        }
        double total = 0;
        for (double[] c : table) {
            total += Math.max(0, c[0]);
        }
        double pick = rnd.nextDouble() * total;
        for (double[] c : table) {
            pick -= Math.max(0, c[0]);
            if (pick <= 0) {
                return c[1] + rnd.nextDouble() * (c[2] - c[1]);
            }
        }
        return 1;
    }

    /** Spawned without a size (an egg, /summon): it gets one from the size table. */
    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty, MobSpawnType reason,
            @Nullable net.minecraft.world.entity.SpawnGroupData data) {
        if (!sized) {
            setSize(rollSize(random));
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    public boolean grownUp() {
        return getScale() >= T.num("adult_scale", 0.8);
    }

    // ---------------------------------------------------------------- hurt, toppling, death

    @Override
    public boolean hurt(DamageSource source, float amount) {
        String part = rig.lastPartHit(0);
        if ("mouth".equals(part) && toppled > 0) { // head down: a blade up through the mouth's roof (canon's kill)
            amount *= (float) T.num("toppled_mouth_damage", 3.0);
        }
        float onPlate = amount;
        if (fight.bared(part)) { // its plate torn off there: soft flesh, the weak spot
            amount *= (float) T.num("flesh_damage", 3.0);
        }
        if (part == null && source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE) && !level().isClientSide
                && isAlive()) {
            // fire doesn't harm the greatshell itself (fire immune), but it chars its carapace off, plate by plate
            fight.burn(onPlate);
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            // its carapace takes the blow where it lands, and comes off in plates
            if (part != null) {
                fight.hitPlate(part, source, onPlate);
            }
            // each limb has its own health: cut through, it comes off; legs enough off one side topple it
            if (part != null && fight.hit(part, source, amount)) {
                updateLegSlow();
                int most = Math.max(fight.lostLegs(1), fight.lostLegs(-1));
                if ((part.startsWith("legs_") || part.startsWith("thigh_")) && toppled <= 0 && life == Life.PROWL
                        && most >= T.num("topple_lost_legs", 3) && most > toppledAt) {
                    toppledAt = most;
                    topple();
                }
            }
            if (part != null && part.startsWith("legs_") && toppled <= 0 && life == Life.PROWL) {
                legDamage += amount;
                if (legDamage >= getMaxHealth() * T.num("topple_share", 0.1)) {
                    topple();
                }
                updateLegSlow();
            }
            if (level() instanceof ServerLevel sl) { // violet ichor
                sl.sendParticles(new DustParticleOptions(new Vector3f(0.42f, 0.24f, 0.55f), 2.2f), getX(),
                        getY() + getBbHeight() * 0.5, getZ(), 18, getBbWidth() * 0.4, getBbHeight() * 0.3,
                        getBbWidth() * 0.4, 0.05);
            }
        }
        return hurt;
    }

    /** Its legs cut from under it: down on its belly, head low, for a while. */
    private void topple() {
        toppled = T.ticks("topple_ticks", 120);
        legDamage *= 0.4f;
        strikeIn = -1;
        rig.playAction("topple", getYRot());
        navigation.stop();
        RigBits.sound(this, Fauna.CHASMFIEND_HURT.get(), 3f, 0.7f);
    }

    /** Wounded legs slow it. */
    private void updateLegSlow() {
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        speed.removeModifier(LEG_SLOW);
        // wounds, and every leg lost (the rest carry it)
        double k = Math.min(0.75, Math.min(0.6, legDamage / getMaxHealth() * 2)
                + fight.lostLegs(0) * T.num("leg_loss_slow", 0.06));
        if (k > 0.02) {
            speed.addTransientModifier(new AttributeModifier(LEG_SLOW, -k,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** Its gemheart: a great emerald from a grown one, a large one from the young. Pupae give theirs too. */
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        spawnAtLocation(new ItemStack(grownUp() ? Fauna.GREAT_GEMHEART.get() : Fauna.LARGE_GEMHEART.get()));
        // its violet ichor bursts over whoever brings it down
        level.sendParticles(new DustParticleOptions(new Vector3f(0.42f, 0.24f, 0.55f), 3f), getX(),
                getY() + getBbHeight() * 0.4, getZ(), (int) T.num("death_ichor", 120), getBbWidth() * 0.5,
                getBbHeight() * 0.3, getBbWidth() * 0.5, 0.15);
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (level().isClientSide && deathTime % 2 == 0) {
            RigBits.smokespren.accept(this); // silver wisps leaving the body
        }
    }

    // ---------------------------------------------------------------- carrion

    /** Where things died lately, per level: what chasmfiends come to eat. */
    private record Carrion(Vec3 at, long until, float size) {}

    private static final Map<ResourceKey<Level>, ArrayDeque<Carrion>> CARRION = new HashMap<>();

    static void registerEvents() {
        NeoForge.EVENT_BUS.addListener(ChasmfiendFight::onMount);
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            LivingEntity dead = e.getEntity();
            if (dead.level() instanceof ServerLevel level && Realms.isRoshar(level) && !(dead instanceof Chasmfiend)
                    && dead.getBbHeight() >= 0.5f) {
                ArrayDeque<Carrion> list = CARRION.computeIfAbsent(level.dimension(), k -> new ArrayDeque<>());
                list.addLast(new Carrion(dead.position(), level.getGameTime() + T.ticks("carrion_ticks", 6000),
                        dead.getBbWidth() * dead.getBbHeight()));
                while (list.size() > 64) {
                    list.removeFirst();
                }
            }
        });
    }

    /** The nearest carrion within reach (expired ones forgotten), or null. */
    @Nullable
    private Vec3 nearestCarrion(double radius) {
        ArrayDeque<Carrion> list = CARRION.get(level().dimension());
        if (list == null) {
            return null;
        }
        long now = level().getGameTime();
        Vec3 best = null;
        for (Iterator<Carrion> it = list.iterator(); it.hasNext(); ) {
            Carrion c = it.next();
            if (c.until() < now) {
                it.remove();
            } else if (c.at().distanceToSqr(position()) < radius * radius
                    && (best == null || c.at().distanceToSqr(position()) < best.distanceToSqr(position()))) {
                best = c.at();
            }
        }
        return best;
    }

    private void eatCarrionAt(Vec3 at) {
        ArrayDeque<Carrion> list = CARRION.get(level().dimension());
        if (list != null) {
            list.removeIf(c -> c.at().distanceToSqr(at) < 16);
        }
    }

    // ---------------------------------------------------------------- the tick

    @Override
    public void tick() {
        super.tick();
        tiltPrev = tiltNow;
        float want = entityData.get(TILT);
        // in a leap it turns in the air (off a wall, nose up, to nose down at its prey) much faster than it tilts on rock
        float turn = rigLeaping() ? (float) T.num("leap_turn_rate", 8) : 3f;
        tiltNow += Mth.clamp(want - tiltNow, -turn, turn);
        rollPrev = rollNow;
        rollNow += Mth.clamp(entityData.get(ROLL) - rollNow, -Math.max(4f, turn), Math.max(4f, turn));
        rig.tick();
        if (level().isClientSide) {
            if (isAlive() && !pupa() && every(3)) {
                RigBits.luckspren.accept(this);
            }
            return;
        }
        if (life == Life.CRAWL && isAlive()) {
            crawl();
        }
        leap.tickCooldown();
        if (life == Life.LEAP) {
            if (isAlive()) {
                leap.tick();
            } else {
                leap.end();
            }
        }
        // climbs move themselves every tick, like crawling (goals tick every other one, and CI showed a climber left to
        // travel() holding still at the foot of its wall)
        if (isAlive() && life == Life.CLIMB_UP) {
            climbUp();
        } else if (isAlive() && life == Life.CLIMB_DOWN) {
            climbDown();
        }
        if (busy > 0) {
            busy--;
        }
        if (toppled > 0) {
            toppled--;
            navigation.stop();
            if (toppled == 0) {
                updateLegSlow();
            }
        }
        if (strikeIn >= 0 && strikeIn-- == 0) {
            landStrike(strikeKind);
        }
        fight.tick();
        if (life == Life.PROWL && isAlive()) { // it lists toward the side that lost more legs
            entityData.set(ROLL, fight.list());
        }
        hunger++;
        if (life == Life.PROWL) {
            grown++;
        }
        if (every(200) && legDamage > 0) {
            legDamage = Math.max(0, legDamage - getMaxHealth() * 0.01f); // wounds close slowly
            updateLegSlow();
        }
        if (getTarget() == null) {
            trumpeted = false;
        }
        if (crawlCooldown > 0) {
            crawlCooldown--;
        }
        if (!route.active() && life == Life.PROWL) {
            route.tick(); // counts its cooldown down
        }
        if (life == Life.PROWL && toppled <= 0 && busy <= 0 && crawlCooldown <= 0 && !route.active() && every(20)) {
            maybeCrawl();
        }
    }

    // ---------------------------------------------------------------- attacks

    private float scaleK() {
        return getScale();
    }

    /** Starts an attack: the action plays, the blow lands at its cue. */
    private void attack(String kind) {
        int len = rig.playAction(kind, getYRot());
        busy = Math.max(busy, len);
        strikeKind = kind;
        strikeIn = switch (kind) {
            case "slam" -> 15;
            case "sweep" -> 13;
            case "grab_left", "grab_right" -> 12;
            case "bite_held" -> 12;
            default -> 10;
        };
        navigation.stop();
        if (kind.equals("slam")) {
            RigBits.sound(this, Fauna.CHASMFIEND_CLICK.get(), 2f, 0.8f);
        }
    }

    private void landStrike(String kind) {
        float base = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        float s = scaleK();
        java.util.function.Predicate<LivingEntity> spare = e -> e instanceof Chasmfiend;
        // no one blow kills a player outright (max_hit_share): the grip and the jaws do
        java.util.function.ToDoubleFunction<LivingEntity> hit = e -> ChasmfiendFight.capped(e, base);
        switch (kind) {
            case "slam" -> {
                float[] l = T.point("claw_upper_left_tip", -30, 20, -120);
                float[] r = T.point("claw_upper_right_tip", 30, 20, -120);
                java.util.function.ToDoubleFunction<LivingEntity> slam = e -> ChasmfiendFight.capped(e, base * 1.5f);
                if (fight.hasClaw("left")) {
                    RigBits.strike(this, "claw_upper_left", l[0], l[1], l[2], 3.0 * s, slam, 1.2, spare);
                }
                if (fight.hasClaw("right")) {
                    RigBits.strike(this, "claw_upper_right", r[0], r[1], r[2], 3.0 * s, slam, 1.2, spare);
                }
                RigBits.sound(this, Fauna.CHASMFIEND_SLAM.get(), 3f, 0.9f);
            }
            case "sweep" -> {
                float[] l = T.point("claw_upper_left_tip", -30, 20, -120);
                float[] m = T.point("claw_lower_left_tip", -26, 30, -110);
                if (fight.hasClaw("left")) {
                    RigBits.strike(this, "claw_upper_left", l[0], l[1], l[2], 3.5 * s, hit, 2.0, spare);
                }
                if (!fight.lost("arm_left")) {
                    RigBits.strike(this, "claw_lower_left", m[0], m[1], m[2], 3.0 * s,
                            e -> ChasmfiendFight.capped(e, base * 0.8f), 1.6, spare);
                }
                RigBits.sound(this, Fauna.CHASMFIEND_SLAM.get(), 2f, 1.2f);
            }
            case "grab_left", "grab_right" -> { // the claw closes on the nearest in its pincer's reach
                String side = kind.substring(5);
                float[] g = T.point("claw_upper_" + side + "_grip", side.equals("left") ? 26 : -26, 26, -104);
                Vec3 at = rig.bonePoint("claw_upper_" + side, g[0], g[1], g[2]);
                double r = T.num("grab_radius", 2.5) * s;
                LivingEntity best = null;
                for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r),
                        e -> e != this && e.isAlive() && !spare.test(e) && !rig.ownPart(e) && !e.isPassenger())) {
                    if (best == null || e.distanceToSqr(at) < best.distanceToSqr(at)) {
                        best = e;
                    }
                }
                if (best == null || !fight.seize(best, side)) {
                    RigBits.sound(this, Fauna.CHASMFIEND_CLICK.get(), 2f, 1.3f); // snapped shut on nothing
                    rig.stopAction();
                    busy = 0;
                }
            }
            case "bite_held" -> {
                fight.biteHeld();
                RigBits.sound(this, Fauna.CHASMFIEND_CLICK.get(), 3f, 0.8f);
            }
            default -> {
                float[] j = T.point("jaws", 0, 8, -96);
                RigBits.strike(this, "head", j[0], j[1], j[2], 2.4 * s,
                        e -> ChasmfiendFight.capped(e, base * 1.2f), 0.6, spare);
                RigBits.sound(this, Fauna.CHASMFIEND_CLICK.get(), 2f, 1.1f);
            }
        }
    }

    /** Where its jaws are now. */
    public Vec3 jaws() {
        float[] j = T.point("jaws", 0, 8, -96);
        return rig.bonePoint("head", j[0], j[1], j[2]);
    }

    /** A hold's end: the claw brings them to its jaws, and the bite lands at the action's cue. */
    void biteHeld() {
        int len = rig.playAction("bite", getYRot());
        busy = Math.max(busy, len);
        strikeKind = "bite_held";
        strikeIn = 10;
        navigation.stop();
    }

    // ---- the one held rides its claw (so it moves with it smoothly on every client)

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return fight.mayHold(passenger);
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction move) {
        if (hasPassenger(passenger)) {
            Vec3 at = fight.holdPoint(passenger);
            move.accept(passenger, at.x, at.y, at.z);
        }
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    public void trumpet() {
        int len = rig.playAction("trumpet", getYRot());
        busy = Math.max(busy, len);
        navigation.stop();
        RigBits.sound(this, Fauna.CHASMFIEND_TRUMPET.get(), 6f, 1f);
        trumpeted = true;
    }

    // ---------------------------------------------------------------- goals

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new LifeGoal());
        goalSelector.addGoal(1, new HunkerGoal());
        goalSelector.addGoal(2, new FightGoal());
        goalSelector.addGoal(3, new FeedGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8, 0.002f) {
            @Override
            public boolean canUse() {
                return life == Life.PROWL && toppled <= 0 && busy <= 0 && super.canUse();
            }
        });
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                p -> (life == Life.PROWL || life == Life.CRAWL) && toppled <= 0 && p.getY() < getY() + T.num("reach_up", 10)
                        && distanceToSqr(p) < sq(feeding() ? T.num("feed_ignore", 7)
                                : p.getY() < getY() - T.num("ambush_below", 3) ? T.num("ambush_radius", 32)
                                : T.num("aggro_radius", 20))));
    }

    private static double sq(double v) {
        return v * v;
    }

    private boolean feeding;

    private boolean feeding() {
        return feeding;
    }

    /** The fight: trumpet first, then whichever blow reaches: bite at the head, slam ahead, sweep to the side. */
    final class FightGoal extends Goal {
        private int cooldown;
        private int repath;
        /** Attacks to go before it tries its grip again. */
        private int grabWait;

        FightGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = getTarget();
            return t != null && t.isAlive() && life == Life.PROWL && toppled <= 0;
        }

        @Override
        public void start() {
            if (!trumpeted) {
                trumpet();
            }
        }

        @Override
        public void tick() {
            LivingEntity t = getTarget();
            if (t == null || busy > 0 || toppled > 0) {
                return;
            }
            getLookControl().setLookAt(t, 10f, 20f);
            float s = scaleK();
            double toJaws = jaws().distanceTo(t.position().add(0, t.getBbHeight() * 0.5, 0));
            Vec3 rel = t.position().subtract(position());
            double flat = Math.sqrt(rel.x * rel.x + rel.z * rel.z);
            float angle = Math.abs(Mth.wrapDegrees((float) (Mth.atan2(rel.z, rel.x) * Mth.RAD_TO_DEG) - 90f - getYRot()));
            if (cooldown > 0) {
                cooldown--;
            }
            if (grabNow) { // down from a leap: straight for them
                grabNow = false;
                grabWait = 0;
                cooldown = 0;
            }
            if (cooldown <= 0) {
                // a great claw free and the target in its reach ahead: it seizes them
                double yr = Math.toRadians(getYRot()); // its left is (cos, sin) of its yaw
                String side = rel.x * Math.cos(yr) + rel.z * Math.sin(yr) > 0 ? "left" : "right";
                if (!fight.hasClaw(side)) {
                    side = side.equals("left") ? "right" : "left";
                }
                if (!fight.holding() && fight.hasClaw(side) && angle < 50 && flat < T.num("grab_reach", 9) * s
                        && --grabWait <= 0 && t.getBbWidth() < getBbWidth() * 0.8f) {
                    attack("grab_" + side);
                    grabWait = T.ticks("grab_every", 3);
                    cooldown = T.ticks("attack_cooldown", 20) + 10;
                    return;
                }
                if (toJaws < T.num("bite_reach", 4.5) * s) {
                    attack("bite");
                    cooldown = T.ticks("attack_cooldown", 20);
                    return;
                }
                if (angle < 30 && flat < T.num("slam_reach", 13) * s && (fight.hasClaw("left") || fight.hasClaw("right"))) {
                    attack("slam");
                    cooldown = T.ticks("attack_cooldown", 20) + 10;
                    return;
                }
                if (angle < 95 && flat < T.num("sweep_reach", 11) * s) {
                    attack("sweep");
                    cooldown = T.ticks("attack_cooldown", 20);
                    return;
                }
            }
            if (!route.active() && leap.consider(t, false)) { // now and then it leaps at them rather than walk
                return;
            }
            if (route.active()) { // on a route that climbs or goes down to it; a fresh one if it moved far
                Vec3 g = route.goal();
                if (g != null && g.distanceToSqr(t.position()) > sq(T.num("route_replan_distance", 8))) {
                    route.clear();
                } else {
                    route.tick();
                    return;
                }
            }
            if (--repath <= 0) {
                repath = 10;
                navigation.moveTo(t, T.num("charge_speed", 1.25));
                var path = navigation.getPath();
                // the walking path doesn't get there (up on a plateau, down in a chasm): work out a route that climbs.
                // Its end is checked too, since a path "reaches" a target within its accuracy, ten blocks up a cliff
                var end = path == null ? null : path.getEndNode();
                boolean short_ = path == null || !path.canReach() || end == null
                        || Math.abs(end.y - t.getY()) > maxUpStep() + 1
                        || sq(end.x + 0.5 - t.getX()) + sq(end.z + 0.5 - t.getZ()) > sq(getBbWidth() + 3);
                if (short_ && leap.consider(t, true)) { // across the chasm, or onto the wall between
                    return;
                }
                if (short_ && route.plan(t.position(), true)) {
                    route.tick();
                }
            }
        }

        @Override
        public void stop() {
            navigation.stop();
        }
    }

    /**
     * Feeding: on carrion in the chasm, or meat thrown before it. While it feeds it ignores all but those right by it
     * (as Shallan kept one busy with the dead from a fallen bridge).
     */
    final class FeedGoal extends Goal {
        @Nullable
        private Vec3 food;
        @Nullable
        private ItemEntity bait;
        private int eating;

        FeedGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (life != Life.PROWL || toppled > 0 || !every(10)) {
                return false;
            }
            List<ItemEntity> baits = level().getEntitiesOfClass(ItemEntity.class,
                    getBoundingBox().inflate(T.num("bait_radius", 24)), i -> i.getItem().is(Fauna.CHASMFIEND_BAIT));
            bait = null;
            for (ItemEntity i : baits) {
                if (bait == null || i.distanceToSqr(Chasmfiend.this) < bait.distanceToSqr(Chasmfiend.this)) {
                    bait = i;
                }
            }
            if (bait != null) {
                food = bait.position();
                return true;
            }
            if (hunger < T.num("hunger_ticks", 9000) || getTarget() != null) {
                return false;
            }
            food = nearestCarrion(T.num("carrion_radius", 40));
            return food != null;
        }

        @Override
        public boolean canContinueToUse() {
            return food != null && toppled <= 0 && (getTarget() == null || feeding && getTarget().distanceTo(
                    Chasmfiend.this) > T.num("feed_ignore", 7)) && life == Life.PROWL;
        }

        @Override
        public void start() {
            eating = 0;
            feeding = true;
            setTarget(null);
        }

        @Override
        public void tick() {
            if (food == null) {
                return;
            }
            if (bait != null && bait.isAlive()) {
                food = bait.position();
            }
            getLookControl().setLookAt(food.x, food.y, food.z);
            if (jaws().distanceToSqr(food) > sq(3 * scaleK()) && eating == 0) {
                seeking = food;
                if (navigation.isDone() || every(20)) {
                    navigation.moveTo(food.x, food.y, food.z, 1.0);
                }
                return;
            }
            navigation.stop();
            if (eating % 60 == 0) {
                rig.playAction("feed", getYRot());
                RigBits.sound(Chasmfiend.this, Fauna.CHASMFIEND_FEED.get(), 2f, 1f);
                for (ItemEntity i : level().getEntitiesOfClass(ItemEntity.class, new AABB(BlockPos.containing(food))
                        .inflate(3), i -> i.getItem().is(Fauna.CHASMFIEND_BAIT))) {
                    i.getItem().shrink(1);
                    if (i.getItem().isEmpty()) {
                        i.discard();
                    }
                }
            }
            if (++eating >= T.ticks("feed_ticks", 240)) {
                hunger = 0;
                eatCarrionAt(food);
                food = null;
            }
        }

        @Override
        public void stop() {
            feeding = false;
            seeking = null;
            food = null;
            bait = null;
        }
    }

    /** Through a highstorm in the chasms (and the flood it brings): braced and low, until it passes. */
    final class HunkerGoal extends Goal {
        HunkerGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return life == Life.PROWL && getTarget() == null && every(20)
                    && StormSense.storming(level(), getX(), getZ());
        }

        @Override
        public boolean canContinueToUse() {
            return getTarget() == null && StormSense.storming(level(), getX(), getZ());
        }

        @Override
        public void tick() {
            navigation.stop();
            if (rig.action() == null || !"hunker".equals(rig.action())) {
                rig.playAction("hunker", getYRot());
            }
        }

        @Override
        public void stop() {
            if ("hunker".equals(rig.action())) {
                rig.stopAction();
            }
        }
    }

    /**
     * Its life: a grown one, with a highstorm due, climbs out of the chasm to a wide plateau and pupates there until
     * the storm has passed; then it comes out bigger and climbs back down.
     */
    final class LifeGoal extends Goal {
        LifeGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (life != Life.PROWL) {
                return true;
            }
            if (!grownUp() || grown < T.num("mature_ticks", 48000) || getTarget() != null || toppled > 0
                    || !every(100)) {
                return false;
            }
            if (!StormSense.coming(level(), getX(), getZ(), T.num("pupate_lead_ticks", 9000))
                    || StormSense.storming(level(), getX(), getZ())) {
                return false;
            }
            return beginClimbUp();
        }

        @Override
        public boolean canContinueToUse() {
            return life != Life.PROWL && isAlive();
        }

        @Override
        public void tick() {
            switch (life) {
                case WALK_IN -> walkIn();
                case PUPA -> pupaTick();
                case CLIMB_UP, CLIMB_DOWN -> { } // ticked every tick from the entity's tick
                case CRAWL -> { } // ticked every tick from the entity's tick (goals tick every other one)
                default -> { }
            }
        }
    }

    /** Pupates now where it stands (commands and tests; the life goal comes here after walking in). */
    public void pupate() {
        life = Life.PUPA;
        navigation.stop();
        setNoGravity(false);
        entityData.set(TILT, 0f);
        entityData.set(ROLL, 0f);
        rig.setHidden(true);
        pupaSince = level().getGameTime();
        pupaStormSeen = false;
        var armor = getAttribute(Attributes.ARMOR);
        armor.removeModifier(PUPA_ARMOR);
        armor.addTransientModifier(new AttributeModifier(PUPA_ARMOR, -T.num("pupa_armor_loss", 12),
                AttributeModifier.Operation.ADD_VALUE));
    }

    /** Comes out of the chrysalis, larger, and heads back down into the chasms. */
    public void emerge() {
        rig.setHidden(false);
        fight.mend(); // its lost limbs grow back in the chrysalis
        toppledAt = 0;
        getAttribute(Attributes.ARMOR).removeModifier(PUPA_ARMOR);
        double next = Math.max(getScale(), Math.min(T.num("max_scale", 2.6), getScale() * T.num("pupa_growth", 1.12)));
        float share = getHealth() / getMaxHealth();
        getAttribute(Attributes.SCALE).setBaseValue(next);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(stats().get("max_health") * next * next);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(stats().get("attack_damage") * Math.max(0.5, next));
        setHealth(getMaxHealth() * Math.max(share, 0.8f));
        refreshDimensions();
        grown = 0;
        life = Life.CLIMB_DOWN;
        lifeGoal = null;
        climbTicks = 0;
        trumpet();
    }

    private void pupaTick() {
        navigation.stop();
        if (!every(20)) {
            return;
        }
        if (StormSense.storming(level(), getX(), getZ())) {
            pupaStormSeen = true;
        }
        long age = level().getGameTime() - pupaSince;
        boolean after = pupaStormSeen && !StormSense.storming(level(), getX(), getZ());
        if (age > T.num("pupa_min_ticks", 2400) && after || age > T.num("pupa_max_ticks", 96000)) {
            emerge();
        }
    }

    // ---- climbing: up a chasm wall to a plateau, and back down

    /**
     * What it can do now, for {@link ChasmfiendRoute}'s planner: its box (as tall as its raised head), step, and how far
     * it climbs (none on too few legs).
     */
    com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Ability ability() {
        double step = maxUpStep();
        return new com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Ability(getBbWidth(),
                Math.max(getBbHeight(), rig.headroom() + 0.5), step,
                Math.max(step, T.num("route_drop", 3) * scaleK()), fight.canClimb() ? T.num("max_climb", 60) : 0,
                2 * rig.reachFromCentre(), T.num("route_climb_cost", 2.5), T.num("route_down_cost", 1.5));
    }

    /** A route's climb: up the wall along {@code dir} from where it stands, head first, then on with the route. */
    void routeClimbUp(Vec3 dir) {
        climbDir = dir;
        routed = true;
        life = Life.CLIMB_UP;
        climbTicks = 0;
        overU = Double.NaN;
        navigation.stop();
    }

    /** A route's descent: over the edge along {@code dir}, head first down to the floor at {@code floor}, then on. */
    void routeClimbDown(Vec3 dir, double floor) {
        climbDir = dir;
        routed = true;
        routeFloor = floor;
        life = Life.CLIMB_DOWN;
        lifeGoal = blockPosition(); // the edge is where it stands: the route walked it there
        climbTicks = 0;
        navigation.stop();
    }

    /** A routed climb is done: back to prowling, on with the route. */
    private void routeClimbDone() {
        routed = false;
        routeFloor = Double.NaN;
        life = Life.PROWL;
        lifeGoal = null;
        climbTicks = 0;
        route.climbed();
    }

    /** Looks round for a wall it can climb to a plateau wide enough to pupate on; starts the climb if it finds one. */
    boolean beginClimbUp() {
        if (!fight.canClimb()) { // too few legs left to hold a wall
            return false;
        }
        float s = scaleK();
        double best = Double.MAX_VALUE;
        Vec3 bestDir = null;
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            double wall = rig.wallDistance(getX(), getY() + 1.5, getZ(), d.x, d.z, 24);
            if (Double.isNaN(wall)) {
                continue;
            }
            Vec3 foot = position().add(d.scale(wall + 0.6));
            int top = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(foot.x), Mth.floor(foot.z));
            double climb = top - getY();
            if (climb < 6 || climb > T.num("max_climb", 60) || !widePlateau(foot, d, top, s)) {
                continue;
            }
            double score = wall + climb * 0.5;
            if (score < best) {
                best = score;
                bestDir = d;
            }
        }
        if (bestDir == null) {
            return false;
        }
        climbDir = bestDir;
        life = Life.CLIMB_UP;
        climbTicks = 0;
        return true;
    }

    /** Whether there is flat ground for its whole body beyond a wall's top (the plateau it pupates on). */
    private boolean widePlateau(Vec3 wallFoot, Vec3 d, int top, float s) {
        Vec3 side = new Vec3(-d.z, 0, d.x);
        int need = (int) Math.ceil(T.num("plateau_depth", 18) * s);
        for (int k = 3; k <= need; k += 3) {
            for (int w = -1; w <= 1; w++) {
                Vec3 p = wallFoot.add(d.scale(k)).add(side.scale(w * 4 * s));
                int h = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z));
                if (Math.abs(h - top) > 3) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Turns toward {@code d} at most {@code rate} degrees; whether it now faces it (within 15 degrees). */
    /**
     * How far it must rear (degrees) to keep its jaws out of the rock ahead as it faces now, or -1 if even reared right
     * up they would be in it.
     */
    private float rearToTurn() {
        float yr = getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yr);
        double fz = Mth.cos(yr);
        for (int p = 0; p <= 85; p += 5) {
            double[] j = rig.jawsAt(p);
            BlockPos at = BlockPos.containing(getX() + fx * j[0], getY() + j[1], getZ() + fz * j[0]);
            if (!level().getBlockState(at).blocksMotion() && !level().getBlockState(at.above()).blocksMotion()) {
                return p;
            }
        }
        return -1;
    }

    private boolean turnToward(Vec3 d, float rate) {
        float want = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        float yaw = Mth.approachDegrees(getYRot(), want, rate);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        return Math.abs(Mth.wrapDegrees(want - yaw)) < 15;
    }

    /**
     * The climb: to the wall's foot, then up it head first, facing the rock: pitched nose up ({@code climb_pitch} degrees)
     * with its belly and legs on the wall; over the lip at the top it walks on. (Sideways, rolled onto its side, is only
     * for crawling along a wall past a blocked floor.)
     */
    private void climbUp() {
        climbTicks++;
        double wall = rig.wallDistance(getX(), getY() + 1, getZ(), climbDir.x, climbDir.z, 30);
        double half = getBbWidth() / 2;
        if (climbTicks > T.num("climb_timeout", 1200)) {
            abortClimb();
            return;
        }
        // it stops with its head, not its middle, short of the rock, so it turns to the wall and rears without
        // putting its head in it; rearing, it closes in
        double head = Math.max(half, rig.frontReach());
        if (!isNoGravity()) { // walking to the foot of the wall
            if (!Double.isNaN(wall) && wall > head + 0.8) {
                Vec3 to = position().add(climbDir.scale(wall - head - 0.5));
                if (navigation.isDone() || climbTicks % 20 == 0) {
                    navigation.moveTo(to.x, to.y, to.z, 1.0);
                }
                return;
            }
            navigation.stop();
            // too little room to swing its head round (a narrow chasm): it rears as it turns, its jaws up the rock
            float need = rearToTurn();
            if (need < 0) { // even reared right up its jaws would be in the rock: back off a little
                float yr = getYRot() * Mth.DEG_TO_RAD;
                setDeltaMovement(Mth.sin(yr) * 0.08, getDeltaMovement().y, -Mth.cos(yr) * 0.08);
                entityData.set(TILT, 0f);
                return;
            }
            entityData.set(TILT, need);
            if (tiltNow < need - 5 || !turnToward(climbDir, 8)) { // face the wall first
                return;
            }
            setNoGravity(true);
            entityData.set(ROLL, 0f);
            entityData.set(TILT, (float) T.num("climb_pitch", 85)); // nose up the wall, belly on the rock
            RigBits.sound(this, Fauna.CHASMFIEND_CLICK.get(), 2f, 0.8f);
        }
        turnToward(climbDir, 8);
        // up as it rears (none while still level), closing on the wall, then pressing into it; away from an overhang
        // that stops it
        boolean blocked = verticalCollision && getDeltaMovement().y <= 0.01;
        float reared = Mth.clamp(tiltNow / (float) T.num("climb_pitch", 85), 0, 1);
        double speed = T.num("climb_speed", 0.12) * reared;
        // never flush to it: a box touching the rock to a hair counts as in it, and the game then stops it rising
        double in = Double.isNaN(wall) ? 0 : Mth.clamp(wall - (half + 0.15), -0.1, 0.1 * reared);
        Vec3 push = blocked ? climbDir.scale(-0.1) : climbDir.scale(in);
        if (Double.isNaN(overU)) {
            drive(push.x, speed, push.z);
        }
        // near the top: no rock ahead at its front feet' height any more, so it starts over the edge
        double centre = rig.centreHeight();
        double feet = T.num("over_feet", 0.55) * rig.reachFromCentre();
        if (Double.isNaN(overU) && reared >= 0.95
                && Double.isNaN(rig.wallDistance(getX(), getY() + centre + feet, getZ(), climbDir.x, climbDir.z, half + 3))
                && !Double.isNaN(wall)) {
            // the edge: the face ahead at its middle's height, and the top of the rock there
            Vec3 at = position().add(climbDir.scale(wall + 0.5));
            BlockPos.MutableBlockPos p = BlockPos.containing(at.x, getY() + centre, at.z).mutable();
            for (int i = 0; i < 16 && level().getBlockState(p).blocksMotion(); i++) {
                p.move(0, 1, 0);
            }
            overFace = position().add(climbDir.scale(wall));
            overLip = p.getY();
            overGap = Math.max(wall, half + 0.15);
            overU = getY() + centre - overLip;
        }
        if (!Double.isNaN(overU)) {
            overTop(centre, feet);
        }
    }

    /** Where the over-the-edge part of a climb is: how far along the rock from the edge its middle is (NaN: not there). */
    private double overU = Double.NaN;
    private Vec3 overFace = Vec3.ZERO;
    private double overLip;
    private double overGap;

    /**
     * Over the top of the wall it climbed: its middle goes on round the edge (up the face, then on along the top), and
     * its pitch is the slope from its back feet to its front feet as they follow the rock (the back ones still on the
     * face while the front ones are on top), so it bends over the edge a little at a time instead of tipping over at the
     * top; its middle keeps its height off the rock, the climb's gap turning into its standing height as it comes level.
     */
    private void overTop(double centre, double feet) {
        if (overU >= feet + 0.5 && Math.abs(tiltNow) < 2) {
            overU = Double.NaN;
            setDeltaMovement(climbDir.x * 0.1, 0, climbDir.z * 0.1);
            entityData.set(ROLL, 0f);
            entityData.set(TILT, 0f);
            setNoGravity(false);
            if (routed) {
                routeClimbDone();
                return;
            }
            life = Life.WALK_IN;
            lifeGoal = BlockPos.containing(position().add(climbDir.scale(T.num("walk_in", 12) * scaleK())));
            climbTicks = 0;
            return;
        }
        double speed = T.num("over_speed", 0.1) * scaleK();
        // on as fast as the pitch can follow (it eases 3 degrees a tick)
        overU += Math.abs(tiltNow - entityData.get(TILT)) > 6 ? speed * 0.3 : speed;
        double[] front = rockAt(overU + feet), back = rockAt(overU - feet);
        double pitch = Math.toDegrees(Math.atan2(front[1] - back[1], front[0] - back[0]));
        entityData.set(TILT, (float) Math.min(T.num("climb_pitch", 85), pitch));
        double t = Mth.clamp(pitch / 90, 0, 1), gap = overGap * t + centre * (1 - t), r = Math.toRadians(pitch);
        double[] on = rockAt(overU);
        double out = on[0] - Math.sin(r) * gap, up = on[1] + Math.cos(r) * gap - centre; // along climbDir from the face; feet y
        Vec3 want = new Vec3(overFace.x + climbDir.x * out, up, overFace.z + climbDir.z * out);
        Vec3 d = want.subtract(position());
        drive(Mth.clamp(d.x, -0.3, 0.3), Mth.clamp(d.y, -0.3, 0.3), Mth.clamp(d.z, -0.3, 0.3));
    }

    /** Moves it now by (x, y, z), colliding, rather than leaving it to travel(). */
    private void drive(double x, double y, double z) {
        setDeltaMovement(Vec3.ZERO);
        move(net.minecraft.world.entity.MoverType.SELF, new Vec3(x, y, z));
    }

    /** The point {@code u} along the rock from the edge, as (along climbDir from the face, height): up the face below it, on the top past it. */
    private double[] rockAt(double u) {
        return u < 0 ? new double[] {0, overLip + u} : new double[] {u, overLip};
    }

    private void walkIn() {
        climbTicks++;
        if (lifeGoal == null || climbTicks > 600 || position().distanceToSqr(Vec3.atBottomCenterOf(lifeGoal)) < 9) {
            pupate();
            return;
        }
        if (navigation.isDone() || climbTicks % 20 == 0) {
            int y = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, lifeGoal.getX(), lifeGoal.getZ());
            navigation.moveTo(lifeGoal.getX() + 0.5, y, lifeGoal.getZ() + 0.5, 0.9);
        }
    }

    /**
     * Back down: to the nearest edge with the chasm below, then head first over it and down the wall, nose down
     * ({@code climb_pitch} degrees) with its belly and legs on the rock behind it, following the face in under an
     * overhang; near the floor it levels out as far as keeps its jaws off it and walks on.
     */
    private void climbDown() {
        climbTicks++;
        if (climbTicks > T.num("climb_timeout", 1200) * 2) {
            abortClimb();
            return;
        }
        if (lifeGoal == null) { // find the edge: the direction where the ground falls away nearest
            double best = Double.MAX_VALUE;
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
                for (int k = 2; k < 40; k++) {
                    Vec3 p = position().add(d.scale(k));
                    int h = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z));
                    if (getY() - h > 10) {
                        if (k < best) {
                            best = k;
                            climbDir = d;
                            lifeGoal = BlockPos.containing(position().add(d.scale(Math.max(0, k - getBbWidth() / 2 - 1))));
                        }
                        break;
                    }
                }
            }
            if (lifeGoal == null) {
                abortClimb();
            }
            return;
        }
        Vec3 face = climbDir; // toward the chasm: it goes over head first
        float pitch = (float) T.num("climb_pitch", 85);
        if (!isNoGravity()) {
            Vec3 edge = Vec3.atBottomCenterOf(lifeGoal);
            if (position().multiply(1, 0, 1).distanceToSqr(edge.multiply(1, 0, 1)) > 4) {
                if (navigation.isDone() || climbTicks % 20 == 0) {
                    navigation.moveTo(edge.x, getY(), edge.z, 0.9);
                }
                return;
            }
            navigation.stop();
            if (!turnToward(face, 8)) {
                return;
            }
            setNoGravity(true);
            entityData.set(ROLL, 0f);
        }
        turnToward(face, 8);
        // over the edge once there is no rock under its middle (a block scan: under an overhang the heightmap is the
        // rock above it)
        double floor = floorBelow(getY() - 0.5, 80);
        boolean over = Double.isNaN(floor) || floor < getY() - 1.5;
        if (over && routed && !Double.isNaN(routeFloor)) {
            floor = routeFloor; // the floor the route goes down to (a scan down meets the strata ledges on the way)
        }
        double half = getBbWidth() / 2;
        double reach = rig.frontReach() * 1.15;
        double up = Double.isNaN(floor) ? 99 : getY() - floor;
        double speed = T.num("climb_speed", 0.12);
        if (!over) { // to the edge, the front curling over it first (the rig's hug)
            entityData.set(TILT, 0f);
            drive(face.x * 0.1, 0, face.z * 0.1);
            return;
        }
        float dipped = Mth.clamp(-tiltNow / pitch, 0, 1);
        if (up > reach + 1) {
            entityData.set(TILT, -pitch);
            // the rock is behind it (its belly faces back up the cliff): it keeps its gap from it, in under an overhang
            double wall = rig.wallDistance(getX(), getY() + 0.5, getZ(), -face.x, -face.z, 30);
            double gap = Double.isNaN(wall) ? 0 : wall - (half + 0.3);
            double back = Mth.clamp(gap, -0.15, 0.1 * dipped + 0.02);
            drive(-face.x * back, -speed * dipped, -face.z * back);
            return;
        }
        // near the floor: nose down only as far as keeps its jaws a block off it, walking out as it levels
        double sin = Mth.clamp((up - 1) / reach, 0, Math.sin(Math.toRadians(pitch)));
        entityData.set(TILT, (float) -Math.toDegrees(Math.asin(sin)));
        double out = 0.02 + 0.08 * (1 - Math.abs(tiltNow) / pitch);
        drive(face.x * out, -Math.min(up, 0.08), face.z * out);
        if (up < 0.3 || onGround()) {
            setNoGravity(false);
            entityData.set(TILT, 0f);
            entityData.set(ROLL, 0f);
            if (routed) {
                routeClimbDone();
                return;
            }
            life = Life.PROWL;
            lifeGoal = null;
        }
    }

    /** The top of the first solid block at or below {@code from} under its middle, or NaN within {@code depth}. */
    private double floorBelow(double from, int depth) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int x = Mth.floor(getX());
        int z = Mth.floor(getZ());
        int y0 = Mth.floor(from);
        for (int y = y0; y > y0 - depth && y >= level().getMinBuildHeight(); y--) {
            p.set(x, y, z);
            if (level().getBlockState(p).blocksMotion()) {
                return y + 1;
            }
        }
        return Double.NaN;
    }

    // ---- crawling along a chasm wall past what blocks the floor

    /**
     * While prowling: if its path can't reach where it is going (a rockfall, a ledge too high to step, a gap its core
     * can't pass) and it has walked as far as the path goes, it crawls along the nearest chasm wall beside it toward its
     * goal, sideways like a crab, over whatever blocks the floor.
     */
    /** For tests: what its path and crawl state are. */
    /** The route it is on, for tests' failure messages. */
    public String routeDebug() {
        return route.debug() + ", life " + life + ", climb ticks " + climbTicks + ", tilt " + tiltNow + "/" + entityData.get(TILT)
                + ", rear " + rearToTurn() + ", no gravity " + isNoGravity() + ", wall "
                + (climbDir == null ? "?" : rig.wallDistance(getX(), getY() + 1, getZ(), climbDir.x, climbDir.z, 30))
                + ", jaws at 0/45/85 " + java.util.Arrays.toString(rig.jawsAt(0)) + java.util.Arrays.toString(rig.jawsAt(45))
                + java.util.Arrays.toString(rig.jawsAt(85)) + ", blocked " + verticalCollision + "/" + horizontalCollision
                + ", motion " + getDeltaMovement() + ", box " + getBoundingBox() + ", over it " + overhead()
                + ", ability " + ability();
    }

    /** What is just over its box (blocks with a shape, entities it collides with), for tests' failure messages. */
    private String overhead() {
        var up = getBoundingBox().expandTowards(0, 0.2, 0);
        StringBuilder sb = new StringBuilder();
        BlockPos.betweenClosedStream(up).forEach(p -> {
            var st = level().getBlockState(p);
            if (!st.getCollisionShape(level(), p).isEmpty() && sb.length() < 300) {
                sb.append(st.getBlock()).append('@').append(p.subtract(blockPosition())).append(' ');
            }
        });
        for (var e : level().getEntities(this, up, this::canCollideWith)) {
            sb.append(e.getType().toShortString()).append(' ');
        }
        return sb.length() == 0 ? "nothing" : sb.toString();
    }

    public String crawlDebug() {
        var path = navigation.getPath();
        return "path " + (path == null ? "none" : (path.canReach() ? "reaches" : "short") + " end "
                + path.getEndNode() + " done " + path.isDone()) + ", target " + navigation.getTargetPos()
                + ", step " + maxUpStep() + ", cooldown " + crawlCooldown + ", busy " + busy + ", y " + getY();
    }

    private void maybeCrawl() {
        if (!fight.canClimb()) {
            return;
        }
        var path = navigation.getPath();
        // only toward what it wants (its prey, or food), not a wander's spot that may be on a wall top or outside
        // the chasm
        LivingEntity prey = getTarget();
        BlockPos goal = prey != null && prey.isAlive() ? prey.blockPosition()
                : seeking != null ? BlockPos.containing(seeking) : null;
        if (path == null || goal == null || path.canReach()) {
            return;
        }
        Vec3 g = Vec3.atBottomCenterOf(goal).subtract(position()).multiply(1, 0, 1);
        double far = g.length();
        var end = path.getEndNode();
        crawlStuck = crawlCheckAt != null && position().distanceToSqr(crawlCheckAt) < sq(T.num("crawl_stuck_move", 0.5))
                ? crawlStuck + 1 : 0;
        crawlCheckAt = position();
        boolean walkedIt = path.isDone() || end == null
                || position().distanceToSqr(Vec3.atBottomCenterOf(end.asBlockPos())) < sq(getBbWidth() + 2)
                || crawlStuck >= T.num("crawl_stuck_checks", 2);
        if (far < T.num("crawl_min_distance", 6) || !walkedIt) {
            return;
        }
        g = g.normalize();
        double half = getBbWidth() / 2;
        double reach = half + T.num("crawl_reach", 4) + 4 * scaleK();
        Vec3 bestWall = null;
        double best = Double.MAX_VALUE;
        for (Vec3 side : new Vec3[] {new Vec3(-g.z, 0, g.x), new Vec3(g.z, 0, -g.x)}) {
            double d = rig.wallDistance(getX(), getY() + 1, getZ(), side.x, side.z, reach);
            if (!Double.isNaN(d) && d < best) {
                best = d;
                bestWall = side;
            }
        }
        if (bestWall == null) {
            crawlCooldown = 100;
            return;
        }
        // its body on the rock from where it stands: it turns to the wall, goes up it head first, then along it
        double yaw = Math.toRadians(getYRot());
        beginCrawl(goal, bestWall, g, new Vector3d(0, 1, 0), new Vector3d(-Math.sin(yaw), 0, Math.cos(yaw)), false);
        RigBits.sound(this, Fauna.CHASMFIEND_CLICK.get(), 2f, 0.8f);
    }

    /**
     * Starts a crawl toward {@code goal} along the wall that lies {@code wallDir} of it ({@code along}: the way along
     * it), its body placed on the rock facing {@code up} and heading {@code heading}; {@code onWall} if it is on the
     * wall already (a leap that struck it).
     */
    private void beginCrawl(BlockPos goal, Vec3 wallDir, Vec3 along, Vector3d up, Vector3d heading, boolean onWall) {
        crawlGoal = goal;
        climbDir = wallDir;
        crawlAlong = along;
        crawlTicks = 0;
        crawlOnWall = onWall;
        crawlOff = false;
        life = Life.CRAWL;
        navigation.stop();
        setNoGravity(true);
        double half = getBbWidth() / 2;
        double cy = rig.centreHeight();
        double cz = rig.centreAhead();
        crawler = new SurfaceWalker(Math.max(cy, half + 0.2), Math.max(1, rig.reachFromCentre() * 0.5));
        crawler.step = T.num("crawl_step", 2) * cy;
        crawler.tiltRate = Math.toRadians(T.num("crawl_tilt_rate", 3));
        crawler.turnRate = Math.toRadians(T.num("crawl_turn_rate", 4));
        double yaw = Math.toRadians(getYRot());
        Vector3d feet = new Vector3d(getX(), getY(), getZ());
        crawler.place(new Vector3d(0, cy, cz).rotateY(-yaw).add(feet), up, heading);
        crawler.settle(new LevelVoxels(level()));
    }

    // ---------------------------------------------------------------- the leap's hooks (ChasmfiendLeap)

    void setLife(Life l) {
        life = l;
    }

    /** Moves it by (x, y, z) through the leap, colliding. */
    void leapMove(double x, double y, double z) {
        drive(x, y, z);
    }

    /** Its body pitch in flight (nose up positive), level when 0; it flies upright. */
    void setLeapTilt(float pitch) {
        entityData.set(TILT, pitch);
        entityData.set(ROLL, 0f);
    }

    void playLeapAction(String name) {
        int len = rig.playAction(name, getYRot());
        busy = Math.max(busy, len);
        navigation.stop();
    }

    void grabSoon() {
        grabNow = true;
    }

    /** Off the wall it crawls, into a leap's wind-up: it keeps its hold (no gravity, its tilt) until it springs. */
    void leaveCrawlForLeap() {
        crawler = null;
        crawlGoal = null;
        crawlCooldown = T.ticks("crawl_cooldown", 100);
        setNoGravity(true);
    }

    /** A leap struck a wall ({@code into}: the way into it): it clings and crawls on toward its prey. */
    boolean clingTo(Vec3 into, @Nullable LivingEntity prey) {
        if (prey == null || !prey.isAlive()) {
            return false;
        }
        BlockPos goal = prey.blockPosition();
        Vec3 g = Vec3.atBottomCenterOf(goal).subtract(position()).multiply(1, 0, 1);
        Vec3 along = g.lengthSqr() > 1e-4 ? g.normalize() : into;
        float yaw = (float) (Mth.atan2(into.z, into.x) * Mth.RAD_TO_DEG) - 90f;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        setDeltaMovement(Vec3.ZERO);
        // its back away from the face, head first up it (the walker turns it toward its prey from there)
        beginCrawl(goal, into, along, new Vector3d(-into.x, 0, -into.z), new Vector3d(0, 1, 0), true);
        return crawler != null && crawler.held > 0;
    }

    /** Leaps at {@code t} now if it can (commands and tests); whether it started. */
    public boolean leapAt(LivingEntity t) {
        return leap.start(t, true);
    }

    /** The leap's phase now: NONE, WIND (coiling), FLY or FALL. */
    public String leapPhase() {
        return leap.phase().name();
    }

    /** Whether its leap's aim is fixed (past the rattle): moving now dodges it. */
    public boolean leapLocked() {
        return leap.locked();
    }

    public String leapDebug() {
        return leap.debug();
    }

    /**
     * One tick of the crawl, its body on the rock ({@link SurfaceWalker}): to the wall and up it head first, then along
     * it toward the goal (sideways, over the wall's bumps and ledges, up steps, onto a ceiling or round an edge if that
     * is the way), and down off it near the goal or once a path on the floor reaches the goal; off the rock if it loses
     * it, or after {@code crawl_timeout} ticks.
     */
    private void crawl() {
        crawlTicks++;
        SurfaceWalker w = crawler;
        if (crawlGoal == null || w == null || crawlTicks > T.num("crawl_timeout", 600)) {
            endCrawl();
            return;
        }
        Vec3 g = Vec3.atBottomCenterOf(crawlGoal).subtract(position());
        Vector3d wall = new Vector3d(-climbDir.x, 0, -climbDir.z);
        crawlOnWall |= w.up.dot(wall) > 0.6;
        LivingEntity prey = getTarget();
        if (crawlOnWall && !crawlOff && crawlTicks % 10 == 0 && prey != null && prey.isAlive()
                && prey.getY() < getY() - T.num("ambush_below", 3) && hasLineOfSight(prey) && leap.consider(prey, false)) {
            return; // off the wall onto them
        }
        if (g.horizontalDistanceSqr() < 16) {
            crawlOff = true;
        }
        Vector3d toward;
        if (crawlOff) {
            toward = new Vector3d(crawlAlong.x, -1, crawlAlong.z); // down the wall to the floor, head first
        } else if (!crawlOnWall) {
            toward = new Vector3d(climbDir.x, 1, climbDir.z); // to the wall and up it
        } else {
            toward = new Vector3d(g.x, g.y, g.z); // along it toward the goal, and toward its height
        }
        LevelVoxels rock = new LevelVoxels(level());
        if (!w.step(rock, toward, T.num("crawl_speed", 0.14) * (0.6 + 0.4 * scaleK()))) {
            endCrawl(); // nothing to hold: it drops off
            return;
        }
        Vector3d at = w.entity(rig.centreHeight(), rig.centreAhead());
        Vec3 before = position();
        drive(Mth.clamp(at.x - getX(), -0.5, 0.5), Mth.clamp(at.y - getY(), -0.5, 0.5), Mth.clamp(at.z - getZ(), -0.5, 0.5));
        // blocked short of where the body wants to be (its box against the rock): the body stays with it
        Vector3d shortBy = new Vector3d(at.x - getX(), at.y - getY(), at.z - getZ());
        if (shortBy.lengthSquared() > 0.05 * 0.05) {
            w.centre.sub(shortBy);
        }
        float yaw = Mth.wrapDegrees(w.yaw);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        entityData.set(TILT, w.pitch);
        entityData.set(ROLL, w.roll);
        boolean onFloor = w.up.y > 0.7;
        if (crawlOff && onFloor && crawlTicks > 20) {
            endCrawl();
            return;
        }
        if (crawlTicks % 20 == 0 && onFloor && crawlOnWall && position().distanceToSqr(before) > 1e-4) {
            var p = navigation.createPath(crawlGoal, 1);
            if (p != null && p.canReach()) {
                endCrawl();
                navigation.moveTo(p, 1.0);
            }
        }
    }

    private void endCrawl() {
        crawler = null;
        setNoGravity(false);
        entityData.set(TILT, 0f);
        entityData.set(ROLL, 0f);
        life = Life.PROWL;
        crawlGoal = null;
        crawlCooldown = T.ticks("crawl_cooldown", 100);
    }

    private void abortClimb() {
        overU = Double.NaN;
        setNoGravity(false);
        entityData.set(TILT, 0f);
        entityData.set(ROLL, 0f);
        life = Life.PROWL;
        lifeGoal = null;
        if (routed) {
            routed = false;
            routeFloor = Double.NaN;
            route.climbFailed();
            return;
        }
        grown = Math.max(0, grown - 12000); // tries again later
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Life", life.name());
        tag.putInt("Hunger", hunger);
        tag.putLong("Grown", grown);
        tag.putFloat("LegDamage", legDamage);
        tag.putLong("PupaSince", pupaSince);
        tag.putBoolean("PupaStormSeen", pupaStormSeen);
        tag.putDouble("ClimbX", climbDir.x);
        tag.putDouble("ClimbZ", climbDir.z);
        tag.putBoolean("Sized", sized);
        fight.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        try {
            life = Life.valueOf(tag.getString("Life"));
        } catch (IllegalArgumentException e) {
            life = Life.PROWL;
        }
        hunger = tag.getInt("Hunger");
        grown = tag.getLong("Grown");
        legDamage = tag.getFloat("LegDamage");
        pupaSince = tag.getLong("PupaSince");
        pupaStormSeen = tag.getBoolean("PupaStormSeen");
        climbDir = new Vec3(tag.getDouble("ClimbX"), 0, tag.getDouble("ClimbZ"));
        sized = tag.getBoolean("Sized") || getScale() != 1;
        fight.load(tag);
        if (life == Life.CLIMB_UP || life == Life.CLIMB_DOWN || life == Life.WALK_IN || life == Life.CRAWL
                || life == Life.LEAP) {
            setNoGravity(false); // a climb broken off by a reload starts again from the ground
            life = Life.PROWL;
        }
        if (life == Life.PUPA) {
            var armor = getAttribute(Attributes.ARMOR);
            armor.removeModifier(PUPA_ARMOR);
            armor.addTransientModifier(new AttributeModifier(PUPA_ARMOR, -T.num("pupa_armor_loss", 12),
                    AttributeModifier.Operation.ADD_VALUE));
        }
    }

    // ---------------------------------------------------------------- sounds

    @Override
    public int getAmbientSoundInterval() {
        return 300;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return pupa() ? null : random.nextInt(5) == 0 ? Fauna.CHASMFIEND_CLICK.get() : Fauna.CHASMFIEND_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Fauna.CHASMFIEND_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Fauna.CHASMFIEND_DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        // footfalls come from the rig's feet (RigRenderer: sound, dust, shake)
    }

    @Override
    protected float getSoundVolume() {
        return 4f;
    }

    @Override
    public float getVoicePitch() {
        return (float) (1.25 - 0.3 * getScale());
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
