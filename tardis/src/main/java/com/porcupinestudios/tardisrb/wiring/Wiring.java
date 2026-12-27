package com.porcupinestudios.tardisrb.wiring;

import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.net.WiringNet;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Wiring (docs/wiring.md): logic panels with their breadboards, the wires and buses between machines,
 * consoles with their controls, screens and the plates.
 */
public final class Wiring {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, TardisRB.MOD_ID);

    private static BlockBehaviour.Properties casing() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5F, 6.0F).sound(SoundType.COPPER)
                .noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK).isRedstoneConductor((s, l, p) -> false);
    }

    public static final DeferredBlock<LogicPanelBlock> SMALL = panel("logic_panel_small", 1, 1);
    public static final DeferredBlock<LogicPanelBlock> MEDIUM = panel("logic_panel_medium", 2, 1);
    public static final DeferredBlock<LogicPanelBlock> LARGE = panel("logic_panel_large", 3, 2);
    public static final DeferredBlock<PlateBlock> SIGNAL_PLATE = TardisBlocks.blocks().register("signal_plate",
            () -> new PlateBlock(plate(), false));
    public static final DeferredBlock<PlateBlock> SPLITTER = TardisBlocks.blocks().register("splitter",
            () -> new PlateBlock(plate(), true));

    /** Consoles to fit controls on: every shape in every finish. */
    public static final List<String> FINISHES = List.of("bronze", "iron", "oak");
    public static final List<DeferredBlock<DeskBlock>> DESKS = desks();
    public static final DeferredBlock<DisplayBlock> DISPLAY = TardisBlocks.blocks().register("display_screen",
            () -> new DisplayBlock(plate().strength(1.5F, 6.0F).pushReaction(PushReaction.BLOCK)));
    public static final DeferredBlock<HubBlock> HUB = TardisBlocks.blocks().register("bus_hub",
            () -> new HubBlock(plate().strength(1.5F, 6.0F).pushReaction(PushReaction.BLOCK)));

    /** Plates that hide wires. */
    public static final DeferredBlock<CoverBlock> COVER = TardisBlocks.blocks().register("wire_cover",
            () -> new CoverBlock(plate().noLootTable().isSuffocating((s, l, p) -> false)
                    .isRedstoneConductor((s, l, p) -> false).pushReaction(PushReaction.BLOCK)));

    private static List<DeferredBlock<DeskBlock>> desks() {
        List<DeferredBlock<DeskBlock>> all = new java.util.ArrayList<>();
        for (DeskBlock.Shape shape : DeskBlock.Shape.values()) {
            for (String finish : FINISHES) {
                String name = "console_" + shape.name().toLowerCase(java.util.Locale.ROOT) + "_" + finish;
                all.add(TardisBlocks.blocks().register(name, () -> new DeskBlock(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.METAL).strength(1.5F, 6.0F).noOcclusion().pushReaction(PushReaction.BLOCK)
                        .sound(finish.equals("oak") ? SoundType.WOOD : SoundType.COPPER)
                        .isRedstoneConductor((s, l, p) -> false), shape)));
            }
        }
        return List.copyOf(all);
    }

    /** The console block of a shape and finish. */
    public static DeskBlock desk(DeskBlock.Shape shape, String finish) {
        return DESKS.get(shape.ordinal() * FINISHES.size() + FINISHES.indexOf(finish)).get();
    }

    private static BlockBehaviour.Properties plate() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.5F).sound(SoundType.COPPER)
                .noOcclusion().pushReaction(PushReaction.DESTROY);
    }

    private static DeferredBlock<LogicPanelBlock> panel(String name, int w, int h) {
        return TardisBlocks.blocks().register(name, () -> new LogicPanelBlock(casing(), TardisRB.id(name), w, h));
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LogicPanelBlockEntity>> PANEL_BE =
            TardisBlocks.blockEntities().register("logic_panel", () -> BlockEntityType.Builder.of(
                    LogicPanelBlockEntity::new, SMALL.get(), MEDIUM.get(), LARGE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PlateBlockEntity>> PLATE_BE =
            TardisBlocks.blockEntities().register("signal_plate", () -> BlockEntityType.Builder.of(
                    PlateBlockEntity::new, SIGNAL_PLATE.get(), SPLITTER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DeskBlockEntity>> DESK_BE =
            TardisBlocks.blockEntities().register("console_desk", () -> BlockEntityType.Builder.of(
                    DeskBlockEntity::new, DESKS.stream().map(DeferredBlock::get).toArray(DeskBlock[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DisplayBlockEntity>> DISPLAY_BE =
            TardisBlocks.blockEntities().register("display_screen", () -> BlockEntityType.Builder.of(
                    DisplayBlockEntity::new, DISPLAY.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoverBlockEntity>> COVER_BE =
            TardisBlocks.blockEntities().register("wire_cover", () -> BlockEntityType.Builder.of(
                    CoverBlockEntity::new, COVER.get()).build(null));

    /** The block a cover will look like, when the player chose one. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BlockState>> COVER_LOOK =
            COMPONENTS.register("cover_look", () -> DataComponentType.<BlockState>builder()
                    .persistent(BlockState.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(BlockState.CODEC)).build());
    public static final DeferredItem<CoverItem> COVER_ITEM = TardisBlocks.items().register("wire_cover",
            () -> new CoverItem(COVER.get(), new Item.Properties()));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<WireSpoolItem.Spool>> SPOOL_DATA =
            COMPONENTS.register("wire_spool", () -> DataComponentType.<WireSpoolItem.Spool>builder()
                    .persistent(WireSpoolItem.Spool.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(WireSpoolItem.Spool.CODEC)).build());
    public static final DeferredItem<WireSpoolItem> SPOOL = TardisBlocks.items().register("wire_spool",
            () -> new WireSpoolItem(new Item.Properties().stacksTo(1)));
    /** The bus tiers. One more is a number here, its lines in {@code logic.json} and its recipe. */
    public static final List<DeferredItem<BusItem>> BUSES = java.util.stream.Stream.of(4, 8, 16, 32)
            .map(n -> TardisBlocks.items().register("bus_" + n, () -> new BusItem(new Item.Properties().stacksTo(1))))
            .toList();
    private static final java.util.Map<Control, DeferredItem<ControlItem>> CONTROLS =
            new java.util.EnumMap<>(Control.class);

    /** The item of a control. */
    public static Item control(Control c) {
        return CONTROLS.get(c).get();
    }

    static {
        for (Control c : Control.values()) {
            CONTROLS.put(c, TardisBlocks.items().register("control_" + c.getSerializedName(),
                    () -> new ControlItem(new Item.Properties(), c)));
        }
        DESKS.forEach(b -> TardisBlocks.items().registerSimpleBlockItem(b));
        TardisBlocks.items().registerSimpleBlockItem(DISPLAY);
        TardisBlocks.items().registerSimpleBlockItem(HUB);
        for (DeferredBlock<?> b : List.of(SMALL, MEDIUM, LARGE, SIGNAL_PLATE, SPLITTER)) {
            TardisBlocks.items().registerSimpleBlockItem(b);
        }
    }

    private Wiring() {}

    /** Call before {@link TardisBlocks#register}, so the blocks above are in its registers. */
    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
        WiringNet.register(modBus);
        WireNet.register();
        modBus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlock(SignalPorts.BLOCK, (level, pos, state, be, side) -> LogicPanelBlock.board(level, pos),
                    SMALL.get(), MEDIUM.get(), LARGE.get());
            e.registerBlock(SignalPorts.BLOCK, (level, pos, state, be, side) -> HubBlock.NOTHING, HUB.get());
            e.registerBlockEntity(SignalPorts.BLOCK, PLATE_BE.get(), (be, side) -> be);
            e.registerBlockEntity(SignalPorts.BLOCK, DESK_BE.get(), (be, side) -> be);
            e.registerBlockEntity(SignalPorts.BLOCK, DISPLAY_BE.get(), (be, side) -> be);
        });
    }
}
