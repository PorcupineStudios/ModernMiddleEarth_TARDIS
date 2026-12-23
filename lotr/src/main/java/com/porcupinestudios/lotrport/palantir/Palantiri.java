package com.porcupinestudios.lotrport.palantir;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The palantíri: the seven seeing-stones, each placed once in the world ({@code palantir_stone/*.json}), and any number
 * of lesser stones players craft (an expensive recipe), each its own stone once bound to whoever first uses it. Tuning
 * is {@code palantir/settings.json}; both reload with /reload. Design: {@code docs/plans/palantiri.md}.
 */
public final class Palantiri {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LotrPort.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, LotrPort.MOD_ID);

    /** Which stone this is: one of the seven, or a crafted one ({@code made/...}); absent until a crafted one is bound. */
    public static final Supplier<DataComponentType<ResourceLocation>> STONE = COMPONENTS.registerComponentType(
            "palantir_stone", b -> b.persistent(ResourceLocation.CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC));

    public static final DeferredItem<Item> PALANTIR = ITEMS.register("palantir",
            () -> new PalantirItem(new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC)));

    private static final CodecJsonLoader<StoneDef> STONES = new CodecJsonLoader<>("palantir_stone", StoneDef.CODEC);
    private static final CodecJsonLoader<PalantirSettings> SETTINGS =
            new CodecJsonLoader<>("palantir", PalantirSettings.CODEC);

    private Palantiri() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                e.accept(PALANTIR.get());
            }
        });
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(STONES);
            e.addListener(SETTINGS);
        });
        com.porcupinestudios.ringbearer.api.scry.Scrying.register(PalantirArt.INSTANCE);
    }

    public static PalantirSettings settings() {
        return SETTINGS.entries().getOrDefault(LotrPort.id("settings"), PalantirSettings.DEFAULT);
    }

    public static Map<ResourceLocation, StoneDef> stones() {
        return STONES.entries();
    }

    public static Optional<StoneDef> stone(ResourceLocation id) {
        return Optional.ofNullable(STONES.entries().get(id));
    }

    /** Crafted stones' ids start with this ({@code lotr_port:made/<random>}). */
    public static final String MADE_PREFIX = "made/";

    /** Whether the stone is one a player crafted (not one of the seven). */
    public static boolean isMade(ResourceLocation id) {
        return id.getPath().startsWith(MADE_PREFIX);
    }

    /** The stone's will, Eye chance and colour: the seven's from data, crafted stones' from the settings. */
    public static StoneDef def(ResourceLocation id) {
        return stone(id).orElseGet(() -> {
            PalantirSettings.Crafted c = settings().crafted();
            return new StoneDef(id.getPath(), c.will(), c.eyeChance(), c.color());
        });
    }

    /** One of the seven's names, e.g. "The Stone of Orthanc" (translation {@code palantir.<ns>.<path>}). */
    public static Component name(ResourceLocation id) {
        return Component.translatableWithFallback("palantir." + id.getNamespace() + "." + id.getPath(),
                def(id).name());
    }

    public static boolean isPalantir(ItemStack stack) {
        return stack.is(PALANTIR.get());
    }

    public static Optional<ResourceLocation> stoneOf(ItemStack stack) {
        return Optional.ofNullable(stack.get(STONE.get()));
    }

    /** One of the seven as an item (for the structures and loot that place them, commands and tests). */
    public static ItemStack stack(ResourceLocation stone) {
        ItemStack out = new ItemStack(PALANTIR.get());
        out.set(STONE.get(), stone);
        out.set(DataComponents.ITEM_NAME, name(stone));
        return out;
    }

    /** The first bound stone the player carries (hands first, then the rest of the inventory). */
    public static Optional<ItemStack> carried(ServerPlayer player) {
        for (ItemStack s : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (isPalantir(s) && s.has(STONE.get())) {
                return Optional.of(s);
            }
        }
        for (ItemStack s : player.getInventory().items) {
            if (isPalantir(s) && s.has(STONE.get())) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    /** The bound stone the player carries, by id. */
    public static Optional<ResourceLocation> carriedStone(ServerPlayer player) {
        return carried(player).flatMap(Palantiri::stoneOf);
    }

    /** The online player who carries {@code stone}, if any. */
    public static Optional<ServerPlayer> holderOf(MinecraftServer server, ResourceLocation stone) {
        return server.getPlayerList().getPlayers().stream()
                .filter(p -> carriedStone(p).filter(stone::equals).isPresent()).findFirst();
    }

    /**
     * Binds a crafted stone to the player who first uses it: it becomes a stone of its own, named by the anvil name it
     * was given, else after its maker. One of the seven is already bound and is returned as it is.
     */
    public static ResourceLocation bind(ServerPlayer player, ItemStack stack) {
        Optional<ResourceLocation> already = stoneOf(stack);
        if (already.isPresent()) {
            return already.get();
        }
        ResourceLocation id = LotrPort.id(MADE_PREFIX + Long.toHexString(player.getRandom().nextLong()));
        Component name = stack.has(DataComponents.CUSTOM_NAME) ? stack.getHoverName()
                : Component.translatableWithFallback("palantir.lotr_port.made", "%s's Palantír",
                        player.getGameProfile().getName());
        stack.set(STONE.get(), id);
        stack.set(DataComponents.ITEM_NAME, name);
        return id;
    }
}
