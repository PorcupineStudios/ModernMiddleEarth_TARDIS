package com.porcupinestudios.lotrport.npc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.faction.FactionKills;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * LOTR's travelling traders (LOTRTravellingTraderSpawner, LOTRTravellingTraderInfo): merchants of the Iron Hills, the
 * Blue Mountains, Dale, Dorwinion, Lothlórien, Rivendell, Harad and the Nomads, and the scrap trader, who come to a
 * player in the lands they travel and stay a day. Each kind waits a long while (LOTR: 0.8 to 10 hours) between visits;
 * then each tick it may come (1 in 1000) to a player who isn't its enemy and stands where it travels, 48 to 80 blocks
 * away, with a few guards of its people. It keeps near where it arrived; two minutes before it leaves it says so, and
 * at the end of the day it and its guards are gone. Arrivals and departures show above the hotbar, not in chat.
 *
 * <p>Data, reloaded by {@code /reload}: {@code data/<ns>/travelling_traders/<trader>.json} ({@link Trader}); how long
 * each kind still waits is saved per world ({@code lotr_port_travelling_traders}). {@code /lotr_trader visit <trader>}
 * brings one now (operators).
 */
public final class TravellingTraders {
    /**
     * A kind of travelling trader: the NPC, its guards, the biomes it travels, and LOTR's timings (ticks).
     *
     * @param chance chance per tick that it comes once its wait is over (LOTR: 1/1000)
     * @param retryMin wait after a try that found no player or spot
     */
    public record Trader(ResourceLocation npc, Optional<ResourceLocation> escort, int escortsMin, int escortsMax,
            List<ResourceLocation> biomes, float chance, int minWait, int maxWait, int retryMin, int retryMax, int stay,
            int warnBefore, int minDistance, int maxDistance, int homeRadius) {
        public static final Codec<Trader> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("npc").forGetter(Trader::npc),
                ResourceLocation.CODEC.optionalFieldOf("escort").forGetter(Trader::escort),
                Codec.intRange(0, 16).optionalFieldOf("escorts_min", 2).forGetter(Trader::escortsMin),
                Codec.intRange(0, 16).optionalFieldOf("escorts_max", 4).forGetter(Trader::escortsMax),
                ResourceLocation.CODEC.listOf().fieldOf("biomes").forGetter(Trader::biomes),
                Codec.floatRange(0, 1).optionalFieldOf("chance", 0.001f).forGetter(Trader::chance),
                Codec.INT.optionalFieldOf("min_wait", 57600).forGetter(Trader::minWait),
                Codec.INT.optionalFieldOf("max_wait", 720000).forGetter(Trader::maxWait),
                Codec.INT.optionalFieldOf("retry_min", 200).forGetter(Trader::retryMin),
                Codec.INT.optionalFieldOf("retry_max", 600).forGetter(Trader::retryMax),
                Codec.INT.optionalFieldOf("stay", 24000).forGetter(Trader::stay),
                Codec.INT.optionalFieldOf("warn_before", 2400).forGetter(Trader::warnBefore),
                Codec.INT.optionalFieldOf("min_distance", 48).forGetter(Trader::minDistance),
                Codec.INT.optionalFieldOf("max_distance", 80).forGetter(Trader::maxDistance),
                Codec.INT.optionalFieldOf("home_radius", 16).forGetter(Trader::homeRadius))
                .apply(i, Trader::new));
    }

    private static final CodecJsonLoader<Trader> LOADER = new CodecJsonLoader<>("travelling_traders", Trader.CODEC);
    /** Persistent-data key on a visiting trader and its guards: the game time they leave. */
    public static final String LEAVES_AT = "lotr_port_leaves_at";
    private static final int CHECK_TICKS = 20;

    private TravellingTraders() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
        NeoForge.EVENT_BUS.addListener(TravellingTraders::onTick);
        NeoForge.EVENT_BUS.addListener(TravellingTraders::onJoin);
    }

    public static Map<ResourceLocation, Trader> traders() {
        return LOADER.entries();
    }

    private static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        State state = State.get(level.getServer());
        if (level.getGameTime() % CHECK_TICKS == 0) {
            state.tickVisits(level);
        }
        if (!LotrDimensions.isMiddleEarth(level)) {
            return; // they travel Middle-earth's lands
        }
        RandomSource random = level.random;
        for (var e : traders().entrySet()) {
            Trader t = e.getValue();
            int wait = state.wait(e.getKey(), () -> randomWait(t, random));
            if (wait > 0) {
                state.setWait(e.getKey(), wait - 1);
            } else if (random.nextFloat() < t.chance()) {
                boolean came = false;
                for (ServerPlayer player : level.players()) {
                    if (!player.isSpectator() && visit(level, player, t, false).isPresent()) {
                        came = true;
                        break;
                    }
                }
                state.setWait(e.getKey(), came ? randomWait(t, random)
                        : Mth.randomBetweenInclusive(random, t.retryMin(), Math.max(t.retryMin(), t.retryMax())));
            }
        }
    }

    private static int randomWait(Trader t, RandomSource random) {
        return Mth.randomBetweenInclusive(random, t.minWait(), Math.max(t.minWait(), t.maxWait()));
    }

    /**
     * Brings a trader to {@code player}: a spot 48 to 80 blocks off in a biome it travels (or, with {@code anywhere},
     * any dry spot), if the player isn't its enemy. Returns the trader.
     */
    public static Optional<LotrNpc> visit(ServerLevel level, ServerPlayer player, Trader t, boolean anywhere) {
        RandomSource random = level.random;
        for (int attempt = 0; attempt < 16; attempt++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            int dist = anywhere ? 4 + random.nextInt(4)
                    : t.minDistance() + random.nextInt(Math.max(1, t.maxDistance() - t.minDistance() + 1));
            int x = Mth.floor(player.getX() + Mth.sin(angle) * dist);
            int z = Mth.floor(player.getZ() + Mth.cos(angle) * dist);
            if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
                continue;
            }
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (!anywhere && !level.getBiome(at).unwrapKey().map(k -> t.biomes().contains(k.location())).orElse(false)) {
                continue;
            }
            if (!standable(level, at, anywhere)) {
                continue;
            }
            Optional<LotrNpc> made = LotrNpc.create(level, t.npc(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5,
                    random);
            if (made.isEmpty()) {
                return Optional.empty();
            }
            LotrNpc trader = made.get();
            Optional<ResourceLocation> faction = FactionKills.factionOf(trader);
            if (!anywhere && faction.isPresent() && Alignment.get(player, faction.get()) < 0) {
                return Optional.empty(); // LOTR: it doesn't come to its enemies
            }
            long leaves = level.getGameTime() + t.stay();
            arrive(level, trader, at, t, leaves);
            List<UUID> escorts = new ArrayList<>();
            t.escort().ifPresent(type -> {
                int n = Mth.randomBetweenInclusive(random, t.escortsMin(), Math.max(t.escortsMin(), t.escortsMax()));
                for (int i = 0; i < n; i++) {
                    LotrNpc.create(level, type, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random).ifPresent(g -> {
                        arrive(level, g, at, t, leaves);
                        escorts.add(g.getUUID());
                    });
                }
            });
            State.get(level.getServer()).add(new Visit(trader.getUUID(), escorts, leaves, false, level.dimension().location()));
            Component name = trader.getDisplayName().copy().withStyle(ChatFormatting.YELLOW);
            for (ServerPlayer p : level.players()) {
                p.displayClientMessage(p == player
                        ? Component.translatableWithFallback("lotr.travellingTrader.arrive", "%s has arrived nearby",
                                name)
                        : Component.translatableWithFallback("lotr.travellingTrader.arriveMP",
                                "%s has arrived near %s", name, player.getDisplayName()), true);
            }
            return Optional.of(trader);
        }
        return Optional.empty();
    }

    private static void arrive(ServerLevel level, LotrNpc npc, BlockPos home, Trader t, long leaves) {
        npc.setPersistenceRequired();
        npc.restrictTo(home, t.homeRadius());
        npc.getPersistentData().putLong(LEAVES_AT, leaves);
        level.addFreshEntity(npc);
    }

    /**
     * Dry land above the sea with room to stand, as LOTR's spot check (not on leaves, water or in a wall); brought by
     * the command, anywhere dry.
     */
    private static boolean standable(ServerLevel level, BlockPos at, boolean anywhere) {
        if (!anywhere && at.getY() <= level.getSeaLevel()) {
            return false;
        }
        BlockState ground = level.getBlockState(at.below());
        return ground.isSolid() && !ground.is(BlockTags.LEAVES) && level.getFluidState(at).isEmpty()
                && level.getFluidState(at.below()).isEmpty() && !level.getBlockState(at).isSolid()
                && !level.getBlockState(at.above()).isSolid();
    }

    /** A trader or guard whose day is over doesn't come back when its chunk loads again. */
    private static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getLevel() instanceof ServerLevel level
                && event.getEntity().getPersistentData().contains(LEAVES_AT)
                && level.getGameTime() >= event.getEntity().getPersistentData().getLong(LEAVES_AT)) {
            event.setCanceled(true);
        }
    }

    /** A visit: the trader, its guards, when they leave, and whether the trader has said it is leaving. */
    public record Visit(UUID trader, List<UUID> escorts, long leaves, boolean warned, ResourceLocation dimension) {
        public static final Codec<Visit> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("trader").forGetter(Visit::trader),
                UUIDUtil.CODEC.listOf().optionalFieldOf("escorts", List.of()).forGetter(Visit::escorts),
                Codec.LONG.fieldOf("leaves").forGetter(Visit::leaves),
                Codec.BOOL.optionalFieldOf("warned", false).forGetter(Visit::warned),
                ResourceLocation.CODEC.optionalFieldOf("dimension", LotrDimensions.MIDDLE_EARTH.location())
                        .forGetter(Visit::dimension)).apply(i, Visit::new));
    }

    /** How long each kind still waits, and the visits under way; saved per world. */
    public static final class State extends SavedData {
        public static final int DATA_VERSION = 1;
        private static final Codec<Map<ResourceLocation, Integer>> WAITS =
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT);
        private static final SavedData.Factory<State> FACTORY = new SavedData.Factory<>(State::new, State::load, null);
        private final Map<ResourceLocation, Integer> waits = new HashMap<>();
        private final List<Visit> visits = new ArrayList<>();

        public static State get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "lotr_port_travelling_traders");
        }

        int wait(ResourceLocation trader, java.util.function.IntSupplier first) {
            Integer w = waits.get(trader);
            if (w == null) {
                w = first.getAsInt();
                waits.put(trader, w);
                setDirty();
            }
            return w;
        }

        public void setWait(ResourceLocation trader, int ticks) {
            waits.put(trader, ticks);
            setDirty();
        }

        void add(Visit v) {
            visits.add(v);
            setDirty();
        }

        /** For tests and commands: the visit of {@code trader} ends at {@code time}. */
        public void endNow(UUID trader, long time) {
            visits.replaceAll(v -> v.trader().equals(trader)
                    ? new Visit(v.trader(), v.escorts(), time, true, v.dimension()) : v);
            setDirty();
        }

        public List<Visit> visits() {
            return List.copyOf(visits);
        }

        /** Warns players two minutes before a trader leaves, and sends the trader and its guards off at the end. */
        void tickVisits(ServerLevel level) {
            long now = level.getGameTime();
            for (int i = visits.size() - 1; i >= 0; i--) {
                Visit v = visits.get(i);
                if (!v.dimension().equals(level.dimension().location())) {
                    continue;
                }
                Entity trader = level.getEntity(v.trader());
                Trader kind = trader instanceof LotrNpc n ? traders().values().stream()
                        .filter(t -> t.npc().equals(n.typeId())).findFirst().orElse(null) : null;
                int warnBefore = kind != null ? kind.warnBefore() : 2400;
                if (now >= v.leaves()) {
                    if (trader != null && trader.isAlive()) {
                        Component name = trader.getDisplayName().copy().withStyle(ChatFormatting.YELLOW);
                        for (ServerPlayer p : level.players()) {
                            p.displayClientMessage(Component.translatableWithFallback("lotr.travellingTrader.depart",
                                    "%s has left the area", name), true);
                        }
                        trader.discard();
                    }
                    for (UUID id : v.escorts()) {
                        Entity e = level.getEntity(id);
                        if (e != null) {
                            e.discard();
                        }
                    }
                    visits.remove(i);
                    setDirty();
                } else if (!v.warned() && now >= v.leaves() - warnBefore && trader != null && trader.isAlive()) {
                    Component name = trader.getDisplayName().copy().withStyle(ChatFormatting.YELLOW);
                    for (ServerPlayer p : level.players()) {
                        if (p.distanceToSqr(trader) < 64 * 64) {
                            p.displayClientMessage(Component.translatableWithFallback(
                                    "npc.lotr_port.travelling_trader.leaving", "%s will be leaving soon", name), true);
                        }
                    }
                    visits.set(i, new Visit(v.trader(), v.escorts(), v.leaves(), true, v.dimension()));
                    setDirty();
                }
            }
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("dataVersion", DATA_VERSION);
            WAITS.encodeStart(NbtOps.INSTANCE, waits).ifSuccess(t -> tag.put("waits", t));
            Visit.CODEC.listOf().encodeStart(NbtOps.INSTANCE, visits).ifSuccess(t -> tag.put("visits", t));
            return tag;
        }

        static State load(CompoundTag tag, HolderLookup.Provider registries) {
            State s = new State(); // dataVersion 1: waits by trader id, visits under way
            if (tag.contains("waits")) {
                WAITS.parse(NbtOps.INSTANCE, tag.get("waits")).ifSuccess(s.waits::putAll);
            }
            if (tag.contains("visits")) {
                Visit.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("visits")).ifSuccess(s.visits::addAll);
            }
            return s;
        }
    }

    // ---------------------------------------------------------------- command

    public static void registerCommands(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("lotr_trader").requires(s -> s.hasPermission(2))
                .then(Commands.literal("visit").then(Commands.argument("trader", ResourceLocationArgument.id())
                        .suggests((c, b) -> SharedSuggestionProvider.suggestResource(traders().keySet(), b))
                        .executes(TravellingTraders::visitNow))));
    }

    private static int visitNow(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "trader");
        Trader t = traders().get(id);
        if (t == null) {
            ctx.getSource().sendFailure(Component.literal("No travelling trader " + id));
            return 0;
        }
        Optional<LotrNpc> came = visit(player.serverLevel(), player, t, true);
        if (came.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("No room for " + id + " here"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal("Brought " + id), true);
        return 1;
    }
}
