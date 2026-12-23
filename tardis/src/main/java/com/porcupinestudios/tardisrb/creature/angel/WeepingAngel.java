package com.porcupinestudios.tardisrb.creature.angel;

import com.porcupinestudios.ringbearer.api.record.EntityLog;
import com.porcupinestudios.tardisrb.time.gear.TimeTransit;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A Weeping Angel. It looks no different from a statue of one ({@link AngelStatueBlock}). Each tick, before anything
 * else, it asks whether it is seen ({@link AngelSight}): by a player, or by another angel whose eyes are uncovered.
 * Seen, it is stone. Unseen, it hunts: covering its eyes near its own kind and uncovering them only to take someone, so
 * prey that slips out from between two angels leaves both held for good. What its touch does is {@link AngelTouch};
 * what it eats and the light and voices it steals, {@link AngelTricks}.
 */
public class WeepingAngel extends Monster {
    private static final EntityDataAccessor<Byte> POSE = SynchedEntityData.defineId(WeepingAngel.class,
            EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Float> FED = SynchedEntityData.defineId(WeepingAngel.class,
            EntityDataSerializers.FLOAT);
    /** Ticks after loading in which an angel held by another stays held, until the other has loaded too. */
    private static final int LOAD_GRACE = 100;

    private boolean awake;
    private boolean drawn;
    private boolean locked;
    private boolean kinHeld;
    private int grace;
    private int pause;
    private int idle;
    private int unseen;
    private float heldYaw;
    private String voice = "";
    @Nullable
    private ServerPlayer prey;
    @Nullable
    private BlockPos lure;
    private Vec3 movedFrom = Vec3.ZERO;
    /** Ticks since it saw its prey, and where that was: that is where it goes, not to where they are now. */
    private int lost;
    private Vec3 lastSeen = Vec3.ZERO;
    /** Came for someone's time and hasn't laid eyes on them yet: it needs none to find them. */
    private boolean scenting;

    public WeepingAngel(EntityType<? extends WeepingAngel> type, Level level) {
        super(type, level);
        xpReward = 20;
        setPersistenceRequired();
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
            nav.setCanPassDoors(true);
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.4)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.FOLLOW_RANGE, 64).add(Attributes.ARMOR, 4);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(POSE, (byte) 0);
        builder.define(FED, 0.3F);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new OpenDoorGoal(this, false));
    }

    // ---------------------------------------------------------------- what it is

    public AngelPose angelPose() {
        return AngelPose.of(entityData.get(POSE));
    }

    void setAngelPose(AngelPose pose) {
        entityData.set(POSE, (byte) pose.ordinal());
    }

    /** How well fed it is: 0 an eroded lump, 1 whole. */
    public float fed() {
        return entityData.get(FED);
    }

    /** Sets how well fed it is, and with it its speed. */
    public void setFed(float fed) {
        float f = Mth.clamp(fed, 0, 1);
        entityData.set(FED, f);
        AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.setBaseValue(AngelTuning.get().body().speed().at(f));
        }
    }

    /** Takes time energy out of it; with none left it is only a statue again. */
    void starve(float share) {
        setFed(fed() - share);
        if (fed() <= 0 && level() instanceof ServerLevel level && isAlive()) {
            petrify(level);
        }
    }

    /** No time left in it: stone blocks where it stood, or its pieces where there is no room for them. */
    private void petrify(ServerLevel level) {
        BlockPos at = blockPosition();
        // its own place first, then the ones beside it
        BlockPos.findClosestMatch(at, 1, 1, p -> room(level, p) && room(level, p.above())).ifPresentOrElse(
                p -> AngelStatueBlock.raise(level, p, getYRot(), angelPose(), AngelStatueBlockEntity.Wear.ERODED),
                () -> spawnAtLocation(AngelContent.STATUE.get()));
        dropFromLootTable(damageSources().generic(), false);
        level.playSound(null, at, SoundEvents.DEEPSLATE_BREAK, SoundSource.HOSTILE, 1, 0.5F);
        level.playSound(null, at, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 0.8F, 0.6F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL, getX(), getY(0.5), getZ(), 60,
                0.3, 0.7, 0.3, 0.05);
        discard();
    }

    private static boolean room(ServerLevel level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        return state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    /** Whether it is after someone, or was lately. */
    public boolean isAwake() {
        return awake;
    }

    public void wake() {
        awake = true;
        idle = 0;
    }

    /** Whether somebody sees it right now (as of its last tick): it is stone. */
    public boolean isLocked() {
        return locked;
    }

    /** Whether it is another angel that holds it. */
    public boolean isHeldByKin() {
        return kinHeld;
    }

    /** Came for someone with time about them: goes again when they have. */
    void setDrawn() {
        drawn = true;
        scenting = true;
    }

    /** The name whose voice it speaks with, or empty. */
    public String voice() {
        return voice;
    }

    void setVoice(String name) {
        voice = name;
    }

    @Nullable
    ServerPlayer prey() {
        return prey;
    }

    /** Ticks nobody has seen it for. */
    int unseenFor() {
        return unseen;
    }

    /** A past world's copy of what once stood there: only stone. */
    private boolean echo() {
        return getPersistentData().contains(EntityLog.ORIGINAL);
    }

    // ---------------------------------------------------------------- each tick

    @Override
    public void tick() {
        if (level() instanceof ServerLevel level && isAlive()) {
            look(level);
            // two that hold each other go hungry too, however long that takes
            double decay = AngelTuning.get().hunger().decayPerDay();
            if ((awake || kinHeld) && !echo() && decay > 0 && tickCount % 200 == 0) {
                starve((float) (decay * 200 / 24_000));
                if (isRemoved()) {
                    return;
                }
            }
        }
        super.tick();
        if (locked && !level().isClientSide) {
            setYRot(heldYaw);
            setYHeadRot(heldYaw);
            setYBodyRot(heldYaw);
        }
    }

    /** Is it seen? If so it holds its place, its pose and its face. */
    private void look(ServerLevel level) {
        AngelTuning.Sight s = AngelTuning.get().sight();
        boolean was = locked;
        boolean seen = false;
        for (ServerPlayer p : level.players()) {
            if (AngelSight.sees(p, this, s.range())) {
                seen = true;
                break;
            }
        }
        boolean kin = false;
        for (WeepingAngel other : kin(level, s.kinRange())) {
            if (other.angelPose().eyesOpen() && AngelSight.faces(other, this, s)) {
                kin = true;
                break;
            }
        }
        if (grace > 0) {
            grace--;
            kin |= kinHeld;
        }
        kinHeld = kin;
        unseen = seen ? 0 : unseen + 1;
        locked = seen || kin || echo() || isNoAi();
        if (locked) {
            if (!was) {
                heldYaw = getYRot();
                getNavigation().stop();
                if (position().distanceToSqr(movedFrom) > 1 && tickCount > 20) {
                    // stone dragged over stone, cut short
                    level.playSound(null, blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.HOSTILE, 0.35F,
                            0.5F + random.nextFloat() * 0.15F);
                }
            }
            setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
            xxa = 0;
            zza = 0;
            setSpeed(0);
        } else if (was) {
            movedFrom = position();
        }
    }

    /** The real angels near it. */
    List<WeepingAngel> kin(ServerLevel level, double range) {
        return level.getEntitiesOfClass(WeepingAngel.class, getBoundingBox().inflate(range),
                a -> a != this && !a.echo() && a.isAlive());
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || locked;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        AngelTuning t = AngelTuning.get();
        if ((tickCount + getId()) % 20 == 0) {
            AngelTricks.wakeStatue(this, level, t.tricks());
        }
        if (pause > 0) {
            pause--;
            setAngelPose(AngelPose.WEEPING);
            return;
        }
        prey = level.getDifficulty() == Difficulty.PEACEFUL ? null : findPrey(level, t);
        if (prey == null) {
            idle(level, t);
            return;
        }
        awake = true;
        idle = 0;
        AngelTricks.hunting(this, level, t);
        chase(level, t);
    }

    /**
     * The nearest it could take: within reach of waking it, or of the hunt once it is awake. It has to see them. Out of
     * its sight it goes to where it saw them last, and if they aren't in sight from there either it has lost them.
     */
    @Nullable
    private ServerPlayer findPrey(ServerLevel level, AngelTuning t) {
        double range = awake ? t.body().hunt() : t.body().wake().at(fed());
        ServerPlayer best = null;
        double nearest = range * range;
        boolean sees = false;
        for (ServerPlayer p : level.players()) {
            double d = p.distanceToSqr(this);
            if (d >= nearest || !AngelTouch.canTake(p)) {
                continue;
            }
            boolean clear = AngelSight.clear(this, getEyePosition(), p.getEyePosition());
            if (clear || scenting || awake && p == prey && lost < t.body().forget()) {
                nearest = d;
                best = p;
                sees = clear;
            }
        }
        lost = sees || best == null ? 0 : lost + 1;
        if (sees) {
            scenting = false;
            lastSeen = best.position();
        } else if (scenting && best != null) {
            lastSeen = best.position();
        }
        return best;
    }

    /** Nobody to hunt: it goes to a TARDIS it can drink from, takes a villager, or falls still. */
    private void idle(ServerLevel level, AngelTuning t) {
        if (!awake) {
            setAngelPose(AngelPose.WEEPING);
            return;
        }
        setAngelPose(AngelPose.WEEPING);
        if (++idle > t.body().sleepAfter()) {
            awake = false;
            idle = 0;
            lure = null;
            getNavigation().stop();
            if (drawn) {
                discard();
            }
            return;
        }
        if (tickCount % 40 == 0) {
            lure = AngelTricks.lure(this, level, t).orElse(null);
        }
        if (lure != null) {
            idle = 0;
            if (tickCount % 10 == 0 && lure.distToCenterSqr(position()) > 9) {
                getNavigation().moveTo(lure.getX() + 0.5, lure.getY(), lure.getZ() + 0.5, 1);
            }
            AngelTricks.takePrey(this, level, t);
        }
    }

    private void chase(ServerLevel level, AngelTuning t) {
        double dist = Math.sqrt(distanceToSqr(prey));
        Vec3 to = lastSeen.subtract(position());
        if (to.horizontalDistanceSqr() > 1e-4) {
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
            setYRot(yaw);
            setYHeadRot(yaw);
            setYBodyRot(yaw);
        }
        setAngelPose(pose(level, t, dist));
        if (gap(prey) <= t.body().reach() && AngelSight.clear(this, getEyePosition(), prey.getEyePosition())) {
            getNavigation().stop();
            // a tick at your face before the touch: turn round in time and you see the scream
            if (angelPose().eyesOpen() && unseen > 2 && AngelTouch.take(this, prey, fed())) {
                setPause(t.touch().pause());
            }
            return;
        }
        if (tickCount % 4 == 0 || getNavigation().isDone()) {
            getNavigation().moveTo(lastSeen.x, lastSeen.y, lastSeen.z, 1);
        }
    }

    /** Eyes covered on the way (kin would hold it), uncovered at the last, unless kin stand in front of the prey. */
    private AngelPose pose(ServerLevel level, AngelTuning t, double dist) {
        boolean near = dist <= t.body().commit();
        List<WeepingAngel> kin = kin(level, t.sight().kinRange());
        for (WeepingAngel other : kin) {
            if ((!near || distanceToSqr(other) < dist * dist) && AngelSight.faces(this, other, t.sight())) {
                return AngelPose.WEEPING;
            }
        }
        if (near) {
            return dist < 2.6 ? AngelPose.SCREAMING : AngelPose.REACHING;
        }
        return kin.isEmpty() && dist < 16 ? AngelPose.WATCHING : AngelPose.WEEPING;
    }

    void setPause(int ticks) {
        pause = ticks;
        prey = null;
        getNavigation().stop();
    }

    /** Blocks between its body and another's. */
    private double gap(Entity e) {
        var a = getBoundingBox();
        var b = e.getBoundingBox();
        double x = Math.max(0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
        double y = Math.max(0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
        double z = Math.max(0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
        return Math.sqrt(x * x + y * y + z * z);
    }

    // ---------------------------------------------------------------- stone

    /** Nothing breaks an angel, seen or not. Commands, the void and a creative player's hand still remove one. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) {
            return false;
        }
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.isCreativePlayer()) {
            return super.hurt(source, amount);
        }
        if (source.getEntity() != null) {
            playSound(SoundEvents.STONE_HIT, 0.7F, 0.8F);
        }
        return false;
    }

    @Override
    protected void playHurtSound(DamageSource source) {
        playSound(SoundEvents.DEEPSLATE_BREAK, 0.8F, 0.7F);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.DEEPSLATE_BREAK;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    /** It goes to pieces where it stands, no falling over. */
    @Override
    protected void tickDeath() {
        if (level() instanceof ServerLevel level && !isRemoved()) {
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                    net.minecraft.core.particles.ParticleTypes.BLOCK,
                    net.minecraft.world.level.block.Blocks.ANDESITE.defaultBlockState()), getX(), getY(0.5), getZ(),
                    120, 0.35, 0.6, 0.35, 0.05);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(AngelContent.STATUE.get());
    }

    // ---------------------------------------------------------------- a statue's manners

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {}

    /** Walked into like the statue it might be; on the move only the server knows, and it lets nothing stop it. */
    @Override
    public boolean canBeCollidedWith() {
        return isAlive() && (level().isClientSide || locked);
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return drawn && !kinHeld && distance > 128 * 128;
    }

    @Override
    public boolean requiresCustomPersistence() {
        return !drawn;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean isPreventingPlayerRest(Player player) {
        return awake;
    }

    /** Turns as one piece. */
    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                setYBodyRot(getYRot());
                setYHeadRot(getYRot());
            }
        };
    }

    /** No gliding between two places it was unseen in: it is simply there. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        moveTo(x, y, z, yRot, 0);
        setYBodyRot(yRot);
        setYHeadRot(yRot);
        yBodyRotO = yRot;
        yHeadRotO = yRot;
    }

    @Override
    public void lerpHeadTo(float yaw, int pitch) {
        setYHeadRot(yaw);
        yHeadRotO = yaw;
    }

    /** Whether a player could be anybody's prey right now (not on their way through time). */
    static boolean free(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.getAbilities().invulnerable && !TimeTransit.travelling(p);
    }

    // ---------------------------------------------------------------- saved

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Awake", awake);
        tag.putBoolean("Drawn", drawn);
        tag.putBoolean("Scenting", scenting);
        tag.putBoolean("KinHeld", kinHeld);
        tag.putByte("AngelPose", (byte) angelPose().ordinal());
        tag.putFloat("Fed", fed());
        if (!voice.isEmpty()) {
            tag.putString("Voice", voice);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Fed")) {
            setFed(tag.getFloat("Fed")); // before the health is read: it sets the most there can be
        }
        super.readAdditionalSaveData(tag);
        awake = tag.getBoolean("Awake");
        drawn = tag.getBoolean("Drawn");
        scenting = tag.getBoolean("Scenting");
        kinHeld = tag.getBoolean("KinHeld");
        grace = kinHeld ? LOAD_GRACE : 0;
        voice = tag.getString("Voice");
        setAngelPose(AngelPose.of(tag.getByte("AngelPose")));
    }
}
