package com.porcupinestudios.tardisrb.creature.sontaran;

import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.ai.BatonGoal;
import com.porcupinestudios.tardisrb.creature.sontaran.ai.BlasterGoal;
import com.porcupinestudios.tardisrb.creature.sontaran.ai.FormationGoal;
import com.porcupinestudios.tardisrb.creature.sontaran.ai.GrenadeGoal;
import com.porcupinestudios.tardisrb.creature.sontaran.ai.HeavyBodyControl;
import com.porcupinestudios.tardisrb.creature.sontaran.ai.OwnerGoal;
import com.porcupinestudios.tardisrb.creature.sontaran.ai.TendGoal;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.BatonItem;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.Suit;
import com.porcupinestudios.tardisrb.creature.sontaran.war.Campaign;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A Sontaran of any {@link Rank}. Hostile unless it has an owner (one grown in a player's clone vat). It thinks through
 * its {@link Squad}; its goals only carry out the order.
 */
public class Sontaran extends PathfinderMob implements Enemy {

    /** A held pose, played by the model. */
    public enum Gesture { NONE, SALUTE, CHANT, YIELD, TEND, THROW }

    private static final EntityDataAccessor<String> RANK = SynchedEntityData.defineId(Sontaran.class,
            EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> LOOK = SynchedEntityData.defineId(Sontaran.class,
            EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Byte> DUTY = SynchedEntityData.defineId(Sontaran.class,
            EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> TURN_RATE = SynchedEntityData.defineId(Sontaran.class,
            EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> HELMET = SynchedEntityData.defineId(Sontaran.class,
            EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> STUNNED = SynchedEntityData.defineId(Sontaran.class,
            EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> AIMING = SynchedEntityData.defineId(Sontaran.class,
            EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> GESTURE = SynchedEntityData.defineId(Sontaran.class,
            EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Sontaran.class,
            EntityDataSerializers.OPTIONAL_UUID);

    /** Eased pose weights, for the model; client only. */
    public final Poses poses = new Poses();

    private ResourceLocation rankId = SontaranData.TROOPER;
    private UUID squadId = getUUID();
    @Nullable
    private Squad squad;
    private int stunTicks;
    private int ventGuard;
    private int gestureTicks;
    /** Ticks since the last fight, and into this one. */
    private int calmTicks = 1000;
    private int fightTicks;
    /** Ticks until a wound is forgotten, and until a helmet that was knocked off goes back on. */
    private int hurtTicks;
    private int bareTicks;
    /** Its owner's word on the helmet: off for good. */
    private boolean bareheaded;
    private int grenades;
    private boolean staying;
    private boolean general;

    public Sontaran(EntityType<? extends Sontaran> type, Level level) {
        super(type, level);
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
        }
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.DANGER_FIRE, 8);
    }

    public static AttributeSupplier.Builder attributes() {
        // placeholders: a rank's file sets the real ones (setRank)
        return createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.ARMOR).add(Attributes.ATTACK_DAMAGE)
                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new TendGoal(this));
        goalSelector.addGoal(2, new GrenadeGoal(this));
        goalSelector.addGoal(3, new BatonGoal(this));
        goalSelector.addGoal(4, new BlasterGoal(this));
        goalSelector.addGoal(5, new OwnerGoal(this));
        goalSelector.addGoal(5, new FormationGoal(this));
        goalSelector.addGoal(6, new OpenDoorGoal(this, true));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return leads() && !staying && ownerId() == null && order() == Order.PATROL && super.canUse();
            }
        });
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                this::isNaturalFoe));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RANK, SontaranData.TROOPER.toString());
        builder.define(LOOK, "trooper");
        builder.define(DUTY, (byte) 0);
        builder.define(TURN_RATE, 5f);
        builder.define(HELMET, false);
        builder.define(STUNNED, false);
        builder.define(AIMING, false);
        builder.define(GESTURE, (byte) 0);
        builder.define(OWNER, Optional.empty());
    }

    // ---------------------------------------------------------------- rank

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type,
            @Nullable SpawnGroupData data) {
        SpawnGroupData out = super.finalizeSpawn(level, difficulty, type, data);
        setRank(type == MobSpawnType.SPAWN_EGG || type == MobSpawnType.COMMAND || type == MobSpawnType.NATURAL
                ? SontaranData.randomRank(random).orElse(rankId) : rankId);
        return out;
    }

    /** Makes it this rank: its numbers, kit and look, at full health. */
    public void setRank(ResourceLocation id) {
        Rank rank = SontaranData.rank(id).orElse(null);
        if (rank == null) {
            TardisRB.LOG.warn("No Sontaran rank {}", id);
            return;
        }
        rankId = id;
        dress(rank);
        grenades = rank.grenades();
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(rank.weapon()));
        setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(rank.offhand()));
        setDropChance(EquipmentSlot.MAINHAND, 0.06f);
        setDropChance(EquipmentSlot.OFFHAND, 0.06f);
        setHealth(getMaxHealth());
    }

    /** The parts of a rank that are worked out from its file and not saved. */
    private void dress(Rank rank) {
        Rank.Body b = rank.body();
        base(Attributes.MAX_HEALTH, b.health());
        base(Attributes.ARMOR, b.armour());
        base(Attributes.MOVEMENT_SPEED, b.speed());
        base(Attributes.ATTACK_DAMAGE, b.attack());
        base(Attributes.FOLLOW_RANGE, b.followRange());
        base(Attributes.SCALE, b.scale());
        xpReward = rank.xp();
        entityData.set(RANK, rankId.toString());
        entityData.set(LOOK, rank.look());
        entityData.set(DUTY, (byte) rank.duty().ordinal());
        entityData.set(TURN_RATE, b.turnRate());
    }

    private void base(net.minecraft.core.Holder<Attribute> attribute, double value) {
        var a = getAttribute(attribute);
        if (a != null) {
            a.setBaseValue(value);
        }
    }

    public Optional<Rank> rank() {
        return SontaranData.rank(rankId);
    }

    public ResourceLocation rankId() {
        return rankId;
    }

    public int authority() {
        return rank().map(Rank::authority).orElse(0);
    }

    public Rank.Duty duty() {
        return Rank.Duty.values()[entityData.get(DUTY)];
    }

    /** The texture's name. */
    public String look() {
        return entityData.get(LOOK);
    }

    public float turnRate() {
        return entityData.get(TURN_RATE);
    }

    @Override
    protected Component getTypeName() {
        ResourceLocation id = ResourceLocation.parse(entityData.get(RANK));
        return Component.translatable(id.getNamespace() + ".sontaran.rank." + id.getPath(),
                SontaranNames.of(getUUID()));
    }

    // ---------------------------------------------------------------- squad and side

    public UUID squadId() {
        return squadId;
    }

    /** Joins a squad (any id: the first to use one makes it). */
    public void setSquad(UUID id) {
        squadId = id;
        squad = null;
    }

    /** Its squad; null only on the client and before its first tick. */
    @Nullable
    public Squad squad() {
        return squad;
    }

    public Order order() {
        return squad == null ? Order.PATROL : squad.order();
    }

    public boolean leads() {
        return squad == null || squad.leader() == this;
    }

    @Nullable
    public UUID ownerId() {
        return entityData.get(OWNER).orElse(null);
    }

    /** Makes it loyal to a player: it joins that player's own squad and never despawns. */
    public void setOwner(@Nullable UUID owner) {
        entityData.set(OWNER, Optional.ofNullable(owner));
        setSquad(owner == null ? getUUID() : owner);
        if (owner != null) {
            setTarget(null);
            setPersistenceRequired();
        }
    }

    @Nullable
    public Player owner() {
        UUID id = ownerId();
        return id == null ? null : level().getPlayerByUUID(id);
    }

    /** Whether it was told to hold its ground rather than follow its owner. */
    public boolean staying() {
        return staying;
    }

    public void setStaying(boolean stay) {
        staying = stay;
        getNavigation().stop();
    }

    /** Marks it as the one the whole campaign hangs on. */
    public void setGeneral(boolean general) {
        this.general = general;
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        UUID owner = ownerId();
        if (other instanceof Sontaran s) {
            return java.util.Objects.equals(owner, s.ownerId());
        }
        return owner != null && (other.getUUID().equals(owner)
                || other instanceof net.minecraft.world.entity.OwnableEntity pet && owner.equals(pet.getOwnerUUID()))
                || super.isAlliedTo(other);
    }

    /** Whom it attacks unprovoked. */
    private boolean isNaturalFoe(LivingEntity e) {
        if (squad != null && (squad.duel() != null || squad.order() == Order.WITHDRAW)) {
            return false;
        }
        if (ownerId() != null) {
            return e instanceof Enemy && !(e instanceof net.minecraft.world.entity.monster.Creeper);
        }
        if (e instanceof Player p) {
            if (Suit.passes(p, this) && (squad == null || !squad.holdsGrudge(p))) {
                return false; // one of us, from here
            }
            return !Honour.respected(p) || squad != null && squad.holdsGrudge(p);
        }
        return e.getType().is(Sontarans.FOES) || !MobVariants.get(e).isNone()
                || e instanceof Sontaran s && s.ownerId() != null;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !isAlliedTo(target) && super.canAttack(target);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        super.setTarget(target);
        if (target != null && squad != null && getTarget() == target) {
            squad.report(this, target, false);
            if (ownerId() == null && target instanceof Player && Suit.whole(target)) {
                Barks.say(this, "imposter");
            }
        }
    }

    // ---------------------------------------------------------------- ticking

    @Override
    protected BodyRotationControl createBodyControl() {
        return new HeavyBodyControl(this);
    }

    @Override
    public int getMaxHeadYRot() {
        return 60;
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (level() instanceof ServerLevel level) {
            if (squad == null) {
                squad = Squads.join(level, this);
            }
            serverStep(level);
        } else {
            poses.tick(this);
            if (isStunned() && random.nextInt(4) == 0) {
                var back = net.minecraft.world.phys.Vec3.directionFromRotation(0, yBodyRot).scale(-0.35);
                level().addParticle(ParticleTypes.ELECTRIC_SPARK, getX() + back.x, getY() + getBbHeight() * 0.7,
                        getZ() + back.z, back.x * 0.3, 0.05, back.z * 0.3);
            }
        }
    }

    private void serverStep(ServerLevel level) {
        ventGuard = Math.max(0, ventGuard - 1);
        if (stunTicks > 0 && --stunTicks == 0) {
            entityData.set(STUNNED, false);
        }
        if (gestureTicks > 0 && --gestureTicks == 0) {
            entityData.set(GESTURE, (byte) 0);
        }
        boolean fighting = getTarget() != null || order().fights();
        calmTicks = fighting ? 0 : calmTicks + 1;
        fightTicks = fighting ? fightTicks + 1 : 0;
        boolean duelling = squad != null && squad.duel() != null && squad.duel().champion() == this;
        entityData.set(HELMET, !duelling && order() != Order.WITHDRAW && wantsHelmet());
        var rules = SontaranData.settings().squad();
        if (calmTicks > rules.restTicks() && tickCount % 20 == 0 && getHealth() < getMaxHealth()) {
            heal(rules.restHeal());
        }
        if (ownerId() != null && getTarget() == null && tickCount % 10 == 0) {
            followOwnersFight();
        }
        if (squad != null && !fighting && tickCount % 40 == 0 && ownerId() == null) {
            Player near = level.getNearestPlayer(this, 7);
            if (near != null && Honour.respected(near) && !squad.holdsGrudge(near) && gesture() == Gesture.NONE
                    && getSensing().hasLineOfSight(near)) {
                getLookControl().setLookAt(near);
                gesture(Gesture.SALUTE, 50);
                if (leads() && random.nextInt(4) == 0) {
                    Barks.say(this, "respect", near.getDisplayName());
                }
            }
        }
    }

    /** Whether the helmet should be on: a while into a fight, or, for officers and the proud, only once hurt. */
    private boolean wantsHelmet() {
        var rules = SontaranData.settings().helmet();
        hurtTicks = Math.max(0, hurtTicks - 1);
        bareTicks = Math.max(0, bareTicks - 1);
        if (bareheaded || bareTicks > 0) {
            return false;
        }
        boolean proud = rank().map(r -> r.helmet() == Rank.Helmet.HURT).orElse(false)
                || Math.floorMod(getUUID().getLeastSignificantBits(), 1000) < rules.bare() * 1000;
        if (proud) {
            return hurtTicks > 0;
        }
        return hurtTicks > 0 || (fightTicks > 0 ? hasHelmet() || fightTicks > rules.after()
                : hasHelmet() && calmTicks < rules.off());
    }

    /** A loyal soldier fights whom its owner fights. */
    private void followOwnersFight() {
        Player owner = owner();
        if (owner == null || squad == null) {
            return;
        }
        LivingEntity foe = owner.getLastHurtByMob();
        if (foe == null || owner.tickCount - owner.getLastHurtByMobTimestamp() > 100) {
            foe = owner.getLastHurtMob();
            if (foe == null || owner.tickCount - owner.getLastHurtMobTimestamp() > 100) {
                return;
            }
        }
        if (foe.isAlive() && canAttack(foe) && distanceTo(foe) < getAttributeValue(Attributes.FOLLOW_RANGE)) {
            setTarget(foe);
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && getMainHandItem().getItem() instanceof BatonItem && target instanceof LivingEntity l) {
            BatonItem.numb(l);
        }
        return hit;
    }

    @Override
    public boolean isImmobile() {
        return super.isImmobile() || isStunned();
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return ownerId() == null;
    }

    // ---------------------------------------------------------------- the vent

    public boolean isStunned() {
        return entityData.get(STUNNED);
    }

    public void stun(int ticks) {
        stunTicks = ticks;
        entityData.set(STUNNED, ticks > 0);
        if (ticks > 0) {
            getNavigation().stop();
            setAiming(false);
            setDeltaMovement(getDeltaMovement().multiply(0.3, 1, 0.3));
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source) || !isAlive()) {
            return super.hurt(source, amount);
        }
        if (source.getEntity() instanceof LivingEntity ally && ally != this && isAlliedTo(ally)
                && !(ally instanceof Player)) {
            return false; // squads don't shoot themselves
        }
        SontaranSettings rules = SontaranData.settings();
        boolean helpless = isStunned();
        boolean struck = ProbicVent.struck(this, source, rules.vent());
        boolean aimed = source.getDirectEntity() != null;
        LivingEntity by = source.getEntity() instanceof LivingEntity l && l != this ? l : null;
        float dealt = struck || helpless ? amount * rules.vent().damage() : aimed ? amount * rules.vent().front() : amount;
        Duel duel = squad == null ? null : squad.duel();
        if (duel != null && by != null && duel.champion() == this
                && duel.struck(by, struck, getHealth() - dealt)) {
            setHealth(Math.max(1, Math.min(getHealth(), getMaxHealth() * rules.duel().yield())));
            return false;
        }
        boolean hurt = super.hurt(source, dealt);
        if (!hurt) {
            return false;
        }
        if (aimed) {
            hurtTicks = rules.helmet().off();
        }
        if (struck) {
            bareTicks = rules.helmet().knocked();
        }
        if (struck && ventGuard == 0 && isAlive()) {
            ventGuard = rules.vent().stunTicks() + rules.vent().guardTicks();
            stun(rules.vent().stunTicks());
        }
        if (struck) {
            playSound(Sontarans.VENT.get(), 1.4f, 0.9f + random.nextFloat() * 0.2f);
            ((ServerLevel) level()).sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + getBbHeight() * 0.75,
                    getZ(), 14, 0.2, 0.15, 0.2, 0.25);
        }
        if (by instanceof Player p && ownerId() == null) {
            if (struck) {
                Honour.add(p, rules.honour().ventBlow());
            } else if (helpless && !isAlive()) {
                Honour.add(p, rules.honour().helpless());
            }
        }
        if (by != null && squad != null && canAttack(by)) {
            squad.report(this, by, true);
            if (isAlive() && getTarget() == null && squad.duel() == null) {
                setTarget(by);
            }
        }
        return true;
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            if (source.getEntity() instanceof Player p && ownerId() == null && !isStunned()) {
                rank().ifPresent(r -> Honour.add(p, r.honour()));
            }
            if (general) {
                Campaign.of((ServerLevel) level()).generalFallen((ServerLevel) level(), position());
            }
            if (squad != null) {
                squad.fallen(this);
            }
        }
        super.die(source);
    }

    // ---------------------------------------------------------------- poses

    public Gesture gesture() {
        return Gesture.values()[entityData.get(GESTURE)];
    }

    public void gesture(Gesture gesture, int ticks) {
        entityData.set(GESTURE, (byte) gesture.ordinal());
        gestureTicks = ticks;
    }

    public boolean hasHelmet() {
        return entityData.get(HELMET);
    }

    public boolean isAiming() {
        return entityData.get(AIMING);
    }

    public void setAiming(boolean aiming) {
        entityData.set(AIMING, aiming);
    }

    public int grenades() {
        return grenades;
    }

    public void useGrenade() {
        grenades--;
    }

    // ---------------------------------------------------------------- duels

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        boolean challenge = player.isSecondaryUseActive() && ownerId() == null
                && (held.getItem() instanceof BatonItem || held.is(net.minecraft.tags.ItemTags.SWORDS));
        if (!challenge && held.isEmpty() && hand == InteractionHand.MAIN_HAND && player.isSecondaryUseActive()
                && player.getUUID().equals(ownerId())) {
            if (!level().isClientSide) {
                bareheaded = !bareheaded;
                player.displayClientMessage(Component.translatable("tardis_rb.sontaran.helmet."
                        + (bareheaded ? "off" : "auto"), getDisplayName()), true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!challenge) {
            return super.mobInteract(player, hand);
        }
        if (level().isClientSide) {
            return InteractionResult.CONSUME;
        }
        if (squad == null || authority() < SontaranData.settings().duel().authority() || !leads()) {
            Barks.say(this, "duel_not_me");
        } else if (isStunned() || !squad.accept(player, this)) {
            Barks.say(this, "duel_not_now");
        }
        return InteractionResult.CONSUME;
    }

    /** Duels are fought hand to hand. */
    void takeUpBaton() {
        if (!(getMainHandItem().getItem() instanceof BatonItem)) {
            setItemSlot(EquipmentSlot.OFFHAND, getMainHandItem());
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Sontarans.BATON.get()));
        }
        setAiming(false);
    }

    /** What a beaten champion leaves its victor. */
    void surrenderKit() {
        spawnAtLocation(new ItemStack(Sontarans.BATON.get()));
        spawnAtLocation(new ItemStack(Sontarans.BLASTER.get()));
        spawnAtLocation(new ItemStack(Sontarans.CELL.get(), 4));
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
    }

    /** Teleported back to the fleet: gone, with nothing left behind. */
    public void beamAway() {
        if (level() instanceof ServerLevel level) {
            beam(level, position());
            if (general) { // beaten in a duel: that ends the war too
                Campaign.of(level).generalFallen(level, position());
            }
        }
        discard();
    }

    /** The light and sound of a Sontaran teleport at a place. */
    public static void beam(ServerLevel level, net.minecraft.world.phys.Vec3 at) {
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.9, at.z, 40, 0.3, 0.7, 0.3, 0.02);
        level.playSound(null, BlockPos.containing(at), Sontarans.BEAM.get(), net.minecraft.sounds.SoundSource.HOSTILE,
                1.5f, 1f);
    }

    // ---------------------------------------------------------------- saving, sounds

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("rank", rankId.toString());
        tag.putUUID("squad", squadId);
        tag.putInt("grenades", grenades);
        tag.putInt("stun", stunTicks);
        tag.putBoolean("staying", staying);
        tag.putBoolean("bareheaded", bareheaded);
        tag.putBoolean("general", general);
        if (ownerId() != null) {
            tag.putUUID("owner", ownerId());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        float health = tag.contains("Health") ? tag.getFloat("Health") : -1;
        super.readAdditionalSaveData(tag);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("rank"));
        if (id != null && SontaranData.rank(id).isPresent()) {
            rankId = id;
            if (tag.contains("squad")) {
                rank().ifPresent(this::dress);
            } else {
                setRank(id); // /summon with only a rank: a fresh soldier
            }
        }
        if (health > 0 && tag.contains("squad")) {
            setHealth(health);
        }
        if (tag.hasUUID("owner")) {
            setOwner(tag.getUUID("owner"));
        }
        if (tag.hasUUID("squad")) {
            setSquad(tag.getUUID("squad"));
            grenades = tag.getInt("grenades");
            stun(tag.getInt("stun"));
            staying = tag.getBoolean("staying");
        bareheaded = tag.getBoolean("bareheaded");
            general = tag.getBoolean("general");
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isStunned() ? null : Sontarans.GRUNT.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Sontarans.HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Sontarans.DEATH.get();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.IRON_GOLEM_STEP, 0.35f, 1.25f);
    }
}
