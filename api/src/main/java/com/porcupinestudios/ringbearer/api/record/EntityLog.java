package com.porcupinestudios.ringbearer.api.record;

import com.porcupinestudios.ringbearer.api.ApiConfig;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.history.HistoryRewindEvent;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The entity recorder (saved data {@code ringbearer_entities}, {@code dataVersion} 1): where every living entity was
 * (players, mobs, animals, NPCs), so a past world can show the creatures of its moment. Kept like the block recorder:
 * per region (32 x 32 chunks), in packed arrays, sealed into compressed files ({@code data/ringbearer_entities/}).
 *
 * <p>An entity is recorded when it joins a level ({@link #SEEN}, with a full copy at most every {@code
 * recorder.entitySnapshotTicks}), when it has moved {@code recorder.entityMinMove} blocks since (checked every {@code
 * recorder.entitySampleTicks}; {@link #TRACK}), every {@code recorder.entityKeepAlive} ticks when it stands still, when
 * its chunk unloads ({@link #REST}: it stays there), when it crosses into another region ({@link #LEFT} in the old
 * one) and when it dies, despawns or changes dimension ({@link #GONE}). Living entities are recorded, plus the entity
 * types in {@code #ringbearer_api:recorded} and whatever mods add with {@code RegisterProvidersEvent.recordedEntity};
 * {@code #ringbearer_api:unrecorded} leaves types out.
 */
public final class EntityLog extends SavedData {
    public static final String FILE = "ringbearer_entities";
    public static final int DATA_VERSION = 1;

    public static final byte TRACK = 0;
    public static final byte SEEN = 1;
    public static final byte GONE = 2;
    public static final byte REST = 3;
    public static final byte LEFT = 4;

    public static final TagKey<EntityType<?>> RECORDED = TagKey.create(Registries.ENTITY_TYPE,
            RingBearerApi.id("recorded"));
    public static final TagKey<EntityType<?>> UNRECORDED = TagKey.create(Registries.ENTITY_TYPE,
            RingBearerApi.id("unrecorded"));
    /** Persistent data key a copy of a recorded entity (a past world's) carries: the original's uuid. */
    public static final String ORIGINAL = "ringbearer_api:original";

    private static final SavedData.Factory<EntityLog> FACTORY = new SavedData.Factory<>(EntityLog::new,
            EntityLog::load, null);

    /** An entity at a moment, from the log. */
    public record Seen(UUID uuid, ResourceLocation type, double x, double y, double z, float yaw, long tick,
            byte kind, @Nullable CompoundTag snapshot) {
        public boolean player() {
            return type.equals(BuiltInRegistries.ENTITY_TYPE.getKey(EntityType.PLAYER));
        }
    }

    record Segment(ResourceKey<Level> dimension, long region, int id, long min, long max, int count) {}

    private static final class Region {
        final LongArrayList ticks = new LongArrayList();
        final IntArrayList ids = new IntArrayList();
        final ByteArrayList kinds = new ByteArrayList();
        final FloatArrayList xs = new FloatArrayList();
        final FloatArrayList ys = new FloatArrayList();
        final FloatArrayList zs = new FloatArrayList();
        final FloatArrayList yaws = new FloatArrayList();
        final Int2ObjectOpenHashMap<CompoundTag> snaps = new Int2ObjectOpenHashMap<>();

        int size() {
            return ticks.size();
        }
    }

    private record Last(ResourceKey<Level> dim, long region, double x, double y, double z, long tick, long snap) {}

    private static EntityLog active;

    private final Object2IntOpenHashMap<UUID> entityIds = new Object2IntOpenHashMap<>();
    private final List<UUID> uuids = new ArrayList<>();
    private final List<String> types = new ArrayList<>();
    private final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Region>> hot = new HashMap<>();
    private final List<Segment> segments = new ArrayList<>();
    private final Map<Segment, List<Seen>> cache = new LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Segment, List<Seen>> eldest) {
            return size() > ApiConfig.RECORDER_CACHED_SEGMENTS.get();
        }
    };
    private final Map<UUID, Last> last = new HashMap<>();
    /** Died, body not yet taken away: no more records. */
    private final java.util.Set<UUID> dead = new java.util.HashSet<>();
    private Path dir;

    public EntityLog() {
        entityIds.defaultReturnValue(-1);
    }

    public static void register(IEventBus gameBus) {
        gameBus.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> active = get(e.getServer()));
        gameBus.addListener((ServerStoppingEvent e) -> {
            get(e.getServer()).sealAll();
            active = null;
        });
        gameBus.addListener((LevelEvent.Save e) -> {
            if (e.getLevel() instanceof ServerLevel l && l.dimension() == Level.OVERWORLD) {
                get(l.getServer()).sealAll();
            }
        });
        gameBus.addListener((ServerTickEvent.Post e) -> {
            EntityLog log = active;
            if (log != null && e.getServer().getTickCount() % ApiConfig.ENTITY_SAMPLE_TICKS.get() == 0) {
                log.sample(e.getServer());
            }
        });
        gameBus.addListener((EntityJoinLevelEvent e) -> {
            EntityLog log = active;
            if (log != null && e.getLevel() instanceof ServerLevel l && recordable(l, e.getEntity())) {
                log.joined(l, e.getEntity());
            }
        });
        gameBus.addListener((EntityLeaveLevelEvent e) -> {
            EntityLog log = active;
            if (log != null && e.getLevel() instanceof ServerLevel l && recordable(l, e.getEntity())) {
                log.left(l, e.getEntity());
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            EntityLog log = active;
            if (log != null && e.getEntity().level() instanceof ServerLevel l && recordable(l, e.getEntity())) {
                log.died(l, e.getEntity()); // now, not when the body is taken away a second later
            }
        });
        gameBus.addListener((HistoryRewindEvent e) -> get(e.server()).truncateAfter(e.toTime()));
    }

    private synchronized void died(ServerLevel level, Entity e) {
        long now = level.getServer().overworld().getGameTime();
        add(level.dimension(), regionKey(e.getX(), e.getZ()), now, e, GONE, null, e.getX(), e.getY(), e.getZ());
        last.remove(e.getUUID());
        dead.add(e.getUUID());
    }

    public static EntityLog get(MinecraftServer server) {
        EntityLog log = server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
        if (log.dir == null) {
            log.dir = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(FILE);
        }
        return log;
    }

    /** Whether an entity in a level is recorded (the level is recorded, the type isn't left out, it isn't a copy). */
    public static boolean recordable(ServerLevel level, Entity e) {
        if (!ApiConfig.RECORD_ENTITIES.get() || !BlockLog.recorded(level) || e.getType().is(UNRECORDED)
                || e.getPersistentData().hasUUID(ORIGINAL)) {
            return false;
        }
        return e instanceof LivingEntity || e.getType().is(RECORDED) || Providers.recordedEntity(e);
    }

    // ---------------------------------------------------------------- writing

    private void sample(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        double minMove = ApiConfig.ENTITY_MIN_MOVE.get();
        int keepAlive = ApiConfig.ENTITY_KEEP_ALIVE.get();
        for (ServerLevel level : server.getAllLevels()) {
            if (!ApiConfig.RECORD_ENTITIES.get() || !BlockLog.recorded(level)) {
                continue;
            }
            for (Entity e : level.getAllEntities()) {
                if (e.isRemoved() || dead.contains(e.getUUID()) || !recordable(level, e)) {
                    continue;
                }
                Last l = last.get(e.getUUID());
                if (l == null || !l.dim().equals(level.dimension())) {
                    joined(level, e);
                    continue;
                }
                long region = regionKey(e.getX(), e.getZ());
                boolean moved = e.distanceToSqr(l.x(), l.y(), l.z()) >= minMove * minMove;
                if (region != l.region()) {
                    add(level.dimension(), l.region(), now, e, LEFT, null, l.x(), l.y(), l.z());
                    joined(level, e);
                } else if (moved || now - l.tick() >= keepAlive) {
                    boolean snap = now - l.snap() >= ApiConfig.ENTITY_SNAPSHOT_TICKS.get();
                    add(level.dimension(), region, now, e, snap ? SEEN : TRACK, snap ? snapshot(e) : null,
                            e.getX(), e.getY(), e.getZ());
                    last.put(e.getUUID(), new Last(level.dimension(), region, e.getX(), e.getY(), e.getZ(), now,
                            snap ? now : l.snap()));
                }
            }
        }
    }

    private synchronized void joined(ServerLevel level, Entity e) {
        long now = level.getServer().overworld().getGameTime();
        Last l = last.get(e.getUUID());
        boolean snap = l == null || now - l.snap() >= ApiConfig.ENTITY_SNAPSHOT_TICKS.get();
        long region = regionKey(e.getX(), e.getZ());
        add(level.dimension(), region, now, e, SEEN, snap ? snapshot(e) : null, e.getX(), e.getY(), e.getZ());
        last.put(e.getUUID(), new Last(level.dimension(), region, e.getX(), e.getY(), e.getZ(), now,
                snap ? now : l.snap()));
    }

    private synchronized void left(ServerLevel level, Entity e) {
        if (dead.remove(e.getUUID())) {
            return;
        }
        long now = level.getServer().overworld().getGameTime();
        Entity.RemovalReason why = e.getRemovalReason();
        boolean rests = !(e instanceof Player) && why != null && !why.shouldDestroy()
                && why != Entity.RemovalReason.CHANGED_DIMENSION;
        add(level.dimension(), regionKey(e.getX(), e.getZ()), now, e, rests ? REST : GONE, null, e.getX(), e.getY(),
                e.getZ());
        last.remove(e.getUUID());
    }

    private synchronized void add(ResourceKey<Level> dim, long regionKey, long tick, Entity e, byte kind,
            @Nullable CompoundTag snap, double x, double y, double z) {
        Region r = hot.computeIfAbsent(dim, k -> new Long2ObjectOpenHashMap<>()).computeIfAbsent(regionKey,
                k -> new Region());
        int id = entityId(e.getUUID(), BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString());
        if (snap != null) {
            r.snaps.put(r.size(), snap);
        }
        r.ticks.add(tick);
        r.ids.add(id);
        r.kinds.add(kind);
        r.xs.add((float) x);
        r.ys.add((float) y);
        r.zs.add((float) z);
        r.yaws.add(e.getYRot());
        if (r.size() >= ApiConfig.ENTITY_SEAL_RECORDS.get()) {
            seal(dim, regionKey, r);
        }
    }

    /** A copy of an entity a past world can spawn (no position or identity; a player's is their name). */
    static CompoundTag snapshot(Entity e) {
        CompoundTag tag = new CompoundTag();
        if (e instanceof Player p) {
            tag.putString("name", p.getGameProfile().getName());
            return tag;
        }
        e.saveWithoutId(tag);
        for (String k : new String[] {"Pos", "Motion", "Rotation", "UUID", "Passengers", "Brain", "Leash",
                "FallDistance", "Fire", "Air", "OnGround", "PortalCooldown"}) {
            tag.remove(k);
        }
        return tag;
    }

    // ---------------------------------------------------------------- reading

    /**
     * The entities of a dimension at a game tick within {@code radius} blocks (horizontally) of a place: each one's
     * last record at or before the tick, within {@code recorder.entityWindow}, unless that record says it was gone,
     * with its newest copy in that window (null if none: spawn a plain one of its type).
     */
    public synchronized List<Seen> at(ResourceKey<Level> dim, double x, double z, double radius, long tick) {
        long from = tick - ApiConfig.ENTITY_WINDOW.get();
        Map<UUID, Seen> latest = new HashMap<>();
        Map<UUID, CompoundTag> snaps = new HashMap<>();
        for (long key : regionsNear(x, z, radius)) {
            for (Seen s : records(dim, key, from, tick)) {
                Seen was = latest.get(s.uuid());
                // the newest record wins; at the same tick an arrival beats a leaving
                if (was == null || s.tick() > was.tick() || (s.tick() == was.tick() && was.kind() == LEFT)) {
                    latest.put(s.uuid(), s);
                }
                if (s.snapshot() != null) {
                    snaps.put(s.uuid(), s.snapshot());
                }
            }
        }
        List<Seen> out = new ArrayList<>();
        for (Seen s : latest.values()) {
            if (s.kind() == GONE || s.kind() == LEFT) {
                continue;
            }
            double dx = s.x() - x;
            double dz = s.z() - z;
            if (dx * dx + dz * dz <= radius * radius) {
                out.add(new Seen(s.uuid(), s.type(), s.x(), s.y(), s.z(), s.yaw(), s.tick(), s.kind(),
                        snaps.get(s.uuid())));
            }
        }
        return out;
    }

    /**
     * Whether an entity is recorded after a tick near a place (the regions round it, up to {@code
     * recorder.entityWindow} later): killing it then changes what is to come.
     */
    public synchronized boolean livesOn(ResourceKey<Level> dim, UUID uuid, double x, double z, long after) {
        long to = after + ApiConfig.ENTITY_WINDOW.get();
        for (long key : regionsNear(x, z, 512)) {
            for (Seen s : records(dim, key, after + 1, to)) {
                if (s.uuid().equals(uuid)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Records kept: in memory now, and sealed. */
    public synchronized int[] counts() {
        int mem = 0;
        for (Long2ObjectOpenHashMap<Region> m : hot.values()) {
            for (Region r : m.values()) {
                mem += r.size();
            }
        }
        int sealed = 0;
        for (Segment s : segments) {
            sealed += s.count();
        }
        return new int[] {mem, sealed, segments.size()};
    }

    private List<Seen> records(ResourceKey<Level> dim, long key, long from, long to) {
        List<Seen> out = new ArrayList<>();
        for (Segment s : segments) {
            if (s.dimension().equals(dim) && s.region() == key && s.max() >= from && s.min() <= to) {
                for (Seen r : read(s)) {
                    if (r.tick() >= from && r.tick() <= to) {
                        out.add(r);
                    }
                }
            }
        }
        Long2ObjectOpenHashMap<Region> m = hot.get(dim);
        Region r = m == null ? null : m.get(key);
        if (r != null) {
            for (int i = 0; i < r.size(); i++) {
                long t = r.ticks.getLong(i);
                if (t >= from && t <= to) {
                    int id = r.ids.getInt(i);
                    out.add(new Seen(uuids.get(id), ResourceLocation.parse(types.get(id)), r.xs.getFloat(i),
                            r.ys.getFloat(i), r.zs.getFloat(i), r.yaws.getFloat(i), t, r.kinds.getByte(i),
                            r.snaps.get(i)));
                }
            }
        }
        return out;
    }

    private static List<Long> regionsNear(double x, double z, double radius) {
        List<Long> out = new ArrayList<>();
        int x0 = (int) Math.floor((x - radius) / 512);
        int x1 = (int) Math.floor((x + radius) / 512);
        int z0 = (int) Math.floor((z - radius) / 512);
        int z1 = (int) Math.floor((z + radius) / 512);
        for (int rx = x0; rx <= x1; rx++) {
            for (int rz = z0; rz <= z1; rz++) {
                out.add(((long) rx << 32) | (rz & 0xFFFFFFFFL));
            }
        }
        return out;
    }

    private static long regionKey(double x, double z) {
        int rx = (int) Math.floor(x / 512);
        int rz = (int) Math.floor(z / 512);
        return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
    }

    private int entityId(UUID uuid, String type) {
        int id = entityIds.getInt(uuid);
        if (id < 0) {
            id = uuids.size();
            uuids.add(uuid);
            types.add(type);
            entityIds.put(uuid, id);
        }
        return id;
    }

    // ---------------------------------------------------------------- sealing

    /** Seals every region's newest records (each world save, and on stop). */
    public synchronized void sealAll() {
        for (Map.Entry<ResourceKey<Level>, Long2ObjectOpenHashMap<Region>> e : hot.entrySet()) {
            for (Long2ObjectOpenHashMap.Entry<Region> r : e.getValue().long2ObjectEntrySet()) {
                seal(e.getKey(), r.getLongKey(), r.getValue());
            }
            e.getValue().clear();
        }
        // the palette only serves records in memory: start afresh (segments carry their own)
        entityIds.clear();
        uuids.clear();
        types.clear();
    }

    private void seal(ResourceKey<Level> dim, long key, Region r) {
        int n = r.size();
        if (dir == null || n == 0) {
            return;
        }
        Map<Integer, Integer> palette = new LinkedHashMap<>();
        long[] t = new long[n];
        int[] who = new int[n];
        byte[] kind = new byte[n];
        int[] x = new int[n];
        int[] y = new int[n];
        int[] z = new int[n];
        int[] yaw = new int[n];
        ListTag snaps = new ListTag();
        for (int i = 0; i < n; i++) {
            t[i] = r.ticks.getLong(i);
            who[i] = palette.computeIfAbsent(r.ids.getInt(i), k -> palette.size());
            kind[i] = r.kinds.getByte(i);
            x[i] = Float.floatToIntBits(r.xs.getFloat(i));
            y[i] = Float.floatToIntBits(r.ys.getFloat(i));
            z[i] = Float.floatToIntBits(r.zs.getFloat(i));
            yaw[i] = Float.floatToIntBits(r.yaws.getFloat(i));
            CompoundTag s = r.snaps.get(i);
            if (s != null) {
                CompoundTag e = new CompoundTag();
                e.putInt("i", i);
                e.put("data", s);
                snaps.add(e);
            }
        }
        long[] most = new long[palette.size()];
        long[] least = new long[palette.size()];
        ListTag typeList = new ListTag();
        int k = 0;
        for (int id : palette.keySet()) {
            most[k] = uuids.get(id).getMostSignificantBits();
            least[k] = uuids.get(id).getLeastSignificantBits();
            typeList.add(StringTag.valueOf(types.get(id)));
            k++;
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("dataVersion", DATA_VERSION);
        tag.putLongArray("most", most);
        tag.putLongArray("least", least);
        tag.put("types", typeList);
        tag.putLongArray("ticks", t);
        tag.putIntArray("who", who);
        tag.putByteArray("kind", kind);
        tag.putIntArray("x", x);
        tag.putIntArray("y", y);
        tag.putIntArray("z", z);
        tag.putIntArray("yaw", yaw);
        tag.put("snaps", snaps);
        long min = Long.MAX_VALUE;
        long max = Long.MIN_VALUE;
        for (long v : t) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        int id = 0;
        for (Segment s : segments) {
            if (s.dimension().equals(dim) && s.region() == key) {
                id = Math.max(id, s.id() + 1);
            }
        }
        Segment s = new Segment(dim, key, id, min, max, n);
        try {
            Path file = file(s);
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            NbtIo.writeCompressed(tag, tmp);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            segments.add(s);
            setDirty();
            r.ticks.clear();
            r.ids.clear();
            r.kinds.clear();
            r.xs.clear();
            r.ys.clear();
            r.zs.clear();
            r.yaws.clear();
            r.snaps.clear();
        } catch (IOException ex) {
            RingBearerApi.LOG.error("Could not seal entity history of {} region {}", dim.location(), key, ex);
        }
    }

    private List<Seen> read(Segment s) {
        List<Seen> d = cache.get(s);
        if (d != null || dir == null) {
            return d == null ? List.of() : d;
        }
        try {
            CompoundTag tag = NbtIo.readCompressed(file(s), NbtAccounter.unlimitedHeap());
            long[] most = tag.getLongArray("most");
            long[] least = tag.getLongArray("least");
            ListTag typeList = tag.getList("types", Tag.TAG_STRING);
            long[] t = tag.getLongArray("ticks");
            int[] who = tag.getIntArray("who");
            byte[] kind = tag.getByteArray("kind");
            int[] x = tag.getIntArray("x");
            int[] y = tag.getIntArray("y");
            int[] z = tag.getIntArray("z");
            int[] yaw = tag.getIntArray("yaw");
            Map<Integer, CompoundTag> snaps = new HashMap<>();
            for (Tag e : tag.getList("snaps", Tag.TAG_COMPOUND)) {
                snaps.put(((CompoundTag) e).getInt("i"), ((CompoundTag) e).getCompound("data"));
            }
            List<Seen> out = new ArrayList<>(t.length);
            for (int i = 0; i < t.length; i++) {
                int w = who[i];
                out.add(new Seen(new UUID(most[w], least[w]), ResourceLocation.parse(typeList.getString(w)),
                        Float.intBitsToFloat(x[i]), Float.intBitsToFloat(y[i]), Float.intBitsToFloat(z[i]),
                        Float.intBitsToFloat(yaw[i]), t[i], kind[i], snaps.get(i)));
            }
            cache.put(s, out);
            return out;
        } catch (IOException | RuntimeException ex) {
            RingBearerApi.LOG.error("Could not read entity history segment {}", file(s), ex);
            return List.of();
        }
    }

    private Path file(Segment s) {
        ResourceLocation dim = s.dimension().location();
        return dir.resolve(dim.getNamespace()).resolve(dim.getPath().replace('/', '_'))
                .resolve("r." + (int) (s.region() >> 32) + "." + (int) s.region() + "." + s.id() + ".dat");
    }

    /** Forgets every record after {@code time} (the world was rewound). */
    public synchronized void truncateAfter(long time) {
        sealAll();
        List<Segment> keep = new ArrayList<>();
        for (Segment s : List.copyOf(segments)) {
            if (s.max() <= time) {
                keep.add(s);
                continue;
            }
            List<Seen> kept = s.min() <= time ? read(s).stream().filter(r -> r.tick() <= time).toList() : List.of();
            cache.remove(s);
            try {
                Files.deleteIfExists(file(s));
            } catch (IOException ex) {
                RingBearerApi.LOG.error("Could not delete entity history segment {}", file(s), ex);
            }
            if (!kept.isEmpty()) {
                Region r = new Region();
                for (Seen e : kept) {
                    if (e.snapshot() != null) {
                        r.snaps.put(r.size(), e.snapshot());
                    }
                    r.ticks.add(e.tick());
                    r.ids.add(entityId(e.uuid(), e.type().toString()));
                    r.kinds.add(e.kind());
                    r.xs.add((float) e.x());
                    r.ys.add((float) e.y());
                    r.zs.add((float) e.z());
                    r.yaws.add(e.yaw());
                }
                segments.remove(s);
                int before = segments.size();
                seal(s.dimension(), s.region(), r);
                if (segments.size() > before) {
                    keep.add(segments.get(segments.size() - 1));
                }
            }
        }
        segments.clear();
        segments.addAll(keep);
        entityIds.clear();
        uuids.clear();
        types.clear();
        last.clear();
        setDirty();
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        ListTag list = new ListTag();
        for (Segment s : segments) {
            CompoundTag e = new CompoundTag();
            e.putString("dim", s.dimension().location().toString());
            e.putLong("region", s.region());
            e.putInt("id", s.id());
            e.putLong("min", s.min());
            e.putLong("max", s.max());
            e.putInt("count", s.count());
            list.add(e);
        }
        tag.put("segments", list);
        return tag;
    }

    public static EntityLog load(CompoundTag tag, HolderLookup.Provider registries) {
        EntityLog log = new EntityLog();
        for (Tag t : tag.getList("segments", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            ResourceLocation dim = ResourceLocation.tryParse(e.getString("dim"));
            if (dim != null) {
                log.segments.add(new Segment(ResourceKey.create(Registries.DIMENSION, dim), e.getLong("region"),
                        e.getInt("id"), e.getLong("min"), e.getLong("max"), e.getInt("count")));
            }
        }
        return log;
    }

    /** The log the running server uses, if any. */
    public static Optional<EntityLog> running() {
        return Optional.ofNullable(active);
    }
}
