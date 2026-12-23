package com.porcupinestudios.tardisrb.creature.silence;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silence.block.FilterCoreBlock;
import com.porcupinestudios.tardisrb.creature.silence.block.FilterCoreBlockEntity;
import com.porcupinestudios.tardisrb.creature.silence.block.ShipConsoleBlock;
import com.porcupinestudios.tardisrb.creature.silence.block.ShipConsoleBlockEntity;
import com.porcupinestudios.tardisrb.creature.silence.block.TallyWallBlock;
import com.porcupinestudios.tardisrb.creature.silence.block.TransmitterBlock;
import com.porcupinestudios.tardisrb.creature.silence.block.TrapCameraBlock;
import com.porcupinestudios.tardisrb.creature.silence.block.TrapCameraBlockEntity;
import com.porcupinestudios.tardisrb.creature.silence.block.TransmitterBlockEntity;
import com.porcupinestudios.tardisrb.creature.silence.item.EyeDriveItem;
import com.porcupinestudios.tardisrb.creature.silence.item.NanoRecorderItem;
import com.porcupinestudios.tardisrb.creature.silence.item.PhotographItem;
import com.porcupinestudios.tardisrb.creature.silence.item.SidearmItem;
import com.porcupinestudios.tardisrb.creature.silence.item.TallyMarkerItem;
import com.porcupinestudios.tardisrb.creature.silence.world.HouseStructure;
import com.porcupinestudios.tardisrb.creature.silence.world.NestStructure;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The Silence: registration and wiring. How they work: {@code docs/plans/silence.md}; numbers:
 * {@link SilenceTuning}; what they can tell you to do: {@link Suggestion}.
 */
