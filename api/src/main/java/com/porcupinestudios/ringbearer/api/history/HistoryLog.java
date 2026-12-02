package com.porcupinestudios.ringbearer.api.history;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.ApiConfig;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

/**
 * The world history log: one journal of what happened and when, kept from the first day of the world. The TARDIS
 * recorder, colonies, AI rulers and time travel all write to it and read from it.
 *
 * <p>Memory stays flat however long the world runs: only the newest entries (fewer than
 * {@code history.segmentEntries}) live in memory and in {@code data/ringbearer_history.dat}; older ones are sealed
 * into numbered, compressed segment files in {@code data/ringbearer_history/}, written once and read back only when a
 * question reaches into their time span. Each segment's index (time span, entry count, the entry types in it) stays
 * in memory, so {@link #between(long, long, Set, Predicate)} opens only segments that can answer. The last few
 * segments read are kept ({@code history.cachedSegments}).
 *
 * <p>Thread-safe (the weather is rebuilt off the server thread). Entries keep the order they were appended in.
 */
public final class HistoryLog extends SavedData {
    public static final String FILE = "ringbearer_history";
    /**
     * Bump when the saved layout changes, and add a migration step in {@link #load}. 1: every entry in this file;
     * 2: the newest entries here, older ones in segment files (a version 1 file is read as all new entries).
     */
    public static final int DATA_VERSION = 2;

    private static final SavedData.Factory<HistoryLog> FACTORY =
            new SavedData.Factory<>(HistoryLog::new, HistoryLog::load, null);
    /** The running world's segment folder (a log read without a server, as tests do, uses it too). */
    private static volatile Path activeDir;

