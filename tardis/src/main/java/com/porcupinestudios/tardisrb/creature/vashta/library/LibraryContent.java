package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.Hives;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Great Library (docs/plans/great-library.md): a structure where Vashta Nerada live among the books. It uses the
 * creatures; they don't know about it. The one line outside this package is {@link #register} in {@link TardisRB}.
 */
public final class LibraryContent {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TardisRB.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TardisRB.MOD_ID);
    private static final DeferredRegister<StructureType<?>> STRUCTURES = of(Registries.STRUCTURE_TYPE);
    private static final DeferredRegister<StructurePieceType> PIECES = of(Registries.STRUCTURE_PIECE);
    private static final DeferredRegister<CreativeModeTab> TABS = of(Registries.CREATIVE_MODE_TAB);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = of(Registries.DATA_COMPONENT_TYPE);

    /** Which library a volume belongs to, and which of its volumes it is. */
    public record VolumeOf(long library, int index) {
        static final Codec<VolumeOf> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("library").forGetter(VolumeOf::library),
                Codec.INT.fieldOf("index").forGetter(VolumeOf::index)).apply(i, VolumeOf::new));
        static final StreamCodec<ByteBuf, VolumeOf> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_LONG,
                VolumeOf::library, ByteBufCodecs.VAR_INT, VolumeOf::index, VolumeOf::new);
    }

    static final DeferredHolder<StructureType<?>, StructureType<LibraryStructure>> STRUCTURE = STRUCTURES.register(
            "great_library", () -> () -> LibraryStructure.CODEC);
    static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE = PIECES.register("great_library",
            () -> (StructurePieceType.ContextlessType) LibraryPiece::new);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<VolumeOf>> VOLUME_OF = COMPONENTS.register(
            "great_library_volume", () -> DataComponentType.<VolumeOf>builder().persistent(VolumeOf.CODEC)
                    .networkSynchronized(VolumeOf.STREAM).build());
    /** The library a reader's ticket points to. */
    static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> BRANCH = COMPONENTS.register(
            "great_library_branch", () -> DataComponentType.<GlobalPos>builder().persistent(GlobalPos.CODEC)
                    .networkSynchronized(GlobalPos.STREAM_CODEC).build());

    public static final DeferredBlock<LampBlock> LAMP = block("library_lamp", () -> new LampBlock(
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 15 : 0)));
    public static final DeferredBlock<LibraryBlock> SHELF = block("marked_shelf", () -> new LibraryBlock(
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.WOOD), LibraryContent::shelf));
    public static final DeferredBlock<LibraryBlock> NODE = block("courtesy_node", () -> new LibraryBlock(
            machine().lightLevel(s -> 3).noOcclusion(), LibraryTalk::open));
    public static final DeferredBlock<LibraryBlock> BREAKER = block("lighting_desk", () -> new LibraryBlock(machine(),
            (p, at) -> Libraries.at(p.serverLevel(), at).ifPresent(lib -> Libraries.switchOn(p, lib,
                    lib.cell(at).orElseThrow().floor()))));
    public static final DeferredBlock<LibraryBlock> DESK = block("returns_desk", () -> new LibraryBlock(machine(),
            LibraryContent::desk));
    /** The vault: nothing but its own index opens it. */
    public static final DeferredBlock<Block> PLATING = block("vault_plating", () -> new Block(sealed()));
    public static final DeferredBlock<Block> DOOR = block("vault_door", () -> new Block(sealed()));
    public static final DeferredBlock<LibraryBlock> CORE = block("library_core", () -> new LibraryBlock(
            sealed().lightLevel(s -> 12).noOcclusion(), LibraryTalk::open));

    public static final DeferredItem<Item> VOLUME = ITEMS.register("index_volume", () -> new Item(
            new Item.Properties().stacksTo(1).fireResistant()) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            VolumeOf v = stack.get(VOLUME_OF);
            if (v != null) {
                tooltip.add(Libraries.line("volume.number", "Volume %s. Return to the desk before the vault.",
                        v.index() + 1).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
    });
    public static final DeferredItem<Item> TICKET = ITEMS.register("readers_ticket", () -> new ReaderTicketItem(
            new Item.Properties().stacksTo(1)));
    static {
        TABS.register("great_library", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.tardis_rb.great_library"))
                .icon(() -> new ItemStack(TICKET.get()))
                .displayItems((params, out) -> ITEMS.getEntries().forEach(i -> out.accept(i.get()))).build());
    }

    private LibraryContent() {}

    private static <T> DeferredRegister<T> of(ResourceKey<net.minecraft.core.Registry<T>> key) {
        return DeferredRegister.create(key, TardisRB.MOD_ID);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> block) {
        DeferredBlock<B> b = BLOCKS.register(name, block);
        ITEMS.registerSimpleBlockItem(b);
        return b;
    }

    private static BlockBehaviour.Properties machine() {
        return BlockBehaviour.Properties.of().strength(3, 6).sound(SoundType.COPPER);
    }

    private static BlockBehaviour.Properties sealed() {
        return BlockBehaviour.Properties.of().strength(-1, 3_600_000).sound(SoundType.NETHERITE_BLOCK).noLootTable()
                .pushReaction(PushReaction.BLOCK);
    }

    public static void register(IEventBus modBus) {
        for (DeferredRegister<?> r : List.of(BLOCKS, ITEMS, STRUCTURES, PIECES, TABS, COMPONENTS)) {
            r.register(modBus);
        }
        LibraryTuning.register();
        LibraryNet.register(modBus);
        Hives.PLACES.add(Libraries::hive);
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener((RegisterCommandsEvent e) -> LibraryCommand.register(e.getDispatcher()));
        game.addListener((PlayerTickEvent.Post e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.isAlive()) {
                Libraries.tick(p);
            }
        });
        game.addListener(EventPriority.HIGH, Libraries::died);
    }

    // ------------------------------------------------------------------ what the shelves and the desk do

    /** A marked shelf says its number, and gives up the volume that stands on it if the library misses it. */
    static void shelf(ServerPlayer p, BlockPos at) {
        Library lib = Libraries.at(p.serverLevel(), at).orElse(null);
        String number = lib == null ? null : lib.shelfNumber(at).orElse(null);
        if (number == null) {
            Libraries.tell(p, "shelf.blank", "The label is blank.");
            return;
        }
        var volume = lib.plan().volumes().stream().filter(v -> lib.shelf(v).equals(at)
                && !LibraryMemory.get(p.server).of(lib).returned.contains(v.index())).findFirst();
        if (volume.isEmpty()) {
            Libraries.tell(p, "shelf", "Shelf %s. Nothing here is overdue.", number);
            return;
        }
        ItemStack book = volume(lib, volume.get().index());
        if (p.getInventory().hasAnyMatching(s -> ItemStack.isSameItemSameComponents(s, book))) {
            Libraries.tell(p, "shelf.taken", "Shelf %s. You have its volume.", number);
            return;
        }
        if (!p.getInventory().add(book)) {
            p.drop(book, false);
        }
        Libraries.sound(p.serverLevel(), at, net.minecraft.sounds.SoundEvents.CHISELED_BOOKSHELF_PICKUP_ENCHANTED, 1);
        Libraries.tell(p, "shelf.found", "Shelf %s: volume %s of the index. The desk wants it back.", number,
                volume.get().index() + 1);
    }

    static ItemStack volume(Library lib, int index) {
        ItemStack book = VOLUME.toStack();
        book.set(VOLUME_OF, new VolumeOf(lib.id(), index));
        return book;
    }

    /** Takes back every volume of this library that the player carries. */
    static void desk(ServerPlayer p, BlockPos at) {
        Library lib = Libraries.at(p.serverLevel(), at).orElse(null);
        if (lib == null) {
            return;
        }
        boolean any = false;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            VolumeOf v = s.get(VOLUME_OF);
            if (v != null && v.library() == lib.id()) {
                Libraries.bringBack(p, lib, v.index());
                s.shrink(1);
                any = true;
            }
        }
        if (!any) {
            Libraries.tell(p, "desk", "%s of %s volumes returned. Ask a courtesy node what is missing.",
                    LibraryMemory.get(p.server).of(lib).returned.size(), lib.plan().volumes().size());
        }
    }

    // ------------------------------------------------------------------ small things

    static ResourceKey<LootTable> loot(String name) {
        return ResourceKey.create(Registries.LOOT_TABLE, TardisRB.id("great_library/" + name));
    }

    /** Rolls one of the library's loot tables into a player's hands. */
    static void give(ServerPlayer p, String table) {
        LootParams params = new LootParams.Builder(p.serverLevel()).withParameter(LootContextParams.ORIGIN, p.position())
                .withParameter(LootContextParams.THIS_ENTITY, p).create(LootContextParamSets.GIFT);
        for (ItemStack s : p.server.reloadableRegistries().getLootTable(loot(table)).getRandomItems(params)) {
            if (!p.getInventory().add(s)) {
                p.drop(s, false);
            }
        }
    }

    static Component roomName(LibraryPlan.Room room) {
        String key = room.name().toLowerCase(java.util.Locale.ROOT);
        return Component.translatableWithFallback("tardis_rb.great_library.room." + key, key);
    }
}
