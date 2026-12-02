package com.porcupinestudios.lotrport.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.faction.AlignmentHud;
import com.porcupinestudios.lotrport.faction.Pledges;
import com.porcupinestudios.lotrport.player.PlayerLotrData;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * A time traveller's alignment: in another moment a player stands with each faction as they stood then, worked out
 * from the history log's {@code lotr_port:alignment_change} entries (nothing of the past is stored); what they gain or
 * lose there is carried home as one change dated to that moment. Saved as {@code data/lotr_port_time_alignment.dat}:
 * per traveller only what they had at home and what they arrived with (a crash or logout in the past loses nothing).
 *
 * <p>How a moment's alignment is worked out ({@link #at}): for each faction, the value just before the first change
 * logged after that moment (or the present value when none was), plus the net change of every visit to an earlier
 * moment that was carried home after it (those changes are logged later than the moment but belong before it, field
 * {@code from}). The pledge is kept while the past's alignment allows it and comes back on return.
 */
public final class AlignmentThroughTime extends SavedData {
    public static final String FILE = "lotr_port_time_alignment";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    private static final SavedData.Factory<AlignmentThroughTime> FACTORY = new SavedData.Factory<>(
            AlignmentThroughTime::new, AlignmentThroughTime::load, null);
    private static final Codec<Map<ResourceLocation, Float>> VALUES = Codec.unboundedMap(ResourceLocation.CODEC,
            Codec.FLOAT);

