package com.porcupinestudios.ringbearer.api.time;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.history.HistoryRewindEvent;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The world's clock: the {@link Chronology} of this world (saved as {@code data/ringbearer_clock.dat}, a few bytes per
 * time jump) and the driver that keeps the overworld's day time on it. Every level shares the overworld's day time.
 *
 * <p>Each tick it sets the day time the model gives (exact integer arithmetic, so a 48000-tick or season-long day
 * never drifts) and the client's clock speed (so the sky moves smoothly); when something else moves the clock
 * ({@code /time set}, sleeping, the daylight rule, a new {@link DayModel} from {@link Providers#dayModel}) it writes
 * an anchor, so {@link #dayTimeAt} knows the date and hour of every past tick without storing any of them. Sleeping
 * wakes the world at the model's sunrise, not vanilla's fixed one.
 */
public final class WorldClock extends SavedData {
    public static final String FILE = "ringbearer_clock";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    private static final SavedData.Factory<WorldClock> FACTORY = new SavedData.Factory<>(WorldClock::new,
            WorldClock::load, null);

    /**
     * The running server's clock (null when none is running): read by other threads (the weather steps off the server
     * thread), which must not touch the level's data storage.
     */
    private static volatile WorldClock active;
    private static volatile MinecraftServer activeServer;

    private volatile Chronology chronology = Chronology.EMPTY;
    /** The day time this clock left the overworld at, last tick (not saved); MIN_VALUE = check against the anchors. */
    private long lastSet = Long.MIN_VALUE;

    public static void register(IEventBus gameBus) {
        gameBus.addListener((ServerStartedEvent e) -> {
            WorldClock c = e.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
            c.lastSet = Long.MIN_VALUE;
            active = c;
            activeServer = e.getServer();
            c.drive(e.getServer());
        });
        gameBus.addListener((ServerStoppedEvent e) -> {
            active = null;
            activeServer = null;
        });
        gameBus.addListener((ServerTickEvent.Post e) -> get(e.getServer()).drive(e.getServer()));
        gameBus.addListener((HistoryRewindEvent e) -> get(e.server()).rewind(e.toTime()));
        gameBus.addListener(WorldClock::wakeAtSunrise);
    }

    /** The server's clock; safe on any thread once the server has started. */
    public static WorldClock get(MinecraftServer server) {
        WorldClock c = active;
        if (c != null && activeServer == server) {
            return c;
        }
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
    }

    /**
     * Brings the clock up to date now (server thread): a day time set earlier this tick ({@code /time set}, another
     * mod) is anchored before something reads the past, as the weather does before it steps.
     */
    public static void sync(MinecraftServer server) {
        get(server).drive(server);
    }

    /** The day time at any game tick of this world, past or future (counted back before the first anchor). */
    public static long dayTimeAt(MinecraftServer server, long gameTime) {
        return get(server).dayTimeAt(gameTime, server.overworld());
    }

    /**
     * The game tick the clock last read {@code dayTime} (or less) at or before now: turns a calendar span ("two days
     * ago", "last Yule") into a moment, whatever length the days had.
     */
    public static long gameTimeAt(MinecraftServer server, long dayTime) {
        ServerLevel o = server.overworld();
        Chronology c = get(server).chronology;
        Chronology.Anchor now = new Chronology.Anchor(o.getGameTime(), o.getDayTime(), true, Providers.dayModel(server));
        return c.gameTimeAt(dayTime, o.getGameTime(), now);
    }

    /** Whether the daylight cycle was running at a game tick. */
    public static boolean runningAt(MinecraftServer server, long gameTime) {
        ServerLevel o = server.overworld();
        return get(server).chronology.runningAt(gameTime, o.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT));
    }

    /** The model of days and years in force at a game tick. */
    public static DayModel modelAt(MinecraftServer server, long gameTime) {
        Chronology.Anchor a = get(server).chronology.anchorAt(gameTime);
        return a == null ? Providers.dayModel(server) : a.model();
    }

    /** The model in force now, on the running server; {@link DayModel#VANILLA} when none runs (any thread). */
    public static DayModel currentModel() {
        WorldClock c = active;
        Chronology.Anchor a = c == null ? null : c.chronology.last();
        return a == null ? DayModel.VANILLA : a.model();
    }

    public Chronology chronology() {
        return chronology;
    }

    /** The day time at a game tick; {@code present} gives the clock when no anchor was written yet. */
    public long dayTimeAt(long gameTime, ServerLevel present) {
        Chronology c = chronology;
        if (c.isEmpty()) {
            return present.getDayTime() - (present.getGameTime() - gameTime);
        }
        return c.dayTimeAt(gameTime, null);
    }

    /** Starts a new stretch of the clock at {@code gameTime}. */
    public void anchor(long gameTime, long dayTime, boolean running, DayModel model) {
        chronology = chronology.with(new Chronology.Anchor(gameTime, dayTime, running, model));
        setDirty();
    }

    /** Keeps the overworld on this clock; writes an anchor when something else moved it. Every tick. */
    void drive(MinecraftServer server) {
        ServerLevel o = server.overworld();
        long g = o.getGameTime();
        long d = o.getDayTime();
        boolean rule = o.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
        Chronology.Anchor last = chronology.last();
        DayModel model = last == null || g % 20 == 0 ? Providers.dayModel(server) : last.model();
        if (last == null || !model.equals(last.model()) || last.running() != rule || g < last.gameTime()) {
            anchor(g, d, rule, model);
            lastSet = d;
        } else if (!rule) {
            if (d != last.dayTime()) { // set while stopped
                anchor(g, d, false, model);
            }
            lastSet = d;
        } else {
            long want = Chronology.advance(last, g);
            long step = (long) Math.ceil(model.clockPerTick(DayModel.day(d))) + 1;
            boolean jumped = lastSet == Long.MIN_VALUE ? d != want : d < lastSet || d > lastSet + step;
            if (jumped) { // a command, sleep or another mod moved the clock: that is the new truth
                anchor(g, d, true, model);
                lastSet = d;
            } else {
                if (d != want) {
                    o.setDayTime(want);
                }
                lastSet = want;
            }
        }
        if (g % 20 == 0) {
            float rate = model.evenDays() && model.dayTicks() == DayModel.CLOCK ? -1f
                    : (float) model.clockPerTick(DayModel.day(lastSet));
            o.setDayTimePerTick(rate); // NeoForge syncs it when it changes; every level shares the overworld's
        }
    }

    /** The world was rolled back: anchors after that tick go, and the clock checks itself next tick. */
    void rewind(long toTime) {
        chronology = chronology.upTo(toTime);
        lastSet = Long.MIN_VALUE;
        setDirty();
    }

    /** Sleepers wake at the model's sunrise (later in winter where the days are short). */
    private static void wakeAtSunrise(SleepFinishedTimeEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            DayModel m = modelAt(level.getServer(), level.getGameTime());
            if (m.warped()) {
                event.setTimeAddition(m.sunrise(event.getNewTime()));
            }
        }
    }

    // ---------------------------------------------------------------- save: models once, anchors as packed longs

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        List<DayModel> models = new ArrayList<>();
        List<Chronology.Anchor> anchors = chronology.anchors();
        long[] packed = new long[anchors.size() * 3];
        for (int i = 0; i < anchors.size(); i++) {
            Chronology.Anchor a = anchors.get(i);
            int m = models.indexOf(a.model());
            if (m < 0) {
                m = models.size();
                models.add(a.model());
            }
            packed[i * 3] = a.gameTime();
            packed[i * 3 + 1] = a.dayTime();
            packed[i * 3 + 2] = ((long) m << 1) | (a.running() ? 1 : 0);
        }
        ListTag list = new ListTag();
        for (DayModel m : models) {
            DayModel.CODEC.encodeStart(NbtOps.INSTANCE, m).result().ifPresent(list::add);
        }
        tag.put("models", list);
        tag.putLongArray("anchors", packed);
        return tag;
    }

    public static WorldClock load(CompoundTag tag, HolderLookup.Provider registries) {
        WorldClock c = new WorldClock();
        List<DayModel> models = new ArrayList<>();
        for (Tag t : tag.getList("models", Tag.TAG_COMPOUND)) {
            models.add(DayModel.CODEC.parse(NbtOps.INSTANCE, t)
                    .resultOrPartial(err -> RingBearerApi.LOG.error("A day model could not be read: {}", err))
                    .orElse(DayModel.VANILLA));
        }
        long[] packed = tag.getLongArray("anchors");
        List<Chronology.Anchor> anchors = new ArrayList<>();
        for (int i = 0; i + 2 < packed.length; i += 3) {
            int m = (int) (packed[i + 2] >>> 1);
            anchors.add(new Chronology.Anchor(packed[i], packed[i + 1], (packed[i + 2] & 1) != 0,
                    m < models.size() ? models.get(m) : DayModel.VANILLA));
        }
        c.chronology = Chronology.of(anchors);
        return c;
    }
}
