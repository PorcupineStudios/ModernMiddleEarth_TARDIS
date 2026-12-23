package com.porcupinestudios.tardisrb.creature.zygon;

import com.porcupinestudios.ringbearer.api.disguise.Disguises;
import com.porcupinestudios.ringbearer.api.people.People;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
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
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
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
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * A Zygon of any caste ({@link ZygonCaste}). In its own body it is a monster with a sting; the ones that infiltrate
 * take people home to a pod, wear their form and live where they lived ({@link ZygonGoals}). A hit strips the form and
 * makes it drop whoever it carries. The look it wears is the shared disguise, on this entity as on any other; what it
 * is copying ({@link BodyPrint}) is kept here.
 */
public class Zygon extends Monster implements Merchant {
    private static final EntityDataAccessor<String> CASTE =
            SynchedEntityData.defineId(Zygon.class, EntityDataSerializers.STRING);
    /** How far through its discharge it is, 0 to 1 (the client lights its hands and bends its arms by it). */
    private static final EntityDataAccessor<Float> CHARGE =
            SynchedEntityData.defineId(Zygon.class, EntityDataSerializers.FLOAT);
    private static final int EXCUSES = 8;
    private static final DustParticleOptions SHED = new DustParticleOptions(new Vector3f(0.85f, 0.42f, 0.18f), 1.1f);

    /** Where its pods are. */
    @Nullable
    private BlockPos home;
    /** Where the person it copies lived, and so where it lives now. */
    @Nullable
    private BlockPos post;
    @Nullable
    private BodyPrint print;
    /** When it was here first, for what the red box missed. */
    private long since = -1;
    private long nextAbduction;
    private int grown;
    private int excuses;
    private boolean splinter;
    /** Milk from a poisoned vat: it can't heal from it, and won't drink again. */
    private int poisoned;
    @Nullable
    private Player customer;
    @Nullable
    private MerchantOffers offers;

