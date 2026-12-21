package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * A whitespine (canon, TWoK 31 and 41, WoR 55: a reptilian creature as big as a horse with carapace across its back and
 * stark white spines along it; a square face with sharpened mandibles and two pairs of tusks pointing down from the
 * upper jaw; two powerful hind legs and four smaller forelimbs; tiny recessed eyes and big nostrils, so it hunts by
 * smell; dens of them attack travellers; lighteyes hunt them for sport and prize the tusks). Ours hunt by scent
 * (players, minks and kurls in reach, seen or not, {@code scent_range}), call the rest of the den in when one is hit,
 * and hunker down still while a highstorm is near (our guess). Drops: tusks (loot table). Numbers:
 * creature/whitespine.json.
 */
public class Whitespine extends PathfinderMob {
    private static final CreatureStats STATS = CreatureStats.load("whitespine");

    public Whitespine(EntityType<? extends Whitespine> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.ARMOR, STATS.get("armor"))
                .add(Attributes.ATTACK_DAMAGE, STATS.get("attack_damage"))
                .add(Attributes.ATTACK_KNOCKBACK, 0.8)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.FOLLOW_RANGE, STATS.get("scent_range"))
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, STATS.get("charge_speed"), true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, STATS.get("wander_speed")));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers(Whitespine.class));
        // by smell: no need to see the prey (mustSee false), only to be in reach of it
        targetSelector.addGoal(2, new Scent<>(this, Player.class, 10, false, false,
                p -> !hunkered() && p.distanceToSqr(this) <= STATS.get("player_range") * STATS.get("player_range")));
        targetSelector.addGoal(3, new Scent<>(this, Mink.class, 20, false, false, m -> !hunkered()));
        targetSelector.addGoal(3, new Scent<>(this, Kurl.class, 20, false, false,
                k -> !hunkered() && !((Kurl) k).tucked()));
    }

    /** Targets by smell: in range is enough, no line of sight needed. */
    static class Scent<T extends net.minecraft.world.entity.LivingEntity> extends NearestAttackableTargetGoal<T> {
        Scent(Whitespine mob, Class<T> type, int interval, boolean mustSee, boolean mustReach,
              java.util.function.Predicate<net.minecraft.world.entity.LivingEntity> test) {
            super(mob, type, interval, mustSee, mustReach, test);
            targetConditions.ignoreLineOfSight();
        }
    }

    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> HUNKERED =
            net.minecraft.network.syncher.SynchedEntityData.defineId(Whitespine.class,
                    net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(HUNKERED, false);
    }

    public boolean hunkered() {
        return entityData.get(HUNKERED);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 20 == 0 && level() instanceof ServerLevel sl) {
            setHunkered(StormFoldingLeavesBlock.shouldFold(sl, blockPosition()));
        }
    }

    /** Down low and still for the storm, or up again. */
    public void setHunkered(boolean h) {
        if (h == hunkered()) {
            return;
        }
        entityData.set(HUNKERED, h);
        if (h) {
            setTarget(null);
            getNavigation().stop();
            goalSelector.disableControlFlag(Goal.Flag.MOVE);
        } else {
            goalSelector.enableControlFlag(Goal.Flag.MOVE);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.RAVAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.RAVAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RAVAGER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 1.3f + (random.nextFloat() - 0.5f) * 0.2f;
    }

    public static boolean canSpawn(EntityType<Whitespine> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }
}