    /** One sealed segment file's index. */
    public record Segment(int id, long minTime, long maxTime, int count, Set<ResourceLocation> types) {
        static final Codec<Segment> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(Segment::id),
                Codec.LONG.fieldOf("min").forGetter(Segment::minTime),
                Codec.LONG.fieldOf("max").forGetter(Segment::maxTime),
                Codec.INT.fieldOf("count").forGetter(Segment::count),
                ResourceLocation.CODEC.listOf().xmap(l -> (Set<ResourceLocation>) Set.copyOf(l), List::copyOf)
                        .fieldOf("types").forGetter(Segment::types))
                .apply(i, Segment::new));

        boolean overlaps(long from, long to) {
            return maxTime >= from && minTime <= to;
        }

        boolean holdsAny(@Nullable Set<ResourceLocation> wanted) {
            return wanted == null || !Collections.disjoint(types, wanted);
        }
    }

    private final List<HistoryEntry> hot = new ArrayList<>();
    private final List<Segment> segments = new ArrayList<>();
    private final Map<Integer, List<HistoryEntry>> cache = new LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, List<HistoryEntry>> eldest) {
            return size() > Math.max(1, ApiConfig.HISTORY_CACHED_SEGMENTS.getAsInt());
        }
    };
    @Nullable
    private Path dir;

    public static HistoryLog get(MinecraftServer server) {
        HistoryLog log = server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
        if (log.dir == null) {
            Path d = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(FILE);
            activeDir = d;
            log.attach(d);
        }
        return log;
    }

    /** Where this log's segment files live (set when it is first asked for through a server). */
    public synchronized void attach(Path folder) {
        this.dir = folder;
    }

    public synchronized void append(HistoryEntry entry) {
        hot.add(entry);
        setDirty();
        if (hot.size() >= Math.max(64, ApiConfig.HISTORY_SEGMENT_ENTRIES.getAsInt())) {
            seal();
        }
    }

    /** Every entry ever appended (sealed ones included). */
    public synchronized int size() {
        int n = hot.size();
        for (Segment s : segments) {
            n += s.count();
        }
        return n;
    }

    /** The newest entry, if any. */
    public synchronized @Nullable HistoryEntry last() {
        if (!hot.isEmpty()) {
            return hot.get(hot.size() - 1);
        }
        if (segments.isEmpty()) {
            return null;
        }
        List<HistoryEntry> s = read(segments.get(segments.size() - 1));
        return s.isEmpty() ? null : s.get(s.size() - 1);
    }

    /**
     * Every entry, in order. Reads every segment: for tests and tools only; ask {@link #between} for a time span.
     */
    public synchronized List<HistoryEntry> entries() {
        List<HistoryEntry> out = new ArrayList<>(size());
        for (Segment s : segments) {
            out.addAll(read(s));
        }
        out.addAll(hot);
        return Collections.unmodifiableList(out);
    }

    /** Entries from {@code fromTime} to {@code toTime}, both included, that match the filter. */
    public List<HistoryEntry> between(long fromTime, long toTime, Predicate<HistoryEntry> filter) {
        return between(fromTime, toTime, null, filter);
    }

    /** Entries of one type from {@code fromTime} to {@code toTime}, both included. */
    public List<HistoryEntry> between(long fromTime, long toTime, ResourceLocation type) {
        return between(fromTime, toTime, Set.of(type), e -> true);
    }

    /**
     * Entries from {@code fromTime} to {@code toTime}, both included, of one of {@code types} (null = any) that match
     * the filter. Naming the types lets segments without them stay on disk: always name them when you can.
     */
    public synchronized List<HistoryEntry> between(long fromTime, long toTime, @Nullable Set<ResourceLocation> types,
            Predicate<HistoryEntry> filter) {
        List<HistoryEntry> out = new ArrayList<>();
        for (Segment s : segments) {
            if (s.overlaps(fromTime, toTime) && s.holdsAny(types)) {
                collect(read(s), fromTime, toTime, types, filter, out);
            }
        }
        collect(hot, fromTime, toTime, types, filter, out);
        return out;
    }

    private static void collect(Collection<HistoryEntry> from, long fromTime, long toTime,
            @Nullable Set<ResourceLocation> types, Predicate<HistoryEntry> filter, List<HistoryEntry> out) {
        for (HistoryEntry e : from) {
            if (e.gameTime() >= fromTime && e.gameTime() <= toTime && (types == null || types.contains(e.type()))
                    && filter.test(e)) {
                out.add(e);
            }
        }
    }

    /**
     * Forgets everything after {@code time} (the world was rewound and its future is to be written anew): newer
     * segments are deleted, the one that straddles it rewritten.
     */
    public synchronized void truncateAfter(long time) {
        hot.removeIf(e -> e.gameTime() > time);
        List<Segment> keep = new ArrayList<>();
        for (Segment s : segments) {
            if (s.maxTime() <= time) {
                keep.add(s);
            } else if (s.minTime() > time) {
                delete(s);
            } else {
                List<HistoryEntry> left = new ArrayList<>(read(s));
                left.removeIf(e -> e.gameTime() > time);
                Segment rewritten = write(s.id(), left);
                if (rewritten != null) {
                    keep.add(rewritten);
                }
            }
        }
        segments.clear();
        segments.addAll(keep);
        setDirty();
    }

    /** The sealed segments' index, oldest first. */
    public synchronized List<Segment> segments() {
        return List.copyOf(segments);
    }

    // ---------------------------------------------------------------- segments on disk

    /** Moves the in-memory entries into a new segment file (if the folder is known and the write works). */
    public synchronized void seal() {
        if (hot.isEmpty() || folder() == null) {
            return;
        }
        int id = segments.isEmpty() ? 0 : segments.get(segments.size() - 1).id() + 1;
        Segment s = write(id, hot);
        if (s != null) {
            segments.add(s);
            cache.put(id, List.copyOf(hot));
            hot.clear();
            setDirty();
        }
    }

    @Nullable
    private Path folder() {
        return dir != null ? dir : activeDir;
    }

    private Path file(int id) {
        return folder().resolve("segment-" + id + ".dat");
    }

    /** Writes entries as segment {@code id} (to a temporary file, then moved over); null if it failed. */
    @Nullable
    private Segment write(int id, List<HistoryEntry> entries) {
        long min = Long.MAX_VALUE;
        long max = Long.MIN_VALUE;
        Set<ResourceLocation> types = new HashSet<>();
        for (HistoryEntry e : entries) {
            min = Math.min(min, e.gameTime());
            max = Math.max(max, e.gameTime());
            types.add(e.type());
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("dataVersion", DATA_VERSION);
        HistoryEntry.CODEC.listOf().encodeStart(NbtOps.INSTANCE, entries)
                .resultOrPartial(err -> RingBearerApi.LOG.error("Could not write history entries: {}", err))
                .ifPresent(list -> tag.put("entries", list));
        try {
            Path target = file(id);
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            NbtIo.writeCompressed(tag, tmp);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            cache.remove(id);
            return new Segment(id, min, max, entries.size(), Set.copyOf(types));
        } catch (IOException e) {
            RingBearerApi.LOG.error("Could not write history segment {}; its entries stay in memory", id, e);
            return null;
        }
    }

    private List<HistoryEntry> read(Segment s) {
        List<HistoryEntry> cached = cache.get(s.id());
        if (cached != null) {
            return cached;
        }
        List<HistoryEntry> out = new ArrayList<>(s.count());
        if (folder() != null) {
            try {
                CompoundTag tag = NbtIo.readCompressed(file(s.id()), NbtAccounter.unlimitedHeap());
                HistoryEntry.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("entries"))
                        .resultOrPartial(err -> RingBearerApi.LOG.error("History segment {}: {}", s.id(), err))
                        .ifPresent(out::addAll);
            } catch (IOException e) {
                RingBearerApi.LOG.error("Could not read history segment {}", s.id(), e);
            }
        }
        List<HistoryEntry> list = List.copyOf(out);
        cache.put(s.id(), list);
        return list;
    }

    private void delete(Segment s) {
        cache.remove(s.id());
        try {
            if (folder() != null) {
                Files.deleteIfExists(file(s.id()));
            }
        } catch (IOException e) {
            RingBearerApi.LOG.error("Could not delete history segment {}", s.id(), e);
        }
    }

    // ---------------------------------------------------------------- this file: the index and the newest entries

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        Segment.CODEC.listOf().encodeStart(NbtOps.INSTANCE, segments).result().ifPresent(l -> tag.put("segments", l));
        HistoryEntry.CODEC.listOf().encodeStart(NbtOps.INSTANCE, hot)
                .resultOrPartial(err -> RingBearerApi.LOG.error("Could not save the history log: {}", err))
                .ifPresent(list -> tag.put("entries", list));
        return tag;
    }

    public static HistoryLog load(CompoundTag tag, HolderLookup.Provider registries) {
        HistoryLog log = new HistoryLog();
        // version 1 had only "entries": they become the newest entries and are sealed as the log grows
        Tag segs = tag.get("segments");
        if (segs != null) {
            Segment.CODEC.listOf().parse(NbtOps.INSTANCE, segs)
                    .resultOrPartial(err -> RingBearerApi.LOG.error("The history index could not be read: {}", err))
                    .ifPresent(log.segments::addAll);
        }
        Tag list = tag.get("entries");
        if (list != null) {
            HistoryEntry.CODEC.listOf().parse(NbtOps.INSTANCE, list)
                    .resultOrPartial(err -> RingBearerApi.LOG.error("Some history entries could not be read: {}", err))
                    .ifPresent(log.hot::addAll);
        }
        return log;
    }
}
