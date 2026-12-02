package com.porcupinestudios.lotrport.halflife;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.ringbearer.api.paradox.ParadoxAction;
import com.porcupinestudios.ringbearer.api.paradox.Past;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringbearer.api.time.PlayedClock;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Half-life ores, Middle-earth's "fading of the Ages" (docs/plans/half-life-ores.md): what is left of older Ages in the
 * rock, whose virtue fades as the world ages. A charge cell drains a block's worth at the moment its holder stands in
 * (a traveller in the past drains the past's worth) and the block turns to depleted rock. The worth is a pure function
 * of the world's played age ({@link HalfLifeTier#fading}), so nothing per block is kept. Energy is held as the shared
 * API's {@link TimeCharge}, so the TARDIS takes it by tier without naming these items.
 *
 * <p>Draining in a past is offered to the paradox meter ({@link ParadoxAction#DRAIN}): ore someone drains later is
 * drained twice.
 */
public final class HalfLife {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(LotrPort.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LotrPort.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB,
            LotrPort.MOD_ID);
    private static final CodecJsonLoader<HalfLifeTier> TIERS = new CodecJsonLoader<>("half_life", HalfLifeTier.CODEC);
    private static final CodecJsonLoader<OreFinder.Settings> FINDER = new CodecJsonLoader<>("half_life_finder",
            OreFinder.Settings.CODEC);

    public static final DeferredBlock<Block> ITHILITE = ore("ithilite_ore", "Ithilite Ore", MapColor.QUARTZ, 0, 3.0F);
    public static final DeferredBlock<Block> WESTERNESSE = ore("westernesse_crystal_ore", "Westernesse Crystal Ore",
            MapColor.COLOR_LIGHT_BLUE, 3, 4.0F);
    public static final DeferredBlock<Block> TREELIGHT = ore("treelight_shard_ore", "Treelight Shard Ore",
            MapColor.GOLD, 7, 5.0F);
    public static final DeferredBlock<Block> SONG_STONE = ore("song_stone", "Song-stone", MapColor.COLOR_PURPLE, 10,
            6.0F);
    public static final DeferredBlock<Block> DEPLETED = BLOCKS.register("depleted_rock", () -> new Named(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5F, 6.0F).sound(SoundType.TUFF)
                    .requiresCorrectToolForDrops(), "Depleted Rock"));
    public static final DeferredItem<ChargeCellItem> CELL = ITEMS.register("charge_cell",
            () -> new ChargeCellItem(new Item.Properties().stacksTo(1)
                    .component(ApiComponents.TIME_CHARGE.get(), TimeCharge.EMPTY)));
    public static final DeferredItem<OreFinder> FINDER_ITEM = ITEMS.register("ore_finder",
            () -> new OreFinder(new Item.Properties().stacksTo(1)));

    static {
        item(DEPLETED);
    }

    public static final Supplier<CreativeModeTab> TAB = TABS.register("half_life", () -> CreativeModeTab.builder()
            .title(Component.translatableWithFallback("itemGroup.lotr_port.half_life", "Fading of the Ages"))
            .icon(() -> new ItemStack(TREELIGHT.get()))
            .displayItems((params, out) -> {
                out.accept(ITHILITE.get());
                out.accept(WESTERNESSE.get());
                out.accept(TREELIGHT.get());
                out.accept(SONG_STONE.get());
                out.accept(DEPLETED.get());
                out.accept(CELL.get());
                out.accept(FINDER_ITEM.get());
            })
            .build());

    private HalfLife() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(TIERS);
            e.addListener(FINDER);
        });
    }

    private static DeferredBlock<Block> ore(String id, String name, MapColor color, int light, float hardness) {
        DeferredBlock<Block> b = BLOCKS.register(id, () -> new Named(BlockBehaviour.Properties.of().mapColor(color)
                .strength(hardness, 6.0F).requiresCorrectToolForDrops().lightLevel(s -> light)
                .sound(light > 0 ? SoundType.AMETHYST : SoundType.STONE), name));
        item(b);
        return b;
    }

    private static void item(DeferredBlock<Block> block) {
        ITEMS.register(block.getId().getPath(), () -> new BlockItem(block.get(), new Item.Properties()) {
            @Override
            public Component getName(ItemStack stack) {
                return block.get().getName();
            }
        });
    }

    /** A block whose name has an English fallback (until the lang files have it). */
    static final class Named extends Block {
        private final String fallback;

        Named(BlockBehaviour.Properties props, String fallback) {
            super(props);
            this.fallback = fallback;
        }

        @Override
        public net.minecraft.network.chat.MutableComponent getName() {
            return Component.translatableWithFallback(getDescriptionId(), fallback);
        }
    }

    // ---------------------------------------------------------------- tiers and worth

    /** The tier data of an ore block, if it is one. */
    public static Optional<HalfLifeTier> tierOf(BlockState state) {
        net.minecraft.resources.ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        for (HalfLifeTier t : TIERS.entries().values()) {
            if (t.block().equals(id)) {
                return Optional.of(t);
            }
        }
        return Optional.empty();
    }

    /** The ore finder's numbers ({@code half_life_finder/settings.json}). */
    public static OreFinder.Settings finder() {
        return FINDER.entries().values().stream().findFirst().orElse(OreFinder.Settings.DEFAULT);
    }

    public static List<HalfLifeTier> tiers() {
        return List.copyOf(TIERS.entries().values());
    }

    /**
     * The game tick a player is in: their moment in the past, else now. Its played age drives the worth (an empty
     * server spends nothing).
     */
    public static long momentOf(ServerPlayer player) {
        return Providers.timeOf(player).orElse(player.server.overworld().getGameTime());
    }

    /** A block's worth, in whole units, at a game tick. */
    public static long worth(MinecraftServer server, HalfLifeTier tier, long gameTick) {
        return tier.fading().units(PlayedClock.playedAt(server, gameTick));
    }

    /**
     * Drains an ore block into a cell: its worth at the holder's moment, as much as the cell takes; the block becomes
     * depleted rock. Gives a message for the player (why not, or what was drained).
     */
    static Component drain(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack cell) {
        BlockState state = level.getBlockState(pos);
        Optional<HalfLifeTier> tier = tierOf(state);
        if (tier.isEmpty()) {
            return Component.empty();
        }
        TimeCharge charge = TimeCharge.of(cell);
        if (charge.tier() != 0 && charge.tier() != tier.get().tier() && charge.energy() > 0) {
            return Component.translatableWithFallback("lotr_port.half_life.wrong_energy",
                    "This cell holds another energy").withStyle(ChatFormatting.GRAY);
        }
        long capacity = tier.get().cellCapacity();
        long room = capacity - (charge.tier() == tier.get().tier() ? charge.energy() : 0);
        if (room <= 0) {
            return Component.translatableWithFallback("lotr_port.half_life.full", "The cell is full")
                    .withStyle(ChatFormatting.GRAY);
        }
        long units = worth(level.getServer(), tier.get(), momentOf(player));
        Optional<Past> past = Providers.pastOf(player);
        if (past.isPresent()) {
            Paradox.Outcome out = Paradox.get(level.getServer()).judge(level.getServer(), new ParadoxAction(player,
                    past.get(), ParadoxAction.DRAIN, level, Optional.of(pos.immutable()), state, List.of(), units,
                    tier.get().energy()));
            if (out.refused()) {
                return Component.translatableWithFallback("lotr_port.half_life.refused",
                        "Something holds the cell back: someone drains this later").withStyle(ChatFormatting.GRAY);
            }
        }
        long have = charge.tier() == tier.get().tier() ? charge.energy() : 0;
        long taken = Math.min(units, room);
        cell.set(ApiComponents.TIME_CHARGE.get(), new TimeCharge(tier.get().tier(), have + taken, capacity));
        if (com.porcupinestudios.ringbearer.api.record.BlockLog.recorded(level)) {
            // the recorder keeps who drained it: a traveller draining the same block earlier is a duplicate
            com.porcupinestudios.ringbearer.api.record.BlockLog.get(level.getServer()).claim(level, pos,
                    com.porcupinestudios.ringbearer.api.record.BlockActors.actor(player));
        }
        level.setBlockAndUpdate(pos, DEPLETED.get().defaultBlockState());
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F,
                0.6F + 0.2F * tier.get().tier());
        return Component.translatableWithFallback("lotr_port.half_life.drained", "Drained %s %s (cell %s / %s)",
                taken, energyName(tier.get().energy()), have + taken, capacity).withStyle(ChatFormatting.AQUA);
    }

    public static Component energyName(String energy) {
        String fallback = energy.isEmpty() ? energy : Character.toUpperCase(energy.charAt(0)) + energy.substring(1);
        return Component.translatableWithFallback("lotr_port.energy." + energy, fallback);
    }

    /** The energy name of a tier number (for a cell's tooltip). */
    static Optional<HalfLifeTier> tier(int n) {
        return TIERS.entries().values().stream().filter(t -> t.tier() == n).findFirst();
    }
}
