package com.porcupinestudios.tardisrb.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import com.porcupinestudios.ringbearer.api.time.TimeLayers;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.ConsoleBlockEntity;
import com.porcupinestudios.tardisrb.console.ConsoleControls;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.event.JumpEvent;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Unlocks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Who is in which moment (the TARDIS's time travel). A visit is one small record per traveller: the moment they
 * arrived in and the present's game time then; the past moves on as the present does, so a traveller's moment is
 * {@link Visit#at}. Everything else they see of that moment (the sky, the date, the weather, their alignment, the
 * map's borders) is worked out by the shared API's time layers ({@link TimeLayers}); nothing of the past is copied.
 *
 * <p>A TARDIS lands in the moment its console's time controls aim at ({@code ConsoleControls.targetTick}), taking
 * everyone inside, once the {@code tardis_rb:time_travel} feature is unlocked. Its travellers stay in that moment when
 * they step out, and go wherever (and whenever) it flies next. Saved as {@code data/tardis_rb_time.dat}.
 */
public final class TimeTravel extends SavedData {
    public static final String FILE = "tardis_rb_time";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    /** The feature that lets a TARDIS land in another moment ({@code data/tardis_rb/tardis/feature}). */
    public static final ResourceLocation FEATURE = TardisRB.id("time_travel");
    /** History entry: a player arrived in another moment or came home ({@code moment} absent). */
    public static final ResourceLocation HISTORY = TardisRB.id("time_shift");
    private static final SavedData.Factory<TimeTravel> FACTORY = new SavedData.Factory<>(TimeTravel::new,
            TimeTravel::load, null);

    /**
     * One traveller's stay in another moment.
     *
     * @param moment the game tick they arrived in
     * @param since the present's game tick when they arrived
     * @param tardis the TARDIS they travel with, if any (they go where it goes)
     */
    public record Visit(long moment, long since, Optional<UUID> tardis) {
        public static final Codec<Visit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("moment").forGetter(Visit::moment),
                Codec.LONG.fieldOf("since").forGetter(Visit::since),
                UUIDUtil.CODEC.optionalFieldOf("tardis").forGetter(Visit::tardis))
                .apply(i, Visit::new));

        /** The moment they are in when the present is {@code present}: the past goes on as the present does. */
        public long at(long present) {
            return moment + (present - since);
        }
    }

    private static final Codec<Map<UUID, Visit>> VISITS = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Visit.CODEC);

    private final Map<UUID, Visit> visits = new HashMap<>();

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterProvidersEvent e) -> e.time(TimeTravel::timeOf));
        NeoForge.EVENT_BUS.addListener(TimeTravel::onArrived);
    }

    public static TimeTravel get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    /** The shared API's question: which moment a player is in (empty = the present). */
    public static OptionalLong timeOf(ServerPlayer player) {
        Visit v = get(player.server).visits.get(player.getUUID());
        return v == null ? OptionalLong.empty() : OptionalLong.of(v.at(now(player.server)));
    }

    public static Optional<Visit> visit(MinecraftServer server, UUID player) {
        return Optional.ofNullable(get(server).visits.get(player));
    }

    /**
     * Sends a player to a moment (a game tick). A moment within {@code time_travel.present_within} ticks of now, or
     * later than now, is the present: they come home.
     */
    public static void send(ServerPlayer player, long moment, Optional<UUID> tardis) {
        MinecraftServer server = player.server;
        long now = now(server);
        if (moment > now - TardisContent.tuning().timeTravel().presentWithin()) {
            home(player);
            return;
        }
        TimeTravel data = get(server);
        OptionalLong from = timeOf(player);
        long to = Math.max(0, moment);
        data.visits.put(player.getUUID(), new Visit(to, now, tardis));
        data.setDirty();
        log(server, player, OptionalLong.of(to));
        TimeLayers.shift(player, from, OptionalLong.of(to));
    }

    /** Brings a player back to the present (nothing happens if they are in it). */
    public static void home(ServerPlayer player) {
        TimeTravel data = get(player.server);
        OptionalLong from = timeOf(player);
        if (from.isEmpty()) {
            return;
        }
        data.visits.remove(player.getUUID());
        data.setDirty();
        log(player.server, player, OptionalLong.empty());
        TimeLayers.shift(player, from, OptionalLong.empty());
    }

    /** Everyone travelling with a TARDIS (online or not). */
    public List<UUID> travellersOf(UUID tardis) {
        List<UUID> out = new ArrayList<>();
        visits.forEach((player, v) -> {
            if (v.tardis().filter(tardis::equals).isPresent()) {
                out.add(player);
            }
        });
        return out;
    }

    /** A TARDIS landed: everyone inside, and everyone travelling with it, goes to the moment its console aims at. */
    private static void onArrived(JumpEvent.Arrived event) {
        TardisRecord tardis = event.tardis();
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        Optional<ServerLevel> interior = server == null ? Optional.empty() : Interiors.level(server);
        if (interior.isEmpty() || tardis.plot() < 0) {
            return;
        }
        BlockPos at = Interiors.origin(tardis.plot()).offset(TardisContent.tuning().interior().console());
        if (!(interior.get().getBlockEntity(at) instanceof ConsoleBlockEntity console)) {
            return;
        }
        long now = now(server);
        long target = ConsoleControls.targetTick(server, console);
        List<ServerPlayer> aboard = new ArrayList<>();
        for (ServerPlayer p : interior.get().players()) {
            if (Interiors.at(interior.get(), p.blockPosition()).filter(t -> t.id().equals(tardis.id())).isPresent()) {
                aboard.add(p);
            }
        }
        for (UUID id : get(server).travellersOf(tardis.id())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null && !aboard.contains(p)) {
                aboard.add(p);
            }
        }
        boolean toPresent = target > now - TardisContent.tuning().timeTravel().presentWithin();
        if (!toPresent && !Unlocks.check(server, tardis, FEATURE, Optional.empty()).allowed()) {
            for (ServerPlayer p : aboard) {
                p.displayClientMessage(Component.translatableWithFallback("tardis_rb.time.locked",
                        "The time rotor stays still: this TARDIS can't leave the present yet."), true);
            }
            toPresent = true;
        }
        for (ServerPlayer p : aboard) {
            if (toPresent) {
                home(p);
            } else {
                send(p, target, Optional.of(tardis.id()));
            }
        }
    }

    /** The present's game tick (the overworld's, which history is kept in). */
    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    private static void log(MinecraftServer server, ServerPlayer player, OptionalLong moment) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("player", player.getUUID());
        moment.ifPresent(m -> tag.putLong("moment", m));
        HistoryLog.get(server).append(new HistoryEntry(now(server), HISTORY, Level.OVERWORLD, Optional.empty(), tag));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        VISITS.encodeStart(NbtOps.INSTANCE, visits).result().ifPresent(t -> tag.put("visits", t));
        return tag;
    }

    public static TimeTravel load(CompoundTag tag, HolderLookup.Provider registries) {
        TimeTravel data = new TimeTravel();
        if (tag.contains("visits")) {
            VISITS.parse(NbtOps.INSTANCE, tag.get("visits"))
                    .resultOrPartial(err -> TardisRB.LOG.error("Some time travellers could not be read: {}", err))
                    .ifPresent(data.visits::putAll);
        }
        return data;
    }
}
