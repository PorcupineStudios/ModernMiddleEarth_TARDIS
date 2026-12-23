package com.porcupinestudios.tardisrb.creature.angel;

import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The Weeping Angels: everything they register, and their one line in the mod's start-up ({@link #register}). */
public final class AngelContent {
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, TardisRB.MOD_ID);
    private static final DeferredRegister<StructureType<?>> STRUCTURES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, TardisRB.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TardisRB.MOD_ID);

    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, TardisRB.MOD_ID);

    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>,
            net.minecraft.core.component.DataComponentType<Likeness>> LIKENESS = COMPONENTS.registerComponentType(
                    "angel_likeness", b -> b.persistent(Likeness.CODEC)
                            .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.fromCodec(Likeness.CODEC)));

    public static final DeferredHolder<EntityType<?>, EntityType<WeepingAngel>> ANGEL = ENTITIES.register(
            "weeping_angel", () -> EntityType.Builder.<WeepingAngel>of(WeepingAngel::new, MobCategory.MONSTER)
                    .sized(0.8F, 2.1F).eyeHeight(1.82F).clientTrackingRange(8).updateInterval(1).fireImmune()
                    .canSpawnFarFromPlayer().build("weeping_angel"));

    /** A statue: blocks, until time energy makes an angel of it. */
    public static final DeferredBlock<AngelStatueBlock> STATUE_BLOCK = BLOCKS.registerBlock("angel_statue",
            AngelStatueBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_BRICKS).noOcclusion()
                    .pushReaction(PushReaction.DESTROY));
    /** The face that makes a statue of a cross of stone. */
    public static final DeferredBlock<AngelFaceBlock> FACE_BLOCK = BLOCKS.registerBlock("angel_face",
            AngelFaceBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_BRICKS));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AngelStatueBlockEntity>> STATUE_ENTITY =
            BLOCK_ENTITIES.register("angel_statue", () -> BlockEntityType.Builder.of(AngelStatueBlockEntity::new,
                    STATUE_BLOCK.get()).build(null));
    public static final DeferredItem<BlockItem> STATUE = ITEMS.registerSimpleBlockItem(STATUE_BLOCK,
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<BlockItem> FACE = ITEMS.registerSimpleBlockItem(FACE_BLOCK);
    /** What is left of an angel: stone that remembers being looked at. */
    public static final DeferredItem<Item> DUST = ITEMS.registerSimpleItem("quantum_dust",
            new Item.Properties().rarity(Rarity.UNCOMMON));
    public static final DeferredItem<DetectorItem> DETECTOR = ITEMS.registerItem("timey_wimey_detector",
            DetectorItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<SketchbookItem> SKETCHBOOK = ITEMS.registerItem("sketchbook",
            SketchbookItem::new, new Item.Properties().durability(12));
    /** Whatever holds the image of an angel becomes an angel. */
    public static final DeferredItem<AngelDrawing> DRAWING = ITEMS.registerItem("angel_drawing",
            AngelDrawing::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<DeferredSpawnEggItem> EGG = ITEMS.register("weeping_angel_spawn_egg",
            () -> new DeferredSpawnEggItem(ANGEL, 0x8F918C, 0x4E524C, new Item.Properties()));

    public static final DeferredHolder<Feature<?>, AngelGarden> GARDEN = FEATURES.register("angel_garden",
            () -> new AngelGarden(AngelGarden.Config.CODEC));

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<AngelVictim>> VICTIM = ATTACHMENTS.register(
            "angel_victim", () -> AttachmentType.builder(() -> AngelVictim.NONE).serialize(AngelVictim.CODEC,
                    v -> !v.equals(AngelVictim.NONE)).build());

    public static final DeferredHolder<StructureType<?>, StructureType<AngelMaze>> MAZE = STRUCTURES.register(
            "angel_maze", () -> () -> AngelMaze.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> MAZE_PIECE = PIECES.register(
            "angel_maze", () -> AngelMazePiece::new);

    /** Mobs whose blow throws a player into the past, as an angel's touch does. */
    public static final TagKey<EntityType<?>> TOUCHES = entities("angel_touch");
    /** Those besides players that angels take. */
    public static final TagKey<EntityType<?>> PREY = entities("angel_prey");
    /** What the Timey-Wimey Detector dings at. */
    public static final TagKey<EntityType<?>> TIMEY_WIMEY = entities("timey_wimey");
    /** Held, these mark an angel. */
    public static final TagKey<Item> BREAKERS = TagKey.create(Registries.ITEM, TardisRB.id("angel_breakers"));
    /** Damage that marks an angel whoever deals it (drills). */
    public static final TagKey<DamageType> CHIPS = TagKey.create(Registries.DAMAGE_TYPE, TardisRB.id("chips_angels"));
    /** Lights with a lit state that angels put out. */
    public static final TagKey<Block> PUT_OUT = blocks("angels_put_out");
    /** What a statue can be raised from. */
    public static final TagKey<Block> STONE = blocks("angel_stone");
    /** Lights that angels knock down. */
    public static final TagKey<Block> KNOCK_DOWN = blocks("angels_knock_down");
    public static final ResourceKey<DamageType> NECK = ResourceKey.create(Registries.DAMAGE_TYPE,
            TardisRB.id("weeping_angel"));

    private AngelContent() {}

    private static TagKey<EntityType<?>> entities(String name) {
        return TagKey.create(Registries.ENTITY_TYPE, TardisRB.id(name));
    }

    private static TagKey<Block> blocks(String name) {
        return TagKey.create(Registries.BLOCK, TardisRB.id(name));
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        COMPONENTS.register(modBus);
        ITEMS.register(modBus);
        FEATURES.register(modBus);
        STRUCTURES.register(modBus);
        PIECES.register(modBus);
        ATTACHMENTS.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(ANGEL.get(), WeepingAngel.attributes().build()));
        modBus.addListener(AngelNet::payloads);
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey().location().equals(TardisRB.id("tardis"))) {
                e.accept(FACE.get());
                e.accept(STATUE.get());
                e.accept(DUST.get());
                e.accept(DETECTOR.get());
                e.accept(SKETCHBOOK.get());
                e.accept(EGG.get());
            }
        });
        AngelTuning.register();
        AngelSight.register();
        AngelTouch.register();
        AngelTricks.register();
        AngelDrawing.register();
    }
}
