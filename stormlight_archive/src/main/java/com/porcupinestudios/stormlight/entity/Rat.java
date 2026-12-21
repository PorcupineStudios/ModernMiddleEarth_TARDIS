package com.porcupinestudios.stormlight.entity;

import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * A rat (canon: rats are among the few Earth-like animals that came to Roshar with people). Where they live and what they
 * do is our guess: they keep to towns, farms and camps, bolt from people, and scavenge: any food left lying on the
 * ground within reach is found and eaten, one bite at a time. Numbers: creature/rat.json.
 */
public class Rat extends Animal {
    private static final CreatureStats STATS = CreatureStats.load("rat");

    public Rat(EntityType<? extends Rat> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, STATS.get("panic_speed")));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Player.class, (float) STATS.get("flee_distance"), 1.2,
                STATS.get("panic_speed")));
        goalSelector.addGoal(3, new ScavengeGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    /** Takes one bite of a loose stack of food; whether it was food. */
    public boolean eat(ItemEntity item) {
        ItemStack stack = item.getItem();
        if (stack.getFoodProperties(this) == null || !item.isAlive()) {
            return false;
        }
        stack.shrink(1);
        if (stack.isEmpty()) {
            item.discard();
        }
        heal(1);
        level().playSound(null, blockPosition(), SoundEvents.FOX_EAT, SoundSource.NEUTRAL, 0.5f, 1.8f);
        return true;
    }

    /** Runs to food left on the ground and eats it. */
    class ScavengeGoal extends Goal {
        @Nullable
        private ItemEntity target;
        private int cooldown;

        ScavengeGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (cooldown > 0) {
                cooldown--;
                return false;
            }
            cooldown = (int) STATS.get("scavenge_interval");
            double r = STATS.get("scavenge_radius");
            target = level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(r, 3, r),
                    i -> i.getItem().getFoodProperties(Rat.this) != null).stream()
                    .min((a, b) -> Double.compare(a.distanceToSqr(Rat.this), b.distanceToSqr(Rat.this))).orElse(null);
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && target.isAlive() && !getNavigation().isDone();
        }

        @Override
        public void start() {
            getNavigation().moveTo(target, 1.2);
        }

        @Override
        public void tick() {
            if (target != null && distanceToSqr(target) < 1.5) {
                eat(target);
                target = null;
            }
        }

        @Override
        public void stop() {
            target = null;
        }
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SILVERFISH_AMBIENT;
    }

    @Override
    public float getVoicePitch() {
        return 1.6f;
    }

    @Override
    protected SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return SoundEvents.SILVERFISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SILVERFISH_DEATH;
    }

    public static boolean canSpawn(EntityType<Rat> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }
}
