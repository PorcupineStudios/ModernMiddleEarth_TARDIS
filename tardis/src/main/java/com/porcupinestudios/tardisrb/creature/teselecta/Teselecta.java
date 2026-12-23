package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The Teselecta (docs/plans/teselecta.md): a person-sized ship whose skin of tiles copies any creature it has scanned.
 * It is flown by an officer crew on a {@link Mission}, by a player sitting in it, or by nobody. Its interior is its
 * {@link Fleet.Vessel}'s. Its shape is an ordinary {@link Disguise}, so mobs believe it; only its own machinery is here.
 */
public class Teselecta extends PathfinderMob {
    /** How its shape change is drawn (client {@code TileFlip}). */
    public static final ResourceLocation TILES = TardisRB.id("tiles");

    /** Who has the machine. */
    public enum Crew {
        /** Officers of the Justice Department, on a mission. */
        JUSTICE,
        /** A player's own. */
        OWNED,
        /** Nobody: beaten and left, for whoever mends it. */
        ADRIFT
    }

    /** What an owned machine does with nobody at the controls. */
    public enum Autopilot {
        STAND, FOLLOW, WANDER;

        public Autopilot next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    private static final EntityDataAccessor<Integer> POWER =
            SynchedEntityData.defineId(Teselecta.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> OFFLINE =
            SynchedEntityData.defineId(Teselecta.class, EntityDataSerializers.BOOLEAN);
    /** The entity the beam is on, 0 when it is off. */
    private static final EntityDataAccessor<Integer> BEAM =
            SynchedEntityData.defineId(Teselecta.class, EntityDataSerializers.INT);
    /** The entity being scanned or shrunk, 0 when none. */
    private static final EntityDataAccessor<Integer> SCAN =
            SynchedEntityData.defineId(Teselecta.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> CREW =
            SynchedEntityData.defineId(Teselecta.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> AUTOPILOT =
            SynchedEntityData.defineId(Teselecta.class, EntityDataSerializers.BYTE);

    /** Client: whether the pilot holds jump (set by {@code client/TeselectaClient}). */
    public static boolean jumpHeld;

    private double powerDebt;
    private int scanTicks;
    private int beamTicks;
    /** What the crew adds to the reactor, worked out once a second. */
    private double crewPower;
    private long beamAskedUntil;
    @Nullable
    private UUID vessel;
    private final List<Disguise> shapes = new ArrayList<>();
    private int lastShape = -1;
    @Nullable
    private Mission mission;
    private final Controls controls = new Controls(this);

    public Teselecta(EntityType<? extends Teselecta> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 120).add(Attributes.ARMOR, 12)
                .add(Attributes.MOVEMENT_SPEED, 0.26).add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8).add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(POWER, 0);
        builder.define(OFFLINE, false);
        builder.define(BEAM, 0);
        builder.define(SCAN, 0);
        builder.define(CREW, (byte) Crew.OWNED.ordinal());
        builder.define(AUTOPILOT, (byte) Autopilot.STAND.ordinal());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new Mission.MissionGoal(this));
        goalSelector.addGoal(3, new AutopilotGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8) {
            @Override
            public boolean canUse() {
                return aiFree() && super.canUse();
            }
        });
        goalSelector.addGoal(9, new RandomLookAroundGoal(this) {
            @Override
            public boolean canUse() {
                return aiFree() && super.canUse();
            }
        });
    }

    /** Whether its own machinery (not a pilot) may move it. */
    boolean aiFree() {
        return !offline() && !isVehicle() && !controls.engaged();
    }

    /** Puts the tuned numbers on; called when it joins a world, so a changed file reaches old machines too. */
    void tune() {
        TeselectaTuning.Hull h = TeselectaTuning.get().hull();
        base(Attributes.MAX_HEALTH, h.health());
        base(Attributes.ARMOR, h.armor());
        base(Attributes.MOVEMENT_SPEED, h.speed());
        base(Attributes.ATTACK_DAMAGE, h.damage());
    }

