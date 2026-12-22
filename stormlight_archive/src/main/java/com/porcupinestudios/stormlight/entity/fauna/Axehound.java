package com.porcupinestudios.stormlight.entity.fauna;

import com.porcupinestudios.ringbearer.api.rig.RigDriver;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import com.porcupinestudios.ringbearer.api.rig.RigSkeleton;
import com.porcupinestudios.ringbearer.api.rig.Rigs;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.CreatureStats;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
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
 * An axehound: Roshar's dog, an arthropod with a scaly, barely shelled hide, antennae and six legs, running on four
 * with its front claws folded close (docs/plans/roshar-fauna.md). Drawn on its rig ({@code rig/axehound.json}).
 * <p>
 * Wild ones are bigger and rove in packs behind a leader, hunt when hungry (the pack flanking before it closes), and
 * break and scatter when the fight goes against them. Fed meat they can be tamed: then they follow, sit, defend and
 * hunt with their owner, or guard a post and trumpet at intruders. All of them feel a highstorm coming long before it
 * shows, grow restless, and lie up in the best lee they can find until it has passed.
 */
public class Axehound extends TamableAnimal implements RigHost {
    private static final ResourceLocation RIG = StormlightArchive.id("axehound");
    private static final FaunaTuning T = FaunaTuning.of("axehound");
    private static CreatureStats stats;

    private static final EntityDataAccessor<CompoundTag> RIG_STATE =
            SynchedEntityData.defineId(Axehound.class, EntityDataSerializers.COMPOUND_TAG);
    /** Coat: 0 umber, 1 slate, 2 rust, 3 sand. */
    private static final EntityDataAccessor<Integer> VARIANT =
            SynchedEntityData.defineId(Axehound.class, EntityDataSerializers.INT);
    /** Restless before a storm (client: the whine and trembling). */
    private static final EntityDataAccessor<Boolean> RESTLESS =
            SynchedEntityData.defineId(Axehound.class, EntityDataSerializers.BOOLEAN);

    private final RigDriver rig;
    /** The wild pack's leader (itself when it leads); null for a tame one. */
    @Nullable
    private UUID leader;
    /** Ticks since it last ate (wild): hunger drives the hunt. */
    private int hunger;
    @Nullable
    private BlockPos guardPost;
    /** How many the pack counted when the fight began (morale). */
    private int packAtFight;
    /** Ticks left fleeing after its pack broke. */
    private int routed;
    /** Ticks left of an action that holds it still (eating, trumpeting). */
    private int busy;

    public Axehound(EntityType<? extends TamableAnimal> type, Level level) {
        super(type, level);
        rig = new RigDriver(this);
        setId(ENTITY_COUNTER.getAndAdd(RigDriver.MAX_PARTS + 1) + 1);
    }

    // ---------------------------------------------------------------- numbers

    static CreatureStats stats() {
        if (stats == null) {
            stats = CreatureStats.load("axehound");
        }
        return stats;
    }

