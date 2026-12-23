package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.creature.silence.item.NanoRecorderItem;
import com.porcupinestudios.tardisrb.creature.silence.item.PhotographItem;
import com.porcupinestudios.tardisrb.creature.silence.item.SidearmItem;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

/**
 * An agent of the Order: a person who serves the Silence and remembers them, by the eye drive they wear. Some guard
 * nests; others come for a player who has recorded too much, to take the recordings rather than a life. The Silence
 * let none be taken: hurt near a Silent, an agent's own drive kills them. Within reach of a broadcast they obey it like
 * anyone else, and turn on their masters. A few live in towns under cover, and drop it for whoever carries evidence past
 * them.
 */
public class OrderAgent extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> AIMING = SynchedEntityData.defineId(OrderAgent.class,
            EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BURNT = SynchedEntityData.defineId(OrderAgent.class,
            EntityDataSerializers.BOOLEAN);

    /** Who it passes for: a townsperson's type ("id") and the data that makes their look. Empty: itself. */
    private static final EntityDataAccessor<CompoundTag> COVER = SynchedEntityData.defineId(OrderAgent.class,
            EntityDataSerializers.COMPOUND_TAG);
    private static final int TALK = 4;

    /** The player whose recordings it was sent for, or null for a guard. */
    private UUID mark;
    private BlockPos post;
    private boolean leaving;
    /** The middle of the town it lives in under cover. */
    private BlockPos home;
    /** Ticks it has been staring at somebody's evidence. */
    private int watched;
    /** Ticks it still leaves everyone be, after a search. */
    private int truce;

    public OrderAgent(EntityType<? extends OrderAgent> type, Level level) {
        super(type, level);
        xpReward = 8;
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.ARMOR, 4);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(AIMING, false);
        builder.define(BURNT, false);
        builder.define(COVER, new CompoundTag());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Work(this));
        goalSelector.addGoal(2, new OpenDoorGoal(this, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, OrderAgent.class, SilentEntity.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, this::wants));
    }

    /** Whom it goes for unprovoked: its mark, or whoever comes near the nest it guards. */
    private boolean wants(LivingEntity e) {
        return e instanceof ServerPlayer p && !Broadcasts.reaches(level(), position())
                && (p.getUUID().equals(mark) || post != null
                        && post.closerToCenterThan(p.position(), SilenceTuning.get().order().guardRange()));
    }

    void send(ServerPlayer p) {
        mark = p.getUUID();
        setTarget(p);
    }

    void guard(BlockPos core) {
        post = core;
        restrictTo(core, 10);
        setPersistenceRequired();
    }

    /** Makes it live in a town as somebody like {@code who}. */
    public void disguise(LivingEntity who, BlockPos town) {
        CompoundTag all = who.saveWithoutId(new CompoundTag());
        CompoundTag look = new CompoundTag();
        look.putString("id", EntityType.getKey(who.getType()).toString());
        for (String key : SilenceTuning.get().cover().keys()) {
            if (all.contains(key)) {
                look.put(key, all.get(key).copy());
            }
        }
        entityData.set(COVER, look);
        setCustomName(who.getCustomName());
        getAttribute(Attributes.SCALE).setBaseValue(who.getAttributeBaseValue(Attributes.SCALE));
        home = town;
        restrictTo(town, 24);
    }

    /** Who it passes for, or an empty tag. */
    public CompoundTag cover() {
        return entityData.get(COVER);
    }

    public boolean covered() {
        return !cover().isEmpty();
    }

    /** Drops its cover, and so do the others near by. {@code whom}: the player they go for now, or null. */
    void unmask(ServerPlayer whom) {
        if (!covered() || !(level() instanceof ServerLevel sl)) {
            return;
        }
        entityData.set(COVER, new CompoundTag());
        setCustomName(null);
        getAttribute(Attributes.SCALE).setBaseValue(1);
        home = null;
        clearRestriction();
        sl.playSound(null, getX(), getEyeY(), getZ(), Silence.CHARGE.get(), SoundSource.HOSTILE, 0.6F, 1.7F);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 1, getZ(), 20, 0.25, 0.5, 0.25, 0.05);
        if (whom != null) {
            send(whom);
        }
        for (OrderAgent a : sl.getEntitiesOfClass(OrderAgent.class, getBoundingBox().inflate(SilenceTuning.get()
                .cover().alert()), OrderAgent::covered)) {
            a.unmask(whom);
        }
    }

    /** Under cover it looks out for people who carry evidence, and stares at them before it acts. */
    private void keepWatch(ServerLevel sl) {
        if (Broadcasts.reaches(sl, position())) {
            unmask(null);
            return;
        }
        SilenceTuning.Cover c = SilenceTuning.get().cover();
        ServerPlayer p = sl.getNearestPlayer(getX(), getY(), getZ(), c.watchRange(), e -> e instanceof ServerPlayer s
                && !s.isCreative() && !s.isSpectator() && Order.evidence(s) && getSensing().hasLineOfSight(s))
                instanceof ServerPlayer s ? s : null;
        if (p == null) {
            watched = Math.max(0, watched - 1);
            return;
        }
        getNavigation().stop();
        getLookControl().setLookAt(p, 30, 30);
        if (++watched >= c.watchTicks()) {
            watched = 0;
            Suggestions.think(p, "silence.tardis_rb.cover.blown");
            unmask(p);
        }
    }

    @Override
    public void setTarget(LivingEntity e) {
        if (e != null) {
            unmask(null);
        }
        super.setTarget(e);
    }

    /** Talks like a neighbour, nearly. */
    @Override
    protected InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (!covered() || hand != InteractionHand.MAIN_HAND) {
            return super.mobInteract(p, hand);
        }
        if (p instanceof ServerPlayer sp) {
            getLookControl().setLookAt(p, 30, 30);
            Suggestions.think(sp, "silence.tardis_rb.cover.talk." + (1 + random.nextInt(TALK)));
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected Component getTypeName() {
        return EntityType.byString(cover().getString("id")).map(EntityType::getDescription)
                .orElseGet(super::getTypeName);
    }

    @Override
    public boolean requiresCustomPersistence() {
        return covered() || super.requiresCustomPersistence();
    }

    public BlockPos post() {
        return post;
    }

    public boolean aiming() {
        return entityData.get(AIMING);
    }

    /** Whether its eye drive was burnt out from afar. */
    public boolean burnt() {
        return entityData.get(BURNT);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType why,
            SpawnGroupData data) {
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Silence.SIDEARM.get()));
        setDropChance(EquipmentSlot.MAINHAND, 0.06F);
        setItemSlot(EquipmentSlot.HEAD, new ItemStack(Silence.EYE_DRIVE.get()));
        setDropChance(EquipmentSlot.HEAD, 0);
        return super.finalizeSpawn(level, difficulty, why, data);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel sl)) {
            return;
        }
        truce = Math.max(0, truce - 1);
        if (covered()) {
            keepWatch(sl);
        }
        if (tickCount % 10 == 0) {
            if (leaving && !Perception.spotSeen(sl, position(), 64)) {
                discard();
            } else if (getTarget() instanceof Player && Broadcasts.reaches(sl, position())
                    && tickCount - getLastHurtByMobTimestamp() > 100) {
                // the words on the air undo its orders
                mark = null;
                setTarget(null);
            }
        }
    }

    @Override
    public boolean canAttack(LivingEntity e) {
        // a target goal takes a dropped target up again unless it may not be attacked
        return super.canAttack(e) && !(e instanceof Player && (leaving || truce > 0
                || Broadcasts.reaches(level(), position()) && getLastHurtByMob() != e));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player) {
            truce = 0;
            leaving = false;
        }
        if (amount > 0) {
            unmask(null);
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && level() instanceof ServerLevel sl && isAlive()
                && getHealth() <= getMaxHealth() * SilenceTuning.get().order().burnHealth()
                && !Broadcasts.reaches(sl, position())) {
            SilentEntity by = SilentEntity.in(sl).stream().filter(s -> s.isAlive() && s.distanceToSqr(this) < 256)
                    .findFirst().orElse(null);
            if (by != null) {
                burn(sl);
            }
        }
        return hurt;
    }

    /** They let nobody be questioned. */
    private void burn(ServerLevel level) {
        entityData.set(BURNT, true);
        setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        level.playSound(null, getX(), getEyeY(), getZ(), Silence.DISCHARGE.get(), SoundSource.HOSTILE, 0.7F, 1.6F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getEyeY(), getZ(), 24, 0.2, 0.2, 0.2, 0.3);
        hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
    }

    /** Dying with a sound drive on leaves it behind, worn; a burnt one is only slag. */
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) {
        super.dropCustomDeathLoot(level, source, byPlayer);
        if (byPlayer && !burnt() && random.nextFloat() < SilenceTuning.get().order().driveChance()) {
            ItemStack drive = new ItemStack(Silence.EYE_DRIVE.get());
            drive.setDamageValue((int) (drive.getMaxDamage() * (0.4 + random.nextDouble() * 0.5)));
            spawnAtLocation(drive);
        }
    }

    /** Takes what a beaten player had on the Silence, and goes. */
    void confiscate(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof NanoRecorderItem) {
                s.set(Silence.RECORDINGS.get(), Recordings.EMPTY);
            } else if (s.getItem() instanceof PhotographItem) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        Suggestions.think(p, "silence.tardis_rb.searched");
        for (OrderAgent a : level().getEntitiesOfClass(OrderAgent.class, getBoundingBox().inflate(32))) {
            if (a.mark != null) {
                a.leaving = true;
                a.mark = null;
            }
            a.truce = 400;
            a.setTarget(null);
            a.setLastHurtByMob(null);
        }
    }

    /** Whether a player carries a recorder with anything on it. */
    static boolean hasRecordings(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof NanoRecorderItem && !NanoRecorderItem.of(s).entries().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isAlliedTo(net.minecraft.world.entity.Entity e) {
        return super.isAlliedTo(e) || e instanceof OrderAgent
                || e instanceof SilentEntity && !Broadcasts.reaches(level(), position());
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return post == null;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (post != null) {
            tag.put("post", NbtUtils.writeBlockPos(post));
        }
        if (mark != null) {
            tag.putUUID("mark", mark);
        }
        if (covered() && home != null) {
            tag.put("cover", cover());
            tag.put("home", NbtUtils.writeBlockPos(home));
        }
        tag.putBoolean("leaving", leaving);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        NbtUtils.readBlockPos(tag, "post").ifPresent(this::guard);
        mark = tag.hasUUID("mark") ? tag.getUUID("mark") : null;
        leaving = tag.getBoolean("leaving");
        NbtUtils.readBlockPos(tag, "home").ifPresent(at -> {
            home = at;
            entityData.set(COVER, tag.getCompound("cover"));
            restrictTo(at, 24);
        });
    }

    /** Keeps its distance and fires after a clear moment of aim; a player who can't go on is searched instead. */
    private static final class Work extends Goal {
        private final OrderAgent mob;
        private int aim;
        private int wait;

        Work(OrderAgent mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return mob.getTarget() != null && mob.getTarget().isAlive();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            aim = 0;
            mob.entityData.set(AIMING, false);
            mob.getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity t = mob.getTarget();
            if (t == null) {
                return;
            }
            SilenceTuning.Order o = SilenceTuning.get().order();
            mob.getLookControl().setLookAt(t, 30, 30);
            wait = Math.max(0, wait - 1);
            double d = mob.distanceToSqr(t);
            boolean sees = mob.getSensing().hasLineOfSight(t);
            if (t instanceof ServerPlayer p && p.getHealth() <= p.getMaxHealth() * o.searchHealth()) {
                mob.entityData.set(AIMING, false);
                aim = 0;
                if (d < 4.5) {
                    mob.confiscate(p);
                } else if (mob.tickCount % 5 == 0) {
                    mob.getNavigation().moveTo(p, 1.25);
                }
                return;
            }
            if (sees && d < o.range() * o.range()) {
                if (d < 16 && mob.tickCount % 10 == 0) {
                    var away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(mob, 8, 4, t.position());
                    if (away != null) {
                        mob.getNavigation().moveTo(away.x, away.y, away.z, 1.1);
                    }
                } else if (d >= 16) {
                    mob.getNavigation().stop();
                }
                if (wait == 0) {
                    mob.entityData.set(AIMING, true);
                    if (++aim >= o.aimTicks()) {
                        aim = 0;
                        wait = o.cooldown();
                        SidearmItem.fire((ServerLevel) mob.level(), mob, mob.getEyePosition(), t.getEyePosition()
                                .add(0, -0.3, 0).subtract(mob.getEyePosition()).normalize(), o.damage());
                        mob.swing(InteractionHand.MAIN_HAND);
                    }
                }
            } else {
                aim = 0;
                mob.entityData.set(AIMING, false);
                if (mob.tickCount % 10 == 0) {
                    mob.getNavigation().moveTo(t, 1.15);
                }
            }
        }
    }
}
