package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * A mink (canon, a word of Brandon's: one of the few mammals that took hold on Roshar; everything else here is our
 * guess). A small, quick, shy hunter of the little shelled things: it runs down cremlings and lurgs, picks hasper
 * clusters off the rock, and bolts from people. When a highstorm is coming (the same lead as folding leaves) it goes
 * to ground in a crack, out of sight and out of harm's way, and comes out after. Numbers: creature/mink.json.
 */
public class Mink extends Animal {
    private static final CreatureStats STATS = CreatureStats.load("mink");
    private static final EntityDataAccessor<Boolean> DENNED = SynchedEntityData.defineId(Mink.class, EntityDataSerializers.BOOLEAN);

    public Mink(EntityType<? extends Mink> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createMobAttributes().add(Attributes.MAX_HEALTH, STATS.get("max_health"))
                .add(Attributes.MOVEMENT_SPEED, STATS.get("movement_speed"))
                .add(Attributes.ATTACK_DAMAGE, STATS.get("attack_damage"))
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DENNED, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, STATS.get("panic_speed")));
        goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Player.class, (float) STATS.get("flee_distance"), 1.2,
                STATS.get("panic_speed")));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, STATS.get("chase_speed"), false));
        goalSelector.addGoal(4, new EatHaspersGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Cremling.class, 20, true, false, null));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Lurg.class, 40, true, false, null));
    }

    public boolean denned() {
        return entityData.get(DENNED);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 20 == 0 && level() instanceof ServerLevel sl) {
            setDenned(StormFoldingLeavesBlock.shouldFold(sl, blockPosition()));
        }
    }

    /** Into a crack for the storm (out of sight, still, unharmed) or back out. */
    public void setDenned(boolean denned) {
        if (denned == denned()) {
            return;
        }
        entityData.set(DENNED, denned);
        setInvisible(denned);
        if (denned) {
            setTarget(null);
            getNavigation().stop();
            goalSelector.disableControlFlag(Goal.Flag.MOVE);
            goalSelector.disableControlFlag(Goal.Flag.JUMP);
        } else {
            goalSelector.enableControlFlag(Goal.Flag.MOVE);
            goalSelector.enableControlFlag(Goal.Flag.JUMP);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (denned()) {
            setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !denned() && super.hurt(source, amount);
    }

    @Override
    public boolean isPushable() {
        return !denned() && super.isPushable();
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return SAEntities.MINK.get().create(level);
    }

    public static boolean canSpawn(EntityType<Mink> type, LevelAccessor level, MobSpawnType reason, BlockPos pos,
                                   RandomSource random) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }

    /** Goes to a hasper cluster within reach and picks it off the rock. */
    class EatHaspersGoal extends Goal {
        @Nullable
        private BlockPos target;
        private int cooldown;

        EatHaspersGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (cooldown > 0) {
                cooldown--;
                return false;
            }
            cooldown = (int) STATS.get("forage_interval");
            int r = (int) STATS.get("forage_radius");
            BlockPos base = blockPosition();
            for (BlockPos p : BlockPos.betweenClosed(base.offset(-r, -2, -r), base.offset(r, 2, r))) {
                if (level().getBlockState(p).is(SAContent.HASPER_CLUSTER.get())) {
                    target = p.immutable();
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && level().getBlockState(target).is(SAContent.HASPER_CLUSTER.get()) && !getNavigation().isDone();
        }

        @Override
        public void start() {
            getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.1);
        }

        @Override
        public void tick() {
            if (target != null && distanceToSqr(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5) < 2.5) {
                eat(target);
                target = null;
            }
        }

        @Override
        public void stop() {
            if (target != null && distanceToSqr(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5) < 2.5) {
                eat(target);
            }
            target = null;
        }
    }

    /** Picks the haspers at {@code pos} off the rock; whether there were any. */
    public boolean eat(BlockPos pos) {
        if (!level().getBlockState(pos).is(SAContent.HASPER_CLUSTER.get())) {
            return false;
        }
        level().removeBlock(pos, false);
        level().playSound(null, pos, SoundEvents.FOX_EAT, SoundSource.NEUTRAL, 0.6f, 1.4f);
        heal(1);
        return true;
    }
}