    public static AttributeSupplier.Builder createAttributes() {
        CreatureStats s = stats();
        return Animal.createMobAttributes()
                .add(Attributes.MAX_HEALTH, s.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, s.get("movement_speed"))
                .add(Attributes.ATTACK_DAMAGE, s.get("attack_damage"))
                .add(Attributes.ARMOR, s.get("armor"))
                .add(Attributes.FOLLOW_RANGE, s.get("follow_range"))
                .add(Attributes.STEP_HEIGHT, s.get("step_height"));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RIG_STATE, new CompoundTag());
        builder.define(VARIANT, 0);
        builder.define(RESTLESS, false);
    }

    public int variant() {
        return entityData.get(VARIANT);
    }

    public boolean restless() {
        return entityData.get(RESTLESS);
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
    public boolean rigAlly(Entity other) {
        return other instanceof Axehound a && (isPackmate(a) || a.isTame() && isTame());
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

    /** On bare rock or soil, in light, as chulls. */
    public static boolean canSpawn(EntityType<Axehound> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
            RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && level.getRawBrightness(pos, 0) > 8;
    }

    /** A wild one: larger than a kept hound, a coat, and a pack (the biggest near it leads). */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
            @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, reason, data);
        entityData.set(VARIANT, random.nextInt(4));
        if (reason != MobSpawnType.BREEDING && !isBaby()) {
            double lo = T.num("wild_scale_min", 1.15);
            double hi = T.num("wild_scale_max", 1.35);
            getAttribute(Attributes.SCALE).setBaseValue(lo + random.nextDouble() * (hi - lo));
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(stats().get("max_health") * T.num("wild_health", 1.4));
            setHealth(getMaxHealth());
            refreshDimensions();
        }
        hunger = random.nextInt(T.ticks("hunger_ticks", 12000));
        joinPack();
        return out;
    }

    // ---------------------------------------------------------------- the pack

    public boolean leads() {
        return !isTame() && getUUID().equals(leader);
    }

    public boolean isPackmate(Axehound other) {
        return !isTame() && !other.isTame() && leader != null && leader.equals(other.leader);
    }

    /** The wild ones of its pack within reach, itself included. */
    public List<Axehound> pack() {
        double r = T.num("pack_radius", 24);
        return level().getEntitiesOfClass(Axehound.class, getBoundingBox().inflate(r),
                a -> a.isAlive() && (a == this || isPackmate(a)));
    }

    @Nullable
    public Axehound leader() {
        if (leader == null || isTame()) {
            return null;
        }
        if (leads()) {
            return this;
        }
        Entity e = level() instanceof ServerLevel sl ? sl.getEntity(leader) : null;
        return e instanceof Axehound a && a.isAlive() && a.distanceTo(this) < T.num("pack_radius", 24) * 2 ? a : null;
    }

    /** Joins the nearest wild pack, or the biggest wild one near leads a new one. */
    private void joinPack() {
        if (isTame()) {
            leader = null;
            return;
        }
        double r = T.num("pack_radius", 24);
        Axehound best = null;
        for (Axehound a : level().getEntitiesOfClass(Axehound.class, getBoundingBox().inflate(r),
                a -> a != this && a.isAlive() && !a.isTame() && a.leader != null)) {
            Axehound l = a.leader();
            if (l != null && (best == null || l.getScale() > best.getScale())) {
                best = l;
            }
        }
        leader = best != null && best.pack().size() < T.num("pack_max", 6) ? best.getUUID() : getUUID();
    }

    /** With no leader in reach, the biggest of those left leads. */
    private void keepPack() {
        if (isTame() || !every(40)) {
            return;
        }
        if (leader == null || leader() == null) {
            Axehound biggest = this;
            for (Axehound a : level().getEntitiesOfClass(Axehound.class, getBoundingBox().inflate(T.num("pack_radius", 24)),
                    a -> a != this && a.isAlive() && !a.isTame() && (a.leader == null || a.leader.equals(leader)))) {
                if (a.getScale() > biggest.getScale()) {
                    biggest = a;
                }
            }
            UUID was = leader;
            for (Axehound a : level().getEntitiesOfClass(Axehound.class, getBoundingBox().inflate(T.num("pack_radius", 24)),
                    a -> a.isAlive() && !a.isTame() && (a.leader == null || a.leader.equals(was)))) {
                a.leader = biggest.getUUID();
            }
            leader = biggest.getUUID();
            if (biggest == this) {
                trumpet(); // the new leader calls the pack together
            }
        }
    }

    /** A hunt or fight: the pack takes the leader's target, and counts itself for morale. */
    private void rallyPack(LivingEntity target) {
        List<Axehound> pack = pack();
        for (Axehound a : pack) {
            if (a != this && a.getTarget() == null && a.routed <= 0) {
                a.setTarget(target);
                a.packAtFight = pack.size();
            }
        }
        packAtFight = pack.size();
    }

    /** The pack breaks when half of it is gone or its leader is: every wild one near flees and scatters. */
    private void checkMorale() {
        if (isTame() || getTarget() == null || packAtFight == 0 || !every(10)) {
            return;
        }
        int now = pack().size();
        boolean leaderLost = leader() == null;
        if (now <= packAtFight * T.num("break_share", 0.5) || leaderLost && packAtFight > 1
                || getHealth() < getMaxHealth() * 0.25) {
            LivingEntity from = getTarget();
            for (Axehound a : pack()) {
                a.rout(from);
            }
            rout(from);
        }
    }

    private void rout(@Nullable LivingEntity from) {
        routed = T.ticks("rout_ticks", 200);
        packAtFight = 0;
        setTarget(null);
        if (from != null) {
            Vec3 away = position().subtract(from.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-3 ? new Vec3(1, 0, 0) : away.normalize();
            Vec3 to = position().add(away.scale(16)).add(random.nextGaussian() * 6, 0, random.nextGaussian() * 6);
            getNavigation().moveTo(to.x, to.y, to.z, T.num("flee_speed", 1.6));
        }
    }

    // ---------------------------------------------------------------- taming, guarding, feeding

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(Fauna.AXEHOUND_FOOD);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level().isClientSide) {
            boolean mine = isOwnedBy(player) || isTame() && isFood(held) || !isTame() && isFood(held);
            return mine ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        if (isTame() && isOwnedBy(player)) {
            if (isFood(held) && getHealth() < getMaxHealth()) {
                usePlayerItem(player, hand, held);
                heal(6);
                playAction("eat", 50);
                return InteractionResult.SUCCESS;
            }
            if (held.isEmpty() && player.isShiftKeyDown()) {
                setGuardPost(guardPost == null ? blockPosition() : null);
                player.displayClientMessage(Component.translatable(guardPost == null
                        ? "message.stormlight_archive.axehound.unguard" : "message.stormlight_archive.axehound.guard"), true);
                return InteractionResult.SUCCESS;
            }
            InteractionResult r = super.mobInteract(player, hand);
            if (!r.consumesAction() && !isFood(held)) {
                setOrderedToSit(!isOrderedToSit());
                rig.setSeated(isOrderedToSit(), getYRot());
                jumping = false;
                navigation.stop();
                setTarget(null);
                return InteractionResult.SUCCESS;
            }
            return r;
        }
        if (!isTame() && isFood(held)) {
            usePlayerItem(player, hand, held);
            hunger = 0;
            playAction("eat", 40);
            double chance = isBaby() ? T.num("tame_chance_pup", 0.34) : T.num("tame_chance_adult", 0.1);
            if (random.nextDouble() < chance && !net.neoforged.neoforge.event.EventHooks.onAnimalTame(this, player)) {
                tame(player);
                leader = null;
                navigation.stop();
                setTarget(null);
                setOrderedToSit(true);
                rig.setSeated(true, getYRot());
                level().broadcastEntityEvent(this, (byte) 7);
                trumpet();
            } else {
                level().broadcastEntityEvent(this, (byte) 6);
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    public void setGuardPost(@Nullable BlockPos post) {
        guardPost = post;
        if (post != null) {
            setOrderedToSit(false);
            rig.setSeated(false, getYRot());
        }
    }

    @Nullable
    public BlockPos guardPost() {
        return guardPost;
    }

    @Override
    public void setOrderedToSit(boolean sit) {
        super.setOrderedToSit(sit);
        if (rig != null && !level().isClientSide) {
            rig.setSeated(sit, getYRot());
        }
    }

    /** A pup of two tame hounds is born tame to the same owner, the size of a kept hound when grown. */
    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        Axehound pup = Fauna.AXEHOUND.get().create(level);
        if (pup != null) {
            pup.entityData.set(VARIANT, random.nextBoolean() ? variant()
                    : other instanceof Axehound o ? o.variant() : variant());
            if (getOwnerUUID() != null) {
                pup.setOwnerUUID(getOwnerUUID());
                pup.setTame(true, true);
            }
        }
        return pup;
    }

    @Override
    public boolean canMate(Animal other) {
        return other instanceof Axehound a && a != this && isTame() && a.isTame() && isInLove() && a.isInLove()
                && !isOrderedToSit() && !a.isOrderedToSit();
    }

    // ---------------------------------------------------------------- behaviour

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new StormShelterGoal());
        goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(3, new RoutGoal());
        goalSelector.addGoal(4, new HuntGoal());
        goalSelector.addGoal(5, new EatFoundGoal());
        goalSelector.addGoal(6, new FollowOwnerGoal(this, 1.15, 8f, 3f));
        goalSelector.addGoal(6, new GuardGoal());
        goalSelector.addGoal(7, new BreedGoal(this, 1.0));
        goalSelector.addGoal(8, new FollowLeaderGoal());
        goalSelector.addGoal(9, new IdleGoal());
        goalSelector.addGoal(10, new WaterAvoidingRandomStrollGoal(this, 0.9) {
            @Override
            public boolean canUse() {
                return guardPost == null && (isTame() || leads() || leader() == null) && super.canUse();
            }
        });
        goalSelector.addGoal(11, new LookAtPlayerGoal(this, Player.class, 8f));
        goalSelector.addGoal(12, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
        targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
        targetSelector.addGoal(3, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                return routed <= 0 && super.canUse();
            }

            @Override
            public void start() {
                super.start();
                if (!isTame() && getTarget() != null) {
                    rallyPack(getTarget());
                }
            }
        });
        targetSelector.addGoal(4, new GuardTargetGoal());
        targetSelector.addGoal(5, new PreyTargetGoal());
    }

    /** A strike of the jaws and claws, landing when the bite action's cue does. */
    private int biteIn = -1;

    private void bite(LivingEntity target) {
        if (busy > 0 || biteIn >= 0) {
            return;
        }
        playAction("bite", 0);
        biteIn = 6;
        RigBits.sound(this, Fauna.AXEHOUND_GROWL.get(), 0.7f, 1.2f);
    }

    private void landBite() {
        LivingEntity target = getTarget();
        if (target != null && target.isAlive() && distanceToSqr(target) < reachSqr(target)) {
            float dmg = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
            if (target.hurt(damageSources().mobAttack(this), dmg)) {
                Vec3 push = target.position().subtract(position()).multiply(1, 0, 1).normalize().scale(0.35);
                target.push(push.x, 0.15, push.z);
            }
        }
    }

    private double reachSqr(LivingEntity target) {
        double r = getBbWidth() * 1.4 + target.getBbWidth() * 0.5 + 0.6;
        return r * r;
    }

    /** Plays a rig action; {@code hold} ticks it stands still for it. */
    private void playAction(String name, int hold) {
        rig.playAction(name, getYRot());
        busy = Math.max(busy, hold);
        if (hold > 0) {
            navigation.stop();
        }
    }

    /** The call: gathers the pack, sounds an alarm, greets its owner. */
    public void trumpet() {
        playAction("trumpet", 30);
        RigBits.sound(this, Fauna.AXEHOUND_TRUMPET.get(), 2.0f, isBaby() ? 1.5f : 1f);
    }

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
        if (biteIn >= 0 && biteIn-- == 0) {
            landBite();
        }
        if (routed > 0) {
            routed--;
        }
        if (!isTame()) {
            hunger++;
            keepPack();
            checkMorale();
        }
        if (every(20)) {
            boolean storm = StormSense.coming(level(), getX(), getZ(), T.num("storm_sense_ticks", 2400));
            entityData.set(RESTLESS, storm);
        }
    }

    // ---------------------------------------------------------------- goals

    /** Before and through a highstorm: to the best lee in reach, and lie there until it has passed. */
    final class StormShelterGoal extends Goal {
        @Nullable
        private BlockPos spot;
        private int lookAgain;
        private int whine;

        StormShelterGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return restless() && !isOrderedToSit() && routed <= 0
                    && (getTarget() == null || StormSense.storming(level(), getX(), getZ()));
        }

        @Override
        public boolean canContinueToUse() {
            return restless() && !isOrderedToSit();
        }

        @Override
        public void start() {
            spot = pick();
            lookAgain = 100;
            setTarget(null);
        }

        @Nullable
        private BlockPos pick() {
            LivingEntity owner = getOwner();
            if (owner != null && distanceTo(owner) < 24 && com.porcupinestudios.stormlight.weather.Highstorms
                    .exposure(level(), owner) < 0.3) {
                return owner.blockPosition(); // a sheltered owner: stay by them
            }
            Axehound l = leader();
            if (l != null && l != Axehound.this && l.goalSpot() != null) {
                BlockPos ls = l.goalSpot(); // huddle with the pack in the leader's lee
                BlockPos near = StormSense.standing(Axehound.this, ls.getX() + random.nextInt(5) - 2,
                        ls.getZ() + random.nextInt(5) - 2, ls.getY());
                return near != null ? near : ls;
            }
            return StormSense.shelter(Axehound.this, (int) T.num("shelter_radius", 24), 48);
        }

        @Override
        public void tick() {
            if (--whine <= 0) {
                whine = 120 + random.nextInt(160);
                RigBits.sound(Axehound.this, Fauna.AXEHOUND_WHINE.get(), 0.8f, 1f);
                if (!rig.seated()) {
                    rig.playAction("whine", getYRot());
                }
            }
            if (--lookAgain <= 0) {
                lookAgain = 200;
                BlockPos again = pick();
                if (again != null) {
                    spot = again;
                }
            }
            if (spot != null && distanceToSqr(Vec3.atBottomCenterOf(spot)) > 2.5) {
                if (rig.seated()) {
                    rig.setSeated(false, getYRot());
                }
                if (navigation.isDone() || every(20)) {
                    navigation.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, T.num("shelter_speed", 1.3));
                }
            } else {
                navigation.stop();
                if (!rig.seated()) {
                    // lie down facing away from the wind (it comes from the east)
                    rig.setSeated(true, 90f);
                }
            }
        }

        @Override
        public void stop() {
            if (!isOrderedToSit()) {
                rig.setSeated(false, getYRot());
                playAction("shake", 22); // shaking the storm water off
            }
            spot = null;
        }

        BlockPos spot() {
            return spot;
        }
    }

    @Nullable
    BlockPos goalSpot() {
        for (var g : goalSelector.getAvailableGoals()) {
            if (g.isRunning() && g.getGoal() instanceof StormShelterGoal s) {
                return s.spot();
            }
        }
        return null;
    }

    /** A broken pack runs, each its own way, then regroups. */
    final class RoutGoal extends Goal {
        RoutGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return routed > 0;
        }

        @Override
        public void tick() {
            if (navigation.isDone() && routed > 20) {
                Vec3 to = position().add(random.nextGaussian() * 10, 0, random.nextGaussian() * 10);
                navigation.moveTo(to.x, to.y, to.z, T.num("flee_speed", 1.6));
            }
        }
    }

    /**
     * The fight: the leader (or a lone hound) goes straight in; packmates circle out to the flanks first (each its own
     * angle round the target), then close. A bite when in reach.
     */
    final class HuntGoal extends Goal {
        private int repath;
        private int cooldown;

        HuntGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = getTarget();
            return t != null && t.isAlive() && routed <= 0 && !isOrderedToSit() && busy <= 0;
        }

        @Override
        public void start() {
            RigBits.sound(Axehound.this, Fauna.AXEHOUND_GROWL.get(), 0.9f, 1f);
            if (rig.seated()) {
                rig.setSeated(false, getYRot());
            }
        }

        @Override
        public void tick() {
            LivingEntity t = getTarget();
            if (t == null) {
                return;
            }
            getLookControl().setLookAt(t, 30f, 30f);
            double d2 = distanceToSqr(t);
            if (cooldown > 0) {
                cooldown--;
            }
            if (d2 < reachSqr(t)) {
                navigation.stop();
                if (cooldown <= 0) {
                    bite(t);
                    cooldown = T.ticks("bite_cooldown", 18);
                }
                return;
            }
            if (--repath > 0) {
                return;
            }
            repath = 8;
            Vec3 goal = t.position();
            Axehound l = leader();
            List<Axehound> pack = isTame() ? List.of() : pack();
            int k = pack.indexOf(Axehound.this);
            double flank = T.num("flank_distance", 6);
            if (l != null && l != Axehound.this && k > 0 && d2 > (flank * 0.7) * (flank * 0.7)) {
                // the flank: round the target to an angle of its own, measured from the leader's side
                Vec3 fromLeader = l.position().subtract(t.position()).multiply(1, 0, 1);
                double base = Math.atan2(fromLeader.z, fromLeader.x);
                double a = base + (k % 2 == 0 ? 1 : -1) * (Math.PI * 0.35 + 0.3 * (k / 2));
                goal = t.position().add(Math.cos(a) * flank, 0, Math.sin(a) * flank);
            }
            navigation.moveTo(goal.x, goal.y, goal.z, T.num("hunt_speed", 1.45));
        }

        @Override
        public void stop() {
            navigation.stop();
        }
    }

    /** After a kill (or food dropped near): go to the food lying about, eat it. */
    final class EatFoundGoal extends Goal {
        @Nullable
        private ItemEntity food;

        EatFoundGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (getTarget() != null || isOrderedToSit() || !every(10)
                    || hunger < T.num("hunger_ticks", 12000) * 0.25 && !isTame()) {
                return false;
            }
            List<ItemEntity> near = level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(10),
                    i -> isFood(i.getItem()));
            food = near.isEmpty() ? null : near.get(0);
            return food != null && (!isTame() || getHealth() < getMaxHealth());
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
            if (distanceToSqr(food) > 2.2) {
                navigation.moveTo(food, 1.1);
                return;
            }
            food.getItem().shrink(1);
            if (food.getItem().isEmpty()) {
                food.discard();
            }
            hunger = 0;
            heal(4);
            playAction("eat", 50);
            RigBits.sound(Axehound.this, Fauna.AXEHOUND_AMBIENT.get(), 0.6f, 0.9f);
            food = null;
        }
    }

    /** Guarding: keep near the post, pace it, sniff the ground. */
    final class GuardGoal extends Goal {
        GuardGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return isTame() && guardPost != null && !isOrderedToSit() && getTarget() == null
                    && (distanceToSqr(Vec3.atBottomCenterOf(guardPost)) > 16 || random.nextInt(80) == 0);
        }

        @Override
        public boolean canContinueToUse() {
            return guardPost != null && !navigation.isDone() && getTarget() == null;
        }

        @Override
        public void start() {
            double r = T.num("guard_radius", 6);
            BlockPos p = guardPost.offset((int) (random.nextGaussian() * r / 2), 0, (int) (random.nextGaussian() * r / 2));
            navigation.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0.9);
        }

        @Override
        public void stop() {
            if (random.nextInt(3) == 0) {
                playAction("sniff", 0);
            }
        }
    }

    /** A wild packmate keeps near its leader, ranging a little round it. */
    final class FollowLeaderGoal extends Goal {
        @Nullable
        private Axehound l;

        FollowLeaderGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            l = leader();
            return l != null && l != Axehound.this && distanceToSqr(l) > T.num("pack_keep", 7) * T.num("pack_keep", 7);
        }

        @Override
        public boolean canContinueToUse() {
            return l != null && l.isAlive() && distanceToSqr(l) > 9 && getTarget() == null;
        }

        @Override
        public void tick() {
            if (l != null && (navigation.isDone() || every(15))) {
                Vec3 p = l.position().add(random.nextGaussian() * 3, 0, random.nextGaussian() * 3);
                navigation.moveTo(p.x, p.y, p.z, distanceToSqr(l) > 256 ? 1.4 : 1.05);
            }
        }
    }

    /** Idle: sniff the ground, shake, lie down for a while when nothing is going on (and at night). */
    final class IdleGoal extends Goal {
        private int left;

        IdleGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return getTarget() == null && busy <= 0 && navigation.isDone() && !isOrderedToSit()
                    && random.nextInt(level().isNight() ? 60 : 200) == 0;
        }

        @Override
        public void start() {
            int pick = random.nextInt(level().isNight() ? 2 : 6);
            if (pick == 0) {
                left = 200 + random.nextInt(400); // lie down a while
                rig.setSeated(true, getYRot());
            } else if (pick < 4) {
                left = 40;
                playAction("sniff", 0);
            } else {
                left = 22;
                playAction("shake", 22);
            }
        }

        @Override
        public boolean canContinueToUse() {
            return left > 0 && getTarget() == null && !restless();
        }

        @Override
        public void tick() {
            left--;
        }

        @Override
        public void stop() {
            if (!isOrderedToSit()) {
                rig.setSeated(false, getYRot());
            }
        }
    }

    /** A guarding hound takes on any monster coming near its post: first the alarm (the intruder glows), then it fights. */
    final class GuardTargetGoal extends TargetGoal {
        @Nullable
        private LivingEntity found;

        GuardTargetGoal() {
            super(Axehound.this, false, false);
        }

        @Override
        public boolean canUse() {
            if (!isTame() || isOrderedToSit() || !every(10)) {
                return false;
            }
            BlockPos centre = guardPost != null ? guardPost : getOwner() != null ? getOwner().blockPosition() : null;
            if (centre == null) {
                return false;
            }
            double r = T.num("guard_alert_radius", 14);
            List<LivingEntity> near = level().getEntitiesOfClass(LivingEntity.class, new AABB(centre).inflate(r),
                    e -> e instanceof Enemy && e.isAlive() && !(e instanceof Axehound));
            found = near.isEmpty() ? null : near.get(0);
            return found != null;
        }

        @Override
        public void start() {
            if (found != null) {
                setTarget(found);
                trumpet();
                found.addEffect(new MobEffectInstance(MobEffects.GLOWING, T.ticks("alarm_glow_ticks", 100), 0, false, false));
            }
            super.start();
        }
    }

    /** A hungry wild leader picks prey; the pack follows it in. */
    final class PreyTargetGoal extends TargetGoal {
        @Nullable
        private LivingEntity prey;

        PreyTargetGoal() {
            super(Axehound.this, true, false);
        }

        @Override
        public boolean canUse() {
            if (isTame() || !leads() || routed > 0 || hunger < T.num("hunger_ticks", 12000) || !every(20)) {
                return false;
            }
            double r = T.num("hunt_radius", 28);
            List<LivingEntity> near = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r),
                    e -> e.getType().is(Fauna.AXEHOUND_PREY) && e.isAlive()
                            && TargetingConditions.forCombat().range(r).test(Axehound.this, e));
            prey = null;
            for (LivingEntity e : near) {
                if (prey == null || distanceToSqr(e) < distanceToSqr(prey)) {
                    prey = e;
                }
            }
            return prey != null;
        }

        @Override
        public void start() {
            setTarget(prey);
            trumpet();
            rallyPack(prey);
            super.start();
        }
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Variant", variant());
        tag.putInt("Hunger", hunger);
        if (leader != null) {
            tag.putUUID("PackLeader", leader);
        }
        if (guardPost != null) {
            tag.put("GuardPost", NbtUtils.writeBlockPos(guardPost));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(VARIANT, tag.getInt("Variant"));
        hunger = tag.getInt("Hunger");
        leader = tag.hasUUID("PackLeader") ? tag.getUUID("PackLeader") : null;
        guardPost = NbtUtils.readBlockPos(tag, "GuardPost").orElse(null);
    }

    // ---------------------------------------------------------------- sounds

    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return restless() ? Fauna.AXEHOUND_WHINE.get() : getTarget() != null ? Fauna.AXEHOUND_GROWL.get()
                : random.nextInt(8) == 0 ? Fauna.AXEHOUND_TRUMPET.get() : Fauna.AXEHOUND_AMBIENT.get();
    }

    @Override
    public void playAmbientSound() {
        super.playAmbientSound();
        if (!level().isClientSide && getTarget() == null && !restless() && random.nextInt(10) == 0) {
            playAction("trumpet", 30);
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Fauna.AXEHOUND_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Fauna.AXEHOUND_DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(Fauna.AXEHOUND_STEP.get(), 0.25f, 0.9f + random.nextFloat() * 0.3f);
    }

    @Override
    public float getVoicePitch() {
        return isBaby() ? 1.4f : (float) (1.15 - 0.25 * (getScale() - 1));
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
