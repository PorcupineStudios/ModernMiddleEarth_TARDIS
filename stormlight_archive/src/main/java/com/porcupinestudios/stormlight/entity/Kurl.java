package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;

/**
 * A kurl (canon, WoR 41: a crustacean about the size of a small axehound, like a cross between a crab and a tortoise;
 * the father watches over the eggs; none live round the Shattered Plains). Ours pull legs, claws and head into the
 * shell when a highstorm is coming (the same lead as folding leaves) or a person comes close, and in the shell take
 * little harm and can't be pushed (our guess at how a shelled creature rides out the storms). Some are fathers: they
 * lay out a clutch ({@code kurl_eggs}) where they spawn, keep near it, and go for anyone who comes close to it
 * instead of hiding. Numbers: {@code creature/kurl.json}.
 */
public class Kurl extends Animal {
    private static final CreatureStats STATS = CreatureStats.load("kurl");
    private static final EntityDataAccessor<Boolean> TUCKED = SynchedEntityData.defineId(Kurl.class, EntityDataSerializers.BOOLEAN);
    @Nullable
    private BlockPos clutch;
    /** Spawned with the world as a father: the clutch is laid on his first tick (world generation can't write blocks then). */
    private boolean clutchPending;
    private int scaredTicks;

    public Kurl(EntityType<? extends Kurl> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.ARMOR, STATS.get("armor"))
                .add(Attributes.ATTACK_DAMAGE, STATS.get("attack_damage"))
                .add(Attributes.FOLLOW_RANGE, 12.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TUCKED, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, STATS.get("charge_speed"), false));
        goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 1.0));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, STATS.get("wander_speed"), 0.01f));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        // fathers go for whoever comes near the clutch (hatchlings and the rest just hide)
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                p -> clutch != null && !isBaby() && p.distanceToSqr(clutch.getX() + 0.5, clutch.getY(), clutch.getZ() + 0.5)
                        <= STATS.get("guard_radius") * STATS.get("guard_radius")));
    }

    public boolean tucked() {
        return entityData.get(TUCKED);
    }

    @Nullable
    public BlockPos clutch() {
        return clutch;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (clutchPending) {
            clutchPending = false;
            layClutch(level());
        }
        if (scaredTicks > 0) {
            scaredTicks--;
        }
        if (tickCount % 10 != 0) {
            return;
        }
        if (clutch != null && !level().getBlockState(clutch).is(SAContent.KURL_EGGS.get())) {
            clutch = null;          // hatched or taken: he goes back to wandering
            clearRestriction();
        }
        setTucked(shouldTuck());
    }

    /** In the shell for a coming storm, a person close by (fathers by their clutch stand their ground), or a fright. */
    public boolean shouldTuck() {
        if (level() instanceof ServerLevel sl && StormFoldingLeavesBlock.shouldFold(sl, blockPosition())) {
            return true;
        }
        if (getTarget() != null) {
            return false;
        }
        if (scaredTicks > 0) {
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
            goalSelector.disableControlFlag(Goal.Flag.JUMP);
            level().playSound(null, blockPosition(), SoundEvents.TURTLE_SHAMBLE, SoundSource.NEUTRAL, 0.7f, 0.7f);
        } else {
            goalSelector.enableControlFlag(Goal.Flag.MOVE);
            goalSelector.enableControlFlag(Goal.Flag.LOOK);
            goalSelector.enableControlFlag(Goal.Flag.JUMP);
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
        } else if (getTarget() == null && clutch == null) {
            scaredTicks = (int) STATS.get("scared_ticks");
        }
        return super.hurt(source, amount);
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (!tucked()) {
            super.knockback(strength, x, z);
        }
    }

    @Override
    public boolean isPushable() {
        return !tucked() && super.isPushable();
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;           // a wild creature: no breeding by hand; kurls come from clutches
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return SAEntities.KURL.get().create(level);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, reason, data);
        if ((reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION)
                && level.getRandom().nextDouble() < STATS.get("father_chance")) {
            if (reason == MobSpawnType.CHUNK_GENERATION) {
                clutchPending = true;
            } else {
                layClutch(level);
            }
        }
        return out;
    }

    /** Lays a clutch on open ground beside him and keeps him near it; whether there was room. */
    public boolean layClutch(LevelAccessor level) {
        BlockPos base = blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-2, -1, -2), base.offset(2, 1, 2))) {
            if (p.equals(base) || !level.getBlockState(p).isAir()
                    || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) {
                continue;
            }
            level.setBlock(p, SAContent.KURL_EGGS.get().defaultBlockState(), 3);
            clutch = p.immutable();
            restrictTo(clutch, (int) STATS.get("guard_radius"));
            return true;
        }
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Tucked", tucked());
        tag.putBoolean("ClutchPending", clutchPending);
        if (clutch != null) {
            tag.put("Clutch", NbtUtils.writeBlockPos(clutch));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(TUCKED, tag.getBoolean("Tucked"));
        clutchPending = tag.getBoolean("ClutchPending");
        clutch = NbtUtils.readBlockPos(tag, "Clutch").orElse(null);
        if (clutch != null) {
            restrictTo(clutch, (int) STATS.get("guard_radius"));
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return clutch == null && super.removeWhenFarAway(distance);
    }

    public static boolean canSpawn(EntityType<Kurl> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /** Hatchlings out of a clutch at {@code pos}. */
    public static void hatch(ServerLevel level, BlockPos pos, int count) {
        for (int i = 0; i < count; i++) {
            Kurl kurl = SAEntities.KURL.get().create(level);
            if (kurl != null) {
                kurl.setAge(-24000);
                kurl.moveTo(pos.getX() + 0.3 + level.random.nextDouble() * 0.4, pos.getY(),
                        pos.getZ() + 0.3 + level.random.nextDouble() * 0.4, level.random.nextFloat() * 360, 0);
                level.addFreshEntity(kurl);
            }
        }
    }

    /** For the egg block: the numbers it hatches by. */
    public static double hatchChance() {
        return STATS.get("hatch_chance");
    }

    public static int hatchCount(RandomSource random) {
        int lo = (int) STATS.get("hatch_min"), hi = (int) STATS.get("hatch_max");
        return lo + random.nextInt(Math.max(1, hi - lo + 1));
    }

    /** Whether he is a father keeping to his clutch. */
    public boolean guarding() {
        return clutch != null && hasRestriction();
    }
}
