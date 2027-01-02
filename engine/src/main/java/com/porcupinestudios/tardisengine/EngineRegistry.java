package com.porcupinestudios.tardisengine;

import com.porcupinestudios.tardisengine.block.ConduitBlock;
import com.porcupinestudios.tardisengine.block.EnginePipe;
import com.porcupinestudios.tardisengine.block.FaceBlock;
import com.porcupinestudios.tardisengine.block.HatchBlock;
import com.porcupinestudios.tardisengine.block.HatchBlockEntity;
import com.porcupinestudios.tardisengine.block.Parts;
import com.porcupinestudios.tardisengine.block.SensorBlockEntity;
import com.porcupinestudios.tardisengine.block.ShellBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every block and item of the engine. */
public final class EngineRegistry {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisEngine.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisEngine.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TardisEngine.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TardisEngine.MOD_ID);
    private static final List<Supplier<? extends Item>> SHOWN = new ArrayList<>();

    public static final TagKey<Item> REPAIRS = tag("repairs");
    public static final TagKey<Item> FILTER_MEDIA = tag("filter_media");
    public static final TagKey<Item> LOADS = tag("loads");

    public static final DeferredBlock<ShellBlock> TANK_WALL = part("tank_wall", ShellBlock::new);
    public static final DeferredBlock<ShellBlock> THICK_TANK_WALL = part("thick_tank_wall", ShellBlock::new);
    public static final DeferredBlock<HatchBlock> HATCH = part("cleaning_hatch", p -> new HatchBlock(p.noOcclusion()));
    public static final DeferredBlock<EnginePipe> PIPE = pipe("pipe", EnginePipe.Kind.PIPE);
    public static final DeferredBlock<EnginePipe> REACTIVE_PIPE = pipe("thermal_reactive_pipe", EnginePipe.Kind.PIPE);
    public static final DeferredBlock<EnginePipe> INSULATED_PIPE = pipe("insulated_pipe", EnginePipe.Kind.PIPE);
    public static final DeferredBlock<EnginePipe> VALVE = pipe("valve", EnginePipe.Kind.VALVE);
    public static final DeferredBlock<EnginePipe> PUMP = pipe("pump", EnginePipe.Kind.PUMP);
    public static final DeferredBlock<EnginePipe> FILTER = pipe("filter", EnginePipe.Kind.FILTER);
    public static final DeferredBlock<EnginePipe> RELEASE = pipe("release", EnginePipe.Kind.RELEASE);
    public static final DeferredBlock<Block> INSULATION = plain("insulation", Block::new, metal().sound(SoundType.WOOL));
    public static final DeferredBlock<FaceBlock.Sensor> SENSOR = plain("sensor", FaceBlock.Sensor::new, metal().noOcclusion());
    public static final DeferredBlock<FaceBlock.Tap> TAP = plain("artron_tap", FaceBlock.Tap::new,
            metal().noOcclusion().lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 7 : 0));
    public static final DeferredBlock<ConduitBlock> CONDUIT = plain("conduit", ConduitBlock::new,
            metal().noOcclusion().lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 6 : 0));
    public static final DeferredBlock<Lamp> LAMP = plain("artron_lamp", Lamp::new,
            metal().lightLevel(s -> s.getValue(BlockStateProperties.LEVEL)));

    public static final DeferredItem<Item> EMPTY_CELL = item("empty_cell", Item::new);
    public static final DeferredItem<Item> RAW_CELL = item("raw_artron_cell", p -> new Item(p.stacksTo(16)));
    public static final List<DeferredItem<Item>> HEADS = List.of(head("temperature"), head("pressure"), head("level"), head("gunk"),
            head("grade"));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<SensorBlockEntity>> SENSOR_BE = BLOCK_ENTITIES.register("sensor",
            () -> BlockEntityType.Builder.of(SensorBlockEntity::new, SENSOR.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<HatchBlockEntity>> HATCH_BE = BLOCK_ENTITIES.register("cleaning_hatch",
            () -> BlockEntityType.Builder.of(HatchBlockEntity::new, HATCH.get()).build(null));

    public static final Supplier<CreativeModeTab> TAB = TABS.register("engine", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.tardis_engine")).icon(() -> new ItemStack(REACTIVE_PIPE.get()))
            .displayItems((p, out) -> SHOWN.forEach(i -> out.accept(i.get()))).build());

    private EngineRegistry() {
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        TABS.register(bus);
    }

    private static TagKey<Item> tag(String id) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TardisEngine.MOD_ID, id));
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().strength(2, 6).sound(SoundType.COPPER).requiresCorrectToolForDrops();
    }

    private static <B extends Block> DeferredBlock<B> part(String id, Function<BlockBehaviour.Properties, B> make) {
        return plain(id, make, metal().lightLevel(Parts::light));
    }

    private static DeferredBlock<EnginePipe> pipe(String id, EnginePipe.Kind kind) {
        return plain(id, p -> EnginePipe.of(p, kind), metal().noOcclusion().lightLevel(Parts::light));
    }

    private static <B extends Block> DeferredBlock<B> plain(String id, Function<BlockBehaviour.Properties, B> make,
                                                           BlockBehaviour.Properties p) {
        DeferredBlock<B> b = BLOCKS.register(id, () -> make.apply(p));
        SHOWN.add(ITEMS.register(id, () -> new BlockItem(b.get(), new Item.Properties()) {
            @Override
            public void appendHoverText(ItemStack s, TooltipContext c, List<Component> out, TooltipFlag f) {
                explain(getDescriptionId(), out);
            }
        }));
        return b;
    }

    private static DeferredItem<Item> item(String id, Function<Item.Properties, Item> make) {
        DeferredItem<Item> i = ITEMS.register(id, () -> make.apply(new Item.Properties()));
        SHOWN.add(i);
        return i;
    }

    private static DeferredItem<Item> head(String reads) {
        return item(reads + "_head", p -> new SensorHeadItem(p, reads));
    }

    /** Each part says how it attaches (lang {@code <key>.joins}). */
    private static void explain(String key, List<Component> out) {
        for (String line : Component.translatable(key + ".joins").getString().split("\n")) {
            out.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
        }
    }

    /** Glows with the power it gets: something for the first engine to run. */
    public static final class Lamp extends Block {
        public Lamp(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.LEVEL, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(BlockStateProperties.LEVEL);
        }

        @Override
        protected boolean hasAnalogOutputSignal(BlockState s) {
            return true;
        }

        @Override
        protected int getAnalogOutputSignal(BlockState s, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
            return s.getValue(BlockStateProperties.LEVEL);
        }
    }
}
