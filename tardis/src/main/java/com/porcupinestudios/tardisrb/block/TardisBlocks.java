package com.porcupinestudios.tardisrb.block;

import com.porcupinestudios.tardisrb.engine.DriveInputBlockEntity;
import com.porcupinestudios.tardisrb.engine.DriveOutputBlockEntity;
import com.porcupinestudios.tardisrb.engine.DrivePortBlock;
import com.porcupinestudios.tardisrb.engine.EngineBlock;
import com.porcupinestudios.tardisrb.engine.EngineBlockEntity;
import com.porcupinestudios.tardisrb.engine.FireboxBlock;
import com.porcupinestudios.tardisrb.engine.EnginePortBlock;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.compat.create.WinderBlock;
import com.porcupinestudios.tardisrb.compat.create.WinderBlockEntity;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The TARDIS's blocks: the police box exterior (placed only by code, two blocks tall), the console and interior door
 * of the console room, the Repair Station, salvage wreck debris found in the world, and the Create winder. Their creative tab is "TARDIS".
 */
public final class TardisBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TardisRB.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TardisRB.MOD_ID);

    private static BlockBehaviour.Properties fixed() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(-1.0F, 3600000.0F).noLootTable()
                .pushReaction(PushReaction.BLOCK).sound(SoundType.WOOD);
    }

    public static final DeferredBlock<ExteriorBlock> EXTERIOR =
            BLOCKS.register("exterior", () -> new ExteriorBlock(fixed().noOcclusion()));
    public static final DeferredBlock<ConsoleBlock> CONSOLE =
            BLOCKS.register("console", () -> new ConsoleBlock(fixed().mapColor(MapColor.METAL).noOcclusion()));
    public static final DeferredBlock<InteriorDoorBlock> INTERIOR_DOOR =
            BLOCKS.register("interior_door", () -> new InteriorDoorBlock(fixed().noOcclusion()));
    public static final DeferredBlock<Block> SALVAGE_WRECK = BLOCKS.register("salvage_wreck",
            () -> new SalvageBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(2.0F)
                    .sound(SoundType.WOOD).noOcclusion()));

    /** Opens the repair and upgrade tree; placed by hand until the lower deck replaces it (2026-11-04). */
    public static final DeferredBlock<RepairStationBlock> REPAIR_STATION = BLOCKS.register("repair_station",
            () -> new RepairStationBlock(fixed().mapColor(MapColor.METAL).sound(SoundType.METAL)));

    /** Create: the Artron Alternator, the gear rig over the police box (Aaron 2026-11-19). */
    public static final DeferredBlock<com.porcupinestudios.tardisrb.compat.create.AlternatorBlock> ALTERNATOR =
            BLOCKS.register("artron_alternator", () -> new com.porcupinestudios.tardisrb.compat.create.AlternatorBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL)
                            .noOcclusion().requiresCorrectToolForDrops()));

    /** Create: turns rotation into charge. */
    public static final DeferredBlock<WinderBlock> WINDER = BLOCKS.register("winder",
            () -> new WinderBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F)
                    .sound(SoundType.COPPER).noOcclusion()));

    // ---- the Capaldi console room (Aaron, 2026-11-04): the parts that look like full blocks are real blocks; fixed
    // like the rest of the interior. Made by tools/capaldi.py.
    private static BlockBehaviour.Properties room(int light) {
        return fixed().mapColor(MapColor.METAL).sound(SoundType.METAL).lightLevel(s -> light);
    }

    public static final DeferredBlock<Block> FLOOR_PLATE = BLOCKS.register("floor_plate", () -> new Block(room(0)));
    public static final DeferredBlock<Block> WALL_PANEL = BLOCKS.register("wall_panel", () -> new Block(room(0)));
    public static final DeferredBlock<Block> FRAME = BLOCKS.register("frame", () -> new Block(room(0)));
    public static final DeferredBlock<Block> ROUNDEL_WALL = BLOCKS.register("roundel_wall", () -> new Block(room(0)));
    public static final DeferredBlock<Block> ROUNDEL_WALL_LIT = BLOCKS.register("roundel_wall_lit",
            () -> new Block(room(12)));
    public static final DeferredBlock<Block> LIGHT_STRIP = BLOCKS.register("light_strip", () -> new Block(room(15)));
    /** The see-through floor grating over the basement (Aaron 2026-11-10); a thin cutout plate, full collision. */
    public static final DeferredBlock<Block> GRILLE_PLATE = BLOCKS.register("grille_plate",
            () -> new TransparentBlock(room(0).noOcclusion().isViewBlocking((s, l, p) -> false)
                    .isSuffocating((s, l, p) -> false).isRedstoneConductor((s, l, p) -> false)));
    public static final DeferredBlock<StairBlock> FRAME_STAIRS = BLOCKS.register("frame_stairs",
            () -> new StairBlock(FRAME.get().defaultBlockState(), room(0)));
    public static final DeferredBlock<StairBlock> FLOOR_PLATE_STAIRS = BLOCKS.register("floor_plate_stairs",
            () -> new StairBlock(FLOOR_PLATE.get().defaultBlockState(), room(0)));
    public static final DeferredBlock<SlabBlock> FRAME_SLAB = BLOCKS.register("frame_slab",
            () -> new SlabBlock(room(0)));
    public static final DeferredBlock<CollisionOnlyBlock> COLLISION_POST = BLOCKS.register("collision_post",
            () -> new CollisionOnlyBlock(fixed().noOcclusion().noLootTable(), Block.box(6, 0, 6, 10, 16, 10)));
    public static final DeferredBlock<CollisionOnlyBlock> COLLISION_PILLAR = BLOCKS.register("collision_pillar",
            () -> new CollisionOnlyBlock(fixed().noOcclusion().noLootTable(), Block.box(3, 0, 3, 13, 16, 13)));
    /** Behind a hole in the dead TARDIS's hull: invisible, but nobody walks or falls out through it. */
    public static final DeferredBlock<CollisionOnlyBlock> BREACH_BARRIER = BLOCKS.register("breach_barrier",
            () -> new CollisionOnlyBlock(fixed().noOcclusion().noLootTable(), Block.box(0, 0, 0, 16, 16, 16)));
    /** The dead TARDIS's walls and dome torn open round a hole, and its floor plates torn round a gap. */
    public static final DeferredBlock<TornHullBlock> TORN_HULL = BLOCKS.register("torn_hull",
            () -> new TornHullBlock(room(0).noOcclusion()));
    public static final DeferredBlock<TornHullBlock> TORN_FLOOR = BLOCKS.register("torn_floor",
            () -> new TornHullBlock(room(0).noOcclusion()));
    public static final DeferredBlock<ConsoleHullBlock> CONSOLE_HULL = BLOCKS.register("console_hull",
            () -> new ConsoleHullBlock(fixed().noOcclusion().noLootTable()));

    // ---- the Create console room (2026-12-09): its look is Create's own blocks; the exterior windows are ours, made
    // by tools/create_room_blocks.py
    /** The Create room's gallery: a grate whose pattern runs across blocks, framed where it ends. */
    public static final DeferredBlock<CatwalkBlock> CATWALK = BLOCKS.register("catwalk",
            () -> new CatwalkBlock(room(0).noOcclusion().isViewBlocking((s, l, p) -> false)
                    .isSuffocating((s, l, p) -> false).isRedstoneConductor((s, l, p) -> false)));
    /**
     * The service ducts' cover (docs/plans/engine-room-and-rooms.md): the catwalk's grate, but players lift it (an
     * ordinary iron block to break, drops itself) to lay lines in the duct under it; never protected.
     */
    public static final DeferredBlock<CatwalkBlock> DUCT_GRATING = BLOCKS.register("duct_grating",
            () -> new CatwalkBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).sound(SoundType.METAL)
                    .strength(2.0F, 6.0F).requiresCorrectToolForDrops().noOcclusion()
                    .isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false)
                    .isRedstoneConductor((s, l, p) -> false)));
    /** The police box's window seen from inside, 3 x 2 panes, showing the world outside it (door/Windows). */
    public static final DeferredBlock<ExteriorWindowBlock> EXTERIOR_WINDOW = BLOCKS.register("exterior_window",
            () -> new ExteriorWindowBlock(room(6).noOcclusion(), 3, 2));

    // ---- the TARDIS engine (2026-12-09, docs/plans/engine-room-and-rooms.md; art tools/engine_room.py)
    public static final DeferredBlock<FireboxBlock> ENGINE = BLOCKS.register("engine",
            () -> new FireboxBlock(room(13).noOcclusion()));
    public static final DeferredBlock<EngineBlock> ENGINE_TOP = BLOCKS.register("engine_top",
            () -> new EngineBlock(room(0).noOcclusion()));
    public static final DeferredBlock<EngineBlock> ENGINE_NECK = BLOCKS.register("engine_neck",
            () -> new EngineBlock(room(0).noOcclusion()));
    public static final DeferredBlock<EnginePortBlock> FUEL_HATCH = port("fuel_hatch", EnginePortBlock.Kind.FUEL);
    public static final DeferredBlock<EnginePortBlock> WATER_INLET = port("water_inlet", EnginePortBlock.Kind.WATER);
    public static final DeferredBlock<EnginePortBlock> STEAM_OUTLET = port("steam_outlet", EnginePortBlock.Kind.STEAM);
    public static final DeferredBlock<DrivePortBlock> DRIVE_INPUT = BLOCKS.register("drive_input",
            () -> new DrivePortBlock(room(0).noOcclusion(), false));
    public static final DeferredBlock<DrivePortBlock> DRIVE_OUTPUT = BLOCKS.register("drive_output",
            () -> new DrivePortBlock(room(0).noOcclusion(), true));

    private static DeferredBlock<EnginePortBlock> port(String name, EnginePortBlock.Kind kind) {
        return BLOCKS.register(name, () -> new EnginePortBlock(room(0).noOcclusion(), kind));
    }

    /** The dead TARDIS's empty heart cradle under the console ({@link HeartCradleBlock}; art tools/heart_cradle.py). */
    public static final DeferredBlock<HeartCradleBlock> HEART_CRADLE = BLOCKS.register("heart_cradle",
            () -> new HeartCradleBlock(room(0).noOcclusion()));
    public static final DeferredBlock<HeartCradleBlock> HEART_CRADLE_TOP = BLOCKS.register("heart_cradle_top",
            () -> new HeartCradleBlock(room(0).noOcclusion()));

    /** The repair core under the console (Aaron 2026-11-10; {@link RepairCoreBlock}), 3 x 3 x 2 on the lower deck. */
    public static final DeferredBlock<RepairCoreBlock> REPAIR_CORE = BLOCKS.register("repair_core",
            () -> new RepairCoreBlock(room(10).noOcclusion()));
    public static final DeferredBlock<RepairCoreBlock.Casing> CORE_CASING = BLOCKS.register("core_casing",
            () -> new RepairCoreBlock.Casing(room(0).noOcclusion()));

    static {
        for (DeferredBlock<?> b : List.of(FLOOR_PLATE, WALL_PANEL, FRAME, ROUNDEL_WALL, ROUNDEL_WALL_LIT, LIGHT_STRIP,
                GRILLE_PLATE, FRAME_STAIRS, FLOOR_PLATE_STAIRS, FRAME_SLAB, EXTERIOR_WINDOW, CATWALK, DUCT_GRATING,
                ENGINE,
                FUEL_HATCH, WATER_INLET, STEAM_OUTLET, DRIVE_INPUT, DRIVE_OUTPUT)) {
            ITEMS.registerSimpleBlockItem(b);
        }
    }

    public static final DeferredHolder<BlockEntityType<?>,
            BlockEntityType<com.porcupinestudios.tardisrb.compat.create.AlternatorBlockEntity>> ALTERNATOR_BE =
            BLOCK_ENTITIES.register("artron_alternator", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new com.porcupinestudios.tardisrb.compat.create.AlternatorBlockEntity(
                            TardisBlocks.ALTERNATOR_BE.get(), pos, state), ALTERNATOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WinderBlockEntity>> WINDER_BE =
            BLOCK_ENTITIES.register("winder", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new WinderBlockEntity(TardisBlocks.WINDER_BE.get(), pos, state), WINDER.get())
                    .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConsoleBlockEntity>> CONSOLE_BE =
            BLOCK_ENTITIES.register("console",
                    () -> BlockEntityType.Builder.of(ConsoleBlockEntity::new, CONSOLE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DriveInputBlockEntity>> DRIVE_INPUT_BE =
            BLOCK_ENTITIES.register("drive_input", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new DriveInputBlockEntity(TardisBlocks.DRIVE_INPUT_BE.get(), pos, state),
                    DRIVE_INPUT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DriveOutputBlockEntity>> DRIVE_OUTPUT_BE =
            BLOCK_ENTITIES.register("drive_output", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new DriveOutputBlockEntity(TardisBlocks.DRIVE_OUTPUT_BE.get(), pos, state),
                    DRIVE_OUTPUT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EngineBlockEntity>> ENGINE_BE =
            BLOCK_ENTITIES.register("engine",
                    () -> BlockEntityType.Builder.of(EngineBlockEntity::new, ENGINE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RepairCoreBlockEntity>> REPAIR_CORE_BE =
            BLOCK_ENTITIES.register("repair_core",
                    () -> BlockEntityType.Builder.of(RepairCoreBlockEntity::new, REPAIR_CORE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ExteriorBlockEntity>> EXTERIOR_BE =
            BLOCK_ENTITIES.register("exterior",
                    () -> BlockEntityType.Builder.of(ExteriorBlockEntity::new, EXTERIOR.get()).build(null));

    public static final DeferredItem<BlockItem> CONSOLE_ITEM = ITEMS.registerSimpleBlockItem(CONSOLE);
    public static final DeferredItem<BlockItem> INTERIOR_DOOR_ITEM = ITEMS.registerSimpleBlockItem(INTERIOR_DOOR);
    public static final DeferredItem<BlockItem> SALVAGE_WRECK_ITEM = ITEMS.registerSimpleBlockItem(SALVAGE_WRECK);
    public static final DeferredItem<BlockItem> REPAIR_STATION_ITEM = ITEMS.registerSimpleBlockItem(REPAIR_STATION);

    /**
     * Crafted parts that repairs and upgrades cost (Aaron 2026-11-19: "upgrades cost special items you have to craft").
     * Recipes, names, pictures and which costs use them: {@code tools/upgrade_parts.py}. Placeholder pictures.
     */
    public static final List<DeferredItem<Item>> PARTS = java.util.stream.Stream.of(
            "artron_battery", "hull_plate", "temporal_circuit", "chronon_lens", "stabilizer_coil")
            .map(ITEMS::registerSimpleItem).toList();
    /** Help against paradox (time/TimeTools): carried, it takes part of each paradoxical action's points. */
    public static final DeferredItem<Item> PARADOX_DAMPER = ITEMS.registerSimpleItem("paradox_damper",
            new Item.Properties().durability(1000));
    /** Skips the spin-up out of an unstable past, burning time energy (time/TimeTools). */
    public static final DeferredItem<Item> ESCAPE_CAPACITOR = ITEMS.registerSimpleItem("escape_capacitor",
            new Item.Properties().stacksTo(1));
    /** Worn, they show the past round the wearer (time/gear/PastView); ported from 1.7.10's Chrono-Glasses. */
    public static final DeferredItem<Item> CHRONO_GLASSES = ITEMS.register("chrono_glasses",
            () -> new com.porcupinestudios.tardisrb.time.gear.ChronoGlassesItem(
                    com.porcupinestudios.tardisrb.time.gear.TimeGear.CHRONO, new Item.Properties().stacksTo(1)));
    /** A time machine for one (time/gear/WatchTravel). */
    public static final DeferredItem<Item> TIME_WATCH = ITEMS.register("time_watch",
            () -> new com.porcupinestudios.tardisrb.time.gear.TimeWatchItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BlockItem> WINDER_ITEM = ITEMS.registerSimpleBlockItem(WINDER);
    public static final DeferredItem<BlockItem> ALTERNATOR_ITEM = ITEMS.registerSimpleBlockItem(ALTERNATOR);

    static {
        TABS.register("tardis", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup." + TardisRB.MOD_ID + ".tardis"))
                .icon(() -> new ItemStack(CONSOLE_ITEM.get()))
                .displayItems((params, output) -> {
                    for (var holder : ITEMS.getEntries()) {
                        output.accept(holder.get());
                    }
                })
                .build());
    }

    private TardisBlocks() {}

    /** Other block files (the Create winder) add items here so they share the tab. */
    public static DeferredRegister.Items items() {
        return ITEMS;
    }

    public static DeferredRegister.Blocks blocks() {
        return BLOCKS;
    }

    public static DeferredRegister<BlockEntityType<?>> blockEntities() {
        return BLOCK_ENTITIES;
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
    }
}
