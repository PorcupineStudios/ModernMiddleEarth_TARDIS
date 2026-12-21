package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;

/**
 * A chull: Roshar's big, slow, armoured crustacean, the beast of burden that pulls wagons. Docile: it wanders, follows
 * its food ({@code stormlight_archive:chull_food}, rockbuds by default), breeds on it, and only panics when hurt. Its
 * call is a low thrum, and now and then it clacks its claws (entity event {@link #CLACK}, the model's clack
 * animation). With the harness mod it pulls carts (its draught data ships in this mod). Numbers: {@link CreatureStats}.
 * <p>
 * Up to {@code rig_above_height} blocks tall (2) it is drawn with its plain model ({@code client/ChullModel}); a bigger
 * chull (its size is the {@code minecraft:generic.scale} attribute) goes onto the shared rig
 * ({@code data/stormlight_archive/rig/chull.json}, the API's {@code RigDriver}): feet planted on the real ground, the
 * body tilting over them, a springy tail and antennae, hitboxes for its shell, head, claws and tail.
 */
public class Chull extends Animal implements com.porcupinestudios.ringbearer.api.rig.RigHost {
    public static final byte CLACK = 64;
    public static final TagKey<Item> FOOD = TagKey.create(Registries.ITEM, StormlightArchive.id("chull_food"));
    private static CreatureStats stats;

    /** Client: the claw clack, started by {@link #CLACK}. */
    public final AnimationState clackState = new AnimationState();
    private int clackTick;

    private static final net.minecraft.network.syncher.EntityDataAccessor<net.minecraft.nbt.CompoundTag> RIG_STATE =
            net.minecraft.network.syncher.SynchedEntityData.defineId(Chull.class,
                    net.minecraft.network.syncher.EntityDataSerializers.COMPOUND_TAG);
    private static final net.minecraft.resources.ResourceLocation RIG = StormlightArchive.id("chull");
    private final com.porcupinestudios.ringbearer.api.rig.RigDriver rig;

    public Chull(EntityType<? extends Animal> type, Level level) {
        super(type, level);
        rig = new com.porcupinestudios.ringbearer.api.rig.RigDriver(this);
        setId(ENTITY_COUNTER.getAndAdd(com.porcupinestudios.ringbearer.api.rig.RigDriver.MAX_PARTS + 1) + 1);
        // big chulls steer along their paths (pure pursuit at their profile's turn rate); small ones as vanilla
        moveControl = new com.porcupinestudios.ringbearer.api.navigation.SteeringMoveControl(this);
    }

