package com.porcupinestudios.lotrport.travel;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.colony.members.Perm;
import com.porcupinestudios.lotrport.land.Protection;
import com.porcupinestudios.lotrport.progress.Achievements;
import com.porcupinestudios.lotrport.social.Social;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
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
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * LOTR's custom waypoints: a player makes a waypoint where they stand, names it, renames or deletes it, and shares
 * it with fellowships they are in. Members of those fellowships see it on their map as a shared waypoint, locked
 * until they have come within {@link CustomWaypointSettings#unlockRange} blocks of it; they may hide it. A player may
 * have {@code base + achievements / achievements_per_extra} waypoints (LOTR: 5 + 1 per 5). Waypoints can't be made
 * on land claimed by someone else (LOTR's banner protection). Travel follows the usual rules (the wait, no enemy
 * attacking) and lands on the nearest safe block in the waypoint's column, as LOTR's did.
 * <p>
 * Kept in the overworld's data storage, not on the player, so a shared waypoint is there for fellowship members
 * while its owner is offline (LOTR copied it into each member's data instead). Fellowships the owner has left are
 * skipped wherever sharing is read, so leaving or disbanding needs no clean-up.
 */
public final class CustomWaypoints extends SavedData {
    public static final String FILE = "lotr_port_custom_waypoints";
    public static final int DATA_VERSION = 1;
    /** Namespace of the map ids of custom waypoints: {@code lotr_port_custom:<owner uuid>/<id>}. */
    public static final String MARK_NAMESPACE = "lotr_port_custom";
    public static final ResourceLocation HISTORY_TYPE = LotrPort.id("custom_waypoint");
    private static final ResourceLocation SETTINGS_ID = LotrPort.id("settings");
    private static final CodecJsonLoader<CustomWaypointSettings> SETTINGS =
            new CodecJsonLoader<>("custom_waypoint", CustomWaypointSettings.CODEC);
    private static final SavedData.Factory<CustomWaypoints> FACTORY =
            new SavedData.Factory<>(CustomWaypoints::new, CustomWaypoints::load, null);

    /** One player's own waypoints and the next id to give out. */
    record Owned(int nextId, List<CustomWaypoint> waypoints) {
        static final Owned EMPTY = new Owned(1, List.of());
        static final Codec<Owned> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("next_id", 1).forGetter(Owned::nextId),
                CustomWaypoint.CODEC.listOf().optionalFieldOf("waypoints", List.of()).forGetter(Owned::waypoints))
                .apply(i, Owned::new));

        Owned {
            waypoints = List.copyOf(waypoints);
        }
    }

    /** Which waypoints shared with a player they have unlocked and hidden; keys are {@code owner/id}. */
    record Viewer(Set<String> unlocked, Set<String> hidden) {
        static final Viewer EMPTY = new Viewer(Set.of(), Set.of());
        static final Codec<Viewer> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("unlocked", List.of())
                        .forGetter(v -> List.copyOf(new TreeSet<>(v.unlocked()))),
                Codec.STRING.listOf().optionalFieldOf("hidden", List.of())
                        .forGetter(v -> List.copyOf(new TreeSet<>(v.hidden()))))
                .apply(i, (u, h) -> new Viewer(Set.copyOf(u), Set.copyOf(h))));
    }

    /** A waypoint someone shared with the viewer, and whether the viewer has unlocked or hidden it. */
    public record Seen(UUID owner, CustomWaypoint waypoint, boolean unlocked, boolean hidden) {}

    /** The outcome of a player's request: done, or why not (shown to them). */
    public record Result(boolean ok, Component message) {
        static Result done(Component message) {
            return new Result(true, message);
        }

        static Result no(Component why) {
            return new Result(false, why);
        }

        static Result no(String key, String fallback, Object... args) {
            return new Result(false, Component.translatableWithFallback(key, fallback, args));
        }
    }

    private final Map<UUID, Owned> owned = new LinkedHashMap<>();
    private final Map<UUID, Viewer> viewers = new LinkedHashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(SETTINGS));
        NeoForge.EVENT_BUS.addListener(CustomWaypoints::onPlayerTick);
    }

    public static CustomWaypoints get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    public static CustomWaypointSettings settings() {
        return SETTINGS.entries().getOrDefault(SETTINGS_ID, CustomWaypointSettings.DEFAULT);
    }

    public static List<String> loadProblems() {
        return SETTINGS.lastErrors();
    }

    // ------------------------------------------------------------------ ids

    static String key(UUID owner, int id) {
        return owner + "/" + id;
    }

    public static ResourceLocation markId(UUID owner, int id) {
        return ResourceLocation.fromNamespaceAndPath(MARK_NAMESPACE, key(owner, id));
    }

    /** Whether a map id is a custom waypoint's. */
    public static boolean isCustom(ResourceLocation markId) {
        return markId.getNamespace().equals(MARK_NAMESPACE);
    }

    /** The owner and id in a custom waypoint's map id, if it is one. */
    public static Optional<Map.Entry<UUID, Integer>> parse(ResourceLocation markId) {
        if (!isCustom(markId)) {
            return Optional.empty();
        }
        String[] parts = markId.getPath().split("/");
        if (parts.length != 2) {
            return Optional.empty();
        }
        try {
            return Optional.of(Map.entry(UUID.fromString(parts[0]), Integer.parseInt(parts[1])));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------ reading

    public List<CustomWaypoint> own(UUID owner) {
        return owned.getOrDefault(owner, Owned.EMPTY).waypoints();
    }

    public Optional<CustomWaypoint> find(UUID owner, int id) {
        return own(owner).stream().filter(w -> w.id() == id).findFirst();
    }

    /** The fellowships a waypoint is shared with that still exist and still have its owner in them. */
    public static List<UUID> liveShares(MinecraftServer server, UUID owner, CustomWaypoint wp) {
        Social social = Social.get(server);
        return wp.sharedWith().stream()
                .filter(fs -> social.group(fs).map(g -> g.has(owner)).orElse(false))
                .toList();
    }

    /** Whether the viewer is in a fellowship the waypoint is shared with (never true for its owner). */
    public static boolean sharedWith(MinecraftServer server, UUID owner, CustomWaypoint wp, UUID viewer) {
        if (owner.equals(viewer)) {
            return false;
        }
        Social social = Social.get(server);
        return liveShares(server, owner, wp).stream()
                .anyMatch(fs -> social.group(fs).map(g -> g.has(viewer)).orElse(false));
    }

    /** Every waypoint other players have shared with the viewer. */
    public List<Seen> seenBy(MinecraftServer server, UUID viewer) {
        Viewer v = viewers.getOrDefault(viewer, Viewer.EMPTY);
        List<Seen> out = new ArrayList<>();
        for (Map.Entry<UUID, Owned> e : owned.entrySet()) {
            for (CustomWaypoint wp : e.getValue().waypoints()) {
                if (sharedWith(server, e.getKey(), wp, viewer)) {
                    String k = key(e.getKey(), wp.id());
                    out.add(new Seen(e.getKey(), wp, v.unlocked().contains(k), v.hidden().contains(k)));
                }
            }
        }
        return out;
    }

    /** How many waypoints the player may have (LOTR: 5, and one more per 5 achievements). */
    public static int max(ServerPlayer player) {
        CustomWaypointSettings s = settings();
        int extra = s.achievementsPerExtra() > 0 ? Achievements.count(player) / s.achievementsPerExtra() : 0;
        return Math.max(0, s.base() + extra);
    }

    public static Component displayName(String name, boolean shared) {
        return shared
                ? Component.translatableWithFallback("lotr.waypoint.shared", "%s (Shared Custom)", name)
                : Component.translatableWithFallback("lotr.waypoint.custom", "%s (Custom)", name);
    }

    // ------------------------------------------------------------------ making and changing

    /** Why the player can't make a waypoint where they stand, or empty if they can. */
    public Optional<Component> createProblem(ServerPlayer player) {
        CustomWaypointSettings s = settings();
        boolean op = player.hasPermissions(2);
        if (!s.enabled() && !op) {
            return Optional.of(Component.translatableWithFallback("waypoint.lotr_port.custom.disabled",
                    "Custom waypoints are turned off on this server"));
        }
        if (s.middleEarthOnly() && !LotrDimensions.isMiddleEarth(player.serverLevel())) {
            return Optional.of(Component.translatableWithFallback("waypoint.lotr_port.custom.not_middle_earth",
                    "Custom waypoints can only be made in Middle-earth"));
        }
        if (player.getBlockY() < s.minY()) {
            return Optional.of(Component.translatableWithFallback("waypoint.lotr_port.custom.too_low",
                    "Custom waypoints can't be made below y %s", s.minY()));
        }
        int max = max(player);
        if (own(player.getUUID()).size() >= max) {
            return Optional.of(Component.translatableWithFallback("lotr.gui.map.customWaypoint.allUsed.1",
                    "You have used all of %s custom waypoints", max));
        }
        if (!Protection.allowed(player, player.level(), player.blockPosition(), Perm.BUILD)) {
            return Optional.of(Component.translatableWithFallback("lotr.gui.map.customWaypoint.protected.2",
                    "You cannot create a custom waypoint here"));
        }
        return Optional.empty();
    }

    /** The name trimmed, or empty if it is blank; cut to the longest allowed. */
    static Optional<String> cleanName(String name) {
        String t = name == null ? "" : name.strip();
        if (t.isEmpty()) {
            return Optional.empty();
        }
        int max = Math.max(1, settings().maxNameLength());
        return Optional.of(t.length() > max ? t.substring(0, max).strip() : t);
    }

    /** Makes a waypoint where the player stands. */
    public Result create(ServerPlayer player, String name) {
        Optional<Component> problem = createProblem(player);
        if (problem.isPresent()) {
            return Result.no(problem.get());
        }
        Optional<String> clean = cleanName(name);
        if (clean.isEmpty()) {
            return Result.no("waypoint.lotr_port.custom.no_name", "Give the waypoint a name");
        }
        UUID me = player.getUUID();
        Owned o = owned.getOrDefault(me, Owned.EMPTY);
        CustomWaypoint wp = new CustomWaypoint(o.nextId(), clean.get(), player.level().dimension(),
                player.blockPosition(), List.of());
        List<CustomWaypoint> list = new ArrayList<>(o.waypoints());
        list.add(wp);
        owned.put(me, new Owned(o.nextId() + 1, list));
        setDirty();
        log(player, "create", wp);
        return Result.done(Component.translatableWithFallback("waypoint.lotr_port.custom.created",
                "Made the waypoint %s", wp.name()));
    }

    public Result delete(ServerPlayer player, int id) {
        UUID me = player.getUUID();
        Optional<CustomWaypoint> wp = find(me, id);
        if (wp.isEmpty()) {
            return noSuch();
        }
        Owned o = owned.get(me);
        owned.put(me, new Owned(o.nextId(), o.waypoints().stream().filter(w -> w.id() != id).toList()));
        String k = key(me, id);
        viewers.replaceAll((p, v) -> new Viewer(without(v.unlocked(), k), without(v.hidden(), k)));
        setDirty();
        log(player, "delete", wp.get());
        return Result.done(Component.translatableWithFallback("waypoint.lotr_port.custom.deleted",
                "Deleted the waypoint %s", wp.get().name()));
    }

    public Result rename(ServerPlayer player, int id, String name) {
        Optional<CustomWaypoint> wp = find(player.getUUID(), id);
        if (wp.isEmpty()) {
            return noSuch();
        }
        Optional<String> clean = cleanName(name);
        if (clean.isEmpty()) {
            return Result.no("waypoint.lotr_port.custom.no_name", "Give the waypoint a name");
        }
        replace(player.getUUID(), wp.get().renamed(clean.get()));
        log(player, "rename", wp.get().renamed(clean.get()));
        return Result.done(Component.translatableWithFallback("waypoint.lotr_port.custom.renamed",
                "Renamed the waypoint to %s", clean.get()));
    }

    /** Shares the waypoint with a fellowship the owner is in, or stops sharing it. */
    public Result share(ServerPlayer player, int id, UUID fellowship, boolean add) {
        UUID me = player.getUUID();
        Optional<CustomWaypoint> wp = find(me, id);
        if (wp.isEmpty()) {
            return noSuch();
        }
        Optional<Social.Group> group = Social.get(player.server).group(fellowship);
        if (add && (group.isEmpty() || !group.get().has(me))) {
            return Result.no("waypoint.lotr_port.custom.not_member", "You aren't in that fellowship");
        }
        // drop fellowships the owner has since left, so the list stays honest
        CustomWaypoint live = wp.get().withSharedOnly(liveShares(player.server, me, wp.get()));
        if (add == live.sharedWith().contains(fellowship)) {
            return add ? Result.no("lotr.gui.map.customWaypoint.shareNew.already", "Already shared!")
                    : Result.no("waypoint.lotr_port.custom.not_shared", "It isn't shared with that fellowship");
        }
        CustomWaypoint next = live.withShared(fellowship, add);
        replace(me, next);
        log(player, add ? "share" : "unshare", next);
        String fsName = group.map(Social.Group::name).orElse("?");
        return Result.done(add
                ? Component.translatableWithFallback("waypoint.lotr_port.custom.shared",
                        "Shared %s with %s", next.name(), fsName)
                : Component.translatableWithFallback("waypoint.lotr_port.custom.unshared",
                        "Stopped sharing %s with %s", next.name(), fsName));
    }

    /** Hides or shows a waypoint shared with the player (LOTR's hide shared waypoint). */
    public Result hide(ServerPlayer player, UUID owner, int id, boolean hide) {
        Optional<CustomWaypoint> wp = find(owner, id);
        if (wp.isEmpty() || !sharedWith(player.server, owner, wp.get(), player.getUUID())) {
            return noSuch();
        }
        Viewer v = viewers.getOrDefault(player.getUUID(), Viewer.EMPTY);
        String k = key(owner, id);
        viewers.put(player.getUUID(), new Viewer(v.unlocked(), hide ? with(v.hidden(), k) : without(v.hidden(), k)));
        setDirty();
        return Result.done(Component.empty());
    }

    /** Opens a shared waypoint for the viewer; true if it was new. */
    boolean unlock(UUID viewer, UUID owner, int id) {
        Viewer v = viewers.getOrDefault(viewer, Viewer.EMPTY);
        String k = key(owner, id);
        if (v.unlocked().contains(k)) {
            return false;
        }
        viewers.put(viewer, new Viewer(with(v.unlocked(), k), v.hidden()));
        setDirty();
        return true;
    }

    private void replace(UUID owner, CustomWaypoint wp) {
        Owned o = owned.get(owner);
        owned.put(owner, new Owned(o.nextId(),
                o.waypoints().stream().map(w -> w.id() == wp.id() ? wp : w).toList()));
        setDirty();
    }

    private static Set<String> with(Set<String> s, String k) {
        Set<String> n = new HashSet<>(s);
        n.add(k);
        return Set.copyOf(n);
    }

    private static Set<String> without(Set<String> s, String k) {
        Set<String> n = new HashSet<>(s);
        n.remove(k);
        return Set.copyOf(n);
    }

    private static Result noSuch() {
        return Result.no("waypoint.lotr_port.custom.unknown", "There is no such waypoint");
    }

    /** LOTR's custom waypoint log, kept in the world history instead of a log file. */
    private static void log(ServerPlayer player, String action, CustomWaypoint wp) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("player", player.getUUID());
        tag.putString("action", action);
        tag.putInt("id", wp.id());
        tag.putString("name", wp.name());
        HistoryLog.get(player.server).append(new HistoryEntry(player.server.overworld().getGameTime(),
                HISTORY_TYPE, wp.dimension(), Optional.of(wp.pos()), tag));
    }

    // ------------------------------------------------------------------ travel

    /** Why the player can't travel to the waypoint (own or shared), or empty if they can. */
    public Optional<Component> problem(ServerPlayer player, UUID owner, int id) {
        Optional<CustomWaypoint> wp = find(owner, id);
        boolean mine = owner.equals(player.getUUID());
        if (wp.isEmpty() || !mine && !sharedWith(player.server, owner, wp.get(), player.getUUID())) {
            return Optional.of(Component.translatableWithFallback("waypoint.lotr_port.custom.unknown",
                    "There is no such waypoint"));
        }
        if (!mine && !viewers.getOrDefault(player.getUUID(), Viewer.EMPTY).unlocked().contains(key(owner, id))) {
            return Optional.of(Component.translatableWithFallback("waypoint.lotr_port.custom.locked",
                    "Visit the area near this waypoint to unlock it"));
        }
        if (!player.level().dimension().equals(wp.get().dimension())) {
            return Optional.of(Component.translatableWithFallback("waypoint.lotr_port.custom.elsewhere",
                    "This waypoint is in another world"));
        }
        return FastTravel.busy(player);
    }

    /** Travels to the waypoint if allowed; tells the player why not otherwise. */
    public boolean travel(ServerPlayer player, UUID owner, int id) {
        Optional<Component> problem = problem(player, owner, id);
        if (problem.isPresent()) {
            player.displayClientMessage(problem.get(), false);
            return false;
        }
        CustomWaypoint wp = find(owner, id).orElseThrow();
        ServerLevel level = player.serverLevel();
        BlockPos p = wp.pos();
        level.getChunk(p.getX() >> 4, p.getZ() >> 4);
        int y = safeY(level, p.getX(), p.getY(), p.getZ());
        CompoundTag tag = new CompoundTag();
        tag.putString("custom_waypoint", key(owner, id));
        FastTravel.arrive(player, new BlockPos(p.getX(), y, p.getZ()),
                displayName(wp.name(), !owner.equals(player.getUUID())), tag);
        return true;
    }

    /**
     * Where to land in the column: the saved height if it is safe (solid below, room for a player, no liquid or
     * fire), else the nearest safe spot below when the floor is gone, else above, else the top block. LOTR's
     * {@code getYCoord}.
     */
    static int safeY(ServerLevel level, int x, int y, int z) {
        if (safe(level, x, y, z)) {
            return y;
        }
        if (!level.getBlockState(new BlockPos(x, y - 1, z)).blocksMotion()) {
            for (int j = y - 1; j > level.getMinBuildHeight(); j--) {
                if (safe(level, x, j, z)) {
                    return j;
                }
            }
        }
        for (int j = y + 1; j < level.getMaxBuildHeight() - 1; j++) {
            if (safe(level, x, j, z)) {
                return j;
            }
        }
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    static boolean safe(ServerLevel level, int x, int y, int z) {
        BlockPos at = new BlockPos(x, y, z);
        BlockState below = level.getBlockState(at.below());
        BlockState feet = level.getBlockState(at);
        BlockState head = level.getBlockState(at.above());
        return below.blocksMotion() && open(level, at, feet) && open(level, at.above(), head);
    }

    private static boolean open(ServerLevel level, BlockPos pos, BlockState state) {
        return !state.isCollisionShapeFullBlock(level, pos) && state.getFluidState().isEmpty()
                && !(state.getBlock() instanceof BaseFireBlock);
    }

    // ------------------------------------------------------------------ unlocking shared waypoints

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) {
            get(player.server).unlockNearby(player);
        }
    }

    /** Opens the shared waypoints the player has come near (LOTR: within 1000 blocks, checked each second). */
    public int unlockNearby(ServerPlayer player) {
        double range = settings().unlockRange();
        int opened = 0;
        for (Seen s : seenBy(player.server, player.getUUID())) {
            CustomWaypoint wp = s.waypoint();
            if (s.unlocked() || !player.level().dimension().equals(wp.dimension())) {
                continue;
            }
            if (player.distanceToSqr(wp.pos().getCenter()) <= range * range && unlock(player.getUUID(), s.owner(),
                    wp.id())) {
                opened++;
                player.displayClientMessage(Component.translatableWithFallback("waypoint.lotr_port.custom.unlocked",
                        "You can now fast travel to %s", displayName(wp.name(), true)), false);
            }
        }
        return opened;
    }

    // ------------------------------------------------------------------ saving

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        tag.put("owned", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Owned.CODEC).encodeStart(NbtOps.INSTANCE, owned)
                .getOrThrow());
        tag.put("viewers", Codec.unboundedMap(UUIDUtil.STRING_CODEC, Viewer.CODEC)
                .encodeStart(NbtOps.INSTANCE, viewers).getOrThrow());
        return tag;
    }

    public static CustomWaypoints load(CompoundTag tag, HolderLookup.Provider registries) {
        CustomWaypoints out = new CustomWaypoints();
        if (tag.contains("owned")) {
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Owned.CODEC).parse(NbtOps.INSTANCE, tag.get("owned"))
                    .resultOrPartial(e -> LotrPort.LOG.error("[custom waypoints] {}", e))
                    .ifPresent(out.owned::putAll);
        }
        if (tag.contains("viewers")) {
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Viewer.CODEC).parse(NbtOps.INSTANCE, tag.get("viewers"))
                    .resultOrPartial(e -> LotrPort.LOG.error("[custom waypoints] {}", e))
                    .ifPresent(out.viewers::putAll);
        }
        return out;
    }
}
