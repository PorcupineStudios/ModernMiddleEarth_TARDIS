package com.porcupinestudios.tardisrb.creature.zygon;

import java.util.Comparator;
import java.util.EnumSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Skarasen: the Zygons' armoured beast, the size of a house, living in deep water. Left alone it is calm, and can
 * be milked. It goes after two things: whoever hurts it, and whoever carries the trilanic signal, out of the water and
 * overland if it has to; when it is done it goes back to the water. Projectiles bounce off it.
 */
public class Skarasen extends PathfinderMob {
    /** Counts bites, so clients can play each one. */
    private static final EntityDataAccessor<Integer> BITES =
            SynchedEntityData.defineId(Skarasen.class, EntityDataSerializers.INT);
    private static final int BITE_TICKS = 14;

    private long calmUntil;
    private long milkedUntil;

    /** Client: the bite being played, and how the neck trails behind the body's turns. */
    private int seenBites;
    private int biteTick = BITE_TICKS;
    private float bend;
    private float bendO;

    public Skarasen(EntityType<? extends Skarasen> type, Level level) {
        super(type, level);
        xpReward = 60;
        moveControl = new SmoothSwimmingMoveControl(this, 60, 6, 0.09f, 0.6f, false);
        setPathfindingMalus(PathType.WATER, 0);
        setPathfindingMalus(PathType.WATER_BORDER, 0);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 260).add(Attributes.ARMOR, 16)
                .add(Attributes.ARMOR_TOUGHNESS, 6).add(Attributes.ATTACK_DAMAGE, 14)
                .add(Attributes.ATTACK_KNOCKBACK, 1.6).add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.MOVEMENT_SPEED, 0.42).add(Attributes.FOLLOW_RANGE, 96).add(Attributes.STEP_HEIGHT, 2.1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(BITES, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(2, new BackToWater());
        goalSelector.addGoal(3, new RandomSwimmingGoal(this, 0.45, 60));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 20));
        targetSelector.addGoal(1, new FollowSignal());
        targetSelector.addGoal(2, new HurtByTargetGoal(this, Zygon.class) {
            @Override
            public boolean canUse() {
                return !isCalmed() && super.canUse();
            }
        });
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new AmphibiousPathNavigation(this, level);
    }

    // ---- the signal, and calming it

    /** Hunts the nearest carrier of the signal, whoever put it there; the commanders' own people excepted. */
    private final class FollowSignal extends TargetGoal {
        @Nullable
        private LivingEntity carrier;

        FollowSignal() {
            super(Skarasen.this, false);
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            if (isCalmed() || (tickCount + getId()) % 20 != 0) {
                return false;
            }
            double r = ZygonRules.get().skarasen().signalRadius();
            carrier = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(r, r / 2, r),
                    e -> e != Skarasen.this && e.isAlive() && e.hasEffect(Zygons.SIGNALLED)
                            && Skarasen.this.canAttack(e)
                            && !(e instanceof Player p && (p.isCreative() || p.isSpectator())))
                    .stream().min(Comparator.comparingDouble(Skarasen.this::distanceToSqr)).orElse(null);
            return carrier != null && carrier != getTarget();
        }

        @Override
        public void start() {
            setTarget(carrier);
            playSound(Zygons.SKARASEN_ROAR.get(), 5, 1);
            super.start();
        }

        @Override
        public boolean canContinueToUse() {
            return !isCalmed() && carrier != null && carrier.isAlive() && carrier.hasEffect(Zygons.SIGNALLED)
                    && getTarget() == carrier;
        }
    }

    boolean isCalmed() {
        return level().getGameTime() < calmUntil;
    }

    /** It swallows the activator: forgets everybody for a while. */
    void calm() {
        calmUntil = level().getGameTime() + ZygonRules.get().skarasen().calmTicks();
        setTarget(null);
        setLastHurtByMob(null);
        playSound(SoundEvents.GENERIC_EAT, 2, 0.5f);
    }

    /** With nobody to hunt, back to the nearest water. */
    private final class BackToWater extends Goal {
        @Nullable
        private BlockPos water;

        BackToWater() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (isInWater() || getTarget() != null || (tickCount + getId()) % 40 != 0) {
                return false;
            }
            water = BlockPos.findClosestMatch(blockPosition(), 32, 12,
                    p -> level().getFluidState(p).is(FluidTags.WATER)
                            && level().getFluidState(p.below(2)).is(FluidTags.WATER)).orElse(null);
            return water != null;
        }

        @Override
        public void start() {
            getNavigation().moveTo(water.getX(), water.getY(), water.getZ(), 0.8);
        }

        @Override
        public boolean canContinueToUse() {
            return !isInWater() && getTarget() == null && !getNavigation().isDone();
        }
    }

    // ---- being what it is

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_PROJECTILE)) {
            playSound(SoundEvents.SHIELD_BLOCK, 1.5f, 0.6f);
            amount *= ZygonRules.get().skarasen().projectileShare();
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        entityData.set(BITES, entityData.get(BITES) + 1);
        playSound(Zygons.SKARASEN_ROAR.get(), 2, 1.3f);
        return super.doHurtTarget(target);
    }

    /** The neck reaches far past the body. */
    @Override
    protected AABB getAttackBoundingBox() {
        return super.getAttackBoundingBox().inflate(2.6, 1.5, 2.6);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!held.is(Items.GLASS_BOTTLE) || getTarget() != null) {
            return super.mobInteract(player, hand);
        }
        if (!level().isClientSide) {
            if (level().getGameTime() < milkedUntil) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("zygon.skarasen.dry"), true);
                return InteractionResult.CONSUME;
            }
            milkedUntil = level().getGameTime() + ZygonRules.get().skarasen().milkCooldown();
            player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, new ItemStack(Zygons.MILK.get())));
            playSound(SoundEvents.COW_MILK, 1, 0.5f);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void travel(Vec3 input) {
        if (isControlledByLocalInstance() && isInWater()) {
            moveRelative(getSpeed(), input);
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.9));
            if (horizontalCollision && getTarget() != null) { // it hauls itself up a bank
                setDeltaMovement(getDeltaMovement().with(net.minecraft.core.Direction.Axis.Y, 0.35));
            }
        } else {
            super.travel(input);
        }
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public int getMaxHeadXRot() {
        return 40;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    // ---- client animation

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            bendO = bend;
            bend += (Mth.wrapDegrees(yBodyRotO - yBodyRot) * 4 - bend) * 0.15f;
            if (seenBites != entityData.get(BITES)) {
                seenBites = entityData.get(BITES);
                biteTick = 0;
            } else if (biteTick < BITE_TICKS) {
                biteTick++;
            }
        }
    }

    /** How much the neck and tail trail behind a turn, in degrees. */
    public float bend(float partial) {
        return Mth.clamp(Mth.lerp(partial, bendO, bend), -45, 45);
    }

    /** The bite, 0 at rest up to 1 at full stretch. */
    public float bite(float partial) {
        return biteTick >= BITE_TICKS ? 0 : Mth.sin((biteTick + partial) / BITE_TICKS * Mth.PI);
    }

    // ---- saving and sounds

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("CalmUntil", calmUntil);
        tag.putLong("MilkedUntil", milkedUntil);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        calmUntil = tag.getLong("CalmUntil");
        milkedUntil = tag.getLong("MilkedUntil");
    }

    @Override
    protected float getSoundVolume() {
        return 3;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 400;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return Zygons.SKARASEN_AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Zygons.SKARASEN_HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Zygons.SKARASEN_ROAR.get();
    }
}
