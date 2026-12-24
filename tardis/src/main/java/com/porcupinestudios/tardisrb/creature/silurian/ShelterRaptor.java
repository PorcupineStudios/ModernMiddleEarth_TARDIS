package com.porcupinestudios.tardisrb.creature.silurian;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PlayerRideableJumping;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * The Silurians' guard animal: a raptor as tall as a person, warm-weather fast and cold-weather slow like its keepers.
 * It guards the shelter it hatched in; one hatched by a player is theirs, fights for them and carries them, leaping.
 */
public final class ShelterRaptor extends TamableAnimal implements BodyHeat.ColdBlooded, PlayerRideableJumping {
    public static final TagKey<Item> FOOD = TagKey.create(Registries.ITEM,
            com.porcupinestudios.tardisrb.TardisRB.id("raptor_food"));
    private static final EntityDataAccessor<Boolean> TORPID = SynchedEntityData.defineId(ShelterRaptor.class, EntityDataSerializers.BOOLEAN);

    private final BodyHeat heat = new BodyHeat();
    private BlockPos home;
    private float leap;
    /** Client: 0..1 of the way folded up by the cold. */
    public float fold;
    public float foldO;

    public ShelterRaptor(EntityType<? extends ShelterRaptor> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.ATTACK_DAMAGE, 6).add(Attributes.FOLLOW_RANGE, 24).add(Attributes.ARMOR, 3)
                .add(Attributes.STEP_HEIGHT, 1.1).add(Attributes.JUMP_STRENGTH, 0.8).add(Attributes.SAFE_FALL_DISTANCE, 8);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TORPID, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(2, new LeapAtTargetGoal(this, 0.45F));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.2, true));
        goalSelector.addGoal(4, new FollowOwnerGoal(this, 1.1, 8, 3));
        goalSelector.addGoal(5, new BreedGoal(this, 1));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
        targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
        targetSelector.addGoal(3, new HurtByTargetGoal(this, Silurian.class, ShelterRaptor.class).setAlertOthers());
        targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                t -> !isTame() && !isBaby() && Shelters.enemy(this, core().orElse(null), t)));
    }

    @Override
    public boolean wantsToAttack(LivingEntity target, LivingEntity owner) {
        return !(target instanceof BodyHeat.ColdBlooded)
                && !(target instanceof net.minecraft.world.entity.OwnableEntity o && owner.getUUID().equals(o.getOwnerUUID()));
    }

    // ---- heat

    @Override
    public BodyHeat heat() {
        return heat;
    }

    public boolean torpid() {
        return entityData.get(TORPID);
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || torpid();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            foldO = fold;
            fold += ((torpid() ? 1 : isInSittingPose() ? 0.7F : 0) - fold) * 0.15F;
            return;
        }
        if ((tickCount + getId()) % 20 == 0) {
            heat.second(this);
        }
        if (heat.torpid() != torpid()) {
            entityData.set(TORPID, heat.torpid());
            if (heat.torpid()) {
                setTarget(null);
                ejectPassengers();
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getDirectEntity() instanceof Snowball && !level().isClientSide) {
            heat.add(-SilurianData.settings().heat().snowball());
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && amount > 0 && !isTame() && source.getEntity() instanceof ServerPlayer p) {
            Shelters.grudge(p);
        }
        return hurt;
    }

    // ---- home, owner, riding

    public void setHome(BlockPos core) {
        home = core;
        setPersistenceRequired();
    }

    private Optional<ShelterCoreEntity> core() {
        return home != null && level().isLoaded(home) && level().getBlockEntity(home) instanceof ShelterCoreEntity c
                ? Optional.of(c) : Optional.empty();
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isTame() && isFood(stack) && getHealth() < getMaxHealth()) {
            if (!level().isClientSide) {
                heal(6);
                usePlayerItem(player, hand, stack);
                playSound(SoundEvents.GENERIC_EAT, 1, 0.8F);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        InteractionResult fed = super.mobInteract(player, hand);
        if (fed.consumesAction() || !isOwnedBy(player) || torpid()) {
            return fed;
        }
        if (player.isSecondaryUseActive()) {
            if (!level().isClientSide) {
                setOrderedToSit(!isOrderedToSit());
                getNavigation().stop();
                setTarget(null);
            }
        } else if (!isBaby() && !isVehicle()) {
            if (!level().isClientSide) {
                setOrderedToSit(false);
                setInSittingPose(false);
                player.startRiding(this);
            }
        } else {
            return fed;
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p && isOwnedBy(p) && !torpid() ? p : super.getControllingPassenger();
    }

    @Override
    protected void tickRidden(Player rider, Vec3 input) {
        super.tickRidden(rider, input);
        Vec2 look = new Vec2(rider.getXRot() * 0.5F, rider.getYRot());
        setRot(look.y, look.x);
        yRotO = yBodyRot = yHeadRot = getYRot();
        if (isControlledByLocalInstance() && leap > 0 && onGround()) {
            Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(leap * 0.9);
            setDeltaMovement(getDeltaMovement().add(ahead.x, getAttributeValue(Attributes.JUMP_STRENGTH) * leap, ahead.z));
            hasImpulse = true;
            leap = 0;
        }
    }

    @Override
    protected Vec3 getRiddenInput(Player rider, Vec3 input) {
        return new Vec3(rider.xxa * 0.5, 0, rider.zza < 0 ? rider.zza * 0.3 : rider.zza);
    }

    @Override
    protected float getRiddenSpeed(Player rider) {
        return (float) getAttributeValue(Attributes.MOVEMENT_SPEED) * (rider.isSprinting() ? 1 : 0.75F);
    }

    @Override
    public void onPlayerJump(int power) {
        leap = onGround() ? Math.min(1, 0.4F + power / 90F * 0.6F) : 0;
    }

    @Override
    public boolean canJump() {
        return !torpid();
    }

    @Override
    public void handleStartJump(int power) {
        playSound(SoundEvents.RAVAGER_STEP, 0.6F, 1.4F);
    }

    @Override
    public void handleStopJump() {
    }

    // ---- young

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(FOOD);
    }

    /** They lay: an egg on the ground, which only hatches kept warm. */
    @Override
    public void spawnChildFromBreeding(ServerLevel level, net.minecraft.world.entity.animal.Animal mate) {
        finalizeSpawnChildFromBreeding(level, mate, null);
        spawnAtLocation(Silurians.RAPTOR_EGG.get());
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob mate) {
        return Silurians.RAPTOR.get().create(level);
    }

    // ---- sounds, saving

    @Override
    protected SoundEvent getAmbientSound() {
        return torpid() ? null : SoundEvents.STRIDER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.STRIDER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.STRIDER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 0.6F;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        heat.save(tag);
        if (home != null) {
            tag.put("Home", NbtUtils.writeBlockPos(home));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        heat.load(tag);
        entityData.set(TORPID, heat.torpid());
        home = NbtUtils.readBlockPos(tag, "Home").orElse(null);
    }
}
