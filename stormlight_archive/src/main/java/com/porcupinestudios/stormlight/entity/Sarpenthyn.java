package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.SmoothSwimmingLookControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * A small sarpenthyn (canon, WoR 55: a family of sea and river creatures, commoner in the west where the storms are
 * weaker, small ones in Jah Keved; one kind is a lump of flesh with two bulging eyes and four long tentacles, and it
 * is warm-blooded). How it lives is our guess: it creeps along river and pond beds, snatches small fish with its
 * tentacles, and when a highstorm is coming (the same lead as folding leaves) grips the bed with all four and holds
 * there through the flood, not to be moved or much hurt. Numbers: creature/sarpenthyn.json.
 */
public class Sarpenthyn extends WaterAnimal {
    private static final CreatureStats STATS = CreatureStats.load("sarpenthyn");
    private static final EntityDataAccessor<Boolean> ANCHORED = SynchedEntityData.defineId(Sarpenthyn.class, EntityDataSerializers.BOOLEAN);

    public Sarpenthyn(EntityType<? extends Sarpenthyn> type, Level level) {
        super(type, level);
        moveControl = new SmoothSwimmingMoveControl(this, 85, 10, 0.1f, 0.5f, false);
        lookControl = new SmoothSwimmingLookControl(this, 10);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.ATTACK_DAMAGE, STATS.get("attack_damage"))
                .add(Attributes.FOLLOW_RANGE, STATS.get("hunt_range"));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ANCHORED, false);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, STATS.get("strike_speed"), true));
        goalSelector.addGoal(4, new RandomSwimmingGoal(this, 1.0, 40));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, AbstractFish.class, 20, true, false,
                f -> !anchored()));
    }

    public boolean anchored() {
        return entityData.get(ANCHORED);
    }

    /** Grips the bed for a storm (still, unmoved, hard to hurt) or lets go. */
    public void setAnchored(boolean a) {
        if (a == anchored()) {
            return;
        }
        entityData.set(ANCHORED, a);
        if (a) {
            setTarget(null);
            getNavigation().stop();
            goalSelector.disableControlFlag(Goal.Flag.MOVE);
        } else {
            goalSelector.enableControlFlag(Goal.Flag.MOVE);
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if ((tickCount >> 1) % 10 == 0 && level() instanceof ServerLevel sl) {
            setAnchored(StormFoldingLeavesBlock.shouldFold(sl, blockPosition()));
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (anchored()) {
            // down to the bed and held there
            setDeltaMovement(0, Math.min(-0.05, getDeltaMovement().y), 0);
        }
    }

    @Override
    public void travel(net.minecraft.world.phys.Vec3 input) {
        if (isControlledByLocalInstance() && isInWater()) {
            moveRelative(getSpeed(), input);
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.9));
        } else {
            super.travel(input);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return super.hurt(source, anchored() ? amount * (float) STATS.get("anchored_damage") : amount);
    }

    @Override
    public boolean isPushable() {
        return !anchored() && super.isPushable();
    }

    @Override
    public boolean isPushedByFluid() {
        return !anchored();
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (!anchored()) {
            super.knockback(strength, x, z);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Anchored", anchored());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setAnchored(tag.getBoolean("Anchored"));
    }

    public static boolean canSpawn(EntityType<Sarpenthyn> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getFluidState(pos).is(FluidTags.WATER) && level.getFluidState(pos.above()).is(FluidTags.WATER);
    }
}
