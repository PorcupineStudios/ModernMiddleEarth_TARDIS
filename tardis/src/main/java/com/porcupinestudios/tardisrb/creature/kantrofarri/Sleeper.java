package com.porcupinestudios.tardisrb.creature.kantrofarri;

import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Dreams;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A host with a crab on its face. Three kinds:
 * <ul>
 * <li>{@link Role#HOST}: a creature that was caught. The creature itself is kept whole inside and given back if the
 * crab is killed; when the crab has finished, both are gone and new crabs are left.</li>
 * <li>{@link Role#BODY}: a player's own body while they dream. What happens to it happens to them.</li>
 * <li>{@link Role#DOUBLE}: in a dream, the dreamer's own double, come to stop them waking.</li>
 * </ul>
 * It lies still until someone thinks of it; then hosts and doubles get up and walk.
 */
public class Sleeper extends PathfinderMob {
    public enum Role { HOST, BODY, DOUBLE }

    private static final EntityDataAccessor<Byte> ROLE = SynchedEntityData.defineId(Sleeper.class,
            EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> UP = SynchedEntityData.defineId(Sleeper.class,
            EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CRAB = SynchedEntityData.defineId(Sleeper.class,
            EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(Sleeper.class,
            EntityDataSerializers.OPTIONAL_UUID);
    /** What the creature inside looks like (its save, less what clients don't need). */
    private static final EntityDataAccessor<CompoundTag> LOOK = SynchedEntityData.defineId(Sleeper.class,
            EntityDataSerializers.COMPOUND_TAG);

    private static final EntityDimensions LYING = EntityDimensions.scalable(1.1F, 0.4F).withEyeHeight(0.2F);

    private CompoundTag host = new CompoundTag();
    private float crabHealth = -1;
    private int fed;
    private int shakenAt = -1000;
    private int restingFor;

    public Sleeper(EntityType<? extends Sleeper> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.21)
                .add(Attributes.ATTACK_DAMAGE, 2).add(Attributes.FOLLOW_RANGE, 32);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROLE, (byte) 0);
        builder.define(UP, false);
        builder.define(CRAB, true);
        builder.define(OWNER, Optional.empty());
        builder.define(LOOK, new CompoundTag());
    }

    // ---------------------------------------------------------------- making one

    /** A creature falls asleep: it goes inside a sleeper standing where it stood. */
    @Nullable
    public static Sleeper take(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level)) {
            return null;
        }
        Sleeper s = Kantrofarri.SLEEPER.get().create(level);
        CompoundTag tag = new CompoundTag();
        mob.stopRiding();
        mob.ejectPassengers();
        if (s == null || !mob.saveAsPassenger(tag)) {
            return null;
        }
        s.host = tag;
        CompoundTag look = tag.copy();
        for (String heavy : new String[] {"Brain", "Offers", "Inventory", "Gossips", "attributes", "UUID", "Passengers",
                "neoforge:attachments", "NeoForgeData"}) {
            look.remove(heavy);
        }
        s.entityData.set(LOOK, look);
        s.moveTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), 0);
        s.yBodyRot = s.yHeadRot = mob.getYRot();
        s.setCustomName(mob.getCustomName());
        s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(mob.getMaxHealth());
        s.setHealth(mob.getHealth());
        level.addFreshEntity(s);
        mob.discard();
        return s;
    }

    /** A player's body, left lying where they fell asleep. {@code crab} is false for one who went in by themselves. */
    @Nullable
    public static Sleeper body(ServerPlayer p, boolean crab) {
        Sleeper s = person(p.serverLevel(), p.getUUID(), p.getName(), Role.BODY, p.position(), p.getYRot());
        if (s != null) {
            s.entityData.set(CRAB, crab);
            s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(p.getMaxHealth());
            s.setHealth(p.getHealth());
            p.serverLevel().addFreshEntity(s);
        }
        return s;
    }

    /** A dreamer's double. */
    @Nullable
    public static Sleeper twin(ServerPlayer p, Vec3 at) {
        Sleeper s = person(p.serverLevel(), p.getUUID(), p.getName(), Role.DOUBLE, at, p.getYRot() + 180);
        if (s != null) {
            p.serverLevel().addFreshEntity(s);
            s.up(true);
        }
        return s;
    }

    @Nullable
    private static Sleeper person(ServerLevel level, UUID owner, Component name, Role role, Vec3 at, float yaw) {
        Sleeper s = Kantrofarri.SLEEPER.get().create(level);
        if (s != null) {
            s.entityData.set(OWNER, Optional.of(owner));
            s.entityData.set(ROLE, (byte) role.ordinal());
            s.setCustomName(name);
            s.moveTo(at.x, at.y, at.z, yaw, 0);
            s.yBodyRot = s.yHeadRot = yaw;
        }
        return s;
    }

    // ---------------------------------------------------------------- what it is

    public Role role() {
        return Role.values()[entityData.get(ROLE)];
    }

    public boolean up() {
        return entityData.get(UP);
    }

    private void up(boolean up) {
        if (up != up()) {
            entityData.set(UP, up);
            refreshDimensions();
        }
    }

    public boolean hasCrab() {
        return entityData.get(CRAB);
    }

    public Optional<UUID> owner() {
        return entityData.get(OWNER);
    }

    /** What the creature inside looks like, empty for a person. */
    public CompoundTag look() {
        return entityData.get(LOOK);
    }

    private Optional<EntityType<?>> hostType() {
        return EntityType.by(look());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (UP.equals(key) || LOOK.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        if (!up()) {
            return LYING;
        }
        return hostType().map(EntityType::getDimensions).orElseGet(() -> getType().getDimensions());
    }

    // ---------------------------------------------------------------- living and walking

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (crabHealth < 0) {
            crabHealth = KantrofarriTuning.get().feeding().crabHealth();
        }
        switch (role()) {
            case BODY -> {
                if (tickCount % 40 == 0 && !Dreams.get(getServer()).bodyWanted(this)) {
                    discard();
                }
                return;
            }
            case HOST -> {
                if (++fed >= KantrofarriTuning.get().feeding().mobTicks()) {
                    finish();
                    return;
                }
            }
            case DOUBLE -> { }
        }
        walk();
    }

    /** Up when a mind near it holds a crab, after that mind; back down when it is left alone. */
    private void walk() {
        KantrofarriTuning.Mind mind = KantrofarriTuning.get().mind();
        boolean twin = role() == Role.DOUBLE;
        ServerPlayer after = null;
        double most = twin ? -1 : up() ? mind.lose() : mind.notice();
        for (Player p : level().players()) {
            if (p instanceof ServerPlayer sp && Thoughts.open(sp) && distanceToSqr(p) < mind.range() * mind.range()
                    && Thoughts.of(sp) > most) {
                after = sp;
                most = Thoughts.of(sp);
            }
        }
        if (restingFor > 0) {
            restingFor--;
            after = null;
        }
        setTarget(after);
        if (after == null) {
            getNavigation().stop();
            if (up() && random.nextInt(60) == 0 || restingFor > 0) {
                up(false);
            }
            return;
        }
        up(true);
        getLookControl().setLookAt(after, 30, 30);
        if (tickCount % 10 == 0) {
            getNavigation().moveTo(after, 1);
        }
        if (tickCount % 20 == 0 && isWithinMeleeAttackRange(after)) {
            swing(InteractionHand.MAIN_HAND);
            if (doHurtTarget(after) && twin) {
                Dreams.get(getServer()).touched(after);
            }
        }
    }

    /** Told to go back to bed ({@code FatherChristmas}). */
    public void backToBed(int ticks) {
        restingFor = ticks;
        up(false);
    }

    /** The crab is full: the host is gone, and there are more crabs. */
    private void finish() {
        ServerLevel level = (ServerLevel) level();
        KantrofarriTuning.Feeding f = KantrofarriTuning.get().feeding();
        int near = level.getEntitiesOfClass(DreamCrab.class, getBoundingBox().inflate(32)).size();
        for (int i = 0; i < f.buds() && near + i < f.crowd(); i++) {
            DreamCrab c = Kantrofarri.CRAB.get().create(level);
            if (c != null) {
                c.moveTo(getX(), getY() + 0.1, getZ(), random.nextFloat() * 360, 0);
                c.hang();
                level.addFreshEntity(c);
            }
        }
        DreamCrab.crumble(level, position().add(0, 0.3, 0));
        discard();
    }

    // ---------------------------------------------------------------- hurting and helping

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) {
            return super.hurt(source, amount);
        }
        boolean meant = source.getDirectEntity() != null && !source.is(DamageTypeTags.IS_EXPLOSION);
        if (hasCrab() && meant && role() != Role.DOUBLE && aimedAtFace(source)) {
            return cut(source, amount);
        }
        return super.hurt(source, amount);
    }

    /** Where its face is: at one end lying down, on top standing. */
    public Vec3 face() {
        return up() ? getEyePosition() : position().add(Vec3.directionFromRotation(0, getYRot()).scale(-0.7))
                .add(0, 0.3, 0);
    }

    /** Whether a blow was aimed at the crab rather than the host: a look or a flight passing by the face. */
    private boolean aimedAtFace(DamageSource source) {
        Entity by = source.getDirectEntity();
        Vec3 from = by instanceof LivingEntity l ? l.getEyePosition() : by.position();
        Vec3 dir = by instanceof LivingEntity ? by.getViewVector(1) : by.getDeltaMovement().normalize();
        Vec3 to = face().subtract(from);
        double along = to.dot(dir);
        return to.subtract(dir.scale(along)).lengthSqr() < 0.5 * 0.5;
    }

    /** A blow at the crab. Some of it goes through to the host. */
    private boolean cut(DamageSource source, float amount) {
        if (invulnerableTime > 10) {
            return false;
        }
        KantrofarriTuning.Feeding f = KantrofarriTuning.get().feeding();
        crabHealth = (crabHealth < 0 ? f.crabHealth() : crabHealth) - amount;
        playSound(SoundEvents.SPIDER_HURT, 1, 1.5F);
        boolean hurt = super.hurt(source, amount * f.shared());
        if (crabHealth <= 0 && isAlive()) {
            free();
        }
        return hurt;
    }

    /** The crab is dead: whoever is under it wakes. */
    public void free() {
        ServerLevel level = (ServerLevel) level();
        DreamCrab.crumble(level, face());
        spawnAtLocation(Kantrofarri.ASH.get());
        entityData.set(CRAB, false);
        if (role() == Role.BODY) {
            owner().ifPresent(o -> Dreams.get(level.getServer()).pulledOut(o));
        } else if (role() == Role.HOST) {
            Entity e = EntityType.loadEntityRecursive(host, level, x -> {
                x.moveTo(getX(), getY(), getZ(), getYRot(), 0);
                return x;
            });
            if (e != null) {
                if (e instanceof LivingEntity l) {
                    l.setHealth(Math.max(1, getHealth()));
                }
                level.tryAddFreshEntityWithPassengers(e);
            }
            discard();
        } else {
            discard();
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) {
            if (role() == Role.BODY) {
                owner().ifPresent(o -> Dreams.get(level.getServer()).bodyDied(o, source));
                discard();
            } else {
                DreamCrab.crumble(level, face());
                if (role() == Role.HOST) {
                    spawnAtLocation(Kantrofarri.ASH.get());
                }
            }
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        boolean salts = held.is(Kantrofarri.SALTS.get());
        if (role() == Role.DOUBLE || !salts && !(held.isEmpty() && role() == Role.BODY)) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer p)) {
            return InteractionResult.SUCCESS;
        }
        Dreams dreams = Dreams.get(p.server);
        if (salts) {
            boolean used = role() == Role.HOST || owner().map(dreams::salts).orElse(false);
            if (used) {
                held.consume(1, p);
                playSound(SoundEvents.BREWING_STAND_BREW, 1, 1.4F);
                ((ServerLevel) level()).sendParticles(ParticleTypes.CLOUD, face().x, face().y, face().z, 12, 0.2, 0.1,
                        0.2, 0.01);
                if (role() == Role.HOST) {
                    free();
                }
            }
            return InteractionResult.CONSUME;
        }
        if (p.isShiftKeyDown()) {
            if (!owner().map(o -> dreams.goInAfter(p, o)).orElse(false)) {
                p.displayClientMessage(Component.translatable("tardis_rb.sleeper.cannot_follow"), true);
            }
        } else if (tickCount - shakenAt > 100) {
            shakenAt = tickCount;
            playSound(SoundEvents.WOOL_HIT, 1, 0.8F);
            owner().ifPresent(o -> dreams.shaken(o, p));
            p.displayClientMessage(Component.translatable("tardis_rb.sleeper.shaken", getName(),
                    Component.keybind("key.sneak")), true);
        }
        return InteractionResult.CONSUME;
    }

    // ---------------------------------------------------------------- the rest

    @Override
    public boolean isPushable() {
        return up() && super.isPushable();
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (up()) {
            super.knockback(strength, x, z);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Role", role().name());
        tag.putBoolean("Crab", hasCrab());
        tag.putFloat("CrabHealth", crabHealth);
        tag.putInt("Fed", fed);
        tag.put("Host", host);
        tag.put("Look", look());
        owner().ifPresent(o -> tag.put("Owner", UUIDUtil.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, o)
                .getOrThrow()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        for (Role r : Role.values()) {
            if (r.name().equals(tag.getString("Role"))) {
                entityData.set(ROLE, (byte) r.ordinal());
            }
        }
        entityData.set(CRAB, !tag.contains("Crab") || tag.getBoolean("Crab"));
        crabHealth = tag.contains("CrabHealth") ? tag.getFloat("CrabHealth") : -1;
        fed = tag.getInt("Fed");
        host = tag.getCompound("Host");
        entityData.set(LOOK, tag.getCompound("Look"));
        if (tag.contains("Owner")) {
            entityData.set(OWNER, Optional.of(net.minecraft.nbt.NbtUtils.loadUUID(tag.get("Owner"))));
        }
    }
}
