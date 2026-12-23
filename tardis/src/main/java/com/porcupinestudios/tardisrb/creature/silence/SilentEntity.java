package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.creature.silence.item.EyeDriveItem;
import com.porcupinestudios.tardisrb.creature.silence.item.PhotographItem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/**
 * A Silent: tall, suited, and gone from your mind the moment you look away. It wants to go unnoticed: it stands
 * behind people, puts out lights and opens doors while nobody looks ({@link SilentGoals}), speaks its suggestions to
 * those who look at it, and only fights when hurt, cornered in its nest, or seen by somebody who will remember it.
 * It sleeps hanging from the ceiling. Seeing and forgetting are {@link Perception}'s.
 */
public class SilentEntity extends Monster {
    /** What it is doing, for its pose. */
    public enum Mode { STAND, WHISPER, CHARGE, ROOST }

    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(SilentEntity.class,
            EntityDataSerializers.BYTE);
    /** Entity id its discharge just struck (0: none), for the arcs. */
    private static final EntityDataAccessor<Integer> STRUCK = SynchedEntityData.defineId(SilentEntity.class,
            EntityDataSerializers.INT);

    private static final Map<Level, Set<SilentEntity>> LOADED = new WeakHashMap<>();

    /** Who looked at it, and when last (its own ticks). */
    private final Map<UUID, Integer> seen = new HashMap<>();
    private int observedTicks;
    private int unseenTicks = 1000;
    private BlockPos nest;
    private boolean leaving;
    /** Whom it let go last: not taken up again unless they strike or it is set on them anew. */
    private UUID spared;
    private int targetAt;
    /** The TARDIS it hides aboard, or null. */
    private UUID tardis;
    private int dischargeCooldown;
    private boolean orderSaid;
    /** Client: ticks in the present mode, for easing poses in. */
    private int modeTicks;
    private int struckTicks;

