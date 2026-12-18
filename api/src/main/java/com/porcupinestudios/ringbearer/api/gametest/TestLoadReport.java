package com.porcupinestudios.ringbearer.api.gametest;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * GameTest runs only: logs how much the test server keeps loaded, so a run that slows down until it runs out of memory
 * shows what grew (2026-12-18: a LOTR test part ended with a million chunk holders). Every 30 seconds one line per
 * level with chunks, players, forced chunks and entities ({@code [gametest load]}; by the clock, since a test server
 * with nothing to wait for runs thousands of ticks a second); each time a level's chunk count
 * passes a new power of four above 16384, its chunk tickets counted by type, with where the biggest groups sit.
 */
public final class TestLoadReport {
    private static final long EVERY_MS = 30_000;
    private static final Map<ServerLevel, Integer> NEXT_ALARM = new java.util.WeakHashMap<>();
    private static Field distance;
    private static Field tickets;
    private static boolean looked;
    private static long nextLine;

    private TestLoadReport() {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
    }

    private static void tick(MinecraftServer server) {
        if (!(server instanceof GameTestServer)) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean line = now >= nextLine;
        if (line) {
            nextLine = now + EVERY_MS;
        }
        for (ServerLevel level : server.getAllLevels()) {
            int chunks = level.getChunkSource().getLoadedChunksCount();
            if (line && chunks > 0) {
                RingBearerApi.LOG.info("[gametest load] tick {} {}: {} chunks, {} players, {} forced, {} entities",
                        server.getTickCount(), level.dimension().location(), chunks, level.players().size(),
                        level.getForcedChunks().size(), count(level.getAllEntities()));
            }
            int alarm = NEXT_ALARM.getOrDefault(level, 16384);
            if (chunks > alarm) {
                NEXT_ALARM.put(level, alarm * 4);
                RingBearerApi.LOG.warn("[gametest load] {} has {} chunks: tickets {}", level.dimension().location(),
                        chunks, tickets(level.getChunkSource()));
            }
        }
    }

    private static int count(Iterable<?> all) {
        int n = 0;
        for (Object ignored : all) {
            n++;
        }
        return n;
    }

    /** Chunk tickets by type (with the lowest level and one place of each); empty if they can't be seen. */
    @SuppressWarnings("unchecked")
    private static String tickets(ServerChunkCache cache) {
        try {
            if (!find()) {
                return "(not visible)";
            }
            Object dm = distance.get(cache);
            Map<Long, Iterable<Ticket<?>>> all = (Map<Long, Iterable<Ticket<?>>>) tickets.get(dm);
            Map<String, int[]> byType = new TreeMap<>();
            Map<String, Long> where = new TreeMap<>();
            for (Map.Entry<Long, Iterable<Ticket<?>>> e : all.entrySet()) {
                for (Ticket<?> t : e.getValue()) {
                    String type = String.valueOf(t.getType());
                    int[] c = byType.computeIfAbsent(type, k -> new int[] {0, Integer.MAX_VALUE});
                    c[0]++;
                    c[1] = Math.min(c[1], t.getTicketLevel());
                    where.putIfAbsent(type, e.getKey());
                }
            }
            StringBuilder out = new StringBuilder();
            byType.forEach((type, c) -> out.append(type).append(" x").append(c[0]).append(" (level ").append(c[1])
                    .append(", e.g. chunk ").append(new ChunkPos(where.get(type))).append(") "));
            return out.toString().trim();
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return "(not visible: " + ex + ")";
        }
    }

    private static synchronized boolean find() {
        if (!looked) {
            looked = true;
            for (Field f : ServerChunkCache.class.getDeclaredFields()) {
                if (DistanceManager.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    distance = f;
                }
            }
            for (Field f : DistanceManager.class.getDeclaredFields()) {
                if (Map.class.isAssignableFrom(f.getType()) && f.getName().toLowerCase().contains("ticket")) {
                    f.setAccessible(true);
                    tickets = f;
                    break;
                }
            }
        }
        return distance != null && tickets != null;
    }
}
