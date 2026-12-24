package com.porcupinestudios.tardisrb.creature.ood;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The song every Ood shares: the grief felt in a world, and what the Ood think of each player.
 *
 * <p>The telepathic field is worked out when asked for, from the resting level and a short list of griefs that fade by
 * half every {@code half_life} ticks and fall off with distance; nothing ticks. Standing is one number per player for
 * all worlds (kept in the Overworld's copy). A damper ({@link DamperBlock}) hides the field but not the grief: what
 * was done under it is felt the moment it goes off.
 */
public final class OodSong extends SavedData {
    private static final String NAME = "tardis_rb_ood_song";
    private static final int VERSION = 1;

    /** A grief: {@code amount} as it was at tick {@code since}. */
    record Grief(BlockPos pos, double amount, long since) {
        static final Codec<Grief> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Grief::pos),
                Codec.DOUBLE.fieldOf("amount").forGetter(Grief::amount),
                Codec.LONG.fieldOf("since").forGetter(Grief::since))
                .apply(i, Grief::new));
    }

    /** What the Ood remember of a player: standing, and the tick of the last dream told. */
    record Memory(int score, long dreamt) {
        static final Memory NONE = new Memory(0, Long.MIN_VALUE);
        static final Codec<Memory> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("score", 0).forGetter(Memory::score),
                Codec.LONG.optionalFieldOf("dreamt", Long.MIN_VALUE).forGetter(Memory::dreamt))
                .apply(i, Memory::new));
    }

    private record Saved(int version, List<Grief> griefs, Map<UUID, Memory> players) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("dataVersion", VERSION).forGetter(Saved::version),
                Grief.CODEC.listOf().optionalFieldOf("griefs", List.of()).forGetter(Saved::griefs),
                Codec.unboundedMap(UUIDUtil.STRING_CODEC, Memory.CODEC).optionalFieldOf("players", Map.of())
                        .forGetter(Saved::players))
                .apply(i, Saved::new));
    }

    private final List<Grief> griefs = new ArrayList<>();
    private final Map<UUID, Memory> players = new HashMap<>();

    private static OodSong of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(OodSong::new, OodSong::load), NAME);
    }

    private static OodSong shared(ServerLevel level) {
        return of(level.getServer().overworld());
    }

    private static OodSong load(CompoundTag tag, HolderLookup.Provider lookup) {
        OodSong song = new OodSong();
        Saved.CODEC.parse(NbtOps.INSTANCE, tag.get("song")).resultOrPartial(
                e -> TardisRB.LOG.error("[ood] couldn't read the song: {}", e)).ifPresent(s -> {
                    song.griefs.addAll(s.griefs());
                    song.players.putAll(s.players());
                });
        return song;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.put("song", Saved.CODEC.encodeStart(NbtOps.INSTANCE, new Saved(VERSION, griefs, players)).getOrThrow());
        return tag;
    }

    // ---- the field

    private static double now(Grief g, long tick, OodTuning.Field f) {
        return g.amount() * Math.pow(0.5, Math.max(0, tick - g.since()) / (double) f.halfLife());
    }

    /** The field's level at a place, dampers left out: what would be felt if none were running. */
    public static double pent(ServerLevel level, BlockPos pos) {
        OodTuning.Field f = OodData.tuning().field();
        long tick = level.getGameTime();
        double sum = f.resting();
        for (Grief g : of(level).griefs) {
            double d = Math.sqrt(g.pos().distSqr(pos));
            if (d < f.radius()) {
                sum += now(g, tick, f) * (1 - d / f.radius());
            }
        }
        return sum;
    }

    /** The field's level as it is felt at a place: nothing at all inside a running damper. */
    public static double felt(ServerLevel level, BlockPos pos) {
        return damped(level, pos) ? 0 : pent(level, pos);
    }

    /** Whether a running damper covers this place. */
    public static boolean damped(ServerLevel level, BlockPos pos) {
        return level.getPoiManager().findClosest(h -> h.is(OodContent.DAMPER_POI.getKey()), pos,
                OodData.tuning().damper().radius(), PoiManager.Occupancy.ANY).isPresent();
    }

    /** Adds grief at a place, to the one already near if there is one. */
    public static void grieve(ServerLevel level, BlockPos pos, double amount) {
        if (amount <= 0) {
            return;
        }
        OodTuning.Field f = OodData.tuning().field();
        OodSong song = of(level);
        long tick = level.getGameTime();
        song.griefs.removeIf(g -> now(g, tick, f) < f.forget());
        Grief near = null;
        for (Grief g : song.griefs) {
            double d = g.pos().distSqr(pos);
            if (d <= f.merge() * f.merge() && (near == null || d < near.pos().distSqr(pos))) {
                near = g;
            }
        }
        double had = near == null ? 0 : now(near, tick, f);
        song.griefs.remove(near);
        song.griefs.add(new Grief(near == null ? pos.immutable() : near.pos(), Math.min(f.max(), had + amount), tick));
        song.setDirty();
    }

    /** Lifts up to {@code amount} of the grief felt at a place, the nearest first. */
    public static void soothe(ServerLevel level, BlockPos pos, double amount) {
        OodTuning.Field f = OodData.tuning().field();
        OodSong song = of(level);
        long tick = level.getGameTime();
        List<Grief> near = new ArrayList<>(song.griefs);
        near.removeIf(g -> g.pos().distSqr(pos) >= f.radius() * f.radius());
        near.sort(java.util.Comparator.comparingDouble(g -> g.pos().distSqr(pos)));
        for (Grief g : near) {
            double had = now(g, tick, f);
            double left = had - amount;
            amount -= had;
            song.griefs.remove(g);
            if (left >= f.forget()) {
                song.griefs.add(new Grief(g.pos(), left, tick));
            }
            if (amount <= 0) {
                break;
            }
        }
        song.setDirty();
    }

    // ---- what they think of a player

    public static int score(ServerLevel level, UUID player) {
        return shared(level).players.getOrDefault(player, Memory.NONE).score();
    }

    public static Standing standing(ServerLevel level, Player player) {
        return OodData.tuning().regard().of(score(level, player.getUUID()));
    }

    /**
     * Something a player did at a place, told to every Ood everywhere, unless a damper kept it from being heard.
     *
     * @return whether it was heard
     */
    public static boolean tell(ServerLevel level, BlockPos pos, Player player, int change) {
        if (change == 0 || damped(level, pos)) {
            return false;
        }
        change(level, player.getUUID(), change);
        return true;
    }

    public static void change(ServerLevel level, UUID player, int by) {
        OodSong song = shared(level);
        int limit = OodData.tuning().regard().limit();
        Memory m = song.players.getOrDefault(player, Memory.NONE);
        int next = Math.max(-limit, Math.min(limit, m.score() + by));
        song.players.put(player, new Memory(next, m.dreamt()));
        song.setDirty();
        if (next >= OodData.tuning().regard().friend()
                && level.getPlayerByUUID(player) instanceof net.minecraft.server.level.ServerPlayer p) {
            OodContent.award(p, "friend");
        }
    }

    /** Ticks until this player may hear another dream (0 = now). */
    static long dreamWait(ServerLevel level, Player player) {
        long last = shared(level).players.getOrDefault(player.getUUID(), Memory.NONE).dreamt();
        return last == Long.MIN_VALUE ? 0
                : Math.max(0, last + OodData.tuning().life().dreamWait() - level.getGameTime());
    }

    static void dreamt(ServerLevel level, Player player) {
        OodSong song = shared(level);
        Memory m = song.players.getOrDefault(player.getUUID(), Memory.NONE);
        song.players.put(player.getUUID(), new Memory(m.score(), level.getGameTime()));
        song.setDirty();
    }

    /** Forgets every grief of a world (tests, {@code /ood calm}). */
    public static void calm(ServerLevel level) {
        of(level).griefs.clear();
        of(level).setDirty();
    }
}
