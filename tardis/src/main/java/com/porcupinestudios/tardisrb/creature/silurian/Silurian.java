package com.porcupinestudios.tardisrb.creature.silurian;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * A Silurian. What it is comes from its {@link Caste} (data); how fast and strong it is right now from its
 * {@link BodyHeat}; who it fights from the shelter it belongs to ({@link Shelters#enemy}).
 */
public final class Silurian extends PathfinderMob implements BodyHeat.ColdBlooded {
    /** What its body is doing, for the model. */
    public enum Act { NONE, TONGUE, AIM, EYE }

    private static final EntityDataAccessor<String> CASTE = SynchedEntityData.defineId(Silurian.class, EntityDataSerializers.STRING);
    /** What the client draws of its caste: 1 the third eye, 2 armour rather than a robe. */
    private static final EntityDataAccessor<Byte> LOOK = SynchedEntityData.defineId(Silurian.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> MASKED = SynchedEntityData.defineId(Silurian.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> TORPID = SynchedEntityData.defineId(Silurian.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> ACT = SynchedEntityData.defineId(Silurian.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Optional<UUID>> SWORN = SynchedEntityData.defineId(Silurian.class, EntityDataSerializers.OPTIONAL_UUID);

    private final BodyHeat heat = new BodyHeat();
    private BlockPos home;
    private UUID captor;
    private boolean ransomed;
    /** Client: when the current act began, and 0..1 of the way folded up by the cold. */
    public int actStart;
    public float fold;
    public float foldO;

    public Silurian(EntityType<? extends Silurian> type, Level level) {
        super(type, level);
        xpReward = 8;
        setPersistenceRequired();
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.FOLLOW_RANGE, 28).add(Attributes.ARMOR, 0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CASTE, Silurians.WARRIOR.toString());
        builder.define(LOOK, (byte) 2);
        builder.define(MASKED, false);
        builder.define(TORPID, false);
        builder.define(ACT, (byte) 0);
        builder.define(SWORN, Optional.empty());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new SilurianGoals.Fight(this));
        goalSelector.addGoal(1, new SilurianGoals.Gaze(this));
        goalSelector.addGoal(2, new SilurianGoals.Revive(this));
        goalSelector.addGoal(3, new SilurianGoals.SeekWarmth(this));
        goalSelector.addGoal(4, new SilurianGoals.FollowSworn(this));
        goalSelector.addGoal(5, new SilurianGoals.ReturnToPod(this));
        goalSelector.addGoal(6, new OpenDoorGoal(this, true));
        goalSelector.addGoal(7, new SilurianGoals.StayNearHome(this));
        goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new SilurianGoals.DefendSworn(this));
        targetSelector.addGoal(2, new HurtByTargetGoal(this, Silurian.class, ShelterRaptor.class) {
            @Override
            public boolean canUse() {
                return caste().fights() && super.canUse();
            }
        }.setAlertOthers());
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, this::enemy) {
            @Override
            public boolean canUse() {
                return caste().fights() && super.canUse();
            }
        });
    }

    private boolean enemy(LivingEntity target) {
        return sworn().isEmpty() && Shelters.enemy(this, core().orElse(null), target);
    }

    // ---- caste

    public ResourceLocation casteId() {
        ResourceLocation id = ResourceLocation.tryParse(entityData.get(CASTE));
        return id == null ? Silurians.WARRIOR : id;
    }

    /** The caste's data; on the client the defaults unless it runs the server too (the renderer goes by the id). */
    public Caste caste() {
        return SilurianData.caste(casteId());
    }

    public void setCaste(ResourceLocation id) {
        entityData.set(CASTE, id.toString());
        Caste c = SilurianData.caste(id);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(c.health());
        getAttribute(Attributes.ARMOR).setBaseValue(c.armour());
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(c.damage());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(c.speed());
        setHealth(getMaxHealth());
        entityData.set(MASKED, c.masked());
        entityData.set(LOOK, (byte) ((c.eye() ? 1 : 0) | (c.fights() ? 2 : 0)));
        setItemSlot(EquipmentSlot.MAINHAND, c.ray() ? new ItemStack(Silurians.HEAT_RAY.get()) : ItemStack.EMPTY);
        setDropChance(EquipmentSlot.MAINHAND, 0.05F);
    }

    public boolean thirdEye() {
        return (entityData.get(LOOK) & 1) != 0;
    }

    public boolean armoured() {
        return (entityData.get(LOOK) & 2) != 0;
    }

    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty, net.minecraft.world.entity.MobSpawnType reason,
            net.minecraft.world.entity.SpawnGroupData data) {
        setCaste(casteId());
        // an egg used in a shelter makes one of its people
        Shelters.near(level(), blockPosition(), 40).ifPresent(c -> setHome(c.getBlockPos()));
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected Component getTypeName() {
        ResourceLocation id = casteId();
        return Component.translatable("entity." + id.getNamespace() + ".silurian." + id.getPath());
    }

    // ---- state

    @Override
    public BodyHeat heat() {
        return heat;
    }

    public boolean torpid() {
        return entityData.get(TORPID);
    }

    public boolean masked() {
        return entityData.get(MASKED);
    }

    public Act act() {
        return Act.values()[entityData.get(ACT)];
    }

    void setAct(Act act) {
        entityData.set(ACT, (byte) act.ordinal());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACT.equals(key)) {
            actStart = tickCount;
        }
    }

    public BlockPos homePos() {
        return home;
    }

    public void setHome(BlockPos core) {
        home = core;
    }

    /** Its shelter, if that is loaded and still stands. */
    Optional<ShelterCoreEntity> core() {
        return home != null && level().isLoaded(home) && level().getBlockEntity(home) instanceof ShelterCoreEntity c
                ? Optional.of(c) : Optional.empty();
    }

    public Optional<UUID> sworn() {
        return entityData.get(SWORN);
    }

    void swear(Player player) {
        entityData.set(SWORN, Optional.of(player.getUUID()));
        setTarget(null);
    }

    Optional<UUID> captor() {
        return Optional.ofNullable(captor);
    }

    /** Whether it is somebody's prisoner whose return is still worth something. */
    boolean ransom() {
        return captor != null && !ransomed && isAlive();
    }

    void broughtHome(BlockPos core) {
        ransomed = true;
        captor = null;
        home = core;
        dropLeash(true, true);
        heat.set(SilurianData.settings().heat().full());
    }

    // ---- each tick

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            foldO = fold;
            fold += ((torpid() ? 1 : 0) - fold) * 0.12F;
            return;
        }
        if ((tickCount + getId()) % 20 == 0) {
            heat.second(this);
        }
        if (heat.torpid() != torpid()) {
            entityData.set(TORPID, heat.torpid());
            if (heat.torpid()) {
                setAct(Act.NONE);
                setTarget(null);
                getNavigation().stop();
                playSound(SoundEvents.TURTLE_AMBIENT_LAND, 1, 0.5F);
            } else if (isLeashed()) {
                // it wakes warm, and nobody ties up an awake warrior
                dropLeash(true, true);
            }
        }
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || torpid();
    }

    @Override
    public boolean canBeLeashed() {
        return torpid();
    }

    @Override
    public void setLeashedTo(Entity holder, boolean broadcast) {
        super.setLeashedTo(holder, broadcast);
        if (holder instanceof ServerPlayer p && torpid()) {
            captor = p.getUUID();
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public int getMaxHeadXRot() {
        return torpid() ? 0 : super.getMaxHeadXRot();
    }

    // ---- being hurt

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getDirectEntity() instanceof Snowball && !level().isClientSide) {
            heat.add(-SilurianData.settings().heat().snowball());
        }
        if (source.is(DamageTypeTags.IS_FREEZING)) {
            heat.add(-4);
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && amount > 0 && !level().isClientSide) {
            if (source.getEntity() instanceof ServerPlayer p) {
                Shelters.grudge(p);
                if (!p.isCreative()) {
                    core().ifPresent(c -> c.change(p, isAlive() ? SilurianData.settings().trust().hit()
                            : SilurianData.settings().trust().kill()));
                }
            }
            if (masked() && isAlive() && getHealth() < getMaxHealth() / 2) {
                breakMask();
            }
        }
        return hurt;
    }

    /** The mask comes off, worn, and the face under it shows. */
    private void breakMask() {
        entityData.set(MASKED, false);
        ItemStack mask = new ItemStack(Silurians.MASK.get());
        mask.setDamageValue(mask.getMaxDamage() / 4 + random.nextInt(Math.max(1, mask.getMaxDamage() / 2)));
        spawnAtLocation(mask, 1.6F);
        playSound(SoundEvents.SHIELD_BREAK, 0.8F, 1.3F);
    }

    @Override
    public void setTarget(LivingEntity target) {
        super.setTarget(target != null && (torpid() || target instanceof BodyHeat.ColdBlooded
                || sworn().filter(target.getUUID()::equals).isPresent()) ? null : target);
    }

    // ---- talking

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || torpid()) {
            return super.mobInteract(player, hand);
        }
        if (!(player instanceof ServerPlayer p)) {
            return InteractionResult.SUCCESS;
        }
        if (caste().speaks()) {
            SilurianTalk.open(p, this);
            return InteractionResult.CONSUME;
        }
        if (caste().fights() && getTarget() != p) {
            SilurianTalk.askToSwear(p, this);
            return InteractionResult.CONSUME;
        }
        return super.mobInteract(player, hand);
    }

    // ---- sounds, loot, saving

    @Override
    protected SoundEvent getAmbientSound() {
        return torpid() ? null : SoundEvents.TURTLE_AMBIENT_LAND;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.RAVAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.TURTLE_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 0.8F;
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return caste().loot().map(l -> ResourceKey.create(Registries.LOOT_TABLE, l)).orElseGet(super::getDefaultLootTable);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("dataVersion", 1);
        tag.putString("Caste", entityData.get(CASTE));
        tag.putBoolean("Masked", masked());
        heat.save(tag);
        if (home != null) {
            tag.put("Home", NbtUtils.writeBlockPos(home));
        }
        sworn().ifPresent(s -> tag.putUUID("Sworn", s));
        if (captor != null) {
            tag.putUUID("Captor", captor);
        }
        tag.putBoolean("Ransomed", ransomed);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Caste")) {
            float health = tag.contains("Health") ? tag.getFloat("Health") : Float.MAX_VALUE;
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("Caste"));
            if (id != null) {
                setCaste(id);
                setHealth(health);
            }
        }
        if (tag.contains("Masked")) {
            entityData.set(MASKED, tag.getBoolean("Masked"));
        }
        heat.load(tag);
        entityData.set(TORPID, heat.torpid());
        home = NbtUtils.readBlockPos(tag, "Home").orElse(null);
        entityData.set(SWORN, tag.hasUUID("Sworn") ? Optional.of(tag.getUUID("Sworn")) : Optional.empty());
        captor = tag.hasUUID("Captor") ? tag.getUUID("Captor") : null;
        ransomed = tag.getBoolean("Ransomed");
    }

    /** The place its heat ray leaves from. */
    net.minecraft.world.phys.Vec3 muzzle() {
        float yaw = yBodyRot * net.minecraft.util.Mth.DEG_TO_RAD;
        return position().add(-Math.cos(yaw) * 0.35 - Math.sin(yaw) * 0.7, getEyeHeight() - 0.35,
                -Math.sin(yaw) * 0.35 + Math.cos(yaw) * 0.7);
    }

    ServerLevel server() {
        return (ServerLevel) level();
    }
}
