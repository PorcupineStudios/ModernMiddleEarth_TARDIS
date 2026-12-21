package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.ringbearer.api.rig.RigDriver;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import com.porcupinestudios.ringbearer.api.rig.Rigs;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.CreatureStats;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * A whitespine (docs/plans/roshar-fauna.md, Whitespines): a horse-sized landshark of the eastern hills, carapace across
 * its back and a row of stark white spines, a square face with two pairs of downward tusks and sharpened mandibles,
 * tiny eyes and great nostrils. Drawn on its rig ({@code rig/whitespine.json}).
 * <p>
 * It lives in a <b>pack</b> round a <b>den</b>: the strongest leads; they roam near the den in a loose column behind
 * it, waiting for stragglers, and lie up there in a ring at night with one awake on watch. They <b>hunt by smell</b>
 * (players leave scent trails, {@link ScentTrails}, carried downwind, short-lived; their eyes are poor) and their
 * <b>daring is reckoned</b>: the pack's strength (health, size and tusks of every one close) against the threat (the
 * target's health, armour and weapon, and its friends near), raised by the den, hunger, night, a wounded target or
 * a blow taken, lowered by a coming storm or a bloodied snout. Below one line they avoid you, then shadow you
 * bristling, then harass you (one darting in at a time when your back is turned), then attack all at once: the leader
 * pins from in front while the others close round the flanks. Strikes are by where you are: mandibles and tusks in
 * front, a lunge from further out, the tail behind; blows from behind hit harder. A tusk may break off in the wound
 * ({@link TuskWound}), and a pack that loses half its number breaks for the den. Before a highstorm they go to ground
 * there. Kept penned it goes dormant and a crystal shell grows over it (canon); water washes it off and wakes it.
 * Every number: {@code fauna/whitespine.json}.
 */
public class Whitespine extends PathfinderMob implements RigHost {
    private static final ResourceLocation RIG = StormlightArchive.id("whitespine");
    private static final FaunaTuning T = FaunaTuning.of("whitespine");
    /** The crystal shell of a dormant one: a mob variant (data/stormlight_archive/ringbearer/mob_variants). */
    public static final ResourceLocation CRYSTAL = StormlightArchive.id("crystal");
    /** Its usual stance, up on the two hind legs with the four forelimbs held in. */
    public static final String UPRIGHT = "upright";
    /** Down on all six, lower and pitched forward, to charge, climb or run. */
    public static final String SIX = "six";
    public static final String[] TUSKS = {"tusk_front_left", "tusk_front_right", "tusk_back_left", "tusk_back_right"};
    private static CreatureStats stats;

    private static final EntityDataAccessor<CompoundTag> RIG_STATE =
            SynchedEntityData.defineId(Whitespine.class, EntityDataSerializers.COMPOUND_TAG);

    /** How the pack means to deal with what it has found, from its strength against the threat. */
    public enum Mood { CALM, FLEE, STALK, HARASS, ASSAULT }

    /** Spawned together, one den and one leader (natural spawns hand this from the first to the rest). */
    public record DenGroup(BlockPos den, UUID leader) implements SpawnGroupData {}

    private final RigDriver rig;
    @Nullable
    private UUID leader;
    @Nullable
    private BlockPos den;
    // the leader's reckoning (members read their leader's)
    private Mood mood = Mood.CALM;
    private Mood moodWanted = Mood.CALM;
    private int moodHeld;
    private double lastRatio;
    private int packAtFight;
    private int routed;
    /** The packmate darting in now while the pack harasses (the leader's choice). */
    @Nullable
    private UUID darter;
    private int dartLeft;
    /** Encircling: ticks it has been at it, and whether the ring has closed. */
    private int encircling;
    private boolean closing;
    /** A scent being followed (leader). */
    @Nullable
    private ScentTrails.Mark trail;
    private int trailTicks;
    // its own state
    private int hunger;
    private int busy;
    private int attackCooldown;
    @Nullable
    private String strikeKind;
    private int strikeIn = -1;
    private int scentBlind;
    private int provoked;
    @Nullable
    private UUID provokedBy;
    private Vec3 penAnchor = Vec3.ZERO;
    private int penTicks;
    private int bristleCooldown;
    /** Test and command overrides of the tuning, this one only. */
    private final Map<String, Double> tune = new HashMap<>();

    public Whitespine(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        rig = new RigDriver(this);
        setId(ENTITY_COUNTER.getAndAdd(RigDriver.MAX_PARTS + 1) + 1);
    }

    // ---------------------------------------------------------------- numbers

    static CreatureStats stats() {
        if (stats == null) {
            stats = CreatureStats.load("whitespine");
        }
        return stats;
    }

