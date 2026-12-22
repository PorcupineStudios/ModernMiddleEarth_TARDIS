package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * What players have done to each Great Library: volumes brought back, lights switched on (when, not which lamps),
 * how it ended. A library nobody touched isn't in here.
 */
public final class LibraryMemory extends SavedData {
    private static final int DATA_VERSION = 1;
    private static final String FILE = "tardis_rb_great_library";

    /** How far a library's story has gone. */
    public enum Phase implements StringRepresentable {
        /** The vault is shut. */
        SEALED,
        /** The volumes are back, the vault open and the core awake. */
        AWAKE,
        /** Its lights are coming on for good, and the hive knows. */
        PURGING,
        /** Lit, for good. */
        LIT,
        /** Left to the shadows, for good. */
        THEIRS;

        static final Codec<Phase> CODEC = StringRepresentable.fromEnum(Phase::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** One library's record. */
    public static final class Entry {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Phase.CODEC.optionalFieldOf("phase", Phase.SEALED).forGetter(e -> e.phase),
                Codec.LONG.optionalFieldOf("since", 0L).forGetter(e -> e.since),
                Codec.LONG.optionalFieldOf("seen", 0L).forGetter(e -> e.seen),
                Codec.INT.optionalFieldOf("saves", 0).forGetter(e -> e.saves),
                Codec.INT.listOf().optionalFieldOf("returned", List.of()).forGetter(e -> List.copyOf(e.returned)),
                Codec.unboundedMap(Codec.STRING.xmap(Integer::parseInt, String::valueOf), Codec.LONG)
                        .optionalFieldOf("lights", Map.of()).forGetter(e -> e.lights)).apply(i, Entry::new));

        Phase phase;
        /** When this phase began. */
        long since;
        /** When a living reader was last inside, while purging. */
        long seen;
        int saves;
        final TreeSet<Integer> returned;
        /** Floor to when its lights were last switched on. */
        final Map<Integer, Long> lights;

        private Entry(Phase phase, long since, long seen, int saves, List<Integer> returned, Map<Integer, Long> lights) {
            this.phase = phase;
            this.since = since;
            this.seen = seen;
            this.saves = saves;
            this.returned = new TreeSet<>(returned);
            this.lights = new HashMap<>(lights);
        }

        static Entry untouched() {
            return new Entry(Phase.SEALED, 0, 0, 0, List.of(), Map.of());
        }

        public Phase phase() {
            return phase;
        }

        public int saves() {
            return saves;
        }

        void enter(Phase next, long now) {
            phase = next;
            since = now;
            seen = now;
        }
    }

    private static final Codec<Map<Long, Entry>> ALL = Codec.unboundedMap(
            Codec.STRING.xmap(Long::parseLong, String::valueOf), Entry.CODEC);

    private final Map<Long, Entry> libraries = new HashMap<>();

    public static LibraryMemory get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(LibraryMemory::new, LibraryMemory::load), FILE);
    }

    private static LibraryMemory load(CompoundTag tag, HolderLookup.Provider registries) {
        LibraryMemory m = new LibraryMemory();
        ALL.parse(NbtOps.INSTANCE, tag.get("libraries")).resultOrPartial(
                e -> TardisRB.LOG.error("[great library] {}", e)).ifPresent(m.libraries::putAll);
        return m;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        ALL.encodeStart(NbtOps.INSTANCE, libraries).ifSuccess(t -> tag.put("libraries", t));
        return tag;
    }

    /** To look at: an untouched library's record isn't kept. */
    public Entry of(Library library) {
        return libraries.getOrDefault(library.id(), Entry.untouched());
    }

    /** To change: kept from now on. */
    Entry change(Library library) {
        setDirty();
        return libraries.computeIfAbsent(library.id(), id -> Entry.untouched());
    }

    void forget(Library library) {
        libraries.remove(library.id());
        setDirty();
    }
}
