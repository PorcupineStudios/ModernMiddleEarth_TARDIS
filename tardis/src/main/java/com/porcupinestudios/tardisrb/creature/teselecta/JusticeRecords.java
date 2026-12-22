package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The Justice Department's records: each player's standing (above zero wanted, below it commended) and what for. Time
 * is not stored as it passes: the standing fades from when it last changed.
 */
public final class JusticeRecords extends SavedData {
    private static final String NAME = "tardis_rb_justice";
    private static final int VERSION = 1;

    /** One player's file. */
    public static final class Entry {
        private double standing;
        private long since;
        private boolean commissioned;
        private final Map<String, Integer> deeds = new LinkedHashMap<>();

        public Map<String, Integer> deeds() {
            return deeds;
        }

        public boolean commissioned() {
            return commissioned;
        }
    }

    private final Map<UUID, Entry> entries = new HashMap<>();

    public static JusticeRecords get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(JusticeRecords::new, JusticeRecords::load, null), NAME);
    }

    public Entry of(UUID player) {
        return entries.computeIfAbsent(player, id -> new Entry());
    }

    /** What is left of a standing of {@code points} after {@code ticks}: it fades to nothing, never past it. */
    public static double faded(double points, long ticks, double perDay) {
        double gone = Math.max(0, ticks) / 24000.0 * perDay;
        return Math.signum(points) * Math.max(0, Math.abs(points) - gone);
    }

    public double standing(UUID player, long now) {
        Entry e = entries.get(player);
        return e == null ? 0 : faded(e.standing, now - e.since, TeselectaTuning.get().law().forgetPerDay());
    }

    public void add(UUID player, long now, double points, String deed) {
        Entry e = of(player);
        e.standing = standing(player, now) + points;
        e.since = now;
        e.deeds.merge(deed, 1, Integer::sum);
        setDirty();
    }

    /** Sets a standing outright; 0 also closes the file (a sentence served). */
    public void set(UUID player, long now, double points) {
        Entry e = of(player);
        e.standing = points;
        e.since = now;
        if (points == 0) {
            e.deeds.clear();
        }
        setDirty();
    }

    public void commission(UUID player) {
        of(player).commissioned = true;
        setDirty();
    }

    private static JusticeRecords load(CompoundTag tag, HolderLookup.Provider lookup) {
        JusticeRecords r = new JusticeRecords();
        for (Tag t : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag p = (CompoundTag) t;
            Entry e = new Entry();
            e.standing = p.getDouble("standing");
            e.since = p.getLong("since");
            e.commissioned = p.getBoolean("commissioned");
            CompoundTag deeds = p.getCompound("deeds");
            deeds.getAllKeys().forEach(k -> e.deeds.put(k, deeds.getInt(k)));
            r.entries.put(p.getUUID("id"), e);
        }
        return r;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag players = new ListTag();
        entries.forEach((id, e) -> {
            CompoundTag p = new CompoundTag();
            p.putUUID("id", id);
            p.putDouble("standing", e.standing);
            p.putLong("since", e.since);
            p.putBoolean("commissioned", e.commissioned);
            CompoundTag deeds = new CompoundTag();
            e.deeds.forEach(deeds::putInt);
            p.put("deeds", deeds);
            players.add(p);
        });
        tag.putInt("dataVersion", VERSION);
        tag.put("players", players);
        return tag;
    }
}