    public static AttributeSupplier.Builder createAttributes() {
        CreatureStats s = stats();
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, s.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, s.get("movement_speed"))
                .add(Attributes.ATTACK_DAMAGE, s.get("attack_damage"))
                .add(Attributes.ARMOR, s.get("armor"))
                .add(Attributes.KNOCKBACK_RESISTANCE, s.get("knockback_resistance"))
                .add(Attributes.FOLLOW_RANGE, s.get("follow_range"))
                .add(Attributes.STEP_HEIGHT, s.get("step_height"));
    }

    /** A number from {@code fauna/whitespine.json}, or this one's override. */
    public double num(String key, double fallback) {
        Double o = tune.get(key);
        return o != null ? o : T.num(key, fallback);
    }

    private int ticks(String key, int fallback) {
        return (int) Math.round(num(key, fallback));
    }

    /** Overrides one number for this whitespine only (tests). */
    public void tune(String key, double value) {
        tune.put(key, value);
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
    public boolean rigAutoHide() {
        return false; // the shell grows only when it goes dormant
    }

    @Override
    public boolean rigAlly(Entity other) {
        return other instanceof Whitespine w && isPackmate(w);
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

    // ---------------------------------------------------------------- spawning

    /** On firm ground in the open hills, by day or night. */
    public static boolean canSpawn(EntityType<Whitespine> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
            RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /** Some bigger than others (the biggest usually leads); all of one spawn share a den and a leader. */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
            @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, reason, data);
        double lo = num("scale_min", 0.75);
        double hi = num("scale_max", 1.0);
        getAttribute(Attributes.SCALE).setBaseValue(lo + random.nextDouble() * (hi - lo));
        setHealth(getMaxHealth());
        refreshDimensions();
        hunger = random.nextInt(ticks("hunger_ticks", 18000));
        penAnchor = position();
        if (data instanceof DenGroup g) {
            den = g.den();
            leader = g.leader();
            return g;
        }
        den = blockPosition();
        leader = getUUID();
        return out instanceof DenGroup ? out : new DenGroup(den, leader);
    }

    // ---------------------------------------------------------------- the pack

    public boolean leads() {
        return getUUID().equals(leader);
    }

    public boolean isPackmate(Whitespine other) {
        return leader != null && leader.equals(other.leader);
    }

    @Nullable
    public BlockPos den() {
        return den;
    }

    public Mood mood() {
        Whitespine l = leader();
        return l != null && l != this ? l.mood : mood;
    }

    /** The last strength-to-threat ratio its leader reckoned (for the debug command and tests). */
    public double lastRatio() {
        Whitespine l = leader();
        return l != null ? l.lastRatio : lastRatio;
    }

    /** Its pack within reach, itself included. */
    public List<Whitespine> pack() {
        double r = num("pack_radius", 32);
        return level().getEntitiesOfClass(Whitespine.class, getBoundingBox().inflate(r),
                w -> w.isAlive() && (w == this || isPackmate(w)));
    }

    @Nullable
    public Whitespine leader() {
        if (leader == null) {
            return null;
        }
        if (leads()) {
            return this;
        }
        if (!(level() instanceof ServerLevel sl)) {
            return null;
        }
        Entity e = sl.getEntity(leader);
        return e instanceof Whitespine w && w.isAlive() && w.distanceTo(this) < num("pack_radius", 32) * 2 ? w : null;
    }

    /** Its fighting worth: health left, size (squared: a bigger one weighs more than its length), and its tusks. */
    public double strength() {
        double t = num("tusk_strength", 0.35);
        double s = getScale();
        return getHealth() / getMaxHealth() * s * s * (1 - t + t * tusks() / 4.0);
    }

    /** A pack's strength: its members' summed. */
    public static double packStrength(Collection<Whitespine> pack) {
        double s = 0;
        for (Whitespine w : pack) {
            s += w.strength();
        }
        return s;
    }

    /** The tusks it still has (each one lost is a bone cut off its rig). */
    public int tusks() {
        int n = 0;
        for (String t : TUSKS) {
            if (!rig.severed(t)) {
                n++;
            }
        }
        return n;
    }

    /** The packmates near it in a fight (rally radius), itself included. */
    private List<Whitespine> rallied() {
        double r = num("rally_radius", 20);
        List<Whitespine> out = new ArrayList<>();
        for (Whitespine w : pack()) {
            if (w.distanceToSqr(this) <= r * r && !w.dormant()) {
                out.add(w);
            }
        }
        return out;
    }

    /** Joins a pack near (with room) whose den it takes, or leads one of its own at its den. */
    private void joinPack() {
        double r = num("join_radius", 24);
        Whitespine best = null;
        for (Whitespine w : level().getEntitiesOfClass(Whitespine.class, getBoundingBox().inflate(r),
                w -> w != this && w.isAlive() && w.leader != null)) {
            Whitespine l = w.leader();
            if (l != null && l != this && l.pack().size() < num("pack_max", 6)
                    && (best == null || l.distanceToSqr(this) < best.distanceToSqr(this))) {
                best = l;
            }
        }
        if (best != null) {
            leader = best.getUUID();
            den = best.den;
        } else {
            leader = getUUID();
            if (den == null) {
                den = blockPosition();
            }
        }
    }

    /** With its leader gone, the strongest of those left leads (and roars them together). */
    private void keepPack() {
        if (tickCount % 40 != 0) {
            return;
        }
        if (leader == null) {
            joinPack();
            return;
        }
        if (leader() != null) {
            if (leads() && pack().size() == 1 && tickCount % 400 == 0) {
                // alone: a pack near with room takes it in
                UUID was = leader;
                joinPack();
                if (!leader.equals(was)) {
                    RigBits.sound(this, Fauna.WHITESPINE_AMBIENT.get(), 0.8f, 1f);
                }
            }
            return;
        }
        UUID was = leader;
        double r = num("pack_radius", 32);
        List<Whitespine> left = level().getEntitiesOfClass(Whitespine.class, getBoundingBox().inflate(r),
                w -> w.isAlive() && was.equals(w.leader));
        Whitespine strongest = this;
        for (Whitespine w : left) {
            if (w.strength() > strongest.strength()) {
                strongest = w;
            }
        }
        for (Whitespine w : left) {
            w.leader = strongest.getUUID();
        }
        leader = strongest.getUUID();
        if (strongest == this && left.size() > 1 && !dormant()) {
            roar();
        }
    }

    // ---------------------------------------------------------------- the reckoning

    /**
     * How dangerous something is to a whitespine pack: its health over a player's, times its armour and its weapon
     * (its attack damage over a fist's); other players close by add theirs ({@code ally_threat} each). Animals and
     * monsters weigh {@code beast_threat} of that.
     */
    public double threatOf(LivingEntity e) {
        double t = alone(e);
        if (e instanceof Player) {
            double r = num("ally_radius", 10);
            for (Player p : e.level().getEntitiesOfClass(Player.class, e.getBoundingBox().inflate(r),
                    p -> p != e && p.isAlive() && !p.isSpectator() && !p.isCreative())) {
                t += num("ally_threat", 0.8) * alone(p);
            }
        }
        return Math.max(0.05, t);
    }

    private double alone(LivingEntity e) {
        double base = Math.max(1, e.getHealth()) / 20.0;
        double armor = e.getAttributeValue(Attributes.ARMOR);
        double weapon = e.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)
                ? Math.max(0, e.getAttributeValue(Attributes.ATTACK_DAMAGE) - 1) : 0;
        double t = base * (1 + armor * num("armor_threat", 0.05)) * (1 + weapon * num("weapon_threat", 0.12));
        return e instanceof Player ? t : t * num("beast_threat", 0.5);
    }

    /** The mood a strength-to-threat ratio gives (the bands from the tuning). */
    public Mood moodFor(double ratio) {
        if (ratio < num("avoid_ratio", 0.25)) {
            return Mood.FLEE;
        }
        if (ratio < num("harass_ratio", 0.7)) {
            return Mood.STALK;
        }
        if (ratio < num("assault_ratio", 1.3)) {
            return Mood.HARASS;
        }
        return Mood.ASSAULT;
    }

    /**
     * The pack's daring against a target: the strength of those rallied over the target's threat, times what spurs
     * or checks them (the den near, hunger, night, a wounded target, a blow taken from it, a coming storm, the
     * leader's snout bloodied).
     */
    public double ratioAgainst(LivingEntity target) {
        double ratio = packStrength(rallied()) / threatOf(target);
        if (den != null && target.distanceToSqr(Vec3.atCenterOf(den)) < sq(num("den_radius", 12))
                && distanceToSqr(Vec3.atCenterOf(den)) < sq(num("den_radius", 12) * 1.5)) {
            ratio *= num("den_boldness", 1.6);
        }
        double hungry = Math.min(1, hunger / Math.max(1.0, num("hunger_ticks", 18000)));
        ratio *= 1 + num("hunger_boldness", 0.3) * hungry;
        if (level().isNight()) {
            ratio *= num("night_boldness", 1.15);
        }
        if (target.getHealth() < target.getMaxHealth() * 0.5) {
            ratio *= num("wounded_boldness", 1.3);
        }
        if (provoked > 0 && target.getUUID().equals(provokedBy)) {
            ratio *= num("provoked_boldness", 1.2);
        }
        if (scentBlind > 0) {
            ratio *= num("blind_boldness", 0.8);
        }
        if (StormSense.coming(level(), getX(), getZ(), num("storm_sense_ticks", 3000))) {
            ratio *= num("storm_boldness", 0.6);
        }
        return ratio;
    }

    /** The leader weighs its target again (every few ticks): the mood changes once the new one has held a while. */
    private void reckon() {
        LivingEntity t = getTarget();
        if (t == null || !t.isAlive()) {
            mood = Mood.CALM;
            moodWanted = Mood.CALM;
            packAtFight = 0;
            return;
        }
        lastRatio = ratioAgainst(t);
        Mood want = routed > 0 ? Mood.FLEE : moodFor(lastRatio);
        if (mood == Mood.CALM) {
            setMood(want);
            return;
        }
        if (want != moodWanted) {
            moodWanted = want;
            moodHeld = 0;
        } else {
            moodHeld += 10;
        }
        if (want != mood && (moodHeld >= ticks("mood_hold_ticks", 40) || want == Mood.FLEE && routed > 0)) {
            setMood(want);
        }
    }

    private void setMood(Mood m) {
        Mood was = mood;
        mood = m;
        moodWanted = m;
        moodHeld = 0;
        if (m == was) {
            return;
        }
        encircling = 0;
        closing = false;
        if (m == Mood.ASSAULT) {
            roar();
        } else if (m == Mood.STALK || m == Mood.HARASS) {
            for (Whitespine w : rallied()) {
                w.bristle();
            }
        }
        if (m != Mood.CALM && m != Mood.FLEE && packAtFight == 0) {
            packAtFight = rallied().size();
        }
    }

    /** Every packmate takes the leader's target. */
    private void rally(LivingEntity target) {
        for (Whitespine w : pack()) {
            if (w != this && !w.dormant() && w.routed <= 0) {
                w.setTarget(target);
            }
        }
    }

    /** The fight goes against them (half the pack gone since it began, or the leader badly hurt): back to the den. */
    private void checkMorale() {
        if (!leads() || getTarget() == null || packAtFight == 0 || tickCount % 10 != 0) {
            return;
        }
        int now = rallied().size();
        if (now <= packAtFight * num("break_share", 0.5) || getHealth() < getMaxHealth() * num("leader_break", 0.25)) {
            routed = ticks("rout_ticks", 300);
            for (Whitespine w : pack()) {
                w.routed = routed;
            }
            setMood(Mood.FLEE);
        }
    }

    /** An alert: something hurt one of them, or one found it: the leader takes it on and reckons at once. */
    void alert(LivingEntity what) {
        Whitespine l = leader();
        if (l == null) {
            l = this;
        }
        if (l.getTarget() == null || !l.getTarget().isAlive() || l.getTarget() instanceof Whitespine) {
            l.setTarget(what);
            l.rally(what);
            l.reckon();
        }
    }

    // ---------------------------------------------------------------- senses

    /** How far it smells: sharper when hungry, little with a bloodied snout. */
    public double scentRange() {
        double r = num("scent_range", 24) * (1 + 0.25 * Math.min(1, hunger / Math.max(1.0, num("hunger_ticks", 18000))));
        if (scentBlind > 0) {
            r *= num("scent_blind_factor", 0.2);
        }
        if (rig.seated() && !onWatch()) {
            r *= num("asleep_factor", 0.4);
        }
        return r;
    }

    /** Whether it is the one awake at the den (by turns, {@code watch_ticks} each). */
    public boolean onWatch() {
        List<Whitespine> p = new ArrayList<>(pack());
        if (p.size() <= 1) {
            return true;
        }
        p.sort(Comparator.comparingInt(Entity::getId));
        int turn = (int) (level().getDayTime() / Math.max(1, ticks("watch_ticks", 3000)) % p.size());
        return p.get(turn) == this;
    }

    private boolean huntable(Player p) {
        return p.isAlive() && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(p);
    }

    /** A player it can see (poorly: close, in the open), smell close by, or whose fresh trail it crosses. */
    @Nullable
    private LivingEntity sense() {
        double sight = num("sight_range", 8);
        double near = num("player_range", 14);
        LivingEntity found = null;
        for (Player p : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(Math.max(sight, near)),
                this::huntable)) {
            double d = distanceTo(p);
            boolean seen = d < sight && hasLineOfSight(p) && !rig.seated();
            // smelt on the air: the player standing upwind or down of it, as a fresh mark would be
            boolean smelt = d < near && d <= ScentTrails.reachAt(level(), p.position(), position(), scentRange())
                    * (p.isCrouching() ? num("scent_sneak", 0.45) : 1);
            if ((seen || smelt) && (found == null || d < distanceTo(found))) {
                found = p;
            }
        }
        if (found == null && leads()) {
            ScentTrails.Mark m = ScentTrails.smell(level(), position(), scentRange(), id -> {
                Player p = level().getPlayerByUUID(id);
                return p == null || !huntable(p);
            });
            if (m != null && (trail == null || m.tick() > trail.tick())) {
                if (trail == null) {
                    sniff();
                }
                trail = m;
                trailTicks = 0;
            }
        }
        return found;
    }

    /** Prey when hungry: the animals of {@code #whitespine_prey} it can smell (downwind) or see close. */
    @Nullable
    private LivingEntity prey() {
        double r = num("hunt_radius", 28);
        LivingEntity best = null;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r),
                e -> e.isAlive() && e.getType().is(Fauna.WHITESPINE_PREY))) {
            double d = distanceTo(e);
            boolean smelt = d <= ScentTrails.reachAt(level(), e.position(), position(), scentRange());
            boolean seen = d < num("sight_range", 8) && hasLineOfSight(e);
            if ((smelt || seen) && (best == null || d < distanceTo(best))) {
                best = e;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- stance

    private int sixHeld;

    /**
     * It goes about upright on its hind legs and drops onto all six when it needs them: to charge home or run, to
     * climb or scramble up, in water, or hurt badly; it stays down a while after, then rises again.
     */
    private void stanceTick() {
        if (sixHeld > 0) {
            sixHeld--;
        }
        if (wantsAllSix()) {
            sixHeld = ticks("six_hold_ticks", 40);
        }
        String want = sixHeld > 0 ? SIX : UPRIGHT;
        if (!java.util.Objects.equals(want, rig.stance())) {
            rig.setStance(want);
        }
    }

    /** True while something calls for all six legs (see {@link #stanceTick}). */
    public boolean wantsAllSix() {
        if (isInWater() || horizontalCollision || getHealth() < getMaxHealth() * num("six_low_health", 0.3)) {
            return true;
        }
        Mood m = mood();
        if (routed > 0 || m == Mood.FLEE && getTarget() != null) {
            return true;
        }
        LivingEntity t = getTarget();
        if (t != null && (m == Mood.ASSAULT || distanceTo(t) < num("six_charge_range", 7))) {
            return true; // charging home
        }
        return getDeltaMovement().horizontalDistance() > num("six_speed", 0.24);
    }

    /** Down on all six rather than upright. */
    public boolean onAllSix() {
        return SIX.equals(rig.stance());
    }

    // ---------------------------------------------------------------- dormancy

    public boolean dormant() {
        return CRYSTAL.equals(MobVariants.get(this).variant());
    }

    /**
     * Lying still too long (penned, or tied up), it goes dormant: a crystal shell grows over it. The shell is the
     * {@code stormlight_archive:crystal} mob variant (any mob can wear it): its skin painted as crystal, its pose held
     * as it lay, no AI, its armour from the variant's data.
     */
    public void goDormant() {
        if (dormant()) {
            return;
        }
        setTarget(null);
        navigation.stop();
        MobVariants.apply(this, CRYSTAL, getId());
        if (level() instanceof ServerLevel sl) {
            sl.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, getSoundSource(), 1f, 0.7f);
        }
    }

    /** Water on the shell washes it off: it wakes, hungry and short-tempered. */
    public void wake() {
        if (!dormant()) {
            return;
        }
        MobVariants.clear(this);
        rig.setSeated(false, getYRot());
        penTicks = 0;
        penAnchor = position();
        hunger = Math.max(hunger, ticks("hunger_ticks", 18000));
        busy = 0;
        playAction("shake", 22);
        RigBits.sound(this, Fauna.WHITESPINE_GROWL.get(), 1f, 1f);
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.8, getZ(), 30, 0.8, 0.4, 0.8, 0.1);
        }
    }

    private void dormancyTick() {
        if (tickCount % 20 != 0) {
            return;
        }
        if (dormant()) {
            if (isInWaterOrRain()) {
                wake();
            }
            return;
        }
        // resting at the den doesn't count; lying down because it is penned does
        boolean still = getTarget() == null && (!rig.seated() || penTicks > 0);
        if (!still || position().distanceTo(penAnchor) > num("pen_radius", 5)) {
            penAnchor = position();
            penTicks = 0;
            return;
        }
        penTicks += isLeashed() ? 40 : 20;
        int need = ticks("pen_ticks", 6000);
        if (penTicks >= need) {
            goDormant();
        } else if (penTicks >= need * num("pen_lie_share", 0.5) && !rig.seated()) {
            rig.setSeated(true, getYRot()); // canon: first it lies still, eyes closed; then the shell grows
        }
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (dormant() && held.is(Items.WATER_BUCKET)) {
            if (!level().isClientSide) {
                wake();
                if (!player.getAbilities().instabuild) {
                    player.setItemInHand(hand, new ItemStack(Items.BUCKET));
                }
                playSound(SoundEvents.BUCKET_EMPTY, 1f, 1f);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    // ---------------------------------------------------------------- strikes

    /** Plays a rig action; {@code hold} ticks it stands still for it. */
    private void playAction(String name, int hold) {
        rig.playAction(name, getYRot());
        busy = Math.max(busy, hold);
        if (hold > 0) {
            navigation.stop();
        }
    }

    public void roar() {
        playAction("roar", 30);
        RigBits.sound(this, Fauna.WHITESPINE_ROAR.get(), 2.2f, (float) (1.1 - 0.3 * (getScale() - 1)));
    }

    public void bristle() {
        if (bristleCooldown > 0) {
            return;
        }
        bristleCooldown = 80;
        playAction("bristle", 0);
        RigBits.sound(this, Fauna.WHITESPINE_RATTLE.get(), 1.2f, 1f);
    }

    private void sniff() {
        if (busy <= 0 && rig.action() == null) {
            playAction("sniff", 0);
        }
        RigBits.sound(this, Fauna.WHITESPINE_SNIFF.get(), 0.8f, 1f);
    }

    /** Where the target is from its facing: degrees off its nose (0 ahead, 180 behind) and the gap, blocks. */
    private double[] geometry(LivingEntity t) {
        Vec3 to = t.position().subtract(position()).multiply(1, 0, 1);
        float face = getYRot();
        double ang = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-to.x, to.z)) - face);
        double gap = to.length() - t.getBbWidth() * 0.5;
        return new double[] {Math.abs(ang), gap};
    }

    /** Chooses a strike by where the target is, if one fits now: true if it struck. */
    private boolean tryStrike(LivingEntity t) {
        if (attackCooldown > 0 || strikeIn >= 0 || busy > 0) {
            return false;
        }
        double[] g = geometry(t);
        double s = getScale();
        double ahead = g[0];
        double gap = g[1];
        String kind = null;
        if (ahead < 40) {
            if (gap < num("snap_reach", 2.0) * s) {
                kind = tusks() > 0 && random.nextDouble() < num("gore_share", 0.5) ? "gore" : "snap";
            } else if (gap < num("lunge_reach", 5.5) * s && gap > num("lunge_min", 2.5) * s) {
                kind = "lunge";
            }
        } else if (ahead > 125 && gap < num("lash_reach", 2.4) * s) {
            kind = "lash";
        }
        if (kind == null) {
            return false;
        }
        strikeKind = kind;
        strikeIn = switch (kind) {
            case "snap" -> 5;
            case "gore" -> 7;
            case "lunge" -> 10;
            default -> 9;
        };
        playAction(kind, 0);
        attackCooldown = ticks(kind + "_cooldown", 24);
        if (kind.equals("lunge")) {
            Vec3 to = t.position().subtract(position()).multiply(1, 0, 1).normalize();
            double push = num("lunge_push", 0.9) * s;
            setDeltaMovement(to.x * push, 0.3, to.z * push);
            hurtMarked = true;
        }
        RigBits.sound(this, kind.equals("lash") ? Fauna.WHITESPINE_RATTLE.get() : Fauna.WHITESPINE_GROWL.get(),
                1f, 1.15f);
        return true;
    }

    /** The blow lands (at its cue): at the tusk tips, the jaws or the tail's end, on all there but its pack. */
    private void land(String kind) {
        String bone;
        float[] p;
        double radius;
        double factor;
        switch (kind) {
            case "snap" -> {
                bone = "head";
                p = T.point("head_tip", 0, 3, -48);
                radius = 1.1;
                factor = num("snap_damage", 0.8);
            }
            case "gore" -> {
                bone = "head";
                p = T.point("tusk_tip", 0, 14, -47);
                radius = 1.2;
                factor = num("gore_damage", 1.0) * (0.4 + 0.15 * tusks());
            }
            case "lunge" -> {
                bone = "head";
                p = T.point("tusk_tip", 0, 14, -47);
                radius = 1.4;
                factor = num("lunge_damage", 1.3) * (0.6 + 0.1 * tusks());
            }
            default -> {
                bone = "tail4";
                p = T.point("tail_tip", 0, 34.2f, 22);
                radius = 1.5;
                factor = num("lash_damage", 0.6);
            }
        }
        Vec3 at = rig.bonePoint(bone, p[0], p[1], p[2]);
        double r = radius * getScale();
        double base = getAttributeValue(Attributes.ATTACK_DAMAGE) * factor;
        boolean tusked = kind.equals("gore") || kind.equals("lunge");
        if (tusked) {
            RigBits.sound(this, Fauna.WHITESPINE_GORE.get(), 1f, 1f);
        }
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r),
                e -> e != this && e.isAlive() && !(e instanceof Whitespine w && isPackmate(w))
                        && !rig.ownPart(e))) {
            double dmg = base * (behind(e) ? num("rear_bonus", 1.5) : 1);
            if (e.hurt(damageSources().mobAttack(this), (float) dmg)) {
                Vec3 push = e.position().subtract(position()).multiply(1, 0, 1);
                if (push.lengthSqr() > 1e-4) {
                    double knock = kind.equals("lash") ? num("lash_knock", 0.9) : kind.equals("lunge") ? 0.6 : 0.3;
                    push = push.normalize().scale(knock);
                    e.push(push.x, 0.2 * knock, push.z);
                    e.hurtMarked = true;
                }
                if (tusked && tusks() > 0 && random.nextDouble() < num("tusk_break_chance", 0.12)) {
                    breakTusk(e);
                }
            }
        }
    }

    /** Whether it comes at {@code e} from behind (from outside what it faces). */
    private boolean behind(LivingEntity e) {
        Vec3 look = e.getViewVector(1f).multiply(1, 0, 1);
        Vec3 toMe = position().subtract(e.position()).multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-6 || toMe.lengthSqr() < 1e-6) {
            return false;
        }
        return look.normalize().dot(toMe.normalize()) < num("rear_dot", -0.2);
    }

    /** A tusk snaps off in the wound: the bone is gone from its rig, the wound bleeds (harder for each in it). */
    public void breakTusk(LivingEntity in) {
        List<String> left = new ArrayList<>();
        for (String t : TUSKS) {
            if (!rig.severed(t)) {
                left.add(t);
            }
        }
        if (left.isEmpty() || !rig.sever(left.get(random.nextInt(left.size())))) {
            return;
        }
        MobEffectInstance had = in.getEffect(Fauna.TUSK_WOUND);
        int amp = had == null ? 0 : Math.min(3, had.getAmplifier() + 1);
        if (had != null) {
            in.removeEffectNoUpdate(Fauna.TUSK_WOUND); // no tusks fall out: the wound only deepens
        }
        in.addEffect(new MobEffectInstance(Fauna.TUSK_WOUND, ticks("wound_ticks", 600), amp), this);
        playSound(SoundEvents.SKELETON_HURT, 0.8f, 0.6f);
    }

    // ---------------------------------------------------------------- hurt, death

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (dormant()) {
            amount *= (float) num("dormant_damage", 0.25);
        }
        String part = rig.lastPartHit(0);
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            if ("snout".equals(part)) {
                scentBlind = ticks("scent_blind_ticks", 400); // the great nostrils bloodied: it can't smell
            }
            if (!dormant() && source.getEntity() instanceof LivingEntity by && !(by instanceof Whitespine)
                    && !(by instanceof Player p && !huntable(p))) {
                provoked = ticks("provoked_ticks", 400);
                provokedBy = by.getUUID();
                Whitespine l = leader();
                if (l != null) {
                    l.provoked = provoked;
                    l.provokedBy = provokedBy;
                }
                alert(by);
            }
        }
        return hurt;
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity entity) {
        if (entity.getType().is(Fauna.WHITESPINE_PREY) || entity instanceof Player) {
            hunger = Math.max(0, hunger - ticks("kill_feeds", 6000));
        }
        return super.killedEntity(level, entity);
    }

    /** The tusks it still has come away with it (the prize). */
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        int n = 0;
        for (int i = 0; i < tusks(); i++) {
            if (random.nextDouble() < num("tusk_drop_chance", 0.75)) {
                n++;
            }
        }
        if (n > 0) {
            spawnAtLocation(new ItemStack(Fauna.WHITESPINE_TUSK.get(), n));
        }
    }

    // ---------------------------------------------------------------- the tick

    @Override
    public void tick() {
        super.tick();
        rig.tick();
        if (level().isClientSide) {
            return;
        }
        if (busy > 0) {
            busy--;
            navigation.stop();
        }
        if (strikeIn >= 0 && strikeIn-- == 0 && strikeKind != null) {
            land(strikeKind);
            strikeKind = null;
        }
        if (attackCooldown > 0) {
            attackCooldown--;
        }
        if (bristleCooldown > 0) {
            bristleCooldown--;
        }
        if (scentBlind > 0) {
            scentBlind--;
        }
        if (provoked > 0) {
            provoked--;
        }
        if (routed > 0) {
            routed--;
        }
        dormancyTick();
        if (dormant()) {
            return;
        }
        stanceTick();
        hunger++;
        if (den == null) {
            den = blockPosition();
        }
        keepPack();
        Whitespine l = leader();
        if (l == this) {
            if (tickCount % 10 == 0) {
                reckon();
            }
            checkMorale();
            LivingEntity t = getTarget();
            if (t != null && (!t.isAlive() || distanceTo(t) > num("give_up_range", 40)
                    || t instanceof Player p && !huntable(p))) {
                setTarget(null);
                reckon();
            }
        } else if (l != null && tickCount % 10 == 0) {
            // a packmate follows the leader's lead: its target, or none
            LivingEntity lt = l.getTarget();
            if (lt != getTarget() && (lt != null || getTarget() == null || !getTarget().isAlive()
                    || getTarget() instanceof Player)) {
                setTarget(lt);
            }
            routed = Math.max(routed, l.routed);
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(net.minecraft.tags.DamageTypeTags.IS_DROWNING) && dormant() || super.isInvulnerableTo(source);
    }

    // ---------------------------------------------------------------- goals

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new DormantGoal());
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new StormDenGoal());
        goalSelector.addGoal(3, new FleeGoal());
        goalSelector.addGoal(4, new FightGoal());
        goalSelector.addGoal(5, new FeedGoal());
        goalSelector.addGoal(6, new RestGoal());
        goalSelector.addGoal(7, new TrackGoal());
        goalSelector.addGoal(8, new FormationGoal());
        goalSelector.addGoal(9, new RoamGoal());
        goalSelector.addGoal(10, new IdleGoal());
        goalSelector.addGoal(11, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new SenseTargetGoal());
        targetSelector.addGoal(2, new PreyTargetGoal());
    }

    /** The goals running now, by name (tests, debugging). */
    public List<String> goalsRunning() {
        return goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning())
                .map(g -> g.getGoal().getClass().getSimpleName()).toList();
    }

    private static double sq(double v) {
        return v * v;
    }

    /** The members of the pack in a fight, the leader first, then by id (so slots don't swap about). */
    private List<Whitespine> fighters() {
        Whitespine l = leader();
        List<Whitespine> out = new ArrayList<>(l != null ? l.rallied() : rallied());
        out.sort(Comparator.comparingInt((Whitespine w) -> w.leads() ? 0 : 1).thenComparingInt(Entity::getId));
        return out;
    }

    /** A spot round {@code t} at {@code angle} (radians, world: 0 east) and {@code radius} blocks. */
    private static Vec3 around(LivingEntity t, double angle, double radius) {
        return t.position().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }

    /** The way the target faces (radians, world). */
    private static double facingAngle(LivingEntity t) {
        Vec3 v = t.getViewVector(1f);
        return Math.atan2(v.z, v.x);
    }

    private void moveTo(Vec3 p, double speed) {
        navigation.moveTo(p.x, p.y, p.z, speed);
    }

    /** Dormant: nothing moves it but water (the driver holds the body still). */
    final class DormantGoal extends Goal {
        DormantGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return dormant();
        }
    }

    /** A highstorm coming: the pack goes to its den and lies close together there, tails to the wind, till it's past. */
    final class StormDenGoal extends Goal {
        StormDenGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        private boolean storm() {
            return StormSense.coming(level(), getX(), getZ(), num("storm_sense_ticks", 3000));
        }

        @Override
        public boolean canUse() {
            return den != null && (tickCount >> 1) % 10 == 0 && storm()
                    && (getTarget() == null || StormSense.storming(level(), getX(), getZ()));
        }

        @Override
        public boolean canContinueToUse() {
            return den != null && storm();
        }

        @Override
        public void start() {
            setTarget(null);
        }

        @Override
        public void tick() {
            Vec3 spot = denSpot(num("huddle_radius", 1.6));
            if (distanceToSqr(spot) > 2.0) {
                if (rig.seated()) {
                    rig.setSeated(false, getYRot());
                }
                if (navigation.isDone() || tickCount % 20 == 0) {
                    moveTo(spot, num("den_speed", 1.3));
                }
            } else {
                navigation.stop();
                if (!rig.seated()) {
                    rig.setSeated(true, 90f); // tails east, to the wind
                }
            }
        }

        @Override
        public void stop() {
            rig.setSeated(false, getYRot());
            playAction("shake", 22);
        }
    }

    /** Its place round the den: a ring, each its own angle by id, {@code radius} blocks from the middle. */
    public Vec3 denSpot(double radius) {
        List<Whitespine> p = new ArrayList<>(pack());
        p.sort(Comparator.comparingInt(Entity::getId));
        int k = Math.max(0, p.indexOf(this));
        Vec3 c = Vec3.atBottomCenterOf(den);
        if (p.size() <= 1) {
            return c;
        }
        double a = Math.PI * 2 * k / p.size();
        return c.add(Math.cos(a) * radius * getScale(), 0, Math.sin(a) * radius * getScale());
    }

    /** Outmatched: away to the den; at the den (and still outmatched) away from the threat; a rout scatters. */
    final class FleeGoal extends Goal {
        FleeGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return mood() == Mood.FLEE && getTarget() != null;
        }

        @Override
        public void start() {
            if (rig.seated()) {
                rig.setSeated(false, getYRot());
            }
        }

        @Override
        public void tick() {
            LivingEntity t = getTarget();
            if (t == null || !navigation.isDone() && tickCount % 20 != 0) {
                return;
            }
            Vec3 home = den == null ? null : Vec3.atBottomCenterOf(den);
            boolean atDen = home != null && distanceToSqr(home) < sq(num("den_radius", 12) * 0.5);
            if (home != null && !atDen && t.distanceToSqr(home) > distanceToSqr(home)) {
                moveTo(home, num("flee_speed", 1.5));
                return;
            }
            Vec3 away = position().subtract(t.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-3 ? new Vec3(1, 0, 0) : away.normalize();
            Vec3 to = position().add(away.scale(12)).add(random.nextGaussian() * 3, 0, random.nextGaussian() * 3);
            moveTo(to, num("flee_speed", 1.5));
        }
    }

    /**
     * The fight, as the pack's mood says. Stalk: shadow it at a distance, bristling, warning off what comes close.
     * Harass: ring it at a middle distance; the one the leader picks (the one most behind it) darts in, strikes,
     * and falls back. Assault: the leader pins it in front while the rest take places round it; once the ring is
     * made (or it has taken too long) they all close.
     */
    final class FightGoal extends Goal {
        private int repath;

        FightGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = getTarget();
            Mood m = mood();
            return t != null && t.isAlive() && (m == Mood.STALK || m == Mood.HARASS || m == Mood.ASSAULT);
        }

        @Override
        public void start() {
            repath = 0;
            if (rig.seated()) {
                rig.setSeated(false, getYRot());
            }
        }

        @Override
        public void stop() {
            navigation.stop();
        }

        @Override
        public void tick() {
            LivingEntity t = getTarget();
            if (t == null) {
                return;
            }
            getLookControl().setLookAt(t, 30f, 30f);
            Whitespine l = leader();
            Whitespine lead = l != null ? l : Whitespine.this;
            List<Whitespine> all = fighters();
            int k = Math.max(0, all.indexOf(Whitespine.this));
            int n = Math.max(1, all.size());
            double s = getScale();
            switch (mood()) {
                case STALK -> stalk(t, k, n, s);
                case HARASS -> harass(t, lead, all, k, n, s);
                default -> assault(t, lead, all, k, n, s);
            }
        }

        private void stalk(LivingEntity t, int k, int n, double s) {
            double d = distanceTo(t);
            double keep = num("stalk_radius", 11) * s;
            if (d < num("stalk_close", 5) * s) {
                bristle();
                if (d < num("warn_snap", 2.6) * s) {
                    tryStrike(t); // a warning snap at what crowds it
                }
            }
            if (--repath > 0) {
                return;
            }
            repath = 10;
            // spread in an arc on its side of the target, keeping the distance
            Vec3 from = position().subtract(t.position()).multiply(1, 0, 1);
            double base = from.lengthSqr() < 1e-3 ? 0 : Math.atan2(from.z, from.x);
            double a = base + (k - (n - 1) / 2.0) * Math.toRadians(num("stalk_spread", 25)) * 0.3;
            Vec3 spot = around(t, a, keep);
            if (Math.abs(d - keep) > 1.5 || n > 1) {
                moveTo(spot, d < keep ? num("back_speed", 1.1) : num("stalk_speed", 0.9));
            }
        }

        private void harass(LivingEntity t, Whitespine lead, List<Whitespine> all, int k, int n, double s) {
            if (lead == Whitespine.this) {
                pickDarter(t, all);
            }
            boolean darting = getUUID().equals(lead.darter);
            if (darting) {
                if (tryStrike(t)) {
                    lead.dartLeft = Math.min(lead.dartLeft, 12); // struck: fall back after this
                }
                if (--repath <= 0) {
                    repath = 5;
                    moveTo(t.position(), num("dart_speed", 1.55));
                }
                return;
            }
            if (--repath > 0) {
                return;
            }
            repath = 10;
            double a = facingAngle(t) + Math.PI + (Math.PI * 2 * k / n) + Math.toRadians(30);
            moveTo(around(t, a, num("harass_radius", 7) * s), num("circle_speed", 1.15));
        }

        /** The leader picks who darts in: the one most behind the target when its back is turned (or after a wait). */
        private void pickDarter(LivingEntity t, List<Whitespine> all) {
            if (dartLeft > 0) {
                dartLeft--;
                return;
            }
            Whitespine best = null;
            double most = 2;
            Vec3 look = t.getViewVector(1f).multiply(1, 0, 1);
            for (Whitespine w : all) {
                Vec3 to = w.position().subtract(t.position()).multiply(1, 0, 1);
                double dot = look.lengthSqr() < 1e-6 || to.lengthSqr() < 1e-6 ? 0 : look.normalize().dot(to.normalize());
                if (dot < most) {
                    most = dot;
                    best = w;
                }
            }
            boolean backTurned = most < num("rear_dot", -0.2);
            if (best != null && (backTurned || random.nextInt(4) == 0)) {
                darter = best.getUUID();
                dartLeft = ticks("dart_ticks", 50);
            } else {
                darter = null;
                dartLeft = ticks("dart_wait", 20);
            }
        }

        private void assault(LivingEntity t, Whitespine lead, List<Whitespine> all, int k, int n, double s) {
            if (lead == Whitespine.this) {
                encircling++;
                if (!closing) {
                    boolean ringMade = true;
                    for (int i = 1; i < all.size(); i++) {
                        if (all.get(i).distanceToSqr(all.get(i).ringSpot(t, i, all.size())) > sq(num("ring_tolerance", 2.5))) {
                            ringMade = false;
                        }
                    }
                    closing = ringMade || n <= 1 || encircling > ticks("encircle_ticks", 100);
                }
            }
            tryStrike(t);
            if (--repath > 0) {
                return;
            }
            repath = 6;
            double speed = num("charge_speed", 1.4);
            if (k == 0 || lead.closing) {
                // the pinner (the leader, in front), or the ring closing: straight in
                moveTo(t.position(), speed);
            } else {
                moveTo(ringSpot(t, k, n), speed);
            }
        }
    }

    /** Its place in the ring round a target: the leader's in front of it, the rest spread round its back. */
    Vec3 ringSpot(LivingEntity t, int k, int n) {
        double front = facingAngle(t);
        double a = front + Math.PI * 2 * k / Math.max(1, n);
        return around(t, a, num("ring_radius", 4.5) * getScale());
    }

    /** Hungry, with meat lying about (from a kill): to it, and eat. */
    final class FeedGoal extends Goal {
        @Nullable
        private ItemEntity food;

        FeedGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (getTarget() != null || (tickCount >> 1) % 5 != 0 || hunger < num("hunger_ticks", 18000) * 0.3) {
                return false;
            }
            List<ItemEntity> near = level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(12),
                    i -> i.getItem().is(Fauna.WHITESPINE_FOOD));
            food = near.isEmpty() ? null : near.get(0);
            return food != null;
        }

        @Override
        public boolean canContinueToUse() {
            return food != null && food.isAlive() && getTarget() == null;
        }

        @Override
        public void tick() {
            if (food == null) {
                return;
            }
            getLookControl().setLookAt(food);
            if (distanceToSqr(food) > sq(1.6 * getScale() + 0.6)) {
                navigation.moveTo(food, 1.1);
                return;
            }
            food.getItem().shrink(1);
            if (food.getItem().isEmpty()) {
                food.discard();
            }
            hunger = Math.max(0, hunger - ticks("meal_feeds", 6000));
            heal(6);
            playAction("eat", 48);
            RigBits.sound(Whitespine.this, Fauna.WHITESPINE_GROWL.get(), 0.6f, 1.2f);
            food = null;
        }
    }

    /**
     * Rest: by night (and not starving) the pack lies up at its den in a ring, each in its place; one keeps watch
     * standing (by turns), its senses sharp while the others' are dulled.
     */
    final class RestGoal extends Goal {
        RestGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        boolean time() {
            Whitespine l = leader();
            boolean forced = num("rest_always", 0) > 0;
            return den != null && getTarget() == null && (l == null || l.getTarget() == null)
                    && (forced || num("rest_at_night", 1) > 0 && level().isNight()
                            && hunger < num("hunger_ticks", 18000) * 1.5);
        }

        @Override
        public boolean canUse() {
            return (tickCount >> 1) % 10 == 0 && time();
        }

        @Override
        public boolean canContinueToUse() {
            return time();
        }

        @Override
        public void tick() {
            Vec3 spot = denSpot(num("den_ring", 4.0));
            boolean watch = onWatch() && pack().size() > 1;
            // at its place, or near and as close as it gets (they jostle; the ring is loose): there
            double off = distanceToSqr(spot);
            double near = num("den_arrive", 2.2);
            boolean far = off > sq(near * 2);
            if (far || off > sq(near) && !navigation.isDone() && !rig.seated()) {
                if (rig.seated()) {
                    rig.setSeated(false, getYRot());
                }
                if (navigation.isDone() || far && tickCount % 20 == 0) {
                    moveTo(spot, off > 100 ? num("den_speed", 1.3) : 0.9);
                }
                return;
            }
            navigation.stop();
            if (watch) {
                if (rig.seated()) {
                    rig.setSeated(false, getYRot());
                }
                if (random.nextInt(160) == 0) {
                    sniff();
                }
            } else if (!rig.seated()) {
                // curled round the den's middle, nose to tail
                Vec3 c = Vec3.atBottomCenterOf(den).subtract(position());
                float yaw = (float) Math.toDegrees(Math.atan2(-c.x, c.z)) + 90f;
                rig.setSeated(true, yaw);
            }
        }

        @Override
        public void stop() {
            if (rig.seated()) {
                rig.setSeated(false, getYRot());
            }
        }
    }

    /** The leader on a scent: along the trail to the freshest mark, nose down; it gives up when the trail goes cold. */
    final class TrackGoal extends Goal {
        TrackGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return leads() && trail != null && getTarget() == null;
        }

        @Override
        public boolean canContinueToUse() {
            return trail != null && getTarget() == null && trailTicks < ticks("track_ticks", 600);
        }

        @Override
        public void tick() {
            trailTicks++;
            if (trail == null) {
                return;
            }
            if (trailTicks % 60 == 1) {
                sniff();
            }
            if (distanceToSqr(trail.at()) < 4) {
                trail = null; // lost it here; the senses pick up the next mark
                return;
            }
            if (navigation.isDone() || tickCount % 20 == 0) {
                moveTo(trail.at(), num("track_speed", 1.0));
            }
        }

        @Override
        public void stop() {
            if (trailTicks >= ticks("track_ticks", 600)) {
                trail = null;
            }
            trailTicks = 0;
        }
    }

    /**
     * A packmate keeps its place behind the leader: two abreast, rows back, {@code formation_spacing} apart; it
     * runs to catch up when it has fallen far behind.
     */
    final class FormationGoal extends Goal {
        FormationGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Nullable
        private Whitespine lead() {
            Whitespine l = leader();
            return l != null && l != Whitespine.this ? l : null;
        }

        @Override
        public boolean canUse() {
            Whitespine l = lead();
            return l != null && getTarget() == null && distanceToSqr(slot(l)) > sq(num("slot_tolerance", 2.5));
        }

        @Override
        public boolean canContinueToUse() {
            Whitespine l = lead();
            return l != null && getTarget() == null && distanceToSqr(slot(l)) > 1.5;
        }

        @Override
        public void start() {
            if (rig.seated()) {
                rig.setSeated(false, getYRot());
            }
        }

        @Override
        public void tick() {
            Whitespine l = lead();
            if (l == null || !navigation.isDone() && tickCount % 10 != 0) {
                return;
            }
            Vec3 slot = slot(l);
            double d = Math.sqrt(distanceToSqr(slot));
            double speed = d > num("regroup_distance", 12) ? num("catch_speed", 1.35) : num("wander_speed", 0.8) * 1.1;
            moveTo(slot, speed);
        }

        Vec3 slot(Whitespine l) {
            List<Whitespine> p = new ArrayList<>(l.pack());
            p.remove(l);
            p.sort(Comparator.comparingInt(Entity::getId));
            int k = p.indexOf(Whitespine.this) + 1;
            double sp = num("formation_spacing", 2.6) * l.getScale();
            double yaw = Math.toRadians(l.getYRot());
            Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
            int row = (k + 1) / 2;
            int side = k % 2 == 1 ? -1 : 1;
            return l.position().subtract(fwd.scale(row * sp)).add(right.scale(side * sp * 0.6));
        }
    }

    /**
     * The leader (or one alone) roams round the den, waypoint to waypoint, and stops to wait while any of the pack
     * is far behind; strayed too far from the den, it heads back.
     */
    final class RoamGoal extends Goal {
        private int pause;
        private boolean waiting;

        RoamGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return leads() && getTarget() == null && trail == null && busy <= 0 && (tickCount >> 1) % 5 == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return leads() && getTarget() == null && trail == null;
        }

        @Override
        public void tick() {
            Whitespine straggler = null;
            double far = num("straggle_distance", 10);
            for (Whitespine w : pack()) {
                if (w != Whitespine.this && w.distanceToSqr(Whitespine.this) > far * far && !w.rig.seated()) {
                    straggler = w;
                }
            }
            if (straggler != null) {
                // wait for it
                navigation.stop();
                getLookControl().setLookAt(straggler);
                waiting = true;
                return;
            }
            if (waiting) {
                waiting = false;
                pause = 10;
            }
            if (!navigation.isDone()) {
                return;
            }
            if (pause > 0) {
                pause--;
                return;
            }
            pause = ticks("roam_pause", 120) + random.nextInt(Math.max(1, ticks("roam_pause", 120)));
            Vec3 c = den == null ? position() : Vec3.atBottomCenterOf(den);
            double r = num("roam_radius", 24);
            Vec3 to;
            if (den != null && distanceToSqr(c) > sq(r * 1.3)) {
                to = c; // back towards the den
            } else {
                double a = random.nextDouble() * Math.PI * 2;
                double d = r * (0.35 + 0.65 * random.nextDouble());
                to = c.add(Math.cos(a) * d, 0, Math.sin(a) * d);
            }
            BlockPos ground = level().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    BlockPos.containing(to));
            if (Math.abs(ground.getY() - getY()) < 12) {
                to = new Vec3(to.x, ground.getY(), to.z);
            } else {
                to = new Vec3(to.x, getY(), to.z);
            }
            moveTo(to, num("wander_speed", 0.8));
        }
    }

    /** Idle: sniffing the air, a shake, the tail lashed lazily. */
    final class IdleGoal extends Goal {
        private int left;

        IdleGoal() {
            setFlags(EnumSet.of(Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return getTarget() == null && busy <= 0 && navigation.isDone() && random.nextInt(240) == 0;
        }

        @Override
        public void start() {
            left = 40;
            int pick = random.nextInt(4);
            if (pick < 2) {
                sniff();
            } else if (pick == 2) {
                playAction("shake", 0);
            } else {
                playAction("lash", 0);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return --left > 0 && getTarget() == null;
        }
    }

    /** The leader (or a member, alerting it) takes up what it senses: a player close by sight or smell. */
    final class SenseTargetGoal extends TargetGoal {
        @Nullable
        private LivingEntity found;

        SenseTargetGoal() {
            super(Whitespine.this, false, false);
        }

        @Override
        public boolean canUse() {
            if (getTarget() != null || dormant() || routed > 0 || (tickCount >> 1) % 5 != 0) {
                return false;
            }
            found = sense();
            return found != null;
        }

        @Override
        public void start() {
            if (found != null) {
                sniff();
                alert(found);
                if (getTarget() == null) {
                    setTarget(found);
                }
            }
            super.start();
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }

    /** Hungry, the leader picks prey it can smell or see; the pack follows it in. */
    final class PreyTargetGoal extends TargetGoal {
        @Nullable
        private LivingEntity found;

        PreyTargetGoal() {
            super(Whitespine.this, false, false);
        }

        @Override
        public boolean canUse() {
            if (!leads() || getTarget() != null || routed > 0 || hunger < num("hunger_ticks", 18000)
                    || (tickCount >> 1) % 10 != 0) {
                return false;
            }
            found = prey();
            return found != null;
        }

        @Override
        public void start() {
            if (found != null) {
                setTarget(found);
                rally(found);
                reckon();
            }
            super.start();
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Hunger", hunger);
        tag.putInt("PenTicks", penTicks);
        tag.putBoolean("Dormant", dormant());
        if (leader != null) {
            tag.putUUID("PackLeader", leader);
        }
        if (den != null) {
            tag.put("Den", NbtUtils.writeBlockPos(den));
        }
        ListTag cut = new ListTag();
        for (String b : rig.severedBones()) {
            cut.add(StringTag.valueOf(b));
        }
        tag.put("Severed", cut);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        hunger = tag.getInt("Hunger");
        penTicks = tag.getInt("PenTicks");
        leader = tag.hasUUID("PackLeader") ? tag.getUUID("PackLeader") : null;
        den = NbtUtils.readBlockPos(tag, "Den").orElse(null);
        penAnchor = position();
        ListTag cut = tag.getList("Severed", Tag.TAG_STRING);
        for (int i = 0; i < cut.size(); i++) {
            rig.sever(cut.getString(i));
        }
        if (tag.getBoolean("Dormant") && !dormant()) {
            goDormant(); // saves from before the shell was a variant (the variant mark saves itself)
        }
    }

    // ---------------------------------------------------------------- sounds

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        if (dormant()) {
            return null;
        }
        Mood m = mood();
        return m == Mood.STALK || m == Mood.HARASS ? Fauna.WHITESPINE_GROWL.get() : Fauna.WHITESPINE_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Fauna.WHITESPINE_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Fauna.WHITESPINE_DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(Fauna.WHITESPINE_STEP.get(), 0.35f, 0.9f + random.nextFloat() * 0.2f);
    }

    @Override
    public float getVoicePitch() {
        return (float) (1.1 - 0.3 * (getScale() - 1));
    }
}
