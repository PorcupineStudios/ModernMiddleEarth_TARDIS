package com.porcupinestudios.ringbearer.api.disguise;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.data.MergedJsonLoader;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Disguises: any living thing, players included, looking like any other (api/docs/disguises.md). Used by the
 * Teselecta and the Zygons. A disguise is one saved, synced value on the wearer ({@link Disguise}); its size, voice,
 * shown name and which mobs hunt it follow from the creature it shows ({@link Puppets}).
 */
public final class Disguises {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, RingBearerApi.MOD_ID);

    public static final Supplier<AttachmentType<Disguise>> DATA = ATTACHMENTS.register("disguise",
            () -> AttachmentType.builder(() -> Disguise.NONE)
                    .serialize(Disguise.CODEC, d -> !d.isNone())
                    .sync(Disguise.STREAM_CODEC)
                    .build());

    /** Creatures nobody can copy. */
    public static final TagKey<EntityType<?>> CANNOT_BE_COPIED =
            TagKey.create(Registries.ENTITY_TYPE, RingBearerApi.id("cannot_be_copied"));

    private static volatile DisguiseSettings settings = DisguiseSettings.EMPTY;
    private static final List<BiPredicate<LivingEntity, LivingEntity>> SEERS = new CopyOnWriteArrayList<>();

    private Disguises() {}

    public static void register(IEventBus modBus, IEventBus gameBus) {
        ATTACHMENTS.register(modBus);
        gameBus.addListener((AddReloadListenerEvent e) -> e.addListener(new MergedJsonLoader("ringbearer/disguise",
                "settings", json -> settings = DisguiseSettings.read(json))));
        gameBus.addListener(Disguises::onSize);
        gameBus.addListener(Disguises::onJoin);
        DisguisePerception.register(gameBus);
        DisguiseCommand.register(gameBus);
    }

    static DisguiseSettings settings() {
        return settings;
    }

    /** What {@code entity} is disguised as, {@link Disguise#NONE} when it isn't. Both sides. */
    public static Disguise get(Entity entity) {
        Disguise d = entity.getExistingDataOrNull(DATA);
        return d == null ? Disguise.NONE : d;
    }

    public static boolean isDisguised(Entity entity) {
        return !get(entity).isNone();
    }

    /** Whether {@code target} can be copied at all. */
    public static boolean canCopy(LivingEntity target) {
        return isDisguised(target) || !target.getType().is(CANNOT_BE_COPIED);
    }

    /**
     * A disguise as {@code target} looks now (server side). Copying something disguised copies what it shows, not what
     * it is. The name is kept only when it is a name of its own (a player's, a name tag).
     */
    public static Optional<Disguise> of(LivingEntity target) {
        Disguise worn = get(target);
        if (!worn.isNone()) {
            return Optional.of(worn.withStyle(Disguise.PLAIN));
        }
        if (!canCopy(target)) {
            return Optional.empty();
        }
        ResourceLocation type = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (target instanceof Player player) {
            CompoundTag look = new CompoundTag();
            ListTag hands = new ListTag();
            hands.add(player.getMainHandItem().saveOptional(player.registryAccess()));
            hands.add(player.getOffhandItem().saveOptional(player.registryAccess()));
            ListTag armour = new ListTag();
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.FEET, EquipmentSlot.LEGS,
                    EquipmentSlot.CHEST, EquipmentSlot.HEAD}) {
                armour.add(player.getItemBySlot(slot).saveOptional(player.registryAccess()));
            }
            look.put("HandItems", hands);
            look.put("ArmorItems", armour);
            return Optional.of(new Disguise(type, look, Optional.of(player.getName()),
                    Optional.of(new ResolvableProfile(player.getGameProfile())), Disguise.PLAIN));
        }
        CompoundTag saved = target.saveWithoutId(new CompoundTag());
        CompoundTag look = trim(saved);
        AttributeInstance scale = target.getAttribute(Attributes.SCALE);
        if (scale != null && scale.getBaseValue() != 1) { // born big or small: a hobbit is copied as one
            CompoundTag size = new CompoundTag();
            size.putString("id", BuiltInRegistries.ATTRIBUTE.getKey(Attributes.SCALE.value()).toString());
            size.putDouble("base", scale.getBaseValue());
            ListTag sizes = new ListTag();
            sizes.add(size);
            look.put("attributes", sizes);
        }
        if (look.sizeInBytes() > settings.maxBytes()) {
            look = new CompoundTag();
        }
        return Optional.of(new Disguise(type, look, Optional.ofNullable(target.getCustomName()), Optional.empty(),
                Disguise.PLAIN));
    }

    /** A disguise as an ordinary creature of {@code type}. */
    public static Disguise of(EntityType<?> type) {
        return new Disguise(BuiltInRegistries.ENTITY_TYPE.getKey(type), new CompoundTag(), Optional.empty(),
                Optional.empty(), Disguise.PLAIN);
    }

    /** How big a disguise makes its wearer. */
    public static EntityDimensions size(Level level, Disguise d) {
        return Puppets.size(level, d);
    }

    private static CompoundTag trim(CompoundTag saved) {
        CompoundTag look = saved.copy();
        settings.strip().forEach(look::remove);
        // of the attachments only the variant shows (a Cyber-Cow is copied as one)
        CompoundTag attachments = look.getCompound("neoforge:attachments");
        look.remove("neoforge:attachments");
        String variant = NeoForgeRegistries.ATTACHMENT_TYPES.getKey(MobVariants.MARK.get()).toString();
        if (attachments.contains(variant, Tag.TAG_COMPOUND)) {
            CompoundTag kept = new CompoundTag();
            kept.put(variant, attachments.get(variant));
            look.put("neoforge:attachments", kept);
        }
        return look;
    }

    /** Puts a disguise on, or changes it (server side). {@link Disguise#NONE} drops it. */
    public static void apply(LivingEntity wearer, Disguise disguise) {
        if (wearer.level().isClientSide) {
            return;
        }
        Disguise before = get(wearer);
        if (before.equals(disguise)) {
            return;
        }
        wearer.setData(DATA, disguise);
        wearer.syncData(DATA);
        wearer.refreshDimensions();
        DisguisePerception.changed(wearer);
        NeoForge.EVENT_BUS.post(new DisguiseChangedEvent(wearer, before, disguise));
    }

    public static void clear(LivingEntity wearer) {
        apply(wearer, Disguise.NONE);
    }

    /**
     * Adds something that sees through disguises: {@code (viewer, wearer)} true means that viewer (a player holding a
     * detector, a mob that can smell the difference) sees the wearer as it is. Register at start-up; asked on both
     * sides, and on the client on every frame, so keep it cheap.
     */
    public static void addSeer(BiPredicate<LivingEntity, LivingEntity> seer) {
        SEERS.add(seer);
    }

    public static boolean seesThrough(LivingEntity viewer, LivingEntity wearer) {
        for (BiPredicate<LivingEntity, LivingEntity> seer : SEERS) {
            if (seer.test(viewer, wearer)) {
                return true;
            }
        }
        return false;
    }

    /** The name a disguised creature goes by: its own given one, else what kind of creature it shows. */
    public static Component shownName(LivingEntity wearer) {
        Disguise d = get(wearer);
        if (d.isNone()) {
            return wearer.getName();
        }
        if (d.name().isPresent()) {
            return d.name().get();
        }
        LivingEntity puppet = Puppets.of(wearer);
        return puppet != null ? puppet.getName()
                : BuiltInRegistries.ENTITY_TYPE.get(d.type()).getDescription();
    }

    /** The wearer is as big as what it shows. A player shown as a player keeps the player's own crouch and swim sizes. */
    private static void onSize(EntityEvent.Size e) {
        if (!(e.getEntity() instanceof LivingEntity wearer)) {
            return;
        }
        Disguise d = get(wearer);
        if (d.isNone() || e.getPose() == Pose.SLEEPING || e.getPose() == Pose.DYING
                || wearer instanceof Player && Puppets.isPlayer(d)) {
            return;
        }
        e.setNewSize(Puppets.size(wearer.level(), d));
    }

    private static void onJoin(EntityJoinLevelEvent e) {
        if (e.getEntity() instanceof LivingEntity wearer && isDisguised(wearer)) {
            wearer.refreshDimensions(); // the size was worked out before the saved disguise was read
            if (wearer instanceof ServerPlayer player) {
                player.syncData(DATA);
            }
        }
    }
}
