package com.porcupinestudios.ringbearer.api.gametest;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import io.netty.channel.embedded.EmbeddedChannel;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Tidies up after GameTests, so a long test run doesn't fill up with what finished tests left behind (2026-12-18: one
 * LOTR test part kept slowing down until it ran out of memory). Vanilla never takes a mock player
 * ({@code makeMockServerPlayerInLevel}) off the player list, so every test that made one left a player standing, loading
 * the chunks around it and ticking, for the rest of the run. (Forced chunks are left alone: a later batch's plot can
 * share a chunk with an earlier test's, and vanilla forces plot chunks itself; letting one go stalled that plot's test.)
 * <ul>
 * <li>{@link #whenDone}: runs something once every test running now has finished (a test calling it is one of them).
 * <li>Mock players (only GameTest players sit on an in-memory {@link EmbeddedChannel}) leave the player list once
 * every test that was running when they joined has finished. Real players are never touched.
 * </ul>
 * Does nothing outside a GameTest run, and nothing if it can't see the running tests. With
 * {@code -Dringbearer.gametest.keepMockPlayers=true} mock players stay, as in vanilla (to compare runs).
 */
public final class TestCleanup {
    private static final List<Pending> PENDING = new CopyOnWriteArrayList<>();
    private static final Map<ServerPlayer, Boolean> MOCKS = Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static Field running;
    private static boolean looked;

    private TestCleanup() {}

    private record Pending(List<GameTestInfo> tests, Runnable then) {}

    public static void register(IEventBus gameBus) {
        gameBus.addListener((ServerTickEvent.Post e) -> sweep());
        if (Boolean.getBoolean("ringbearer.gametest.keepMockPlayers")) {
            return;
        }
        gameBus.addListener(EventPriority.LOWEST, (EntityJoinLevelEvent e) -> {
            if (!e.getLevel().isClientSide() && e.getEntity() instanceof ServerPlayer p && mock(p)
                    && MOCKS.putIfAbsent(p, Boolean.TRUE) == null) {
                MinecraftServer server = p.getServer();
                whenDone(() -> {
                    MOCKS.remove(p);
                    if (server != null && server.getPlayerList().getPlayer(p.getUUID()) == p) {
                        server.getPlayerList().remove(p);
                    }
                });
            }
        });
    }

    /**
     * Runs {@code then} on the server thread once every GameTest running now has finished. Outside a test run, or if
     * the running tests can't be seen, it never runs.
     */
    public static void whenDone(Runnable then) {
        List<GameTestInfo> now = runningTests();
        if (now != null && !now.isEmpty()) {
            PENDING.add(new Pending(now, then));
        }
    }

    private static boolean mock(ServerPlayer p) {
        return p.connection != null && p.connection.getConnection().channel() instanceof EmbeddedChannel;
    }

    private static void sweep() {
        if (PENDING.isEmpty()) {
            return;
        }
        List<Pending> due = new ArrayList<>();
        for (Pending p : PENDING) {
            if (p.tests.stream().allMatch(GameTestInfo::isDone)) {
                due.add(p);
            }
        }
        PENDING.removeAll(due);
        for (Pending p : due) {
            try {
                p.then.run();
            } catch (RuntimeException ex) {
                if (WARNED.add(ex.getClass().getName())) {
                    RingBearerApi.LOG.warn("[gametest cleanup] tidying after a test failed", ex);
                }
            }
        }
    }

    /** The tests the GameTest ticker is running, not yet finished; null if they can't be seen. */
    @SuppressWarnings("unchecked")
    private static List<GameTestInfo> runningTests() {
        Field f = field();
        if (f == null) {
            return null;
        }
        try {
            Collection<GameTestInfo> all = (Collection<GameTestInfo>) f.get(GameTestTicker.SINGLETON);
            List<GameTestInfo> live = new ArrayList<>();
            for (Object o : all) {
                if (o instanceof GameTestInfo info && !info.isDone()) {
                    live.add(info);
                }
            }
            return live;
        } catch (ReflectiveOperationException | ClassCastException ex) {
            return null;
        }
    }

    /** The ticker's collection of tests (looked up by its type, so a renamed field still works). */
    private static synchronized Field field() {
        if (!looked) {
            looked = true;
            for (Field f : GameTestTicker.class.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && Collection.class.isAssignableFrom(f.getType())) {
                    try {
                        f.setAccessible(true);
                        running = f;
                        break;
                    } catch (RuntimeException ex) {
                        // left null: no cleanup
                    }
                }
            }
            if (running == null) {
                RingBearerApi.LOG.warn("[gametest cleanup] can't see the running tests; nothing is tidied after them");
            }
        }
        return running;
    }
}
