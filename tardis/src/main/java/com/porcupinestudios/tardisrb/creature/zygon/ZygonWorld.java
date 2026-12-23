package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * What the whole server knows about Zygons: who is sealed in which pod (so a form drops the moment its original is
 * freed, whatever is loaded), and what the Osgood boxes did. The boxes' effects are kept as the moment they happened;
 * a Zygon in an unloaded chunk works out what it missed when it loads.
 */
public final class ZygonWorld extends SavedData {
    private static final int VERSION = 1;
    private static final String NAME = "tardis_rb_zygons";

    private record Pod(UUID who, GlobalPos where) {
        static final Codec<Pod> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("who").forGetter(Pod::who),
                GlobalPos.CODEC.fieldOf("where").forGetter(Pod::where)).apply(i, Pod::new));
    }

    private record Data(int dataVersion, List<Pod> pods, boolean treaty, List<UUID> breakers, boolean permanent,
            long unmasked, long purged) {
        static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("dataVersion", VERSION).forGetter(Data::dataVersion),
                Pod.CODEC.listOf().optionalFieldOf("pods", List.of()).forGetter(Data::pods),
                Codec.BOOL.optionalFieldOf("treaty", false).forGetter(Data::treaty),
                UUIDUtil.CODEC.listOf().optionalFieldOf("treaty_breakers", List.of()).forGetter(Data::breakers),
                Codec.BOOL.optionalFieldOf("forms_permanent", false).forGetter(Data::permanent),
                Codec.LONG.optionalFieldOf("unmasked_at", -1L).forGetter(Data::unmasked),
                Codec.LONG.optionalFieldOf("purged_at", -1L).forGetter(Data::purged)).apply(i, Data::new));
    }

    private final Map<UUID, GlobalPos> pods = new HashMap<>();
    private final Set<UUID> breakers = new HashSet<>();
    private boolean treaty;
    private boolean permanent;
    private long unmasked = -1;
    private long purged = -1;

    public static ZygonWorld get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(ZygonWorld::new, ZygonWorld::load), NAME);
    }

    /** The clock everything here is measured on: ticks the server has run, not the time of day. */
    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    private static ZygonWorld load(CompoundTag tag, HolderLookup.Provider registries) {
        ZygonWorld w = new ZygonWorld();
        Data.CODEC.parse(NbtOps.INSTANCE, tag).resultOrPartial(e -> TardisRB.LOG.error("Zygon data: {}", e))
                .ifPresent(d -> {
                    d.pods.forEach(p -> w.pods.put(p.who, p.where));
                    w.breakers.addAll(d.breakers);
                    w.treaty = d.treaty;
                    w.permanent = d.permanent;
                    w.unmasked = d.unmasked;
                    w.purged = d.purged;
                });
        return w;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        Data data = new Data(VERSION, pods.entrySet().stream().map(e -> new Pod(e.getKey(), e.getValue())).toList(),
                treaty, List.copyOf(breakers), permanent, unmasked, purged);
        return tag.merge((CompoundTag) Data.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow());
    }

    // ---- pods

    void sealed(UUID who, GlobalPos where) {
        if (!where.equals(pods.put(who, where))) {
            setDirty();
        }
    }

    void freed(UUID who, GlobalPos where) {
        if (pods.remove(who, where)) {
            setDirty();
        }
    }

    int podCount() {
        return pods.size();
    }

    public boolean inPod(UUID who) {
        return pods.containsKey(who);
    }

    public Optional<GlobalPos> podOf(UUID who) {
        return Optional.ofNullable(pods.get(who));
    }

    // ---- what the Osgood boxes did

    public boolean treaty() {
        return treaty;
    }

    /** Whether the treaty holds for this player: signed, and they haven't attacked a Zygon since. */
    public boolean atPeace(Player player) {
        return treaty && !breakers.contains(player.getUUID());
    }

    void sign() {
        treaty = true;
        breakers.clear();
        setDirty();
    }

    /** Returns true if this is what broke it for them. */
    boolean breach(Player player) {
        boolean broke = treaty && breakers.add(player.getUUID());
        if (broke) {
            setDirty();
        }
        return broke;
    }

    /** Whether forms last for ever, without an original (the blue box's other button). */
    public boolean formsPermanent() {
        return permanent;
    }

    void makeFormsPermanent() {
        permanent = true;
        setDirty();
    }

    void unmaskAll(long now) {
        unmasked = now;
        permanent = false;
        setDirty();
    }

    /** Whether no Zygon can take a form yet, after they were all unmasked. */
    public boolean formsBlocked(long now) {
        return unmasked >= 0 && now - unmasked < ZygonRules.get().infiltration().blockedAfterUnmasking();
    }

    /** Whether a form put on at {@code since} was stripped by the unmasking. */
    boolean unmaskedSince(long since) {
        return unmasked >= 0 && since <= unmasked;
    }

    void purge(long now) {
        purged = now;
        setDirty();
    }

    /** Whether a Zygon that has been here since {@code since} was killed by the red box while nobody was near. */
    boolean purgedSince(long since) {
        return purged >= 0 && since <= purged;
    }

    /** Back to an unsigned, unpressed world (commands and tests). */
    public void reset() {
        treaty = false;
        permanent = false;
        unmasked = -1;
        purged = -1;
        breakers.clear();
        setDirty();
    }
}
