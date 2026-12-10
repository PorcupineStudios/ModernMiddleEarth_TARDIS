package com.porcupinestudios.lotrport.npc;

import com.porcupinestudios.lotrport.colony.Recruiting;
import com.porcupinestudios.lotrport.content.LotrWeaponItem;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.faction.FactionKills;
import com.porcupinestudios.lotrport.faction.Factions;
import com.porcupinestudios.lotrport.quest.Quests;
import com.porcupinestudios.lotrport.society.CoreComponents.Order;
import com.porcupinestudios.lotrport.society.Persons;
import com.porcupinestudios.lotrport.society.Society;
import com.porcupinestudios.lotrport.npc.behaviour.Behaviours;
import com.porcupinestudios.lotrport.npc.behaviour.CreatureBehaviour;
import com.porcupinestudios.lotrport.sound.LotrSounds;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import com.porcupinestudios.lotrport.LotrPort;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Every LOTR person: one entity whose {@link NpcType} (from data) says who it is. Clients only get what they draw
 * (type id for the name, skin texture); size comes through the scale attribute. Traders use the vanilla trading screen;
 * captains hire out units through {@link Hiring}; hired units follow or guard for their owner and get a
 * {@link com.porcupinestudios.lotrport.society.Person} record.
 */
public class LotrNpc extends PathfinderMob implements net.minecraft.world.entity.OwnableEntity {
    private static final EntityDataAccessor<String> TYPE =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SKIN =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> TALL_SKIN =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> MODEL =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.STRING);
    /** Creature hitbox (0 = person, sized by the scale attribute) and the scale its model is drawn at. */
    private static final EntityDataAccessor<Float> WIDTH =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> RENDER_SCALE =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.FLOAT);
    /**
     * Creature state, synced and saved, keyed by LOTR's own names ("isThrowingRocks", "getSpiderScaleAmount",
     * "is.LOTREntityTroll"...) because LOTR's converted animations read exactly these.
     */
    private static final EntityDataAccessor<CompoundTag> STATE =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.COMPOUND_TAG);
    /** The LOTR behaviours of this NPC's type (server side, rebuilt from the type). */
    private List<CreatureBehaviour> behaviours = List.of();
    /** The line it is saying, drawn above its head; empty when quiet. */
    private static final EntityDataAccessor<Component> SPEECH =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.COMPONENT);
    /** Colour of the quest mark above its head while it offers a quest (the faction colour); -1 when it doesn't. */
    private static final EntityDataAccessor<Integer> QUEST_OFFER =
            SynchedEntityData.defineId(LotrNpc.class, EntityDataSerializers.INT);
    /** How far a trading or hiring player may stand. */
    public static final double DEAL_DISTANCE = 8;


    private String personName = "";
    /** Where a colonist's current task is (set by the colony's bodies pass; not saved: the next pass sets it). */
    private BlockPos taskTarget;
    private int speechTicks;
    @Nullable
    private UUID owner;
    private Order command = Order.NONE;
    /** The colony this body is a soldier of (its Person is owned by that colony), else null. */
    @Nullable
    private UUID garrison;
    @Nullable
    private BlockPos guardPos;
    @Nullable
    private Player tradingPlayer;
    @Nullable
    private NpcTrading.Deals deals;

    public LotrNpc(EntityType<? extends LotrNpc> type, Level level) {
        super(type, level);
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true); // doors and gates: OpenDoorGoal and OpenGateGoal open them
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 2)
                .add(Attributes.FOLLOW_RANGE, 24);
    }

    /**
     * Makes the body of a Person that has none loaded: its id, type and name (skin and gear are rolled again). Not
     * added to the world yet: the caller places it, sets what it needs and adds it.
     */
    public static Optional<LotrNpc> bodyFor(ServerLevel level, com.porcupinestudios.lotrport.society.Person person) {
        Optional<NpcType> type = NpcData.type(person.type());
        LotrNpc npc = type.isEmpty() ? null : entityTypeFor(person.type()).create(level);
        if (npc == null) {
            return Optional.empty();
        }
        npc.setUUID(person.id());
        npc.setNpcType(person.type(), type.get());
        if (!person.name().isEmpty()) {
            npc.personName = person.name();
        }
        return Optional.of(npc);
    }

    /** The entity an NPC type spawns as: a rigged one when a rig file names the type, else the plain NPC. */
    public static EntityType<? extends LotrNpc> entityTypeFor(ResourceLocation typeId) {
        return com.porcupinestudios.ringbearer.api.rig.Rigs.rigged(typeId) ? LotrEntities.RIGGED.get()
                : LotrEntities.NPC.get();
    }

    /** Makes an NPC of the given type and adds it to the world; empty if the type is unknown. */
    public static Optional<LotrNpc> spawn(ServerLevel level, ResourceLocation typeId, double x, double y, double z) {
        Optional<LotrNpc> npc = create(level, typeId, x, y, z, level.random);
        npc.ifPresent(level::addFreshEntity);
        return npc;
    }

    /** An NPC of a type, placed but not yet added to a level (world generation adds it to its region). */
    public static Optional<LotrNpc> create(ServerLevel level, ResourceLocation typeId, double x, double y, double z,
            net.minecraft.util.RandomSource random) {
        Optional<NpcType> type = NpcData.type(typeId);
        if (type.isEmpty()) {
            return Optional.empty();
        }
        LotrNpc npc = entityTypeFor(typeId).create(level);
        if (npc == null) {
            return Optional.empty();
        }
        npc.moveTo(x, y, z, random.nextFloat() * 360f, 0f);
        npc.setNpcType(typeId, type.get());
        return Optional.of(npc);
    }

    /** LOTR's animals (deer, aurochs, bears...) stay when no player is near, like vanilla's animals. */
    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return !NpcSpawns.isAnimal(typeId()) && super.removeWhenFarAway(distanceToClosestPlayer);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TYPE, "");
        builder.define(SKIN, "");
        builder.define(TALL_SKIN, false);
        builder.define(MODEL, "human");
        builder.define(WIDTH, 0f);
        builder.define(HEIGHT, 0f);
        builder.define(RENDER_SCALE, 1f);
        builder.define(STATE, new CompoundTag());
        builder.define(SPEECH, Component.empty());
        builder.define(QUEST_OFFER, -1);
    }

    /** Ticks left on the quest it is offering; 0 when it offers none. */
    private int questOfferTicks;
    /** The quest this offer is for, rolled on the first ask and kept until the offer ends (LOTR's offers didn't change). */
    private com.porcupinestudios.lotrport.quest.ActiveQuest offeredQuest;

    public Optional<com.porcupinestudios.lotrport.quest.ActiveQuest> offeredQuest() {
        return Optional.ofNullable(offeredQuest);
    }

    public void setOfferedQuest(com.porcupinestudios.lotrport.quest.ActiveQuest quest) {
        offeredQuest = quest;
    }

    /** The quest mark's colour, or -1 when it isn't offering a quest. */
    public int questOfferColor() {
        return entityData.get(QUEST_OFFER);
    }

    public boolean isOfferingQuest() {
        return entityData.get(QUEST_OFFER) != -1;
    }

    /** Starts offering a quest now, for the pool's offer time (tests and admin commands). */
    public boolean startQuestOffer() {
        NpcType type = npcType();
        Optional<com.porcupinestudios.lotrport.quest.QuestPool> pool = type == null || type.trader()
                || type.captain() || owner != null ? Optional.empty()
                : type.quests().flatMap(com.porcupinestudios.lotrport.quest.QuestData::pool);
        if (pool.isEmpty()) {
            return false;
        }
        questOfferTicks = Math.max(1, pool.get().offerTicks());
        offeredQuest = null;
        entityData.set(QUEST_OFFER, faction().flatMap(f -> Optional.ofNullable(
                com.porcupinestudios.lotrport.faction.Factions.definitions().get(f)))
                .map(com.porcupinestudios.lotrport.faction.FactionDef::color).orElse(0xFFFFFF) & 0xFFFFFF);
        return true;
    }

    /** Ends its offer (the quest was taken, or it can't give quests any more). */
    public void clearQuestOffer() {
        questOfferTicks = 0;
        offeredQuest = null;
        entityData.set(QUEST_OFFER, -1);
    }

    /**
     * LOTR's offers: a quest giver not offering starts with chance 1 in the pool's {@code offer_chance} each tick and
     * keeps the offer {@code offer_ticks}. Traders, captains and hired units never offer.
     */
    private void tickQuestOffer() {
        NpcType type = npcType();
        Optional<com.porcupinestudios.lotrport.quest.QuestPool> pool = type == null || type.trader()
                || type.captain() || owner != null ? Optional.empty()
                : type.quests().flatMap(com.porcupinestudios.lotrport.quest.QuestData::pool);
        if (pool.isEmpty()) {
            if (isOfferingQuest()) {
                clearQuestOffer();
            }
            return;
        }
        if (questOfferTicks > 0) {
            if (--questOfferTicks == 0) {
                clearQuestOffer();
            }
        } else if (getRandom().nextInt(Math.max(1, pool.get().offerChance())) == 0) {
            startQuestOffer();
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(0, new SpearGoals.Charge(this));
        goalSelector.addGoal(1, new SpearGoals.Throw(this));
        goalSelector.addGoal(1, new WeaponMeleeGoal());
        goalSelector.addGoal(2, new FollowOwnerGoal());
        goalSelector.addGoal(4, new OpenDoorGoal(this, true));
        goalSelector.addGoal(4, new OpenGateGoal(this));
        goalSelector.addGoal(3, new GuardGoal());
        goalSelector.addGoal(4, new TaskGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return command == Order.NONE && tradingPlayer == null && super.canUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() {
                LivingEntity attacker = getLastHurtByMob();
                return attacker != null && !attacker.getUUID().equals(owner) && super.canUse();
            }
        });
        targetSelector.addGoal(2, new DefendOwnerGoal());
        targetSelector.addGoal(3,
                new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false, this::isEnemy));
    }

    /**
     * Melee at LOTR's mob pace: 1.21's MeleeAttackGoal swings every 20 ticks whatever the weapon; LOTR's NPCs swung
     * every 20 / speed-factor ticks (a dagger 13, a pike 40), which the held {@link LotrWeaponItem} carries.
     */
    private final class WeaponMeleeGoal extends MeleeAttackGoal {
        private long nextAttack;

        WeaponMeleeGoal() {
            super(LotrNpc.this, 1.2, false);
        }

        @Override
        protected void resetAttackCooldown() {
            int ticks = getMainHandItem().getItem() instanceof LotrWeaponItem w ? w.mobAttackTicks() : 20;
            nextAttack = level().getGameTime() + adjustedTickDelay(ticks);
        }

        @Override
        protected boolean isTimeToAttack() {
            return level().getGameTime() >= nextAttack;
        }
    }

    /**
     * LOTR's NPC melee reach (LOTREntityAIAttackOnCollide): the reach squared is (2 x width)^2 + target width,
     * times the weapon's reach factor squared, so pikes and spears strike from further off. Here the attack box
     * grows by the extra distance a longer weapon gives (shorter weapons keep vanilla's box).
     */
    @Override
    protected net.minecraft.world.phys.AABB getAttackBoundingBox() {
        net.minecraft.world.phys.AABB box = super.getAttackBoundingBox();
        if (getMainHandItem().getItem() instanceof LotrWeaponItem w && w.reachFactor() > 1f) {
            double base = Math.sqrt(4.0 + getBbWidth() * getBbWidth());
            double extra = base * (w.reachFactor() - 1f);
            return box.inflate(extra, 0, extra);
        }
        return box;
    }

    // ---------------------------------------------------------------- type

    /** Sets who this NPC is: faction, stats, skin, gear and name. */
    public void setNpcType(ResourceLocation id, NpcType type) {
        entityData.set(TYPE, id.toString());
        FactionKills.setFaction(this, type.faction().orElse(null));
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(type.health());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(type.speed());
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(type.attack());
        getAttribute(Attributes.SCALE).setBaseValue(type.scale());
        setHealth(getMaxHealth());
        List<ResourceLocation> skins = type.skins();
        entityData.set(SKIN, skins.isEmpty() ? "" : skins.get(random.nextInt(skins.size())).toString());
        entityData.set(TALL_SKIN, type.skinHeight() == 64);
        entityData.set(MODEL, type.model());
        setBody(type);
        CompoundTag state = new CompoundTag();
        for (String cls : type.persona().lotrClasses()) {
            state.putFloat("is." + cls, 1f);
        }
        type.persona().behaviourData().forEach((k, v) -> {
            if (k.startsWith("state.")) {
                state.putFloat(k, v); // e.g. which of LOTR's renderers draws it
            }
        });
        entityData.set(STATE, state);
        behaviours = Behaviours.of(type);
        behaviours.forEach(b -> b.init(this, type));
        behaviours.forEach(b -> b.addGoals(this));
        type.gear().forEach((slot, items) -> {
            if (items.isEmpty()) {
                return;
            }
            ResourceLocation item = items.get(random.nextInt(items.size()));
            try {
                setItemSlot(EquipmentSlot.byName(slot), new ItemStack(BuiltInRegistries.ITEM.get(item)));
            } catch (IllegalArgumentException e) {
                // unknown slot name: data problem, skip it
            }
        });
        List<String> names = type.names().map(NpcData::names).orElse(List.of());
        personName = names.isEmpty() ? "" : names.get(random.nextInt(names.size()));
        if (!personName.isEmpty() && (type.trader() || type.captain())) {
            setCustomName(Component.literal(personName + ", ").append(typeName()));
        }
    }

    /**
     * LOTR's spawnRidingHorse: one spawn in the type's {@code ride_chance} comes riding its {@code mount} gear, in
     * its {@code mount_armor}. For NPCs that spawn in the wild; a structure's people stay on foot.
     */
    public void maybeRide() {
        NpcType type = npcType();
        if (type == null || isPassenger()) {
            return;
        }
        float chance = type.persona().behaviourData().getOrDefault("ride_chance", 0f);
        List<ResourceLocation> mounts = type.gear().getOrDefault("mount", List.of());
        if (chance < 1 || mounts.isEmpty() || random.nextInt((int) chance) != 0) {
            return;
        }
        List<ResourceLocation> armour = type.gear().getOrDefault("mount_armor", List.of());
        Hiring.mount(this, mounts.get(random.nextInt(mounts.size())), null,
                armour.isEmpty() ? null : armour.get(random.nextInt(armour.size())));
    }

    /** LOTR's kill drops for this NPC type: {@code loot_table/entities/npc/<type>.json} (converter/npcs.py). */
    @Override
    protected net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> getDefaultLootTable() {
        ResourceLocation t = typeId();
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                t.withPath("entities/npc/" + t.getPath()));
    }

    public ResourceLocation typeId() {
        ResourceLocation id = ResourceLocation.tryParse(entityData.get(TYPE));
        return id == null ? LotrEntities.NPC.getId() : id;
    }

    private void setBody(NpcType type) {
        entityData.set(WIDTH, type.persona().width());
        entityData.set(HEIGHT, type.persona().height());
        entityData.set(RENDER_SCALE, type.persona().renderScale());
    }

    /** Sets the skin texture (a behaviour picks the one that shows its state, like a spider's venom). */
    public void setSkin(String skin) {
        entityData.set(SKIN, skin);
    }

    /** Changes the creature's hitbox (spiders come in sizes). */
    public void setBodySize(float width, float height) {
        entityData.set(WIDTH, width);
        entityData.set(HEIGHT, height);
        refreshDimensions();
    }

    /** A creature state value by LOTR's name (0 if unset). */
    public float state(String key) {
        return entityData.get(STATE).getFloat(key);
    }

    /** Sets a creature state value (server side; synced to clients when it changes). */
    public void setState(String key, float value) {
        CompoundTag tag = entityData.get(STATE);
        if (tag.contains(key) && tag.getFloat(key) == value) {
            return;
        }
        CompoundTag copy = tag.copy();
        copy.putFloat(key, value);
        entityData.set(STATE, copy);
    }

    public RandomSource random() {
        return random;
    }

    public GoalSelector goals() {
        return goalSelector;
    }

    public GoalSelector targets() {
        return targetSelector;
    }

    public List<CreatureBehaviour> behaviours() {
        return behaviours;
    }

    /** The scale a creature model is drawn at (LOTR's renderer scale); 1 for people. */
    public float renderScale() {
        return entityData.get(RENDER_SCALE);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        float w = entityData.get(WIDTH);
        float h = entityData.get(HEIGHT);
        return w > 0 && h > 0 ? EntityDimensions.scalable(w, h) : super.getDefaultDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (WIDTH.equals(key) || HEIGHT.equals(key)) {
            refreshDimensions();
        }
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        SoundEvent s = typeSound("step");
        if (s != null) {
            playSound(s, 0.5f, 1f);
        } else {
            super.playStepSound(pos, state);
        }
    }

    @Nullable
    public NpcType npcType() {
        return NpcData.type(typeId()).orElse(null);
    }

    /** The skin texture (client and server). */
    public String skin() {
        return entityData.get(SKIN);
    }

    /** Whether the skin is 64x64 (newer layout) rather than the classic 64x32. */
    public boolean tallSkin() {
        return entityData.get(TALL_SKIN);
    }

    /** The body the client draws (human, hobbit, dwarf, elf, orc). */
    public String model() {
        return entityData.get(MODEL);
    }

    /** The line it is saying right now (client and server); empty when quiet. */
    public Component speech() {
        return entityData.get(SPEECH);
    }

    /** Says {@code line} above its head to everyone nearby, facing {@code listener}. */
    public void say(Component line, Player listener) {
        entityData.set(SPEECH, line);
        // long enough to read: 3 seconds plus a little per letter, at most 12
        speechTicks = Math.min(240, 60 + line.getString().length() * 2);
        getNavigation().stop();
        getLookControl().setLookAt(listener);
    }

    /**
     * Says a line from its speech bank to {@code player}, shown above its head to everyone nearby. The mood follows
     * how it sees the player: {@code hired} for its owner, {@code hostile} below zero alignment, else
     * {@code friendly} (then {@code neutral}). Returns false when it has nothing to say.
     */
    public boolean speak(ServerPlayer player) {
        NpcType type = npcType();
        if (type == null || type.speech().isEmpty()) {
            return false;
        }
        ResourceLocation bank = type.speech().get();
        List<String> moods;
        if (isOwnedBy(player)) {
            moods = List.of("hired", "friendly", "neutral");
        } else if (faction().map(f -> Alignment.get(player, f) < 0).orElse(false)) {
            moods = List.of("hostile", "neutral");
        } else {
            moods = List.of("friendly", "neutral");
        }
        return speak(player, bank, moods);
    }

    /** Says a line from speech bank {@code bank}, the first of {@code moods} that has lines (LOTR's sendSpeechBank). */
    public boolean speak(ServerPlayer player, ResourceLocation bank, List<String> moods) {
        List<String> lines = List.of();
        for (String mood : moods) {
            lines = NpcData.speech(bank, mood);
            if (!lines.isEmpty()) {
                break;
            }
        }
        // '@' names the place they stand (a tavern, a town); we don't know it, so prefer lines without it
        List<String> plain = lines.stream().filter(l -> !l.contains("@")).toList();
        List<String> pick = plain.isEmpty() ? lines : plain;
        if (pick.isEmpty()) {
            return false;
        }
        String line = pick.get(random.nextInt(pick.size()))
                .replace("#", player.getGameProfile().getName())
                .replace("@", "here");
        say(Component.literal(line), player);
        return true;
    }

    /**
     * Its Person was renamed: the body takes the name, and shows it over its head like a trader's (a citizen with a
     * name is someone).
     */
    public void takeName(String name) {
        personName = name;
        NpcType type = npcType();
        setCustomName(type != null && (type.trader() || type.captain())
                ? Component.literal(name + ", ").append(typeName()) : Component.literal(name));
    }

    public String personName() {
        return personName;
    }

    public Optional<ResourceLocation> faction() {
        return FactionKills.factionOf(this);
    }

    public Component typeName() {
        ResourceLocation id = typeId();
        return Component.translatable("npc." + id.getNamespace() + "." + id.getPath());
    }

    @Override
    protected Component getTypeName() {
        return entityData.get(TYPE).isEmpty() ? super.getTypeName() : typeName();
    }

    // ---------------------------------------------------------------- hiring

    public Optional<UUID> owner() {
        return Optional.ofNullable(owner);
    }

    public boolean isOwnedBy(Player player) {
        return owner != null && owner.equals(player.getUUID());
    }

    public Order command() {
        return command;
    }

    /** The colony this NPC is a soldier of. */
    public Optional<UUID> garrison() {
        return Optional.ofNullable(garrison);
    }

    /**
     * Takes the commander, colony and orders its Person holds ({@code unit.Units} calls this when the record changes
     * and when the body loads): a player's unit follows or guards for them, a colony soldier guards its post.
     */
    public void applyUnit(@Nullable UUID commander, @Nullable UUID colony, Order order, @Nullable BlockPos post) {
        owner = commander;
        garrison = colony;
        if (commander != null || colony != null) {
            setPersistenceRequired();
        }
        command = order;
        guardPos = order == Order.GUARD ? (post != null ? post : blockPosition()) : null;
        getNavigation().stop();
    }

    /** Whether {@code e} fights on this NPC's side: same commander, same colony, or a citizen of its colony. */
    public boolean sameSide(Entity e) {
        if (e instanceof LotrNpc n) {
            if (owner != null && owner.equals(n.owner)) {
                return true;
            }
            if (garrison != null && garrison.equals(n.garrison)) {
                return true;
            }
        }
        return garrison != null && com.porcupinestudios.lotrport.colony.Colonies.colonyOf(e)
                .map(garrison::equals).orElse(false);
    }

    /** Makes this NPC a hired unit of {@code player}, following them. */
    public void hireTo(ServerPlayer player) {
        owner = player.getUUID();
        setPersistenceRequired();
        setCommand(Order.FOLLOW);
    }

    public void setCommand(Order command) {
        this.command = command;
        guardPos = command == Order.GUARD ? blockPosition() : null;
        getNavigation().stop();
    }

    @Nullable
    private Player ownerPlayer() {
        return owner == null ? null : level().getPlayerByUUID(owner);
    }

    /** The hiring player's id (hired units, tamed Gollum), as other mods ask an owned animal (the harness mod). */
    @Override
    @Nullable
    public UUID getOwnerUUID() {
        return owner;
    }

    /** The owning player if online (hired units, tamed Gollum). */
    public Optional<Player> getOwnerPlayer() {
        return Optional.ofNullable(ownerPlayer());
    }

    @Override
    public boolean requiresCustomPersistence() {
        NpcType type = npcType();
        return owner != null || garrison != null || (type != null && (type.trader() || type.captain())) || super.requiresCustomPersistence();
    }

    // ---------------------------------------------------------------- fighting

    /** Whom this NPC attacks on sight: enemies of its faction, players it dislikes, and monsters if it is hired. */
    public boolean isEnemy(LivingEntity e) {
        if (e == this || !(level() instanceof ServerLevel level) || !e.isAlive()) {
            return false;
        }
        Optional<ResourceLocation> mine = faction();
        if (e instanceof Player player) {
            if (player.isCreative() || player.isSpectator() || isOwnedBy(player)) {
                return false;
            }
            NpcType type = npcType();
            return type != null && type.hostile() && mine.isPresent() && owner == null && garrison == null
                    && Alignment.get(player, mine.get()) < 0;
        }
        if (sameSide(e)) {
            return false;
        }
        Optional<ResourceLocation> theirs = FactionKills.factionOf(e);
        if (mine.isPresent() && theirs.isPresent()) {
            return Factions.relation(level.getServer(), mine.get(), theirs.get()).isBad();
        }
        return (owner != null || garrison != null) && e instanceof Enemy;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float a = amount;
        for (CreatureBehaviour b : behaviours) {
            a = b.hurt(this, source, a);
        }
        return a > 0 && super.hurt(source, a);
    }

    @Override
    public boolean onClimbable() {
        for (CreatureBehaviour b : behaviours) {
            if (b.climbs(this)) {
                return horizontalCollision;
            }
        }
        return super.onClimbable();
    }

    @Override
    public boolean fireImmune() {
        return state("fireImmune") > 0 || super.fireImmune();
    }

    // ---------------------------------------------------------------- sounds (LOTR's voices from the type's data)

    @Nullable
    private SoundEvent typeSound(String event) {
        NpcType type = npcType();
        return type == null ? null : type.sound(event).flatMap(LotrSounds::byId).orElse(null);
    }

    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        SoundEvent s = typeSound("ambient");
        return s != null ? s : super.getAmbientSound();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        SoundEvent s = typeSound("hurt");
        return s != null ? s : super.getHurtSound(source);
    }

    @Override
    protected SoundEvent getDeathSound() {
        SoundEvent s = typeSound("death");
        return s != null ? s : super.getDeathSound();
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && !level().isClientSide) {
            behaviours.forEach(b -> b.hit(this, target));
        }
        if (hit) {
            playTypeSound("attack");
            if (target instanceof LivingEntity living && living.isDeadOrDying()) {
                playTypeSound("kill");
            }
        }
        return hit;
    }

    private void playTypeSound(String event) {
        SoundEvent s = typeSound(event);
        if (s != null) {
            playSound(s, getSoundVolume(), getVoicePitch());
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) {
            behaviours.forEach(b -> b.died(this, source));
            Persons.get(level.getServer()).died(level.getServer(), getUUID(), Optional.of(Society.where(this)));
        }
    }

    // ---------------------------------------------------------------- talking to players

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !isAlive()) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        for (CreatureBehaviour b : behaviours) {
            InteractionResult r = b.interact(this, sp, hand);
            if (r != null) {
                return r;
            }
        }
        if (isOwnedBy(sp) || (garrison != null && com.porcupinestudios.lotrport.unit.Units.canCommand(sp, this))) {
            if (sp.isShiftKeyDown() && isOwnedBy(sp)) {
                com.porcupinestudios.lotrport.unit.Units.toggle(sp, this);
            } else {
                speak(sp);
                com.porcupinestudios.lotrport.unit.Units.openScreen(sp, Optional.of(getUUID()));
            }
            sp.displayClientMessage(Component.translatableWithFallback("npc.lotr_port.command." + command.name()
                    .toLowerCase(), command == Order.FOLLOW ? "%s is following you" : "%s is guarding here",
                    getDisplayName()), true);
            return InteractionResult.SUCCESS;
        }
        NpcType type = npcType();
        if (owner == null && com.porcupinestudios.lotrport.quest.Quests.pickpocket(sp, this)) {
            return InteractionResult.SUCCESS;
        }
        // sneak + right-click a citizen of your colony: its page (RingRealms' colonist screen)
        if (sp.isShiftKeyDown() && owner == null
                && com.porcupinestudios.lotrport.colony.Colonies.colonyOf(this).isPresent()
                && com.porcupinestudios.lotrport.colony.work.LedgerNet.sendCitizen(sp,
                        com.porcupinestudios.lotrport.society.Society.recordOf(sp.server, this))) {
            return InteractionResult.SUCCESS;
        }
        if (sp.isShiftKeyDown() && owner == null && Recruiting.interact(sp, this)) {
            return InteractionResult.SUCCESS;
        }
        if (type != null && owner == null && Quests.interact(sp, this)) {
            return InteractionResult.SUCCESS;
        }
        if (type != null && type.creature() && !(type.trader() || type.captain())) {
            // animals and monsters (spiders, wargs) don't talk when right-clicked
            return InteractionResult.PASS;
        }
        if (type == null || !(type.trader() || type.captain()) || owner != null) {
            return speak(sp) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        if (!willDealWith(sp)) {
            speak(sp);
            sp.displayClientMessage(Component.translatableWithFallback("npc.lotr_port.refuses",
                    "%s won't deal with you: you need %s alignment with %s", getDisplayName(),
                    type.tradeAlignment(), faction().map(f -> Component.translatable(
                            "faction." + f.getNamespace() + "." + f.getPath())).orElse(Component.empty())), true);
            return InteractionResult.SUCCESS;
        }
        if (type.captain() && (!type.trader() || sp.isShiftKeyDown())) {
            Hiring.offer(sp, this);
        } else {
            setTradingPlayer(sp);
            Traders.interact(sp, this);
        }
        return InteractionResult.SUCCESS;
    }

    /** Whether this trader or captain deals with the player (alignment with its faction). */
    public boolean willDealWith(Player player) {
        NpcType type = npcType();
        if (type == null) {
            return false;
        }
        return faction().map(f -> Alignment.get(player, f) >= type.tradeAlignment()).orElse(true);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) {
            // the aggressive flag syncs to clients: the music turns to fight music near an NPC that's fighting.
            // Vanilla's melee goal sets it, ranged and custom behaviours don't, so it follows the target here.
            LivingEntity target = getTarget();
            setAggressive(target != null && target.isAlive());
            tickQuestOffer();
            for (CreatureBehaviour b : behaviours) {
                b.tick(this);
            }
        }
        if (!level().isClientSide && speechTicks > 0 && --speechTicks == 0) {
            entityData.set(SPEECH, Component.empty());
        }
        if (!level().isClientSide && tradingPlayer != null) {
            if (!tradingPlayer.isAlive() || tradingPlayer.distanceTo(this) > DEAL_DISTANCE
                    || !(tradingPlayer.containerMenu instanceof TraderMenu
                            || tradingPlayer.containerMenu instanceof CoinExchangeMenu
                            || tradingPlayer.containerMenu == tradingPlayer.inventoryMenu && tradeGrace-- > 0)) {
                setTradingPlayer(null);
            } else {
                getNavigation().stop();
                getLookControl().setLookAt(tradingPlayer);
            }
        }
    }

    // ---------------------------------------------------------------- trading (LOTR's trade screens, Traders)

    /** Ticks it keeps facing a player who has the Talk/Trade/Exchange screen open (no menu on the server yet). */
    private int tradeGrace;

    public void setTradingPlayer(@Nullable Player player) {
        tradingPlayer = player;
        tradeGrace = 200;
    }

    @Nullable
    public Player getTradingPlayer() {
        return tradingPlayer;
    }

    /** What it sells and buys (made once per trader; uses are counted while it stays loaded). */
    public NpcTrading.Deals deals() {
        if (deals == null) {
            deals = NpcTrading.deals(this);
        }
        return deals;
    }

    /** "Tod Hornblower, the Bree-hobbit Innkeeper", as LOTR's trade screens title it. */
    public Component tradeTitle() {
        return personName.isEmpty() ? typeName()
                : Component.literal(personName + ", ").append(Component.translatableWithFallback(
                        "npc.lotr_port.the", "the")).append(" ").append(typeName());
    }

    /** A trade went through: LOTR's coin jingle (LOTREntityNPC.playTradeSound). */
    public void traded() {
        ambientSoundTime = -getAmbientSoundInterval();
        LotrSounds.playAt(level(), getX(), getY(), getZ(), "event.trade", SoundSource.NEUTRAL, 1f, 1f);
    }

    /** A bare {@code /summon lotr_port:npc} (no NpcType) becomes a random type instead of a blank figure. */
    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level,
            net.minecraft.world.DifficultyInstance difficulty, net.minecraft.world.entity.MobSpawnType reason,
            net.minecraft.world.entity.SpawnGroupData data) {
        data = super.finalizeSpawn(level, difficulty, reason, data);
        if (entityData.get(TYPE).isEmpty() && !NpcData.types().isEmpty()) {
            var ids = new java.util.ArrayList<>(NpcData.types().keySet());
            ResourceLocation id = ids.get(random.nextInt(ids.size()));
            setNpcType(id, NpcData.types().get(id));
        }
        return data;
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("NpcType", entityData.get(TYPE));
        tag.putString("Skin", entityData.get(SKIN));
        tag.putBoolean("TallSkin", entityData.get(TALL_SKIN));
        tag.putString("Model", entityData.get(MODEL));
        tag.putFloat("Width", entityData.get(WIDTH));
        tag.putFloat("Height", entityData.get(HEIGHT));
        tag.putFloat("RenderScale", entityData.get(RENDER_SCALE));
        tag.put("CreatureState", entityData.get(STATE).copy());
        tag.putString("PersonName", personName);
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        if (garrison != null) {
            tag.putUUID("Garrison", garrison);
        }
        tag.putString("Order", command.name());
        if (questOfferTicks > 0) {
            tag.putInt("QuestOfferTicks", questOfferTicks);
            tag.putInt("QuestOfferColor", entityData.get(QUEST_OFFER));
            if (offeredQuest != null) {
                com.porcupinestudios.lotrport.quest.ActiveQuest.CODEC
                        .encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, offeredQuest).result()
                        .ifPresent(t -> tag.put("OfferedQuest", t));
            }
        }
        if (guardPos != null) {
            tag.put("GuardPos", NbtUtils.writeBlockPos(guardPos));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(TYPE, tag.getString("NpcType"));
        entityData.set(SKIN, tag.getString("Skin"));
        entityData.set(TALL_SKIN, tag.getBoolean("TallSkin"));
        // saves from before the model field: take it from the type
        String model = tag.getString("Model");
        if (model.isEmpty()) {
            ResourceLocation typeId = ResourceLocation.tryParse(tag.getString("NpcType"));
            NpcType type = typeId == null ? null : NpcData.type(typeId).orElse(null);
            model = type == null ? "human" : type.model();
        }
        entityData.set(MODEL, model);
        entityData.set(STATE, tag.getCompound("CreatureState"));
        ResourceLocation loadedType = ResourceLocation.tryParse(tag.getString("NpcType"));
        NpcType loaded = loadedType == null ? null : NpcData.type(loadedType).orElse(null);
        if (loaded != null) {
            behaviours = Behaviours.of(loaded);
            behaviours.forEach(b -> b.addGoals(this));
        }
        if (tag.contains("Width")) {
            entityData.set(WIDTH, tag.getFloat("Width"));
            entityData.set(HEIGHT, tag.getFloat("Height"));
            entityData.set(RENDER_SCALE, tag.getFloat("RenderScale"));
        } else {
            ResourceLocation typeId = ResourceLocation.tryParse(tag.getString("NpcType"));
            NpcData.type(typeId == null ? LotrPort.id("none") : typeId).ifPresent(this::setBody);
        }
        personName = tag.getString("PersonName");
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        garrison = tag.hasUUID("Garrison") ? tag.getUUID("Garrison") : null;
        try {
            command = Order.valueOf(tag.getString("Order"));
        } catch (IllegalArgumentException e) {
            command = Order.NONE;
        }
        guardPos = NbtUtils.readBlockPos(tag, "GuardPos").orElse(null);
        questOfferTicks = tag.getInt("QuestOfferTicks");
        entityData.set(QUEST_OFFER, questOfferTicks > 0 ? tag.getInt("QuestOfferColor") : -1);
        offeredQuest = questOfferTicks > 0 && tag.contains("OfferedQuest")
                ? com.porcupinestudios.lotrport.quest.ActiveQuest.CODEC
                        .parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("OfferedQuest")).result().orElse(null)
                : null;
        // Structure templates hold only the type and "Fresh": roll skin, gear and name when placed.
        // and plain /summon with just an NpcType (no saved Skin yet) rolls the same way
        if ((tag.getBoolean("Fresh") || !tag.contains("Skin")) && !level().isClientSide) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("NpcType"));
            Optional<NpcType> type = id == null ? Optional.empty() : NpcData.type(id);
            if (type.isPresent()) {
                setNpcType(id, type.get());
            }
        }
    }

    /** A colonist's task place (their bed's house, workplace, the Hall...); null for none. */
    public void setTaskTarget(BlockPos pos) {
        taskTarget = pos;
    }

    public BlockPos taskTarget() {
        return taskTarget;
    }

    /** Walks a colonist to their task's place, then lets them potter about near it (the stroll goal). */
    private final class TaskGoal extends Goal {
        private static final double NEAR = 5;

        TaskGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return taskTarget != null && command == Order.NONE && tradingPlayer == null
                    && distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(taskTarget)) > NEAR * NEAR;
        }

        @Override
        public boolean canContinueToUse() {
            return taskTarget != null && !getNavigation().isDone()
                    && distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(taskTarget)) > 2.5 * 2.5;
        }

        @Override
        public void start() {
            getNavigation().moveTo(taskTarget.getX() + 0.5, taskTarget.getY(), taskTarget.getZ() + 0.5, 0.9);
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    // ---------------------------------------------------------------- goals for hired units

    /** Walks after the owner; catches up by teleport when far behind, as tamed wolves do. */
    private final class FollowOwnerGoal extends Goal {
        FollowOwnerGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            Player o = ownerPlayer();
            return command == Order.FOLLOW && o != null && !o.isSpectator() && distanceTo(o) > 5;
        }

        @Override
        public boolean canContinueToUse() {
            Player o = ownerPlayer();
            return command == Order.FOLLOW && o != null && distanceTo(o) > 2.5 && !getNavigation().isDone();
        }

        @Override
        public void start() {
            follow();
        }

        @Override
        public void tick() {
            Player o = ownerPlayer();
            if (o == null) {
                return;
            }
            getLookControl().setLookAt(o, 10f, getMaxHeadXRot());
            if (distanceTo(o) > 24 && o.onGround()) {
                teleportTo(o.getX(), o.getY(), o.getZ());
                getNavigation().stop();
            } else if (tickCount % 10 == 0) {
                follow();
            }
        }

        private void follow() {
            Player o = ownerPlayer();
            if (o != null) {
                getNavigation().moveTo(o, 1.1);
            }
        }
    }

    /** Stays near the spot it was told to guard. */
    private final class GuardGoal extends Goal {
        GuardGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return command == Order.GUARD && guardPos != null && getTarget() == null
                    && guardPos.distToCenterSqr(position()) > 9;
        }

        @Override
        public void start() {
            getNavigation().moveTo(guardPos.getX() + 0.5, guardPos.getY(), guardPos.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return command == Order.GUARD && !getNavigation().isDone();
        }
    }

    /** Attacks whatever hurt its owner, or whatever its owner attacked. */
    private final class DefendOwnerGoal extends TargetGoal {
        private int lastHurtBy;
        private int lastHurt;
        @Nullable
        private LivingEntity chosen;

        DefendOwnerGoal() {
            super(LotrNpc.this, false);
            setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            Player o = ownerPlayer();
            if (o == null || command == Order.NONE) {
                return false;
            }
            LivingEntity attacker = o.getLastHurtByMob();
            if (attacker != null && o.getLastHurtByMobTimestamp() != lastHurtBy && fair(attacker)) {
                chosen = attacker;
                return true;
            }
            LivingEntity victim = o.getLastHurtMob();
            if (victim != null && o.getLastHurtMobTimestamp() != lastHurt && fair(victim)) {
                chosen = victim;
                return true;
            }
            return false;
        }

        private boolean fair(LivingEntity e) {
            return e != LotrNpc.this && !sameSide(e)
                    && canAttack(e, TargetingConditions.DEFAULT);
        }

        @Override
        public void start() {
            Player o = ownerPlayer();
            if (o != null) {
                lastHurtBy = o.getLastHurtByMobTimestamp();
                lastHurt = o.getLastHurtMobTimestamp();
            }
            mob.setTarget(chosen);
            super.start();
        }
    }
}
