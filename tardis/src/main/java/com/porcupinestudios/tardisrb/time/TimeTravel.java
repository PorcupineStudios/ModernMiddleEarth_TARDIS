package com.porcupinestudios.tardisrb.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringbearer.api.paradox.Paradox;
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
    /** Moments before the world's first tick ({@code feature/deep_time.json}). */
    public static final ResourceLocation DEEP_FEATURE = TardisRB.id("deep_time");
    /** History entry: a player arrived in another moment or came home ({@code moment} absent). */
    public static final ResourceLocation HISTORY = TardisRB.id("time_shift");
    /** TARDIS module data: fuel paid for a departure not yet under way ({@link #refundFuel}). */
    public static final String FUEL = "tardis_rb:time_fuel";
    /** TARDIS module data: the moment a trip under way goes to ({@link #fixTarget}). */
    public static final String TARGET = "tardis_rb:time_target";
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
        NeoForge.EVENT_BUS.addListener(TimeTravel::onLand);
        PastWorlds.register(modBus);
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
        long to = Math.max(-TardisContent.tuning().timeTravel().deep().limit(), moment);
        Visit old = data.visits.get(player.getUUID());
        UUID crew = tardis.orElse(player.getUUID());
        // the moment moves on from when its past opened (a past made as the box set off, for the vortex's far end)
        Visit visit = new Visit(to, PastWorlds.sinceOf(server, crew, to).orElse(now), tardis);
        if (old != null && !pastId(player.getUUID(), old).equals(pastId(player.getUUID(), visit))) {
            leavePast(player, old);
        }
        data.visits.put(player.getUUID(), visit);
        data.setDirty();
        Paradox.get(server).open(server, PastWorlds.pastId(crew, to), List.of(player.getUUID()));
        log(server, player, OptionalLong.of(to));
        TimeLayers.shift(player, from, OptionalLong.of(to));
        PastWorlds.enter(player, crew, visit);
    }

    /**
     * A player turned up in a past world without being sent (out of the vortex's end, through a door): the past's
     * moment becomes theirs. Nothing happens if it already is.
     */
    static void adopt(ServerPlayer player, PastWorlds.Info past) {
        MinecraftServer server = player.server;
        TimeTravel data = get(server);
        Visit old = data.visits.get(player.getUUID());
        if (old != null && old.moment() == past.origin() && old.since() == past.since()
                && crewOf(player.getUUID(), old).equals(past.crew())) {
            return;
        }
        OptionalLong from = timeOf(player);
        if (old != null) {
            leavePast(player, old);
        }
        data.visits.put(player.getUUID(), new Visit(past.origin(), past.since(), Optional.of(past.crew())));
        data.setDirty();
        long at = past.moment(now(server));
        log(server, player, OptionalLong.of(at));
        TimeLayers.shift(player, from, OptionalLong.of(at));
    }

    /**
     * A traveller leaves the past of {@code old}: the echoes they hold come with them (priced as carrying), then they
     * take their share of its meter as instability.
     */
    private static void leavePast(ServerPlayer player, Visit old) {
        String id = pastId(player.getUUID(), old);
        com.porcupinestudios.ringbearer.api.paradox.Past past = PastWorlds.pastOf(player)
                .filter(p -> p.id().equals(id))
                .orElse(new com.porcupinestudios.ringbearer.api.paradox.Past(id, Level.OVERWORLD, old.moment()));
        com.porcupinestudios.ringbearer.api.paradox.Echoes.carryHome(player, past);
        Paradox.get(player.server).leave(player.server, player.getUUID(), id);
    }

    /** The crew a traveller belongs to: their TARDIS, or themselves alone. */
    public static UUID crewOf(UUID player, Visit visit) {
        return visit.tardis().orElse(player);
    }

    /** The paradox meter's id for a traveller's visit. */
    public static String pastId(UUID player, Visit visit) {
        return PastWorlds.pastId(crewOf(player, visit), visit.moment());
    }

    /** Every traveller's visit. */
    public Map<UUID, Visit> visits() {
        return Map.copyOf(visits);
    }

    /** Brings a player back to the present (nothing happens if they are in it). */
    public static void home(ServerPlayer player) {
        TimeTravel data = get(player.server);
        OptionalLong from = timeOf(player);
        if (from.isEmpty()) {
            return;
        }
        Visit old = data.visits.remove(player.getUUID());
        data.setDirty();
        if (old != null) {
            leavePast(player, old);
        }
        log(player.server, player, OptionalLong.empty());
        TimeLayers.shift(player, from, OptionalLong.empty());
        PastWorlds.leave(player);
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

    /**
     * A TARDIS landed: everyone inside goes to the moment its console aims at (the present: home). Travellers standing
     * outside stay where (and when) they are: a crew member left in a past is left behind until the TARDIS comes back.
     */
    private static void onArrived(JumpEvent.Arrived event) {
        TardisRecord tardis = event.tardis();
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        Optional<ServerLevel> interior = server == null ? Optional.empty() : Interiors.level(server);
        if (interior.isEmpty() || tardis.plot() < 0 || console(server, tardis).isEmpty()) {
            return;
        }
        List<ServerPlayer> aboard = new ArrayList<>();
        for (ServerPlayer p : interior.get().players()) {
            if (Interiors.at(interior.get(), p.blockPosition()).filter(t -> t.id().equals(tardis.id())).isPresent()) {
                aboard.add(p);
            }
        }
        arrive(server, tardis, aboard);
    }

    /**
     * A TARDIS landed with these players aboard: they go to the moment its console aims at (the present: home). Called
     * for our own flights ({@code JumpEvent.Arrived}) and for another mod's TARDIS flown from our console.
     */
    public static void arrive(MinecraftServer server, TardisRecord tardis, List<ServerPlayer> aboard) {
        OptionalLong target = targetPast(server, tardis, aboard);
        if (target.isPresent()) {
            List<UUID> crew = new ArrayList<>();
            aboard.forEach(p -> crew.add(p.getUUID()));
            Paradox.get(server).open(server, PastWorlds.pastId(tardis.id(), target.getAsLong()), crew);
        }
        clearTarget(tardis);
        for (ServerPlayer p : aboard) {
            if (target.isEmpty()) {
                home(p);
            } else {
                send(p, target.getAsLong(), Optional.of(tardis.id()));
            }
        }
    }

    /**
     * Fixes the moment a trip through the vortex goes to when it sets off (the controls count back from now, so they
     * would aim a little later by the time it lands): {@link #targetPast} answers it until the TARDIS lands.
     */
    public static void fixTarget(MinecraftServer server, TardisRecord tardis) {
        OptionalLong t = targetPast(server, tardis, List.of());
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("present", t.isEmpty());
        t.ifPresent(m -> tag.putLong("moment", m));
        tardis.setModuleData(TARGET, tag);
    }

    /** Forgets a fixed target (landed). */
    public static void clearTarget(TardisRecord tardis) {
        if (!tardis.moduleData(TARGET).isEmpty()) {
            tardis.setModuleData(TARGET, new CompoundTag());
        }
    }

    /**
     * Burns the time energy a trip into the past needs ({@code time_travel.fuel_*}) from the pilot's cells. Gives why
     * not when they carry too little (a creative pilot, a trip to the present, or no pilot pays nothing).
     */
    public static Optional<Component> payFuel(MinecraftServer server, TardisRecord tardis,
            Optional<ServerPlayer> pilot) {
        OptionalLong target = targetPast(server, tardis, List.of());
        if (target.isEmpty() || pilot.isEmpty() || pilot.get().getAbilities().instabuild) {
            return Optional.empty();
        }
        List<long[]> fuel = fuelFor(now(server), target.getAsLong());
        var inv = pilot.get().getInventory();
        for (long[] f : fuel) {
            long have = com.porcupinestudios.ringbearer.api.time.TimeCharge.total(inv, (int) f[0]);
            if (have < f[1]) {
                return Optional.of(Component.translatableWithFallback("tardis_rb.time.fuel",
                        "The time rotor needs %s time energy of tier %s for that trip (you carry %s)", f[1], f[0],
                        have));
            }
        }
        for (long[] f : fuel) {
            com.porcupinestudios.ringbearer.api.time.TimeCharge.take(inv, (int) f[0], f[1]);
        }
        CompoundTag paid = new CompoundTag();
        paid.putUUID("pilot", pilot.get().getUUID());
        paid.putLongArray("fuel", fuel.stream().flatMapToLong(f -> java.util.Arrays.stream(f)).toArray());
        tardis.setModuleData(FUEL, paid);
        return Optional.empty();
    }

    /** The fuel for a trip from {@code now} to {@code target}: {tier, amount} pairs (deep time adds a second). */
    public static List<long[]> fuelFor(long now, long target) {
        var t = TardisContent.tuning().timeTravel();
        List<long[]> out = new java.util.ArrayList<>();
        long f = t.fuel(now - Math.max(0, target));
        if (f > 0) {
            out.add(new long[] {t.fuelTier(), f});
        }
        if (target < 0) {
            long d = t.deep().fuel(-target);
            if (d > 0) {
                out.add(new long[] {t.deep().fuelTier(), d});
            }
        }
        return out;
    }

    /**
     * Gives back the fuel of a departure that didn't happen (the vortex refused, the doors' wait failed): into the
     * pilot's cells of that tier, as far as they hold it. Fuel is forgotten once the box is under way.
     */
    public static void refundFuel(MinecraftServer server, TardisRecord tardis) {
        CompoundTag paid = tardis.moduleData(FUEL);
        if (paid.isEmpty()) {
            return;
        }
        tardis.setModuleData(FUEL, new CompoundTag());
        ServerPlayer pilot = paid.hasUUID("pilot") ? server.getPlayerList().getPlayer(paid.getUUID("pilot")) : null;
        long[] fuel = paid.getLongArray("fuel");
        if (pilot == null) {
            return;
        }
        for (int i = 0; i + 1 < fuel.length; i += 2) {
            long left = fuel[i + 1];
            for (net.minecraft.world.item.ItemStack s : pilot.getInventory().items) {
                var c = com.porcupinestudios.ringbearer.api.time.TimeCharge.of(s);
                if (left <= 0) {
                    break;
                }
                if (c.tier() == fuel[i] && s.getCount() == 1 && c.energy() < c.capacity()) {
                    long put = Math.min(left, c.capacity() - c.energy());
                    s.set(com.porcupinestudios.ringbearer.api.ApiComponents.TIME_CHARGE.get(),
                            c.withEnergy(c.energy() + put));
                    left -= put;
                }
            }
        }
    }

    /** The box is under way: its fuel is spent for good. */
    public static void fuelSpent(TardisRecord tardis) {
        if (!tardis.moduleData(FUEL).isEmpty()) {
            tardis.setModuleData(FUEL, new CompoundTag());
        }
    }

    /** The console of a TARDIS, if it has an interior and the console stands. */
    /** Finders for our console in another mod's TARDIS interior (compat/cyberman). */
    private static final List<java.util.function.BiFunction<MinecraftServer, TardisRecord,
            Optional<ConsoleBlockEntity>>> CONSOLES = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addConsoleLocator(java.util.function.BiFunction<MinecraftServer, TardisRecord,
            Optional<ConsoleBlockEntity>> locator) {
        CONSOLES.add(locator);
    }

    public static Optional<ConsoleBlockEntity> console(MinecraftServer server, TardisRecord tardis) {
        for (var locator : CONSOLES) {
            Optional<ConsoleBlockEntity> found = locator.apply(server, tardis);
            if (found.isPresent()) {
                return found;
            }
        }
        Optional<ServerLevel> interior = Interiors.level(server);
        if (interior.isEmpty() || tardis.plot() < 0) {
            return Optional.empty();
        }
        BlockPos at = Interiors.origin(tardis.plot()).offset(TardisContent.tuning().interior().console());
        return interior.get().getBlockEntity(at) instanceof ConsoleBlockEntity c ? Optional.of(c) : Optional.empty();
    }

    /**
     * The past moment a TARDIS's time controls aim at, or empty for the present: a target within {@code
     * present_within} of now is the present, and so is any target while {@code tardis_rb:time_travel} is locked (the
     * players in {@code tell} are told why).
     */
    public static OptionalLong targetPast(MinecraftServer server, TardisRecord tardis, List<ServerPlayer> tell) {
        CompoundTag fixed = tardis.moduleData(TARGET);
        if (fixed.contains("present")) {
            return fixed.getBoolean("present") ? OptionalLong.empty() : OptionalLong.of(fixed.getLong("moment"));
        }
        Optional<ConsoleBlockEntity> console = console(server, tardis);
        if (console.isEmpty()) {
            return OptionalLong.empty();
        }
        long target = ConsoleControls.targetTick(server, console.get());
        if (target > now(server) - TardisContent.tuning().timeTravel().presentWithin()) {
            return OptionalLong.empty();
        }
        if (!Unlocks.check(server, tardis, FEATURE, Optional.empty()).allowed()) {
            for (ServerPlayer p : tell) {
                p.displayClientMessage(Component.translatableWithFallback("tardis_rb.time.locked",
                        "The time rotor stays still: this TARDIS can't leave the present yet."), true);
            }
            return OptionalLong.empty();
        }
        if (target < 0 && !Unlocks.check(server, tardis, DEEP_FEATURE, Optional.empty()).allowed()) {
            for (ServerPlayer p : tell) {
                p.displayClientMessage(Component.translatableWithFallback("tardis_rb.time.deep_locked",
                        "The hull can't hold together before the world's first moment: aiming at its dawn."), true);
            }
            return OptionalLong.of(0);
        }
        return OptionalLong.of(Math.max(-TardisContent.tuning().timeTravel().deep().limit(), target));
    }

    /**
     * The level a TARDIS landing in (or coming out over) {@code level} really goes to: the past of that dimension when
     * its controls aim at the past ({@code moment} overrides them: a crash lands in a moment of its own), else the
     * present dimension.
     */
    public static ServerLevel landingLevel(MinecraftServer server, TardisRecord tardis, ServerLevel level,
            OptionalLong moment) {
        net.minecraft.resources.ResourceKey<Level> present = PastWorlds.present(server, level.dimension());
        OptionalLong target = moment.isPresent() ? moment : targetPast(server, tardis, List.of());
        ServerLevel to = target.isPresent()
                ? PastWorlds.open(server, present, tardis.id(), target.getAsLong(), now(server))
                : server.getLevel(present);
        return to != null ? to : level;
    }

    /** A TARDIS lands: in the past of the dimension when its controls aim at the past. */
    private static void onLand(JumpEvent.Land event) {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        ServerLevel level = server == null ? null : server.getLevel(event.spot().dimension());
        if (level == null || PastWorlds.timeless(server, level)) {
            return;
        }
        ServerLevel to = landingLevel(server, event.tardis(), level, OptionalLong.empty());
        if (to == level) {
            return;
        }
        var hop = TardisContent.tuning().hop();
        BlockPos spot = com.porcupinestudios.tardisrb.flight.Landing.find(to, event.spot().pos(), hop.landingRadius(),
                hop.landingHeight()).orElse(event.spot().pos());
        event.setSpot(net.minecraft.core.GlobalPos.of(to.dimension(), spot));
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
