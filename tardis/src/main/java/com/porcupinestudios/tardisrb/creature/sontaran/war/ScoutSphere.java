package com.porcupinestudios.tardisrb.creature.sontaran.war;

import com.mojang.serialization.Codec;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.Mustering;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranSettings;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import com.porcupinestudios.tardisrb.creature.sontaran.vat.CloneVatBlock;
import com.porcupinestudios.tardisrb.creature.sontaran.vat.CloneVatBlockEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * A Sontaran scout ship: a ball that falls out of the sky, opens, lets its squad out and calls the fleet. Break it, or
 * walk in and shut it down once its crew is gone, and the call stops.
 */
public class ScoutSphere extends Entity {
    /** Its course, in order. */
    public enum State { FALLING, OPENING, CALLING, QUIET, WRECK }

    private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(ScoutSphere.class,
            EntityDataSerializers.BYTE);
    private static final Codec<List<List<ResourceLocation>>> SQUADS = ResourceLocation.CODEC.listOf().listOf();
    private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            TardisRB.id("gameplay/sontaran_sphere"));
    private static final double DROP_HEIGHT = 110;
    private static final double GUARDED = 20;

    /** How far the hatch is open, for the renderer; client only. */
    private float hatch;
    private float hatchBefore;

    private final ServerBossEvent bar = new ServerBossEvent(Component.translatable("tardis_rb.sontaran.sphere.calling"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    private float health = -1;
    private int stateTicks;
    private int reportTicks;
    private int called;
    private boolean enlisted;
    private boolean emitter;
    private int vat;
    private boolean general;
    private UUID squad = UUID.randomUUID();
    private List<ResourceLocation> crew = List.of();
    private List<List<ResourceLocation>> beamed = List.of();

    public ScoutSphere(EntityType<? extends ScoutSphere> type, Level level) {
        super(type, level);
        blocksBuilding = true;
    }

    /** Drops one from high over a place, with a crew aboard. */
    public static ScoutSphere drop(ServerLevel level, BlockPos at, List<ResourceLocation> crew) {
        ScoutSphere s = new ScoutSphere(Sontarans.SPHERE.get(), level);
        double top = Math.min(at.getY() + DROP_HEIGHT, level.getMaxBuildHeight() + 60);
        s.moveTo(at.getX() + 0.5, top, at.getZ() + 0.5, level.random.nextInt(4) * 90, 0);
        s.crew = List.copyOf(crew);
        s.reportTicks = SontaranData.settings().sphere().reportTicks();
        level.addFreshEntity(s);
        return s;
    }

    /** Makes it part of the campaign. */
    void enlist(int report, List<List<ResourceLocation>> beamed, boolean emitter, int vat, boolean general) {
        enlisted = true;
        reportTicks = report;
        this.beamed = List.copyOf(beamed);
        this.emitter = emitter;
        this.vat = vat;
        this.general = general;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STATE, (byte) 0);
    }

    public State state() {
        return State.values()[entityData.get(STATE)];
    }

    private void become(State state) {
        entityData.set(STATE, (byte) state.ordinal());
        stateTicks = 0;
        if (state != State.CALLING) {
            bar.removeAllPlayers();
        }
    }

    public UUID squadId() {
        return squad;
    }

    public float hatch(float partial) {
        float t = net.minecraft.util.Mth.lerp(partial, hatchBefore, hatch);
        return t * t * (3 - 2 * t);
    }

    // ---------------------------------------------------------------- ticking

    @Override
    public void tick() {
        super.tick();
        State state = state();
        if (level().isClientSide) {
            clientTick(state);
        }
        if (state == State.FALLING) {
            fall();
        } else if (!onGround()) { // the ground was dug away
            setDeltaMovement(0, Math.max(-1.5, getDeltaMovement().y - 0.08), 0);
            move(MoverType.SELF, getDeltaMovement());
        }
        if (level() instanceof ServerLevel level) {
            stateTicks++;
            SontaranSettings.Sphere rules = SontaranData.settings().sphere();
            if (state == State.OPENING && stateTicks == rules.openTicks()) {
                disembark(level);
                become(reportTicks > 0 ? State.CALLING : State.QUIET);
            } else if (state == State.CALLING) {
                call(level);
            }
        }
    }

    private void clientTick(State state) {
        hatchBefore = hatch;
        float goal = state == State.FALLING ? 0 : 1;
        hatch += net.minecraft.util.Mth.clamp(goal - hatch, -0.03f, 0.03f);
        if (state == State.FALLING) {
            for (int i = 0; i < 6; i++) {
                level().addAlwaysVisibleParticle(i < 3 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, true,
                        getRandomX(0.5), getY(random.nextDouble()) + 1.5, getRandomZ(0.5), 0, 0.15, 0);
            }
        } else if (state == State.WRECK && random.nextInt(3) == 0) {
            level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, getRandomX(0.4), getY(0.9), getRandomZ(0.4), 0, 0.05, 0);
        } else if (state == State.CALLING && tickCount % 10 == 0) {
            level().addParticle(ParticleTypes.END_ROD, getX(), getY() + getBbHeight() + 0.2, getZ(), 0, 0.35, 0);
        }
    }

    private void fall() {
        double speed = level().isClientSide ? 0 : SontaranData.settings().sphere().fallSpeed();
        if (level().isClientSide) {
            return; // the server's positions are smooth enough at one update a tick
        }
        if (tickCount % 10 == 1) {
            playSound(Sontarans.SPHERE_FALL.get(), 6f, 1f);
        }
        move(MoverType.SELF, new Vec3(0, -speed, 0));
        if (onGround() || isInWater()) {
            touchDown((ServerLevel) level());
        }
    }

    private void touchDown(ServerLevel level) {
        SontaranSettings.Sphere rules = SontaranData.settings().sphere();
        health = rules.health();
        become(State.OPENING);
        playSound(Sontarans.SPHERE_LAND.get(), 5f, 1f);
        BlockState ground = level.getBlockState(blockPosition().below());
        if (!ground.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), getX(), getY() + 0.3, getZ(), 250,
                    2.2, 0.4, 2.2, 0.4);
        }
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.5, getZ(), 8, 1.8, 0.4, 1.8, 0);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3, 1, 3))) {
            if (!(e instanceof Sontaran)) {
                Vec3 away = e.position().subtract(position()).multiply(1, 0, 1).normalize();
                e.hurt(damageSources().explosion(this, null), rules.impact());
                e.push(away.x * 1.1, 0.5, away.z * 1.1);
                e.hurtMarked = true;
            }
        }
    }

    /** Which way the hatch faces. */
    private Vec3 ahead() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    private void disembark(ServerLevel level) {
        Vec3 out = position().add(ahead().scale(3.4));
        List<Sontaran> made = Mustering.squad(level, onGround(level, out), crew, squad);
        made.forEach(Sontaran::setPersistenceRequired);
        if (general) {
            made.stream().max(java.util.Comparator.comparingInt(Sontaran::authority)).ifPresent(s -> s.setGeneral(true));
        }
        for (int i = 0; i < beamed.size(); i++) {
            double a = Math.PI * 2 * i / beamed.size() + 0.8;
            Vec3 at = onGround(level, position().add(Math.cos(a) * 9, 0, Math.sin(a) * 9));
            Mustering.squad(level, at, beamed.get(i), Campaign.squadId()).forEach(s -> {
                s.setPersistenceRequired();
                Sontaran.beam(level, s.position());
            });
        }
        if (emitter) {
            BlockPos at = BlockPos.containing(onGround(level, position().subtract(ahead().scale(3.2))));
            if (level.getBlockState(at).canBeReplaced()) {
                level.setBlockAndUpdate(at, Sontarans.EMITTER.get().defaultBlockState());
            }
        }
        if (vat > 0) {
            Vec3 side = new Vec3(-ahead().z, 0, ahead().x);
            BlockPos at = BlockPos.containing(onGround(level, position().add(side.scale(3.4))));
            if (level.getBlockState(at).canBeReplaced() && level.getBlockState(at.above()).canBeReplaced()) {
                CloneVatBlock.place(level, at, Direction.fromYRot(getYRot()));
                if (level.getBlockEntity(at) instanceof CloneVatBlockEntity be) {
                    be.enlist(vat);
                }
            }
        }
        vat = 0;
        crew = List.of();
        beamed = List.of();
        emitter = false;
    }

    private static Vec3 onGround(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
        return Math.abs(y - at.y) < 5 ? new Vec3(at.x, y, at.z) : at;
    }

    private void call(ServerLevel level) {
        called++;
        if (called % 40 == 1) {
            level.playSound(null, blockPosition(), Sontarans.SIGNAL.get(), SoundSource.HOSTILE, 2f, 1f);
        }
        if (called % 10 == 0) {
            bar.setProgress(Math.min(1, called / (float) reportTicks));
            double range = SontaranData.settings().sphere().barRange();
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(this) < range * range) {
                    bar.addPlayer(p);
                } else {
                    bar.removePlayer(p);
                }
            }
        }
        if (called >= reportTicks) {
            become(State.QUIET);
            if (enlisted) {
                Campaign.of(level).reported(level);
            }
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        bar.removeAllPlayers();
        super.remove(reason);
    }

    // ---------------------------------------------------------------- what players do to it

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source) || state() == State.FALLING || state() == State.WRECK
                || source.getEntity() instanceof Sontaran s && s.ownerId() == null) {
            return false;
        }
        health -= amount;
        playSound(net.minecraft.sounds.SoundEvents.ANVIL_LAND, 0.5f, 1.5f);
        ((ServerLevel) level()).sendParticles(ParticleTypes.CRIT, getX(), getY(0.6), getZ(), 12, 1, 1, 1, 0.1);
        if (source.getEntity() instanceof LivingEntity by) { // its crew defends it
            level().getEntitiesOfClass(Sontaran.class, getBoundingBox().inflate(GUARDED * 2),
                    s -> s.squadId().equals(squad) && s.getTarget() == null && s.canAttack(by)).forEach(s -> s.setTarget(by));
        }
        if (health <= 0) {
            wreck((ServerLevel) level(), null);
        }
        return true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        State state = state();
        if (state == State.FALLING || state == State.OPENING || state == State.WRECK) {
            return InteractionResult.PASS;
        }
        if (level() instanceof ServerLevel level) {
            boolean guarded = !level.getEntitiesOfClass(Sontaran.class, getBoundingBox().inflate(GUARDED),
                    s -> s.isAlive() && !s.isStunned() && s.ownerId() == null).isEmpty();
            if (guarded && !player.isCreative()) {
                player.displayClientMessage(Component.translatable("tardis_rb.sontaran.sphere.guarded"), true);
            } else {
                wreck(level, player);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Silences it for good and gives up what is aboard. */
    private void wreck(ServerLevel level, Player by) {
        boolean calling = state() != State.QUIET;
        become(State.WRECK);
        playSound(Sontarans.VENT.get(), 2f, 0.6f);
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY(0.5), getZ(), 4, 1, 1, 1, 0);
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, position())
                .create(LootContextParamSets.CHEST);
        Vec3 out = ahead().scale(2.2);
        level.getServer().reloadableRegistries().getLootTable(LOOT).getRandomItems(params).forEach(stack -> {
            var item = spawnAtLocation(stack, 0.8f);
            if (item != null) {
                item.setPos(item.position().add(out));
            }
        });
        if (by != null) {
            by.displayClientMessage(Component.translatable("tardis_rb.sontaran.sphere.shut_down"), true);
        }
        if (calling && enlisted && reportTicks > 0) {
            Campaign.of(level).silenced(level);
        }
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean canBeCollidedWith() {
        return state() != State.FALLING && !isRemoved();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256 * 256;
    }

    // ---------------------------------------------------------------- saving

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(STATE, (byte) net.minecraft.util.Mth.clamp(tag.getByte("state"), 0, State.values().length - 1));
        health = tag.contains("health") ? tag.getFloat("health") : health;
        stateTicks = tag.getInt("stateTicks");
        reportTicks = tag.getInt("reportTicks");
        called = tag.getInt("called");
        enlisted = tag.getBoolean("enlisted");
        emitter = tag.getBoolean("emitter");
        vat = tag.getInt("vat");
        general = tag.getBoolean("general");
        if (tag.hasUUID("squad")) {
            squad = tag.getUUID("squad");
        }
        crew = ResourceLocation.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("crew")).result().orElse(List.of());
        beamed = SQUADS.parse(NbtOps.INSTANCE, tag.get("beamed")).result().orElse(List.of());
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putByte("state", entityData.get(STATE));
        tag.putFloat("health", health);
        tag.putInt("stateTicks", stateTicks);
        tag.putInt("reportTicks", reportTicks);
        tag.putInt("called", called);
        tag.putBoolean("enlisted", enlisted);
        tag.putBoolean("emitter", emitter);
        tag.putInt("vat", vat);
        tag.putBoolean("general", general);
        tag.putUUID("squad", squad);
        ResourceLocation.CODEC.listOf().encodeStart(NbtOps.INSTANCE, crew).ifSuccess(t -> tag.put("crew", t));
        SQUADS.encodeStart(NbtOps.INSTANCE, beamed).ifSuccess(t -> tag.put("beamed", t));
    }
}