    private void base(net.minecraft.core.Holder<Attribute> attribute, double value) {
        AttributeInstance a = getAttribute(attribute);
        if (a != null) {
            a.setBaseValue(value);
        }
    }

    Controls controls() {
        return controls;
    }

    /** Whoever's orders it carries out: its pilot, or whoever works it from the bridge. */
    @Nullable
    LivingEntity commander() {
        LivingEntity pilot = getControllingPassenger();
        return pilot != null || level().isClientSide ? pilot : controls.operator();
    }

    /** Off the ground, or up through water. */
    void hop() {
        if (isInWater()) {
            setDeltaMovement(getDeltaMovement().add(0, 0.3, 0));
        } else if (onGround()) {
            jumpFromGround();
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (!level().isClientSide && controls.walking()) {
            TeselectaTuning.Hull h = TeselectaTuning.get().hull();
            double speed = getAttributeValue(Attributes.MOVEMENT_SPEED) * (controls.running() ? h.sprint() : 1);
            setSpeed((float) (power() <= 0 && !free(commander()) ? speed * 0.3 : speed) * 0.55F);
            super.travel(controls.input());
        } else {
            super.travel(input);
        }
    }

    // ---- state

    public int power() {
        return entityData.get(POWER);
    }

    public void setPower(int power) {
        entityData.set(POWER, Math.clamp(power, 0, TeselectaTuning.get().power().max()));
    }

    /** Uses or (negative) gains a part of a unit a tick. */
    private void drain(double units) {
        powerDebt += units;
        int whole = (int) powerDebt;
        if (whole != 0) {
            powerDebt -= whole;
            setPower(power() - whole);
        }
    }

    /** What is left of a cost or a time after the crew's savings on it. */
    private double without(String saving) {
        return Math.clamp(1 - vessel().gives(saving), 0.1, 1);
    }

    public boolean offline() {
        return entityData.get(OFFLINE);
    }

    public Crew crew() {
        return Crew.values()[entityData.get(CREW)];
    }

    public void setCrew(Crew crew) {
        entityData.set(CREW, (byte) crew.ordinal());
    }

    public Autopilot autopilot() {
        return Autopilot.values()[entityData.get(AUTOPILOT)];
    }

    public void setAutopilot(Autopilot autopilot) {
        entityData.set(AUTOPILOT, (byte) autopilot.ordinal());
        getNavigation().stop();
    }

    /** What the beam is on. Both sides. */
    @Nullable
    public Entity beamTarget() {
        int id = entityData.get(BEAM);
        return id == 0 ? null : level().getEntity(id);
    }

    @Nullable
    public Entity scanTarget() {
        int id = entityData.get(SCAN);
        return id == 0 ? null : level().getEntity(id);
    }

    /** How damaged the skin is, 0 (sound) to 1: tiles misfire. */
    public float glitch() {
        double below = TeselectaTuning.get().hull().glitchBelow();
        double share = getHealth() / getMaxHealth();
        return offline() ? 1 : below <= 0 ? 0 : (float) Math.clamp((below - share) / below, 0, 1);
    }

    @Nullable
    public Mission mission() {
        return mission;
    }

    public void setMission(@Nullable Mission mission) {
        this.mission = mission;
        getNavigation().stop();
        stopBeam();
    }

    /** Its place in the fleet: the interior, its captain and who may board. Made on first use. Server only. */
    public Fleet.Vessel vessel() {
        Fleet fleet = Fleet.get(getServer());
        Fleet.Vessel v = vessel == null ? null : fleet.byId(vessel);
        if (v == null) {
            v = fleet.create();
            vessel = v.id();
        }
        v.track(this);
        return v;
    }

    /** Whether {@code player} may use it: its captain, someone given a wristband for it, or anyone in creative. */
    public boolean allows(Player player) {
        return player.isCreative() || vessel().allows(player.getUUID());
    }

    /** Whether using power costs {@code user} nothing (creative). */
    static boolean free(@Nullable LivingEntity user) {
        return user instanceof Player p && p.isCreative();
    }

    /** Takes {@code units} if it has them. */
    boolean spend(int units, @Nullable LivingEntity user) {
        if (free(user)) {
            return true;
        }
        if (power() < units) {
            if (user instanceof Player p) {
                p.displayClientMessage(Component.translatable("teselecta.no_power"), true);
            }
            return false;
        }
        setPower(power() - units);
        return true;
    }

    // ---- shapes

    public List<Disguise> shapes() {
        return List.copyOf(shapes);
    }

    /** Whether something of this look could be copied by a machine this size. */
    public boolean fits(Disguise d) {
        TeselectaTuning.Shape t = TeselectaTuning.get().shape();
        EntityDimensions size = Disguises.size(level(), d);
        return size.width() <= t.maxWidth() && size.height() <= t.maxHeight() && size.height() >= t.minHeight();
    }

    /** Keeps a shape in memory (the oldest goes when it is full) and returns its place. */
    public int remember(Disguise d) {
        Disguise plain = d.withStyle(TILES);
        for (int i = 0; i < shapes.size(); i++) {
            if (shapes.get(i).sameLook(plain)) {
                lastShape = i;
                return i;
            }
        }
        while (shapes.size() >= Math.max(1, TeselectaTuning.get().shape().memory())) {
            shapes.removeFirst();
        }
        shapes.add(plain);
        lastShape = shapes.size() - 1;
        return lastShape;
    }

    public void forget(int index) {
        if (index >= 0 && index < shapes.size()) {
            shapes.remove(index);
            lastShape = Math.min(lastShape, shapes.size() - 1);
        }
    }

    /** Turns into {@code d}, or back into itself ({@link Disguise#NONE}); false if it can't. */
    public boolean shift(Disguise d, @Nullable LivingEntity by) {
        if (offline() || Disguises.get(this).sameLook(d)) {
            return false;
        }
        if (!d.isNone() && !fits(d)) {
            tell(by, "teselecta.wrong_size");
            return false;
        }
        if (!d.isNone() && !spend((int) (TeselectaTuning.get().power().shift() * without(TeselectaTuning.Post.SHIFT)), by)) {
            return false;
        }
        Disguises.apply(this, d.isNone() ? d : d.withStyle(TILES));
        playSound(TeselectaSounds.TILES.get(), 0.9F, 0.95F + random.nextFloat() * 0.1F);
        return true;
    }

    /** Into the shape at {@code index} of its memory; -1: its own form. */
    public void shiftTo(int index, @Nullable LivingEntity by) {
        if (index < 0) {
            shift(Disguise.NONE, by);
        } else if (index < shapes.size() && shift(shapes.get(index), by)) {
            lastShape = index;
        }
    }

    /** The quick change: into the last shape scanned or worn, or out of the one it has on. */
    public void toggleShape(@Nullable LivingEntity by) {
        if (Disguises.isDisguised(this)) {
            shift(Disguise.NONE, by);
        } else if (lastShape >= 0 && lastShape < shapes.size()) {
            shiftTo(lastShape, by);
        } else {
            tell(by, "teselecta.no_shapes");
        }
    }

    static void tell(@Nullable LivingEntity who, String key, Object... args) {
        if (who instanceof Player p) {
            p.displayClientMessage(Component.translatable(key, args), true);
        }
    }

    // ---- scanning, the beam, the miniaturiser

    /** What the pilot looks at, nearest first, up to {@code range}; blocks in the way hide it. */
    @Nullable
    public LivingEntity aimed(LivingEntity pilot, double range) {
        Vec3 from = pilot.getEyePosition();
        Vec3 to = from.add(pilot.getViewVector(1).scale(range));
        var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(level(), pilot, from, to,
                getBoundingBox().expandTowards(to.subtract(from)).inflate(1),
                e -> e instanceof LivingEntity && e != this && e.isPickable() && !hasPassenger(e)
                        && !e.isSpectator(), 0.3F);
        return hit != null && hit.getEntity() instanceof LivingEntity l && hasLineOfSight(l) ? l : null;
    }

    public void startScan(LivingEntity target, @Nullable LivingEntity by) {
        if (offline() || !spend(TeselectaTuning.get().power().scan(), by)) {
            return;
        }
        entityData.set(SCAN, target.getId());
        scanTicks = 0;
        playSound(TeselectaSounds.SCAN.get(), 0.7F, 1);
    }

    private void tickScan() {
        Entity e = scanTarget();
        if (entityData.get(SCAN) == 0) {
            return;
        }
        if (e != null && Fleet.isShrinking(e)) {
            return; // the miniaturiser has it: Fleet lets go when it is done
        }
        if (!(e instanceof LivingEntity target) || !target.isAlive() || offline() || !hasLineOfSight(target)
                || distanceTo(target) > TeselectaTuning.get().shape().scanRange() * 1.25) {
            entityData.set(SCAN, 0);
            return;
        }
        if (++scanTicks < TeselectaTuning.get().shape().scanTicks() * without(TeselectaTuning.Post.SCAN)) {
            return;
        }
        entityData.set(SCAN, 0);
        boolean copied = Disguises.of(target).filter(this::fits).map(d -> {
            remember(d);
            return true;
        }).orElse(false);
        if (commander() instanceof ServerPlayer pilot) {
            TeselectaNet.sendReadout(pilot, Justice.readout(target, copied));
        }
    }

    void setScanTarget(@Nullable Entity e) {
        entityData.set(SCAN, e == null ? 0 : e.getId());
    }

    /** Keeps the beam on {@code target} for the next few ticks; ask again to hold it. */
    public void beam(LivingEntity target) {
        if (!canBeam(target)) {
            stopBeam();
            return;
        }
        if (entityData.get(BEAM) != target.getId()) {
            entityData.set(BEAM, target.getId());
            beamTicks = 0;
            playSound(TeselectaSounds.BEAM_START.get(), 1, 1);
        }
        beamAskedUntil = level().getGameTime() + 6;
    }

    public boolean canBeam(LivingEntity target) {
        return !offline() && target.isAlive() && target != this && !hasPassenger(target)
                && distanceTo(target) <= TeselectaTuning.get().weapons().beamRange() && hasLineOfSight(target)
                && mayHarm(target);
    }

    /** A pilot's weapons keep to the server's player-against-player rule, as their sword would. */
    boolean mayHarm(LivingEntity target) {
        return !(commander() instanceof Player pilot && target instanceof Player other)
                || pilot.canHarmPlayer(other);
    }

    public void stopBeam() {
        if (entityData.get(BEAM) != 0) {
            entityData.set(BEAM, 0);
        }
    }

    private void tickBeam() {
        if (entityData.get(BEAM) == 0) {
            return;
        }
        TeselectaTuning t = TeselectaTuning.get();
        LivingEntity pilot = commander();
        if (!(beamTarget() instanceof LivingEntity target) || level().getGameTime() > beamAskedUntil
                || !canBeam(target) || !free(pilot) && power() <= 0) {
            stopBeam();
            return;
        }
        if (!free(pilot)) {
            drain(t.power().beam() * without(TeselectaTuning.Post.BEAM));
        }
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 15, 3, false, false), this);
        if (beamTicks++ % Math.max(1, t.weapons().beamEvery()) == 0) {
            target.hurt(TeselectaContent.hell(level(), this, pilot), (float) t.weapons().beamDamage());
            playSound(TeselectaSounds.BEAM.get(), 1, 0.97F + random.nextFloat() * 0.06F);
        }
    }

    public void miniaturise(LivingEntity target, @Nullable LivingEntity by) {
        TeselectaTuning t = TeselectaTuning.get();
        if (offline() || scanTarget() != null || Fleet.isShrinking(target)) {
            return;
        }
        if (distanceTo(target) > t.weapons().shrinkRange() || !hasLineOfSight(target) || !mayHarm(target)) {
            tell(by, "teselecta.out_of_reach");
            return;
        }
        if (!Fleet.canShrink(target)) {
            tell(by, "teselecta.cannot_shrink");
            return;
        }
        if (spend(t.power().miniaturise(), by)) {
            setScanTarget(target);
            Fleet.shrink(this, target);
            playSound(TeselectaSounds.SHRINK.get(), 1, 1);
        }
    }

    /** Speaks in the voice of what it looks like. */
    public void speak() {
        if (!offline()) {
            playAmbientSound();
        }
    }

    // ---- being a machine

    @Override
    public void tick() {
        if (!level().isClientSide) {
            controls.tick();
            controls.face();
        }
        super.tick();
        if (level().isClientSide) {
            clientTick();
            return;
        }
        controls.face();
        if (tickCount % 20 == 1) {
            Fleet.Vessel v = vessel(); // where it is, for whoever is inside
            crewPower = v.gives(TeselectaTuning.Post.POWER);
            double mend = v.gives(TeselectaTuning.Post.MEND);
            if (mend > 0 && !offline() && getHealth() < getMaxHealth()) {
                heal((float) mend);
            }
        }
        tickScan();
        tickBeam();
        TeselectaTuning.Power p = TeselectaTuning.get().power();
        LivingEntity pilot = commander();
        boolean still = getDeltaMovement().horizontalDistanceSqr() < 1.0E-4;
        if (still && level().isDay() && level().canSeeSky(blockPosition().above())) {
            drain(-p.daylight());
        }
        drain(-p.reactor() - crewPower);
        if (pilot != null && !free(pilot) && !still) {
            drain(p.piloted());
        }
        for (Entity e : getPassengers()) {
            e.setAirSupply(e.getMaxAirSupply());
            e.clearFire();
            e.resetFallDistance();
        }
        if (power() <= 0 && !free(pilot) && Disguises.isDisguised(this) && crew() != Crew.JUSTICE) {
            Disguises.clear(this);
            tell(pilot, "teselecta.no_power");
        }
        if (offline() && getFirstPassenger() != null) {
            ejectPassengers();
        }
    }

    private void clientTick() {
        if (offline() ? random.nextInt(12) == 0 : random.nextFloat() < glitch() * 0.15F) {
            level().addParticle(ParticleTypes.ELECTRIC_SPARK, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.02,
                    0);
        }
        if (offline() && random.nextInt(6) == 0) {
            level().addParticle(ParticleTypes.SMOKE, getRandomX(0.4), getY(0.9), getRandomZ(0.4), 0, 0.04, 0);
        }
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || offline();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() != null && hasPassenger(source.getEntity())) {
            return false; // the pilot's own sweep
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && mission != null && source.getEntity() instanceof LivingEntity attacker) {
            mission.attacked(this, attacker);
        }
        return hurt;
    }

    /** It doesn't die the first time: it shuts down, and can be mended. */
    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && !offline() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            shutDown();
            return;
        }
        if (!level().isClientSide) {
            Fleet.get(getServer()).evacuate(vessel(), Component.translatable("teselecta.breaking_up"));
            Fleet.get(getServer()).retire(vessel());
        }
        super.die(source);
    }

    /** The hull is gone: the shape drops, the pilot and any officers are out, and it stands dead until mended. */
    public void shutDown() {
        setHealth((float) Math.min(getMaxHealth(), TeselectaTuning.get().hull().offlineHealth()));
        entityData.set(OFFLINE, true);
        stopBeam();
        entityData.set(SCAN, 0);
        Disguises.clear(this);
        getNavigation().stop();
        ejectPassengers();
        playSound(TeselectaSounds.STOP.get(), 1.5F, 1);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY(0.6), getZ(), 25, 0.3, 0.6, 0.3, 0.02);
        }
        if (crew() == Crew.JUSTICE) {
            Fleet.get(getServer()).evacuate(vessel(), Component.translatable("teselecta.evacuate"));
            setCrew(Crew.ADRIFT);
            setMission(null);
        }
    }

    /** Starts a mended machine; one that was adrift is now whoever's who did it. */
    void restart(@Nullable Player by) {
        entityData.set(OFFLINE, false);
        playSound(TeselectaSounds.START.get(), 1.2F, 1);
        if (crew() == Crew.ADRIFT) {
            claim(by);
            tell(by, "teselecta.claimed");
        }
    }

    /** Makes it {@code captain}'s own. */
    public void claim(@Nullable Player captain) {
        setCrew(Crew.OWNED);
        setMission(null);
        if (captain != null) {
            vessel().setCaptain(captain.getUUID());
            Fleet.get(getServer()).setDirty();
        }
    }

    /** Mends or fuels it with what the player holds; false when that does neither. */
    private boolean service(Player player, ItemStack held) {
        TeselectaTuning t = TeselectaTuning.get();
        double mends = t.repairs(held);
        int fuel = t.fuels(held);
        if (mends > 0 && getHealth() < getMaxHealth()) {
            heal((float) mends);
            playSound(SoundEvents.IRON_GOLEM_REPAIR, 1, 1.1F + random.nextFloat() * 0.2F);
        } else if (fuel > 0 && power() < t.power().max()) {
            setPower(power() + fuel);
            playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.7F, 1.4F);
        } else {
            return false;
        }
        held.consume(1, player);
        if (offline() && getHealth() >= getMaxHealth() * t.hull().rebootAt() && power() >= t.power().rebootAt()) {
            restart(player);
        } else {
            status(player);
        }
        return true;
    }

    private void status(Player player) {
        TeselectaTuning t = TeselectaTuning.get();
        if (offline()) {
            tell(player, "teselecta.offline", Math.round(100 * getHealth() / getMaxHealth()),
                    Math.round(100 * t.hull().rebootAt()), power(), t.power().rebootAt());
        } else {
            tell(player, "teselecta.status", Math.round(100 * getHealth() / getMaxHealth()),
                    Math.round(100F * power() / t.power().max()));
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide) {
            return InteractionResult.CONSUME;
        }
        ItemStack held = player.getItemInHand(hand);
        boolean theirs = crew() != Crew.JUSTICE && (crew() == Crew.ADRIFT || allows(player));
        if (theirs && service(player, held)) {
            return InteractionResult.SUCCESS;
        }
        if (offline()) {
            status(player);
            return InteractionResult.SUCCESS;
        }
        if (mission != null && mission.greeted(this, player)) {
            return InteractionResult.SUCCESS;
        }
        if (!(theirs || player.isCreative()) || isVehicle()) {
            return InteractionResult.PASS; // it gives nothing away
        }
        if (player.isSecondaryUseActive() || !player.isCreative() && !Conn.whole(vessel())) {
            Fleet.get(getServer()).beamAboard(player, this);
        } else if (!TractorBeam.in(this, player, 1, () -> board(player))) {
            board(player);
        }
        return InteractionResult.SUCCESS;
    }

    // ---- the pilot

    /** Seats {@code player} at the controls. */
    public boolean board(Player player) {
        if (offline() || isVehicle() || !player.startRiding(this, true)) {
            return false;
        }
        getNavigation().stop();
        for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(48),
                m -> m.getTarget() == player)) {
            mob.setTarget(null); // they lose them from sight
        }
        tell(player, "teselecta.boarded");
        return true;
    }

    @Override
    @Nullable
    public LivingEntity getControllingPassenger() {
        return !offline() && getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override
    public boolean canSprint() {
        return true;
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
        return new Vec3(player.xxa * 0.8, 0, player.zza < 0 ? player.zza * 0.6 : player.zza);
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        TeselectaTuning.Hull h = TeselectaTuning.get().hull();
        double speed = getAttributeValue(Attributes.MOVEMENT_SPEED) * (player.isSprinting() ? h.sprint() : 1);
        return (float) (power() <= 0 && !player.isCreative() ? speed * 0.3 : speed) * 0.55F;
    }

    @Override
    protected void tickRidden(Player player, Vec3 travel) {
        super.tickRidden(player, travel);
        setRot(player.getYRot(), player.getXRot());
        yRotO = yBodyRot = yHeadRot = getYRot();
        if (isControlledByLocalInstance() && level().isClientSide && jumpHeld) {
            if (isInWater()) {
                setDeltaMovement(getDeltaMovement().add(0, 0.05, 0));
            } else if (onGround()) {
                jumpFromGround();
            }
        }
    }

    /** The pilot's eyes are the machine's. */
    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        if (hasPassenger(passenger)) {
            move.accept(passenger, getX(), getY() + getEyeHeight() - passenger.getEyeHeight(), getZ());
        }
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public boolean dismountsUnderwater() {
        return false;
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!level().isClientSide) {
            stopBeam();
            if (passenger instanceof ServerPlayer pilot) {
                Fleet.get(getServer()).leftControls(pilot, this);
            }
        }
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        float over = distance - 10;
        return over > 0 && hurt(source, over * multiplier);
    }

    // ---- ordinary creature things it isn't

    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        return null;
    }

    /** It gives its shape's sounds only when told to ({@link #speak}): a tell. */
    @Override
    public int getAmbientSoundInterval() {
        return Integer.MAX_VALUE / 2;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ---- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("power", power());
        tag.putBoolean("offline", offline());
        tag.putString("crew", crew().name());
        tag.putString("autopilot", autopilot().name());
        tag.putInt("last_shape", lastShape);
        if (vessel != null) {
            tag.putUUID("vessel", vessel);
        }
        if (mission != null) {
            tag.put("mission", mission.save());
        }
        var ops = registryAccess().createSerializationContext(NbtOps.INSTANCE);
        ListTag list = new ListTag();
        shapes.forEach(d -> Disguise.CODEC.encodeStart(ops, d).ifSuccess(list::add));
        tag.put("shapes", list);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setPower(tag.getInt("power"));
        entityData.set(OFFLINE, tag.getBoolean("offline"));
        setCrew(named(Crew.values(), tag.getString("crew"), Crew.OWNED));
        entityData.set(AUTOPILOT,
                (byte) named(Autopilot.values(), tag.getString("autopilot"), Autopilot.STAND).ordinal());
        lastShape = tag.contains("last_shape") ? tag.getInt("last_shape") : -1;
        vessel = tag.hasUUID("vessel") ? tag.getUUID("vessel") : null;
        mission = tag.contains("mission") ? Mission.load(tag.getCompound("mission")) : null;
        var ops = registryAccess().createSerializationContext(NbtOps.INSTANCE);
        shapes.clear();
        for (Tag t : tag.getList("shapes", Tag.TAG_COMPOUND)) {
            Disguise.CODEC.parse(ops, t).ifSuccess(shapes::add);
        }
    }

    private static <E extends Enum<E>> E named(E[] values, String name, E fallback) {
        for (E v : values) {
            if (v.name().equals(name)) {
                return v;
            }
        }
        return fallback;
    }

    /** The captain's player, if they are on. */
    Optional<ServerPlayer> captain() {
        UUID c = vessel().captain();
        return c == null ? Optional.empty() : Optional.ofNullable(getServer().getPlayerList().getPlayer(c));
    }
}
