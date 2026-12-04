package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.porcupinestudios.ringrealms.RingRealms;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Every colony in the world (SavedData {@code ringrealms_colonies}, kept in the overworld's data folder whatever
 * dimension a colony is in). Saved with a Codec and a {@code dataVersion}; {@link #migrate} upgrades older formats.
 */
public final class Colonies extends SavedData {
    public static final String FILE = "ringrealms_colonies";
    public static final int DATA_VERSION = 1;

    private static final Codec<List<Colony>> LIST = Colony.CODEC.listOf();
    private static final SavedData.Factory<Colonies> FACTORY = new SavedData.Factory<>(Colonies::new, Colonies::load,
            null);

    private final Map<UUID, Colony> colonies = new LinkedHashMap<>();

    public static Colonies get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    public Collection<Colony> all() {
        return colonies.values();
    }

    public Optional<Colony> get(UUID id) {
        return Optional.ofNullable(colonies.get(id));
    }

    public void add(Colony colony) {
        colonies.put(colony.id(), colony);
        setDirty();
    }

    public void remove(UUID id) {
        colonies.remove(id);
        setDirty();
    }

    public List<Colony> ownedBy(UUID player) {
        List<Colony> out = new ArrayList<>();
        for (Colony c : colonies.values()) {
            if (c.charter.owner().equals(player)) {
                out.add(c);
            }
        }
        return out;
    }

    /** The colony whose Hall is nearest {@code pos} in that dimension, within {@code radius}. */
    public Optional<Colony> near(ResourceKey<Level> dimension, BlockPos pos, int radius) {
        Colony best = null;
        double bestD = (double) radius * radius;
        for (Colony c : colonies.values()) {
            if (!c.charter.dimension().equals(dimension)) {
                continue;
            }
            double d = c.hall().distSqr(pos);
            if (d <= bestD) {
                bestD = d;
                best = c;
            }
        }
        return Optional.ofNullable(best);
    }

    public Optional<Colony> atHall(ResourceKey<Level> dimension, BlockPos hall) {
        return colonies.values().stream()
                .filter(c -> c.charter.dimension().equals(dimension) && c.hall().equals(hall)).findFirst();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        LIST.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), new ArrayList<>(colonies.values()))
                .resultOrPartial(e -> RingRealms.LOG.error("Colonies not saved: {}", e))
                .ifPresent(t -> tag.put("colonies", t));
        return tag;
    }

    public static Colonies load(CompoundTag tag, HolderLookup.Provider registries) {
        Colonies out = new Colonies();
        Tag list = migrate(tag.getInt("dataVersion"), tag.get("colonies"));
        if (list != null) {
            LIST.parse(new Dynamic<>(registries.createSerializationContext(NbtOps.INSTANCE), list))
                    .resultOrPartial(e -> RingRealms.LOG.error("Some colonies could not be read: {}", e))
                    .ifPresent(l -> l.forEach(c -> out.colonies.put(c.id(), c)));
        }
        return out;
    }

    /** Upgrades an older save's list. Version 1 is the first format, so nothing changes yet. */
    static Tag migrate(int version, Tag list) {
        return list;
    }

}
