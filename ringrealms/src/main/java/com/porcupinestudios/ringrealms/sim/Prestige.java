package com.porcupinestudios.ringrealms.sim;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Prestige, the player's own standing (Aaron, 2026-12-02): earned by questlines, kingdom size and sieges, lost with
 * land and defeats, and mostly a requirement (founding a colony, research). Phase 1 only keeps the number; nothing
 * earns it yet but {@code /ringrealms prestige}.
 */
public final class Prestige extends SavedData {
    private static final SavedData.Factory<Prestige> FACTORY = new SavedData.Factory<>(Prestige::new, Prestige::load,
            null);
    private final Map<UUID, Integer> points = new HashMap<>();

    public static Prestige get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "ringrealms_prestige");
    }

    public int of(UUID player) {
        return points.getOrDefault(player, 0);
    }

    public void add(UUID player, int n) {
        points.merge(player, n, Integer::sum);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", 1);
        CompoundTag p = new CompoundTag();
        points.forEach((k, v) -> p.putInt(k.toString(), v));
        tag.put("points", p);
        return tag;
    }

    public static Prestige load(CompoundTag tag, HolderLookup.Provider registries) {
        Prestige out = new Prestige();
        CompoundTag p = tag.getCompound("points");
        for (String k : p.getAllKeys()) {
            try {
                out.points.put(UUID.fromString(k), p.getInt(k));
            } catch (IllegalArgumentException ignored) {
                // a bad key is dropped
            }
        }
        return out;
    }
}
