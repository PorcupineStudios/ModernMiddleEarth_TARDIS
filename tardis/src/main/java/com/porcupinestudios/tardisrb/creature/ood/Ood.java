package com.porcupinestudios.tardisrb.creature.ood;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.ood.task.OodOrder;
import com.porcupinestudios.tardisrb.creature.ood.task.OodTask;
import com.porcupinestudios.tardisrb.progression.Overrides;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * An Ood (docs/plans/ood.md). What it is ({@link Condition}, {@link OodRole}) and what it was told ({@link OodOrder})
 * are its own; how it feels comes from the song it shares with the others ({@link OodSong}), looked at once a second.
 */
public class Ood extends PathfinderMob {
    private static final EntityDataAccessor<Integer> CONDITION =
            SynchedEntityData.defineId(Ood.class, EntityDataSerializers.INT);
    /** The eye colour of the will that has it, or -1. */
    private static final EntityDataAccessor<Integer> EYES =
            SynchedEntityData.defineId(Ood.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> LOOK =
            SynchedEntityData.defineId(Ood.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> GREAT_BRAIN =
            SynchedEntityData.defineId(Ood.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SINGING =
            SynchedEntityData.defineId(Ood.class, EntityDataSerializers.BOOLEAN);

    private static final String[] LETTERS = {"Alpha", "Beta", "Gamma", "Delta", "Epsilon", "Zeta", "Eta", "Theta", "Iota",
        "Kappa", "Lambda", "Omicron", "Rho", "Tau", "Phi", "Chi", "Psi", "Omega"};
    /** Marks the Ood's own voice lines: {@code ood.tardis_rb.say.<mood>.<n>}, n from 1 to this. */
    static final int LINES = 4;

    private final SimpleContainer carried = new SimpleContainer(9);
    private ResourceLocation role = OodData.WORKER;
    private Optional<ResourceLocation> influence = Optional.empty();
    private Optional<ResourceLocation> order = Optional.empty();
    @Nullable
    private UUID boss;
    @Nullable
    private BlockPos anchor;
    /** The day it last ate from a player's hand. */
    private long fed = -1;
    @Nullable
    private OodTask.Work work;
    /** Its place in a communion's ring, while one is held. */
    @Nullable
    private Vec3 ring;

    public Ood(EntityType<? extends Ood> type, Level level) {
        super(type, level);
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
        }
        xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.ATTACK_DAMAGE, 3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(CONDITION, Condition.WILD.ordinal());
        b.define(EYES, -1);
        b.define(LOOK, "");
        b.define(GREAT_BRAIN, false);
        b.define(SINGING, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        goalSelector.addGoal(2, new RingGoal());
        goalSelector.addGoal(3, new HuntGoal());
        goalSelector.addGoal(4, new PanicGoal(this, 1.3) {
            @Override
            protected boolean shouldPanic() {
                return !possessed() && super.shouldPanic();
            }
        });
        goalSelector.addGoal(5, new WorkGoal());
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8, 0.002f) {
            @Override
            public boolean canUse() {
                return condition() != Condition.CAPTIVE && super.canUse(); // captives stand where they were left
            }
        });
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                this::preys));
    }

    // ---- what it is

    public Condition condition() {
        return Condition.byId(entityData.get(CONDITION));
    }

    public void setCondition(Condition c) {
        entityData.set(CONDITION, c.ordinal());
        if (c != Condition.CAPTIVE && order.flatMap(this::orderDef).map(o -> !o.conditions().contains(c)).orElse(false)) {
            forgetOrder();
        }
        refresh();
    }

    public ResourceLocation role() {
        return role;
    }

    public void setRole(ResourceLocation id) {
        role = id;
        refresh();
        setHealth(getMaxHealth());
    }

    /** Puts the role's data on the body: look, size, health. Data can change under it, so it is redone on load. */
    private void refresh() {
        if (level().isClientSide) {
            return;
        }
        OodRole r = OodData.role(role).or(() -> OodData.role(OodData.WORKER)).orElse(null);
        if (r != null) {
            entityData.set(LOOK, r.look(condition()));
            entityData.set(GREAT_BRAIN, r.greatBrain());
            getAttribute(Attributes.SCALE).setBaseValue(r.scale());
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(r.health());
        }
    }

    public String look() {
        return entityData.get(LOOK);
    }

    public boolean greatBrain() {
        return entityData.get(GREAT_BRAIN);
    }

    public boolean dreams() {
        return OodData.role(role).map(OodRole::dreams).orElse(false);
    }

    @Override
    protected Component getTypeName() {
        long id = getUUID().getLeastSignificantBits();
        if (!level().isClientSide) {
            List<String> names = OodData.role(role).map(OodRole::names).orElse(List.of());
            if (!names.isEmpty()) {
                return Component.translatable("ood.tardis_rb.named", names.get((int) Math.floorMod(id, names.size())));
            }
        }
        // a captive's designation ("Ood Delta 50"), worked out from its UUID so nothing is kept
        return condition() == Condition.CAPTIVE ? Component.translatable("ood.tardis_rb.named",
                LETTERS[(int) Math.floorMod(id, LETTERS.length)] + " " + (1 + Math.floorMod(id / 31, 99)))
                : super.getTypeName();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType type,
            @Nullable SpawnGroupData group) {
        setRole(OodData.rollRole(level.getRandom()));
        return super.finalizeSpawn(level, difficulty, type, group);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ---- the will that has it

    public boolean possessed() {
        return entityData.get(EYES) >= 0;
    }

    /** The eyes' colour while something else looks out of them, or -1. */
    public int eyes() {
        return entityData.get(EYES);
    }

    public Optional<ResourceLocation> influence() {
        return influence;
    }

    /** Hands it over to a will. It drops what it was doing; its order comes back when the will lets go. */
    public void possess(ResourceLocation id) {
        Influence def = OodData.influence(id).orElse(null);
        if (def == null || influence.equals(Optional.of(id))) {
            return;
        }
        influence = Optional.of(id);
        entityData.set(EYES, def.eyes());
        stopWork();
        sing(false);
        ring = null;
        playSound(OodContent.RED_EYE.get(), 1, 1);
        say(def.lines(), 16);
    }

    public void release() {
        influence = Optional.empty();
        entityData.set(EYES, -1);
        setTarget(null);
        setAggressive(false);
    }

    private boolean preys(LivingEntity e) {
        Influence def = influence.flatMap(OodData::influence).orElse(null);
        if (def == null || e instanceof Ood) {
            return false;
        }
        if (e instanceof Player p) {
            return !(def.sparesKin() && OodSong.standing((ServerLevel) level(), p) == Standing.KIN);
        }
        return e.getType().is(OodContent.PREY);
    }

    /** Once a second: does something get into its mind, or let it go? */
    private void listen(ServerLevel level) {
        BlockPos pos = blockPosition();
        OodTuning.Field f = OodData.tuning().field();
        boolean damped = OodSong.damped(level, pos);
        double felt = damped ? 0 : OodSong.pent(level, pos);
        if (influence.isPresent()) {
            Influence def = OodData.influence(influence.get()).orElse(null);
            boolean held = def != null && !damped && (def.grief() ? felt >= f.calm()
                    : def.reach().map(r -> r.covers(this)).orElse(false));
            if (!held) {
                release();
                return;
            }
            if (random.nextFloat() < 0.05f) {
                say(def.lines(), 16);
            }
            if (def.spreads() > 0) {
                for (Ood o : level.getEntitiesOfClass(Ood.class, getBoundingBox().inflate(OodData.tuning().rage()
                        .spread()), o -> o != this && !o.possessed())) {
                    if (random.nextDouble() < def.spreads() && o.open(level, def, f)) {
                        o.possess(influence.get());
                    }
                }
            }
            return;
        }
        if (damped) {
            return;
        }
        for (var e : OodData.sorted(OodData.INFLUENCES)) {
            Influence def = e.getValue();
            boolean taken = def.grief() ? open(level, def, f) && random.nextFloat() < 0.35f
                    : open(level, def, f) && def.reach().map(r -> random.nextDouble() < r.chance()).orElse(false);
            if (taken) {
                possess(e.getKey());
                return;
            }
        }
        if (felt >= f.uneasy() && random.nextFloat() < 0.04f) {
            say("uneasy", 10);
        }
    }

    /**
     * Whether this will could take it here and now. Free minds hold out against grief until it is overwhelming, and
     * nothing gets into a mind the others in a ring are holding.
     */
    private boolean open(ServerLevel level, Influence def, OodTuning.Field f) {
        if (ring != null || OodSong.damped(level, blockPosition())) {
            return false;
        }
        return def.grief() ? OodSong.pent(level, blockPosition())
                >= (condition() == Condition.CAPTIVE ? f.redEye() : f.psychic())
                : def.reach().map(r -> r.covers(this)).orElse(false);
    }

    // ---- orders

    /** Why this player can't have it do that, or empty. */
    public Optional<Component> refuses(ServerPlayer player, ResourceLocation id) {
        OodOrder def = OodData.ORDERS.entries().get(id);
        if (def == null || !def.conditions().contains(condition())) {
            return Optional.of(Component.translatable("ood.tardis_rb.cannot"));
        }
        if (possessed()) {
            return Optional.of(Component.translatable("ood.tardis_rb.not_itself"));
        }
        if (condition() == Condition.CAPTIVE || Overrides.creative(Optional.of(player))
                || OodSong.standing((ServerLevel) level(), player).atLeast(def.standing())) {
            return Optional.empty();
        }
        return Optional.of(Component.translatable("ood.tardis_rb.wont." + def.standing().getSerializedName()));
    }

    /** Tells it to do something. A captive must, and it is one more grief; a free one does it for a friend. */
    public Optional<Component> command(ServerPlayer player, ResourceLocation id) {
        Optional<Component> no = refuses(player, id);
        if (no.isPresent()) {
            return no;
        }
        stopWork();
        order = Optional.of(id);
        boss = player.getUUID();
        anchor = blockPosition();
        if (condition() == Condition.CAPTIVE) {
            ServerLevel level = (ServerLevel) level();
            OodSong.grieve(level, blockPosition(), OodData.tuning().grief().order()
                    * OodData.ORDERS.entries().get(id).grief());
            OodSong.tell(level, blockPosition(), player, OodData.tuning().regard().order());
        }
        return Optional.empty();
    }

    public void forgetOrder() {
        stopWork();
        order = Optional.empty();
        boss = null;
        anchor = null;
    }

    public Optional<ResourceLocation> order() {
        return order;
    }

    private Optional<OodOrder> orderDef(ResourceLocation id) {
        return Optional.ofNullable(OodData.ORDERS.entries().get(id));
    }

    private void stopWork() {
        if (work != null) {
            work.stop();
            work = null;
            getNavigation().stop();
        }
    }

    /** Who gave the order, if they are in this world. */
    @Nullable
    public Player boss() {
        return boss == null ? null : level().getPlayerByUUID(boss);
    }

    /** Where it was told to work. */
    public BlockPos anchor() {
        return anchor == null ? blockPosition() : anchor;
    }

    public SimpleContainer carried() {
        return carried;
    }

    public ItemStack firstCarried() {
        for (int i = 0; i < carried.getContainerSize(); i++) {
            if (!carried.getItem(i).isEmpty()) {
                return carried.getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    public boolean hasRoom() {
        for (int i = 0; i < carried.getContainerSize(); i++) {
            if (carried.getItem(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public boolean near(BlockPos pos, double reach) {
        return pos.distToCenterSqr(getX(), getY() + 0.5, getZ()) <= reach * reach;
    }

    public void walkTo(BlockPos pos, double pace) {
        if (getNavigation().isDone() || tickCount % 20 == 0) {
            getNavigation().moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 1, pace);
        }
    }

    /** Back to its post when there is nothing to do. */
    public void homeward() {
        if (!near(anchor(), 2.5)) {
            walkTo(anchor(), 0.9);
        }
    }

    public void toss(Player to, ItemStack stack) {
        net.minecraft.world.entity.ai.behavior.BehaviorUtils.throwItem(this, stack, to.position());
        swing(InteractionHand.MAIN_HAND);
    }

    /** Gives a player everything it carries. */
    public void handOver(Player to) {
        for (int i = 0; i < carried.getContainerSize(); i++) {
            ItemStack s = carried.removeItemNoUpdate(i);
            if (!s.isEmpty()) {
                toss(to, s);
            }
        }
    }

    // ---- song and voice

    public boolean singing() {
        return entityData.get(SINGING);
    }

    public void sing(boolean on) {
        if (singing() != on) {
            entityData.set(SINGING, on);
        }
    }

    /** Calls it to a place in a communion's ring, or lets it go (null). */
    void joinRing(@Nullable Vec3 place) {
        ring = place;
        sing(false);
    }

    boolean inPlace() {
        return ring != null && distanceToSqr(ring) < 1.5;
    }

    public void say(String mood, double range) {
        say(List.of("ood.tardis_rb.say." + mood + "." + (1 + random.nextInt(LINES))), range);
    }

    /** Says one of the lines to the players near. A wild Ood is only heard by friends: it speaks in their heads. */
    private void say(List<String> lines, double range) {
        if (lines.isEmpty() || !(level() instanceof ServerLevel level)) {
            return;
        }
        String line = lines.get(random.nextInt(lines.size()));
        for (ServerPlayer p : level.getPlayers(p -> p.distanceToSqr(this) < range * range)) {
            p.displayClientMessage(Component.translatable("ood.tardis_rb.says", getDisplayName(), voice(p, line)), true);
        }
    }

    /** A line as this player understands it. */
    Component voice(ServerPlayer player, String line) {
        return condition().sphere() || possessed() || OodSong.standing((ServerLevel) level(), player)
                .atLeast(Standing.FRIEND) ? Component.translatable(line) : Component.translatable("ood.tardis_rb.unheard");
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return singing() ? null : OodContent.MURMUR.get();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 300;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return OodContent.HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return OodContent.HURT.get();
    }

    // ---- every tick

    @Override
    public void aiStep() {
        super.aiStep();
        if (singing()) {
            if (level().isClientSide) {
                if (random.nextInt(12) == 0) {
                    level().addParticle(ParticleTypes.NOTE, getRandomX(0.5), getEyeY() + 0.5, getRandomZ(0.5),
                            0.5 + random.nextDouble() * 0.15, 0, 0);
                }
            } else if ((tickCount + getId()) % 120 == 0) {
                playSound(OodContent.SONG.get(), 0.7f, 0.94f + random.nextInt(3) * 0.06f);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if ((tickCount + getId()) % 20 == 0) {
            listen((ServerLevel) level());
        }
        if (possessed() && getTarget() != null && !preys(getTarget())) {
            setTarget(null);
        }
    }

    // ---- hands and harm

    @Override
    public boolean doHurtTarget(Entity target) {
        OodTuning.Rage rage = OodData.tuning().rage();
        ServerLevel level = (ServerLevel) level();
        if (!condition().sphere()) {
            return target.hurt(damageSources().mobAttack(this), rage.bite());
        }
        boolean hit = target.hurt(level.damageSources().source(OodContent.SHOCK, this), rage.shock());
        if (hit) {
            if (target instanceof LivingEntity l) {
                l.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, rage.stun(), 2), this);
            }
            Vec3 from = getEyePosition().subtract(0, 0.6, 0);
            Vec3 line = target.getEyePosition().subtract(from);
            for (int i = 1; i <= 8; i++) {
                Vec3 p = from.add(line.scale(i / 8.0));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.02);
            }
            playSound(OodContent.ZAP.get(), 1, 0.9f + random.nextFloat() * 0.2f);
        }
        return hit;
    }

    @Override
    protected AABB getAttackBoundingBox() {
        return condition().sphere() ? getBoundingBox().inflate(OodData.tuning().rage().reach() - 0.5, 0.5,
                OodData.tuning().rage().reach() - 0.5) : super.getAttackBoundingBox();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hit = super.hurt(source, amount);
        if (hit && level() instanceof ServerLevel level && !isDeadOrDying()) {
            wronged(level, source, OodData.tuning().grief().hurt(), OodData.tuning().regard().hurt());
        }
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        if (!dead && level() instanceof ServerLevel level) {
            wronged(level, source, OodData.tuning().grief().death(), OodData.tuning().regard().death());
        }
        super.die(source);
    }

    /** Harm is felt by every Ood; harm by a player is remembered, less so when the Ood was not itself. */
    private void wronged(ServerLevel level, DamageSource source, double grief, int regard) {
        double share = possessed() ? OodData.tuning().regard().selfDefence() : 1;
        OodSong.grieve(level, blockPosition(), grief * share);
        if (source.getEntity() instanceof Player p) {
            OodSong.tell(level, blockPosition(), p, (int) Math.round(regard * share));
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) {
        super.dropCustomDeathLoot(level, source, byPlayer);
        carried.removeAllItems().forEach(this::spawnAtLocation);
        if (condition().sphere() && random.nextFloat() < OodData.tuning().life().sphereDrop()) {
            spawnAtLocation(OodContent.SPHERE.get());
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof net.minecraft.world.item.SpawnEggItem || held.is(net.minecraft.world.item.Items.NAME_TAG)
                || held.is(net.minecraft.world.item.Items.LEAD)) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer p)) {
            return InteractionResult.SUCCESS;
        }
        if (possessed()) {
            return InteractionResult.PASS;
        }
        OodContent.award(p, "root");
        FoodProperties food = held.get(DataComponents.FOOD);
        if (held.is(OodContent.SPHERE) && condition() == Condition.WILD) {
            giveSphere(p, held);
        } else if (food != null) {
            feed(p, held);
        } else if (player.isShiftKeyDown() && held.isEmpty()) {
            Communion.ask(this, p).ifPresent(no -> p.displayClientMessage(no, true));
        } else {
            OodNet.open(this, p);
        }
        return InteractionResult.CONSUME;
    }

    /** A meal from the hand: it heals, and once a day each it is remembered as a kindness. */
    private void feed(ServerPlayer p, ItemStack held) {
        long day = level().getGameTime() / 24000;
        boolean kind = fed != day;
        if (!kind && getHealth() >= getMaxHealth()) {
            p.displayClientMessage(Component.translatable("ood.tardis_rb.says", getDisplayName(),
                    voice(p, "ood.tardis_rb.say.full")), true);
            return;
        }
        heal(OodData.tuning().life().mealHeals());
        playSound(held.getEatingSound(), 0.7f, 1);
        held.consume(1, p);
        if (kind) {
            fed = day;
            if (OodSong.tell((ServerLevel) level(), blockPosition(), p, OodData.tuning().regard().fed())) {
                ((ServerLevel) level()).sendParticles(ParticleTypes.HEART, getX(), getEyeY() + 0.5, getZ(), 2, 0.3, 0.2,
                        0.3, 0);
            }
        }
        say("thanks", 6);
    }

    /** A wild Ood lets a friend give it a voice. It keeps the brain in its hands: nothing is cut. */
    private void giveSphere(ServerPlayer p, ItemStack held) {
        if (!Overrides.creative(Optional.of(p)) && !OodSong.standing((ServerLevel) level(), p).atLeast(Standing.FRIEND)) {
            p.displayClientMessage(Component.translatable("ood.tardis_rb.wont.friend"), true);
            return;
        }
        held.consume(1, p);
        setCondition(Condition.FREE);
        OodSong.tell((ServerLevel) level(), blockPosition(), p, OodData.tuning().regard().sphere());
        playSound(OodContent.MURMUR.get(), 1, 1.2f);
        say("voice", 8);
    }

    // ---- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Condition", condition().getSerializedName());
        tag.putString("Role", role.toString());
        influence.ifPresent(i -> tag.putString("Influence", i.toString()));
        order.ifPresent(o -> tag.putString("Order", o.toString()));
        if (boss != null) {
            tag.putUUID("Boss", boss);
        }
        if (anchor != null) {
            tag.put("Anchor", NbtUtils.writeBlockPos(anchor));
        }
        tag.putLong("Fed", fed);
        tag.put("Carried", carried.createTag(registryAccess()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // each only if present: a summon or spawn egg may name just one of them
        if (tag.contains("Role")) {
            Optional.ofNullable(ResourceLocation.tryParse(tag.getString("Role"))).ifPresent(r -> role = r);
        }
        order = Optional.ofNullable(tag.contains("Order") ? ResourceLocation.tryParse(tag.getString("Order")) : null);
        boss = tag.hasUUID("Boss") ? tag.getUUID("Boss") : null;
        anchor = NbtUtils.readBlockPos(tag, "Anchor").orElse(null);
        fed = tag.contains("Fed") ? tag.getLong("Fed") : -1;
        carried.fromTag(tag.getList("Carried", 10), registryAccess());
        influence = Optional.ofNullable(
                tag.contains("Influence") ? ResourceLocation.tryParse(tag.getString("Influence")) : null);
        entityData.set(EYES, influence.flatMap(OodData::influence).map(Influence::eyes).orElse(-1));
        if (tag.contains("Condition")) {
            Condition.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("Condition")).resultOrPartial(
                    e -> TardisRB.LOG.warn("[ood] {}", e)).ifPresent(c -> entityData.set(CONDITION, c.ordinal()));
        }
        refresh();
    }

    // ---- goals

    /** Walks to its place in the ring and faces the middle. */
    private final class RingGoal extends net.minecraft.world.entity.ai.goal.Goal {
        RingGoal() {
            setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return ring != null && !possessed();
        }

        @Override
        public void tick() {
            if (!inPlace()) {
                if (getNavigation().isDone() || tickCount % 20 == 0) {
                    getNavigation().moveTo(ring.x, ring.y, ring.z, 0, 1.1);
                }
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    private final class HuntGoal extends MeleeAttackGoal {
        HuntGoal() {
            super(Ood.this, OodData.tuning().rage().pace(), false);
        }

        @Override
        public boolean canUse() {
            return possessed() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return possessed() && super.canContinueToUse();
        }
    }

    /** Runs the order's work. */
    private final class WorkGoal extends net.minecraft.world.entity.ai.goal.Goal {
        WorkGoal() {
            setFlags(java.util.EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return !possessed() && order.isPresent();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (work == null) {
                work = order.flatMap(Ood.this::orderDef).map(o -> o.task().start(Ood.this)).orElse(null);
            }
            if (work != null) {
                work.tick();
            }
        }

        @Override
        public void stop() {
            stopWork();
        }
    }
}
