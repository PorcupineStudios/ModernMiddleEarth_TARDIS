package com.porcupinestudios.tardisrb.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.paradox.Paradox;
import com.porcupinestudios.ringbearer.api.paradox.Past;
import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.space.Planets;
import com.porcupinestudios.tardisrb.space.Systems;
import com.porcupinestudios.tardisrb.time.mixin.MinecraftServerAccessor;
import com.porcupinestudios.tardisrb.vortex.Vortex;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.progress.ChunkProgressListener;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Past worlds: the past of a dimension, for one crew in one moment, as a level of its own. Its chunks are made by the
 * dimension's own generator (the same seed: the same land) and then set to the moment from the block recorder
 * ({@link PastChunks}), so the past is the present with every later change turned back. The moment moves on while the
 * crew stays, and changes come due around them. Changing dimension inside a past goes to the past of the other
 * dimension (the transition mixins in {@code time/mixin}, Immersive Portals' nether portals in
 * {@code compat/immportals}), except into timeless dimensions (the TARDIS interior, the vortex, space, and the
 * {@code timeless} list) and trips home.
 *
 * <p>A past is keyed {@code tardis_rb:past/<crew>_<origin>/<namespace>/<path>}: the crew (a TARDIS, or a lone
 * traveller), the moment it arrived in, and the dimension it is the past of. Pasts stay open while a traveller of that
 * crew is in that moment (online or not) or the TARDIS stands in one, and are reopened when the server starts; then
 * they close and their folder is deleted. Kept in {@code data/tardis_rb_pasts.dat}.
 */
public final class PastWorlds extends SavedData {
    public static final String FILE = "tardis_rb_pasts";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    private static final String PREFIX = "past/";
    private static final SavedData.Factory<PastWorlds> FACTORY = new SavedData.Factory<>(PastWorlds::new,
            PastWorlds::load, null);

    /**
     * One open past.
     *
     * @param key its level
     * @param source the dimension it is the past of
     * @param crew the TARDIS (or lone traveller) it belongs to
     * @param origin the moment the crew arrived in
     * @param since the present's game tick then
     */
    public record Info(ResourceKey<Level> key, ResourceKey<Level> source, UUID crew, long origin, long since) {
        static final Codec<ResourceKey<Level>> DIM = ResourceKey.codec(Registries.DIMENSION);
        static final Codec<Info> CODEC = RecordCodecBuilder.create(i -> i.group(
                DIM.fieldOf("key").forGetter(Info::key),
                DIM.fieldOf("source").forGetter(Info::source),
                UUIDUtil.CODEC.fieldOf("crew").forGetter(Info::crew),
                Codec.LONG.fieldOf("origin").forGetter(Info::origin),
                Codec.LONG.fieldOf("since").forGetter(Info::since))
                .apply(i, Info::new));

        /** The moment it is there when the present is {@code now}. */
        public long moment(long now) {
            return origin + (now - since);
        }

        /** The paradox meter's id: the crew's stay in this moment, shared by all its dimensions. */
        public String pastId() {
            return PastWorlds.pastId(crew, origin);
        }
    }

