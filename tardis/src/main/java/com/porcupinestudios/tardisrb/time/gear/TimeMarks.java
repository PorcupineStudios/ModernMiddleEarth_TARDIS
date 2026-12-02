package com.porcupinestudios.tardisrb.time.gear;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Named markers players put on the timeline (the 1.7.10 timeline's red markers): a moment, a name, who set it and
 * where they stood. Everyone sees them; the one who set it, or an op, takes it away.
 */
public final class TimeMarks extends SavedData {
    public static final String FILE = "tardis_rb_time_marks";
    /** Saved format; bump with a migration in {@link #load} when it changes. */
    public static final int DATA_VERSION = 1;

    /** One marker. */
    public record Mark(int id, long tick, String name, UUID owner, String ownerName, ResourceKey<Level> dimension) {
        static final Codec<Mark> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("id").forGetter(Mark::id),
                Codec.LONG.fieldOf("tick").forGetter(Mark::tick),
                Codec.STRING.fieldOf("name").forGetter(Mark::name),
                UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Mark::owner),
                Codec.STRING.optionalFieldOf("owner_name", "").forGetter(Mark::ownerName),
                Level.RESOURCE_KEY_CODEC.optionalFieldOf("dimension", Level.OVERWORLD).forGetter(Mark::dimension))
                .apply(i, Mark::new));
    }

    private static final SavedData.Factory<TimeMarks> FACTORY = new SavedData.Factory<>(TimeMarks::new,
            TimeMarks::load, null);

    private final List<Mark> marks = new ArrayList<>();
    private int nextId = 1;

    public static TimeMarks get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    public List<Mark> all() {
        return List.copyOf(marks);
    }

    /** Adds a marker; false when its owner already has {@code timeline.marks_per_player}. */
    public boolean add(long tick, String name, UUID owner, String ownerName, ResourceKey<Level> dimension) {
        long have = marks.stream().filter(m -> m.owner().equals(owner)).count();
        if (have >= GearTuning.get().timeline().marksPerPlayer()) {
            return false;
        }
        String clean = name.strip();
        if (clean.length() > 48) {
            clean = clean.substring(0, 48);
        }
        marks.add(new Mark(nextId++, tick, clean.isEmpty() ? "Marker" : clean, owner, ownerName, dimension));
        setDirty();
        return true;
    }

    /** Removes a marker if {@code by} set it, or {@code op}. */
    public boolean remove(int id, UUID by, boolean op) {
        boolean gone = marks.removeIf(m -> m.id() == id && (op || m.owner().equals(by)));
        if (gone) {
            setDirty();
        }
        return gone;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        tag.putInt("next", nextId);
        Mark.CODEC.listOf().encodeStart(NbtOps.INSTANCE, marks).result().ifPresent(t -> tag.put("marks", t));
        return tag;
    }

    public static TimeMarks load(CompoundTag tag, HolderLookup.Provider registries) {
        TimeMarks m = new TimeMarks();
        m.nextId = Math.max(1, tag.getInt("next"));
        Mark.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("marks")).result().ifPresent(m.marks::addAll);
        for (Mark k : m.marks) {
            m.nextId = Math.max(m.nextId, k.id() + 1);
        }
        return m;
    }
}