    /**
     * One traveller's stay.
     *
     * @param moment the moment they arrived in
     * @param home their alignment in the present when they left
     * @param arrived their alignment when they arrived (the moment's)
     * @param pledge their pledge in the present
     * @param pledging their pledge cooldown in the present
     */
    public record Stay(long moment, Map<ResourceLocation, Float> home, Map<ResourceLocation, Float> arrived,
            Optional<ResourceLocation> pledge, PlayerLotrData.Pledging pledging) {
        static final Codec<Stay> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("moment").forGetter(Stay::moment),
                VALUES.fieldOf("home").forGetter(Stay::home),
                VALUES.fieldOf("arrived").forGetter(Stay::arrived),
                ResourceLocation.CODEC.optionalFieldOf("pledge").forGetter(Stay::pledge),
                PlayerLotrData.Pledging.CODEC.fieldOf("pledging").forGetter(Stay::pledging))
                .apply(i, Stay::new));
    }

    private static final Codec<Map<UUID, Stay>> STAYS = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Stay.CODEC);

    private final Map<UUID, Stay> stays = new HashMap<>();

    public static AlignmentThroughTime get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    public Optional<Stay> stay(UUID player) {
        return Optional.ofNullable(stays.get(player));
    }

    // ---------------------------------------------------------------- the moment's alignment, from the log

    /** A player's alignment with every faction at game tick {@code moment}, from the log and the present's values. */
    public static Map<ResourceLocation, Float> at(MinecraftServer server, UUID player, long moment,
            Map<ResourceLocation, Float> present) {
        long now = server.overworld().getGameTime();
        List<HistoryEntry> after = moment >= now ? List.of() : HistoryLog.get(server).between(moment + 1, now,
                Set.of(Alignment.HISTORY_TYPE), e -> e.data().hasUUID("player")
                        && e.data().getUUID("player").equals(player));
        return at(after, moment, present);
    }

    /**
     * The pure rule: {@code after} are the player's alignment changes logged after {@code moment}, oldest first;
     * {@code present} their values now.
     */
    public static Map<ResourceLocation, Float> at(List<HistoryEntry> after, long moment,
            Map<ResourceLocation, Float> present) {
        Map<ResourceLocation, Float> out = new HashMap<>(present);
        Set<ResourceLocation> seen = new HashSet<>();
        Map<ResourceLocation, Float> carried = new HashMap<>();
        for (HistoryEntry e : after) {
            CompoundTag d = e.data();
            ResourceLocation faction = ResourceLocation.tryParse(d.getString("faction"));
            if (faction == null) {
                continue;
            }
            if (seen.add(faction)) { // the first change after the moment: it started from the moment's value
                out.put(faction, d.getFloat("old"));
            }
            if (d.contains("from") && d.getLong("from") <= moment) { // a visit before the moment, carried home later
                carried.merge(faction, d.getFloat("new") - d.getFloat("old"), Float::sum);
            }
        }
        carried.forEach((f, delta) -> out.merge(f, delta, Float::sum));
        out.replaceAll((f, v) -> Math.max(-Alignment.MAX, Math.min(Alignment.MAX, v)));
        return out;
    }

    // ---------------------------------------------------------------- leaving and coming back

    /** The player arrives in {@code moment} from the present: their alignment becomes the moment's. */
    void arrive(ServerPlayer player, long moment) {
        PlayerLotrData data = player.getData(LotrRegistries.PLAYER_DATA);
        Map<ResourceLocation, Float> past = at(player.server, player.getUUID(), moment, data.alignment());
        stays.put(player.getUUID(), new Stay(moment, Map.copyOf(data.alignment()), Map.copyOf(past), data.pledge(),
                data.pledging()));
        setDirty();
        player.setData(LotrRegistries.PLAYER_DATA, withValues(data, past));
        // a pledge the past's standing can't hold is set aside (not broken: no penalty), and given back on return
        data.pledge().flatMap(f -> com.porcupinestudios.lotrport.faction.Factions.get(player.server, f))
                .filter(f -> !f.realm() && !Pledges.canPledgeTo(player, f))
                .ifPresent(f -> player.setData(LotrRegistries.PLAYER_DATA,
                        player.getData(LotrRegistries.PLAYER_DATA).withPledge(Optional.empty())));
        AlignmentHud.update(player);
    }

    /**
     * The player leaves the moment they were in (for the present or another moment): what they gained or lost there
     * is added to what they had at home and logged as one change per faction, dated to that moment ({@code from}).
     */
    void leave(ServerPlayer player) {
        Stay stay = stays.remove(player.getUUID());
        if (stay == null) {
            return;
        }
        setDirty();
        PlayerLotrData data = player.getData(LotrRegistries.PLAYER_DATA);
        Set<ResourceLocation> factions = new HashSet<>(stay.home().keySet());
        factions.addAll(stay.arrived().keySet());
        factions.addAll(data.alignment().keySet());
        Map<ResourceLocation, Float> home = new HashMap<>(stay.home());
        long now = player.server.overworld().getGameTime();
        for (ResourceLocation f : factions) {
            float delta = data.alignment(f) - stay.arrived().getOrDefault(f, 0f);
            if (delta == 0) {
                continue;
            }
            float old = stay.home().getOrDefault(f, 0f);
            float value = Math.max(-Alignment.MAX, Math.min(Alignment.MAX, old + delta));
            home.put(f, value);
            if (com.porcupinestudios.lotrport.LotrConfig.RECORD_ALIGNMENT_HISTORY.get() && value != old) {
                CompoundTag tag = new CompoundTag();
                tag.putUUID("player", player.getUUID());
                tag.putString("faction", f.toString());
                tag.putFloat("old", old);
                tag.putFloat("new", value);
                tag.putLong("from", stay.moment());
                HistoryLog.get(player.server).append(new HistoryEntry(now, Alignment.HISTORY_TYPE,
                        player.level().dimension(), Optional.of(player.blockPosition()), tag));
            }
        }
        player.setData(LotrRegistries.PLAYER_DATA, withValues(data, home).withPledge(stay.pledge())
                .withPledging(stay.pledging()));
        Pledges.checkStillFit(player); // what they did in the past may have cost them the pledge, as it would now
        AlignmentHud.update(player);
    }

    private static PlayerLotrData withValues(PlayerLotrData data, Map<ResourceLocation, Float> values) {
        PlayerLotrData out = data;
        Set<ResourceLocation> all = new HashSet<>(data.alignment().keySet());
        all.addAll(values.keySet());
        for (ResourceLocation f : all) {
            out = out.withAlignment(f, values.getOrDefault(f, 0f));
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        STAYS.encodeStart(NbtOps.INSTANCE, stays).result().ifPresent(t -> tag.put("stays", t));
        return tag;
    }

    static AlignmentThroughTime load(CompoundTag tag, HolderLookup.Provider registries) {
        AlignmentThroughTime a = new AlignmentThroughTime();
        if (tag.contains("stays")) {
            STAYS.parse(NbtOps.INSTANCE, tag.get("stays"))
                    .resultOrPartial(err -> LotrPort.LOG.error("Some time travellers' alignment could not be read: {}",
                            err))
                    .ifPresent(a.stays::putAll);
        }
        return a;
    }
}