    private static final Codec<List<Info>> INFOS = Info.CODEC.listOf();
    private static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> false);

    private final Map<ResourceKey<Level>, Info> open = new LinkedHashMap<>();

    public static void register(IEventBus modBus) {
        PastTuning.register();
        modBus.addListener((RegisterProvidersEvent e) -> {
            e.unrecorded(PastWorlds::isPast);
            e.past(PastWorlds::pastOf);
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> reopen(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                // a mod's teleport may not say so: check where everyone is once a second
                e.getServer().getPlayerList().getPlayers().forEach(PastWorlds::arrivedIn);
            }
            if (e.getServer().getTickCount() % 100 == 0) {
                closeUnused(e.getServer());
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                arrivedIn(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && !e.isEndConquered()) {
                arrivedIn(p);
            }
        });
        PastChunks.register();
        PastActions.register();
        PastEntities.register();
        TimeTools.register();
        ParadoxEffects.register();
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> ParadoxEffects.forget(e.getEntity().getUUID()));
    }

    public static PastWorlds get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    // ---------------------------------------------------------------- keys

    public static String pastId(UUID crew, long origin) {
        return crew + "@" + origin;
    }

    /** Whether a dimension is a past world (by its key alone). */
    public static boolean isPast(ResourceKey<Level> key) {
        return key.location().getNamespace().equals(TardisRB.MOD_ID) && key.location().getPath().startsWith(PREFIX);
    }

    /** The key of the past of {@code source} for a crew in a moment. */
    public static ResourceKey<Level> keyOf(ResourceKey<Level> source, UUID crew, long origin) {
        ResourceLocation s = source.location();
        String c = crew.toString().replace("-", "").substring(0, 12);
        return ResourceKey.create(Registries.DIMENSION, TardisRB.id(PREFIX + c + "_" + origin + "/"
                + s.getNamespace() + "/" + s.getPath()));
    }

    /** What a past level is the past of, or empty if it isn't a past. */
    public static Optional<Info> info(MinecraftServer server, ResourceKey<Level> key) {
        return isPast(key) ? Optional.ofNullable(get(server).open.get(key)) : Optional.empty();
    }

    /** The present dimension a dimension stands for: a past's source, any other itself. */
    public static ResourceKey<Level> present(MinecraftServer server, ResourceKey<Level> key) {
        return info(server, key).map(Info::source).orElse(key);
    }

    /** Whether a dimension has no past: going there from a past goes to the dimension itself. */
    /** Other mods' dimensions with no past, e.g. The Cyberman Mod's TARDIS interiors (compat/cyberman). */
    private static final java.util.List<java.util.function.Predicate<ResourceKey<Level>>> TIMELESS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addTimeless(java.util.function.Predicate<ResourceKey<Level>> test) {
        TIMELESS.add(test);
    }

    public static boolean timeless(MinecraftServer server, ServerLevel level) {
        ResourceKey<Level> key = level.dimension();
        if (key.equals(Interiors.DIMENSION) || key.equals(Vortex.DIMENSION) || Planets.isSpace(server, key)
                || Systems.isSystem(server, key) || TIMELESS.stream().anyMatch(t -> t.test(key))) {
            return true;
        }
        for (String s : PastTuning.get().timeless()) {
            if (s.startsWith("#")) {
                ResourceLocation tag = ResourceLocation.tryParse(s.substring(1));
                if (tag != null && level.dimensionTypeRegistration().is(TagKey.create(Registries.DIMENSION_TYPE, tag))) {
                    return true;
                }
            } else if (key.location().toString().equals(s)) {
                return true;
            }
        }
        return false;
    }

    /** The shared API's question: the past a player stands in (only in a past world). */
    public static Optional<Past> pastOf(ServerPlayer player) {
        return info(player.server, player.level().dimension())
                .map(i -> new Past(i.pastId(), i.source(), i.moment(TimeTravel.now(player.server))));
    }

    // ---------------------------------------------------------------- opening and closing

    /**
     * The past of {@code source} for a crew in a moment, opened (made, or taken from disk) if needed. Null when past
     * worlds are off, {@code source} doesn't exist, or it is timeless.
     */
    @Nullable
    public static ServerLevel open(MinecraftServer server, ResourceKey<Level> source, UUID crew, long origin,
            long since) {
        ServerLevel src = server.getLevel(source);
        if (!PastTuning.get().enabled() || src == null || isPast(source) || timeless(server, src)) {
            return null;
        }
        ResourceKey<Level> key = keyOf(source, crew, origin);
        ServerLevel level = server.getLevel(key);
        if (level != null) {
            return level;
        }
        PastWorlds data = get(server);
        Info info = data.open.computeIfAbsent(key, k -> new Info(k, source, crew, origin, since));
        data.setDirty();
        return create(server, info, src);
    }

    /** The past of another dimension, in the same crew and moment as the past {@code from} is in. */
    @Nullable
    public static ServerLevel sibling(MinecraftServer server, Info from, ResourceKey<Level> source) {
        return open(server, source, from.crew(), from.origin(), from.since());
    }

    private static ServerLevel create(MinecraftServer server, Info info, ServerLevel src) {
        MinecraftServerAccessor access = (MinecraftServerAccessor) server;
        LevelStem stem = new LevelStem(src.dimensionTypeRegistration(), src.getChunkSource().getGenerator());
        DerivedLevelData data = new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData());
        ServerLevel level = new ServerLevel(server, access.tardisrb$executor(), access.tardisrb$storageSource(), data,
                info.key(), stem, QUIET, false, BiomeManager.obfuscateSeed(server.getWorldData().worldGenOptions()
                        .seed()), List.of(), false, src.getRandomSequences());
        server.forgeGetWorldMap().put(info.key(), level);
        server.markWorldsDirty();
        NeoForge.EVENT_BUS.post(new LevelEvent.Load(level));
        com.porcupinestudios.tardisrb.compat.immportals.PastDimensions.changed(server);
        announce(server);
        TardisRB.LOG.info("Opened the past of {} at tick {} for {} as {}", info.source().location(), info.origin(),
                info.crew(), info.key().location());
        return level;
    }

    /** Tells every client which levels there are now (see {@code TimeNet.Levels}). */
    private static void announce(MinecraftServer server) {
        List<net.minecraft.resources.ResourceLocation> all = new ArrayList<>();
        for (ResourceKey<Level> k : server.levelKeys()) {
            all.add(k.location());
        }
        net.neoforged.neoforge.network.PacketDistributor.sendToAllPlayers(
                new com.porcupinestudios.tardisrb.net.TimeNet.Levels(all));
    }

    /** Reopens the pasts open when the server stopped (players may be standing in them). */
    private static void reopen(MinecraftServer server) {
        for (Info info : List.copyOf(get(server).open.values())) {
            ServerLevel src = server.getLevel(info.source());
            if (src != null && server.getLevel(info.key()) == null) {
                create(server, info, src);
            }
        }
    }

    /** Pasts kept open for someone on the way into them (a passage through time), until a present tick. */
    private static final Map<ResourceKey<Level>, Long> HELD = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Keeps a past open until {@code untilTick} (the present's) though nobody is in it yet: for whatever brings a
     * traveller in after a while (its chunks are made meanwhile).
     */
    public static void hold(ResourceKey<Level> key, long untilTick) {
        HELD.merge(key, untilTick, Math::max);
    }

    /** Closes every past nobody needs: no traveller of its crew is in its moment, and the TARDIS isn't in it. */
    static void closeUnused(MinecraftServer server) {
        PastWorlds data = get(server);
        if (data.open.isEmpty()) {
            return;
        }
        long now = TimeTravel.now(server);
        HELD.values().removeIf(until -> until < now);
        TimeTravel travel = TimeTravel.get(server);
        Set<String> needed = new HashSet<>();
        travel.visits().forEach((player, v) -> needed.add(pastId(TimeTravel.crewOf(player, v), v.moment())));
        Set<ResourceKey<Level>> standing = new HashSet<>();
        for (TardisRecord t : TardisManager.get(server).all()) {
            t.location().map(GlobalPos::dimension).ifPresent(standing::add);
        }
        for (Info info : List.copyOf(data.open.values())) {
            ServerLevel level = server.getLevel(info.key());
            boolean occupied = level != null && !level.players().isEmpty();
            if (!occupied && !standing.contains(info.key()) && !needed.contains(info.pastId())
                    && !HELD.containsKey(info.key())) {
                close(server, info);
            }
        }
    }

    /** Closes a past now: anyone still in it goes to the present, its level goes, its folder is deleted. */
    public static void close(MinecraftServer server, Info info) {
        PastWorlds data = get(server);
        ServerLevel level = server.getLevel(info.key());
        if (level != null) {
            ServerLevel src = server.getLevel(info.source());
            for (ServerPlayer p : List.copyOf(level.players())) {
                ServerLevel to = src != null ? src : server.overworld();
                unmapped(() -> p.teleportTo(to, p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()));
            }
            com.porcupinestudios.tardisrb.compat.immportals.PastDimensions.removing(server, level);
            NeoForge.EVENT_BUS.post(new LevelEvent.Unload(level));
            server.forgeGetWorldMap().remove(info.key());
            server.markWorldsDirty();
            try {
                level.noSave = true;
                level.close();
            } catch (IOException e) {
                TardisRB.LOG.error("Could not close the past {}", info.key().location(), e);
            }
            com.porcupinestudios.tardisrb.compat.immportals.PastDimensions.changed(server);
            announce(server);
        }
        PastChunks.forget(info.key());
        data.open.remove(info.key());
        data.setDirty();
        boolean last = data.open.values().stream().noneMatch(i -> i.pastId().equals(info.pastId()));
        if (last) {
            Paradox.get(server).close(info.pastId());
        }
        Path folder = ((MinecraftServerAccessor) server).tardisrb$storageSource().getDimensionPath(info.key());
        try {
            if (Files.exists(folder)) {
                try (var walk = Files.walk(folder)) {
                    for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                        Files.deleteIfExists(p);
                    }
                }
            }
        } catch (IOException e) {
            TardisRB.LOG.warn("Could not delete the past's folder {}", folder, e);
        }
        TardisRB.LOG.info("Closed the past {}", info.key().location());
    }

    /** When the pasts of a crew's stay in a moment opened (the present's tick), if any is open. */
    public static java.util.OptionalLong sinceOf(MinecraftServer server, UUID crew, long origin) {
        for (Info i : get(server).open.values()) {
            if (i.crew().equals(crew) && i.origin() == origin) {
                return java.util.OptionalLong.of(i.since());
            }
        }
        return java.util.OptionalLong.empty();
    }

    /** Every open past of a crew's stay in a moment. */
    public static List<Info> ofPast(MinecraftServer server, String pastId) {
        List<Info> out = new ArrayList<>();
        for (Info i : get(server).open.values()) {
            if (i.pastId().equals(pastId)) {
                out.add(i);
            }
        }
        return out;
    }

    public static List<Info> all(MinecraftServer server) {
        return List.copyOf(get(server).open.values());
    }

    // ---------------------------------------------------------------- moving between dimensions

    /**
     * Where an entity changing dimension really goes: from a past into an ordinary dimension, the past of that
     * dimension (same crew and moment); anything else as asked.
     */
    public static ServerLevel mapTarget(@Nullable Level from, ServerLevel target) {
        if (BYPASS.get() || !(from instanceof ServerLevel src) || isPast(target.dimension())) {
            return target;
        }
        MinecraftServer server = src.getServer();
        Optional<Info> info = info(server, src.dimension());
        if (info.isEmpty() || timeless(server, target)) {
            return target;
        }
        ServerLevel past = sibling(server, info.get(), target.dimension());
        return past != null ? past : target;
    }

    /** A dimension transition with its target mapped by {@link #mapTarget} (the transition mixins). */
    public static net.minecraft.world.level.portal.DimensionTransition remap(net.minecraft.world.entity.Entity entity,
            @Nullable net.minecraft.world.level.portal.DimensionTransition t) {
        if (t == null) {
            return null;
        }
        ServerLevel to = mapTarget(entity.level(), t.newLevel());
        return to == t.newLevel() ? t : new net.minecraft.world.level.portal.DimensionTransition(to, t.pos(),
                t.speed(), t.yRot(), t.xRot(), t.missingRespawnBlock(), t.postDimensionTransition());
    }

    /** The dimension a past-aware portal in {@code from} leads to for {@code to} (a present key). */
    public static ResourceKey<Level> mapKey(ServerLevel from, ResourceKey<Level> to) {
        ServerLevel target = from.getServer().getLevel(to);
        return target == null ? to : mapTarget(from, target).dimension();
    }

    /** Runs a move that must not be sent into a past (going home). */
    public static void unmapped(Runnable move) {
        boolean was = BYPASS.get();
        BYPASS.set(true);
        try {
            move.run();
        } finally {
            BYPASS.set(was);
        }
    }

    public static <T> T unmapped(Supplier<T> move) {
        boolean was = BYPASS.get();
        BYPASS.set(true);
        try {
            return move.get();
        } finally {
            BYPASS.set(was);
        }
    }

    /**
     * A player came into a level: into an ordinary present dimension (respawned, teleported by a command, out through
     * a timeless dimension's exit) they are home; into a past, the past's moment is theirs.
     */
    static void arrivedIn(ServerPlayer player) {
        MinecraftServer server = player.server;
        ServerLevel level = player.serverLevel();
        if (!PastTuning.get().enabled()) {
            return;
        }
        if (isPast(level.dimension())) {
            info(server, level.dimension()).ifPresent(i -> TimeTravel.adopt(player, i));
            return;
        }
        if (timeless(server, level)) {
            return;
        }
        if (TimeTravel.visit(server, player.getUUID()).isPresent()) {
            TimeTravel.home(player);
        }
    }

    /**
     * Moves a player standing in an ordinary dimension into its past for their visit (a traveller sent without a
     * TARDIS). Nothing happens if past worlds are off or they stand somewhere timeless.
     */
    static void enter(ServerPlayer player, UUID crew, TimeTravel.Visit visit) {
        ServerLevel here = player.serverLevel();
        if (isPast(here.dimension())) {
            Optional<Info> in = info(player.server, here.dimension());
            if (in.isPresent() && in.get().crew().equals(crew) && in.get().origin() == visit.moment()) {
                return;
            }
            here = Optional.ofNullable(player.server.getLevel(present(player.server, here.dimension())))
                    .orElse(player.server.overworld());
        }
        ServerLevel past = open(player.server, here.dimension(), crew, visit.moment(), visit.since());
        if (past == null) {
            return;
        }
        Vec3 at = player.position();
        past.getChunk((int) Math.floor(at.x) >> 4, (int) Math.floor(at.z) >> 4, ChunkStatus.FULL, true);
        unmapped(() -> player.teleportTo(past, at.x, at.y, at.z, player.getYRot(), player.getXRot()));
    }

    /** Takes a player out of a past to the same spot in the present (going home). */
    static void leave(ServerPlayer player) {
        Optional<Info> info = info(player.server, player.level().dimension());
        if (info.isEmpty()) {
            return;
        }
        ServerLevel to = Optional.ofNullable(player.server.getLevel(info.get().source()))
                .orElse(player.server.overworld());
        Vec3 at = player.position();
        unmapped(() -> player.teleportTo(to, at.x, at.y, at.z, player.getYRot(), player.getXRot()));
    }

    // ---------------------------------------------------------------- the rest

    private static final ChunkProgressListener QUIET = new ChunkProgressListener() {
        @Override
        public void updateSpawnPos(ChunkPos center) {}

        @Override
        public void onStatusChange(ChunkPos pos, @Nullable ChunkStatus status) {}

        @Override
        public void start() {}

        @Override
        public void stop() {}
    };

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        INFOS.encodeStart(NbtOps.INSTANCE, List.copyOf(open.values())).result().ifPresent(t -> tag.put("open", t));
        return tag;
    }

    public static PastWorlds load(CompoundTag tag, HolderLookup.Provider registries) {
        PastWorlds data = new PastWorlds();
        if (tag.contains("open")) {
            INFOS.parse(NbtOps.INSTANCE, tag.get("open"))
                    .resultOrPartial(err -> TardisRB.LOG.error("Some pasts could not be read: {}", err))
                    .ifPresent(list -> list.forEach(i -> data.open.put(i.key(), i)));
        }
        return data;
    }
}