    // ---- the rig, for chulls over two blocks tall

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RIG_STATE, new net.minecraft.nbt.CompoundTag());
        builder.define(STAGE, 4);
        builder.define(MOLTING, 0);
    }

    // ---- growth: six stages a molt apart ({@link ChullGrowth})

    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> STAGE =
            net.minecraft.network.syncher.SynchedEntityData.defineId(Chull.class,
                    net.minecraft.network.syncher.EntityDataSerializers.INT);
    /** Ticks left of a molt in progress (synced, so clients show it). */
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> MOLTING =
            net.minecraft.network.syncher.SynchedEntityData.defineId(Chull.class,
                    net.minecraft.network.syncher.EntityDataSerializers.INT);
    private static final net.minecraft.resources.ResourceLocation SOFT = StormlightArchive.id("soft_shell");
    private int potential = 4;
    /** Progress through the current stage, 0 to 1. */
    private double grown;
    private long fedUntil;
    private int softTicks;

    public int stage() {
        return entityData.get(STAGE);
    }

    public int potential() {
        return potential;
    }

    public double grown() {
        return grown;
    }

    public boolean molting() {
        return entityData.get(MOLTING) > 0;
    }

    public boolean softShelled() {
        return softTicks > 0;
    }

    /** Sets its stage, potential and progress (spawning, breeding, commands and tests). */
    public void setGrowth(int stage, int potential, double grown) {
        ChullGrowth g = growth();
        this.potential = Math.max(1, Math.min(potential, g.maxStage()));
        entityData.set(STAGE, Math.max(1, Math.min(stage, g.maxStage())));
        this.grown = Math.max(0, Math.min(grown, 1));
        applyStage();
    }

    /** Its size, health and armour from its stage (health keeps its share of the maximum). */
    private void applyStage() {
        ChullGrowth.Stage s = growth().stage(stage());
        float share = getMaxHealth() > 0 ? getHealth() / getMaxHealth() : 1;
        getAttribute(Attributes.SCALE).setBaseValue(s.height() / getType().getDimensions().height());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(s.health());
        getAttribute(Attributes.ARMOR).setBaseValue(s.armor());
        setHealth(Math.max(1, s.health() * share));
        refreshDimensions();
    }

    @Override
    public void onSyncedDataUpdated(net.minecraft.network.syncher.EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (STAGE.equals(key)) {
            refreshDimensions();
        }
    }

    /** Server, each tick: grows (faster when fed lately, slower when crowded, never past the cap), molts when due. */
    private void growthTick() {
        ChullGrowth g = growth();
        int molt = entityData.get(MOLTING);
        if (molt > 0) {
            getNavigation().stop();
            if (molt % 20 == 0) {
                clack();
            }
            entityData.set(MOLTING, molt - 1);
            if (molt == 1) {
                finishMolt();
            }
            return;
        }
        if (softTicks > 0 && --softTicks == 0) {
            getAttribute(Attributes.ARMOR).removeModifier(SOFT);
        }
        int stage = stage();
        ChullGrowth.Stage s = g.stage(stage);
        if (stage >= potential || s.ticks() <= 0) {
            return;
        }
        int neighbours = tickCount % 100 == 0 ? crowd() : lastCrowd;
        grown += g.speed(level().getGameTime() < fedUntil, neighbours) / s.ticks();
        if (grown >= 1 && (onGround() || isNoAi())) {
            entityData.set(MOLTING, g.moltTicks);
        }
    }

    private int lastCrowd;

    private int crowd() {
        lastCrowd = level().getEntitiesOfClass(Chull.class, getBoundingBox().inflate(growth().crowdRadius),
                c -> c != this).size();
        return lastCrowd;
    }

    /** The molt ends: one stage bigger, the shed shell left behind, and soft for a while (low armour). */
    private void finishMolt() {
        ChullGrowth g = growth();
        grown = 0;
        entityData.set(STAGE, Math.min(stage() + 1, g.maxStage()));
        applyStage();
        spawnAtLocation(new ItemStack(SAEntities.CHULL_MOLT.get(), Math.max(1, stage() / 2)));
        softTicks = g.softTicks;
        var armor = getAttribute(Attributes.ARMOR);
        armor.removeModifier(SOFT);
        armor.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(SOFT, g.softArmor,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        playSound(SASounds.CHULL_HURT.get(), 1.2f, 0.6f);
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Stage", stage());
        tag.putInt("Potential", potential);
        tag.putDouble("Grown", grown);
        tag.putLong("FedUntil", fedUntil);
        tag.putInt("Molting", entityData.get(MOLTING));
        tag.putInt("SoftTicks", softTicks);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Stage")) {
            setGrowth(tag.getInt("Stage"), tag.contains("Potential") ? tag.getInt("Potential") : tag.getInt("Stage"),
                    tag.getDouble("Grown"));
            fedUntil = tag.getLong("FedUntil");
            entityData.set(MOLTING, tag.getInt("Molting"));
            softTicks = tag.getInt("SoftTicks");
        }
    }

    /** A new wild chull: a potential, then a stage no higher (elders likelier on the Shattered Plains). */
    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty, MobSpawnType reason,
            @javax.annotation.Nullable net.minecraft.world.entity.SpawnGroupData data) {
        var result = super.finalizeSpawn(level, difficulty, reason, data);
        if (reason != MobSpawnType.BREEDING) {
            ChullGrowth g = growth();
            boolean plains = level.getBiome(blockPosition()).unwrapKey()
                    .map(k -> k.location().getPath().startsWith("shattered_plains")).orElse(false);
            int pot = g.rollPotential(plains, random);
            setGrowth(g.rollWildStage(pot, plains, random), pot, random.nextDouble() * 0.8);
            setHealth(getMaxHealth());
        }
        return result;
    }

    /** Adults breed; feeding any chull its food speeds its growth for a while. */
    @Override
    public net.minecraft.world.InteractionResult mobInteract(Player player, net.minecraft.world.InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (isFood(held) && !level().isClientSide) {
            fedUntil = level().getGameTime() + growth().fedTicks;
        }
        if (isFood(held) && stage() < growth().breedFromStage) {
            if (!level().isClientSide) {
                usePlayerItem(player, hand, held);
                playSound(net.minecraft.sounds.SoundEvents.GENERIC_EAT, 0.8f, 0.6f);
            }
            return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean canFallInLove() {
        return stage() >= growth().breedFromStage && !molting() && super.canFallInLove();
    }

    /** Gemhearts by stage: none from the young, small from some adults, great ones from elders. */
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        ChullGrowth.Gemheart best = null;
        for (ChullGrowth.Gemheart g : growth().gemhearts) {
            if (stage() >= g.stage() && (best == null || g.stage() > best.stage())) {
                best = g;
            }
        }
        if (best != null && random.nextFloat() < best.chance()) {
            net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(best.item())
                    .ifPresent(item -> spawnAtLocation(new ItemStack(item)));
        }
    }

    @Override
    public com.porcupinestudios.ringbearer.api.rig.RigDriver rig() {
        return rig;
    }

    /** How tall it stands, blocks: its type's height times its size. */
    public float standingHeight() {
        return getType().getDimensions().height() * getScale();
    }

    /** Whether it is big enough for the rig ({@code rig_above_height}). */
    public boolean large() {
        return standingHeight() > stats().get("rig_above_height");
    }

    @javax.annotation.Nullable
    @Override
    public com.porcupinestudios.ringbearer.api.rig.RigSkeleton findRig() {
        return large() ? com.porcupinestudios.ringbearer.api.rig.Rigs.byId(level(), RIG) : null;
    }

    @Override
    public float rigState(String key) {
        return entityData.get(RIG_STATE).getFloat(key);
    }

    @Override
    public void setRigState(String key, float value) {
        net.minecraft.nbt.CompoundTag t = entityData.get(RIG_STATE).copy();
        t.putFloat(key, value);
        entityData.set(RIG_STATE, t);
    }

    // ---- big chulls: the shared large navigation (crushing plants, the client steering the body along its path)

    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new com.porcupinestudios.ringbearer.api.navigation.LargeNavigation(this, level);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        if (!level().isClientSide
                || !com.porcupinestudios.ringbearer.api.navigation.Steering.lerpTo(this, x, y, z, yRot)) {
            super.lerpTo(x, y, z, yRot, xRot, steps);
        }
    }

    @Override
    public void aiStep() {
        if (level().isClientSide) {
            com.porcupinestudios.ringbearer.api.navigation.Steering.step(this);
        }
        super.aiStep();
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
    public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() {
        return rig.parts();
    }

    @Override
    public boolean canCollideWith(net.minecraft.world.entity.Entity other) {
        return !rig.ownPart(other) && super.canCollideWith(other);
    }

    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        return rig.cullingBox(super.getBoundingBoxForCulling());
    }

    private static ChullGrowth growth;

    static CreatureStats stats() {
        if (stats == null) {
            stats = CreatureStats.load("chull");
        }
        return stats;
    }

    /** How chulls grow (the {@code growth} table of {@code creature/chull.json}). */
    public static ChullGrowth growth() {
        if (growth == null) {
            growth = new ChullGrowth(stats().json().getAsJsonObject("growth"));
        }
        return growth;
    }

    public static AttributeSupplier.Builder createAttributes() {
        CreatureStats s = stats();
        return Animal.createMobAttributes()
                .add(Attributes.MAX_HEALTH, s.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, s.get("movement_speed"))
                .add(Attributes.ARMOR, s.get("armor"))
                .add(Attributes.KNOCKBACK_RESISTANCE, s.get("knockback_resistance"))
                .add(Attributes.STEP_HEIGHT, s.get("step_height"))
                .add(Attributes.FOLLOW_RANGE, s.get("follow_range"));
    }

    @Override
    protected void registerGoals() {
        CreatureStats s = stats();
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, s.get("panic_speed")));
        goalSelector.addGoal(2, new BreedGoal(this, 1.0));
        goalSelector.addGoal(3, new TemptGoal(this, s.get("tempt_speed"), st -> st.is(FOOD), false));
        goalSelector.addGoal(4, new FollowParentGoal(this, 1.1));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, s.get("wander_speed")));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(FOOD);
    }

    /** Size comes from the stage, never vanilla's baby flag (breeding and spawn eggs would set it). */
    @Override
    public void setBaby(boolean baby) {
        super.setBaby(false);
    }

    /** A calf hatches as a cremling-sized larva (stage 1), with a potential often taken from a parent. */
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        Chull calf = SAEntities.CHULL.get().create(level);
        if (calf != null) {
            int otherPotential = other instanceof Chull c ? c.potential() : potential;
            calf.setGrowth(1, growth().inheritPotential(potential, otherPotential, random), 0);
            calf.setAge(0); // its size is its stage, not vanilla's baby flag
        }
        return calf;
    }

    /** Spawns on any solid ground in daylight (Roshar's ground is rock, so not vanilla's grass rule). */
    public static boolean canSpawn(EntityType<Chull> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && level.getRawBrightness(pos, 0) > 8;
    }

    // ---- sounds and the clack

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SASounds.CHULL_AMBIENT.get();
    }

    @Override
    public void playAmbientSound() {
        super.playAmbientSound();
        if (!level().isClientSide && random.nextDouble() < stats().get("clack_chance")) {
            clack();
        }
    }

    /** Clacks its claws: the sound, and the animation on every client watching (on the rig, its clack action). */
    public void clack() {
        playSound(SASounds.CHULL_CLACK.get(), 0.8f, 0.9f + random.nextFloat() * 0.2f);
        level().broadcastEntityEvent(this, CLACK);
        if (rig.skeleton() != null) {
            rig.playAction("clack", getYRot());
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == CLACK) {
            clackState.start(tickCount);
            clackTick = tickCount;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        rig.tick();
        if (!level().isClientSide && isAlive()) {
            growthTick();
        }
        if (level().isClientSide && molting() && random.nextInt(3) == 0) {
            level().addParticle(new net.minecraft.core.particles.BlockParticleOption(
                    net.minecraft.core.particles.ParticleTypes.BLOCK,
                    net.minecraft.world.level.block.Blocks.BROWN_TERRACOTTA.defaultBlockState()),
                    getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.05, 0);
        }
        if (level().isClientSide && clackState.isStarted() && tickCount - clackTick > 20) {
            clackState.stop();                            // the clack lasts 0.9 s
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SASounds.CHULL_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SASounds.CHULL_DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SASounds.CHULL_STEP.get(), 0.35f, 0.8f + random.nextFloat() * 0.3f);
    }

    @Override
    protected float getSoundVolume() {
        return 1.2f;
    }
}