    public Zygon(EntityType<? extends Zygon> type, Level level) {
        super(type, level);
        xpReward = 8;
        setPathfindingMalus(PathType.DANGER_FIRE, 16);
        setPathfindingMalus(PathType.DAMAGE_FIRE, -1);
        if (getNavigation() instanceof GroundPathNavigation ground) {
            ground.setCanOpenDoors(true);
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.ATTACK_DAMAGE, 5)
                .add(Attributes.MOVEMENT_SPEED, 0.27).add(Attributes.ARMOR, 4).add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.STEP_HEIGHT, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CASTE, ZygonCaste.ZYGON.toString());
        builder.define(CHARGE, 0f);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        goalSelector.addGoal(1, new ZygonGoals.FearFire(this));
        goalSelector.addGoal(2, new ZygonGoals.CarryHome(this));
        goalSelector.addGoal(3, new ZygonGoals.Discharge(this));
        goalSelector.addGoal(4, new ZygonGoals.Sting(this));
        goalSelector.addGoal(5, new ZygonGoals.RenewPrint(this));
        goalSelector.addGoal(6, new ZygonGoals.Drink(this));
        goalSelector.addGoal(7, new ZygonGoals.Abduct(this));
        goalSelector.addGoal(8, new ZygonGoals.KeepPost(this));
        goalSelector.addGoal(9, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(10, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(10, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this, Zygon.class).setAlertOthers());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                p -> p instanceof Player player && !isDisguised() && hostileTo(player)));
    }

    // ---- caste

    public ResourceLocation caste() {
        ResourceLocation id = ResourceLocation.tryParse(entityData.get(CASTE));
        return id == null ? ZygonCaste.ZYGON : id;
    }

    /** The caste's numbers (server side). */
    public ZygonCaste casteData() {
        return ZygonCaste.of(caste());
    }

    /** Makes it this caste: size, health (its share is kept), damage, speed, armour. */
    public void setCaste(ResourceLocation id) {
        entityData.set(CASTE, id.toString());
        ZygonCaste c = ZygonCaste.of(id);
        float share = getHealth() / Math.max(1, getMaxHealth());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(c.health());
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(c.damage());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(c.speed());
        getAttribute(Attributes.ARMOR).setBaseValue(c.armor());
        getAttribute(Attributes.SCALE).setBaseValue(c.scale());
        setHealth((float) Math.max(1, c.health() * share));
        grown = 0;
        offers = null;
    }

    @Override
    protected Component getTypeName() {
        ResourceLocation c = caste();
        return Component.translatable("zygon." + c.getNamespace() + "." + c.getPath());
    }

    // ---- form

    @Nullable
    public BodyPrint print() {
        return print;
    }

    public boolean isDisguised() {
        return Disguises.isDisguised(this);
    }

    public boolean canTakeForms() {
        return casteData().infiltrates() && level() instanceof ServerLevel s
                && !ZygonWorld.get(s.getServer()).formsBlocked(ZygonWorld.now(s.getServer()));
    }

    /** Puts on the form in {@code newPrint}, and goes to live at {@code livesAt}. */
    public void wear(BodyPrint newPrint, @Nullable BlockPos livesAt) {
        print = newPrint;
        post = livesAt;
        excuses = 0;
        setTarget(null);
        setPersistenceRequired();
        Disguises.apply(this, newPrint.form());
        morphEffect();
    }

    /** Drops the form and shows its own body. */
    public void unmask() {
        if (!isDisguised()) {
            return;
        }
        Disguises.clear(this);
        excuses = 0;
        morphEffect();
        exposed();
    }

    /** Whoever it went about as is known to be gone now. */
    private void exposed() {
        if (print != null && level() instanceof ServerLevel s) {
            People.noticed(s.getServer(), print.original());
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason.shouldDestroy()) {
            exposed();
        }
        super.remove(reason);
    }

    /** Renews its print, standing at the pod. */
    void renew() {
        if (print != null && level() instanceof ServerLevel s) {
            print = print.renewed(s.getServer());
            playSound(Zygons.POD_SEAL.get(), 0.6f, 1.3f);
        }
    }

    /** How much of its print is left, 1 to 0; 0 without one. */
    public float freshness() {
        return print == null || !(level() instanceof ServerLevel s) ? 0 : print.freshness(s.getServer());
    }

    private void morphEffect() {
        if (level() instanceof ServerLevel s) {
            s.sendParticles(SHED, getX(), getY(0.5), getZ(), 40, getBbWidth() / 2, getBbHeight() / 3,
                    getBbWidth() / 2, 0.02);
            playSound(Zygons.MORPH.get(), 1, 0.9f + random.nextFloat() * 0.2f);
        }
    }

    @Nullable
    public BlockPos home() {
        return home;
    }

    public void setHome(@Nullable BlockPos pos) {
        home = pos == null ? null : pos.immutable();
    }

    @Nullable
    public BlockPos post() {
        return post;
    }

    /**
     * True once in {@code ticks} (even). Goals are only asked every second tick, on the ticks where age plus id is
     * even, so a goal that tests the age alone would never run for half of all Zygons.
     */
    boolean every(int ticks) {
        return (tickCount + getId()) % ticks == 0;
    }

    boolean mayAbduct() {
        return level().getGameTime() >= nextAbduction;
    }

    void waitToAbduct() {
        nextAbduction = level().getGameTime() + ZygonRules.get().infiltration().cooldown();
    }

    // ---- who it fights

    /** Whether it would attack this player on sight. The splinter group ignores the treaty. */
    public boolean hostileTo(Player player) {
        return splinter || !(level() instanceof ServerLevel s) || !ZygonWorld.get(s.getServer()).atPeace(player);
    }

    public boolean splinter() {
        return splinter;
    }

    public void setSplinter(boolean splinter) {
        this.splinter = splinter;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !(target instanceof Zygon) && super.canAttack(target);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        unmask();
        boolean hit = super.doHurtTarget(target);
        if (hit && target instanceof LivingEntity living) {
            sting(living);
        }
        return hit;
    }

    /** The sting itself: stuns; once somebody is already stunned, it poisons as well. */
    void sting(LivingEntity victim) {
        ZygonRules.Venom venom = ZygonRules.get().venom();
        if (victim.hasEffect(Zygons.VENOM)) {
            victim.addEffect(new MobEffectInstance(MobEffects.POISON, venom.poison(), venom.poisonLevel()), this);
        }
        int ticks = victim instanceof Player ? venom.stunPlayer() : venom.stunMob();
        victim.addEffect(new MobEffectInstance(Zygons.VENOM, ticks), this);
        playSound(Zygons.STING.get(), 1, 1);
    }

    void setCharge(float charge) {
        entityData.set(CHARGE, charge);
    }

    public float charge() {
        return entityData.get(CHARGE);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_FIRE)) {
            amount *= ZygonRules.get().tells().fireDamage();
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive()) {
            unmask();
            ejectPassengers();
        }
        if (hurt && source.getEntity() instanceof Player player && level() instanceof ServerLevel s && !splinter
                && !player.isCreative() && ZygonWorld.get(s.getServer()).breach(player)) {
            player.displayClientMessage(Component.translatable("zygon.treaty.broken"), false);
        }
        return hurt;
    }

    // ---- every tick

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        if (poisoned > 0) {
            poisoned--;
        }
        if (tickCount % 20 != 0) {
            return;
        }
        long now = ZygonWorld.now(level.getServer());
        ZygonWorld world = ZygonWorld.get(level.getServer());
        if (world.purgedSince(since)) {
            hurt(damageSources().genericKill(), Float.MAX_VALUE);
            return;
        }
        ZygonCaste caste = casteData();
        if (caste.growsInto().isPresent() && (grown += 20) >= caste.growTicks()) {
            setCaste(caste.growsInto().get());
            morphEffect();
        }
        if (isDisguised()) {
            float left = freshness();
            if (left <= 0 || world.unmaskedSince(print.taken())) {
                unmask();
                print = null;
                post = null;
            } else {
                tells(level, left, world.formsPermanent());
                ambush(level);
            }
        } else if (print != null && getTarget() == null && !isVehicle() && canTakeForms()) {
            if (freshness() > 0 && ZygonGoals.unseen(this)) {
                wear(print, post); // the danger is over: back into the form it had
            } else if (freshness() <= 0) {
                print = null;
                post = null;
            }
        }
    }

    /** What gives it away: animals back off growling, and a stale print sheds. */
    private void tells(ServerLevel level, float left, boolean permanent) {
        if (permanent) {
            return;
        }
        if (left < ZygonRules.get().print().stale()) {
            level.sendParticles(SHED, getX(), getY(0.7), getZ(), 6, 0.2, 0.4, 0.2, 0);
        }
        double r = ZygonRules.get().tells().animalRadius();
        for (Mob animal : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(r),
                m -> m.getType().is(Zygons.SENSITIVE) && m.hasLineOfSight(this))) {
            animal.getLookControl().setLookAt(this);
            Vec3 away = animal.position().subtract(position());
            if (away.lengthSqr() < r * r / 3) {
                Vec3 to = animal.position().add(away.normalize().scale(5));
                animal.getNavigation().moveTo(to.x, to.y, to.z, 1.2);
            }
            if (random.nextInt(4) == 0) {
                SoundEvent growl = animal.getType() == EntityType.CAT || animal.getType() == EntityType.OCELOT
                        ? net.minecraft.sounds.SoundEvents.CAT_HISS : net.minecraft.sounds.SoundEvents.WOLF_GROWL;
                level.playSound(null, animal, growl, SoundSource.NEUTRAL, 1, 1);
            }
        }
    }

    /** Alone with one player in the dark, it may drop the act. */
    private void ambush(ServerLevel level) {
        if (level.isDay() || random.nextFloat() >= ZygonRules.get().infiltration().ambushChance()) {
            return;
        }
        List<Player> near = level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(16),
                p -> !p.isSpectator() && p.isAlive());
        if (near.size() == 1 && distanceToSqr(near.getFirst()) < 49 && canAttack(near.getFirst())
                && hostileTo(near.getFirst()) && !near.getFirst().isCreative()) {
            unmask();
            setTarget(near.getFirst());
        }
    }

    /** The Skarasen's milk: heals, unless the vat was poisoned. */
    void drink(boolean poison) {
        if (poison) {
            poisoned = 12000;
            addEffect(new MobEffectInstance(MobEffects.WITHER, 400, 1));
        } else {
            heal(getMaxHealth());
        }
        playSound(net.minecraft.sounds.SoundEvents.GENERIC_DRINK, 1, 0.7f);
    }

    boolean wantsMilk() {
        return poisoned == 0 && getHealth() < getMaxHealth() * 0.6f;
    }

    // ---- talking to it

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive()) {
            return super.mobInteract(player, hand);
        }
        if (isDisguised()) {
            if (!level().isClientSide) {
                excuse(player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (level() instanceof ServerLevel s && casteData().leads() && !splinter
                && ZygonWorld.get(s.getServer()).atPeace(player) && customer == null && !getOffers().isEmpty()) {
            setTradingPlayer(player);
            openTradingScreen(player, getDisplayName(), 1);
            return InteractionResult.CONSUME;
        }
        return super.mobInteract(player, hand);
    }

    /** It has the face, not the trade: it puts you off. Keep asking and it stops pretending. */
    private void excuse(Player player) {
        getLookControl().setLookAt(player);
        if (++excuses >= ZygonRules.get().infiltration().excusesBeforeReveal() && hostileTo(player)
                && !player.isCreative()) {
            player.displayClientMessage(Component.translatable("zygon.excuse.last", Disguises.shownName(this)), false);
            unmask();
            setTarget(player);
            return;
        }
        player.displayClientMessage(Component.translatable("zygon.excuse." + random.nextInt(EXCUSES),
                Disguises.shownName(this)), false);
    }

    // ---- carrying somebody

    /** Whoever it carries is a victim, never the driver. */
    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return null;
    }

    /** Over the shoulder. */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, EntityDimensions dimensions, float partialTick) {
        return new Vec3(0, dimensions.height() * 0.72, -0.15 * getScale()).yRot(-yBodyRot * ((float) Math.PI / 180));
    }

    // ---- lifetime

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
            @Nullable SpawnGroupData data) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, data);
        if (reason != MobSpawnType.STRUCTURE && reason != MobSpawnType.COMMAND) {
            setCaste(naturalCaste());
        }
        splinter = random.nextFloat() < ZygonRules.get().infiltration().splinterShare();
        setHealth(getMaxHealth());
        return result;
    }

    private ResourceLocation naturalCaste() {
        int total = ZygonCaste.all().values().stream().mapToInt(ZygonCaste::naturalWeight).sum();
        int pick = total <= 0 ? 0 : random.nextInt(total);
        for (var e : ZygonCaste.all().entrySet()) {
            pick -= e.getValue().naturalWeight();
            if (pick < 0) {
                return e.getKey();
            }
        }
        return ZygonCaste.ZYGON;
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level() instanceof ServerLevel s && since < 0) {
            since = ZygonWorld.now(s.getServer());
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return home == null && print == null && super.removeWhenFarAway(distance);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Caste", caste().toString());
        tag.putLong("Since", since);
        tag.putLong("NextAbduction", nextAbduction);
        tag.putInt("Grown", grown);
        tag.putBoolean("Splinter", splinter);
        tag.putInt("Poisoned", poisoned);
        if (home != null) {
            tag.put("Home", NbtUtils.writeBlockPos(home));
        }
        if (post != null) {
            tag.put("Post", NbtUtils.writeBlockPos(post));
        }
        if (print != null) {
            BodyPrint.CODEC.encodeStart(NbtOps.INSTANCE, print).resultOrPartial(TardisRB.LOG::error)
                    .ifPresent(t -> tag.put("Print", t));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Caste")) {
            float health = getHealth();
            setCaste(ResourceLocation.parse(tag.getString("Caste")));
            setHealth(health);
        }
        since = tag.contains("Since") ? tag.getLong("Since") : -1;
        nextAbduction = tag.getLong("NextAbduction");
        grown = tag.getInt("Grown");
        splinter = tag.getBoolean("Splinter");
        poisoned = tag.getInt("Poisoned");
        home = NbtUtils.readBlockPos(tag, "Home").orElse(null);
        post = NbtUtils.readBlockPos(tag, "Post").orElse(null);
        print = tag.contains("Print") ? BodyPrint.CODEC.parse(NbtOps.INSTANCE, tag.get("Print"))
                .resultOrPartial(TardisRB.LOG::error).orElse(null) : null;
    }

    // ---- sounds

    @Override
    protected SoundEvent getAmbientSound() {
        return Zygons.AMBIENT.get();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return Zygons.HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return Zygons.DEATH.get();
    }

    // ---- a commander's trades, under the treaty

    @Override
    public void setTradingPlayer(@Nullable Player player) {
        customer = player;
    }

    @Nullable
    @Override
    public Player getTradingPlayer() {
        return customer;
    }

    @Override
    public MerchantOffers getOffers() {
        if (offers == null) {
            offers = new MerchantOffers();
            ZygonRules.get().offers().forEach(o -> offers.add(o.copy()));
        }
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers newOffers) {}

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        playSound(getNotifyTradeSound(), 1, 1);
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {}

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        return Zygons.AMBIENT.get();
    }

    @Override
    public boolean isClientSide() {
        return level().isClientSide;
    }
}
