package com.porcupinestudios.tardisrb.creature.vashta;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * What the hives remember of players, and nothing else: how angry a hive is (as of when; it fades by formula), whom
 * it lets pass and until when, who pledged to leave its trees alone, and how much of them each player has burned.
 */
public final class HiveMemory extends SavedData {
    private static final int DATA_VERSION = 1;
    private static final String FILE = "tardis_rb_vashta";
    private static final long DAY = 24_000;
    private static final Codec<Long> LONG_KEY = Codec.STRING.xmap(Long::parseLong, String::valueOf);

    /**
     * A pledge to leave a hive's trees alone.
     *
     * @param day the day of the last log felled
     * @param logs logs felled that day
     */
    public record Pledge(long day, int logs) {
        static final Codec<Pledge> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("day").forGetter(Pledge::day), Codec.INT.fieldOf("logs").forGetter(Pledge::logs))
                .apply(i, Pledge::new));
    }

    private static final class Mind {
        static final Codec<Mind> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("anger", 0.0).forGetter(m -> m.anger),
                Codec.LONG.optionalFieldOf("at", 0L).forGetter(m -> m.at),
                Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("passage", Map.of())
                        .forGetter(m -> m.passage),
                Codec.unboundedMap(UUIDUtil.STRING_CODEC, Pledge.CODEC).optionalFieldOf("pledges", Map.of())
                        .forGetter(m -> m.pledges))
                .apply(i, Mind::new));

        double anger;
        long at;
        final Map<UUID, Long> passage;
        final Map<UUID, Pledge> pledges;

        Mind(double anger, long at, Map<UUID, Long> passage, Map<UUID, Pledge> pledges) {
            this.anger = anger;
            this.at = at;
            this.passage = new HashMap<>(passage);
            this.pledges = new HashMap<>(pledges);
        }
    }

    private static final Codec<Map<Long, Mind>> HIVES = Codec.unboundedMap(LONG_KEY, Mind.CODEC);
    private static final Codec<Map<UUID, Float>> BURNED = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.FLOAT);

    private final Map<Long, Mind> hives = new HashMap<>();
    private final Map<UUID, Float> burned = new HashMap<>();
    private long now;

    public static HiveMemory get(MinecraftServer server) {
        HiveMemory m = server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(HiveMemory::new, HiveMemory::load), FILE);
        m.now = server.overworld().getGameTime();
        return m;
    }

    private static HiveMemory load(CompoundTag tag, HolderLookup.Provider registries) {
        HiveMemory m = new HiveMemory();
        HIVES.parse(NbtOps.INSTANCE, tag.get("hives")).resultOrPartial(
                e -> TardisRB.LOG.error("[vashta] hives: {}", e)).ifPresent(m.hives::putAll);
        BURNED.parse(NbtOps.INSTANCE, tag.get("burned")).resultOrPartial(
                e -> TardisRB.LOG.error("[vashta] burned: {}", e)).ifPresent(m.burned::putAll);
        return m;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        // what no longer says anything is forgotten: faded anger, passage that has run out
        hives.values().forEach(h -> h.passage.values().removeIf(until -> until <= now));
        hives.entrySet().removeIf(e -> anger(e.getKey()) <= 0 && e.getValue().passage.isEmpty()
                && e.getValue().pledges.isEmpty());
        tag.putInt("dataVersion", DATA_VERSION);
        HIVES.encodeStart(NbtOps.INSTANCE, hives).ifSuccess(t -> tag.put("hives", t));
        BURNED.encodeStart(NbtOps.INSTANCE, burned).ifSuccess(t -> tag.put("burned", t));
        return tag;
    }

    private Mind mind(long hive) {
        return hives.computeIfAbsent(hive, id -> new Mind(0, now, Map.of(), Map.of()));
    }

    /** How angry a hive is now, 0 to 100. */
    public double anger(long hive) {
        Mind m = hives.get(hive);
        return m == null ? 0 : Math.max(0, m.anger - (now - m.at) * VashtaTuning.get().hive().angerFade() / DAY);
    }

    public void addAnger(long hive, double amount) {
        double next = Math.max(0, Math.min(100, anger(hive) + amount));
        Mind m = mind(hive);
        m.anger = next;
        m.at = now;
        setDirty();
    }

    /** Whether a hive leaves this player alone. Swarms of no hive never do. */
    public boolean spares(long hive, ServerPlayer p) {
        Mind m = hives.get(hive);
        return hive != 0 && m != null
                && (m.pledges.containsKey(p.getUUID()) || m.passage.getOrDefault(p.getUUID(), 0L) > now);
    }

    /** Ticks of safe passage a player has left. */
    public long passage(long hive, UUID player) {
        Mind m = hives.get(hive);
        return m == null ? 0 : Math.max(0, m.passage.getOrDefault(player, 0L) - now);
    }

    public void grant(long hive, UUID player, long ticks) {
        mind(hive).passage.merge(player, now + ticks, Math::max);
        setDirty();
    }

    public boolean pledged(long hive, UUID player) {
        Mind m = hives.get(hive);
        return m != null && m.pledges.containsKey(player);
    }

    /** Whether anyone has a pledge with this hive (it then guards its forest). */
    public boolean pledged(long hive) {
        Mind m = hives.get(hive);
        return m != null && !m.pledges.isEmpty();
    }

    public void pledge(long hive, UUID player) {
        mind(hive).pledges.put(player, new Pledge(now / DAY, 0));
        setDirty();
    }

    /** A player felled a log on a hive's ground. Returns whether that broke their pledge. */
    public boolean felled(long hive, UUID player) {
        addAnger(hive, VashtaTuning.get().hive().angerPerLog());
        Mind m = mind(hive);
        Pledge p = m.pledges.get(player);
        if (p == null) {
            return false;
        }
        long day = now / DAY;
        int logs = p.day == day ? p.logs + 1 : 1;
        if (logs <= VashtaTuning.get().treaty().logs()) {
            m.pledges.put(player, new Pledge(day, logs));
            return false;
        }
        m.pledges.remove(player);
        m.passage.remove(player);
        addAnger(hive, 100);
        return true;
    }

    /** How much of them a player has burned away, ever. */
    public float burned(UUID player) {
        return burned.getOrDefault(player, 0F);
    }

    void burned(ServerPlayer p, float mass) {
        burned.merge(p.getUUID(), mass, Float::sum);
        setDirty();
    }
}
