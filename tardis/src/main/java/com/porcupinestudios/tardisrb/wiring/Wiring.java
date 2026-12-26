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
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Wiring (docs/wiring.md): logic panels with their breadboards, the wires between machines, and the plates. */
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

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<WireSpoolItem.Spool>> SPOOL_DATA =
            COMPONENTS.register("wire_spool", () -> DataComponentType.<WireSpoolItem.Spool>builder()
                    .persistent(WireSpoolItem.Spool.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(WireSpoolItem.Spool.CODEC)).build());
    public static final DeferredItem<WireSpoolItem> SPOOL = TardisBlocks.items().register("wire_spool",
            () -> new WireSpoolItem(new Item.Properties().stacksTo(1)));

    static {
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
            e.registerBlockEntity(SignalPorts.BLOCK, PLATE_BE.get(), (be, side) -> be);
        });
    }
}
