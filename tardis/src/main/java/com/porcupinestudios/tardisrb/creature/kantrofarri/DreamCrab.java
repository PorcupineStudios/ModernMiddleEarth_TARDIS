package com.porcupinestudios.tardisrb.creature.kantrofarri;

import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.Dreams;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/**
 * A Kantrofarri. It lies curled ({@link State#DORMANT}) on a floor or a ceiling until somebody thinks of it
 * ({@link Thoughts}), crawls to them (ceilings too), drops or leaps on their face and holds on. A player can still
 * fight it off for a moment; after that their body becomes a {@link Sleeper} and they go into a dream. Creatures in
 * {@code #tardis_rb:dream_hosts} are taken the same way, without the dream.
 */
public class DreamCrab extends Monster {
    /** What it is doing; synced by ordinal. */
    public enum State { DORMANT, WAKING, HUNTING, GRIPPING }

    private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(DreamCrab.class,
            EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> CEILING = SynchedEntityData.defineId(DreamCrab.class,
            EntityDataSerializers.BOOLEAN);

    private int inState;
    private int unthought;
    private int leapAt;
    private boolean leaping;
    /** While gripping: ticks left to fight it off, presses still needed. */
    private int gripLeft;
    private int struggles;
    private boolean wasSneaking;
    /** Client: 0 curled to 1 spread, for the model. */
    public float spread;
    public float spreadO;

    public DreamCrab(EntityType<? extends DreamCrab> type, Level level) {
        super(type, level);
        xpReward = 8;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 12).add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.ATTACK_DAMAGE, 1).add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.STEP_HEIGHT, 1.0).add(Attributes.SAFE_FALL_DISTANCE, 24);
    }

    /** Natural spawning: in the dark, under a roof, on something solid. */
    public static boolean maySpawn(EntityType<DreamCrab> type, ServerLevelAccessor level, MobSpawnType reason,
            BlockPos pos, RandomSource random) {
        return KantrofarriTuning.get().livesIn(level.getLevel().dimension())
                && Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && level.getBlockState(pos).isAir() && !level.canSeeSky(pos);
    }

    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
            @Nullable SpawnGroupData data) {
        if (reason == MobSpawnType.NATURAL || reason == MobSpawnType.CHUNK_GENERATION) {
            hang();
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    /** Goes up to the ceiling over it, if there is one within a few blocks. */
    public boolean hang() {
        BlockPos.MutableBlockPos p = blockPosition().mutable();
        for (int i = 0; i < 8; i++) {
            BlockPos above = p.above();
            if (level().getBlockState(above).isFaceSturdy(level(), above, Direction.DOWN)) {
                if (i > 0) {
                    moveTo(p.getX() + 0.5, p.getY() + 1 - getBbHeight(), p.getZ() + 0.5, getYRot(), 0);
                    setCeiling(true);
                    return true;
                }
                return false;
            }
            if (!level().getBlockState(above).getCollisionShape(level(), above).isEmpty()) {
                return false;
            }
            p.move(Direction.UP);
        }
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, (byte) 0);
        builder.define(CEILING, false);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WallClimberNavigation(this, level);
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    private void state(State s) {
        if (s != state()) {
            entityData.set(STATE, (byte) s.ordinal());
            inState = 0;
            unthought = 0;
        }
    }

    public boolean onCeiling() {
        return entityData.get(CEILING);
    }

    private void setCeiling(boolean c) {
        entityData.set(CEILING, c);
        setNoGravity(c);
    }

    // ---------------------------------------------------------------- hunting

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            spreadO = spread;
            spread += ((state() == State.DORMANT ? 0 : 1) - spread) * 0.12F;
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        inState++;
        if (onCeiling() && !held()) {
            setCeiling(false);
        }
        switch (state()) {
            case DORMANT -> {
                if ((tickCount + getId()) % 10 == 0 && prey() != null) {
                    rouse();
                }
            }
            case WAKING -> {
                if (inState >= KantrofarriTuning.get().crab().wakeTicks()) {
                    state(State.HUNTING);
                }
            }
            case HUNTING -> hunt();
            case GRIPPING -> grip();
        }
    }

    /** Uncurls. */
    public void rouse() {
        if (state() == State.DORMANT) {
            state(State.WAKING);
            playSound(SoundEvents.TURTLE_EGG_CRACK, 0.8F, 0.6F);
        }
    }

    /** Whether the ceiling it hangs from is still there. */
    private boolean held() {
        BlockPos above = BlockPos.containing(getX(), getBoundingBox().maxY + 0.1, getZ());
        return level().getBlockState(above).isFaceSturdy(level(), above, Direction.DOWN);
    }

    /**
     * The mind with the clearest picture of a crab in it; else the nearest creature it can live on. Only the picture
     * tells it anything: a player who isn't thinking of crabs can walk past.
     */
    @Nullable
    private LivingEntity prey() {
        KantrofarriTuning t = KantrofarriTuning.get();
        double need = state() == State.HUNTING ? t.mind().lose() : t.mind().notice();
        ServerPlayer best = null;
        double most = 0;
        for (Player p : level().players()) {
            double thought = Thoughts.of(p);
            if (thought >= need && thought > most && p instanceof ServerPlayer sp && canTake(sp)
                    && distanceToSqr(p) <= t.mind().range() * t.mind().range()) {
                best = sp;
                most = thought;
            }
        }
        if (best != null || level().dimension().equals(Dreams.DIMENSION)) {
            return best;
        }
        return level().getNearestEntity(level().getEntitiesOfClass(Mob.class,
                getBoundingBox().inflate(t.crab().mobReach()), this::canTake),
                net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat(), this, getX(), getY(),
                getZ());
    }

    /** Whether it could live on this one now. */
    public boolean canTake(LivingEntity e) {
        if (!e.isAlive() || e.isBaby() || e.getPassengers().stream().anyMatch(DreamCrab.class::isInstance)) {
            return false;
        }
        return e instanceof ServerPlayer p ? Thoughts.open(p) && !Dreams.get(p.server).asleep(p)
                : e.getType().is(Kantrofarri.HOSTS);
    }

    private void hunt() {
        KantrofarriTuning.Crab t = KantrofarriTuning.get().crab();
        LivingEntity prey = prey();
        if (prey == null) {
            // it has lost the picture: it stops where it is and feels about, then curls up
            getNavigation().stop();
            leaping = false;
            if (++unthought >= t.restTicks()) {
                state(State.DORMANT);
            }
            return;
        }
        unthought = 0;
        getLookControl().setLookAt(prey, 60, 60);
        if (onCeiling()) {
            crawlOver(prey);
            return;
        }
        if (leaping && onGround() && tickCount - leapAt > 4) {
            leaping = false;
        }
        Vec3 face = prey.getEyePosition();
        if (getBoundingBox().inflate(0.35).contains(face)
                || (leaping || !onGround()) && getBoundingBox().inflate(0.2).intersects(prey.getBoundingBox())) {
            grab(prey);
            return;
        }
        double d = distanceTo(prey);
        if (!leaping && onGround() && d <= t.leap() && tickCount - leapAt >= t.leapCooldown() && hasLineOfSight(prey)) {
            leapAt = tickCount;
            leaping = true;
            getNavigation().stop();
            Vec3 to = face.subtract(position());
            double flat = Math.max(0.1, to.horizontalDistance());
            double ticks = Mth.clamp(flat / 0.55, 5, 10);
            setDeltaMovement(to.x / ticks, to.y / ticks + 0.04 * ticks, to.z / ticks);
            hasImpulse = true;
            playSound(SoundEvents.SPIDER_AMBIENT, 1, 1.7F);
        } else if (!leaping && (tickCount % 5 == 0 || getNavigation().isDone())) {
            getNavigation().moveTo(prey, 1.0);
        }
    }

    /** Along the ceiling until it is over them, then down. */
    private void crawlOver(LivingEntity prey) {
        Vec3 to = prey.position().subtract(position());
        double flat = to.horizontalDistance();
        BlockPos next = BlockPos.containing(getX() + to.x / Math.max(flat, 0.01) * 0.5, getBoundingBox().maxY + 0.1,
                getZ() + to.z / Math.max(flat, 0.01) * 0.5);
        if (flat < 0.8 || !level().getBlockState(next).isFaceSturdy(level(), next, Direction.DOWN)) {
            setCeiling(false);
            leapAt = tickCount;
            leaping = true;
            setDeltaMovement(to.x * 0.1, -0.1, to.z * 0.1);
            return;
        }
        double speed = getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.6;
        setDeltaMovement(to.x / flat * speed, 0, to.z / flat * speed);
        setYRot((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90);
        yBodyRot = getYRot();
        hasImpulse = true;
    }

    @Override
    public void travel(Vec3 input) {
        if (onCeiling()) {
            move(net.minecraft.world.entity.MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(0.5));
            calculateEntityAnimation(false);
        } else {
            super.travel(state() == State.DORMANT || state() == State.WAKING ? Vec3.ZERO : input);
        }
    }

    @Override
    public boolean onClimbable() {
        return horizontalCollision && state() == State.HUNTING;
    }

    // ---------------------------------------------------------------- the grab

    /** Onto a face. */
    public boolean grab(LivingEntity host) {
        if (level().isClientSide || !canTake(host) || !startRiding(host, true)) {
            return false;
        }
        KantrofarriTuning.Crab t = KantrofarriTuning.get().crab();
        setCeiling(false);
        leaping = false;
        getNavigation().stop();
        state(State.GRIPPING);
        gripLeft = t.gripTicks();
        struggles = t.struggles();
        ItemStack helmet = host.getItemBySlot(EquipmentSlot.HEAD);
        if (!helmet.isEmpty() && helmet.isDamageableItem()) {
            gripLeft += t.helmetTicks();
            helmet.hurtAndBreak(t.helmetWear(), host, EquipmentSlot.HEAD);
        }
        level().playSound(null, host.blockPosition(), SoundEvents.SLIME_ATTACK, SoundSource.HOSTILE, 1, 0.6F);
        if (host instanceof ServerPlayer p) {
            wasSneaking = p.isShiftKeyDown();
            tellRider(p);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,
                    DreamNet.State.blind(DreamNet.State.GRIPPED));
            p.displayClientMessage(Component.translatable("tardis_rb.kantrofarri.struggle",
                    Component.keybind("key.sneak")), true);
        }
        return true;
    }

    /** The player ridden isn't told by the tracker, which speaks only to the others. */
    private static void tellRider(ServerPlayer p) {
        p.connection.send(new ClientboundSetPassengersPacket(p));
    }

    private void grip() {
        if (!(getVehicle() instanceof LivingEntity host) || !host.isAlive()) {
            letGo(null, false);
            return;
        }
        if (host instanceof ServerPlayer p) {
            if (!Thoughts.open(p)) {
                letGo(p, false);
                return;
            }
            boolean sneaking = p.isShiftKeyDown();
            if (sneaking && !wasSneaking && --struggles <= 0) {
                letGo(p, true);
                return;
            }
            wasSneaking = sneaking;
        } else {
            host.setDeltaMovement(host.getDeltaMovement().multiply(0.2, 1, 0.2));
        }
        if (--gripLeft > 0) {
            return;
        }
        if (host instanceof ServerPlayer p) {
            stopRiding();
            tellRider(p);
            if (Dreams.get(p.server).fallAsleep(p, true, null)) {
                discard();
            } else {
                letGo(p, false);
            }
        } else if (host instanceof Mob mob) {
            stopRiding();
            Sleeper.take(mob);
            discard();
        }
    }

    /** Off the face, thrown clear. What a player who won is told is, word for word, what one who lost is told. */
    private void letGo(@Nullable ServerPlayer p, boolean thrown) {
        stopRiding();
        state(State.HUNTING);
        leapAt = tickCount + 40;
        if (p != null) {
            tellRider(p);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, DreamNet.State.AWAKE);
            if (thrown) {
                p.displayClientMessage(Component.translatable("tardis_rb.kantrofarri.torn_off"), true);
                Vec3 away = p.getViewVector(1).multiply(1, 0, 1).normalize();
                setPos(p.getX() + away.x * 0.8, p.getEyeY() - 0.3, p.getZ() + away.z * 0.8);
                setDeltaMovement(away.x * 0.7, 0.25, away.z * 0.7);
                hasImpulse = true;
                hurt(damageSources().playerAttack(p), 4);
            }
        }
    }

    @Override
    public void rideTick() {
        super.rideTick();
        if (getVehicle() instanceof LivingEntity host) {
            Vec3 look = Vec3.directionFromRotation(0, host.getYHeadRot());
            setPos(host.getX() + look.x * 0.3, host.getEyeY() - getBbHeight() * 0.5, host.getZ() + look.z * 0.3);
            setYRot(host.getYHeadRot());
            yBodyRot = getYRot();
            yHeadRot = getYRot();
        }
    }

    // ---------------------------------------------------------------- the rest

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive()) {
            rouse();
            if (source.getEntity() instanceof ServerPlayer p) {
                Thoughts.add(p, 0.3);
            }
            if (state() == State.GRIPPING && source.getEntity() != getVehicle() && random.nextInt(3) == 0) {
                letGo(getVehicle() instanceof ServerPlayer p ? p : null, false);
            }
        }
        return hurt;
    }

    /** Caught curled up, with a bottle. */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (state() == State.DORMANT && held.is(Items.GLASS_BOTTLE)) {
            if (!level().isClientSide) {
                held.consume(1, player);
                ItemStack jar = com.porcupinestudios.tardisrb.creature.kantrofarri.item.CrabJarItem.of(this);
                if (!player.addItem(jar)) {
                    player.drop(jar, false);
                }
                playSound(SoundEvents.BOTTLE_FILL, 1, 0.7F);
                discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    /** What is left of one that starved: a puff of ash. */
    public static void crumble(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.ASH, at.x, at.y, at.z, 60, 0.25, 0.2, 0.25, 0.02);
        level.sendParticles(ParticleTypes.WHITE_ASH, at.x, at.y, at.z, 40, 0.25, 0.2, 0.25, 0.02);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.SAND_BREAK, SoundSource.HOSTILE, 1, 0.6F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Ceiling", onCeiling());
        tag.putBoolean("Curled", state() == State.DORMANT);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setCeiling(tag.getBoolean("Ceiling"));
        if (tag.contains("Curled")) {
            state(tag.getBoolean("Curled") ? State.DORMANT : State.HUNTING);
        }
    }

    @Override
    public boolean isPushable() {
        return state() != State.DORMANT && super.isPushable();
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }

    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        return state() == State.HUNTING ? SoundEvents.SPIDER_AMBIENT : null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SPIDER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SPIDER_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState block) {
        playSound(SoundEvents.SPIDER_STEP, 0.2F, 1.6F);
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 1.5F;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    /** Held in place by an entity it can't leave (a player it hangs on to). */
    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return !(getVehicle() instanceof Entity) && super.canChangeDimensions(from, to);
    }
}
