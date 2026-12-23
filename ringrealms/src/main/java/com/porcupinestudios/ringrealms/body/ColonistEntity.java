package com.porcupinestudios.ringrealms.body;

import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * A colonist's body: it walks, works and sleeps while a player is near, and points at its colonist by id. It is
 * never saved; the colony makes bodies again when it is next seen ({@code sim/Bodies}).
 */
public class ColonistEntity extends PathfinderMob {
    private static final EntityDataAccessor<String> SKIN =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> SLIM =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.BOOLEAN);
    /** The work animation playing now ({@code ns:name}), or empty; set by {@link ActivityGoal}. */
    private static final EntityDataAccessor<String> ANIM =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.STRING);

    /** Sitting on a seat off work ({@link OffWork}): drawn with legs forward, a little lower. */
    private static final EntityDataAccessor<Boolean> SITTING =
            SynchedEntityData.defineId(ColonistEntity.class, EntityDataSerializers.BOOLEAN);
    private UUID colonyId;
    private ActivityGoal activity;
    private UUID colonistId;
    /** Who this is when it is nobody's colonist: somebody made up ({@code sim/Towns}). */
    private Colonist.Who newcomer;

    public ColonistEntity(EntityType<? extends ColonistEntity> type, Level level) {
        super(type, level);
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
            nav.setCanPassDoors(true);
        }
        setPersistenceRequired();
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            setDropChance(slot, 0); // tools are only shown, never taken from the stores
        }
    }

    /** Colonists walk their own fields: they never trample farmland (and the crop on it) to dirt. */
    @Override
    public boolean canTrample(net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos,
            float fallDistance) {
        return false;
    }

    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new ColonistNavigation(this, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.5)
                .add(Attributes.FOLLOW_RANGE, 48);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SKIN, "");
        builder.define(SLIM, false);
        builder.define(ANIM, "");
        builder.define(SITTING, false);
    }

    public boolean sitting() {
        return entityData.get(SITTING);
    }

    public void setSitting(boolean sit) {
        if (sitting() != sit) {
            entityData.set(SITTING, sit);
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
        activity = new ActivityGoal(this);
        goalSelector.addGoal(2, activity);
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 6));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
    }

    public void bind(UUID colony, Colonist c, String skin, boolean slim, float scale) {
        this.colonyId = colony;
        this.colonistId = c.id();
        entityData.set(SKIN, skin);
        entityData.set(SLIM, slim);
        var attr = getAttribute(Attributes.SCALE);
        if (attr != null) {
            attr.setBaseValue(scale);
        }
        setCustomName(net.minecraft.network.chat.Component.literal(c.name()));
    }

    /** Wears the armour and off-hand item from the colonist's inventory (the tool hand is the work goal's). */
    public void dress(Colonist c) {
        int[] slots = {Colonist.HEAD, Colonist.CHEST, Colonist.LEGS, Colonist.FEET, Colonist.OFF_HAND};
        net.minecraft.world.entity.EquipmentSlot[] to = {net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.entity.EquipmentSlot.OFFHAND};
        for (int i = 0; i < slots.length; i++) {
            net.minecraft.world.item.ItemStack want = c.inventory.get(slots[i]);
            if (!net.minecraft.world.item.ItemStack.matches(getItemBySlot(to[i]), want)) {
                setItemSlot(to[i], want.copy());
            }
        }
    }

    /** What a right-click on a colonist opens. */
    public enum Click { CARD, MARKET }

    /**
     * Talk to people, not blocks (plan {@code ring-realms-ux.md}, slice 4): a plain right-click opens the colonist's
     * card, or the market when they are a merchant at an open market near its plaque; shift-right-click always opens
     * the card (so a merchant's card is still reachable).
     */
    public Click clickTarget(Player player) {
        if (player.isShiftKeyDown()) {
            return Click.CARD;
        }
        return merchantPlaque().filter(p -> player.distanceToSqr(p.getCenter()) <= 16 * 16).isPresent() ? Click.MARKET
                : Click.CARD;
    }

    /** The market's plaque when this colonist keeps an open market and is at work there (within 12 blocks). */
    public java.util.Optional<net.minecraft.core.BlockPos> merchantPlaque() {
        return colony().flatMap(c -> {
            if (com.porcupinestudios.ringrealms.sim.Market.closed(c) != null
                    || com.porcupinestudios.ringrealms.sim.Market.merchants(c).stream()
                            .noneMatch(m -> m.id().equals(colonistId))) {
                return java.util.Optional.empty();
            }
            return com.porcupinestudios.ringrealms.sim.Market.room(c).map(r -> r.marker())
                    .filter(p -> distanceToSqr(p.getCenter()) <= 12 * 12);
        });
    }

    @Override
    protected net.minecraft.world.InteractionResult mobInteract(Player player, net.minecraft.world.InteractionHand hand) {
        if (hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return super.mobInteract(player, hand);
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (clickTarget(player) == Click.MARKET) {
                var c = colony().orElseThrow();
                com.porcupinestudios.ringrealms.net.RRNet.openMarket(sp, c, merchantPlaque().orElseThrow(), null);
            } else {
                com.porcupinestudios.ringrealms.menu.ColonistMenu.open(sp, this);
            }
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** What the body is doing, in words (tests print it when they fail). */
    public String debug() {
        return blockPosition().toShortString() + " " + (activity == null ? "" : activity.debug());
    }

    public UUID colonyId() {
        return colonyId;
    }

    public UUID colonistId() {
        return colonistId;
    }

    public String skin() {
        return entityData.get(SKIN);
    }

    public boolean slim() {
        return entityData.get(SLIM);
    }

    public String animation() {
        return entityData.get(ANIM);
    }

    public void setAnimation(String anim) {
        if (!entityData.get(ANIM).equals(anim)) {
            entityData.set(ANIM, anim);
        }
    }

    /** The colony and colonist this body is for, on the server. */
    public Optional<Colony> colony() {
        if (colonyId == null || !(level() instanceof ServerLevel sl)) {
            return Optional.empty();
        }
        return Colonies.get(sl.getServer()).get(colonyId);
    }

    public Optional<Colonist> colonist() {
        return colony().flatMap(c -> c.colonist(colonistId));
    }

    /** Who this is when it is nobody's colonist yet: somebody made up for an impostor to look like. */
    public Optional<Colonist.Who> newcomer() {
        return Optional.ofNullable(newcomer);
    }

    public void setNewcomer(Colonist.Who who) {
        newcomer = who;
    }

    /**
     * Never saved with the world, but whoever copies a colonist's look (a disguise) reads it from here: "Skin" and
     * "Slim", and for a made-up newcomer who they are, "Newcomer".
     */
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Skin", skin());
        tag.putBoolean("Slim", slim());
        if (newcomer != null) {
            Colonist.Who.CODEC.codec().encodeStart(NbtOps.INSTANCE, newcomer).result().ifPresent(t -> tag.put("Newcomer", t));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(SKIN, tag.getString("Skin"));
        entityData.set(SLIM, tag.getBoolean("Slim"));
        newcomer = tag.contains("Newcomer") ? Colonist.Who.CODEC.codec().parse(NbtOps.INSTANCE, tag.get("Newcomer")).result()
                .orElse(null) : null;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /**
     * Bodies are put where schedules say, so the world's accidents (a spawn inside a wall, a fall off a roof the path
     * crossed, drowning in a farm's water) don't touch them: those would kill the colonist for a body's mistake.
     * Attacks, fire, lava and the void still do.
     */
    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.CRAMMING) || source.is(DamageTypeTags.IS_FALL)
                || source.is(DamageTypeTags.IS_DROWNING) || super.isInvulnerableTo(source);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel sl) {
            colony().ifPresent(col -> colonist().ifPresent(c -> {
                // what they wore and carried falls where they fell
                for (int i = 0; i < c.inventory.size(); i++) {
                    if (!c.inventory.get(i).isEmpty()) {
                        spawnAtLocation(c.inventory.get(i));
                        c.inventory.set(i, net.minecraft.world.item.ItemStack.EMPTY);
                    }
                }
                ColonySim.die(sl, col, c, sl.getServer().overworld().getGameTime(),
                        "killed: " + source.getLocalizedDeathMessage(this).getString());
                Colonies.get(sl.getServer()).setDirty();
            }));
        }
    }

    @Override
    public void tick() {
        super.tick();
        // a freed stranger stays a minute before going their own way
        if (!level().isClientSide && tickCount % (newcomer != null ? 1200 : 100) == 0 && colonist().map(c -> !c.alive).orElse(true)) {
            discard();
        }
    }
}