public final class Silence {
    /** Lang and sounds live in their own asset namespace, so this race's files clash with nobody's. */
    public static final String ASSETS = TardisRB.MOD_ID + "_silence";

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE,
            TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(
            Registries.BLOCK_ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ASSETS);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(
            Registries.ARMOR_MATERIAL, TardisRB.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(
            NeoForgeRegistries.ATTACHMENT_TYPES, TardisRB.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(
            Registries.DATA_COMPONENT_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<StructureType<?>> STRUCTURES = DeferredRegister.create(
            Registries.STRUCTURE_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(
            Registries.STRUCTURE_PIECE, TardisRB.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<SilentEntity>> SILENT = ENTITIES.register("silent",
            () -> EntityType.Builder.of(SilentEntity::new, MobCategory.MONSTER).sized(0.7F, 2.45F).eyeHeight(2.15F)
                    .clientTrackingRange(8).build("silent"));

    public static final DeferredHolder<EntityType<?>, EntityType<Confessor>> CONFESSOR = ENTITIES.register("confessor",
            () -> EntityType.Builder.of(Confessor::new, MobCategory.MONSTER).sized(0.84F, 2.94F).eyeHeight(2.58F)
                    .clientTrackingRange(10).fireImmune().build("confessor"));
    public static final DeferredHolder<EntityType<?>, EntityType<OrderAgent>> ORDER_AGENT = ENTITIES.register(
            "order_agent", () -> EntityType.Builder.of(OrderAgent::new, MobCategory.MONSTER).sized(0.6F, 1.8F)
                    .eyeHeight(1.62F).clientTrackingRange(8).build("order_agent"));

    public static final DeferredBlock<FilterCoreBlock> FILTER_CORE = BLOCKS.register("perception_filter_core",
            () -> new FilterCoreBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(8, 12)
                    .requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK).noOcclusion()
                    .lightLevel(s -> 5)));
    public static final DeferredBlock<TransmitterBlock> TRANSMITTER = BLOCKS.register("transmitter",
            () -> new TransmitterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 6)
                    .requiresCorrectToolForDrops().sound(SoundType.COPPER).noOcclusion()
                    .lightLevel(s -> s.getValue(TransmitterBlock.LIT) ? 7 : 0)));
    /** Deepslate somebody kept count on, in and round nests. */
    public static final DeferredBlock<Block> SCRATCHED = BLOCKS.registerSimpleBlock("scratched_deepslate",
            BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_BRICKS));
    /** Marks drawn on a wall with a tally marker; the marker adds to them by itself when one of them is near. */
    public static final DeferredBlock<TallyWallBlock> TALLY_WALL = BLOCKS.register("tally_wall",
            () -> new TallyWallBlock(BlockBehaviour.Properties.of().noCollission().instabreak().noOcclusion()
                    .sound(SoundType.CALCITE).pushReaction(PushReaction.DESTROY).noLootTable()));
    /** Photographs whatever of theirs walks in front of it, with nobody there to forget it. */
    public static final DeferredBlock<TrapCameraBlock> TRAP_CAMERA = BLOCKS.register("trap_camera",
            () -> new TrapCameraBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(1.5F)
                    .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .lightLevel(s -> s.getValue(TrapCameraBlock.FLASH) ? 15 : 0)));
    public static final Supplier<BlockEntityType<TrapCameraBlockEntity>> TRAP_CAMERA_BE = BLOCK_ENTITIES.register(
            "trap_camera", () -> BlockEntityType.Builder.of(TrapCameraBlockEntity::new, TRAP_CAMERA.get())
                    .build(null));
    public static final DeferredBlock<ShipConsoleBlock> SHIP_CONSOLE = BLOCKS.register("silence_ship_console",
            () -> new ShipConsoleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(6, 1200)
                    .requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK).noOcclusion()
                    .lightLevel(s -> s.getValue(ShipConsoleBlock.LIT) ? 9 : 0)));
    public static final Supplier<BlockEntityType<ShipConsoleBlockEntity>> SHIP_CONSOLE_BE = BLOCK_ENTITIES.register(
            "silence_ship_console", () -> BlockEntityType.Builder.of(ShipConsoleBlockEntity::new, SHIP_CONSOLE.get())
                    .build(null));
    public static final Supplier<BlockEntityType<FilterCoreBlockEntity>> FILTER_CORE_BE = BLOCK_ENTITIES.register(
            "perception_filter_core", () -> BlockEntityType.Builder.of(FilterCoreBlockEntity::new, FILTER_CORE.get())
                    .build(null));
    public static final Supplier<BlockEntityType<TransmitterBlockEntity>> TRANSMITTER_BE = BLOCK_ENTITIES.register(
            "transmitter", () -> BlockEntityType.Builder.of(TransmitterBlockEntity::new, TRANSMITTER.get())
                    .build(null));

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> EYE_DRIVE_MATERIAL = MATERIALS.register(
            "eye_drive", () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 0), 0, SoundEvents.ARMOR_EQUIP_NETHERITE,
                    () -> Ingredient.of(Items.COPPER_INGOT), List.of(new ArmorMaterial.Layer(
                            TardisRB.id("eye_drive"))), 0, 0));

    public static final DeferredItem<TallyMarkerItem> TALLY_MARKER = ITEMS.register("tally_marker",
            () -> new TallyMarkerItem(new Item.Properties().durability(128)));
    public static final DeferredItem<NanoRecorderItem> NANO_RECORDER = ITEMS.register("nano_recorder",
            () -> new NanoRecorderItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<EyeDriveItem> EYE_DRIVE = ITEMS.register("eye_drive",
            () -> new EyeDriveItem(EYE_DRIVE_MATERIAL, false, new Item.Properties().durability(600)));
    /** The Confessor's own: see {@link EyeDriveItem#unnoticed}. */
    public static final DeferredItem<EyeDriveItem> CONFESSOR_DRIVE = ITEMS.register("confessor_drive",
            () -> new EyeDriveItem(EYE_DRIVE_MATERIAL, true, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)
                    .fireResistant()));
    public static final DeferredItem<SidearmItem> SIDEARM = ITEMS.register("order_sidearm",
            () -> new SidearmItem(new Item.Properties().durability(180)));
    public static final DeferredItem<BlockItem> TRAP_CAMERA_ITEM = ITEMS.registerSimpleBlockItem(TRAP_CAMERA);
    /** Of one of them: held, it keeps you from forgetting. */
    public static final DeferredItem<PhotographItem> PHOTOGRAPH = ITEMS.register("silent_photograph",
            () -> new PhotographItem(new Item.Properties().durability(5)));
    public static final DeferredItem<Item> FILTER_SHARD = ITEMS.registerSimpleItem("filter_shard");
    public static final DeferredItem<BlockItem> TRANSMITTER_ITEM = ITEMS.registerSimpleBlockItem(TRANSMITTER);
    public static final DeferredItem<BlockItem> FILTER_CORE_ITEM = ITEMS.registerSimpleBlockItem(FILTER_CORE);
    public static final DeferredItem<BlockItem> SHIP_CONSOLE_ITEM = ITEMS.registerSimpleBlockItem(SHIP_CONSOLE);
    /** Out of their ship: full of time energy, which the TARDIS and time gear spend. */
    public static final DeferredItem<Item> SHIP_ROTOR = ITEMS.registerSimpleItem("silence_ship_rotor",
            new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));
    public static final DeferredItem<BlockItem> SCRATCHED_ITEM = ITEMS.registerSimpleBlockItem(SCRATCHED);
    public static final DeferredItem<Item> EGG = ITEMS.register("silent_spawn_egg", () -> new DeferredSpawnEggItem(
            SILENT, 0x17171C, 0xCDB9AC, new Item.Properties()));

    public static final DeferredItem<Item> AGENT_EGG = ITEMS.register("order_agent_spawn_egg",
            () -> new DeferredSpawnEggItem(ORDER_AGENT, 0x1B1C22, 0x8E939F, new Item.Properties()));
    public static final DeferredItem<Item> CONFESSOR_EGG = ITEMS.register("confessor_spawn_egg",
            () -> new DeferredSpawnEggItem(CONFESSOR, 0x0B0B0E, 0xE4DED2, new Item.Properties()));

    public static final Supplier<SoundEvent> SIDEARM_SHOT = sound("sidearm");
    public static final Supplier<SoundEvent> BREATH = sound("breath");
    public static final Supplier<SoundEvent> VOICE = sound("voice");
    public static final Supplier<SoundEvent> HURT = sound("hurt");
    public static final Supplier<SoundEvent> CHARGE = sound("charge");
    public static final Supplier<SoundEvent> DISCHARGE = sound("discharge");
    public static final Supplier<SoundEvent> SKIP = sound("skip");
    public static final Supplier<SoundEvent> RECORDER = sound("recorder");
    public static final Supplier<SoundEvent> BROADCAST = sound("broadcast");

    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            TardisRB.id("silence"));

    public static final Supplier<AttachmentType<SilenceMemory>> MEMORY = ATTACHMENTS.register("silence",
            () -> AttachmentType.builder(SilenceMemory::new).serialize(SilenceMemory.CODEC).copyOnDeath().build());

    /** The day time a photograph was taken at. */
    public static final Supplier<DataComponentType<Long>> TAKEN = COMPONENTS.registerComponentType(
            "photograph_taken", b -> b.persistent(com.mojang.serialization.Codec.LONG)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG));
    public static final Supplier<DataComponentType<Recordings>> RECORDINGS = COMPONENTS.registerComponentType(
            "silence_recordings", b -> b.persistent(Recordings.CODEC).networkSynchronized(Recordings.STREAM_CODEC));

    public static final Supplier<StructureType<NestStructure>> NEST = STRUCTURES.register("silence_nest",
            () -> () -> NestStructure.CODEC);
    public static final Supplier<StructureType<HouseStructure>> HOUSE = STRUCTURES.register("silence_house",
            () -> () -> HouseStructure.CODEC);
    public static final Supplier<StructurePieceType> HOUSE_PIECE = PIECES.register("silence_house",
            () -> (StructurePieceType.StructureTemplateType) HouseStructure.House::new);
    public static final Supplier<StructurePieceType> NEST_ROOM = PIECES.register("silence_nest_room",
            () -> (StructurePieceType.StructureTemplateType) NestStructure.Room::new);
    public static final Supplier<StructurePieceType> NEST_SHAFT = PIECES.register("silence_nest_shaft",
            () -> (StructurePieceType.ContextlessType) NestStructure.Shaft::new);

    private Silence() {}

    private static Supplier<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(ASSETS, name)));
    }

    public static void register(IEventBus modBus) {
        for (DeferredRegister<?> r : List.of(ENTITIES, ITEMS, BLOCKS, BLOCK_ENTITIES, SOUNDS, MATERIALS, ATTACHMENTS,
                COMPONENTS, STRUCTURES, PIECES)) {
            r.register(modBus);
        }
        modBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(SILENT.get(), SilentEntity.attributes().build());
            e.put(CONFESSOR.get(), Confessor.attributes().build());
            e.put(ORDER_AGENT.get(), OrderAgent.attributes().build());
        });
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey().equals(ResourceKey.create(Registries.CREATIVE_MODE_TAB, TardisRB.id("tardis")))) {
                ITEMS.getEntries().forEach(i -> e.accept(i.get(), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS));
            }
        });
        SuggestionAction.registerBuiltin();
        SilenceTuning.register();
        Suggestion.register();
        SilenceNet.register(modBus);
        SilenceCommand.register();
        SilenceClientConfig.register();
        Stowaways.register();
        Perception.rememberIf(EyeDriveItem::working);
        Perception.rememberIf(p -> !PhotographItem.held(p).isEmpty());
        if (net.neoforged.fml.ModList.get().isLoaded("curios")) {
            com.porcupinestudios.tardisrb.compat.curios.CuriosEyeDrive.init();
        }

        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            LostTime.tick(e.getServer());
            Perception.tick(e.getServer());
            Haunting.tick(e.getServer());
            Stowaways.tick(e.getServer());
            Pranks.tick(e.getServer());
            for (ServerPlayer p : List.copyOf(e.getServer().getPlayerList().getPlayers())) {
                Suggestions.tick(p);
                WakeSpots.track(p);
                EyeDriveItem.wear(p);
            }
        });
        NeoForge.EVENT_BUS.addListener(Silence::damaged);
        // away in the dark, nothing can be done about anything
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && LostTime.gone(p)
                    && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                e.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener(Silence::targeted);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                Perception.drop(p);
                LostTime.drop(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                Perception.drop(p);
                LostTime.drop(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> Pranks.restore(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            Perception.clear();
            LostTime.clear();
        });
    }

    /** Wounds from a Silent in sight are part of what will be forgotten. */
    private static void damaged(LivingDamageEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getSource().is(DAMAGE)) {
            Perception.Witness w = Perception.witness(p);
            if (w != null) {
                w.wounds += e.getNewDamage();
            }
        }
    }

    /** Nobody sets out after a Silent they can't see. */
    private static void targeted(LivingChangeTargetEvent e) {
        if (e.getNewAboutToBeSetTarget() instanceof SilentEntity s && e.getEntity() instanceof
                net.minecraft.world.entity.Mob m && !m.hasLineOfSight(s)) {
            e.setCanceled(true);
        }
    }

    public static SilenceMemory memory(Player p) {
        return p.getData(MEMORY);
    }

    static DamageSource damage(ServerLevel level, SilentEntity by) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE),
                by);
    }
}
