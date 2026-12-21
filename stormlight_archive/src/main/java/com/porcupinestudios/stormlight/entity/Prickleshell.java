package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * A prickleshell (canon, Coppermind: an animal of Jah Keved, seen in a picture of a Veden garden, shaped like a turtle
 * with six legs and a spiked shell). Ours: a slow grazer that pulls in under its spines when a person comes close or
 * a highstorm is due, and whoever strikes it with a bare hand or blade at arm's length is pricked by the spines.
 * Numbers: {@code creature/prickleshell.json}.
 */
public class Prickleshell extends Animal {
    private static final CreatureStats STATS = CreatureStats.load("prickleshell");
    private static final EntityDataAccessor<Boolean> TUCKED = SynchedEntityData.defineId(Prickleshell.class, EntityDataSerializers.BOOLEAN);

    public Prickleshell(EntityType<? extends Prickleshell> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.ARMOR, STATS.get("armor"));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TUCKED, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0, 0.01f));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 5.0f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    public boolean tucked() {
        return entityData.get(TUCKED);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if ((tickCount + getId()) % 10 == 0) {
            setTucked(shouldTuck());
        }
    }

    /** Under its spines for a coming storm or a person close by. */
    public boolean shouldTuck() {
        if (level() instanceof ServerLevel sl && StormFoldingLeavesBlock.shouldFold(sl, blockPosition())) {
            return true;
        }
        Player p = level().getNearestPlayer(this, STATS.get("tuck_distance"));
        return p != null && !p.isSpectator() && !p.isCreative();
    }

    public void setTucked(boolean tucked) {
        if (tucked == tucked()) {
            return;
        }
        entityData.set(TUCKED, tucked);
        if (tucked) {
            getNavigation().stop();
            goalSelector.disableControlFlag(Goal.Flag.MOVE);
            goalSelector.disableControlFlag(Goal.Flag.LOOK);
            level().playSound(null, blockPosition(), SoundEvents.TURTLE_SHAMBLE, SoundSource.NEUTRAL, 0.5f, 1.3f);
        } else {
            goalSelector.enableControlFlag(Goal.Flag.MOVE);
            goalSelector.enableControlFlag(Goal.Flag.LOOK);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (tucked()) {
            setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (tucked()) {
            amount *= (float) (1 - STATS.get("shell_damage_reduction"));
        }
        boolean hurt = super.hurt(source, amount);
        // the spines prick whoever struck it up close (not arrows or other things from afar)
        Entity by = source.getDirectEntity();
        if (hurt && by instanceof LivingEntity attacker && by == source.getEntity()
                && attacker.distanceToSqr(this) <= STATS.get("prick_reach") * STATS.get("prick_reach")) {
            attacker.hurt(damageSources().thorns(this), (float) STATS.get("spine_damage"));
        }
        if (!tucked()) {
            setTucked(true);
        }
        return hurt;
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (!tucked()) {
            super.knockback(strength, x, z);
        }
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return SAEntities.PRICKLESHELL.get().create(level);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Tucked", tucked());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(TUCKED, tag.getBoolean("Tucked"));
    }

    public static boolean canSpawn(EntityType<Prickleshell> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }
}
