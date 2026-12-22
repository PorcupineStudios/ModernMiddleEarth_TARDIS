package com.porcupinestudios.tardisrb.creature.vashta;

import com.mojang.serialization.Codec;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.gear.ContainmentJarItem;
import com.porcupinestudios.tardisrb.creature.vashta.gear.ExpeditionSuit;
import com.porcupinestudios.tardisrb.creature.vashta.gear.NeuralRelayItem;
import com.porcupinestudios.tardisrb.creature.vashta.gear.PhotonTorchItem;
import com.porcupinestudios.tardisrb.creature.vashta.gear.ShadowCounterItem;
import com.porcupinestudios.tardisrb.creature.vashta.gear.SunlampBlock;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Vashta Nerada (docs/plans/vashta-nerada.md): everything they register, and the events that run them. The one
 * line outside this package is {@link #register} in {@link TardisRB}.
 */
public final class VashtaContent {
    private static final DeferredRegister<EntityType<?>> ENTITIES = of(Registries.ENTITY_TYPE);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = of(Registries.SOUND_EVENT);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = of(Registries.ARMOR_MATERIAL);
    private static final DeferredRegister<CreativeModeTab> TABS = of(Registries.CREATIVE_MODE_TAB);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = of(Registries.DATA_COMPONENT_TYPE);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            of(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.ATTACHMENT_TYPES);

    public static final DeferredHolder<EntityType<?>, EntityType<VashtaSwarm>> SWARM = ENTITIES.register(
            "vashta_nerada", () -> EntityType.Builder.of(VashtaSwarm::new, MobCategory.MONSTER).sized(0.8F, 0.2F)
                    .eyeHeight(0.1F).clientTrackingRange(8).updateInterval(2).build("vashta_nerada"));
    public static final DeferredHolder<EntityType<?>, EntityType<SwarmSuit>> SUIT = ENTITIES.register(
            "vashta_suit", () -> EntityType.Builder.of(SwarmSuit::new, MobCategory.MONSTER).sized(0.6F, 1.95F)
                    .eyeHeight(1.7F).clientTrackingRange(8).build("vashta_suit"));

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Shadowed.State>> SHADOW =
            ATTACHMENTS.register("vashta_shadow", () -> AttachmentType.builder(() -> Shadowed.State.NONE)
                    .serialize(Shadowed.State.CODEC, s -> !s.none()).sync(Shadowed.State.STREAM).build());
    /** Mass of the swarm in a jar. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> JARRED = COMPONENTS.register(
            "vashta_mass", () -> DataComponentType.<Float>builder().persistent(Codec.FLOAT)
                    .networkSynchronized(ByteBufCodecs.FLOAT).build());

    public static final DeferredHolder<SoundEvent, SoundEvent> WHISPER = sound("whisper");
    public static final DeferredHolder<SoundEvent, SoundEvent> STRIP = sound("strip");
    public static final DeferredHolder<SoundEvent, SoundEvent> LATCH = sound("latch");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCATTER = sound("scatter");
    public static final DeferredHolder<SoundEvent, SoundEvent> SNUFF = sound("snuff");
    public static final DeferredHolder<SoundEvent, SoundEvent> TICK = sound("tick");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM = sound("beam");

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> SUIT_MATERIAL = MATERIALS.register(
            "expedition_suit", ExpeditionSuit::material);
    public static final DeferredItem<ArmorItem> HELMET = armour("helmet", ArmorItem.Type.HELMET);
    public static final DeferredItem<ArmorItem> CHEST = armour("chestplate", ArmorItem.Type.CHESTPLATE);
    public static final DeferredItem<ArmorItem> LEGS = armour("leggings", ArmorItem.Type.LEGGINGS);
    public static final DeferredItem<ArmorItem> BOOTS = armour("boots", ArmorItem.Type.BOOTS);

    public static final DeferredItem<Item> TORCH = ITEMS.register("photon_torch",
            () -> new PhotonTorchItem(new Item.Properties().durability(600)));
    public static final DeferredItem<Item> COUNTER = ITEMS.register("shadow_counter",
            () -> new ShadowCounterItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> RELAY = ITEMS.register("neural_relay",
            () -> new NeuralRelayItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> JAR = ITEMS.register("containment_jar",
            () -> new ContainmentJarItem(new Item.Properties().stacksTo(16)));
    /** What a burned swarm leaves: the husks of the smallest hunters there are. */
    public static final DeferredItem<Item> SPORES = ITEMS.registerSimpleItem("vashta_spores");
    public static final DeferredBlock<SunlampBlock> SUNLAMP = BLOCKS.register("sunlamp",
            () -> new SunlampBlock(BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.COPPER)
                    .lightLevel(s -> s.getValue(SunlampBlock.LIT) ? 15 : 0)));
    static {
        ITEMS.registerSimpleBlockItem(SUNLAMP);
        ITEMS.register("vashta_nerada_spawn_egg", () -> new DeferredSpawnEggItem(SWARM, 0x0B090F, 0x2A2433,
                new Item.Properties()));
        ITEMS.register("vashta_suit_spawn_egg", () -> new DeferredSpawnEggItem(SUIT, 0xD9D2BF, 0x0B090F,
                new Item.Properties()));
        TABS.register("vashta_nerada", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.tardis_rb.vashta_nerada"))
                .icon(() -> new ItemStack(HELMET.get()))
                .displayItems((params, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get()))).build());
    }

    /** What each body wore as it died, until its drops fall in the same tick. */
    private static final Map<UUID, Map<EquipmentSlot, ItemStack>> WORN = new HashMap<>();

    private VashtaContent() {}

    private static <T> DeferredRegister<T> of(net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<T>> key) {
        return DeferredRegister.create(key, TardisRB.MOD_ID);
    }

    /** Sounds are in their own asset namespace, {@code assets/tardis_rb_vashta/sounds.json}. */
    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register("vashta/" + name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath("tardis_rb_vashta", name)));
    }

    private static DeferredItem<ArmorItem> armour(String piece, ArmorItem.Type type) {
        return ITEMS.register("expedition_suit_" + piece, () -> new ArmorItem(SUIT_MATERIAL, type,
                new Item.Properties().durability(type.getDurability(18))));
    }

    public static void register(IEventBus modBus) {
        for (DeferredRegister<?> r : List.of(ENTITIES, BLOCKS, ITEMS, SOUNDS, MATERIALS, TABS, COMPONENTS, ATTACHMENTS)) {
            r.register(modBus);
        }
        modBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(SWARM.get(), VashtaSwarm.attributes().build());
            e.put(SUIT.get(), SwarmSuit.attributes().build());
        });
        VashtaTuning.register();
        VashtaNet.register(modBus);
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener((RegisterCommandsEvent e) -> VashtaCommand.register(e.getDispatcher()));
        game.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.isAlive()) {
                Shadowed.tick(p);
                HiveDirector.tick(p);
            }
        });
        game.addListener((ServerChatEvent e) -> Echo.heard(e.getPlayer().getUUID(), e.getRawText()));
        game.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            Shadowed.forget(e.getEntity().getUUID());
            Echo.forget(e.getEntity().getUUID());
        });
        game.addListener((ServerStoppedEvent e) -> {
            Hives.clear();
            HiveDirector.clear();
            WORN.clear();
        });
        game.addListener(VashtaContent::felled);
        game.addListener(EventPriority.LOWEST, VashtaContent::died);
        game.addListener(EventPriority.LOWEST, VashtaContent::dropped);
    }

    /** A log cut on a hive's ground makes it angry, and can break a pledge. */
    private static void felled(BlockEvent.BreakEvent e) {
        if (!(e.getPlayer() instanceof ServerPlayer p) || !e.getState().is(BlockTags.LOGS)) {
            return;
        }
        Hives.forest(p.serverLevel(), e.getPos()).ifPresent(h -> {
            if (HiveMemory.get(p.server).felled(h.id(), p.getUUID())) {
                Shadowed.say(p, "broken", "You broke your word. Every shadow turns towards you.");
                p.serverLevel().playSound(null, p.blockPosition(), LATCH.get(),
                        net.minecraft.sounds.SoundSource.HOSTILE, 1.5F, 0.6F);
            }
        });
    }

    private static void died(LivingDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (!(dead.level() instanceof ServerLevel level)) {
            return;
        }
        boolean eaten = e.getSource().is(Prey.DAMAGE);
        if (eaten) {
            Map<EquipmentSlot, ItemStack> worn = new EnumMap<>(EquipmentSlot.class);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (slot.isArmor() && !dead.getItemBySlot(slot).isEmpty()) {
                    worn.put(slot, dead.getItemBySlot(slot).copy());
                }
            }
            WORN.put(dead.getUUID(), worn);
            NeoForge.EVENT_BUS.post(new VashtaEvent.Devoured(dead));
        } else if (dead instanceof ServerPlayer p && !Shadowed.get(p).none()) {
            // killed by something else: the shadow is left without a body to follow
            Shadowed.State s = Shadowed.get(p);
            VashtaSwarm.release(level, p.position(), s.mass(), s.hive());
        }
    }

    /**
     * The eaten leave bones, and those in helmet and chestplate get up again as a {@link SwarmSuit} in their own
     * armour: it is taken out of the drops, so beating the suit is how it comes back. Armour that wasn't going to
     * drop (kept inventories, a grave mod, a mob's luck) is worn as a copy that doesn't drop either.
     */
    private static void dropped(LivingDropsEvent e) {
        Prey.drops(e);
        Map<EquipmentSlot, ItemStack> worn = WORN.remove(e.getEntity().getUUID());
        if (worn == null || !e.getSource().is(Prey.DAMAGE) || !(e.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        LivingEntity dead = e.getEntity();
        Shadowed.State shadow = dead instanceof ServerPlayer p ? Shadowed.get(p) : Shadowed.State.NONE;
        VashtaSwarm killer = e.getSource().getEntity() instanceof VashtaSwarm s && s.isAlive() ? s : null;
        long hive = killer != null ? killer.hive() : shadow.hive();
        float fed = dead.getMaxHealth() * VashtaTuning.get().swarm().feedGain();
        float mass = Math.max(shadow.mass(), killer == null ? 0 : killer.mass() / 2) + fed;
        boolean rises = VashtaTuning.get().suit().enabled() && !dead.isBaby()
                && worn.containsKey(EquipmentSlot.HEAD) && worn.containsKey(EquipmentSlot.CHEST)
                && !(dead instanceof SwarmSuit);
        if (!rises) {
            if (!shadow.none()) {
                VashtaSwarm.release(level, dead.position(), mass, hive);
            }
            return;
        }
        Map<EquipmentSlot, SwarmSuit.Worn> gear = new EnumMap<>(EquipmentSlot.class);
        worn.forEach((slot, stack) -> {
            var drop = e.getDrops().stream().filter(d -> ItemStack.isSameItem(d.getItem(), stack)
                    && (!(dead instanceof Player) || ItemStack.matches(d.getItem(), stack))).findFirst();
            drop.ifPresent(d -> e.getDrops().remove(d));
            gear.put(slot, new SwarmSuit.Worn(drop.map(d -> d.getItem().copy()).orElse(stack), drop.isPresent() ? 2 : 0));
        });
        SwarmSuit.raise(level, dead, gear, mass, hive);
        if (killer != null) {
            killer.lose(killer.mass() / 2, null);
        }
    }

    /** Gives an advancement of this package ({@code tardis_rb:vashta/<name>}). */
    public static void award(ServerPlayer p, String name) {
        AdvancementHolder a = p.server.getAdvancements().get(TardisRB.id("vashta/" + name));
        if (a != null) {
            p.getAdvancements().getOrStartProgress(a).getRemainingCriteria()
                    .forEach(c -> p.getAdvancements().award(a, c));
        }
    }
}