    public SilentEntity(EntityType<? extends SilentEntity> type, Level level) {
        super(type, level);
        xpReward = 15;
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 40).add(Attributes.ATTACK_DAMAGE, 6)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4).add(Attributes.STEP_HEIGHT, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODE, (byte) 0);
        builder.define(STRUCK, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new SilentGoals.Roost(this));
        goalSelector.addGoal(2, new SilentGoals.Discharge(this));
        goalSelector.addGoal(3, new SilentGoals.Whisper(this));
        goalSelector.addGoal(4, new SilentGoals.Board(this));
        goalSelector.addGoal(5, new SilentGoals.SlipAway(this));
        goalSelector.addGoal(6, new SilentGoals.Loom(this));
        goalSelector.addGoal(7, new OpenDoorGoal(this, false));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, SilentEntity.class, OrderAgent.class).setAlertOthers());
        // somebody who will remember it can't be left alone
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                e -> e instanceof ServerPlayer p && !p.isCreative() && Perception.remembers(p)
                        && !EyeDriveItem.unnoticed(p) && seenRecently(p, 10)));
    }

    // ------------------------------------------------------------------ being loaded

    /** The Silents loaded in a level. */
    public static Set<SilentEntity> in(Level level) {
        return LOADED.getOrDefault(level, Collections.emptySet());
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide) {
            LOADED.computeIfAbsent(level(), l -> new HashSet<>()).add(this);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (!level().isClientSide) {
            Set<SilentEntity> set = LOADED.get(level());
            if (set != null) {
                set.remove(this);
            }
        }
    }

    // ------------------------------------------------------------------ being looked at

    void seenBy(ServerPlayer p) {
        seen.put(p.getUUID(), tickCount);
    }

    boolean seenRecently(Player p, int ticks) {
        Integer at = seen.get(p.getUUID());
        return at != null && tickCount - at <= ticks;
    }

    /** Whether a player looks at it now. */
    public boolean observed() {
        return unseenTicks <= 4;
    }

    /** Ticks it has been looked at without a break. */
    int observedTicks() {
        return observedTicks;
    }

    /** Ticks since anyone looked at it. */
    int unseenTicks() {
        return unseenTicks;
    }

    /** The players looking at it now. */
    List<ServerPlayer> watchers() {
        List<ServerPlayer> out = new ArrayList<>();
        if (level() instanceof ServerLevel sl) {
            for (ServerPlayer p : sl.players()) {
                if (seenRecently(p, 4)) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        modeTicks++;
        if (struckTicks > 0) {
            struckTicks--;
        }
        if (level() instanceof ServerLevel sl) {
            boolean now = false;
            for (var it = seen.values().iterator(); it.hasNext();) {
                int ago = tickCount - it.next();
                now |= ago <= 3;
                if (ago > 1200) {
                    it.remove();
                }
            }
            unseenTicks = now ? 0 : unseenTicks + 1;
            observedTicks = now ? observedTicks + 1 : 0;
            if (dischargeCooldown > 0) {
                dischargeCooldown--;
            }
            if (struckTicks == 0 && entityData.get(STRUCK) != 0) {
                entityData.set(STRUCK, 0);
            }
            if (tickCount % 10 == 0) {
                if (roams()) {
                    letGo();
                }
                Stowaways.track(this, sl);
                slipOthersMinds(sl);
                Broadcasts.rouse(sl, this);
            }
        }
    }

    /** Whether it comes and goes, forgives and is carried off: every Silent but their Confessor. */
    protected boolean roams() {
        return true;
    }

    /** It wants secrecy, not blood: a victim whose back stays turned long enough has forgotten, and is let go. */
    private void letGo() {
        LivingEntity t = getTarget();
        if (t instanceof ServerPlayer p && !Perception.remembers(p)
                && !seenRecently(p, SilenceTuning.get().discharge().giveUpTicks())
                && tickCount - Math.max(targetAt, getLastHurtByMobTimestamp())
                        > SilenceTuning.get().discharge().giveUpTicks()) {
            setTarget(null);
            spared = p.getUUID();
            setLastHurtByMob(null);
            leaving = true;
        }
    }

    /** It has had what it wanted of a player, who will know nothing of it: it lets go of them and leaves. */
    void finish(ServerPlayer p) {
        if (!isAlive() || !roams()) {
            return;
        }
        if (getTarget() == p) {
            setTarget(null);
            setLastHurtByMob(null);
        }
        spared = p.getUUID();
        if (mode() != Mode.ROOST) {
            leaving = true;
        }
    }

    /** A flash in its face: it looks round at where it came from, and goes. */
    public void startle(Vec3 from) {
        getLookControl().setLookAt(from);
        if (roams() && getTarget() == null && mode() != Mode.ROOST) {
            leaving = true;
        }
    }

    @Override
    public void setTarget(LivingEntity t) {
        if (t != null && t != getTarget()) {
            targetAt = tickCount;
            spared = null;
        }
        super.setTarget(t);
    }

    @Override
    public boolean canAttack(LivingEntity e) {
        // a target goal takes a dropped target up again unless it may not be attacked
        return super.canAttack(e) && !(e instanceof ServerPlayer p && p.getUUID().equals(spared)
                && !Perception.remembers(p));
    }

    /** Its own kind and those who serve it, as long as no broadcast tells them otherwise. */
    @Override
    public boolean isAlliedTo(net.minecraft.world.entity.Entity e) {
        return super.isAlliedTo(e) || e instanceof SilentEntity
                || e instanceof OrderAgent && !Broadcasts.reaches(level(), e.position());
    }

    /** Animals, golems and villagers forget as well: a mob that can't see it doesn't hunt it. */
    private void slipOthersMinds(ServerLevel level) {
        for (Mob m : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(32), m -> m.getTarget() == this)) {
            if (!m.hasLineOfSight(this)) {
                m.setTarget(null);
                m.setLastHurtByMob(null);
                m.getNavigation().stop();
            }
        }
    }

    @Override
    protected void updateWalkAnimation(float partialTick) {
        super.updateWalkAnimation(mode() == Mode.ROOST ? 0 : partialTick);
    }

    // ------------------------------------------------------------------ mode

    public Mode mode() {
        return Mode.values()[Math.floorMod(entityData.get(MODE), Mode.values().length)];
    }

    void setMode(Mode m) {
        if (m != mode()) {
            entityData.set(MODE, (byte) m.ordinal());
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MODE.equals(key)) {
            modeTicks = 0;
        } else if (STRUCK.equals(key) && entityData.get(STRUCK) != 0) {
            struckTicks = 10;
        }
    }

    /** Ticks since its mode last changed. */
    public int modeTicks() {
        return modeTicks;
    }

    /** What its lightning is on right now, or null. */
    public net.minecraft.world.entity.Entity struck() {
        int id = entityData.get(STRUCK);
        return id == 0 || struckTicks <= 0 ? null : level().getEntity(id);
    }

    // ------------------------------------------------------------------ nest

    /** The filter core it belongs to, or null for one that roams. */
    public BlockPos nest() {
        return nest;
    }

    void setNest(BlockPos pos) {
        nest = pos;
        if (pos != null) {
            setPersistenceRequired();
        }
    }

    UUID tardis() {
        return tardis;
    }

    void setTardis(UUID id) {
        tardis = id;
    }

    boolean leaving() {
        return leaving;
    }

    void setLeaving(boolean l) {
        leaving = l;
    }

    /** Hangs it from the ceiling block {@code ceiling}. */
    void roost(BlockPos ceiling) {
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
        moveTo(ceiling.getX() + 0.5, ceiling.getY() - getBbHeight() - 0.01, ceiling.getZ() + 0.5, getYRot(), 0);
        setMode(Mode.ROOST);
    }

    /** Lets go of the ceiling. */
    void wake() {
        if (mode() == Mode.ROOST) {
            setMode(Mode.STAND);
            setNoGravity(false);
            Perception.sound(this, Silence.BREATH.get(), 1, 0.8F);
        }
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    // ------------------------------------------------------------------ fighting

    boolean canDischarge() {
        return dischargeCooldown <= 0;
    }

    /** Lets the drawn light go into the target, and on from there to others near it. */
    void discharge(LivingEntity target) {
        if (!(level() instanceof ServerLevel sl)) {
            return;
        }
        SilenceTuning.Discharge t = SilenceTuning.get().discharge();
        dischargeCooldown = t.cooldown();
        entityData.set(STRUCK, target.getId());
        struckTicks = 10;
        DamageSource source = Silence.damage(sl, this);
        List<LivingEntity> hit = new ArrayList<>();
        LivingEntity at = target;
        float damage = t.damage();
        while (at != null) {
            hit.add(at);
            if (at.hurt(source, damage)) {
                at.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, false, false));
                Vec3 push = at.position().subtract(position()).multiply(1, 0, 1).normalize();
                at.push(push.x * 0.6, 0.25, push.z * 0.6);
                at.hurtMarked = true;
                if (at instanceof ServerPlayer p) {
                    EyeDriveItem.overload(p, this);
                    PhotographItem.singe(p);
                }
            }
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, at.getX(), at.getY(0.6),
                    at.getZ(), 14, 0.3, 0.5, 0.3, 0.2);
            damage *= t.chainShare();
            LivingEntity from = at;
            at = hit.size() > t.chain() ? null : sl.getEntitiesOfClass(LivingEntity.class,
                    from.getBoundingBox().inflate(t.chainRange()), e -> e.isAlive() && !isAlliedTo(e)
                            && !hit.contains(e) && !(e instanceof Player q && (q.isCreative() || q.isSpectator()))
                            && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)
                            && from.hasLineOfSight(e)).stream()
                    .min(java.util.Comparator.comparingDouble(from::distanceToSqr)).orElse(null);
        }
        // the crack is loud: everyone near hears that, whatever they remember of it
        sl.playSound(null, getX(), getEyeY(), getZ(), Silence.DISCHARGE.get(), SoundSource.HOSTILE, 1.4F,
                0.95F + random.nextFloat() * 0.1F);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof ServerPlayer p && !p.isCreative() && Suggestions.pacified(p)
                && !Broadcasts.reaches(level(), position())) {
            Suggestions.think(p, "silence.tardis_rb.cannot");
            return false;
        }
        if (Broadcasts.reaches(level(), position()) && source.getEntity() != null) {
            amount *= SilenceTuning.get().gear().broadcastDamage();
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            leaving = false;
            spared = null;
            wake();
            if (isAlive() && !orderSaid && getHealth() <= getMaxHealth() * SilenceTuning.get().gear().orderHealth()) {
                sayOrder();
            }
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (dead && level() instanceof ServerLevel sl) {
            Stowaways.lost(this, sl.getServer());
        }
    }

    /** Wounded, it mocks them with the words that will one day end it. Worth nothing unless somebody records it. */
    private void sayOrder() {
        List<ServerPlayer> to = watchers();
        if (to.isEmpty()) {
            return;
        }
        orderSaid = true;
        Perception.say(this, "silence.tardis_rb.order", 100);
        for (ServerPlayer p : to) {
            Perception.Witness w = Perception.witness(p);
            if (w != null) {
                w.order = true;
            }
        }
    }

    /** A bare hand held out, sneaking: confess. */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
                && getTarget() == null && mode() != Mode.ROOST) {
            if (player instanceof ServerPlayer p) {
                Confession.hear(this, p);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    // ------------------------------------------------------------------ quiet

    boolean mayTouch() {
        return EventHooks.canEntityGrief(level(), this);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Silence.HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Silence.HURT.get();
    }

    @Override
    protected SoundEvent getSwimSound() {
        return SoundEvents.EMPTY;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return nest == null;
    }

    @Override
    public boolean isPersistenceRequired() {
        return super.isPersistenceRequired() || nest != null;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (nest != null) {
            tag.put("nest", NbtUtils.writeBlockPos(nest));
        }
        if (tardis != null) {
            tag.putUUID("tardis", tardis);
        }
        tag.putBoolean("roosting", mode() == Mode.ROOST);
        tag.putBoolean("leaving", leaving);
        tag.putBoolean("order_said", orderSaid);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        nest = NbtUtils.readBlockPos(tag, "nest").orElse(null);
        tardis = tag.hasUUID("tardis") ? tag.getUUID("tardis") : null;
        if (tag.getBoolean("roosting")) {
            setMode(Mode.ROOST);
            setNoGravity(true);
        } else {
            setNoGravity(false);
        }
        leaving = tag.getBoolean("leaving");
        orderSaid = tag.getBoolean("order_said");
    }
}
