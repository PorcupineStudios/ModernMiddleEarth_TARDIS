package com.porcupinestudios.tardisrb.creature.rutan;

import com.porcupinestudios.tardisrb.creature.sontaran.Honour;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A Rutan in its own shape: a glowing green jelly with trailing feelers, at home in the cold. It climbs walls, stings
 * what it touches and lets go of a charge that leaps between bodies ({@link Discharge}). Heat undoes it; lightning
 * feeds it. It is at war with the Sontarans, whoever else is about.
 */
public final class Rutan extends Monster {
    private static final EntityDataAccessor<Boolean> CLIMBING = SynchedEntityData.defineId(Rutan.class,
            EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CHARGING = SynchedEntityData.defineId(Rutan.class,
            EntityDataSerializers.BOOLEAN);
    /** The last discharge's path: x, y, z after x, y, z. */
    private static final EntityDataAccessor<CompoundTag> ARC = SynchedEntityData.defineId(Rutan.class,
            EntityDataSerializers.COMPOUND_TAG);
    private static final int ARC_TICKS = 9;

    /** How brightly it glows with charge, 0 to 1, eased (client). */
    private float glow;
    private float glowBefore;
    private List<Vec3> arc = List.of();
    private int arcTicks;

    public Rutan(EntityType<? extends Rutan> type, Level level) {
        super(type, level);
        xpReward = 12;
    }

    static AttributeSupplier.Builder attributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new DischargeGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, false));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Sontaran.class, true));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WallClimberNavigation(this, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CLIMBING, false);
        builder.define(CHARGING, false);
        builder.define(ARC, new CompoundTag());
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide) { // the data files' numbers, also after they changed
            RutanSettings rules = RutanSettings.get();
            boolean whole = getHealth() >= getMaxHealth();
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(rules.health());
            getAttribute(Attributes.ARMOR).setBaseValue(rules.armour());
            getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(rules.touch());
            setHealth(whole ? getMaxHealth() : getHealth());
        }
    }

    // ---------------------------------------------------------------- moving

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            entityData.set(CLIMBING, horizontalCollision);
            return;
        }
        glowBefore = glow;
        glow = Mth.clamp(glow + (isCharging() ? 0.06f : -0.12f), 0, 1);
        arcTicks = Math.max(0, arcTicks - 1);
        if (random.nextInt(isCharging() ? 2 : 14) == 0) {
            level().addParticle(ParticleTypes.ELECTRIC_SPARK, getRandomX(0.8), getRandomY(), getRandomZ(0.8), 0, 0.03, 0);
        }
    }

    @Override
    public boolean onClimbable() {
        return entityData.get(CLIMBING);
    }

    @Override
    public boolean causeFallDamage(float distance, float by, DamageSource source) {
        return false; // it splashes
    }

    @Override
    public boolean canFreeze() {
        return false;
    }

    @Override
    public void makeStuckInBlock(BlockState state, Vec3 by) {}

    // ---------------------------------------------------------------- fighting

    @Override
    public boolean canAttack(net.minecraft.world.entity.LivingEntity target) {
        return !(target instanceof Rutan) && super.canAttack(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FREEZING) || source.is(Rutans.SHOCK)) {
            return false;
        }
        return super.hurt(source, !level().isClientSide && source.is(DamageTypeTags.IS_FIRE)
                ? amount * RutanSettings.get().fire() : amount);
    }

    /** Lightning is food. */
    @Override
    public void thunderHit(ServerLevel level, LightningBolt bolt) {
        heal(getMaxHealth());
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.ITEM_SLIME, getX(), getY() + 0.5, getZ(), 50, 0.4, 0.4, 0.4, 0.1);
            if (source.getEntity() instanceof Player p) {
                Honour.add(p, RutanSettings.get().honour());
            }
        }
        super.die(source);
    }

    boolean isCharging() {
        return entityData.get(CHARGING);
    }

    void setCharging(boolean charging) {
        entityData.set(CHARGING, charging);
        if (charging) {
            playSound(SoundEvents.BEACON_POWER_SELECT, 0.8f, 1.7f);
        }
    }

    /** Shows a discharge along these points. */
    void arc(List<Vec3> path) {
        ListTag points = new ListTag();
        for (Vec3 p : path) {
            points.add(DoubleTag.valueOf(p.x));
            points.add(DoubleTag.valueOf(p.y));
            points.add(DoubleTag.valueOf(p.z));
        }
        CompoundTag tag = new CompoundTag();
        tag.put("points", points);
        tag.putLong("at", level().getGameTime()); // the same path twice is still news
        entityData.set(ARC, tag);
        playSound(Sontarans.BATON_HIT.get(), 1.6f, 0.6f + random.nextFloat() * 0.2f);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ARC.equals(key) && level().isClientSide) {
            CompoundTag tag = entityData.get(ARC);
            ListTag points = tag.getList("points", Tag.TAG_DOUBLE);
            if (Math.abs(level().getGameTime() - tag.getLong("at")) > ARC_TICKS * 4) {
                return; // an old one, seen on coming into view
            }
            List<Vec3> out = new ArrayList<>();
            for (int i = 0; i + 2 < points.size(); i += 3) {
                out.add(new Vec3(points.getDouble(i), points.getDouble(i + 1), points.getDouble(i + 2)));
            }
            arc = out;
            arcTicks = ARC_TICKS;
        }
    }

    // ---------------------------------------------------------------- for its renderer

    public float glow(float partial) {
        return Mth.lerp(partial, glowBefore, glow);
    }

    /** The path of a discharge still in the air, or nothing. */
    public List<Vec3> arc() {
        return arcTicks > 0 ? arc : List.of();
    }

    public float arcStrength(float partial) {
        return Mth.clamp((arcTicks - partial) / ARC_TICKS, 0, 1);
    }

    @Override
    public float getLightLevelDependentMagicValue() {
        return 1; // it is its own light
    }

    // ---------------------------------------------------------------- sounds

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.CONDUIT_AMBIENT_SHORT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SLIME_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SLIME_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.SLIME_SQUISH_SMALL, 0.3f, 0.7f);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return other instanceof Rutan || super.isAlliedTo(other);
    }
}
