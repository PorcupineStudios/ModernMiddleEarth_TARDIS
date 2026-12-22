package com.porcupinestudios.tardisrb.creature.vashta;

import com.porcupinestudios.tardisrb.TardisRB;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * A swarm of Vashta Nerada: a patch of shadow on the ground. It has no body to hit; its {@linkplain #mass() mass} is its
 * health, its reach and its appetite. It moves only through the dark ({@link ShadeNavigation}), eats whatever stands
 * in its reach in the dark, grows, splits, and once big enough puts lights out. Light burns it away. Players aren't
 * eaten at once: part of it comes along as their extra shadow ({@link Shadowed}).
 */
public class VashtaSwarm extends Monster {
    /** Damage that hurts a swarm: fire, lightning and anything else that is light. */
    public static final TagKey<DamageType> BURNED_BY = TagKey.create(Registries.DAMAGE_TYPE,
            TardisRB.id("vashta_burned_by"));
    /** Lights a big swarm can put out. */
    public static final TagKey<Block> SNUFFABLE = TagKey.create(Registries.BLOCK, TardisRB.id("vashta_snuffable"));
    private static final EntityDataAccessor<Float> MASS = SynchedEntityData.defineId(VashtaSwarm.class,
            EntityDataSerializers.FLOAT);
    /** Where its reach stretches to: the id of what it hunts, 0 for nothing. */
    private static final EntityDataAccessor<Integer> HUNTING = SynchedEntityData.defineId(VashtaSwarm.class,
            EntityDataSerializers.INT);
    private static final DustParticleOptions MOTES = new DustParticleOptions(new Vector3f(0.03F, 0.02F, 0.05F), 0.7F);
    /** Under this mass there is nothing left. */
    private static final float NOTHING = 0.5F;

    /** The hive it came from (see {@link Hives}), 0 for none. */
    private long hive;
    /** Ticks it is still full from meat. */
    private int full;

    public VashtaSwarm(EntityType<? extends VashtaSwarm> type, Level level) {
        super(type, level);
        xpReward = 5;
        if (!level.isClientSide) {
            setMass(VashtaTuning.get().swarm().mass());
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, 1).add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.FOLLOW_RANGE, 24).add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.SAFE_FALL_DISTANCE, 256);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MASS, 1F);
        builder.define(HUNTING, 0);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new ShadeNavigation(this, level);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new RetreatGoal());
        goalSelector.addGoal(1, new HuntGoal());
        goalSelector.addGoal(5, new RandomStrollGoal(this, 0.6, 60));
    }

    // ------------------------------------------------------------------ what it is

    public float mass() {
        return entityData.get(MASS);
    }

    public void setMass(float mass) {
        entityData.set(MASS, Math.min(mass, VashtaTuning.get().swarm().maxMass()));
    }

    /** Blocks its shadow reaches from its middle. */
    public float reach() {
        return radius(mass());
    }

    public static float radius(float mass) {
        return VashtaTuning.get().swarm().reach() * (float) Math.sqrt(Math.max(0, mass));
    }

    public Entity hunting() {
        int id = entityData.get(HUNTING);
        return id == 0 ? null : level().getEntity(id);
    }

    public long hive() {
        return hive;
    }

    public void setHive(long hive) {
        this.hive = hive;
    }

    public boolean full() {
        return full > 0;
    }

    /** Puts a new swarm into the world at {@code pos}. */
    public static VashtaSwarm release(ServerLevel level, Vec3 pos, float mass, long hive) {
        VashtaSwarm swarm = VashtaContent.SWARM.get().create(level);
        swarm.moveTo(pos.x, pos.y, pos.z, level.random.nextFloat() * 360, 0);
        swarm.setMass(mass);
        swarm.setHive(hive);
        level.addFreshEntity(swarm);
        return swarm;
    }

    // ------------------------------------------------------------------ living

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            if (random.nextFloat() < 0.08F + mass() * 0.02F) {
                float r = reach();
                double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * r;
                level().addParticle(MOTES, getX() + Math.cos(a) * d, getY() + random.nextDouble() * 0.7,
                        getZ() + Math.sin(a) * d, 0, 0.01, 0);
            }
            return;
        }
        if (!isAlive()) {
            return;
        }
        VashtaTuning.Swarm t = VashtaTuning.get().swarm();
        full = Math.max(0, full - 1);
        if (tickCount % 5 == 0) {
            metabolise(t);
        }
        if (isAlive() && tickCount % t.biteTicks() == 0) {
            feed(t);
        }
        if (isAlive() && mass() >= t.snuffMass() && (tickCount + getId()) % t.snuffTicks() == 0) {
            snuff();
        }
    }

    /** Light burns it, hunger wears it, plenty splits it. Every 5 ticks. */
    private void metabolise(VashtaTuning.Swarm t) {
        VashtaTuning.Light l = VashtaTuning.get().light();
        double light = Shade.light(level(), blockPosition());
        float loss = t.starveRate() / 4;
        if (light >= l.burn()) {
            loss += t.burnRate() * (float) (light - l.shade()) / 4;
            singed();
        }
        lose(loss, null);
        if (isAlive() && mass() >= t.splitMass() && level().getEntitiesOfClass(VashtaSwarm.class,
                getBoundingBox().inflate(32)).size() < VashtaTuning.get().hive().most() * 2) {
            float half = mass() / 2;
            setMass(half);
            release((ServerLevel) level(), position().add(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5), half,
                    hive);
        }
    }

    private void singed() {
        ((ServerLevel) level()).sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.1, getZ(), 4, reach() / 2, 0.05,
                reach() / 2, 0.01);
        if (tickCount % 20 == 0) {
            playSound(VashtaContent.SCATTER.get(), 0.5F, 1.2F);
        }
    }

    /** Takes mass away; at nothing it dies, credited to {@code by} (may be null). Returns what was taken. */
    public float lose(float amount, DamageSource by) {
        float before = mass();
        if (amount <= 0 || !isAlive()) {
            return 0;
        }
        setMass(before - amount);
        if (by != null && by.getEntity() instanceof ServerPlayer p) {
            HiveMemory.get(p.server).burned(p, Math.min(before, amount));
            setLastHurtByPlayer(p);
        }
        if (before - amount < NOTHING) {
            DamageSource source = by == null ? damageSources().starve() : by;
            setHealth(0);
            die(source);
        }
        return Math.min(before, amount);
    }

    /** Eats what is in reach: meat first, then anything alive that stands in the dark. */
    private void feed(VashtaTuning.Swarm t) {
        float r = reach();
        AABB box = new AABB(getX() - r, getY() - 1.5, getZ() - r, getX() + r, getY() + 1.5, getZ() + r);
        for (ItemEntity item : level().getEntitiesOfClass(ItemEntity.class, box, i -> i.getItem().is(Prey.MEAT))) {
            if (flat(item) <= r * r) {
                Prey.strip(item);
                setMass(mass() + t.meatGain());
                full = t.fullTicks();
                return;
            }
        }
        if (full()) {
            return;
        }
        double gloom = VashtaTuning.get().light().shade() + mass() * t.gloom();
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, box, this::huntable)) {
            if (flat(e) > r * r || Shade.light(level(), e.blockPosition()) > gloom) {
                continue;
            }
            if (e instanceof ServerPlayer p) {
                Shadowed.touch(p, this, t.biteTicks());
            } else {
                float health = e.getMaxHealth();
                e.hurt(Prey.damage(this), t.bite() + t.bitePerMass() * mass());
                if (!e.isAlive()) {
                    setMass(mass() + health * t.feedGain());
                }
            }
        }
    }

    private double flat(Entity e) {
        double dx = e.getX() - getX(), dz = e.getZ() - getZ();
        return dx * dx + dz * dz;
    }

    /** Flesh that the hive hasn't promised to spare. */
    private boolean huntable(LivingEntity e) {
        return e != this && Prey.edible(e)
                && !(e instanceof ServerPlayer p && HiveMemory.get(p.server).spares(hive, p));
    }

    /** Puts out one light near it, nearest first: a lamp goes dark, a torch falls. */
    private void snuff() {
        if (!level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            return;
        }
        int r = Math.min(7, (int) Math.ceil(reach()) + 4);
        BlockPos.findClosestMatch(blockPosition(), r, 4, p -> {
            BlockState s = level().getBlockState(p);
            return s.is(SNUFFABLE) && s.getLightEmission(level(), p) > 0;
        }).ifPresent(p -> {
            BlockState s = level().getBlockState(p);
            ((ServerLevel) level()).sendParticles(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 0.6,
                    p.getZ() + 0.5, 6, 0.1, 0.1, 0.1, 0.01);
            level().playSound(null, p, VashtaContent.SNUFF.get(), SoundSource.HOSTILE, 1, 0.9F);
            if (s.hasProperty(BlockStateProperties.LIT)) {
                level().setBlockAndUpdate(p, s.setValue(BlockStateProperties.LIT, false));
            } else {
                level().destroyBlock(p, true, this);
            }
        });
    }

    // ------------------------------------------------------------------ hurting a shadow

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.is(BURNED_BY);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source)) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return lose(Float.MAX_VALUE, source) > 0;
        }
        singed();
        return lose(amount, source) > 0;
    }

    @Override
    protected void tickDeath() {
        if (!level().isClientSide && ++deathTime >= 10) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    // ------------------------------------------------------------------ having no body

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    protected void pushEntities() {}

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean displayFireAnimation() {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    @Override
    protected SoundEvent getAmbientSound() {
        return VashtaContent.WHISPER.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 140;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return VashtaContent.SCATTER.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return VashtaContent.SCATTER.get();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("mass", mass());
        tag.putLong("hive", hive);
        tag.putInt("full", full);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("mass")) {
            setMass(tag.getFloat("mass"));
        }
        hive = tag.getLong("hive");
        full = tag.getInt("full");
    }

    // ------------------------------------------------------------------ minds

    /** Caught in the light: pours itself into the nearest dark. */
    private final class RetreatGoal extends Goal {
        private BlockPos dark;

        RetreatGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (tickCount % 5 != 0 || Shade.dark(level(), blockPosition())) {
                return false;
            }
            dark = BlockPos.findClosestMatch(blockPosition(), 10, 4, p -> level().getBlockState(p).getCollisionShape(
                    level(), p).isEmpty() && !level().getBlockState(p.below()).getCollisionShape(level(), p.below())
                    .isEmpty() && Shade.dark(level(), p)).map(BlockPos::immutable).orElse(null);
            return dark != null;
        }

        @Override
        public boolean canContinueToUse() {
            return dark != null && !blockPosition().equals(dark) && !Shade.dark(level(), blockPosition());
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            navigation.stop();
        }

        @Override
        public void tick() {
            moveControl.setWantedPosition(dark.getX() + 0.5, dark.getY(), dark.getZ() + 0.5, 1.6);
        }
    }

    /** Senses flesh and creeps as near as the dark goes. */
    private final class HuntGoal extends Goal {
        private LivingEntity prey;

        HuntGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (full() || random.nextInt(reducedTickDelay(20)) != 0) {
                return false;
            }
            double sense = VashtaTuning.get().swarm().sense();
            List<LivingEntity> near = level().getEntitiesOfClass(LivingEntity.class,
                    getBoundingBox().inflate(sense, 6, sense), VashtaSwarm.this::huntable);
            // players smell best: a hive has learned what they do to forests
            prey = level().getNearestEntity(near.stream().filter(e -> e instanceof Player).toList(),
                    net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().ignoreLineOfSight()
                            .ignoreInvisibilityTesting().range(sense), VashtaSwarm.this, getX(), getY(), getZ());
            if (prey == null) {
                prey = near.stream().min(java.util.Comparator.comparingDouble(e -> distanceToSqr(e))).orElse(null);
            }
            return prey != null;
        }

        @Override
        public boolean canContinueToUse() {
            double sense = VashtaTuning.get().swarm().sense() * 1.25;
            return prey != null && !full() && huntable(prey) && distanceToSqr(prey) < sense * sense;
        }

        @Override
        public void start() {
            entityData.set(HUNTING, prey.getId());
        }

        @Override
        public void stop() {
            entityData.set(HUNTING, 0);
            navigation.stop();
            prey = null;
        }

        @Override
        public void tick() {
            if (tickCount % reducedTickDelay(10) == 0 || navigation.isDone()) {
                // stretch the last step: standing right under the prey keeps the whole reach on it
                navigation.moveTo(prey, distanceToSqr(prey) < 25 ? 1.25 : 1);
            }
        }
    }
}
