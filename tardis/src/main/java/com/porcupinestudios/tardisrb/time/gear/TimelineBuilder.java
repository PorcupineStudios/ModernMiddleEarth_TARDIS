package com.porcupinestudios.tardisrb.time.gear;

import com.porcupinestudios.ringbearer.api.age.Age;
import com.porcupinestudios.ringbearer.api.age.Ages;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringbearer.api.history.HistoryTypes;
import com.porcupinestudios.ringbearer.api.time.DayModel;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the timeline screen shows a player (the 1.7.10 timeline, from the shared API's history log): each player's
 * time online ({@code joined} / {@code left} entries), every trip through time ({@code tardis_rb:time_shift}), the
 * markers ({@link TimeMarks}), the ages of this dimension's timeline (sampled at each day's start) and the days.
 */
public final class TimelineBuilder {
    private TimelineBuilder() {}

    public static TimeNet.Timeline build(ServerPlayer viewer, int from) {
        MinecraftServer server = viewer.server;
        long now = TimeTravel.now(server);
        GearTuning.Timeline tune = GearTuning.get().timeline();
        // the days: game ticks where each began, the newest max_days of them
        long nowDay = Math.floorDiv(WorldClock.dayTimeAt(server, now), DayModel.CLOCK);
        long firstDay = Math.max(Math.floorDiv(WorldClock.dayTimeAt(server, 0), DayModel.CLOCK),
                nowDay - tune.maxDays() + 1);
        LongArrayList starts = new LongArrayList();
        long last = Long.MIN_VALUE;
        for (long d = firstDay; d <= nowDay; d++) {
            long t = Math.max(0, Math.min(now, WorldClock.gameTimeAt(server, d * DayModel.CLOCK)));
            last = Math.max(last, t);
            starts.add(last);
        }
        HistoryLog log = HistoryLog.get(server);
        List<HistoryEntry> entries = log.between(0, now, Set.of(HistoryTypes.JOINED, HistoryTypes.LEFT,
                TimeTravel.HISTORY), e -> true);
        entries.sort(Comparator.comparingLong(HistoryEntry::gameTime));
        return new TimeNet.Timeline(now, (int) firstDay, starts.toLongArray(), rows(viewer, entries, now),
                trips(entries, now), marks(viewer), ages(viewer, starts.toLongArray(), now),
                TimeTravel.timeOf(viewer).orElse(Long.MIN_VALUE), from, viewer.hasPermissions(2));
    }

    /** Each player's sessions: joined to left (still on: to now; no leaving recorded: to the next entry). */
    private static List<TimeNet.Timeline.Row> rows(ServerPlayer viewer, List<HistoryEntry> entries, long now) {
        Map<UUID, String> names = new LinkedHashMap<>();
        Map<UUID, LongArrayList> spans = new HashMap<>();
        Map<UUID, Long> open = new HashMap<>();
        for (int i = 0; i < entries.size(); i++) {
            HistoryEntry e = entries.get(i);
            if (!e.data().hasUUID("player") || e.type().equals(TimeTravel.HISTORY)) {
                continue;
            }
            UUID id = e.data().getUUID("player");
            names.put(id, e.data().getString("name"));
            LongArrayList s = spans.computeIfAbsent(id, k -> new LongArrayList());
            if (e.type().equals(HistoryTypes.JOINED)) {
                Long was = open.put(id, e.gameTime());
                if (was != null) { // never saw them leave (a crash): the session ends where the next one starts
                    s.add(was);
                    s.add(e.gameTime());
                }
            } else {
                Long was = open.remove(id);
                s.add(was == null ? e.gameTime() : was);
                s.add(e.gameTime());
            }
        }
        for (ServerPlayer p : viewer.server.getPlayerList().getPlayers()) {
            names.putIfAbsent(p.getUUID(), p.getGameProfile().getName());
            if (!open.containsKey(p.getUUID())) {
                open.put(p.getUUID(), Math.max(0, now - p.tickCount)); // on since before sessions were kept
            }
        }
        open.forEach((id, start) -> {
            boolean online = viewer.server.getPlayerList().getPlayer(id) != null;
            LongArrayList s = spans.computeIfAbsent(id, k -> new LongArrayList());
            s.add(start);
            s.add(online ? now : start);
        });
        List<TimeNet.Timeline.Row> out = new ArrayList<>();
        names.forEach((id, name) -> out.add(new TimeNet.Timeline.Row(id, name,
                spans.getOrDefault(id, new LongArrayList()).toLongArray())));
        // the viewer first, then the most recently on
        out.sort(Comparator.<TimeNet.Timeline.Row>comparingInt(r -> r.player().equals(viewer.getUUID()) ? 0 : 1)
                .thenComparing(Comparator.comparingLong((TimeNet.Timeline.Row r) -> r.spans().length == 0 ? 0
                        : r.spans()[r.spans().length - 1]).reversed()));
        return out;
    }

    /** Trips: each shift into the past, until that player's next shift (or now). */
    private static List<TimeNet.Timeline.Trip> trips(List<HistoryEntry> entries, long now) {
        Map<UUID, HistoryEntry> going = new HashMap<>();
        List<TimeNet.Timeline.Trip> out = new ArrayList<>();
        for (HistoryEntry e : entries) {
            if (!e.type().equals(TimeTravel.HISTORY) || !e.data().hasUUID("player")) {
                continue;
            }
            UUID id = e.data().getUUID("player");
            HistoryEntry was = going.remove(id);
            if (was != null) {
                out.add(new TimeNet.Timeline.Trip(id, was.gameTime(), was.data().getLong("moment"),
                        e.gameTime() - was.gameTime()));
            }
            if (e.data().contains("moment")) {
                going.put(id, e);
            }
        }
        going.forEach((id, e) -> out.add(new TimeNet.Timeline.Trip(id, e.gameTime(), e.data().getLong("moment"),
                now - e.gameTime())));
        return out;
    }

    private static List<TimeNet.Timeline.Mark> marks(ServerPlayer viewer) {
        boolean op = viewer.hasPermissions(2);
        List<TimeNet.Timeline.Mark> out = new ArrayList<>();
        for (TimeMarks.Mark m : TimeMarks.get(viewer.server).all()) {
            out.add(new TimeNet.Timeline.Mark(m.id(), m.tick(), m.name(), m.ownerName(),
                    op || m.owner().equals(viewer.getUUID())));
        }
        return out;
    }

    /** The ages of the viewer's dimension's timeline, a day at a time. */
    private static List<TimeNet.Timeline.Age> ages(ServerPlayer viewer, long[] starts, long now) {
        List<TimeNet.Timeline.Age> out = new ArrayList<>();
        if (Ages.timelineOf(viewer.level().dimension()).isEmpty()) {
            return out;
        }
        ResourceLocation cur = null;
        long from = 0;
        long[] samples = java.util.Arrays.copyOf(starts, starts.length + 1);
        samples[starts.length] = now;
        for (long t : samples) {
            Optional<ResourceLocation> a = Ages.at(viewer.server, viewer.level().dimension(), t);
            ResourceLocation id = a.orElse(null);
            if (!java.util.Objects.equals(id, cur)) {
                if (cur != null) {
                    out.add(age(cur, from, t));
                }
                cur = id;
                from = t;
            }
        }
        if (cur != null) {
            out.add(age(cur, from, now));
        }
        return out;
    }

    private static TimeNet.Timeline.Age age(ResourceLocation id, long from, long to) {
        String name = Ages.age(id).map(a -> Age.name(id, a).getString()).orElse(id.getPath());
        return new TimeNet.Timeline.Age(name, from, to);
    }
}
