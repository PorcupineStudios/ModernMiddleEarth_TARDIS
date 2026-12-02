package com.porcupinestudios.lotrport.weather;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringbearer.api.history.HistoryRewindEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The day time of any game tick, past or present, for time travel (the seasons and the weather run on the day time;
 * history on the game time). The two move together while the daylight cycle runs; whenever they part (a
 * {@code /time set}, the cycle stopped or started) a {@code lotr_port:day_clock} entry goes into the world history
 * log with the day time and whether the cycle runs, so {@link #dayTimeAt} gives the date of any tick and a traveller
 * gets that tick's season and weather.
 */
public final class Clock {
    public static final ResourceLocation TYPE = LotrPort.id("day_clock");
    /** {game time, day time, running 0/1}, in order. */
    private static final List<long[]> MARKS = new ArrayList<>();
    /** The day time and game time seen at the last look, to tell whether the clock is running. */
    private static long seenG = Long.MIN_VALUE;
    private static long seenD;

    private Clock() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> reload(e.getServer(), Long.MAX_VALUE));
        NeoForge.EVENT_BUS.addListener(Clock::tick);
        NeoForge.EVENT_BUS.addListener((HistoryRewindEvent e) -> reload(e.server(), e.toTime()));
    }

    private static synchronized void reload(MinecraftServer server, long upTo) {
        MARKS.clear();
        for (HistoryEntry e : HistoryLog.get(server).between(Long.MIN_VALUE, upTo, x -> x.type().equals(TYPE))) {
            MARKS.add(new long[] {e.gameTime(), e.data().getLong("day"), e.data().getBoolean("running") ? 1 : 0});
        }
    }

    private static void tick(ServerTickEvent.Post event) {
        sync(event.getServer());
    }

    /**
     * Logs a clock mark if the day time has parted from the game time since the last look (called every tick, and
     * by the weather before it steps, so the step and a later replay agree on the day time).
     */
    public static synchronized void sync(MinecraftServer server) {
        ServerLevel o = server.overworld();
        long g = o.getGameTime();
        long d = o.getDayTime();
        // running: the day moved on with the game since the last tick (a clock held by a command or a mod isn't)
        boolean running;
        if (seenG == g) { // looked already this tick: the running state stands, a jump since is still caught
            running = MARKS.isEmpty() ? o.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)
                    : MARKS.get(MARKS.size() - 1)[2] == 1;
        } else if (seenG == g - 1) {
            running = d == seenD + 1;
        } else {
            running = o.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
        }
        seenG = g;
        seenD = d;
        // a mark whenever the day time isn't what the last mark foretells, or the cycle started or stopped
        boolean changed;
        synchronized (Clock.class) {
            changed = MARKS.isEmpty() || predicted(g) != d || (MARKS.get(MARKS.size() - 1)[2] == 1) != running;
        }
        if (changed) {
            CompoundTag data = new CompoundTag();
            data.putLong("day", d);
            data.putBoolean("running", running);
            HistoryLog.get(server).append(new HistoryEntry(g, TYPE, Level.OVERWORLD, Optional.empty(), data));
            synchronized (Clock.class) {
                MARKS.add(new long[] {g, d, running ? 1 : 0});
            }
        }
    }

    /** The marks, for checks. */
    public static synchronized String describe() {
        StringBuilder b = new StringBuilder();
        for (long[] m : MARKS) {
            b.append('[').append(m[0]).append(' ').append(m[1]).append(' ').append(m[2]).append(']');
        }
        return b.toString();
    }

    private static synchronized long predicted(long g) {
        long[] m = MARKS.get(MARKS.size() - 1);
        return m[1] + (m[2] == 1 ? g - m[0] : 0);
    }

    /**
     * The day time at game tick {@code g}: from the last clock mark at or before it (before the first, counted back
     * as if the cycle ran); the present day time when nothing is known.
     */
    public static long dayTimeAt(MinecraftServer server, long g) {
        return dayTimeAt(server.overworld(), g);
    }

    /** {@link #dayTimeAt(MinecraftServer, long)}, with any level of the world for the present's times. */
    public static synchronized long dayTimeAt(Level present, long g) {
        if (MARKS.isEmpty()) {
            return present.getDayTime() - (present.getGameTime() - g);
        }
        long[] at = null;
        for (long[] m : MARKS) { // the latest mark at or before g (ties: the newest)
            if (m[0] <= g && (at == null || m[0] >= at[0])) {
                at = m;
            }
        }
        if (at == null) {
            long[] first = MARKS.get(0);
            for (long[] m : MARKS) {
                first = m[0] < first[0] ? m : first;
            }
            return first[1] - (first[0] - g);
        }
        return at[1] + (at[2] == 1 ? g - at[0] : 0);
    }
}
